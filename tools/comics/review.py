"""Pack captions for a sighted reviewer, and take the answers back.

    uv run --no-project --with pillow python tools/comics/review.py pack SOURCE OUT.zip [WHICH]
    uv run --no-project python tools/comics/review.py merge SOURCE ANSWERS.json

WHICH is `all`, the default, or `doubts`: those whose doubt could change the
story, and one in ten of the others. The panels must have been drawn. The zip
holds one page and its pictures; the page saves the answers to a file for
`merge`.
"""
from __future__ import annotations

import html
import io
import json
import sys
import zipfile
from pathlib import Path

from comics import HERO, WORK, drawn, load, marker, problems, save


def dialogue(panels: list, none: str) -> str:
    lines = []
    for boxes in panels:
        said = [f"{b['who']}: {b['text']}" if b["who"] else b["text"] for b in boxes]
        lines.append(f"<li>{html.escape(' / '.join(said)) or '(no words)'}</li>")
    return f"<ol>{''.join(lines)}</ol>" if lines else f"<p>{none}</p>"


PAGE = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>Caption review: @TITLE@</title>
<style>
:root { color-scheme: light dark; }
body { font: 1.05rem/1.5 system-ui, sans-serif; max-width: 62rem; margin: 0 auto; padding: 1rem 1rem 6rem; }
section { border-top: 2px solid; margin-top: 2.5rem; padding-top: .5rem; }
img { max-width: 100%; height: auto; display: block; }
.near { display: flex; flex-wrap: wrap; gap: 1rem; } .near figure { flex: 1 1 18rem; max-width: 28rem; margin: 0; }
textarea { width: 100%; box-sizing: border-box; font: inherit; padding: .4rem; }
fieldset { margin: .8rem 0; } label { margin-right: 1.2rem; } label.block { display: block; margin-top: .8rem; font-weight: 600; }
.bar { position: fixed; bottom: 0; left: 0; right: 0; padding: .6rem 1rem; background: Canvas; border-top: 2px solid; }
button { font: inherit; padding: .4rem 1rem; }
</style></head><body>
<h1>Caption review: @TITLE@</h1>
<p>These captions will be spoken to blind players when a comic panel has no words. Please check that each one says what the picture shows.</p>
<ul>
<li>Names in braces, such as {leader}, stand for the player's own heroes. The people pictured are only stand-ins, so captions should not mention a hero's looks, clothes, weapon or gender.</li>
<li>Fix a caption by editing it. Keep the braces around names.</li>
<li>Good captions are short: who, what they are doing or feeling, and where, if it has changed.</li>
<li>Your answers are kept in this browser as you go. When you finish, or want to stop, press Save answers at the end of the page and send back the file it downloads.</li>
</ul>
<main>@ENTRIES@</main>
<div class="bar"><button id="save" type="button">Save answers</button> <span id="count"></span></div>
<script>
const KEY = "caption-review-@CAMPAIGN@";
const all = [...document.querySelectorAll("section[data-mark]")];
let kept = {};
try { kept = JSON.parse(localStorage.getItem(KEY)) || {}; } catch (e) {}
const read = s => ({ id: s.dataset.id, verdict: (s.querySelector("input:checked") || {}).value || null,
  caption: s.querySelector(".caption").value.trim(), notes: s.querySelector(".notes").value.trim() });
const answers = () => Object.fromEntries(all.map(s => [s.dataset.mark, read(s)]));
const count = () => { document.getElementById("count").textContent =
  all.filter(s => s.querySelector("input:checked")).length + " of " + all.length + " answered"; };
for (const s of all) {
  const k = kept[s.dataset.mark];
  if (k) {
    s.querySelector(".caption").value = k.caption; s.querySelector(".notes").value = k.notes;
    const r = k.verdict && s.querySelector(`input[value="${k.verdict}"]`); if (r) r.checked = true;
  }
}
document.addEventListener("input", () => { try { localStorage.setItem(KEY, JSON.stringify(answers())); } catch (e) {} count(); });
document.getElementById("save").addEventListener("click", () => {
  const a = document.createElement("a");
  a.href = URL.createObjectURL(new Blob([JSON.stringify({ campaign: "@CAMPAIGN@", answers: answers() }, null, 1)], { type: "application/json" }));
  a.download = "@CAMPAIGN@-answers.json"; a.click();
});
count();
</script></body></html>
"""


def entry_html(n: int, mark: str, e: dict, p: dict) -> str:
    i = p["id"]
    named = {f"{{{marker(s)}}}": s["x"] for s in p["slots"] if s["role"] and f"{{{marker(s)}}}" in e["caption"]}
    order = ", ".join(sorted(named, key=named.get))
    near = "".join(f'<figure><img src="images/{i}_{k}.jpg" alt="The panel {w}" loading="lazy"><figcaption>The panel {w}</figcaption></figure>'
                   for k, w, has in (("prev", "before", p["hasPrev"]), ("next", "after", p["hasNext"])) if has)
    verdicts = "".join(f'<label><input type="radio" name="v{i}" value="{v}"> {v.capitalize()}</label>' for v in ("correct", "wrong", "unsure"))
    return f"""<section data-mark="{mark}" data-id="{i}"><h2>Panel {n}</h2>
