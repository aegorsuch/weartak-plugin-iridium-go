"""Publish the TAK.gov signed prototype to its GitHub mirror."""

import hashlib
import json
import os
from pathlib import Path
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

REPOSITORY = "aegorsuch/weartak-plugin-iridium-go"
PROJECT = "weartak-plugins/weartak-plugin-iridium-go"
TAG = "TAK.gov-Forge-CI-CD-Pipeline-Release"
MARKER = "weartak-iridium-ci-release-v1"
OUTPUT = Path("app/build/outputs/apk/release")
APACHE_URL = "https://www.apache.org/licenses/LICENSE-2.0.txt"
APACHE_SHA256 = "cfc7749b96f63bd31c3c42b5c471bf756814053e847c10f3eb003417bc523d30"


class PublishError(Exception):
    pass


class SafeRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        if urllib.parse.urlsplit(newurl).scheme != "https":
            raise PublishError("Refusing non-HTTPS redirect")
        redirected = super().redirect_request(req, fp, code, msg, headers, newurl)
        if redirected is not None:
            redirected.remove_header("Authorization")
        return redirected


class GitHub:
    def __init__(self, token):
        self.token = token
        self.opener = urllib.request.build_opener(SafeRedirect())

    def request(self, method, path, data=None, *, upload=False, missing_ok=False):
        host = "https://uploads.github.com" if upload else "https://api.github.com"
        headers = {
            "Authorization": f"Bearer {self.token}",
            "Accept": "application/vnd.github+json",
            "X-GitHub-Api-Version": "2022-11-28",
            "User-Agent": "WearTAK-Iridium-Forge",
        }
        if data is not None and not upload:
            data = json.dumps(data).encode()
            headers["Content-Type"] = "application/json"
        elif upload:
            headers["Content-Type"] = "application/octet-stream"
        request = urllib.request.Request(
            f"{host}/repos/{REPOSITORY}/{path}", data=data, headers=headers, method=method
        )
        try:
            with self.opener.open(request, timeout=120) as response:
                body = response.read()
                return json.loads(body) if body else None
        except urllib.error.HTTPError as error:
            if missing_ok and error.code == 404:
                return None
            raise PublishError(f"GitHub {method} failed with HTTP {error.code}") from None
        except urllib.error.URLError:
            raise PublishError("GitHub request failed") from None

    def asset_digest(self, asset_id):
        request = urllib.request.Request(
            f"https://api.github.com/repos/{REPOSITORY}/releases/assets/{asset_id}",
            headers={
                "Authorization": f"Bearer {self.token}",
                "Accept": "application/octet-stream",
                "X-GitHub-Api-Version": "2022-11-28",
                "User-Agent": "WearTAK-Iridium-Forge",
            },
        )
        try:
            with self.opener.open(request, timeout=120) as response:
                return hashlib.sha256(response.read()).hexdigest()
        except urllib.error.URLError:
            raise PublishError("Could not verify uploaded release asset") from None

    def assets(self, release_id):
        result = []
        for page in range(1, 101):
            batch = self.request("GET", f"releases/{release_id}/assets?per_page=100&page={page}")
            result.extend(batch)
            if len(batch) < 100:
                return result
        raise PublishError("Too many release assets")


def configuration(env):
    required = ("GITHUB_RELEASE_TOKEN", "CI_PIPELINE_IID", "CI_PIPELINE_URL", "CI_COMMIT_SHA")
    if any(not env.get(name) for name in required):
        raise PublishError("Missing release token or pipeline metadata")
    if (
        env.get("CI_SERVER_HOST") != "git.tak.gov"
        or env.get("CI_PROJECT_PATH") != PROJECT
        or env.get("CI_PIPELINE_SOURCE") != "push"
        or env.get("CI_COMMIT_BRANCH") != "main"
        or env.get("CI_DEFAULT_BRANCH") != "main"
        or env.get("CI_COMMIT_REF_PROTECTED") != "true"
    ):
        raise PublishError("Publication requires a protected TAK.gov main push")
    if not re.fullmatch(r"[1-9][0-9]{0,3}", env["CI_PIPELINE_IID"]):
        raise PublishError("Invalid pipeline IID")
    if not re.fullmatch(r"[0-9a-f]{40,64}", env["CI_COMMIT_SHA"]):
        raise PublishError("Invalid source commit")
    url = urllib.parse.urlsplit(env["CI_PIPELINE_URL"])
    if url.scheme != "https" or url.netloc != "git.tak.gov":
        raise PublishError("Invalid pipeline URL")
    return {
        "token": env["GITHUB_RELEASE_TOKEN"],
        "iid": int(env["CI_PIPELINE_IID"]),
        "sha": env["CI_COMMIT_SHA"],
        "url": env["CI_PIPELINE_URL"],
    }


