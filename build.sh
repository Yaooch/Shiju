#!/bin/bash
set -eu
cd "$(dirname "$0")"
B=${BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
K=${SIGN_KEY:-"$HOME/.shiju/sign.p12"}
mkdir -p "$(dirname "$K")"
umask 077
if [[ ! -e "$K" ]]; then
    openssl rand -hex 24 > "$K.pass"
    keytool -genkeypair -alias shiju -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Shiju -keystore "$K" -storepass:file "$K.pass"
fi
gradle --console=plain clean assembleRelease
grep -Fq 'app.jadepool.shiju.Main$Bridge: void bind()' build/outputs/mapping/release/seeds.txt
"$B/apksigner" sign --ks "$K" --ks-pass "file:$K.pass" --v1-signing-enabled false --v4-signing-enabled false --out Shiju.apk build/outputs/apk/release/Shiju-release-unsigned.apk
"$B/apksigner" verify --verbose Shiju.apk
wc -c Shiju.apk
