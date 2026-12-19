#!/bin/bash
set -eu
cd "$(dirname "$0")"
B=${BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
J=${ANDROID_JAR:-"$ANDROID_HOME/platforms/android-35/android.jar"}
K=${SIGN_KEY:-"$HOME/.shiju/sign.p12"}
mkdir -p "$(dirname "$K")"
umask 077
if [[ ! -e "$K" ]]; then
    openssl rand -hex 24 > "$K.pass"
    keytool -genkeypair -alias shiju -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Shiju -keystore "$K" -storepass:file "$K.pass"
fi
D=$(mktemp -d)
trap 'rm -rf "$D"' EXIT
"$B/aapt2" compile --dir res -o "$D/res.zip"
"$B/aapt2" link -o "$D/base.apk" -I "$J" -A assets --manifest AndroidManifest.xml "$D/res.zip"
java com.sun.tools.javac.Main -encoding UTF-8 -g:none -source 8 -target 8 -Xlint:-options -bootclasspath "$B/core-lambda-stubs.jar:$J" -d "$D" *.java
"$B/d8" --release --min-api 26 --lib "$J" --output "$D" "$D"/app/jadepool/shiju/*.class
(cd "$D" && zip -q -9 base.apk classes.dex)
"$B/zipalign" -f 4 "$D/base.apk" "$D/aligned.apk"
"$B/apksigner" sign --ks "$K" --ks-pass "file:$K.pass" --v1-signing-enabled false --v4-signing-enabled false --out Shiju.apk "$D/aligned.apk"
"$B/apksigner" verify --verbose Shiju.apk
wc -c Shiju.apk
