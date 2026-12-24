//! config.json vmArgs patching. The game's packr-style shim reads this file to
//! boot the JVM; adding the agent args there makes the game's own launcher
//! load the mod, with no separate loader executable.
//!
//! The rules are deploy.ps1's, so that either can follow the other: the game's
//! own file is kept as config.json.bak, and that copy is only ever taken of a
//! file without the mod's args. A game update that replaces config.json leaves
//! an older copy beside it, which must never be put back over the newer file.

use std::fs;
use std::path::{Path, PathBuf};

use serde_json::Value;

use super::install::ensure_writable;
use super::paths::{LAUNCHER_BACKUP, LAUNCHER_JSON};

// Paths inside the args are relative to the game dir, which is the shim's cwd.
// The same four, in the same order, as deploy.ps1.
pub const MOD_VM_ARGS: &[&str] = &[
    "-javaagent:mods/wildermouth/wm-host-all.jar",
    "-Dwm.module=mods/wildermouth/wm-module.jar",
    "-Dwm.log=mods/wildermouth/wildermouth.log",
    "-Djna.library.path=mods/wildermouth",
];

/// Any arg pointing into the mod dir counts as ours, so a re-patch also sweeps
/// stale variants (a hand-edited path, an older arg set).
fn is_mod_arg(value: &Value) -> bool {
    value
        .as_str()
        .is_some_and(|s| s.replace('\\', "/").contains("mods/wildermouth"))
}

/// Whether config.json can be read and patched, asked before anything is written.
pub fn check(game_dir: &Path) -> Result<(), String> {
    vm_args_mut(&mut read(&game_dir.join(LAUNCHER_JSON))?).map(|_| ())
}

/// Whether config.json carries every arg the mod needs: false after a game
/// update or a Steam file check has put the game's own file back.
pub fn is_patched(game_dir: &Path) -> bool {
    let Ok(root) = read(&game_dir.join(LAUNCHER_JSON)) else {
        return false;
    };
    MOD_VM_ARGS.iter().all(|wanted| {
        root["vmArgs"]
            .as_array()
            .is_some_and(|args| args.iter().any(|v| v.as_str() == Some(wanted)))
    })
}

/// Whether config.json carries any arg of the mod's.
pub fn has_mod_args(game_dir: &Path) -> bool {
    read(&game_dir.join(LAUNCHER_JSON)).is_ok_and(|root| carries_mod_args(&root))
}

/// Add the mod's vmArgs to config.json, keeping every other arg and field, and
/// the game's own file as config.json.bak. Idempotent: existing mod args are
/// replaced, not duplicated.
pub fn patch(game_dir: &Path) -> Result<(), String> {
    let path = game_dir.join(LAUNCHER_JSON);
    let backup = game_dir.join(LAUNCHER_BACKUP);
    let mut root = read(&path)?;
    let patched = carries_mod_args(&root);
    strip(&mut root)?;
    if !patched {
        ensure_writable(&backup)?;
        fs::copy(&path, &backup)
            .map_err(|e| format!("Failed to back up {}: {e}", path.display()))?;
        // fs::copy carries the read-only attribute along.
        ensure_writable(&backup)?;
    } else if !backup.exists() {
        // The original is gone; deploy.ps1 patches from this copy, so it has to be there.
        write(&backup, &root)?;
    }
    vm_args_mut(&mut root)?.extend(MOD_VM_ARGS.iter().map(|arg| Value::from(*arg)));
    write(&path, &root)
}

/// Take the mod's vmArgs out of config.json. The backup is put back, byte for
/// byte, only where it says the same as the file without them; otherwise the
/// file has changed since, and just loses the args. Without any (the game was
/// updated), the file is not touched. The backup is gone afterwards.
pub fn unpatch(game_dir: &Path) -> Result<(), String> {
    let path = game_dir.join(LAUNCHER_JSON);
    let backup = game_dir.join(LAUNCHER_BACKUP);
    let original = read(&backup).ok().filter(|root| !carries_mod_args(root));
    match read(&path) {
        Ok(mut root) => {
            if carries_mod_args(&root) {
                strip(&mut root)?;
                if original.as_ref() == Some(&root) {
                    restore(&backup, &path)?;
                } else {
                    write(&path, &root)?;
                }
            }
        }
        // Missing or unreadable: the game cannot start from it either way.
        Err(_) if original.is_some() => restore(&backup, &path)?,
        Err(_) if !path.exists() => {}
        Err(e) => return Err(e),
    }
    if backup.exists() {
        ensure_writable(&backup)?;
        fs::remove_file(&backup)
            .map_err(|e| format!("Failed to remove {}: {e}", backup.display()))?;
    }
    Ok(())
}

fn carries_mod_args(root: &Value) -> bool {
    root["vmArgs"]
        .as_array()
        .is_some_and(|args| args.iter().any(is_mod_arg))
}

