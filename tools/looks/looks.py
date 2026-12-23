"""Describe how items, creatures and transformations look, from the game's art to the mod's table.

    uv run --no-project --with pillow python tools/looks/looks.py STEP

The steps, in order:

    draw [MOD,MOD]       draw everything there is, the campaigns' own included, and those of the mods
                         named; needs run-dev.ps1 -NoSpeech running
    props                take in the props of the boards; draw does this too, but alone it needs nothing running
    packets              lay out what has no description yet
    check PACKET         say which descriptions of one packet break a rule
    take                 bring the packets' descriptions in
    publish              write them into the mod's locale table
    add [MOD,MOD]        draw and packets in one
    status               how many there are

Kinds: weapon, augment, armor, creature, part (of a creature put together at random), theme, prop, body
(prosthetics, scars, pets: what else changes a hero). Work goes to game/looks;
descriptions are kept in tools/looks/descriptions. GUIDE.md says how to write
them, README.md how the whole thing fits together.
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
WORK = ROOT / "game" / "looks"
KEPT = HERE / "descriptions"
TABLE = ROOT / "module" / "src" / "main" / "resources" / "locale" / "en" / "looks.json"
SIZES = {"prop": 60, "body": 45, "part": 60, "weapon": 60, "augment": 60, "armor": 30, "creature": 45, "theme": 40}
LONGEST = {"prop": 150, "body": 170, "part": 90, "weapon": 150, "augment": 130, "armor": 220, "creature": 260, "theme": 170}
DYES = {"primary", "secondary"}
MARKERS = {"prop": set(), "body": DYES | {"side", "hair", "skin"}, "part": set(), "weapon": DYES, "augment": DYES, "armor": DYES | {"trim"}, "creature": set(), "theme": DYES | {"side", "hair", "skin"}}


# Props whose name says all there is to see, most of what stands on a board: these are not described.
PLAIN = set("""Ruined Wall|Rocks|Rock|Rock Pile|Rock Stack|Stone|Stones|Mossy Stone|Mossy Rocks|Boulder|Rubble|Debris|Ore|Tree|Dead Tree|Tree
Sapling|Sapling|Stump|Log|Logs|Trunk|Branch|Roots|Bush|Shrub|Fern|Plant|Cattails|Bushes and Rocks|Hill|Hole|Ruined Arch|Ruined
Pillar|Ruined Window|Ruins|Arch|Pillar|Wall|Broken Wall|Low Wall|Fence|Wattle|Barricade|Door|Bricks|Lumber Pile|Wood Pile|Wood
Planks|Rope|Ropes|Sack|Sacks|Risers|Broken Pots|Wheat Bundles|Grain Bucket|Grain Basket|Grain Bags""".replace("\n", " ").split("|"))


def props() -> None:
    """What stands on a mission's board, from the game's own pictures: nothing needs to run for it."""
    from PIL import Image

    game = ROOT / "game" / "sandbox"
    bases = [game / "assets", *sorted((game / "mods").glob("*/*/assets"))]
    names, pictures = {}, {}
    for base in bases:
        text = base / "text" / "dynamic" / "dynamic.properties"
        for line in text.read_text("utf-8").splitlines() if text.is_file() else []:
            m = re.match(r"scenery\.(scenery/\S+)\.png\s*=\s*(.+)", line)
            if m:
                names[m[1]] = m[2].strip()
        for f in (base / "sites" / "scenery").glob("*.png"):
            pictures["scenery/" + f.stem] = f
    folder = WORK / "prop"
    if folder.is_dir():
        shutil.rmtree(folder)
    folder.mkdir(parents=True)

    def one(id_: str) -> None:
        # A lamp that is out goes by the name of the lit one.
        name = names.get(id_) or names.get(re.sub("Off$", "On", id_))
        if not name or name in PLAIN:
            return
        im = Image.open(pictures[id_]).convert("RGBA")
        im = im.crop(im.getbbox())
        im.thumbnail((700, 700))
        page = Image.new("RGBA", (im.width + 16, im.height + 16), (242, 237, 222, 255))
        page.alpha_composite(im, (8, 8))
        page.convert("RGB").save(folder / f"{pictures[id_].stem}.png")
        (folder / f"{pictures[id_].stem}.json").write_text(json.dumps({"key": pictures[id_].stem, "name": name}), encoding="utf-8")

    with ThreadPoolExecutor(12) as pool:
        list(pool.map(one, pictures))
    print(f"{len(list(folder.glob('*.json')))} props to tell of, {len(pictures)} pictures; named without one:",
          len(names.keys() - pictures.keys()))


def draw(mods: str) -> None:
    if WORK.is_dir():
        shutil.rmtree(WORK)
    WORK.mkdir(parents=True)
    own = [p.name for p in sorted((ROOT / "game" / "sandbox" / "mods" / "builtIn").glob("villain_*"))]
    names = ",".join(own + [m for m in mods.split(",") if m])
    said = subprocess.run([sys.executable, str(ROOT / "tools" / "python" / "dev.py"),
                           f'game:wm.devrepl.LooksRender.start(d, "{names}", "{WORK.as_posix()}")'],
                          capture_output=True, text=True, encoding="utf-8")
    if "drawing" not in said.stdout:
        raise SystemExit(f"the sandbox did not start drawing; is run-dev.ps1 -NoSpeech up?\n{said.stdout}{said.stderr[-800:]}")
    log, size, idle = WORK / "draw.log", -1, 0
    while not (text := log.read_text("utf-8")).endswith("DONE\n"):
        time.sleep(1)
        idle = idle + 1 if len(text) == size else 0
        size = len(text)
        if idle > 90:
            raise SystemExit(f"nothing drawn for 90 seconds; see {log}")
    crop()
    failed = [line for line in text.splitlines() if line.startswith("FAILED")]
    print(f"{len(re.findall(r'^(?:item|creature|theme|body) ', text, re.M))} drawn, {len(failed)} failed", *failed[:10], sep="\n")


def crop() -> None:
    """Each picture down to what is drawn in it, two views of one thing to the same frame."""
    from PIL import Image, ImageChops

    def one(f: Path) -> None:
        views = [v for v in (f, f.with_name(f.stem + "@2.png")) if v.is_file()]
        images = [Image.open(v).convert("RGB") for v in views]
        boxes = []
        for im in images:
            off = ImageChops.difference(im, Image.new("RGB", im.size, im.getpixel((0, 0))))
            boxes.append(off.convert("L").point(lambda p: 255 if p > 12 else 0).getbbox())
        for v, im, box in zip(views, images, boxes):
            if box:
                im.crop((max(0, box[0] - 8), max(0, box[1] - 8), min(im.width, box[2] + 8), min(im.height, box[3] + 8))).save(v)

    with ThreadPoolExecutor(8) as pool:
        list(pool.map(one, [f.with_suffix(".png") for f in WORK.glob("*/*.json")]))


def drawn() -> dict[str, dict]:
    """Everything drawn, by the key its description goes under, one for each look."""
    files = [f for folder in ("item", "creature", "part", "theme", "body", "prop") for f in sorted(WORK.glob(folder + "/*.json"))]
    with ThreadPoolExecutor(32) as pool:
        all_ = list(pool.map(lambda f: (f, json.loads(f.read_text("utf-8"))), files))
    out: dict[str, dict] = {}
    for f, o in all_:
        folder = f.parent.name
        o["picture"] = f.with_suffix(".png")
        if folder == "item":
            cat = o["category"]
            o["kind"] = "armor" if re.search("Armor|Clothes", cat) else "augment" if cat == "augment" else "weapon"
            out["item." + o["key"]] = o
        elif folder in ("part", "body", "prop"):
            o["kind"] = folder
            out[f"{folder}.{o['key']}"] = o
        elif folder == "creature":
            o["kind"] = "creature"  # by its art: many creatures share one, and some have a choice
            out["creature." + o["key"]] = o
        else:
            o["kind"] = "theme"
            out["theme." + o["key"]] = o
    return out


def load() -> dict[str, str]:
    out: dict[str, str] = {}
    for f in sorted(KEPT.glob("*.json")):
        out |= json.loads(f.read_text("utf-8"))
    return out


def save(all_: dict[str, str]) -> None:
    KEPT.mkdir(exist_ok=True)
    for kind in ("item", "creature", "part", "theme", "body", "prop"):
        part = {k: v for k, v in sorted(all_.items()) if k.startswith(kind + ".")}
        (KEPT / f"{kind}.json").write_text(json.dumps(part, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")


def problems(kind: str, text: str) -> list[str]:
    out = []
    if not text:
        return out  # nothing to be seen of it
    marks = set(re.findall(r"\{(\w+)\}", text))
    out += [f"{{{m}}} means nothing here" for m in marks - MARKERS[kind]]
    if re.search(r"\{(primary|secondary|hair|skin|trim)\}(?! (?!with\b|at\b|on\b|in\b|over\b|to\b)\w)", text):
        out.append("has a colour marker with no thing after it: {primary} cloth, not in {primary}")
    if "{" in re.sub(r"\{\w+\}", "", text):
        out.append("has a stray brace")
    if kind in ("weapon", "augment", "armor", "part", "prop"):
        if not re.match(r"(an? |two |three |a pair of |[a-z])", text) or text.endswith("."):
            out.append("is not a phrase: small letter, no full stop")
        if re.search(r"\ban \{", text):
            out.append("has an before a colour: write a, the mod settles which")
    elif not re.match(r"[A-Z{]", text) or not text.endswith("."):
        out.append("is not in sentences")
    if len(text) > LONGEST[kind]:
        out.append(f"{len(text)} characters long, over {LONGEST[kind]}")
    if re.search(r"\b(red|blue|green|magenta|pink)\b", text) and not marks & DYES and kind != "creature":
        out.append("names a colour the stand-ins are dyed: does it stay the same in both pictures?")
    return out


def sheet(part: list[tuple[str, dict]], file: Path) -> None:
    from PIL import Image, ImageDraw, ImageFont

    font = ImageFont.load_default(15)
    kind = part[0][1]["kind"]
    two = kind not in ("creature", "part", "prop")
    across, cell = (3, 250) if kind in ("armor", "theme", "body") else (4, 190) if two else (4, 370)
    width = cell * (2 if two else 1)
    down = -(-len(part) // across)
    page = Image.new("RGB", (across * width, down * (cell + 22)), "white")
    pen = ImageDraw.Draw(page)
    for i, (key, o) in enumerate(part):
        x, y = i % across * width, i // across * (cell + 22)
        pen.text((x + 3, y + 2), key.split(".", 1)[1], fill="red", font=font)
        for n, name in enumerate(["", "@2"] if two else [""]):
            f = o["picture"].with_name(o["picture"].stem + name + ".png")
            if f.is_file():
                im = Image.open(f).convert("RGB")
                by = min((cell - 4) / im.width, (cell - 4) / im.height, 2.5)
                im = im.resize((max(1, int(im.width * by)), max(1, int(im.height * by))), Image.LANCZOS)
                page.paste(im, (x + n * cell + 2, y + 21))
    page.save(file, quality=90)


def packets() -> None:
    have = load()
    folder = WORK / "packets"
    if folder.is_dir():
        shutil.rmtree(folder)
    kinds: dict[str, list] = collections.defaultdict(list)
    for key, o in drawn().items():
        if key not in have:
            kinds[o["kind"]].append((key, o))
    jobs = []
    for kind, all_ in kinds.items():
        # Alike next to alike: tiers of one weapon, looks of one transformation.
        all_.sort(key=lambda k: (k[1].get("category", "") if kind != "prop" else k[1]["name"], k[0]))
        count = -(-len(all_) // SIZES[kind])
        size = -(-len(all_) // count)
        for n in range(count):
            part = all_[n * size:(n + 1) * size]
            to = folder / f"{kind}{n + 1:02}"
            to.mkdir(parents=True)
            per = 12 if kind in ("armor", "theme", "body", "creature", "part", "prop") else 20
            lines = [f"# {to.name}: {len(part)} looks", ""]
            for i, (key, o) in enumerate(part):
                words = [f"\"{o['name']}\"" if o.get("name") else f"{o['theme']}, {o['piece']}"]
                if kind in ("weapon", "augment", "armor"):
                    words += [str(w) for w in (o["category"], o["sub"], o["element"]) if w != "null"] + [f"tier {o['tier']}"]
                    if o["trims"]:
                        words.append("trim " + o["trims"].replace("customization_armor_", ""))
                elif kind in ("creature", "part", "body", "prop"):
                    words = [o["name"]]
                else:
                    words.append(f"the game says: {o['blurb']}")
                if o.get("dyes"):
                    words.append("takes the hero's " + " and ".join(o["dyes"].split(",")))
                lines.append(f"- {key} (sheet {i // per + 1:02}; {o['picture'].relative_to(WORK).as_posix()}): {', '.join(words)}")
            (to / "looks.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
            jobs += [(part[i:i + per], to / f"sheet{i // per + 1:02}.jpg") for i in range(0, len(part), per)]
        print(f"{kind}: {len(all_)} to describe, {count} packets")
    with ThreadPoolExecutor(8) as pool:
        list(pool.map(lambda j: sheet(*j), jobs))


def check(packet: str) -> None:
    folder = WORK / "packets" / packet
    kind = re.match(r"[a-z]+", packet)[0]
    wanted = re.findall(r"^- (\S+) \(sheet", (folder / "looks.md").read_text("utf-8"), re.M)
    given = json.loads((folder / "descriptions.json").read_text("utf-8"))
    wrong = [f"{k}: none" for k in wanted if k not in given] + [f"{k}: not in this packet" for k in given if k not in wanted]
    dyes = dict(re.findall(r"^- (\S+) \(sheet.*?takes the hero's (.*)$", (folder / "looks.md").read_text("utf-8"), re.M))
    for k in wanted:
        used = set(re.findall(r"\{(primary|secondary|hair|skin)\}", given.get(k, "")))
        wrong += [f"{k}: {{{m}}} is not a colour it takes" for m in sorted(used - set(re.findall(r"\w+", dyes.get(k, ""))))]
    wrong += [f"{k} {why}: {given[k]}" for k in wanted if k in given for why in problems(kind, given[k])
              if k in dyes or "stand-ins are dyed" not in why]
    print(*wrong, f"{len(set(wanted) & set(given))} of {len(wanted)} described, {len(wrong)} to look at", sep="\n")


def take() -> None:
    all_, n = load(), 0
    for f in sorted((WORK / "packets").glob("*/descriptions.json")):
        for k, v in json.loads(f.read_text("utf-8")).items():
            all_[k] = v.strip()
            n += 1
    save(all_)
    print(f"{n} taken, {len(all_)} in all")


def publish() -> None:
    all_ = load()
    TABLE.write_text(json.dumps(dict(sorted(all_.items())), indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{len(all_)} descriptions in {TABLE}")


def status() -> None:
    all_ = load()
    print(dict(collections.Counter(k.split(".")[0] for k in all_)))
    if WORK.is_dir():
        missing = [k for k in drawn() if k not in all_]
        print(f"{len(missing)} drawn and not described", *missing[:20])


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    step, *rest = sys.argv[1:] or [""]
    if step in ("draw", "add") and len(rest) <= 1:
        draw(rest[0] if rest else "")
        props()
        if step == "add":
            packets()
    elif step == "check" and len(rest) == 1:
        check(rest[0])
    elif step in ("props", "packets", "take", "publish", "status") and not rest:
        {"props": props, "packets": packets, "take": take, "publish": publish, "status": status}[step]()
    else:
        print(__doc__)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
