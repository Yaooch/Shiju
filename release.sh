#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
B=${BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
version_code() { "$B/aapt" dump badging "$1" | sed -n "s/^package: name='app.jadepool.shiju.next' versionCode='\([0-9]*\)'.*/\1/p"; }
old=$(version_code dist/Shiju-Next.apk)
bash build.sh
test "$(version_code build/Shiju-Next.apk)" -gt "$old" || { echo 'Expected a higher versionCode'; exit 1; }
tag=v$(sed -n 's/.*android:versionName="\([^"]*\)".*/\1/p' AndroidManifest.xml)
bash verify-release.sh "$tag" build/Shiju-Next.apk
cp build/Shiju-Next.apk dist/Shiju-Next.apk
