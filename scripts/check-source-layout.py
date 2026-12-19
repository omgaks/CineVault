from pathlib import Path
import re

root = Path("app/src")
bindings = root / "main/java/com/k2fsa/sherpa/onnx"
expected = "FeatureConfig HomophoneReplacerConfig KeywordSpotter OfflineRecognizer OfflineStream OnlineModelConfigs OnlineStream QnnConfig Vad".split()
for name in expected:
    if not (bindings / (name + ".kt")).is_file():
        raise SystemExit("Missing binding " + name)
for path in root.rglob("*"):
    if path.suffix not in (".java", ".kt"):
        continue
    if re.search(r"/src/[^/]+/(java|kotlin)/", "/" + path.relative_to(root).as_posix()):
        raise SystemExit(f"Nested source root in {path}")
    binding = re.search(r"^package\s+com\.k2fsa\.sherpa\.onnx\b", path.read_text(), re.M)
    if bool(binding) != (path.parent == bindings):
        raise SystemExit(f"Unexpected Sherpa binding location or package in {path}")
