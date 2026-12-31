Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
$ROOT = Split-Path -Parent $PSScriptRoot
Set-Location $ROOT

if (-not (Get-Command jpackage -ErrorAction SilentlyContinue)) {
    throw "jpackage no está en el PATH. Usa un JDK 25."
}

$pom = Get-Content -Raw -Path "pom.xml"
if ($pom -notmatch "<version>([^<]+)</version>") {
    throw "No se pudo leer la versión de pom.xml."
}
$VERSION = $Matches[1]

mvn -q -DskipTests package
if (Test-Path target/dist) {
    Remove-Item -Recurse -Force target/dist
}
if (Test-Path target/jpackage-input) {
    Remove-Item -Recurse -Force target/jpackage-input
}
New-Item -ItemType Directory -Force -Path target/dist | Out-Null
New-Item -ItemType Directory -Force -Path target/jpackage-input | Out-Null
Copy-Item -Force target/clamav-gui.jar target/jpackage-input/

jpackage `
  --type exe `
  --name "ClamAV GUI" `
  --app-version $VERSION `
  --vendor "David Carreres Gómez" `
  --copyright "Copyright (c) 2024-2026 David Carreres Gómez" `
  --description "Interfaz de escritorio para ClamAV" `
  --license-file "$ROOT\LICENSE" `
  --icon "$ROOT\packaging\ClamAV-GUI.ico" `
  --input target/jpackage-input `
  --main-jar clamav-gui.jar `
  --main-class clamavgui.App `
  --dest target/dist `
  --win-shortcut `
  --win-menu `
  --win-menu-group "ClamAV GUI" `
  --java-options "-Dclamav.jcef.ready=1"

$produced = @(Get-ChildItem -Path target/dist -Filter *.exe)
if ($produced.Count -ne 1) {
    throw "jpackage no dejó un único instalador en target/dist."
}
$published = "target/dist/ClamAV-GUI-$VERSION-windows.exe"
Move-Item -Force $produced[0].FullName $published
Write-Output $published
