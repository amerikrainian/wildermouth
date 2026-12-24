use std::fs;
use std::path::Path;

use super::install::ensure_writable;
use super::launcher;
use super::manifest::InstallManifest;
use super::paths;

/// Removes what deploy.ps1 -Remove does and what the manifest lists. The
/// player's own (settings.json, sounds-custom) and the log stay.
pub fn uninstall(game_dir: &Path, manifest: &InstallManifest) -> Result<(), String> {
    // First: a config.json still naming the agent jar once that is gone is a
    // game that cannot start, should anything below fail.
    launcher::unpatch(game_dir)?;

    for rel in manifest.installed_files.iter().rev() {
        let path = game_dir.join(rel);
        if path.exists() {
            ensure_writable(&path)?;
            fs::remove_file(&path)
                .map_err(|e| format!("Failed to remove {}: {e}", path.display()))?;
        }
        remove_empty_parents(game_dir, path.parent());
    }

    for (target_rel, backup_rel) in &manifest.backups {
        let backup = game_dir.join(backup_rel);
        if !backup.exists() {
            continue;
        }
        let target = game_dir.join(target_rel);
        if let Some(parent) = target.parent() {
            fs::create_dir_all(parent)
                .map_err(|e| format!("Failed to create restore parent: {e}"))?;
        }
        fs::copy(&backup, &target)
            .map_err(|e| format!("Failed to restore {}: {e}", target.display()))?;
        fs::remove_file(&backup)
            .map_err(|e| format!("Failed to remove backup {}: {e}", backup.display()))?;
        remove_empty_parents(game_dir, backup.parent());
    }

    for rel in paths::GENERATED_DIRS {
        let dir = game_dir.join(rel);
        if dir.is_dir() {
            fs::remove_dir_all(&dir)
                .map_err(|e| format!("Failed to remove {}: {e}", dir.display()))?;
        }
    }

    let manifest_path = paths::manifest_path(game_dir);
    if manifest_path.exists() {
        ensure_writable(&manifest_path)?;
        fs::remove_file(&manifest_path)
            .map_err(|e| format!("Failed to remove manifest: {e}"))?;
    }

    // The mod zip can carry directory entries with no files in them. The
    // manifest records files only, so the walk above never visits such a dir.
    // The mod's own folder alone: the rest of mods\ is the game's.
    remove_empty_dirs(&game_dir.join(paths::MOD_DIR_REL));
    Ok(())
}

/// Remove `root` and everything below it that is an empty directory, deepest first. A dir
/// holding any file survives, so this can never delete data.
fn remove_empty_dirs(root: &Path) {
    if !root.is_dir() {
        return;
    }
    if let Ok(entries) = fs::read_dir(root) {
        for entry in entries.flatten() {
            let path = entry.path();
            if path.is_dir() {
                remove_empty_dirs(&path);
            }
        }
    }
    let _ = fs::remove_dir(root);
}

/// Up to the game's own folders, which stay even when empty.
pub(crate) fn remove_empty_parents(game_dir: &Path, mut current: Option<&Path>) {
    while let Some(dir) = current {
        if dir == game_dir || dir == game_dir.join(paths::GAME_MODS_REL) {
            break;
        }
        match fs::remove_dir(dir) {
            Ok(_) => current = dir.parent(),
            Err(_) => break,
        }
    }
}
