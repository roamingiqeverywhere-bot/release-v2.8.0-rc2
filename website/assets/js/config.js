/* Runtime configuration.
 * Preview pages may read only public published catalogue data from the existing
 * RoamingIQ API. All authenticated and write operations remain blocked in preview.
 */
(function () {
  "use strict";
  const host = (window.location && window.location.hostname || "").toLowerCase();
  const pagesProjectHost = "release-v2-8-0-rc2.pages.dev";
  const isPagesPreview = host.endsWith("." + pagesProjectHost);
  const supplied = window.ROAMINGIQ_CONFIG || {};

  window.ROAMINGIQ_CONFIG = Object.assign({
    // Route the website through the deployed gateway whose Cloud Run upstream
    // is currently configured and observed serving package catalogue requests.
    // The release-v2-8-0-rc2 Worker still points at an older Cloud Run service URL.
    apiBase: "https://roamingiq-worker-gateway.roamingiqindia.workers.dev/api/v1",
    brandName: "RoamingIQ"
  }, supplied, {
    previewMode: isPagesPreview,
    previewApiConfigured: isPagesPreview
  });
})();
