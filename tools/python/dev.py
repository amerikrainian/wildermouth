"""Drive the dev server (run-dev.ps1) from the command line.

    uv run --no-project python tools/python/dev.py <step> [<step> ...]

Steps run in order in one call, each printing its answer:
    gui | actors | buffers | sounds | events | log | module | reload | health | shot
    speech            what was spoken since the last `speech` (cursor kept in game/dev-cursor)
    in:VERB[*N]       press a key: up, enter, ctrl+up, type:abc, an action id (nav.DOWN)
    nav:NAME          a navigation action by name
    goto:NAME         walk the current group by the arrows until the focused line starts with NAME
    eval:JAVA         evaluate Java on the render thread; eval:@FILE reads a file
    game:JAVA         the same, with `d` the current screen's LegacyViewDependencies; game:@FILE too
    wait:JAVA         wait (30 s) until the boolean expression holds
    log:TEXT          log lines holding TEXT
    quiet             drop what was spoken so far
"""
from __future__ import annotations

import os
import sys
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

BASE = os.environ.get("WM_DEV_URL", "http://127.0.0.1:8772")
# A reload starts the eval session over, so the game's handle is declared again each time.
PRELUDE = """
Object live(Object o, Class<?> c, String n) throws Exception { var f = c.getDeclaredField(n); f.setAccessible(true); return f.get(o); }
var app = wm.contracts.Dispatcher.game();
var ui = live(app, app.getClass(), "ui");
var content = live(ui, com.worldwalkergames.legacy.ui.MainScreen.class, "content");
var d = (com.worldwalkergames.legacy.context.LegacyViewDependencies) live(content, com.worldwalkergames.legacy.ui.Screen.class, "dependencies");
"""
CURSOR = Path(__file__).resolve().parents[2] / "game" / "dev-cursor"


def call(path: str, body: str | None = None, timeout: float = 60) -> str:
    data = body.encode("utf-8") if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method="POST" if body is not None else "GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.read().decode("utf-8", "replace").rstrip()
    except urllib.error.HTTPError as e:
        return f"HTTP {e.code}: {e.read().decode('utf-8', 'replace')}"


def speech(show: bool = True) -> str:
    since = CURSOR.read_text().strip() if CURSOR.is_file() else "0"
    text = call(f"/speech?since={since}")
    head, _, rest = text.partition("\n")
    CURSOR.write_text(head.split(":", 1)[1].strip())
    return rest if show else ""


def focused() -> str:
    return next((l[2:] for l in call("/gui").splitlines() if l.startswith("> ")), "")


def goto(name: str) -> str:
    """Down the rows, trying the cells to the right of each."""
    if not any(l[2:].startswith(name) for l in call("/gui").splitlines() if l[:2] in ("> ", "  ")):
        return f"(no {name})"
    call("/input", "home")
    seen = ""
    for _ in range(80):
        at = row = focused()
        while not at.startswith(name):
            call("/input", "right")
            on = focused()
            if on == at:
                break
            at = on
        if at.startswith(name):
            return "> " + at[:120]
        while at != row:
            call("/input", "left")
            back = focused()
            if back == at:
                break
            at = back
        call("/input", "down")
        if focused() == seen == row:
            break
        seen = row
    return f"(no {name})"


def step(s: str) -> str:
    name, _, arg = s.partition(":")
    if name == "speech":
        return speech()
    if name == "quiet":
        return speech(False)
    if name == "in":
        verb, _, times = arg.partition("*")
        out = ""
        for _ in range(int(times or 1)):
            out = call("/input", verb)
        return out
    if name == "goto":
        return goto(arg)
    if name == "nav":
        return call("/nav", arg)
    if name == "eval":
        return call("/eval", Path(arg[1:]).read_text(encoding="utf-8") if arg.startswith("@") else arg, 120)
    if name == "game":
        code = Path(arg[1:]).read_text(encoding="utf-8") if arg.startswith("@") else arg
        out = call("/eval?speech=0", PRELUDE, 120)
        if "[compile]" in out or "[exception]" in out:
            return out
        return call("/eval", code, 120)
    if name == "wait":
        return call("/wait?timeout=30000", arg, 40)
    if name == "log":
        return call("/log?since=0" + (f"&grep={urllib.parse.quote(arg)}" if arg else ""))
    if name == "reload":
        return call("/reload", "")
    if name == "shot":
        return call("/screenshot")
    return call("/" + name)


def main() -> int:
    if len(sys.argv) < 2:
        print(__doc__)
        return 1
    sys.stdout.reconfigure(encoding="utf-8")
    for s in sys.argv[1:]:
        out = step(s)
        if out:
            print(f"## {s[:60]}\n{out}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
