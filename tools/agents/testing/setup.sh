#!/usr/bin/env bash
# Trusted development checkout only. Never run in a signing job.
set -euo pipefail
umask 077
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../.." && pwd)"
lab="$root/.cv-tools/testing"
[[ $(uname -sm) == "Linux x86_64" ]] || { echo "Validated lane: Linux x86_64 only"; exit 1; }
[[ $# -eq 0 || ( $# -eq 1 && $1 == --without-adb ) ]] || { echo "Usage: setup.sh [--without-adb]"; exit 2; }
mkdir -p "$lab"/{home,providers,evidence,fixtures}
export HOME="$lab/home" XDG_CACHE_HOME="$lab/home/cache" XDG_CONFIG_HOME="$lab/home/config"
fetch() {
 local path="$1" hash="$2" url="$3"
 if [[ ! -f "$path" ]]; then
   curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 "$url" -o "$path.part"
   echo "$hash  $path.part" | sha256sum -c -
   mv "$path.part" "$path"
 fi
 echo "$hash  $path" | sha256sum -c -
}
fetch "$lab/providers/maestro.zip" 8ec4d45b57d8fe1cabac5063fba93fe8badd1b0768a01918be2c192b28b96500 https://github.com/mobile-dev-inc/Maestro/releases/download/cli-2.14.0/maestro.zip
fetch "$lab/providers/perfetto.zip" 62c848fba22e66fb870e2832f697ba0a6a7ce91305b2b16454dadf20051d8e10 https://github.com/google/perfetto/releases/download/v60.0/linux-amd64.zip
if [[ ! -f "$lab/providers/maestro/bin/maestro" ]]; then unzip -q "$lab/providers/maestro.zip" -d "$lab/providers"; fi
if [[ ! -f "$lab/providers/perfetto/linux-amd64/trace_processor_shell" ]]; then unzip -q "$lab/providers/perfetto.zip" -d "$lab/providers/perfetto"; fi
chmod 700 "$lab/providers/maestro/bin/maestro"
chmod 700 "$lab/providers/perfetto/linux-amd64/"{trace_processor_shell,perfetto,tracebox,traceconv,traced,traced_probes}
if [[ ${1:-} != --without-adb ]]; then
  fetch "$lab/providers/platform-tools.zip" 214548146cadb2ca3508143d8a1d4be4c59de5bb837253e3ede89ed74cf450d1 https://dl.google.com/android/repository/platform-tools_r37.0.3-linux.zip
  echo "e1579b288a7ae4e9bc28dedec6a154d78b3c04ed  $lab/providers/platform-tools.zip" | sha1sum -c -
  if [[ ! -f "$lab/providers/platform-tools/adb" ]]; then unzip -q "$lab/providers/platform-tools.zip" -d "$lab/providers"; fi
  chmod 700 "$lab/providers/platform-tools/adb"
else
  echo "ADB download/version check intentionally skipped; no device validation claimed."
fi
python3 "$here/smoke.py" "$lab" "$@"