fn strip(root: &mut Value) -> Result<(), String> {
    vm_args_mut(root)?.retain(|v| !is_mod_arg(v));
    Ok(())
}

fn vm_args_mut(root: &mut Value) -> Result<&mut Vec<Value>, String> {
    let obj = root
        .as_object_mut()
        .ok_or_else(|| format!("{LAUNCHER_JSON} is not a JSON object"))?;
    obj.entry("vmArgs")
        .or_insert_with(|| Value::Array(Vec::new()))
        .as_array_mut()
        .ok_or_else(|| format!("vmArgs in {LAUNCHER_JSON} is not an array"))
}

fn read(path: &Path) -> Result<Value, String> {
    let text =
        fs::read_to_string(path).map_err(|e| format!("Failed to read {}: {e}", path.display()))?;
    serde_json::from_str(text.trim_start_matches('\u{feff}'))
        .map_err(|e| format!("Invalid JSON in {}: {e}", path.display()))
}

fn restore(backup: &Path, path: &Path) -> Result<(), String> {
    let bytes =
        fs::read(backup).map_err(|e| format!("Failed to read {}: {e}", backup.display()))?;
    replace(path, &bytes)
}

/// Written without a UTF-8 BOM: the shim's JSON parser rejects one and exits
/// silently, leaving the game unable to start.
fn write(path: &Path, root: &Value) -> Result<(), String> {
    let json = serde_json::to_string_pretty(root)
        .map_err(|e| format!("Failed to serialize {}: {e}", path.display()))?;
    replace(path, format!("{json}\n").as_bytes())
}

/// Whole or not at all: half a config.json is a game that does not start.
fn replace(path: &Path, bytes: &[u8]) -> Result<(), String> {
    let mut name = path.as_os_str().to_owned();
    name.push(".tmp");
    let tmp = PathBuf::from(name);
    ensure_writable(path)?;
    fs::write(&tmp, bytes)
        .and_then(|()| fs::rename(&tmp, path))
        .map_err(|e| {
            let _ = fs::remove_file(&tmp);
            format!("Failed to write {}: {e}", path.display())
        })
}

#[cfg(test)]
mod tests {
    use super::*;

    // As the game ships it: tabs, CRLF, no newline at the end.
    const SHIPPED_JSON: &str = "{\r\n  \"classPath\": [\r\n    \"wildermyth.jar\"\r\n  ],\r\n  \"mainClass\": \"com.worldwalkergames.legacy.LegacyDesktop\",\r\n  \"vmArgs\": [\r\n  \t\"-Xmx2g\"\r\n  ]\r\n}";
    // As a later version of the game might.
    const UPDATED_JSON: &str = r#"{"classPath": ["wildermyth.jar", "more.jar"], "vmArgs": ["-Xmx4g"]}"#;

    fn game_dir_with(json: &str) -> tempfile::TempDir {
        let dir = tempfile::tempdir().unwrap();
        fs::write(dir.path().join(LAUNCHER_JSON), json).unwrap();
        dir
    }

    fn text(dir: &Path, name: &str) -> String {
        fs::read_to_string(dir.join(name)).unwrap()
    }

    fn vm_args(dir: &Path) -> Vec<String> {
        let root = read(&dir.join(LAUNCHER_JSON)).unwrap();
        root["vmArgs"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v.as_str().unwrap().to_string())
            .collect()
    }

    #[test]
    fn patch_appends_mod_args_and_keeps_the_original() {
        let dir = game_dir_with(SHIPPED_JSON);
        assert!(!is_patched(dir.path()));
        patch(dir.path()).unwrap();
        let args = vm_args(dir.path());
        assert_eq!(args[0], "-Xmx2g");
        assert_eq!(&args[1..], MOD_VM_ARGS);
        assert!(is_patched(dir.path()));
        assert_eq!(text(dir.path(), LAUNCHER_BACKUP), SHIPPED_JSON);
    }

    #[test]
    fn patch_is_idempotent_and_sweeps_stale_variants() {
        let dir = game_dir_with(
            r#"{"vmArgs": ["-Xmx2G", "-javaagent:mods\\wildermouth\\old-name.jar"]}"#,
        );
        assert!(!is_patched(dir.path()));
        patch(dir.path()).unwrap();
        patch(dir.path()).unwrap();
        let args = vm_args(dir.path());
        assert_eq!(args[0], "-Xmx2G");
        assert_eq!(&args[1..], MOD_VM_ARGS);
    }

