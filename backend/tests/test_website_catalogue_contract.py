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
        cls.main = (ROOT / "backend/app/main.py").read_text(encoding="utf-8")

    def test_website_uses_the_current_gateway(self):
        self.assertIn(
            "https://roamingiq-worker-gateway.roamingiqindia.workers.dev/api/v1",
            self.config,
        )
        self.assertNotIn(
            "https://release-v2-8-0-rc2.roamingiqindia.workers.dev/api/v1",
            self.config,
        )

    def test_destination_search_has_external_city_fallback_without_fabricating_roamingiq_guides(self):
        self.assertIn("searchExternalCityOverview", self.app)
        self.assertIn("OpenStreetMap and Wikipedia", self.app)
        self.assertIn("Not a RoamingIQ-verified guide", self.app)
        self.assertIn("if(!rows.length&&query.trim())", self.app)

    def test_places_without_verified_coordinates_link_to_exact_map_search(self):
        self.assertIn("mapSearchQuery=[d.map_query,name,d.destination_name,d.location_label,d.state,d.country]", self.app)
        self.assertIn("https://www.google.com/maps/search/?api=1&query=", self.app)
        self.assertIn("Find exact place on map", self.app)
        self.assertIn("No verified pin yet · open the exact place in Google Maps", self.app)

    def test_startup_does_not_seed_unverified_showcase_packages(self):
        self.assertNotIn("ensure_goa_escape_package", self.main)
        self.assertNotIn("roamingiq-goa-escape-001", self.main)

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
        self.assertNotIn("id <> ?", self.packages)
        self.assertNotIn("roamingiq-goa-escape-001", self.packages)

    def test_admin_and_operator_directory_rewrites_do_not_loop(self):
        redirects = (ROOT / "website/_redirects").read_text(encoding="utf-8")
        self.assertIn("/admin /admin/ 301", redirects)
        self.assertIn("/operator /operator/ 301", redirects)
        self.assertNotIn("/admin/*", redirects)
        self.assertNotIn("/operator/*", redirects)
        self.assertNotIn("/admin/ /admin/index.html", redirects)
        self.assertNotIn("/operator/ /operator/index.html", redirects)


if __name__ == "__main__":
    unittest.main()
