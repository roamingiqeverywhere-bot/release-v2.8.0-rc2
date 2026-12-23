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
    // Use the production Worker deployment that is currently configured to proxy
    // the active Cloud Run backend. The older roamingiq-worker-gateway points to
    // a retired Cloud Run URL and must not receive production website traffic.
    apiBase: "https://release-v2-8-0-rc2.roamingiqindia.workers.dev/api/v1",
    brandName: "RoamingIQ"
  }, supplied, {
    previewMode: isPagesPreview,
    previewApiConfigured: isPagesPreview
  });
})();
