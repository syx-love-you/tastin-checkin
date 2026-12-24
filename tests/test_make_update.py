"""Offline tests for the release manifest generator (no Android SDK or account)."""
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import make_update


class ManifestTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.root = Path(self.tmp.name)
        self.apk = self.root / "candidate.apk"
        self.apk.write_bytes(b"synthetic fixture, not an actual APK")
        self.out = self.root / "update.json"
        self.out.write_bytes(b"previous manifest")
        self.args = ["make_update.py", "--apk", str(self.apk), "--url",
                     "https://example.test/candidate.apk", "--out", str(self.out)]

    def test_reads_version_and_hashes_actual_input(self):
        completed = subprocess.CompletedProcess([], 0,
            stdout="package: name='com.tastin.checkin' versionCode='12' versionName='1.3'", stderr="")
        with patch.object(sys, "argv", self.args), patch.object(make_update.subprocess, "run", return_value=completed):
            self.assertEqual(make_update.main(), 0)
        manifest = json.loads(self.out.read_text(encoding="utf-8"))
        self.assertEqual(manifest["versionCode"], 12)
        self.assertEqual(manifest["versionName"], "1.3")
        self.assertEqual(manifest["sha256"], hashlib.sha256(self.apk.read_bytes()).hexdigest())
        self.assertFalse(manifest["force"])

    def test_failed_aapt_leaves_previous_manifest(self):
        completed = subprocess.CompletedProcess([], 1,
            stdout="versionCode='12' versionName='1.3'", stderr="bad APK")
        with patch.object(sys, "argv", self.args), patch.object(make_update.subprocess, "run", return_value=completed):
            with self.assertRaises(SystemExit):
                make_update.main()
        self.assertEqual(self.out.read_bytes(), b"previous manifest")

    def test_failed_replace_leaves_previous_manifest_and_no_temp_file(self):
        with patch.object(make_update.os, "replace", side_effect=OSError("denied")):
            with self.assertRaises(OSError):
                make_update.write_manifest(self.out, {"versionCode": 12})
        self.assertEqual(self.out.read_bytes(), b"previous manifest")
        self.assertEqual(set(self.root.iterdir()), {self.apk, self.out})


if __name__ == "__main__":
    unittest.main()
