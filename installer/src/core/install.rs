use std::collections::{HashMap, HashSet};
use std::fs;
use std::io::{Read, Seek};
use std::path::{Component, Path, PathBuf};

use semver::Version;
use sha2::{Digest, Sha256};
use time::OffsetDateTime;
use time::format_description::well_known::Rfc3339;
use zip::ZipArchive;

use super::detect::GameSource;
use super::github::Asset;
use super::launcher;
use super::manifest::{InstallManifest, ManifestRead, SUPPORTED_SCHEMA};
use super::paths;
use super::uninstall;

#[derive(Debug, Clone)]
pub enum InstallState {
    Fresh,
    Managed(InstallManifest),
    /// Installed by this installer, but the game no longer loads it: a file is
    /// gone, or a game update put its own config.json back. Says what is wrong.
    Broken(InstallManifest, String),
    Unmanaged,
    DamagedState(String),
}

pub fn classify_install(game_dir: &Path) -> InstallState {
    match InstallManifest::read(game_dir) {
        ManifestRead::Valid(manifest) => match install_problem(game_dir) {
            None => InstallState::Managed(manifest),
            Some(_) if !has_installed_mod_files(game_dir) => InstallState::Fresh,
            Some(problem) => InstallState::Broken(manifest, problem),
        },
        ManifestRead::Missing => {
            if has_installed_mod_files(game_dir) {
                InstallState::Unmanaged
            } else {
                InstallState::Fresh
            }
        }
        ManifestRead::Invalid(reason) => {
            if has_installed_mod_files(game_dir) {
                InstallState::DamagedState(reason)
            } else {
                InstallState::Fresh
            }
        }
    }
}

/// Whether anything of the mod is there to repair: its files, or a config.json
/// that still names them (a game that cannot start, when they were deleted by hand).
pub fn has_installed_mod_files(game_dir: &Path) -> bool {
    paths::required_mod_files()
        .iter()
        .any(|rel| game_dir.join(rel).exists())
        || launcher::has_mod_args(game_dir)
}

/// What keeps the game from loading the mod, or None.
fn install_problem(game_dir: &Path) -> Option<String> {
    for rel in paths::required_mod_files() {
        if !game_dir.join(rel).exists() {
            return Some(format!("{rel} is missing"));
        }
    }
    if !launcher::is_patched(game_dir) {
        return Some(format!("{} does not load the mod", paths::LAUNCHER_JSON));
    }
    None
}

pub fn installed_version(state: &InstallState) -> Option<Version> {
    match state {
        InstallState::Managed(manifest) | InstallState::Broken(manifest, _) => {
            Version::parse(&manifest.mod_version).ok()
        }
        _ => None,
    }
}

/// Whether an install in working order is of the asset's version or later.
pub fn is_up_to_date(state: &InstallState, asset: &Asset) -> bool {
    matches!(state, InstallState::Managed(_))
        && match (
            installed_version(state),
            asset.version().and_then(|v| Version::parse(&v).ok()),
        ) {
            (Some(installed), Some(latest)) => installed >= latest,
            _ => false,
        }
}

pub fn verify_sha256(path: &Path, expected: &str) -> Result<(), String> {
    let actual = sha256_file(path)?;
    if !actual.eq_ignore_ascii_case(expected) {
        return Err(format!(
            "Downloaded zip digest mismatch. Expected {expected}, got {actual}."
        ));
    }
    Ok(())
}

/// Clear the read-only attribute so the file can be overwritten or removed.
/// Windows refuses both on a read-only file even for an elevated process
/// (e.g. a jar extracted read-only by a manual unzip).
pub fn ensure_writable(path: &Path) -> Result<(), String> {
    let Ok(metadata) = fs::metadata(path) else {
        return Ok(());
    };
    let mut permissions = metadata.permissions();
    if permissions.readonly() {
        permissions.set_readonly(false);
        fs::set_permissions(path, permissions).map_err(|e| {
            format!(
                "Failed to clear the read-only attribute on {}: {e}",
                path.display()
            )
        })?;
    }
    Ok(())
}

