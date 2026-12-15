import importlib.util
import json
import subprocess
import unittest
from pathlib import Path
from unittest.mock import patch


spec = importlib.util.spec_from_file_location(
    "release_version", Path(__file__).resolve().parents[1] / "check-release-version.py"
)
release_version = importlib.util.module_from_spec(spec)
spec.loader.exec_module(release_version)


def release(tag, asset_id, draft=False):
    return {
        "tag_name": tag,
        "draft": draft,
        "assets": [{"id": asset_id, "name": f"{tag}.apk"}],
    }


def badging(code, name):
    return f"package: name='com.bugenzhao.mnga' versionCode='{code}' versionName='{name}'\n"


class ReleaseVersionTest(unittest.TestCase):
    def check(self, name="1.2.3", code="10203"):
        release_version.check_version("yifgu/LumaGA", name, code, "aapt", Path("unused.apk"))

    @patch.object(release_version, "apk_badging")
    @patch("subprocess.check_output")
    def test_scans_every_page_and_uses_actual_apk_code(self, api, apk):
        api.return_value = json.dumps([
            [release("v1.1.22", 1), release("v99.0.0", 2, draft=True)],
            [release("v1.2.2", 3)],
        ])
        apk.side_effect = lambda repo, asset, aapt, scratch: {
            1: badging(10300, "1.1.22"),
            3: badging(10202, "1.2.2"),
        }[asset]

        with self.assertRaisesRegex(ValueError, "versionName=1.2.2, versionCode=10300"):
            self.check()
        with self.assertRaisesRegex(ValueError, "must exceed"):
            self.check("1.2.2", "10301")
        self.check("1.2.3", "10301")

    @patch("subprocess.check_output")
    def test_an_empty_history_is_not_an_api_failure(self, api):
        api.return_value = "[[]]"
        self.check("1.0.0", "10000")
        api.return_value = "[]"
        with self.assertRaisesRegex(ValueError, "unexpected GitHub releases response"):
            self.check()
        api.side_effect = subprocess.CalledProcessError(1, ["gh", "api"])
        with self.assertRaises(subprocess.CalledProcessError):
            self.check()

    @patch.object(release_version, "apk_badging", return_value="not APK package metadata")
    @patch("subprocess.check_output", return_value=json.dumps([[release("v1.2.2", 1)]]))
    def test_unreadable_historical_apk_fails_closed(self, api, apk):
        with self.assertRaisesRegex(ValueError, r"v1\.2\.2/v1\.2\.2\.apk:.*could not read"):
            self.check()

    @patch("subprocess.check_output")
    def test_invalid_repo_does_not_query_github(self, api):
        with self.assertRaisesRegex(ValueError, "expected a GitHub owner/repository"):
            release_version.check_version("owner/..", "1.2.3", "10203", "aapt", Path("unused.apk"))
        api.assert_not_called()
