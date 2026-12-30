#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")"
B=${BUILD_TOOLS:-"$ANDROID_HOME/build-tools/35.0.0"}
tag=${1:?Pass a version tag such as v1.4.1}
[[ "$tag" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]
archive=${2:-dist/Shiju-Next.apk}
echo "42eb44823c9f72d89d9d0904f4051013793d0e3683b404c5e5015f8084fa865a  dist/Shiju.apk" | shasum -a 256 -c -
"$B/apksigner" verify --print-certs "$archive" | grep -Fx 'Signer #1 certificate SHA-256 digest: 9c44a2efcf97811b6dfe0689ad97ba571a09878ebddeefb58eb907693ea760ac'
code=$(sed -n 's/.*android:versionCode="\([0-9]*\)".*/\1/p' AndroidManifest.xml)
test -n "$code"
grep -Fq "android:versionName=\"${tag#v}\"" AndroidManifest.xml
"$B/aapt" dump badging "$archive" | grep -F "package: name='app.jadepool.shiju.next' versionCode='$code' versionName='${tag#v}'"
unzip -p "$archive" assets/index.html | cmp - assets/index.html
grep -Fq "拾句 ${tag#v}<" assets/index.html
