#!/usr/bin/env bash
# Run only in a trusted checkout. No package hooks or global installation.
set -euo pipefail
umask 077
cd "$(dirname "$0")/../.."
[[ $(uname -sm) == "Linux x86_64" ]] || { echo "RTK bundle requires Linux x86_64"; exit 1; }
for tool in curl git tar sha256sum python3 node uv; do command -v "$tool" >/dev/null; done
python3 -c 'import numpy'
mkdir -p .cv-tools
cd .cv-tools
fetch() { curl --proto '=https' --proto-redir '=https' -fsSL --retry 2 "$@"; }
fetch https://github.com/rtk-ai/rtk/releases/download/v1.4.0/rtk-oss-x86_64-unknown-linux-musl.tar.gz -o rtk.tgz
echo '73a40ba6c7a1c4d2dc92f59976dfb043203e52d714d20efc906297a254a7a838  rtk.tgz' | sha256sum -c -
tar -xzf rtk.tgz rtk LICENSE
uv pip install --python "$(command -v python3)" --no-cache --target py --no-deps --only-binary :all: \
  graphifyy==0.9.139 tree-sitter-kotlin==1.2.0 tree-sitter==0.25.2 networkx==3.7 rapidfuzz==4.0.1 pyyaml==6.0.5
rev=4e9bcf344738873b4ae4601aee8be5a47262ddfa
fetch "https://codeload.github.com/tt-a1i/archify/tar.gz/$rev" |
  tar -xz --strip-components=1 "archify-$rev/archify/"{bin,renderers,assets/template.html,references,locales,schemas,shared,scripts,explainer,package.json,NOTICE,LICENSE,LICENSE-MIT,THIRD_PARTY_NOTICES.md}
for skill in tdd diagnosing-bugs improve-codebase-architecture; do
  fetch "https://raw.githubusercontent.com/mattpocock/skills/558baad362af1352fb24c7998d758ba15ed8d581/skills/engineering/$skill/SKILL.md" -o "$skill.md"
done
python3 -m unittest discover -s ../tools/agents -p test_session.py
python3 ../tools/agents/session.py smoke
