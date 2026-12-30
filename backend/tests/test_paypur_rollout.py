import importlib.util
import io
import json
from pathlib import Path
from unittest import TestCase, mock
from urllib.error import HTTPError

spec = importlib.util.spec_from_file_location(
    "release", Path(__file__).resolve().parents[1] / "scripts/release_cloud_run.py")
release = importlib.util.module_from_spec(spec)
spec.loader.exec_module(release)


class PayPurRollout(TestCase):
    def probe(self, active, enabled, configured=True, code=401):
        def respond(url, timeout):
            if url.endswith("release-check"):
                if code:
                    raise HTTPError(url, code, "", {}, None)
                return io.BytesIO(b"{}")
            return io.BytesIO(json.dumps(next(replies)).encode())

        replies = iter([
            dict(revision="r", ready=True, environment="production",
                 database=dict(active_engine="postgresql", connected=True)),
            {"branding": {}},
            dict(gateway="RAZORPAY", checkout_enabled=False),
            dict(gateway="PAYPUR", checkout_enabled=enabled,
                 merchant_configured=configured, mode="ACTIVE" if enabled else "STANDBY_DISABLED"),
            {"packages": [{"prorated_windows": True}]},
        ])
        with mock.patch.object(release, "urlopen", respond), mock.patch.object(release, "check_directory"):
            release.check("https://example.invalid", "r", active=active)

    def test_paused_and_verified(self):
        self.probe(False, False)
        self.probe(True, True)
        self.probe(True, True, code=403)

    def test_reject_wrong_state(self):
        for args in [(False, True), (True, False), (True, True, False),
                     (True, True, True, 0), (True, True, True, 500)]:
            with self.subTest(args=args), self.assertRaises(RuntimeError):
                self.probe(*args)

    def test_approval_scope(self):
        with mock.patch.dict(release.os.environ, {"ROAMINGIQ_PAYPUR_VERIFIED_SHA": "abc"}), \
                mock.patch.object(release, "describe") as describe:
            for args in [("def", ".", False, False), ("abc", ".", True, False),
                         ("abc", ".", False, True)]:
                with self.assertRaises(RuntimeError):
                    release.release(*args)
            describe.assert_not_called()