<p>From {html.escape(e['effect'])}, panel {p['index'] + 1} of {p['count']}.</p>
<img src="images/{i}.jpg" alt="The panel to check">
{f'<p>Named in the caption, from left to right: {order}.</p>' if order else ''}
{f"<p>In doubt: {html.escape(e['doubt']['why'])}.</p>" if e.get('doubt') else ''}
<label class="block" for="c{i}">Caption for panel {n}</label><textarea id="c{i}" class="caption" rows="3">{html.escape(e['caption'])}</textarea>
<fieldset><legend>Was the original caption right?</legend>{verdicts}</fieldset>
<label class="block" for="n{i}">Notes for panel {n}</label><textarea id="n{i}" class="notes" rows="2"></textarea>
<h3>Around it</h3><div class="near">{near}</div>
<h4>Words in the panels before</h4>{dialogue(p['before'], 'None: this panel comes first.')}
<h4>Words in the panels after</h4>{dialogue(p['after'], 'None: this panel comes last.')}
</section>"""


def pack(source: str, out: Path, which: str) -> int:
    from PIL import Image

    entries, panels, folder = load(source), drawn(source), WORK / source / "panels"
    chosen = [(k, e) for n, (k, e) in enumerate(entries.items())
              if k in panels and (which == "all" or n % 10 == 0 or (e.get("doubt") or {}).get("kind") == "story")]
    body, bad = [], 0
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for n, (key, e) in enumerate(chosen, 1):
            p = panels[key]
            for why in problems(e["caption"], p):
                bad += 1
                print(f"{p['id']}: {why}")
            for suffix, has in (("", True), ("_prev", p["hasPrev"]), ("_next", p["hasNext"])):
                if has:
                    jpg = io.BytesIO()
                    Image.open(folder / f"{p['id']}{suffix}.png").convert("RGB").save(jpg, "JPEG", quality=88)
                    z.writestr(f"images/{p['id']}{suffix}.jpg", jpg.getvalue(), zipfile.ZIP_STORED)
            body.append(entry_html(n, key, e, p))
        page = PAGE.replace("@TITLE@", source.replace("villain_", "").capitalize()).replace("@CAMPAIGN@", source)
        z.writestr("review.html", page.replace("@ENTRIES@", "\n".join(body)))
    print(f"{len(chosen)} of {len(entries)} captions packed into {out}, {bad} to look at")
    return 0


def merge(campaign: str, answers: Path) -> int:
    entries = load(campaign)
    given = json.loads(answers.read_text("utf-8"))
    if given["campaign"] != campaign:
        raise SystemExit(f"these answers are for {given['campaign']}")
    tally: dict[str, int] = {}
    for mark, a in given["answers"].items():
        e = entries.get(mark)
        if e is None:
            print(f"{a['id']}: no such caption any more")
            continue
        edited = bool(a["caption"]) and a["caption"] != e["caption"]
        strange = set(HERO.findall(a["caption"])) - set(HERO.findall(e["caption"]))
        # A note is a question or a doubt, whatever the verdict beside it: someone has to decide.
        if a["notes"] or a["verdict"] == "unsure" or strange or (a["verdict"] == "wrong" and not edited):
            status = "held"
            print(f"{a['id']} held, {a['verdict']}: {e['caption']}")
            if edited:
                print(f"  suggested: {a['caption']}")
                e["suggested"] = a["caption"]
            if a["notes"]:
                print(f"  note: {a['notes']}")
                e["reviewer"] = a["notes"]
        elif a["verdict"] or edited:
            status = "reviewed"
            if edited:
                print(f"{a['id']}: {e['caption']}\n  now: {a['caption']}")
                e["caption"] = a["caption"]
        else:
            status = e["status"]
        e["status"] = status
        tally[status] = tally.get(status, 0) + 1
    save(campaign, entries)
    print(", ".join(f"{n} {s}" for s, n in tally.items()))
    return 0


def main() -> int:
    sys.stdout.reconfigure(encoding="utf-8")
    step, *rest = sys.argv[1:] or [""]
    if step == "pack" and len(rest) in (2, 3) and rest[2:] in ([], ["all"], ["doubts"]):
        return pack(rest[0], Path(rest[1]), rest[2] if len(rest) == 3 else "all")
    if step == "merge" and len(rest) == 2:
        return merge(rest[0], Path(rest[1]))
    print(__doc__)
    return 1


if __name__ == "__main__":
    sys.exit(main())
