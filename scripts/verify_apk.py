"""Fail closed on absent, foreign, duplicated or mislabelled native code."""
import hashlib
import json
import os
from pathlib import Path
import re
import sys
import zipfile

ELF = {"arm64-v8a": (2, 183), "armeabi-v7a": (1, 40)}
TARGETS = {"arm64": {"arm64-v8a"}, "arm32": {"armeabi-v7a"}, "universal": set(ELF)}
REQUIRED = {"libandroidx.graphics.path.so", "libffmpegJNI.so", "libonnxruntime.so", "libsherpa-onnx-jni.so",
            "liblanguage_id_l2c_jni.so", "libtranslate_jni.so"}


def verify_native(archive, target):
    inventory = {}
    for entry in archive.infolist():
        if not entry.filename.startswith("lib/") or not entry.filename.endswith(".so"):
            continue
        _, abi, name = entry.filename.split("/")
        names = inventory.setdefault(abi, set())
        if abi not in TARGETS[target] or name in names:
            raise ValueError(entry.filename)
        names.add(name)
        with archive.open(entry) as lib:
            header = lib.read(64)
        if (len(header) != 64 or header[:4] != b"\x7fELF" or header[5] != 1
                or header[16:18] != b"\x03\x00"
                or (header[4], int.from_bytes(header[18:20], "little")) != ELF[abi]):
            raise ValueError("Invalid shared object " + entry.filename)
    for abi in TARGETS[target]:
        missing = REQUIRED - inventory.get(abi, set())
        if missing:
            raise ValueError(f"{abi} missing {sorted(missing)}")
    if len({frozenset(names) for names in inventory.values()}) != 1:
        raise ValueError("Universal native library sets differ")
    return {abi: sorted(names) for abi, names in inventory.items()}


def main(directory, target):
    root = Path(directory)
    meta = json.loads((root / "output-metadata.json").read_text())
    item, = meta["elements"]
    apk = root / item["outputFile"]
    sha = os.environ["GITHUB_SHA"]
    version = item["versionName"]
    code = item["versionCode"]
    if not re.fullmatch("[a-f0-9]{40}", sha) or not re.fullmatch(r"[0-9.]+", version):
        raise ValueError("Invalid build identity")
    if code != int(os.environ["CINEVAULT_BUILD_NUMBER"]):
        raise ValueError("Unexpected build number")
    with zipfile.ZipFile(apk) as archive:
        native = verify_native(archive, target)
        if not any(sha.encode() in archive.read(n) for n in archive.namelist() if n.endswith(".dex")):
            raise ValueError("Missing embedded source commit")
    name = f"CineVault-{version}-b{code}-{target}-{sha}.apk"
    record = dict(file=name, version=version, build=code, commit=sha, architecture=target,
                  application=meta["applicationId"], native=native,
                  sha256=hashlib.sha256(apk.read_bytes()).hexdigest(), bytes=apk.stat().st_size)
    report = json.dumps(record, sort_keys=True)
    print(report)
    Path("build-record.json").write_text(report + "\n")
    with open(os.environ["GITHUB_STEP_SUMMARY"], "a") as summary:
        print("    " + report, file=summary)
    apk.rename(root / name)
    with open(os.environ["GITHUB_OUTPUT"], "a") as output:
        print(f"apk={root / name}", file=output)


if __name__ == "__main__":
    main(*sys.argv[1:])
