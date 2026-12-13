import contextlib
import io
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import validate_release


class ReleaseValidationTest(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.root = Path(self.directory.name)
        self.write_poms("1.2.3", with_license=True)
        (self.root / "LICENSE").write_text("Example license", encoding="utf-8")

    def write_poms(self, version, with_license):
        license_xml = (
            "<licenses><license><name>Example</name><url>https://example.com/license</url>"
            "</license></licenses>"
            if with_license else ""
        )
        (self.root / "pom.xml").write_text(
            '<project xmlns="http://maven.apache.org/POM/4.0.0">'
            f"<version>{version}</version>{license_xml}</project>", encoding="utf-8"
        )
        for module in validate_release.MODULES:
            path = self.root / module
            path.mkdir(exist_ok=True)
            (path / "pom.xml").write_text(
                '<project xmlns="http://maven.apache.org/POM/4.0.0">'
                f"<parent><version>{version}</version></parent></project>", encoding="utf-8"
            )

    def run_validation(self, tag):
        with patch.object(validate_release, "ROOT", self.root), \
             patch.dict(os.environ, {"DRIZZQL_RELEASE_TAG": tag}), \
             contextlib.redirect_stderr(io.StringIO()), \
             contextlib.redirect_stdout(io.StringIO()):
            validate_release.main()

    def test_accepts_matching_release_and_prerelease(self):
        self.run_validation("v1.2.3")
        self.write_poms("1.2.3-rc.1", with_license=True)
        self.run_validation("v1.2.3-rc.1")

    def test_rejects_invalid_tag_and_mismatched_version(self):
        for tag in ("v1.2.3-SNAPSHOT", "v01.2.3", "v1.2.4", "v1.2.٣"):
            with self.subTest(tag=tag), self.assertRaises(SystemExit):
                self.run_validation(tag)

    def test_rejects_missing_license(self):
        self.write_poms("1.2.3", with_license=False)
        with self.assertRaises(SystemExit):
            self.run_validation("v1.2.3")
        self.write_poms("1.2.3", with_license=True)
        (self.root / "LICENSE").unlink()
        with self.assertRaises(SystemExit):
            self.run_validation("v1.2.3")

    def test_rejects_mismatched_module_version(self):
        path = self.root / "drizzql-kit" / "pom.xml"
        path.write_text(path.read_text().replace("1.2.3", "1.2.4"))
        with self.assertRaises(SystemExit):
            self.run_validation("v1.2.3")


if __name__ == "__main__":
    unittest.main()
