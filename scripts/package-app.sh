#!/usr/bin/env bash
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

if ! command -v jpackage >/dev/null 2>&1; then
  echo "jpackage no está en el PATH. Usa un JDK 25." >&2
  exit 1
fi

VERSION="$(sed -n 's/^[[:space:]]*<version>\([^<]*\)<\/version>.*/\1/p' pom.xml | head -n 1)"
if [[ -z "$VERSION" ]]; then
  echo "No se pudo leer la versión de pom.xml." >&2
  exit 1
fi

mvn -q -DskipTests package
rm -rf target/dist target/jpackage-input
mkdir -p target/dist target/jpackage-input
cp target/clamav-gui.jar target/jpackage-input/

TYPE="app-image"
ICON="$ROOT/packaging/ClamAV-GUI.png"
ARCH="$(uname -m)"
PLATFORM="linux"
if [[ "$(uname -s)" == "Darwin" ]]; then
  TYPE="dmg"
  ICON="$ROOT/packaging/ClamAV-GUI.icns"
  PLATFORM="macos"
elif [[ "$(uname -s)" == "Linux" ]]; then
  TYPE="deb"
fi

JAVA_OPTIONS=(--java-options "-Dclamav.jcef.ready=1")
EXTRA=()
if [[ "$(uname -s)" == "Darwin" ]]; then
  JAVA_OPTIONS+=(
    --java-options "--add-opens=java.desktop/sun.awt=ALL-UNNAMED"
    --java-options "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED"
    --java-options "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED"
  )
  EXTRA+=(
    --mac-package-identifier "com.codeforusers.clamavgui"
    --mac-package-name "ClamAV GUI"
  )
elif [[ "$(uname -s)" == "Linux" ]]; then
  EXTRA+=(
    --linux-shortcut
    --linux-menu-group "Utility"
    --linux-app-category "Utility"
  )
fi

jpackage \
  --type "$TYPE" \
  --name "ClamAV GUI" \
  --app-version "$VERSION" \
  --vendor "David Carreres Gómez" \
  --copyright "Copyright (c) 2024-2026 David Carreres Gómez" \
  --description "Interfaz de escritorio para ClamAV" \
  --license-file "$ROOT/LICENSE" \
  --icon "$ICON" \
  --input target/jpackage-input \
  --main-jar clamav-gui.jar \
  --main-class clamavgui.App \
  --dest target/dist \
  "${JAVA_OPTIONS[@]}" \
  "${EXTRA[@]}"

shopt -s nullglob
if [[ "$PLATFORM" == "macos" ]]; then
  produced=(target/dist/*.dmg)
  published="target/dist/ClamAV-GUI-${VERSION}-macos-${ARCH}.dmg"
else
  produced=(target/dist/*.deb)
  published="target/dist/ClamAV-GUI-${VERSION}-linux-${ARCH}.deb"
fi

if [[ ${#produced[@]} -ne 1 ]]; then
  echo "jpackage no dejó un único instalador en target/dist." >&2
  ls -la target/dist >&2 || true
  exit 1
fi

mv "${produced[0]}" "$published"
echo "$published"
