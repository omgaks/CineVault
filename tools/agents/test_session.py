"""Offline tests; no third-party tools or Android SDK required."""
import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
import session

class WorkbenchTests(unittest.TestCase):
    def test_missing_tools_fallback(self):
        with TemporaryDirectory() as directory:
            state = session.readiness(Path(directory))
            self.assertFalse(state["core_ready"])
            result = session.plan(["bug", "ci", "bug"], state)
            self.assertEqual(list(result["routes"]), ["bug", "ci"])
            self.assertIn("ordinary Git", result["fallback"])

    def test_receipt_matches_inputs_and_tools(self):
        with TemporaryDirectory() as directory:
            root = Path(directory)
            for name in session.INPUTS:
                path = root / "tools/agents" / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(name)
            for paths in session.TOOLS.values():
                for name in paths:
                    path = root / ".cv-tools" / name
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.touch()
            receipt = root / ".cv-tools/smoke-receipt.json"
            receipt.write_text(json.dumps({"fingerprint": session.fingerprint(root)}))
            self.assertTrue(session.readiness(root)["core_ready"])
            self.assertFalse(session.readiness(root)["optional_lab_files_present"]["adb_present"])
            (root / "tools/agents/cv").write_text("changed")
            self.assertFalse(session.readiness(root)["core_ready"])
            receipt.write_text("broken json")
            self.assertFalse(session.readiness(root)["core_ready"])

    def test_specialist_routes_have_honest_limits(self):
        state = {"core_ready": False}
        result = session.plan(["picture", "audio", "interop", "ui"], state)
        text = json.dumps(result["routes"])
        for phrase in ("synthetic", "no autonomous DSP", "not installed", "no proprietary"):
            self.assertIn(phrase, text)

if __name__ == "__main__":
    unittest.main()
