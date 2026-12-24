# Player-style deploy: stage the mod into a game folder and patch its config.json, so the game's own
# launcher (wildermyth.exe, a packr-style shim over the bundled Java 8) loads the agent. The original
# config.json is kept once as config.json.bak; -Remove puts it back and deletes the mod. The installer
# (installer\src\core) keeps to the same files, so either can follow the other: change both.
#
#   .\deploy.ps1                          the installed game (gameDir in gradle.properties)
#   .\deploy.ps1 -GameDir game\sandbox    the dev copy, to try the player's launch path
#
# config.json must be written without a UTF-8 BOM: the shim's JSON parser rejects one and the game
# exits without a word.
param(
    [string]$GameDir,
    [switch]$NoBuild,
    [switch]$Remove
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
if (-not $GameDir) {
    $GameDir = (Get-Content (Join-Path $root 'gradle.properties') | Where-Object { $_ -like 'gameDir=*' }) -replace '^gameDir=', ''
}
$GameDir = (Resolve-Path $GameDir).Path
$config = Join-Path $GameDir 'config.json'
$backup = "$config.bak"
$modDir = Join-Path $GameDir 'mods\wildermouth'
if (-not (Test-Path (Join-Path $GameDir 'wildermyth.jar'))) { throw "no Wildermyth in $GameDir" }

if ($Remove) {
    if (Test-Path $backup) {
        # Without our args a game update has replaced the file, and the backup is the older one.
        if ((Get-Content $config -Raw) -like '*wm-host-all.jar*') { Copy-Item $backup $config -Force }
        Remove-Item $backup
    }
    # install.json is the installer's record of the same files.
    foreach ($f in 'wm-host-all.jar', 'wm-module.jar', 'prism.dll', 'install.json') {
        $p = Join-Path $modDir $f
        if (Test-Path $p) { Remove-Item $p }
    }
    # The sounds are written by the mod as it plays them; the player's own, in sounds-custom, are kept.
    foreach ($f in 'sounds', 'sounds-muffled', 'LICENSES') {
        $p = Join-Path $modDir $f
        if (Test-Path $p) { Remove-Item $p -Recurse }
    }
    Write-Host "Removed from $GameDir (settings kept in $modDir)."
    return
}

if (-not $NoBuild) {
    & gradle -p $root build
    if ($LASTEXITCODE -ne 0) { throw "gradle build failed" }
}
New-Item -ItemType Directory -Force $modDir | Out-Null
Copy-Item (Join-Path $root 'host\build\libs\wm-host-all.jar') $modDir -Force
Copy-Item (Join-Path $root 'module\build\libs\wm-module.jar') $modDir -Force
Copy-Item (Join-Path $root 'third_party\prism\prism.dll') $modDir -Force

# The backup is of an unpatched file only: deploying twice must not back up our own patch.
$current = Get-Content $config -Raw
if ($current -notlike '*wm-host-all.jar*') { Copy-Item $config $backup -Force }
$cfg = Get-Content $backup -Raw | ConvertFrom-Json
$cfg.vmArgs = @($cfg.vmArgs) + @(
    '-javaagent:mods/wildermouth/wm-host-all.jar',
    '-Dwm.module=mods/wildermouth/wm-module.jar',
    '-Dwm.log=mods/wildermouth/wildermouth.log',
    '-Djna.library.path=mods/wildermouth'
)
$json = ($cfg | ConvertTo-Json -Depth 5) -replace "`r`n", "`n"
[System.IO.File]::WriteAllText($config, $json, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "Deployed to $modDir; config.json patched (original in config.json.bak)."