pub fn sha256_file(path: &Path) -> Result<String, String> {
    let mut file =
        fs::File::open(path).map_err(|e| format!("Failed to open file for hashing: {e}"))?;
    let mut hasher = Sha256::new();
    let mut buffer = [0u8; 81920];
    loop {
        let read = file
            .read(&mut buffer)
            .map_err(|e| format!("Failed to read file for hashing: {e}"))?;
        if read == 0 {
            break;
        }
        hasher.update(&buffer[..read]);
    }
    let digest = hasher.finalize();
    Ok(digest.iter().map(|b| format!("{b:02x}")).collect())
}

pub fn install_from_zip(
    zip_path: &Path,
    game_dir: &Path,
    source: &GameSource,
    asset: &Asset,
    prior_state: &InstallState,
) -> Result<InstallManifest, String> {
    let version = asset
        .version()
        .ok_or_else(|| format!("Release asset name is not a mod zip: {}", asset.name))?;
    let prior_manifest = match prior_state {
        InstallState::Managed(manifest) | InstallState::Broken(manifest, _) => Some(manifest),
        _ => None,
    };
    // Before anything is written: without a config.json to patch there is no install.
    launcher::check(game_dir)?;
    let mut backups = prior_manifest
        .map(|m| m.backups.clone())
        .unwrap_or_else(HashMap::new);
    let prior_owned: HashSet<String> = prior_manifest
        .map(|m| m.installed_files.iter().cloned().collect())
        .unwrap_or_default();
    let backup_stamp = backup_stamp()?;
    let mut installed_files = Vec::new();

    let file = fs::File::open(zip_path).map_err(|e| format!("Failed to open zip: {e}"))?;
    let mut archive = ZipArchive::new(file).map_err(|e| format!("Failed to read zip: {e}"))?;
    extract_archive(
        &mut archive,
        game_dir,
        &prior_owned,
        &mut backups,
        &backup_stamp,
        &mut installed_files,
    )?;

    prune_orphans(game_dir, &prior_owned, &installed_files, &mut backups)?;

    // Patched in place, not shipped in the zip, and it keeps its own backup.
    launcher::patch(game_dir)?;

    let sha256 = asset.sha256_digest().or_else(|| sha256_file(zip_path).ok());
    let manifest = InstallManifest {
        schema_version: SUPPORTED_SCHEMA,
        mod_version: version,
        installed_at: OffsetDateTime::now_utc()
            .format(&Rfc3339)
            .unwrap_or_else(|_| "unknown".to_string()),
        source: source.as_manifest_str().to_string(),
        release_asset: asset.name.clone(),
        sha256,
        installed_files,
        backups,
    };
    manifest.write(game_dir)?;
    Ok(manifest)
}

/// Remove files the prior install owned that the new zip no longer ships, so an
/// upgrade never strands a stale file. A file the prior install had backed up
/// (it overwrote something pre-existing) is restored from that backup instead,
/// the same as uninstall would.
fn prune_orphans(
    game_dir: &Path,
    prior_owned: &HashSet<String>,
    installed_files: &[String],
    backups: &mut HashMap<String, String>,
) -> Result<(), String> {
    let current: HashSet<&String> = installed_files.iter().collect();
    for rel in prior_owned {
        if current.contains(rel) {
            continue;
        }
        let target = game_dir.join(rel);
        ensure_writable(&target)?;
        if let Some(backup_rel) = backups.remove(rel) {
            let backup = game_dir.join(&backup_rel);
            if backup.exists() {
                fs::copy(&backup, &target)
                    .map_err(|e| format!("Failed to restore {}: {e}", target.display()))?;
                fs::remove_file(&backup)
                    .map_err(|e| format!("Failed to remove backup {}: {e}", backup.display()))?;
                uninstall::remove_empty_parents(game_dir, backup.parent());
                continue;
            }
        }
        if target.exists() {
            fs::remove_file(&target)
                .map_err(|e| format!("Failed to remove {}: {e}", target.display()))?;
            uninstall::remove_empty_parents(game_dir, target.parent());
        }
    }
    Ok(())
}

