# Build the distributable mod zip, releases\Wildermouth-v<modVersion>.zip: the
# mod jars, prism.dll and its licenses under mods\wildermouth, and the rendered
# mdbook manual under WildermouthDocs once docs_src exists. The zip root is the
# game folder, so the installer extracts it straight into the game dir and then
# patches config.json. From a local build, deploy.ps1 does both steps instead.

Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"

$root = $PSScriptRoot
$releaseDir = Join-Path $root "releases"
$stageDir = Join-Path $root "build\release-stage"

$propsPath = Join-Path $root "gradle.properties"
$versionLine = (Get-Content $propsPath) | Where-Object { $_ -match '^modVersion=(.+)$' } | Select-Object -First 1
if ($null -eq $versionLine) {
    throw "Could not read modVersion from $propsPath"
}
$version = ($versionLine -split '=', 2)[1].Trim()

$hostJar = Join-Path $root "host\build\libs\wm-host-all.jar"
$moduleJar = Join-Path $root "module\build\libs\wm-module.jar"
$prismDir = Join-Path $root "third_party\prism"
$docsDir = Join-Path $root "docs_src"
$zipPath = Join-Path $releaseDir "Wildermouth-v$version.zip"

& gradle -p $root build
if ($LASTEXITCODE -ne 0) {
    throw "gradle build failed with exit code $LASTEXITCODE"
}

$hasDocs = Test-Path (Join-Path $docsDir "book.toml")
if ($hasDocs) {
    mdbook build $docsDir
    if ($LASTEXITCODE -ne 0) {
        throw "Docs build failed with exit code $LASTEXITCODE"
    }
}

foreach ($required in @($hostJar, $moduleJar, (Join-Path $prismDir "prism.dll"))) {
    if (-not (Test-Path $required)) {
        throw "Required file not found: $required"
    }
}

if (Test-Path $stageDir) {
    Remove-Item -LiteralPath $stageDir -Recurse -Force
}
$modDir = Join-Path $stageDir "mods\wildermouth"
New-Item -ItemType Directory -Force $modDir | Out-Null
New-Item -ItemType Directory -Force $releaseDir | Out-Null

Copy-Item -LiteralPath $hostJar -Destination $modDir
Copy-Item -LiteralPath $moduleJar -Destination $modDir
Copy-Item -LiteralPath (Join-Path $prismDir "prism.dll") -Destination $modDir
# Prism is MPL-2.0 (plus dependency licenses); redistribution ships them beside the dll.
Copy-Item -Path (Join-Path $prismDir "LICENSES") -Destination (Join-Path $modDir "LICENSES") -Recurse
Copy-Item -LiteralPath (Join-Path $prismDir "NOTICE") -Destination (Join-Path $modDir "LICENSES\prism__NOTICE.txt")

if ($hasDocs) {
    # Packaging pattern adapted from SayTheSpire2: https://github.com/bradjrenshaw/say-the-spire2
    Copy-Item -Path (Join-Path $docsDir "book") -Destination (Join-Path $stageDir "WildermouthDocs") -Recurse
}

if (Test-Path $zipPath) {
    Remove-Item -LiteralPath $zipPath -Force
}
Compress-Archive -Path (Join-Path $stageDir "*") -DestinationPath $zipPath -Force

Remove-Item -LiteralPath $stageDir -Recurse -Force

Write-Host "Release zip: $zipPath"
