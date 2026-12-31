#!/usr/bin/env bash
# Offline integration probe confined to the repository's tiny C fixture.
set -euo pipefail
umask 077
cd "$(dirname "$0")/../../.."
lab="$PWD/.cv-tools/research"
[[ -x "$lab/rea-local" && -x "$lab/providers/ghidra_12.2_PUBLIC/support/analyzeHeadless" ]] || {
  echo 'Run the reviewed native setup first.' >&2
  exit 1
}
export JAVA_TOOL_OPTIONS="-Duser.home=$lab/home"
probe=$(mktemp -d "$lab/evidence/bridge.XXXXXX")
src=tools/agents/research/native_fixture.c
gcc -g -O0 -o "$probe/fixture" "$src"
sha256sum "$src" "$probe/fixture" > "$probe/inputs.sha256"
echo "Local evidence: $probe"
timeout 240 "$lab/rea-local" decompile "$probe/fixture" cv_lab_sum --provider ghidra --json \
  > "$probe/result.json" 2> "$probe/stderr.log"
python3 - "$probe" <<'PY'
import hashlib
import json
from pathlib import Path
import re
import sys

probe = Path(sys.argv[1])
result = json.loads((probe / 'result.json').read_text())
digest = hashlib.sha256((probe / 'fixture').read_bytes()).hexdigest()
body = result['normalized_result']
if (result['provider']['id'] != 'ghidra'
        or result['subject']['identity']['sha256'] != digest
        or not re.search(r'\bcv_lab_sum\s*\(', body)
        or not re.search(r'\breturn\b[^;]*\b(?:0x11|17)\b', body)):
    raise SystemExit('Native provider, input digest or fixture body mismatch')
print('REA to Ghidra PASS: matched ELF digest, cv_lab_sum and return constant 17')
PY
