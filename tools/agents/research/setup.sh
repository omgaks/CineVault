#!/usr/bin/env bash
# Optional research tools only; never run in signing jobs or untrusted checkouts.
set -euo pipefail
umask 077
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../.." && pwd)"
lab="$root/.cv-tools/research"
[[ $(uname -sm) == "Linux x86_64" ]] || { echo "Validated lane: Linux x86_64 only"; exit 1; }
[[ $# -eq 0 || ( $# -eq 1 && $1 == --native ) ]] || { echo "Usage: setup.sh [--native]"; exit 2; }
mkdir -p "$lab"/{home,providers,evidence,fixtures,npm}
export HOME="$lab/home" XDG_CACHE_HOME="$lab/home/cache"
fetch() {
 local path="$1" hash="$2" url="$3"
 if [[ ! -f "$path" ]]; then
   curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 "$url" -o "$path.part"
   echo "$hash  $path.part" | sha256sum -c -
   mv "$path.part" "$path"
 fi
 echo "$hash  $path" | sha256sum -c -
}
cp "$here"/package{,-lock}.json "$lab/npm/"
npm ci --prefix "$lab/npm" --ignore-scripts --no-audit --no-fund
fetch "$lab/providers/jadx.jar" 4b9a01c23845c123c217840182d2b5f2c26a7ca20dec3d08810b310fc80a2372 https://github.com/1013503897/jadx-headless-mcp/releases/download/v0.8.0/jadx-headless-mcp-0.8.0-all.jar
fetch "$lab/providers/apktool.jar" dbf930b076c6b9be08d57c449cacefc3bdd6b71ebd59b3066fc0e1f5b14f9423 https://github.com/iBotPeaches/Apktool/releases/download/v3.0.3/apktool_3.0.3.jar
fetch "$lab/fixtures/ApiDemos-release.apk" 14b40d24c4f129bb1b06dcdf8670c101cc1f55b89cacda4a8e3875e83f7883e8 https://github.com/appium/android-apidemos/releases/download/v6.0.18/ApiDemos-release.apk
cat > "$lab/providers/apktool" <<'AP'
#!/bin/sh
exec java -jar "$(dirname "$0")/apktool.jar" "$@"
AP
chmod 700 "$lab/providers/apktool"
if [[ ${1:-} == --native ]]; then
 fetch "$lab/providers/ghidra.zip" 2c2cd776db3c1f6a097ba418922378ac3649cadd5e844a6f5f088ae628a7be67 https://github.com/NationalSecurityAgency/ghidra/releases/download/Ghidra_12.2_build/ghidra_12.2_PUBLIC_20261016.zip
 fetch "$lab/providers/jdk25.tar.gz" 760f91b22c3efc9bd1b64ff950598231be82928cc807e30691a0e7a2995a62c0 https://github.com/adoptium/temurin25-binaries/releases/download/jdk-25.0.5.1%2B2/OpenJDK25U-jdk_x64_linux_hotspot_25.0.5.1_2.tar.gz
 if [[ ! -x "$lab/providers/ghidra_12.2_PUBLIC/support/analyzeHeadless" ]]; then unzip -q "$lab/providers/ghidra.zip" -d "$lab/providers"; fi
 if [[ ! -x "$lab/providers/jdk-25/bin/java" ]]; then mkdir -p "$lab/providers/jdk-25"; tar -xzf "$lab/providers/jdk25.tar.gz" --strip-components=1 -C "$lab/providers/jdk-25"; fi
fi
install -m 700 "$here/rea-local" "$lab/rea-local"
python3 "$here/smoke.py" "$lab" "$@"