    #[test]
    fn a_second_patch_keeps_the_first_backup() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        patch(dir.path()).unwrap();
        assert_eq!(text(dir.path(), LAUNCHER_BACKUP), SHIPPED_JSON);
    }

    #[test]
    fn patch_after_a_game_update_backs_up_the_new_file() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        fs::write(dir.path().join(LAUNCHER_JSON), UPDATED_JSON).unwrap();
        patch(dir.path()).unwrap();
        assert_eq!(vm_args(dir.path())[0], "-Xmx4g");
        assert_eq!(text(dir.path(), LAUNCHER_BACKUP), UPDATED_JSON);
        unpatch(dir.path()).unwrap();
        assert_eq!(text(dir.path(), LAUNCHER_JSON), UPDATED_JSON);
    }

    #[test]
    fn patching_a_patched_file_without_backup_makes_a_clean_one() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        fs::remove_file(dir.path().join(LAUNCHER_BACKUP)).unwrap();
        patch(dir.path()).unwrap();
        let backup = read(&dir.path().join(LAUNCHER_BACKUP)).unwrap();
        assert_eq!(backup, serde_json::from_str::<Value>(SHIPPED_JSON).unwrap());
    }

    #[test]
    fn patch_preserves_field_order_and_writes_no_bom() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        let bytes = fs::read(dir.path().join(LAUNCHER_JSON)).unwrap();
        assert_ne!(&bytes[..3], [0xEF, 0xBB, 0xBF]);
        let text = String::from_utf8(bytes).unwrap();
        let order: Vec<usize> = ["classPath", "mainClass", "vmArgs"]
            .iter()
            .map(|key| text.find(key).unwrap())
            .collect();
        assert!(order.windows(2).all(|w| w[0] < w[1]));
    }

    #[test]
    fn patch_tolerates_a_bom_left_by_another_tool() {
        let dir = game_dir_with(&format!("\u{feff}{SHIPPED_JSON}"));
        patch(dir.path()).unwrap();
        assert!(is_patched(dir.path()));
        assert!(text(dir.path(), LAUNCHER_JSON).starts_with('{'));
    }

    #[test]
    fn patch_creates_vm_args_when_absent() {
        let dir = game_dir_with(r#"{"classPath": []}"#);
        patch(dir.path()).unwrap();
        assert_eq!(vm_args(dir.path()), MOD_VM_ARGS);
    }

    #[test]
    fn patch_writes_over_a_read_only_file() {
        let dir = game_dir_with(SHIPPED_JSON);
        let path = dir.path().join(LAUNCHER_JSON);
        let mut permissions = fs::metadata(&path).unwrap().permissions();
        permissions.set_readonly(true);
        fs::set_permissions(&path, permissions).unwrap();
        patch(dir.path()).unwrap();
        assert!(is_patched(dir.path()));
        unpatch(dir.path()).unwrap();
        assert_eq!(text(dir.path(), LAUNCHER_JSON), SHIPPED_JSON);
    }

    #[test]
    fn unpatch_restores_the_original_bytes() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        unpatch(dir.path()).unwrap();
        assert_eq!(text(dir.path(), LAUNCHER_JSON), SHIPPED_JSON);
        assert!(!dir.path().join(LAUNCHER_BACKUP).exists());
    }

    #[test]
    fn unpatch_after_a_game_update_leaves_the_new_file() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        fs::write(dir.path().join(LAUNCHER_JSON), UPDATED_JSON).unwrap();
        unpatch(dir.path()).unwrap();
        assert_eq!(text(dir.path(), LAUNCHER_JSON), UPDATED_JSON);
        assert!(!dir.path().join(LAUNCHER_BACKUP).exists());
    }

    #[test]
    fn unpatch_keeps_what_the_player_changed_since() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        let edited = text(dir.path(), LAUNCHER_JSON).replace("-Xmx2g", "-Xmx6g");
        fs::write(dir.path().join(LAUNCHER_JSON), edited).unwrap();
        unpatch(dir.path()).unwrap();
        assert_eq!(vm_args(dir.path()), vec!["-Xmx6g"]);
    }

    #[test]
    fn unpatch_without_backup_strips_the_args() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        fs::remove_file(dir.path().join(LAUNCHER_BACKUP)).unwrap();
        unpatch(dir.path()).unwrap();
        assert_eq!(vm_args(dir.path()), vec!["-Xmx2g"]);
    }

    #[test]
    fn unpatch_restores_over_a_broken_file() {
        let dir = game_dir_with(SHIPPED_JSON);
        patch(dir.path()).unwrap();
        fs::write(dir.path().join(LAUNCHER_JSON), "{half").unwrap();
        unpatch(dir.path()).unwrap();
        assert_eq!(text(dir.path(), LAUNCHER_JSON), SHIPPED_JSON);
    }

    #[test]
    fn unpatch_without_launcher_json_is_ok() {
        let dir = tempfile::tempdir().unwrap();
        assert!(unpatch(dir.path()).is_ok());
    }

    #[test]
    fn patch_rejects_invalid_json_and_leaves_it() {
        let dir = game_dir_with("{not json");
        assert!(check(dir.path()).is_err());
        assert!(patch(dir.path()).is_err());
        assert_eq!(text(dir.path(), LAUNCHER_JSON), "{not json");
        assert!(!dir.path().join(LAUNCHER_BACKUP).exists());
    }
}
