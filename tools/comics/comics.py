"""Caption the comic panels that have no words, from the game's files to the mod's.

    uv run --no-project --with pillow python tools/comics/comics.py STEP SOURCE

SOURCE is `base` for the game's own events, or the folder name of a campaign or
mod: anything in game/sandbox/mods/builtIn or mods/user. The steps, in order:

    plan SOURCE            find the panels that are silent, always or in some tellings
    draw SOURCE            draw them, with stand-ins for heroes; needs run-dev.ps1 -NoSpeech running
    packets SOURCE [SIZE]  lay those without a caption out for captioning, whole events together
    check SOURCE PACKET    say which captions of one packet break a rule
    take SOURCE            bring the packets' captions in, and say which break a rule
    publish                write every caption into the mod's locale table
    add SOURCE             plan, draw and packets in one
    status                 how many are captioned, doubtful and reviewed

Work goes to game/captions/SOURCE; captions are kept in tools/comics/captions.
GUIDE.md says how to write them, README.md how the whole thing fits together.
"""
from __future__ import annotations

import collections
import json
import re
import shutil
import subprocess
import sys
import time
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
GAME = ROOT / "game" / "sandbox"
WORK = ROOT / "game" / "captions"
CAPTIONS = HERE / "captions"
TABLE = ROOT / "module" / "src" / "main" / "resources" / "locale" / "en" / "comics.json"
LONGEST = 220
HERO = re.compile(r"\{(\w+(?:\.\d+)?)(?::face)?\}")
GENDERED = re.compile(r"\b(he|him|his|she|her|hers|man|men|woman|women|boy|girl|lady|himself|herself)\b", re.I)
LOOKS = re.compile(r"\b(\w+-haired|blonde?|bearded|sword|staff|axe|tunic|dress|cloak)\b", re.I)


# Finding them

def assets(source: str) -> Path:
    if source == "base":
        return GAME / "assets"
    for kind in ("builtIn", "user"):
        if (GAME / "mods" / kind / source).is_dir():
            return GAME / "mods" / kind / source / "assets"
    raise SystemExit(f"no such campaign or mod in {GAME / 'mods'}: {source}")


def props(raw: str) -> dict[str, str]:
    """java.util.Properties, near enough for the keys the comics use."""
    out = {}
    for line in re.sub(r"\\\r?\n[ \t]*", "", raw).splitlines():
        line = line.lstrip()
        if line and line[0] not in "#!":
            m = re.match(r"((?:\\.|[^\\=:\s])*)\s*[=:]?\s*(.*)", line)
            out[re.sub(r"\\(.)", r"\1", m[1])] = m[2].strip()
    return out


def can_be_empty(text: str) -> bool:
    """Whether a line can come to nothing: all of it tags, <who.what:one/two>, each with a branch that can."""
    text = re.sub(r"\[[^\]]*\]", "", text or "").strip()
    i = 0
    while i < len(text):
        if text[i].isspace():
            i += 1
            continue
        if text[i] != "<":
            return False
        depth, branches, branch, inside, end = 0, [], "", False, i
        for end in range(i, len(text)):
            c = text[end]
            depth += (c == "<") - (c == ">")
            if depth == 0:
                break
            if end == i:
                continue
            if depth == 1 and c == ":" and not inside:
                inside = True
            elif depth == 1 and c == "/" and inside:
                branches.append(branch)
                branch = ""
            elif inside:
                branch += c
        if not inside or not any(can_be_empty(b) for b in [*branches, branch]):
            return False
        i = end + 1
    return True


FACE = re.compile(r"\[\s*(?:(\w+)\.)?face\s*:")


def shifting(text: str, owner: str | None) -> set[str]:
    """Whose face a line can change even where it comes to nothing."""
    bare = [text] if not re.sub(r"\[[^\]]*\]", "", text).strip() else re.findall(r"[:/]((?:\s*\[[^\]]*\]\s*)+)(?=[/>])", text)
    return {who or owner for branch in bare for who in FACE.findall(branch)} - {None}


