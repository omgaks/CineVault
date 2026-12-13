"""Check the persisted schema in R8 output, including fields omitted from mapping.txt."""

from pathlib import Path
from struct import unpack_from
import sys


def pairing_fields(dex):
    # DEX header offsets are defined by the Android DEX file format.
    if not dex.startswith(b"dex\n"):
        raise ValueError("Expected a DEX file")
    strings = unpack_from("<I", dex, 0x3C)[0]
    types = unpack_from("<I", dex, 0x44)[0]
    count, fields = unpack_from("<II", dex, 0x50)

    def string(index):
        offset = unpack_from("<I", dex, strings + 4 * index)[0]
        # Skip the ULEB128 length. All descriptors of interest are ASCII.
        while dex[offset] & 0x80:
            offset += 1
        return dex[offset + 1:dex.index(b"\0", offset + 1)]

    def descriptor(index):
        return string(unpack_from("<I", dex, types + 4 * index)[0])

    for i in range(count):
        owner, kind, name = unpack_from("<HHI", dex, fields + 8 * i)
        if descriptor(owner) == b"Lcom/sole/cinevault/sync/PairedDevice;":
            if descriptor(kind) == b"Ljava/lang/String;":
                yield string(name)


if __name__ == "__main__":
    files = list(Path(sys.argv[1]).rglob("classes*.dex"))
    if not files:
        raise SystemExit("No minified DEX files found")
    actual = {field for path in files for field in pairing_fields(path.read_bytes())}
    if actual != {b"id", b"name", b"keyB64"}:
        raise SystemExit("Missing or renamed PairedDevice fields in minified DEX")
    print("Verified PairedDevice.id, name and keyB64 in release DEX")