def artifact(root, iid, sha):
    directory = root / OUTPUT
    apk = directory / "app-release.apk"
    data = apk.read_bytes()
    digest = hashlib.sha256(data).hexdigest()
    if (directory / "verified-apk.sha256").read_text().strip() != f"{digest}  {OUTPUT.as_posix()}/app-release.apk":
        raise PublishError("Release APK does not match the signing verification checksum")
    metadata = json.loads((directory / "output-metadata.json").read_text())
    elements = metadata.get("elements", [])
    if (
        metadata.get("applicationId") != "com.weartak.plugin.iridiumgo"
        or metadata.get("variantName") != "release"
        or len(elements) != 1
        or elements[0].get("outputFile") != apk.name
        or elements[0].get("versionCode") != 10000 + iid
    ):
        raise PublishError("Unexpected release APK metadata")
    version = elements[0].get("versionName", "")
    match = re.fullmatch(rf"0\.1\.0-dev-p{iid}\+([0-9a-fA-F]{{7,64}})", version)
    if not match or not sha.startswith(match.group(1).lower()):
        raise PublishError("Unexpected release APK version")
    return data, digest, version


def dependency_notice(root):
    approved = set((root / "ci/release-dependencies.txt").read_text().splitlines())
    report = (root / "ci-release-dependencies.txt").read_text()
    resolved = set()
    for line in report.splitlines():
        match = re.search(r"(?:\+---|\\---)\s+([\w.-]+):([\w.-]+):([^\s]+)(?:\s+->\s+([^\s(]+))?", line)
        if match:
            group, name, version, selected = match.groups()
            resolved.add(f"{group}:{name}:{selected or version}")
        elif re.search(r"(?:\+---|\\---)\s+", line) and "project :sdk" not in line:
            raise PublishError("Unrecognized runtime dependency in Gradle report")
        if " FAILED" in line:
            raise PublishError("Gradle dependency resolution failed")
    if not resolved or not resolved <= approved:
        raise PublishError("Release dependencies changed; review their licenses before publishing")
    return (
        "WearTAK Iridium GO runtime dependency notices\n\n"
        "The following resolved components are licensed under Apache License 2.0. "
        "A copy is provided in Apache-2.0.txt. The SDK source and its GPL license "
        "and additional permission are included in the linked source repository.\n\n"
        + "\n".join(sorted(resolved)) + "\n"
    ).encode()


def apache_license():
    try:
        with urllib.request.urlopen(APACHE_URL, timeout=30) as response:
            data = response.read()
    except urllib.error.URLError:
        raise PublishError("Could not retrieve Apache license text") from None
    if hashlib.sha256(data).hexdigest() != APACHE_SHA256:
        raise PublishError("Apache license text did not match the pinned digest")
    return data


def prior_state(release):
    matches = re.findall(rf"<!-- {MARKER} (\{{.*?\}}) -->", release.get("body") or "")
    if len(matches) != 1 or release.get("tag_name") != TAG:
        raise PublishError("Existing release is not owned by this publisher")
    try:
        state = json.loads(matches[0])
    except ValueError:
        raise PublishError("Invalid release provenance") from None
    if type(state.get("iid")) is not int or state["iid"] <= 0:
        raise PublishError("Invalid release pipeline IID")
    return state


