#!/usr/bin/env python3
"""Fail closed unless both version fields exceed the published APK history."""

import json
import re
import subprocess
import sys
from pathlib import Path


VERSION = r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)"
REPOSITORY = r"[A-Za-z0-9](?:[A-Za-z0-9-]{0,37}[A-Za-z0-9])?/[A-Za-z0-9._-]{1,100}"


def version_parts(name, historical=False):
    pattern = r"[vV]?" + VERSION + r"(?:[-+][A-Za-z0-9.+-]+)?" if historical else VERSION
    match = re.fullmatch(pattern, name)
    if not match:
        raise ValueError(f"unrecognized version: {name!r}")
    return tuple(map(int, match.groups()))


def read_badging(badging):
    match = re.search(
        r"^package: .* versionCode='([1-9][0-9]*)' versionName='([^']+)'",
        badging,
        re.MULTILINE,
    )
    if not match:
        raise ValueError("could not read APK versionCode and versionName")
    return int(match[1]), version_parts(match[2], historical=True)


def published_releases(repo):
    response = subprocess.check_output(
        ["gh", "api", "--paginate", "--slurp", f"repos/{repo}/releases?per_page=100"],
        text=True,
    )
    pages = json.loads(response)
    # A successful request to a repository with no releases returns [[]].
    if not isinstance(pages, list) or not pages or not all(isinstance(p, list) for p in pages):
        raise ValueError("unexpected GitHub releases response")
    return (release for page in pages for release in page)


def apk_badging(repo, asset_id, aapt, scratch):
    if type(asset_id) is not int or asset_id <= 0:
        raise ValueError("invalid GitHub release asset ID")
    output = scratch.open("xb")
    try:
        with output:
            subprocess.run(
                ["gh", "api", "-H", "Accept: application/octet-stream",
                 f"repos/{repo}/releases/assets/{asset_id}"],
                stdout=output,
                check=True,
            )
        return subprocess.check_output([aapt, "dump", "badging", str(scratch)], text=True)
    finally:
        scratch.unlink()


def check_version(repo, name, code, aapt, scratch):
    if not re.fullmatch(REPOSITORY, repo) or repo.split("/")[1] in (".", ".."):
        raise ValueError("expected a GitHub owner/repository")
    candidate_name = version_parts(name)
    if not re.fullmatch(r"[1-9][0-9]*", code):
        raise ValueError("candidate versionCode must be a positive integer")
    candidate_code = int(code)
    max_code = 0
    max_name = None
    for release in published_releases(repo):
        if release["draft"]:
            continue
        for asset in release["assets"]:
            if not asset["name"].lower().endswith(".apk"):
                continue
            tag = release["tag_name"]
            try:
                apk_code, apk_name = read_badging(apk_badging(repo, asset["id"], aapt, scratch))
                # The updater compares the tag, while Android compares the APK code.
                max_name = max(max_name or apk_name, apk_name, version_parts(tag, historical=True))
                max_code = max(max_code, apk_code)
            except (OSError, ValueError, subprocess.SubprocessError) as error:
                raise ValueError(f"{tag}/{asset['name']}: {error}") from error
    if max_name is None:
        print(f"No published APKs in {repo}; checking a first APK release.")
    else:
        previous_name = ".".join(map(str, max_name))
        if candidate_code <= max_code or candidate_name <= max_name:
            raise ValueError(
                f"{name} ({code}) must exceed published maxima "
                f"versionName={previous_name}, versionCode={max_code}"
            )
        print(f"{name} ({code}) exceeds published maxima {previous_name} ({max_code}).")


if __name__ == "__main__":
    if len(sys.argv) != 6:
        sys.exit(f"Usage: {sys.argv[0]} OWNER/REPO VERSION CODE AAPT SCRATCH_APK")
    try:
        check_version(*sys.argv[1:5], Path(sys.argv[5]))
    except (OSError, ValueError, KeyError, TypeError, subprocess.SubprocessError) as error:
        sys.exit(f"Release version check failed: {error}")
