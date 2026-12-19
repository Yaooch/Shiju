#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
B=${BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
test -s "${SIGN_KEY:-$HOME/.shiju/sign.p12}" || { echo "缺少原签名，已停止发布"; exit 1; }
bash build.sh
fingerprint() { "$B/apksigner" verify --print-certs "$1" | grep 'certificate SHA-256 digest:'; }
version() { "$B/aapt" dump badging "$1" | sed -n "s/^package: name='app.jadepool.shiju' versionCode='\([0-9]*\)'.*/\1/p"; }
test "$(fingerprint dist/Shiju.apk)" = "$(fingerprint Shiju.apk)" || { echo "签名不匹配"; exit 1; }
test "$(version Shiju.apk)" -gt "$(version dist/Shiju.apk)" || { echo "请检查包名并递增 versionCode"; exit 1; }
cp Shiju.apk dist/Shiju.apk
