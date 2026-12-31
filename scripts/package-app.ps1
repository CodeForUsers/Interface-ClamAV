Set-StrictMode -Version Latest
$ErrorActionPreference = "Stop"
$ROOT = Split-Path -Parent $PSScriptRoot
Set-Location $ROOT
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
jpackage --type exe --name "ClamAV GUI" --app-version 3.4.0 --input target/jpackage-input --main-jar clamav-gui.jar --main-class clamavgui.App --dest target/dist --win-shortcut --java-options "-Dclamav.jcef.ready=1"