fn extract_archive<R: Read + Seek>(
    archive: &mut ZipArchive<R>,
    game_dir: &Path,
    prior_owned: &HashSet<String>,
    backups: &mut HashMap<String, String>,
    backup_stamp: &str,
    installed_files: &mut Vec<String>,
) -> Result<(), String> {
    for i in 0..archive.len() {
        let mut entry = archive
            .by_index(i)
            .map_err(|e| format!("Failed to read zip entry: {e}"))?;
        let raw_name = entry.name().to_string();
        let Some(rel) = safe_zip_entry_name(&raw_name) else {
            return Err(format!("Unsafe zip entry path: {raw_name}"));
        };
        if rel.as_os_str().is_empty() {
            continue;
        }
        let dest = game_dir.join(&rel);
        if entry.is_dir() {
            fs::create_dir_all(&dest)
                .map_err(|e| format!("Failed to create directory {}: {e}", dest.display()))?;
            continue;
        }

        let rel_key = paths::normalize_rel(rel.to_string_lossy().as_ref());
        // What is in the mod's own folder is an earlier copy of the mod
        // (deploy.ps1's, an unzip by hand), not something to bring back.
        if dest.exists()
            && !paths::is_mod_file(&rel_key)
            && !prior_owned.contains(&rel_key)
            && !backups.contains_key(&rel_key)
        {
            backup_file(game_dir, &rel_key, backups, backup_stamp)?;
        }

        if let Some(parent) = dest.parent() {
            fs::create_dir_all(parent)
                .map_err(|e| format!("Failed to create parent directory: {e}"))?;
        }
        ensure_writable(&dest)?;
        let mut output = fs::File::create(&dest)
            .map_err(|e| format!("Failed to create {}: {e}", dest.display()))?;
        std::io::copy(&mut entry, &mut output)
            .map_err(|e| format!("Failed to write {}: {e}", dest.display()))?;
        installed_files.push(rel_key);
    }
    Ok(())
}

fn backup_file(
    game_dir: &Path,
    rel_key: &str,
    backups: &mut HashMap<String, String>,
    backup_stamp: &str,
) -> Result<(), String> {
    let src = game_dir.join(rel_key);
    if !src.exists() {
        return Ok(());
    }
    let backup_rel = paths::normalize_rel(
        Path::new(paths::BACKUPS_REL)
            .join(backup_stamp)
            .join(rel_key)
            .to_string_lossy()
            .as_ref(),
    );
    let backup_abs = game_dir.join(&backup_rel);
    if let Some(parent) = backup_abs.parent() {
        fs::create_dir_all(parent)
            .map_err(|e| format!("Failed to create backup directory: {e}"))?;
    }
    fs::copy(&src, &backup_abs).map_err(|e| format!("Failed to back up {}: {e}", src.display()))?;
    // fs::copy carries the read-only attribute onto the backup, which would
    // block removing it on uninstall.
    ensure_writable(&backup_abs)?;
    backups.insert(rel_key.to_string(), backup_rel);
    Ok(())
}

fn backup_stamp() -> Result<String, String> {
    let now = OffsetDateTime::now_utc()
        .format(&Rfc3339)
        .map_err(|e| format!("Failed to format backup timestamp: {e}"))?;
    Ok(now
        .replace(':', "")
        .replace('-', "")
        .replace('T', "_")
        .replace('Z', "Z"))
}

pub fn temp_session_dir() -> PathBuf {
    let nanos = std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(0);
    std::env::temp_dir()
        .join("WildermouthInstaller")
        .join(format!("{}-{nanos}", std::process::id()))
}

