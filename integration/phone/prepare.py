"""Prepare a separate checkout of the pinned Phone revision for Cataloge RS integration tests."""
from pathlib import Path
import subprocess
import sys

REVISION = "80f5badb94577f3c5d6750cd53fb205a3f9930e9"
APP = Path(sys.argv[1]).resolve()
LIBRARY = Path(__file__).resolve().parents[2]
PATCH = Path(__file__).with_name("boundary.patch")
OLD = "org.koitharu.kotatsu.parsers"
NEW = "org.zeravrix.cataloge.rs"


def git(*args):
    return subprocess.check_output(["git", *args], cwd=APP).decode().strip()


def write(path, text):
    path.write_text(text, encoding="utf-8", newline="\n")


if git("rev-parse", "HEAD") != REVISION or git("status", "--porcelain"):
    raise SystemExit("Use a clean Phone checkout at " + REVISION)
if LIBRARY != APP.parent / "zeravrix-cataloge-rs":
    raise SystemExit("Check out zeravrix-cataloge-rs next to the Phone directory")
files = [p for p in (APP / "app/src").rglob("*.kt") if OLD in p.read_text(encoding="utf-8")]
if len(files) != 319:
    raise SystemExit(f"Expected 319 Kotlin consumers, found {len(files)}")
build = APP / "app/build.gradle"
script = build.read_text(encoding="utf-8").replace(OLD, NEW)
start = script.index("\tdef parsersVersion = ")
end = script.index("\n\t\texclude group: 'org.json'", start)
script = script[:start] + '\timplementation("org.zeravrix:zeravrix-cataloge-rs:1.0.0") {' + script[end:]
settings = APP / "settings.gradle"
versions = APP / "gradle/libs.versions.toml"

git("apply", "--check", str(PATCH))
git("apply", str(PATCH))
for p in (APP / "app/src").rglob("*.kt"):
    text = p.read_text(encoding="utf-8")
    if OLD in text:
        write(p, text.replace(OLD, NEW))
write(build, script)
write(settings, settings.read_text(encoding="utf-8").rstrip() + '\nincludeBuild("../zeravrix-cataloge-rs")\n')
write(versions, versions.read_text(encoding="utf-8").replace('parsers = "4d1e521aef"\n', ''))
print(f"Updated {len(files)} Phone Kotlin consumers and selected the local Cataloge RS composite.")
