"""Regenerate the decompiled reference for the installed game version.

    uv run --no-project python tools/python/decompile_game.py [--keep]

Decompiles the game's three jars with Vineflower (third_party/vineflower.jar) and records the game
version, the Steam build id and the jars' hashes in game/version.json. All of game/ is gitignored.

    wildermyth.jar          -> game/src      the client: screens, widgets, rendering
    lib/server-1.0.jar      -> game/server   the rules: entities, abilities, campaign, missions
    lib/gameEngine-1.0.jar  -> game/engine   collections, signals, popup interfaces

--keep parks the current reference as game/<name>.prev first, for comparing after an update: the old
jars are gone the moment Steam updates, so the parked decompile is the only record of them.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import time
from datetime import datetime, timezone
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
GAME_REF = REPO / "game"
VINEFLOWER = REPO / "third_party" / "vineflower.jar"
STEAM_APP_ID = "763890"
JARS = {"src": "wildermyth.jar", "server": "lib/server-1.0.jar", "engine": "lib/gameEngine-1.0.jar"}


def game_dir() -> Path:
    """WM_GAME_DIR, else gameDir in gradle.properties: where the build finds the game."""
    env = os.environ.get("WM_GAME_DIR")
    if env:
        return Path(env)
    for line in (REPO / "gradle.properties").read_text(encoding="utf-8").splitlines():
        if line.startswith("gameDir="):
            return Path(line.split("=", 1)[1].strip())
    sys.exit("gameDir is not set in gradle.properties")


def steam_build_id(game: Path) -> str | None:
    manifest = game.parents[1] / f"appmanifest_{STEAM_APP_ID}.acf"
    if not manifest.is_file():
        return None
    m = re.search(r'"buildid"\s+"(\d+)"', manifest.read_text(encoding="utf-8", errors="replace"))
    return m.group(1) if m else None


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("--keep", action="store_true", help="park the current reference as *.prev first")
    args = ap.parse_args()

    game = game_dir()
    if not VINEFLOWER.is_file():
        sys.exit(f"missing: {VINEFLOWER} (https://github.com/Vineflower/vineflower/releases)")
    missing = [j for j in JARS.values() if not (game / j).is_file()]
    if missing:
        sys.exit(f"missing in {game}: {', '.join(missing)}")

    started = time.time()
    hashes = {}
    for name, jar in JARS.items():
        out = GAME_REF / name
        prev = GAME_REF / f"{name}.prev"
        if args.keep and out.is_dir():
            shutil.rmtree(prev, ignore_errors=True)
            out.rename(prev)
            print(f"parked {out} -> {prev}")
        shutil.rmtree(out, ignore_errors=True)
        out.mkdir(parents=True)
        result = subprocess.run(["java", "-Xmx4g", "-jar", str(VINEFLOWER), "-log=WARN", str(game / jar), str(out)],
                                capture_output=True, text=True, stdin=subprocess.DEVNULL)
        if result.returncode != 0:
            sys.stderr.write(result.stdout[-4000:] + result.stderr[-4000:])
            sys.exit(f"vineflower failed on {jar} with exit code {result.returncode}")
        hashes[jar] = hashlib.sha256((game / jar).read_bytes()).hexdigest()
        print(f"{jar}: {sum(1 for _ in out.rglob('*.java'))} files -> {out}")

    info = {
        "version": (game / "version.txt").read_text(encoding="utf-8").strip(),
        "steam_build_id": steam_build_id(game),
        "jar_sha256": hashes,
        "decompiled_at": datetime.now(timezone.utc).isoformat(),
    }
    (GAME_REF / "version.json").write_text(json.dumps(info, indent=2) + "\n", encoding="utf-8")
    print(f"version {info['version']}, build {info['steam_build_id']}, {time.time() - started:.0f} s")
    return 0


if __name__ == "__main__":
    sys.exit(main())
