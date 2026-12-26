#!/usr/bin/env bash
set -euo pipefail
apk=$1
tools=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -1 | xargs dirname)
"$tools/apksigner" verify --verbose --print-certs "$apk"
"$tools/apksigner" verify --print-certs-pem "$apk" > "$RUNNER_TEMP/certs"
openssl x509 -in "$RUNNER_TEMP/certs" -outform DER -out "$RUNNER_TEMP/signer.der"
echo "20de560752ed58c716ce4012f422921eec7a8617ba264be327bf644f99066fa4  $RUNNER_TEMP/signer.der" | sha256sum -c -
"$tools/aapt" dump badging "$apk" > "$RUNNER_TEMP/badging"
grep -F "package: name='com.sole.cinevault' versionCode='$CINEVAULT_BUILD_NUMBER'" "$RUNNER_TEMP/badging"
grep -F "versionName='2.0'" "$RUNNER_TEMP/badging"
unzip -q "$apk" 'classes*.dex' -d "$RUNNER_TEMP/checkdex"
python3 .github/scripts/check_pairing_dex.py "$RUNNER_TEMP/checkdex"
