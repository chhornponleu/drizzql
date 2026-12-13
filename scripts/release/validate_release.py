#!/usr/bin/env python3
"""Check release coordinates and required metadata before publishing."""

import os
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parents[2]
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
MODULES = ("drizzql-core", "drizzql-spring-boot-starter", "drizzql-kit")


def fail(message):
    print(f"Release validation failed: {message}", file=sys.stderr)
    raise SystemExit(1)


def main():
    tag = os.environ.get("DRIZZQL_RELEASE_TAG", "")
    if not re.fullmatch(
        r"v(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)\.(?:0|[1-9][0-9]*)"
        r"(?:-(?:alpha|beta|rc)\.(?:0|[1-9][0-9]*))?",
        tag,
    ):
        fail("tag must be vMAJOR.MINOR.PATCH or a vMAJOR.MINOR.PATCH-rc.N, -beta.N, or -alpha.N prerelease")
    version = tag[1:]
    parent = ET.parse(ROOT / "pom.xml").getroot()
    if parent.findtext("m:version", namespaces=NS) != version:
        fail(f"root POM version must match tag version {version}")
    licenses = parent.findall("m:licenses/m:license", NS)
    if not any(
        (license.findtext("m:name", default="", namespaces=NS).strip()
         and license.findtext("m:url", default="", namespaces=NS).strip())
        for license in licenses
    ):
        fail("choose the project license and declare its name and URL in the root POM")
    if not any((ROOT / name).is_file() for name in ("LICENSE", "LICENSE.md", "LICENSE.txt")):
        fail("add the chosen project license file to the repository")
    for module in MODULES:
        child = ET.parse(ROOT / module / "pom.xml").getroot()
        if child.findtext("m:parent/m:version", namespaces=NS) != version:
            fail(f"{module} parent version must match {version}")
        if child.find("m:version", NS) is not None:
            fail(f"{module} must inherit its version from the parent")
    print(f"Validated release {tag} and publishable module versions.")


if __name__ == "__main__":
    main()
