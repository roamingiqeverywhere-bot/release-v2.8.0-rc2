import hashlib
import unittest
from backend.app.api.endpoints.payu import _payu_authorization, payu_sandbox_status
from backend.app.core.config import settings


class TestPayUHostedCheckoutSandbox(unittest.IsolatedAsyncioTestCase):
    async def test_sandbox_status_never_enables_live_payments(self):
        original = settings.PAYU_SANDBOX_ENABLED
        try:
            settings.PAYU_SANDBOX_ENABLED = True
            result = await payu_sandbox_status()
            self.assertEqual(result["gateway"], "PAYU")
            self.assertEqual(result["environment"], "SANDBOX_ONLY")
            self.assertFalse(result["live_payments_enabled"])
        finally:
            settings.PAYU_SANDBOX_ENABLED = original

    def test_v2_authorization_matches_documented_sha512_string(self):
        body = '{"txnId":["TXN_1"]}'
        date_header = "Tue, 08 Dec 2026 10:00:00 GMT"
        key = "TEST_KEY"
        salt = "TEST_SALT"
        expected_signature = hashlib.sha512(
            f"{body}|{date_header}|{salt}".encode("utf-8")
        ).hexdigest()
        expected = (
            f'hmac username="{key}", algorithm="sha512", '
            f'headers="date", signature="{expected_signature}"'
        )
        self.assertEqual(_payu_authorization(body, date_header, key, salt), expected)


if __name__ == "__main__":
    unittest.main()
