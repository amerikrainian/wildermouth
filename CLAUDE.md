# Wildermouth: instructions for Claude Code

Wildermouth makes **Wildermyth** playable by blind users. Speech is the only interface: a silent failure, stale text or a missing fact is invisible to the player. Log failures, never swallow them.

## Game and environment

- Wildermyth 1.16, plain unobfuscated Java (libGDX, LWJGL3, scene2d). We compile against its jars directly (`gameDir` in `gradle.properties`); a game update shows up as build errors.
- `wildermyth.exe` is a packr-style shim that reads `config.json` (classPath, mainClass, vmArgs) and boots the **bundled Java 8**. Shipped bytecode is `--release 8`. The shim rejects a UTF-8 BOM.
- The dev loop runs under JDK 21 (`--add-exports=java.base/sun.util=ALL-UNNAMED`).
- Saves, options and logs are relative to the working directory. Test only in `game/sandbox`, a full copy of the game; never in the player's install, whose saves and achievements are real.
- `-Dwm.dev.dlc=1` (dev only, `devrepl`) marks the DLC as installed in the sandbox, where Steam is not running. It must never ship.

## Reference (gitignored)

- `game/src` client, `game/server` rules, `game/engine`: decompiled. Read the real code before guessing. `tools/python/decompile_game.py [--keep]` regenerates them after an update.

## Modules

- `contracts`: the permanent boundary. `core`: engine-free navigation, speech order, settings; unit-tested, reloadable. `host`: the `-javaagent`, Prism, dev server, module loader. `module`: every feature, reloadable. `devrepl`: JShell, never shipped.
- `installer/`: the player's installer (Rust, wxWidgets). It and `deploy.ps1` install the same files and patch `config.json` by the same rules: change both. `modVersion` names the release zip and is what the launch update check compares.

## Conventions

- **Read the game's model, not its pixels.** Names come from `GameStrings`, rules from the entity components, comics from `ComicPanel`, actions from `AbilityBar` and `PotentialAction`. `Blocks` and `ActorNodes` read layouts and are the fallback; a popup they read is logged once by class.
- Private game fields go through `Game.field(target, OwnerClass.class, "name")`.
- Actions go through the game's own path: `Actors.click`, the action bus, `ViewClientAPI`, or `VirtualPad` (a controller fed to the game's world input) for the board and the map.
- Few tab stops, and only for things that differ in kind. Short lines: name first, then state. Depth goes in the control buffer (`vt.details`).
- Every spoken string is in `module/src/main/resources/locale/en/ui.json`.
- Mission x runs right to left on screen; spoken coordinates count columns from the left and rows from the bottom.
- Positions are off by default.
- A comic panel without words is spoken from `locale/en/comics.json`, which `tools/comics` writes: see its README to caption new comics. Edit the captions there, not the table.
- Ctrl+X describes a look from `locale/en/looks.json`, which `tools/looks` writes: see its README. A new screen's nodes say what they are about with `vt.subject`.

## Dev loop

```
.\run-dev.ps1 -NoSpeech -Dlc          # launch the sandbox, dev server on 127.0.0.1:8772
gradle build
uv run --no-project python tools/python/dev.py reload gui speech in:down*3 goto:Name log:fail
```

`WM_UPDATE_URL` points the update check at another payload (a `file:` URL to `{"tag_name":"v9.9.9"}` works), `WM_INSTALLER_RELEASES_URL` the installer at another release list. `.\test-installer.ps1` runs its tests; `cargo run --example unelevated -- --cli` in `installer/` runs it without a UAC prompt, on `WILDERMYTH_DIR`.

`dev.py` documents its steps. After a change: build with all tests, reload, then check the live screen with `gui`, `speech` and `log:threw`.
