use std::path::{Path, PathBuf};

// The full release list, newest first: one call serves both the latest-version
// lookup and the per-version release notes shown after an update.
pub const GITHUB_RELEASES_URL: &str =
    "https://api.github.com/repos/amerikrainian/wildermouth/releases?per_page=100";
// The zip build_release.ps1 writes, from modVersion in gradle.properties.
pub const MOD_ZIP_PREFIX: &str = "Wildermouth-v";
pub const MOD_ZIP_SUFFIX: &str = ".zip";
pub const GAME_EXES: &[&str] = &["wildermyth.exe"];
// wildermyth.exe is a packr-style shim that reads config.json to boot the JVM;
// the installer patches its vmArgs so the game's own launcher loads the agent.
pub const LAUNCHER_JSON: &str = "config.json";
/// The game's own config.json: the copy deploy.ps1 keeps, and patches from.
pub const LAUNCHER_BACKUP: &str = "config.json.bak";
// config.json is a common name, so the game's jar has to be there too.
pub const GAME_JAR: &str = "wildermyth.jar";
/// The game's own folder of mods, its built-in ones among them.
pub const GAME_MODS_REL: &str = "mods";
pub const MOD_DIR_REL: &str = "mods/wildermouth";
pub const AGENT_JAR_REL: &str = "mods/wildermouth/wm-host-all.jar";
pub const MODULE_JAR_REL: &str = "mods/wildermouth/wm-module.jar";
pub const PRISM_DLL_REL: &str = "mods/wildermouth/prism.dll";
pub const MANIFEST_REL: &str = "mods/wildermouth/install.json";
pub const BACKUPS_REL: &str = "mods/wildermouth/backups";
/// Written by the mod as it plays them. The player's own are in sounds-custom.
pub const GENERATED_DIRS: &[&str] = &["mods/wildermouth/sounds", "mods/wildermouth/sounds-muffled"];

pub fn manifest_path(game_dir: &Path) -> PathBuf {
    game_dir.join(MANIFEST_REL)
}

pub fn normalize_rel(path: &str) -> String {
    path.replace('\\', "/").trim_start_matches("./").to_string()
}

/// Whether a normalized path lies in the mod's own folder.
pub fn is_mod_file(rel: &str) -> bool {
    rel.to_lowercase()
        .strip_prefix(MOD_DIR_REL)
        .is_some_and(|rest| rest.starts_with('/'))
}

pub fn required_mod_files() -> &'static [&'static str] {
    &[AGENT_JAR_REL, MODULE_JAR_REL, PRISM_DLL_REL]
}
