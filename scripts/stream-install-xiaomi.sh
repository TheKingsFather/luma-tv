#!/bin/bash
# Run after validating a new release. Never remove an old app or install a downgrade.
set -euo pipefail
cd "$(dirname "$0")/.."
target=${LUMA_XIAOMI_TARGET:-$(sed -n 's/^luma.xiaomi.target=//p' local.properties)}
: "${target:?Set LUMA_XIAOMI_TARGET to the paired Xiaomi A65 Pro hostname and ADB port}"
sdk=${ANDROID_HOME:-$(sed -n 's/^sdk.dir=//p' local.properties)}
adb="$sdk/platform-tools/adb"
tools="$sdk/build-tools/34.0.0"
apk=app/build/outputs/apk/release/app-release.apk
pkg=tv.luma.debug
xiaomi_adb() { "$adb" -s "$target" "$@"; }
installed_code() { xiaomi_adb shell dumpsys package "$pkg" | sed -n 's/.*versionCode=\([0-9]*\) .*/\1/p' | head -1; }
signature() { "$tools/apksigner" verify --print-certs "$1" | sed -n 's/^Signer #1 certificate SHA-256 digest: //p'; }
metadata=$("$tools/aapt" dump badging "$apk" | sed -n '1p')
[[ "$metadata" == "package: name='$pkg' "* ]] || { echo "Wrong package" >&2; exit 1; }
code=$(sed -n "s/.*versionCode='\([0-9]*\)'.*/\1/p" <<<"$metadata")
"$adb" connect "$target"
[[ $(xiaomi_adb shell getprop ro.product.model | tr -d '\r') == MiTV-MZTU0 ]] || { echo "Wrong TV" >&2; exit 1; }
current=$(installed_code)
[[ -n "$current" && "$code" -gt "$current" ]] || { echo "Expected a newer release over an existing install" >&2; exit 1; }
tmp=$(mktemp -d)
trap 'rm -f "$tmp/base.apk"; rmdir "$tmp"' EXIT
base=$(xiaomi_adb shell pm path "$pkg" | tr -d '\r' | sed -n 's/^package:\(.*\/base.apk\)$/\1/p')
xiaomi_adb pull "$base" "$tmp/base.apk"
cert=$(signature "$apk")
old=$(signature "$tmp/base.apk")
[[ -n "$cert" && "$cert" == "$old" ]] || { echo "Signing certificates differ" >&2; exit 1; }
xiaomi_adb install --streaming -r "$apk"
[[ $(installed_code) == "$code" ]] || { echo "Installation verification failed" >&2; exit 1; }
xiaomi_adb shell dumpsys package "$pkg" | grep -E 'versionName=|versionCode='
xiaomi_adb shell am start -W -n "$pkg/tv.luma.MainActivity"
xiaomi_adb shell pidof "$pkg"
