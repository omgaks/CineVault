#!/usr/bin/env bash
set -euo pipefail
cd .cv-tools
node archify/bin/archify.mjs render architecture ../tools/agents/capture.json capture.html --quality standard
test -s capture.html