def silent(node, path: str, words: dict[str, str], found: list, place: list[bool]) -> None:
    """Adds the silent panels below node. place[0] is whether the background, which a panel hands on, is the map's own."""
    if isinstance(node, dict):
        panel = node.get("panel")
        if isinstance(panel, dict):
            if panel.get("bg") or panel.get("bgAuto"):
                place[0] = bool(panel.get("bgAuto"))
            slots = panel.get("actorSlots") or []
            lines, faces = [], set()
            for box in panel.get("textSlots") or []:
                line = box and (box.get("textSource") or words.get(box.get("textKey")))
                if line:
                    lines.append(line)
                    n = box.get("fallbackSlotOwner", -1)
                    faces |= shifting(line, box.get("pointerOwner") or (slots[n] or {}).get("role", "self") if 0 <= n < len(slots)
                                      else box.get("pointerOwner"))
            if all(can_be_empty(line) for line in lines):
                painted = any(s and (s.get("assetSpec") or "").startswith("comicBg:") for s in slots)
                found.append((path, "sometimes" if lines else "always", ",".join(sorted(faces)),
                              "anywhere" if place[0] and not painted else ""))
            return
        for k, v in node.items():
            if k in ("script", "promptScript"):
                place[0] = True
            silent(v, f"{path}/{k}", words, found, place)
    elif isinstance(node, list):
        for i, v in enumerate(node):
            silent(v, f"{path}[{i}]", words, found, place)


def changes(effect: dict, found: list) -> list[str]:
    """For each silent panel, the bodies its own branch of the event has just changed: "leader=hawk/wings"."""
    themes: list[tuple[str, dict]] = []

    def walk(node, path: str) -> None:
        if isinstance(node, dict):
            if node.get("class") == "ApplyTheme" and node.get("piece") and path.startswith("/outcomes"):
                themes.append((re.sub(r"\[\d+\]$", "", path), node))
            for k, v in node.items():
                walk(v, f"{path}/{k}")
        elif isinstance(node, list):
            for i, v in enumerate(node):
                walk(v, f"{path}[{i}]")

    walk(effect, "")
    out = []
    for path, *_ in found:
        node = effect
        for name, indices in re.findall(r"/(\w+)((?:\[\d+\])*)", path):
            node = node[name]
            for i in re.findall(r"\d+", indices):
                node = node[int(i)]
        # A slot can ask for its hero as they were before.
        shown = {s.get("role", "self") for s in node["panel"].get("actorSlots") or [] if s and not s.get("assetSpec") and not s.get("preTransformation")}
        out.append(",".join(f"{t.get('target', 'self')}={t['theme']}/{t['piece']}" for branch, t in themes
                            if path.startswith(branch + "[") and t.get("target", "self") in shown))
    return out


