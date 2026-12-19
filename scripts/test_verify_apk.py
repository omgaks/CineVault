import io
import unittest
import zipfile
from verify_apk import ELF, TARGETS, REQUIRED, verify_native


class Packaging(unittest.TestCase):
    def fixture(self, target, omit=None, wrong=False):
        archive = zipfile.ZipFile(io.BytesIO(), "w")
        self.addCleanup(archive.close)
        for abi in TARGETS[target]:
            size, machine = ELF[abi]
            for name in REQUIRED - {omit}:
                header = bytearray(64)
                header[:6] = b"\x7fELF" + bytes([size, 1])
                header[16] = 3
                header[18] = 0 if wrong else machine
                archive.writestr(f"lib/{abi}/{name}", header)
        return archive

    def test_selection(self):
        for target, expected in TARGETS.items():
            self.assertEqual(set(verify_native(self.fixture(target), target)), expected)

    def test_reject_incomplete_or_foreign(self):
        for name in REQUIRED:
            self.assertRaises(ValueError, verify_native, self.fixture("arm32", name), "arm32")
        self.assertRaises(ValueError, verify_native, self.fixture("arm64"), "universal")
        self.assertRaises(ValueError, verify_native, self.fixture("universal"), "arm64")
        self.assertRaises(ValueError, verify_native, self.fixture("arm32", wrong=True), "arm32")
