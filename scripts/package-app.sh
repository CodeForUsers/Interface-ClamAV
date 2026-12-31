#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"
mvn -q -DskipTests package
rm -rf target/dist target/jpackage-input
mkdir -p target/dist target/jpackage-input
cp target/clamav-gui.jar target/jpackage-input/
TYPE="app-image"
if [[ "$(uname -s)" == "Darwin" ]]; then
  TYPE="dmg"
elif [[ "$(uname -s)" == "Linux" ]]; then
  TYPE="deb"
fi
JAVA_OPTIONS=(--java-options "-Dclamav.jcef.ready=1")
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_OPTIONS+=(
    --java-options "--add-opens=java.desktop/sun.awt=ALL-UNNAMED"
    --java-options "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED"
    --java-options "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED"
  )
fi
jpackage \
  --type "$TYPE" \
  --name "ClamAV GUI" \
  --app-version 3.4.0 \
  --input target/jpackage-input \
  --main-jar clamav-gui.jar \
  --main-class clamavgui.App \
  --dest target/dist \
  "${JAVA_OPTIONS[@]}"