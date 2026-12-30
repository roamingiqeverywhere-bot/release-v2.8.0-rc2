"""Isolated customer logout regression. Intercept every request, including Bootstrap."""
import os
from pathlib import Path
from urllib.parse import urlparse
from playwright.sync_api import sync_playwright

WEB = Path(__file__).resolve().parents[1]
DEPS = Path(os.environ.get("BOOTSTRAP_ASSETS", "/tmp/deps"))


def serve(route):
    url = urlparse(route.request.url)
    if url.hostname == "cdn.jsdelivr.net":
        path = DEPS / Path(url.path).name
        if path.is_file():
            return route.fulfill(path=path)
    if "/api/" in url.path:
        return route.fulfill(json={"user": {"full_name": "Test User"}} if url.path.endswith("/auth/me") else {},
                             headers={"Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "*"})
    if url.hostname == "roamingiq.test":
        path = (WEB / (url.path.lstrip("/") or "index.html")).resolve()
        if path.is_relative_to(WEB) and path.is_file():
            return route.fulfill(path=path)
    route.abort()


def test_logout():
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=os.getenv("CHROMIUM_PATH") or None)
        for width in (320, 390, 430, 768, 1024, 1440):
            page = browser.new_page(viewport={"width": width, "height": 850}, service_workers="block")
            page.set_default_timeout(4000)
            page.route("**/*", serve)
            page.goto("https://roamingiq.test/")
            assert page.locator("#navLogout").is_hidden()
            page.evaluate("""() => {
              localStorage.setItem('ri_token','fixture')
              localStorage.setItem('ri_user',JSON.stringify({full_name:'Test User'}))
              localStorage.setItem('ri_ads_consent','declined')
            }""")
            page.reload()
            if page.locator(".navbar-toggler").is_visible():
                page.locator(".navbar-toggler").click()
            button = page.locator("#navLogout")
            button.wait_for()
            box = button.bounding_box()
            assert 0 <= box["x"] and box["x"]+box["width"] <= width+1, box
            if width in (390, 1440):
                page.locator("#accountButton").click()
                button = page.locator("#userLogout")
            with page.expect_navigation():
                button.click()
            assert page.evaluate("!localStorage.ri_token && !localStorage.ri_user")
            assert page.locator("#navLogout").is_hidden()
            assert "Sign in" in page.locator("#accountButton").text_content()
            print("PASS", width)
            page.close()
        browser.close()


if __name__ == "__main__":
    test_logout()
