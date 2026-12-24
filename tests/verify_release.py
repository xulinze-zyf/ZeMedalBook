"""Check the Git index and, optionally, a release APK. Uses Python 3.10+."""
from hashlib import sha256
from pathlib import Path, PurePosixPath
from xml.etree import ElementTree
from zipfile import ZipFile
import argparse
import posixpath
import re
import subprocess

ROOT = Path(__file__).resolve().parents[1]
ANDROID = "{http://schemas.android.com/apk/res/android}"
SENSITIVE = re.compile(
    r"(^|/)(keys|secrets|work|build|\.env[^/]*|passwords?\.txt|shelf-key\.[^/]+)(/|$)"
    r"|\.(p12|pkcs12|pem|jks|key|pfx|keystore|hbk|hc|src|bin|ico|db|sqlite|zip|apk|aab|pdf|jpeg|jpg|docx|xlsx|log)(\.|$)",
    re.I,
)
CREDENTIAL = re.compile(
    rb"-----BEGIN [A-Z0-9 ]*PRIVATE KEY-----|(?:gh[pousr]_|github_pat_)[a-zA-Z0-9_]{20,}"
    rb"|https?://[^/\s:@]+:[^/\s@]+@|[A-Za-z]:[\\/]Users[\\/]|/[U]sers/[^/\s]+/|/[h]ome/[^/\s]+/"
)


def check(condition, reason):
    if not condition:
        raise SystemExit(reason)


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT)


def verify(apk):
    tracked = set(git("ls-files", "-z").decode().rstrip("\0").split("\0"))
    check(not git("diff", "--name-only"), "Stage intended changes before checking the index.")
    for name in sorted(tracked):
        check(not SENSITIVE.search(name), f"Unexpected tracked data file: {name}")
        if name.endswith(".png"):
            check(name in {f"docs/screenshots/{s}.png" for s in ("home", "pack", "wall", "about")},
                  f"Check screenshot manually before adding: {name}")
        f = ROOT / name
        check(f.is_file() and not f.is_symlink(), f"Check file type: {name}")
        if f.suffix in {".so", ".onnx", ".jar", ".png"}:
            continue
        data = f.read_bytes()
        check(not CREDENTIAL.search(data), f"Inspect local path or credential in {name}")
        if name.endswith(".md"):
            for link in re.findall(r'(?:\]\(|src=")([^)"]+)', data.decode()):
                if "://" not in link and not link.startswith("#"):
                    target = posixpath.normpath(posixpath.join(posixpath.dirname(name), link.split("#")[0]))
                    check(target in tracked, f"Broken link in {name}: {target}")

    manifest = ElementTree.parse(ROOT / "AndroidManifest.xml").getroot()
    version = manifest.get(ANDROID + "versionName")
    check(manifest.get("package") == "cn.local.medalbook", "Package mismatch")
    app = manifest.find("application")
    for key in ("allowBackup", "fullBackupContent", "usesCleartextTraffic"):
        check(app.get(ANDROID + key) == "false", f"Unexpected manifest value: {key}")
    check(app.get(ANDROID + "debuggable", "false") == "false", "Debug build")
    check(app.get(ANDROID + "dataExtractionRules") == "@xml/data_extraction_rules", "Missing transfer rules")
    for node in manifest:
        if node.tag.startswith("uses-permission"):
            check(node.get(ANDROID + "name") != "android.permission.INTERNET", "Review internet access")
    rules = ElementTree.parse(ROOT / "res/xml/data_extraction_rules.xml").getroot()
    domains = {"file", "root", "database", "sharedpref"}
    domains |= {"device_" + x for x in domains} | {"external"}
    for category in ("device-transfer", "cloud-backup"):
        excluded = {n.get("domain") for n in rules.findall(category + "/exclude") if n.get("path") == "."}
        check(domains <= excluded, f"Incomplete exclusions: {category}")
    for name in ["README.md", "README.en.md", "PRIVACY.md", "docs/privacy.en.md", "assets/book.js"]:
        check(version in (ROOT / name).read_text("utf-8"), f"Missing version in {name}")
    check("LicenseRef-MITNC-1.0" in (ROOT / "LICENSE").read_text("utf-8"), "License mismatch")
    print(f"{len(tracked)} tracked files checked, version {version}")

    if apk:
        expected = {n: n for n in tracked if n.startswith("assets/")}
        expected.update({"assets/ze-license.txt": "LICENSE", "assets/components.txt": "THIRD_PARTY_NOTICES.md"})
        expected.update({n[5:]: n for n in tracked if n.startswith("libs/lib/")})
        with ZipFile(apk) as z:
            check(not z.testzip(), "APK read error")
            check(len(z.namelist()) == len(set(z.namelist())), "Duplicate APK entries")
            check({n for n in z.namelist() if n.startswith(("assets/", "lib/"))} == set(expected),
                  "Unexpected or missing bundled files")
            for name in z.namelist():
                check(".." not in PurePosixPath(name).parts and not SENSITIVE.search(name), f"Inspect APK entry {name}")
            for name, src in expected.items():
                check(z.read(name) == (ROOT / src).read_bytes(), f"APK differs from source: {name}")
        print(f"APK assets and libraries match. SHA-256 {sha256(apk.read_bytes()).hexdigest()}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("apk", nargs="?", type=Path)
    verify(parser.parse_args().apk)
