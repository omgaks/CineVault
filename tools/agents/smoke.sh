#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
cv=tools/agents/cv
git check-ignore -q .cv-tools/capture.html
"$cv" brief >/dev/null
"$cv" index
"$cv" index | grep -F '· 0 parsed ·'
references=$("$cv" impact CapturePts)
grep -F 'Definition candidate' <<< "$references"
grep -F 'CaptureVideo.kt:' <<< "$references" | awk 'END {exit NR < 2}'
"$cv" impact selectPacking | grep -F 'AppCinemaVoidPad.kt L'
if "$cv" impact '--help-me' >/dev/null 2>&1; then exit 1; fi
"$cv" atlas
grep -Fq 'ProcessedSound' .cv-tools/capture.html
"$cv" research
