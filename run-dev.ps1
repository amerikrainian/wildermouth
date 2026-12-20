# Dev launch: build, then run Wildermyth under the system JDK (21) with the agent, the dev server
# and the hot-reloadable module. Runs from game\sandbox, a full copy of the install (saves, options
# and logs are relative to the working directory), so the player's own game is never touched.
param(
    [switch]$NoBuild,
    [switch]$NoSpeech,
    # Only where the account owns Omenroad and Armors and Skins: without Steam the game cannot ask.
    [switch]$Dlc,
    [int]$Port = 8772
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$sandbox = Join-Path $root 'game\sandbox'

if (-not $NoBuild) {
    & gradle -p $root build
    if ($LASTEXITCODE -ne 0) { throw "gradle build failed" }
}
if (-not (Test-Path (Join-Path $sandbox 'wildermyth.jar'))) {
    $gameDir = (Get-Content (Join-Path $root 'gradle.properties') | Where-Object { $_ -like 'gameDir=*' }) -replace '^gameDir=', ''
    & robocopy ($gameDir -replace '/', '\') $sandbox /E /MT:16 /NFL /NDL /NJH /NJS /NP | Out-Null
    if ($LASTEXITCODE -ge 8) { throw "copying the game to $sandbox failed" }
}

$hostJar   = Join-Path $root 'host\build\libs\wm-host-all.jar'
$replJar   = Join-Path $root 'devrepl\build\libs\wm-devrepl.jar'
$moduleJar = Join-Path $root 'module\build\libs\wm-module.jar'
$prismDir  = Join-Path $root 'third_party\prism'
foreach ($f in @($hostJar, $replJar, $moduleJar)) {
    if (-not (Test-Path $f)) { throw "missing artifact: $f" }
}
$jvm = @("-javaagent:$hostJar", '-Xmx2g', '-Dwm.dev=1', "-Dwm.dev.port=$Port", "-Dwm.module=$moduleJar", "-Djna.library.path=$prismDir")
# Internals of the game's own Java 8 that a newer JDK closes: its string lookup reads this one.
$jvm += @('--add-exports=java.base/sun.util=ALL-UNNAMED', '--add-opens=java.base/java.util=ALL-UNNAMED')
if ($Dlc) { $jvm += '-Dwm.dev.dlc=1' }
if ($NoSpeech) { $jvm += '-Dwm.nospeech=true' }

# Java logs to stderr, which Windows PowerShell takes for a fatal error under Stop once redirected.
$ErrorActionPreference = 'Continue'
Push-Location $sandbox
try {
    & java @jvm -cp "wildermyth.jar;$replJar" wm.devrepl.DevLaunch
} finally {
    Pop-Location
}
