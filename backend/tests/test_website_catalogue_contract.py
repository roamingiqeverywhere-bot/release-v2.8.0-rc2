"""Static release contract tests for the public package catalogue."""
from pathlib import Path
import unittest


ROOT = Path(__file__).resolve().parents[2]


class WebsiteCatalogueContractTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.config = (ROOT / "website/assets/js/config.js").read_text(encoding="utf-8")
        cls.app = (ROOT / "website/assets/js/app.js").read_text(encoding="utf-8")
        cls.packages = (ROOT / "backend/app/api/endpoints/packages.py").read_text(encoding="utf-8")

    def test_website_uses_the_current_gateway(self):
        self.assertIn(
            "https://roamingiq-worker-gateway.roamingiqindia.workers.dev/api/v1",
            self.config,
        )
        self.assertNotIn(
            "https://release-v2-8-0-rc2.roamingiqindia.workers.dev/api/v1",
            self.config,
        )

    def test_public_catalogue_never_injects_a_fabricated_package(self):
        self.assertNotIn("roamingiq-goa-escape-001", self.app)
        self.assertIn('api("/packages?"', self.app)

    def test_catalogue_keeps_safe_loading_empty_error_and_retry_states(self):
        self.assertIn("normalizePackageResponse", self.app)
        self.assertIn("tripEmpty", self.app)
        self.assertIn("retryPackages", self.app)
        self.assertIn("aria-busy", self.app)
        self.assertIn("40000", self.app)

    def test_public_package_endpoint_filters_to_published_records(self):
        self.assertIn("status = 'PUBLISHED'", self.packages)

    def test_admin_and_operator_directory_rewrites_do_not_loop(self):
        redirects = (ROOT / "website/_redirects").read_text(encoding="utf-8")
        self.assertIn("/admin /admin/ 301", redirects)
        self.assertIn("/admin/ /admin/index.html 200", redirects)
        self.assertIn("/operator /operator/ 301", redirects)
        self.assertIn("/operator/ /operator/index.html 200", redirects)
        self.assertNotIn("/admin/*", redirects)
        self.assertNotIn("/operator/*", redirects)


if __name__ == "__main__":
    unittest.main()