pub fn safe_zip_entry_name(name: &str) -> Option<PathBuf> {
    let normalized = name.replace('\\', "/");
    let path = Path::new(&normalized);
    let mut out = PathBuf::new();
    for component in path.components() {
        match component {
            Component::Normal(part) => out.push(part),
            Component::CurDir => {}
            Component::ParentDir | Component::RootDir | Component::Prefix(_) => return None,
        }
    }
    Some(out)
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::io::Write;

    use crate::core::launcher::MOD_VM_ARGS;

    const SHIPPED_JSON: &str = r#"{
  "classPath": [
    "wildermyth.jar"
  ],
  "mainClass": "com.worldwalkergames.legacy.LegacyDesktop",
  "vmArgs": [
    "-Xmx2g"
  ]
}"#;
    // A file outside the mod's folder that the game or the player already has.
    const OUTSIDE: &str = "extra.dll";
    const MOD_FILES: &[(&str, &str)] = &[
        (paths::AGENT_JAR_REL, "agent"),
        (paths::MODULE_JAR_REL, "module"),
        (paths::PRISM_DLL_REL, "speech"),
    ];

    /// The game with its own mods beside ours, one of its folders empty.
    fn game_fixture() -> tempfile::TempDir {
        let dir = tempfile::tempdir().unwrap();
        write(dir.path(), "wildermyth.exe", "shim");
        write(dir.path(), paths::LAUNCHER_JSON, SHIPPED_JSON);
        fs::create_dir_all(dir.path().join("mods/user")).unwrap();
        dir
    }

    fn write(dir: &Path, rel: &str, text: &str) {
        let path = dir.join(rel);
        fs::create_dir_all(path.parent().unwrap()).unwrap();
        fs::write(path, text).unwrap();
    }

    fn text(dir: &Path, rel: &str) -> String {
        fs::read_to_string(dir.join(rel)).unwrap()
    }

    fn with(more: &[(&'static str, &'static str)]) -> Vec<(&'static str, &'static str)> {
        MOD_FILES.iter().chain(more).copied().collect()
    }

    /// Install a zip of these entries over whatever is there, as the UI does.
    fn install(game_dir: &Path, entries: &[(&str, &str)]) -> InstallManifest {
        let out = tempfile::tempdir().unwrap();
        let zip_path = out.path().join("release.zip");
        create_zip(&zip_path, entries);
        let state = classify_install(game_dir);
        install_from_zip(&zip_path, game_dir, &GameSource::Manual, &test_asset(), &state).unwrap()
    }

    fn launcher_vm_args(game_dir: &Path) -> Vec<String> {
        let root: serde_json::Value =
            serde_json::from_str(&text(game_dir, paths::LAUNCHER_JSON)).unwrap();
        root["vmArgs"]
            .as_array()
            .unwrap()
            .iter()
            .map(|v| v.as_str().unwrap().to_string())
            .collect()
    }

    #[test]
    fn rejects_zip_slip_paths() {
        assert!(safe_zip_entry_name("../../evil.dll").is_none());
        assert!(safe_zip_entry_name("C:/evil.dll").is_none());
        assert!(safe_zip_entry_name("/evil.dll").is_none());
        assert!(safe_zip_entry_name("mods/wildermouth/wm-host-all.jar").is_some());
        // Compress-Archive writes backslash separators into the release zip.
        assert_eq!(
            safe_zip_entry_name("mods\\wildermouth\\wm-host-all.jar"),
            Some(PathBuf::from("mods/wildermouth/wm-host-all.jar"))
        );
    }

    #[test]
    fn classifies_unmanaged_by_file_presence_only() {
        let dir = tempfile::tempdir().unwrap();
        let jar = dir.path().join(paths::AGENT_JAR_REL);
        fs::create_dir_all(jar.parent().unwrap()).unwrap();
        fs::write(jar, "not a real jar").unwrap();
        assert!(matches!(
            classify_install(dir.path()),
            InstallState::Unmanaged
        ));
    }

    #[test]
    fn invalid_manifest_with_files_is_damaged_state() {
        let dir = tempfile::tempdir().unwrap();
        let manifest = paths::manifest_path(dir.path());
        fs::create_dir_all(manifest.parent().unwrap()).unwrap();
        fs::write(&manifest, "{not json").unwrap();
        let jar = dir.path().join(paths::AGENT_JAR_REL);
        fs::create_dir_all(jar.parent().unwrap()).unwrap();
        fs::write(jar, "").unwrap();
        assert!(matches!(
            classify_install(dir.path()),
            InstallState::DamagedState(_)
        ));
    }

    #[test]
    fn fresh_install_then_uninstall_leaves_the_game_as_it_was() {
        let dir = game_fixture();
        let manifest = install(dir.path(), MOD_FILES);

        assert!(manifest.backups.is_empty());
        let args = launcher_vm_args(dir.path());
        assert_eq!(args[0], "-Xmx2g");
        assert_eq!(&args[1..], MOD_VM_ARGS);
        assert!(matches!(
            classify_install(dir.path()),
            InstallState::Managed(_)
        ));

        uninstall::uninstall(dir.path(), &manifest).unwrap();

        assert!(!dir.path().join(paths::MOD_DIR_REL).exists());
        assert!(dir.path().join("mods/user").is_dir());
        assert_eq!(text(dir.path(), paths::LAUNCHER_JSON), SHIPPED_JSON);
        assert!(!dir.path().join(paths::LAUNCHER_BACKUP).exists());
        assert!(dir.path().join("wildermyth.exe").exists());
    }

    #[test]
    fn uninstall_keeps_the_players_own() {
        let dir = game_fixture();
        let manifest = install(dir.path(), MOD_FILES);
        let own = [
            "mods/wildermouth/settings.json",
            "mods/wildermouth/sounds-custom/wall.wav",
        ];
        for rel in own {
            write(dir.path(), rel, "mine");
        }
        write(dir.path(), "mods/wildermouth/sounds/wall.wav", "generated");
        write(dir.path(), "mods/wildermouth/sounds-muffled/wall.wav", "generated");

        uninstall::uninstall(dir.path(), &manifest).unwrap();

        for rel in own {
            assert_eq!(text(dir.path(), rel), "mine");
        }
        for rel in paths::GENERATED_DIRS {
            assert!(!dir.path().join(rel).exists());
        }
        assert!(matches!(classify_install(dir.path()), InstallState::Fresh));
    }

    #[test]
    fn installs_over_a_deployed_mod_without_keeping_it() {
        let dir = game_fixture();
        // What deploy.ps1 leaves, one file read-only.
        for rel in paths::required_mod_files() {
            write(dir.path(), rel, "deployed");
        }
        let module = dir.path().join(paths::MODULE_JAR_REL);
        let mut permissions = fs::metadata(&module).unwrap().permissions();
        permissions.set_readonly(true);
        fs::set_permissions(&module, permissions).unwrap();
        launcher::patch(dir.path()).unwrap();
        assert!(matches!(
            classify_install(dir.path()),
            InstallState::Unmanaged
        ));

        let manifest = install(dir.path(), MOD_FILES);
        assert_eq!(text(dir.path(), paths::MODULE_JAR_REL), "module");
        assert_eq!(launcher_vm_args(dir.path()).len(), 1 + MOD_VM_ARGS.len());
        assert!(!dir.path().join(paths::BACKUPS_REL).exists());

        uninstall::uninstall(dir.path(), &manifest).unwrap();
        assert!(!dir.path().join(paths::MOD_DIR_REL).exists());
        assert_eq!(text(dir.path(), paths::LAUNCHER_JSON), SHIPPED_JSON);
    }

    #[test]
    fn a_game_update_that_resets_the_launcher_calls_for_repair() {
        let dir = game_fixture();
        install(dir.path(), MOD_FILES);
        let updated = SHIPPED_JSON.replace("-Xmx2g", "-Xmx4g");
        write(dir.path(), paths::LAUNCHER_JSON, &updated);

        let state = classify_install(dir.path());
        assert!(matches!(state, InstallState::Broken(..)));
        assert!(!is_up_to_date(&state, &test_asset()));

        let manifest = install(dir.path(), MOD_FILES);
        assert!(is_up_to_date(&classify_install(dir.path()), &test_asset()));
        assert_eq!(launcher_vm_args(dir.path())[0], "-Xmx4g");
        uninstall::uninstall(dir.path(), &manifest).unwrap();
        assert_eq!(text(dir.path(), paths::LAUNCHER_JSON), updated);
    }

    #[test]
    fn a_missing_file_calls_for_repair() {
        let dir = game_fixture();
        install(dir.path(), MOD_FILES);
        fs::remove_file(dir.path().join(paths::MODULE_JAR_REL)).unwrap();
        assert!(matches!(
            classify_install(dir.path()),
            InstallState::Broken(..)
        ));
    }

    #[test]
    fn a_launcher_naming_deleted_files_is_not_fresh() {
        let dir = game_fixture();
        install(dir.path(), MOD_FILES);
        fs::remove_dir_all(dir.path().join(paths::MOD_DIR_REL)).unwrap();
        assert!(matches!(
            classify_install(dir.path()),
            InstallState::Unmanaged
        ));
    }

    #[test]
    fn a_launcher_that_cannot_be_patched_installs_nothing() {
        let dir = game_fixture();
        write(dir.path(), paths::LAUNCHER_JSON, "{not json");
        let zip_path = dir.path().join("release.zip");
        create_zip(&zip_path, MOD_FILES);
        assert!(
            install_from_zip(
                &zip_path,
                dir.path(),
                &GameSource::Manual,
                &test_asset(),
                &InstallState::Fresh,
            )
            .is_err()
        );
        assert!(!dir.path().join(paths::MOD_DIR_REL).exists());
    }

    #[test]
    fn overwritten_file_is_backed_up_and_restored_on_uninstall() {
        let dir = game_fixture();
        write(dir.path(), OUTSIDE, "original");
        let mut permissions = fs::metadata(dir.path().join(OUTSIDE)).unwrap().permissions();
        permissions.set_readonly(true);
        fs::set_permissions(dir.path().join(OUTSIDE), permissions).unwrap();

        let manifest = install(dir.path(), &with(&[(OUTSIDE, "new")]));
        assert_eq!(text(dir.path(), &manifest.backups[OUTSIDE]), "original");
        assert_eq!(text(dir.path(), OUTSIDE), "new");

        uninstall::uninstall(dir.path(), &manifest).unwrap();
        assert_eq!(text(dir.path(), OUTSIDE), "original");
        assert!(!dir.path().join(paths::BACKUPS_REL).exists());
    }

    #[test]
    fn orphaned_files_go_on_upgrade_and_their_originals_return() {
        let dir = game_fixture();
        write(dir.path(), OUTSIDE, "original");
        let old = "mods/wildermouth/old.jar";
        install(dir.path(), &with(&[(OUTSIDE, "modded"), (old, "old")]));

        let manifest = install(dir.path(), MOD_FILES);
        assert_eq!(text(dir.path(), OUTSIDE), "original");
        assert!(!dir.path().join(old).exists());
        assert!(manifest.backups.is_empty());
    }

    #[test]
    fn uninstall_removes_empty_dirs_the_zip_created() {
        let dir = game_fixture();
        let manifest = install(dir.path(), MOD_FILES);
        fs::create_dir_all(dir.path().join("mods/wildermouth/LICENSES/more")).unwrap();
        uninstall::uninstall(dir.path(), &manifest).unwrap();
        assert!(!dir.path().join(paths::MOD_DIR_REL).exists());
    }

    fn create_zip(path: &Path, entries: &[(&str, &str)]) {
        let file = fs::File::create(path).unwrap();
        let mut zip = zip::ZipWriter::new(file);
        let options = zip::write::SimpleFileOptions::default();
        for (name, content) in entries {
            zip.start_file(*name, options).unwrap();
            zip.write_all(content.as_bytes()).unwrap();
        }
        zip.finish().unwrap();
    }

    fn test_asset() -> Asset {
        Asset {
            name: "Wildermouth-v1.2.3.zip".to_string(),
            browser_download_url: "https://example.invalid/release.zip".to_string(),
            digest: None,
        }
    }
}
