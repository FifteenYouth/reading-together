"""Host tests for the release gate and atomically staged metadata."""
import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("release_packager", Path(__file__).with_name("package-preview-release.py"))
package = importlib.util.module_from_spec(spec)
spec.loader.exec_module(package)

BADGING = "\n".join([
    "package: name='com.readingtogether.reader.preview3' versionCode='6' versionName='0.2.4'",
    "uses-permission: name='android.permission.REQUEST_INSTALL_PACKAGES'",
    "uses-permission: name='android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION'",
    "native-code: 'arm64-v8a' 'x86_64'",
])
# Real Build Tools 35.0.0 uses expanded Android XML namespace names.
TREE = ('          E: meta-data (line=48)\n'
        '            A: http://schemas.android.com/apk/res/android:name(0x01010003)="com.readingtogether.reader.PREVIEW_UPDATE_CHANNEL" (Raw: "com.readingtogether.reader.PREVIEW_UPDATE_CHANNEL")\n'
        '            A: http://schemas.android.com/apk/res/android:value(0x01010024)=true\n')
SIGNED = "\n".join([
    "Verifies", "Verified using v2 scheme (APK Signature Scheme v2): true",
    "Signer #1 certificate SHA-256 digest: " + package.CERT_SHA256,
])


class ReleasePackagerTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        self.apk = self.root / "app-preview.apk"
        with zipfile.ZipFile(self.apk, "w") as archive:
            archive.writestr("AndroidManifest.xml", b"test fixture only")
        self.dest = self.root / "release"

    def stage(self, badge=BADGING, signature=SIGNED, tag="v0.2.4", tree=TREE):
        with patch.object(package, "tool", side_effect=lambda _, name: Path(name)), patch.object(
            package, "output", side_effect=lambda command: (tree if "xmltree" in command else badge) if command[0].name == "aapt2" else signature
        ):
            return package.stage(self.apk, self.root, tag, self.dest)

    def test_exact_staged_bytes_and_immutable_metadata(self):
        import hashlib
        import json
        manifest = self.stage()
        self.assertEqual(manifest["versionCode"], 6)
        self.assertEqual(manifest["packageName"], package.PACKAGE)
        self.assertEqual(manifest["sha256"], hashlib.sha256(self.apk.read_bytes()).hexdigest())
        self.assertEqual((self.dest / package.ASSET).read_bytes(), self.apk.read_bytes())
        self.assertEqual(json.loads((self.dest / package.MANIFEST).read_text()), manifest)
        with self.assertRaises(ValueError): self.stage()

    def test_hotfix_version_matches_the_update_client(self):
        for version in ("0.2", "0.2.10.01", "0.2.10.1.1", "0.2.10.1-beta"):
            with self.subTest(version=version), self.assertRaises(ValueError):
                self.stage(badge=BADGING.replace("0.2.4", version), tag="v" + version)
        manifest = self.stage(badge=BADGING.replace("0.2.4", "0.2.10.1"), tag="v0.2.10.1")
        self.assertEqual("0.2.10.1", manifest["versionName"])

    def test_false_or_missing_update_marker_is_rejected(self):
        for tree in (TREE.replace("=true", "=false"), TREE.replace("PREVIEW_UPDATE_CHANNEL", "OTHER")):
            with self.subTest(tree=tree):
                with self.assertRaises(ValueError): self.stage(tree=tree)
                self.assertFalse(self.dest.exists())

    def test_wrong_package_signer_tag_permissions_or_debug_are_rejected(self):
        invalid = [
            (BADGING.replace(".preview3", ""), SIGNED, "v0.2.4"),
            (BADGING, SIGNED.replace(package.CERT_SHA256, "f" * 64), "v0.2.4"),
            (BADGING, SIGNED, "v0.2.5"),
            (BADGING.replace("REQUEST_INSTALL_PACKAGES", "OTHER"), SIGNED, "v0.2.4"),
            (BADGING + "\napplication-debuggable", SIGNED, "v0.2.4"),
            (BADGING.replace("versionCode='6'", "versionCode='5'"), SIGNED, "v0.2.4"),
            (BADGING, SIGNED + "\nSigner #2 certificate SHA-256 digest: " + "f" * 64, "v0.2.4"),
        ]
        for badge, signature, tag in invalid:
            with self.subTest(badge=badge, signature=signature, tag=tag):
                with self.assertRaises(ValueError): self.stage(badge, signature, tag)
                self.assertFalse(self.dest.exists())


if __name__ == "__main__": unittest.main()
