#!/bin/bash
set -euo pipefail
umask 077
cd "$(dirname "$0")"
B=${BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
K=${SIGN_KEY:?Set SIGN_KEY to the signing key outside this repository}
test -s "$K" && test -s "$K.pass" || { echo 'Missing signing files'; exit 1; }
gradle --console=plain assembleRelease
grep -Fq 'app.jadepool.shiju.Main$Bridge: void bind()' build/outputs/mapping/release/seeds.txt
"$B/apksigner" sign --ks "$K" --ks-key-alias shiju --ks-pass "file:$K.pass" --v1-signing-enabled false --v4-signing-enabled false --out build/Shiju-Next.apk build/outputs/apk/release/Shiju-release-unsigned.apk
"$B/apksigner" verify --verbose build/Shiju-Next.apk
