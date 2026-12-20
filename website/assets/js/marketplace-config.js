/* Runtime configuration.
 * Cloudflare Pages branch previews are isolated from the production API.
 * Demo pages use local relative requests only; no production customer data is fetched.
 */
(function () {
  const host = window.location.hostname.toLowerCase();
  const isPagesPreview = host.endsWith(".pages.dev")
    && host !== "release-v2-8-0-rc2.pages.dev"
    && host !== "roamingiq-downloads.pages.dev";
  window.ROAMINGIQ_CONFIG = Object.assign({
    apiBase: isPagesPreview ? "" : "https://roamingiq-worker-gateway.roamingiqindia.workers.dev/api/v1",
    previewMode: isPagesPreview,
    apkUrl: "/download-release-apk",
    brandName: "RoamingIQ"
  }, window.ROAMINGIQ_CONFIG || {});
  if (isPagesPreview) {
    window.ROAMINGIQ_CONFIG.apiBase = "";
    window.ROAMINGIQ_CONFIG.previewMode = true;
  }
})();
