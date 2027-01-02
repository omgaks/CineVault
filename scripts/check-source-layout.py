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

# Frozen Kotlin JNI declarations from the original ABI. Changes need a reviewed native upgrade.
signatures = []
for path in sorted(bindings.glob("*.kt")):
    for declaration in re.findall(r'external fun [^\n(]+\([^)]*\)(?:: [^\n]+)?', path.read_text()):
        signatures.append(path.stem + " " + " ".join(declaration.split()))
if signatures != Path("scripts/sherpa-jni.txt").read_text().splitlines():
    raise SystemExit("Sherpa JNI declaration mismatch")

from xml.etree import ElementTree
for name in ("backup_rules", "data_extraction_rules"):
    rules = ElementTree.parse(root / f"main/res/xml/{name}.xml").getroot()
    for section in ([rules] if name == "backup_rules" else list(rules)):
        paths = {node.get("path") for node in section.findall("exclude") if node.get("domain") == "file"}
        for directory in ("whisper-tiny-int8/", "whisper-base-int8/", "whisper-small-int8/", "voice_kws_v1/"):
            if directory not in paths:
                raise SystemExit(f"Missing backup exclusion in {section.tag}: {directory}")