def publish(api, config, data, digest, version, notices, apache, license_text, sdk_permission):
    for attempt in range(12):
        ref = api.request("GET", "git/ref/heads/main", missing_ok=True)
        if ref and ref.get("object", {}).get("sha") == config["sha"]:
            break
        if attempt == 11:
            raise PublishError("GitHub main does not match the pipeline source")
        time.sleep(10)

    tag = urllib.parse.quote(TAG, safe="")
    release = api.request("GET", f"releases/tags/{tag}", missing_ok=True)
    if release:
        previous = prior_state(release)
        if previous["iid"] > config["iid"]:
            print("Skipping older pipeline")
            return
        if previous["iid"] == config["iid"] and (
            previous.get("sha") != config["sha"] or previous.get("sha256") != digest
        ):
            raise PublishError("Pipeline provenance differs from existing release")
    state = {"iid": config["iid"], "sha": config["sha"], "sha256": digest}
    body = (
        "**Prototype only. Not for operational or emergency use.** "
        "Iridium GO registration, satellite messaging and SOS are not implemented or hardware-verified.\n\n"
        f"- Version: {version}\n- [TAK.gov pipeline]({config['url']})\n"
        f"- [Corresponding source](https://github.com/{REPOSITORY}/tree/{config['sha']})\n"
        f"- APK SHA-256: `{digest}`\n\n"
        f"<!-- {MARKER} {json.dumps(state, sort_keys=True)} -->"
    )
    if not release:
        release = api.request("POST", "releases", {
            "tag_name": TAG, "target_commitish": config["sha"],
            "name": "TAK.gov Forge CI/CD Pipeline Release", "body": body, "draft": True,
            "prerelease": False,
        })
    release_id = release["id"]
    assets = api.assets(release_id)
    payloads = {
        f"WearTAK-Plugin-Iridium-GO-0.1.0-dev-p{config['iid']}.apk": data,
        "GPL-3.0.txt": license_text,
        "SDK-ADDITIONAL-PERMISSION.md": sdk_permission,
        f"THIRD-PARTY-NOTICES-p{config['iid']}.txt": notices,
        "Apache-2.0.txt": apache,
    }
    for name, payload in payloads.items():
        matches = [item for item in assets if item.get("name") == name]
        if len(matches) > 1:
            raise PublishError("Duplicate release asset names")
        expected = hashlib.sha256(payload).hexdigest()
        if matches:
            uploaded = matches[0]
        else:
            query = urllib.parse.urlencode({"name": name, "label": name})
            uploaded = api.request("POST", f"releases/{release_id}/assets?{query}", payload, upload=True)
        if (
            uploaded.get("state") != "uploaded"
            or uploaded.get("size") != len(payload)
            or api.asset_digest(uploaded["id"]) != expected
        ):
            raise PublishError(f"Release asset verification failed: {name}")
    api.request("PATCH", f"releases/{release_id}", {
        "name": "TAK.gov Forge CI/CD Pipeline Release", "body": body,
        "draft": False, "prerelease": False, "make_latest": "true",
    })
    confirmed = api.request("GET", f"releases/{release_id}")
    if confirmed.get("draft") or confirmed.get("prerelease") or prior_state(confirmed) != state:
        raise PublishError("Published release could not be verified")
    print(f"Published pipeline {config['iid']}, SHA-256 {digest}")


def main():
    try:
        root = Path.cwd()
        config = configuration(os.environ)
        data, digest, version = artifact(root, config["iid"], config["sha"])
        notices = dependency_notice(root)
        apache = apache_license()
        publish(GitHub(config["token"]), config, data, digest, version, notices, apache,
                (root / "LICENSE").read_bytes(),
                (root / "sdk/LICENSE-ADDITIONAL-PERMISSION.md").read_bytes())
    except (PublishError, OSError, ValueError, KeyError, TypeError) as error:
        message = str(error) if isinstance(error, PublishError) else type(error).__name__
        print(f"ERROR: {message}; publication incomplete", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