def plan(source: str) -> None:
    effects = assets(source) / "data" / "effects"
    texts = assets(source) / "text" / "effects"
    files = sorted(effects.rglob("*.json"))
    with ThreadPoolExecutor(32) as pool:
        sources = list(pool.map(lambda f: f.read_text("utf-8-sig"), files))
    lines: list[str] = []
    for file, raw in zip(files, sources):
        if '"panel"' not in raw:
            continue
        effect = json.loads(raw)
        name = (effect.get("info") or {}).get("sourceFile") or file.relative_to(effects).with_suffix("").as_posix()
        text = texts / f"{name}.properties"
        found: list = []
        silent(effect, "", props(text.read_text("utf-8")) if text.is_file() else {}, found, [True])
        if found and not text.is_file():
            print(f"no text for {effect['id']}, so all of it counts as silent: {text}")
        lines += [f"{len(lines) + n:04}\t{effect['id']}\t{path}\t{when}\t{faces}\t{where}\t{change}"
                  for n, ((path, when, faces, where), change) in enumerate(zip(found, changes(effect, found)), 1)]
    (WORK / source).mkdir(parents=True, exist_ok=True)
    (WORK / source / "plan.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"{source}: {len(lines)} panels, {sum(line.split(chr(9))[3] == 'sometimes' for line in lines)} of them silent only in some tellings")


# Drawing them

def draw(source: str) -> None:
    out = WORK / source / "panels"
    if out.is_dir():
        shutil.rmtree(out)
    mod = "" if source == "base" else source
    code = (f'wm.devrepl.ComicRender.start(d, "{mod}", "{(WORK / source / "plan.tsv").as_posix()}", "{out.as_posix()}")')
    said = subprocess.run([sys.executable, str(ROOT / "tools" / "python" / "dev.py"), "game:" + code],
                          capture_output=True, text=True, encoding="utf-8")
    if "drawing " not in said.stdout:
        raise SystemExit(f"the sandbox did not start drawing; is run-dev.ps1 -NoSpeech up?\n{said.stdout}{said.stderr[-800:]}")
    log = out / "draw.log"
    size, idle = -1, 0
    while not (text := log.read_text("utf-8") if log.is_file() else "").endswith("DONE\n"):
        time.sleep(1)
        idle = idle + 1 if len(text) == size else 0
        size = len(text)
        if idle > 90:
            raise SystemExit(f"nothing drawn for 90 seconds; see {log}")
    failed = [line for line in text.splitlines() if line.startswith("FAILED")]
    print(f"{source}: {len(re.findall(r'^\d+ ok', text, re.M))} drawn, {len(failed)} failed", *failed[:20], sep="\n")


def drawn(source: str) -> dict[str, dict]:
    """What was drawn, by key: the first of each, with every id that shares it."""
    files = sorted((WORK / source / "panels").glob("*.json"))
    with ThreadPoolExecutor(32) as pool:
        panels = list(pool.map(lambda f: json.loads(f.read_text("utf-8")), files))
    out: dict[str, dict] = {}
    for p in panels:
        out.setdefault(p["key"], p | {"ids": []})["ids"].append(p["id"])
    return out


# Captions

def load(source: str) -> dict[str, dict]:
    file = CAPTIONS / f"{source}.json"
    return json.loads(file.read_text("utf-8")) if file.is_file() else {}


def save(source: str, entries: dict[str, dict]) -> None:
    CAPTIONS.mkdir(exist_ok=True)
    (CAPTIONS / f"{source}.json").write_text(json.dumps(entries, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")


def marker(slot: dict) -> str:
    return slot["role"] + (f".{slot['roleIndex']}" if slot["roleIndex"] else "")


def problems(caption: str, panel: dict) -> list[str]:
    """What a caption says that need not hold for the player's own heroes."""
    there = {marker(s) for s in panel["slots"] if s["role"] and s["who"]}
    out = [f"names {r}, who is not in the panel" for r in HERO.findall(caption) if r not in there]
    bare = HERO.sub("", caption)
    out += [f"has a stray brace"] if "{" in bare or "}" in bare else []
    out += [f"says the stand-in's name {s['who']}" for s in panel["slots"]
            if s["who"] and re.search(rf"(?<![.?!] )(?<!^)\b{re.escape(s['who'])}\b", bare)]
    if "{" in caption:
        out += [f"may give a hero a gender: {w}" for w in GENDERED.findall(bare)]
        out += [f"may give a hero looks or gear: {w}" for w in LOOKS.findall(bare)]
    out += [f"counts the heroes: {w}" for w in re.findall(r"\b(?:two|three|four|five|six) heroes\b", bare, re.I)]
    if len(caption) > LONGEST:
        out.append(f"{len(caption)} characters long")
    if not caption.strip():
        out.append("empty")
    return out


FEELING = r"(?:grim|stern|frown|scowl|smil|smirk|grin|worr|uneas|doubt|\bsad|glare|glower|calm|weary|solemn|wary|warily|unmoved|serious)"


def resting(caption: str, panel: dict) -> list[str]:
    """Heroes given a feeling though the panel leaves their face as it always is, which is each hero's own."""
    return [m for m in dict.fromkeys(f"{{{marker(s)}}}" for s in panel["slots"] if s["who"] and s["form"] == "frame-default")
            if re.search(re.escape(m) + r"(?:(?! and \{| who )[^.;{]){0,40}" + FEELING, caption, re.I)]


def words(panels: list) -> str:
    return " // ".join(" ".join((f"{b['who']}: " if b["who"] else "") + b["text"] for b in p) or "(no words)" for p in panels) or "(none)"


def art(panel: dict) -> str:
    """What is drawn besides the heroes, each once, without the light and smoke laid over it."""
    names = [panel["bg"] or "", *(s["asset"] for s in panel["slots"] if s["asset"])]
    names = [n.split(":")[-1].rsplit(".", 1)[0] if not n.startswith("figure:") else n for n in names]
    return ", ".join(n for n in dict.fromkeys(names) if n and not re.search(r"gradient|smoke|starburst|sparkle|edgeHider|lightBeam|stars", n))


def sheet(panels: Path, packet: list[dict], file: Path) -> None:
    """Four panels to a picture: each with its number, and the panels before and after beside it."""
    from PIL import Image, ImageDraw, ImageFont

    font = ImageFont.load_default(24)
    page = Image.new("RGB", (1400, 372 * len(packet)), "white")
    pen = ImageDraw.Draw(page)
    for row, p in enumerate(packet):
        top = row * 372
        pen.text((4, top + 2), p["id"], fill="red", font=font)
        main = Image.open(panels / f"{p['id']}.png").convert("RGB")
        main.thumbnail((925, 340))
        page.paste(main, (0, top + 30))
        for n, (suffix, has) in enumerate((("_prev", p["hasPrev"]), ("_next", p["hasNext"]))):
            if has:
                near = Image.open(panels / f"{p['id']}{suffix}.png").convert("RGB")
                near.thumbnail((455, 160))
                pen.text((940, top + 2 + n * 184), "before" if n == 0 else "after", fill="gray", font=ImageFont.load_default(16))
                page.paste(near, (940, top + 22 + n * 184))
    page.save(file, quality=90)


def packets(source: str, size: int) -> None:
    done = {k for f in CAPTIONS.glob("*.json") for k in json.loads(f.read_text("utf-8"))}
    events: dict[str, list[dict]] = collections.defaultdict(list)
    for key, p in drawn(source).items():
        if key not in done:
            events[p["effect"]].append(p)
    parts: list[list[dict]] = [[]]
    for panels in events.values():
        if parts[-1] and len(parts[-1]) + len(panels) > size:
            parts.append([])
        parts[-1] += panels
    folder = WORK / source / "packets"
    if folder.is_dir():
        shutil.rmtree(folder)
    if not parts[0]:
        print(f"{source}: every panel has its caption")
        return
    when = {line.split("\t")[0]: line.split("\t")[3:] for line in (WORK / source / "plan.tsv").read_text("utf-8").splitlines()}
    jobs = []
    for n, part in enumerate(parts, 1):
        to = folder / f"{n:02}"
        to.mkdir(parents=True)
        look = ["# Who stands where", "", "x runs from 0, the left edge, to 1, the right; a figure well outside that is cropped or out of sight."]
        context = ["# Labels, art and dialogue"]
        last = None
        for i, p in enumerate(part):
            if p["effect"] != last:
                last = p["effect"]
                look += ["", f"## {last}", ""]
                context += ["", f"## {last}", ""]
            people = sorted((s for s in p["slots"] if s["who"]), key=lambda s: s["x"])
            look.append(f"- {p['id']} (sheet {i // 4 + 1:02}), panel {p['index'] + 1} of {p['count']}: "
                        + ("; ".join(f"{{{marker(s)}}} x {s['x']:.2f} size {s['scale']:.2f}" for s in people) or "no heroes"))
            context += [f"### {p['id']}", "",
                        "- Labels: " + (", ".join(f"{{{marker(s)}}} " + ("(varies)" if s["role"] in when[p["id"]][1].split(",") else s["form"].removeprefix("frame-"))
                                               for s in people) or "none"),
                        "- Art: " + art(p),
                        f"- Before: {words(p['before'])}", f"- After: {words(p['after'])}"]
            if when[p["id"]][3]:
                context.append("- Just changed in this telling, and drawn so: " + ", ".join(
                    f"{{{who}}} has {what.replace('/', ' ')}" for who, what in (c.split("=") for c in when[p["id"]][3].split(","))))
            if when[p["id"]][2]:
                context.append("- The background is that of wherever the heroes are on the map; this one is only an example")
            if when[p["id"]][0] == "sometimes":
                context.append("- Silent only in some tellings" + (f"; in others it says: {words(p['own'])}" if any(p["own"]) else "; in others it has words, not given here"))
            context.append("")
        (to / "look.md").write_text("\n".join(look) + "\n", encoding="utf-8")
        (to / "context.md").write_text("\n".join(context) + "\n", encoding="utf-8")
        jobs += [(WORK / source / "panels", part[i:i + 4], to / f"sheet{i // 4 + 1:02}.jpg") for i in range(0, len(part), 4)]
    with ThreadPoolExecutor(8) as pool:
        list(pool.map(lambda j: sheet(*j), jobs))
    print(f"{source}: {sum(map(len, parts))} panels to caption in {len(parts)} packets under {folder}")


def check(source: str, packet: str) -> None:
    folder = WORK / source / "packets" / packet
    wanted = set(re.findall(r"^- (\d+) \(sheet", (folder / "look.md").read_text("utf-8"), re.M))
    given = json.loads((folder / "captions.json").read_text("utf-8"))
    wrong = [f"{i}: no caption" for i in sorted(wanted - set(given))] + [f"{i}: not in this packet" for i in sorted(set(given) - wanted)]
    for i in sorted(wanted & set(given)):
        panel = json.loads((WORK / source / "panels" / f"{i}.json").read_text("utf-8"))
        wrong += [f"{i} {why}" for why in problems(given[i]["caption"], panel)]
        wrong += [f"{i} may give a feeling to {who}, whose face is only at rest" for who in resting(given[i]["caption"], panel)]
        doubt = given[i].get("doubt")
        if doubt and (doubt.get("kind") not in ("story", "detail") or not doubt.get("why")):
            wrong.append(f"{i}: a doubt has a kind, story or detail, and a why")
    print(*wrong, f"{len(wanted & set(given))} of {len(wanted)} captioned, {len(wrong)} to look at", sep="\n")


def take(source: str) -> None:
    entries = load(source)
    panels = {p["id"]: (key, p) for key, p in drawn(source).items()}
    taken = wrong = 0
    for file in sorted((WORK / source / "packets").glob("*/captions.json")):
        for i, c in json.loads(file.read_text("utf-8")).items():
            if i not in panels:
                print(f"{file.parent.name}/{i}: no such panel")
                continue
            key, p = panels[i]
            if entries.get(key, {}).get("status") in ("reviewed", "revised"):
                continue
            for why in problems(c["caption"], p):
                wrong += 1
                print(f"{file.parent.name}/{i} {why}: {c['caption']}")
            entries[key] = {"effect": p["effect"], "path": p["path"], "caption": c["caption"].strip(), "status": "draft",
                            **({"doubt": c["doubt"]} if c.get("doubt") else {})}
            taken += 1
    save(source, entries)
    print(f"{source}: {taken} captions taken, {wrong} to look at; {len(set(k for k, _ in panels.values()) - set(entries))} panels here without one of their own")


def publish() -> None:
    table: dict[str, str] = {}
    for file in sorted(CAPTIONS.glob("*.json")):
        for key, e in json.loads(file.read_text("utf-8")).items():
            table.setdefault(key, e["caption"])
    TABLE.write_text(json.dumps(dict(sorted(table.items())), indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{len(table)} captions in {TABLE}")


def status() -> None:
    for file in sorted(CAPTIONS.glob("*.json")):
        entries = json.loads(file.read_text("utf-8")).values()
        kinds = collections.Counter(e["status"] for e in entries)
        doubts = collections.Counter(e["doubt"]["kind"] for e in entries if e.get("doubt"))
        print(f"{file.stem}: {len(entries)} captions, {dict(kinds)}, doubts {dict(doubts)}")


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    step, *rest = sys.argv[1:] or [""]
    if step in ("publish", "status") and not rest:
        {"publish": publish, "status": status}[step]()
    elif step in ("plan", "draw", "take") and len(rest) == 1:
        {"plan": plan, "draw": draw, "take": take}[step](rest[0])
    elif step == "check" and len(rest) == 2:
        check(*rest)
    elif step in ("packets", "add") and 1 <= len(rest) <= 2:
        if step == "add":
            plan(rest[0])
            draw(rest[0])
        packets(rest[0], int(rest[1]) if len(rest) == 2 else 80)
    else:
        print(__doc__)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
