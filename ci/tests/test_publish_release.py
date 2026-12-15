import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from ci import publish_release as release


SHA = "a" * 40


def environment():
    return {
        "GITHUB_RELEASE_TOKEN": "example",
        "CI_PIPELINE_IID": "12",
        "CI_PIPELINE_URL": "https://git.tak.gov/project/-/pipelines/12",
        "CI_COMMIT_SHA": SHA,
        "CI_SERVER_HOST": "git.tak.gov",
        "CI_PROJECT_PATH": release.PROJECT,
        "CI_PIPELINE_SOURCE": "push",
        "CI_COMMIT_BRANCH": "main",
        "CI_DEFAULT_BRANCH": "main",
        "CI_COMMIT_REF_PROTECTED": "true",
    }


class FakeGitHub:
    def __init__(self, previous=None):
        self.release = previous
        self.stored = {}
        self.events = []

    def request(self, method, path, data=None, *, upload=False, missing_ok=False):
        self.events.append((method, path))
        if path == "git/ref/heads/main":
            return {"object": {"sha": SHA}}
        if path.startswith("releases/tags/"):
            return self.release
        if method == "POST" and path == "releases":
            self.release = {"id": 1, **data}
            return self.release
        if upload:
            asset_id = len(self.stored) + 1
            self.stored[asset_id] = data
            return {"id": asset_id, "state": "uploaded", "size": len(data)}
        if method == "PATCH":
            self.release.update(data)
            return self.release
        if method == "GET" and path == "releases/1":
            return self.release
        raise AssertionError((method, path))

    def assets(self, release_id):
        return []

    def asset_digest(self, asset_id):
        return hashlib.sha256(self.stored[asset_id]).hexdigest()


class PublisherTests(unittest.TestCase):
    def test_only_protected_canonical_main_push_is_allowed(self):
        self.assertEqual(release.configuration(environment())["iid"], 12)
        for field in ("CI_COMMIT_REF_PROTECTED", "CI_PROJECT_PATH", "CI_PIPELINE_SOURCE"):
            env = environment()
            env[field] = "unexpected"
            with self.subTest(field=field), self.assertRaises(release.PublishError):
                release.configuration(env)

    def test_artifact_must_match_verified_checksum_and_commit(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            output = root / release.OUTPUT
            output.mkdir(parents=True)
            (output / "app-release.apk").write_bytes(b"apk")
            digest = hashlib.sha256(b"apk").hexdigest()
            (output / "verified-apk.sha256").write_text(
                f"{digest}  {release.OUTPUT.as_posix()}/app-release.apk\n"
            )
            (output / "output-metadata.json").write_text(json.dumps({
                "applicationId": "com.weartak.plugin.iridiumgo",
                "variantName": "release",
                "elements": [{"outputFile": "app-release.apk", "versionCode": 10012,
                              "versionName": "0.1.0-dev-p12+aaaaaaa"}],
            }))
            self.assertEqual(release.artifact(root, 12, SHA)[1], digest)
            with self.assertRaises(release.PublishError):
                release.artifact(root, 12, "b" * 40)
            (output / "app-release.apk").write_bytes(b"tampered")
            with self.assertRaises(release.PublishError):
                release.artifact(root, 12, SHA)

    def test_unknown_dependency_blocks_publication(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            (root / "ci").mkdir()
            (root / "ci/release-dependencies.txt").write_text("group:name:2\n")
            (root / "ci-release-dependencies.txt").write_text("+--- group:name:1 -> 2\n")
            self.assertIn(b"group:name:2", release.dependency_notice(root))
            (root / "ci-release-dependencies.txt").write_text("+--- unknown:name:1\n")
            with self.assertRaises(release.PublishError):
                release.dependency_notice(root)

    def test_new_release_published_after_asset_readback(self):
        api = FakeGitHub()
        config = release.configuration(environment())
        data = b"apk"
        release.publish(api, config, data, hashlib.sha256(data).hexdigest(),
                        "0.1.0-dev-p12+aaaaaaa", b"notices", b"apache", b"gpl", b"sdk")
        self.assertFalse(api.release["draft"])
        self.assertIn("not implemented", api.release["body"])
        self.assertEqual(len(api.stored), 5)
        self.assertEqual(api.events[-2][0], "PATCH")

    def test_older_pipeline_does_not_mutate_release(self):
        state = json.dumps({"iid": 13, "sha": SHA, "sha256": "b" * 64})
        api = FakeGitHub({"tag_name": release.TAG,
                          "body": f"<!-- {release.MARKER} {state} -->"})
        release.publish(api, release.configuration(environment()), b"x", "x", "v",
                        b"n", b"a", b"g", b"s")
        self.assertFalse(any(method in ("POST", "PATCH") for method, _ in api.events))

    def test_bad_asset_readback_keeps_release_draft(self):
        api = FakeGitHub()
        api.asset_digest = lambda _: "invalid"
        with self.assertRaises(release.PublishError):
            release.publish(api, release.configuration(environment()), b"apk", "digest", "v",
                            b"n", b"a", b"g", b"s")
        self.assertTrue(api.release["draft"])
        self.assertFalse(any(method == "PATCH" for method, _ in api.events))

    def test_unmanaged_release_is_not_modified(self):
        api = FakeGitHub({"tag_name": release.TAG, "body": "Manually maintained"})
        with self.assertRaises(release.PublishError):
            release.publish(api, release.configuration(environment()), b"x", "x", "v",
                            b"n", b"a", b"g", b"s")
        self.assertFalse(any(method in ("POST", "PATCH") for method, _ in api.events))


if __name__ == "__main__":
    unittest.main()
