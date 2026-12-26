#!/usr/bin/env python3
"""Validate a signed tester APK and stage the immutable GitHub release assets.

No signing or upload occurs here. The caller must build the opt-in tester
channel using the existing preview3 signing identity, never a CI debug key.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
import zipfile

PACKAGE = "com.readingtogether.reader.preview3"
CERT_SHA256 = "6df7f6ce45759b457169defd35a7c87149122fd8285b4e179a092e89eeaa7068"
ASSET = "Vreso-preview.apk"
MANIFEST = "Vreso-preview.json"
CHECKSUM = ASSET + ".sha256"
MIN_VERSION_CODE = 6
# Match the Android updater's STABLE_VERSION, including optional hotfix numbers.
VERSION_PART = r"(?:0|[1-9][0-9]{0,8})"
STABLE_VERSION = re.compile(VERSION_PART + r"(?:\." + VERSION_PART + r"){2,3}")


def tool(build_tools: Path, name: str) -> Path:
    suffixes = (".bat", ".exe", "") if os.name == "nt" else ("",)
    for suffix in suffixes:
        candidate = build_tools / (name + suffix)
        if candidate.is_file():
            return candidate
    raise ValueError(f"Missing Android build tool {name} in {build_tools}")


def output(command: list[str | Path]) -> str:
    return subprocess.check_output([str(arg) for arg in command], text=True, stderr=subprocess.STDOUT)


def inspect(apk: Path, build_tools: Path, tag: str) -> dict:
    if not 1 <= apk.stat().st_size <= 256 * 1024 * 1024:
        raise ValueError("APK exceeds the update channel size limit")
    with zipfile.ZipFile(apk) as archive:
        bad = archive.testzip()
        if bad is not None:
            raise ValueError(f"Corrupt APK archive member: {bad}")
        if "AndroidManifest.xml" not in archive.namelist():
            raise ValueError("Not an Android application package")
    badging = output([tool(build_tools, "aapt2"), "dump", "badging", apk])
    package = re.search(r"^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'", badging, re.M)
    if package is None:
        raise ValueError("Cannot determine APK identity")
    package_name, code, name = package.group(1), int(package.group(2)), package.group(3)
    if package_name != PACKAGE or code < MIN_VERSION_CODE or not STABLE_VERSION.fullmatch(name):
        raise ValueError("Not a compatible preview3 update")
    if tag != f"v{name}":
        raise ValueError(f"Release tag {tag} does not match the embedded version {name}")
    if re.search(r"^application-debuggable", badging, re.M):
        raise ValueError("Refusing to publish a debuggable APK")
    for permission in ("REQUEST_INSTALL_PACKAGES", "UPDATE_PACKAGES_WITHOUT_USER_ACTION"):
        if f"uses-permission: name='android.permission.{permission}'" not in badging:
            raise ValueError(f"Tester channel not enabled: missing {permission}")
    tree = output([tool(build_tools, "aapt2"), "dump", "xmltree", "--file", "AndroidManifest.xml", apk])
    namespace = r'(?:http://schemas\.android\.com/apk/res/android:|android:)'
    marker = (r'A: ' + namespace + r'name[^\n]*="com\.readingtogether\.reader\.PREVIEW_UPDATE_CHANNEL"[^\n]*\n'
              r'\s+A: ' + namespace + r'value[^\n]*=(?:\(type 0x12\))?(?:true|"true"|0xffffffff|0x00000001)\s*$')
    if not re.search(marker, tree, re.M):
        raise ValueError("APK is missing the tester channel manifest marker")
    if not re.search(r"^native-code:.*'arm64-v8a'", badging, re.M):
        raise ValueError("APK is missing the physical ARM64 device architecture")
    signed = output([tool(build_tools, "apksigner"), "verify", "--verbose", "--print-certs", apk])
    certificates = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([0-9a-fA-F]{64})\s*$", signed, re.M)
    if [c.lower() for c in certificates] != [CERT_SHA256]:
        raise ValueError("APK signing certificate does not match the existing installed tester channel")
    if not re.search(r"^Verified using v[23](?:\.\d+)? scheme .*: true\s*$", signed, re.M):
        raise ValueError("APK has no verified modern v2/v3 signature")
    with apk.open("rb") as stream:
        digest = hashlib.file_digest(stream, "sha256").hexdigest()
    return dict(schemaVersion=1, packageName=package_name, versionCode=code, versionName=name,
                size=apk.stat().st_size, sha256=digest, assetName=ASSET)


def stage(source: Path, build_tools: Path, tag: str, dest: Path) -> dict:
    # Stage a private copy first, then validate the exact bytes that will be
    # published. A failed verification never leaves a seemingly usable release.
    if dest.exists():
        raise ValueError(f"Refusing to replace existing release directory: {dest}")
    dest.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix=".vresorelease-", dir=dest.parent) as tmp:
        staging = Path(tmp) / "release"
        staging.mkdir()
        apk = staging / ASSET
        shutil.copyfile(source, apk)
        metadata = inspect(apk, build_tools, tag)
        (staging / MANIFEST).write_text(json.dumps(metadata, indent=2) + "\n", encoding="utf-8")
        (staging / CHECKSUM).write_text(f"{metadata['sha256']}  {ASSET}\n", encoding="ascii")
        staging.rename(dest)
    return metadata


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", required=True, type=Path)
    parser.add_argument("--tag", required=True, help="Exact release tag v<APK versionName>")
    parser.add_argument("--out", required=True, type=Path, help="New empty release directory outside source control")
    default_sdk = os.getenv("ANDROID_HOME") or os.getenv("ANDROID_SDK_ROOT")
    parser.add_argument("--build-tools", type=Path,
                        default=Path(default_sdk) / "build-tools" / "35.0.0" if default_sdk else None)
    args = parser.parse_args()
    if args.build_tools is None:
        parser.error("Set ANDROID_HOME or specify --build-tools")
    try:
        metadata = stage(args.apk.resolve(strict=True), args.build_tools, args.tag, args.out.resolve())
    except (OSError, ValueError, zipfile.BadZipFile, subprocess.CalledProcessError) as exc:
        parser.exit(1, f"Release validation failed: {exc}\n")
    print(json.dumps(metadata, indent=2))


if __name__ == "__main__":
    main()
