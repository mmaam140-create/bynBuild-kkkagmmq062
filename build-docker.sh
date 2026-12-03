#!/usr/bin/env bash
set -e
mkdir -p dist
echo "=== Building SmartAgent Android APK via Docker ==="
docker compose build apk-builder
docker compose run --rm apk-builder
echo "[✓] APK جاهز في المسار: dist/SmartAgent-debug.apk"
