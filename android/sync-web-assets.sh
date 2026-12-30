#!/usr/bin/env bash
# 웹앱(저장소 최상위) 파일을 안드로이드 앱 내장 자산(app/src/main/assets/www)으로 복사한다.
# 웹 파일을 고친 뒤 이 스크립트를 돌리고 앱을 다시 빌드한다.
set -euo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ROOT="$(cd "$HERE/.." && pwd)"
DEST="$HERE/app/src/main/assets/www"
mkdir -p "$DEST/fonts"
for f in index.html hwpx.js manifest.json sw.js icon-192.png icon-512.png icon-maskable-512.png apple-touch-icon.png; do
  cp "$ROOT/$f" "$DEST/$f"
done
cp "$ROOT"/fonts/*.woff2 "$DEST/fonts/"
echo "synced web assets → $DEST"
