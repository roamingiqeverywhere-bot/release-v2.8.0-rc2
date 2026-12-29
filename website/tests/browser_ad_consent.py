"""Exercise mobile dock/consent interactions with no live ads or real API requests."""
import os
from pathlib import Path
from urllib.parse import urlsplit

from playwright.sync_api import expect, sync_playwright

SITE = Path(__file__).resolve().parents[1]
BRAND = {
    "google_ads_enabled": True, "google_ads_client_id": "ca-pub-0000000000000000",
    "google_ads_consent_required": True, "google_ads_slot_home": "1",
    "google_ads_slot_packages": "2", "google_ads_slot_footer": "3",
    "website_appearance": {"preset": "diwali", "layout": "ads"},
}


def isolated(route):
    url = urlsplit(route.request.url)
    asset = (SITE / (url.path.lstrip("/") or "index.html")).resolve()
    if url.hostname == "localhost" and asset.is_relative_to(SITE) and asset.is_file():
        route.fulfill(path=asset)
    elif url.path.endswith("/branding/public"):
        route.fulfill(json={"branding": BRAND})
    elif url.hostname == "cdn.jsdelivr.net" and "/bootstrap" in url.path:
        cache = os.getenv("RI_BOOTSTRAP_DIR")
        if cache:
            route.fulfill(path=Path(cache) / asset.name)
        else:
            route.continue_()
    else:
        route.abort()


if __name__ == "__main__":
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=os.getenv("RI_BROWSER_EXECUTABLE") or None)
        for width in (320, 390, 430, 768, 1024, 1440):
            for action in ("rejectAds", "acceptAds"):
                page = browser.new_page(viewport={"width": width, "height": 800}, service_workers="block")
                page.route("**/*", isolated)
                page.goto("http://localhost/", wait_until="domcontentloaded")
                expect(page.locator("#cookieConsent")).to_be_visible()
                expect(page.locator("ins.adsbygoogle")).to_have_count(0)
                page.locator("#" + action).click(timeout=4000)
                expect(page.locator("#cookieConsent")).to_be_hidden()
                expect(page.locator("ins.adsbygoogle")).to_have_count(3 if action == "acceptAds" else 0)
                expect(page.locator('[data-ad-slot="home"] + .trust-strip')).to_have_count(1)
                print("PASS", width, action)
                page.close()
        browser.close()
