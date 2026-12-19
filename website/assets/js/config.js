/* Runtime configuration.
 * Pages branch/commit previews must never call the production API gateway.
 * Until a separate non-production API origin is provisioned, preview API calls fail closed.
 */
(function () {
  "use strict";
  const host = (window.location && window.location.hostname || "").toLowerCase();
  const pagesProjectHost = "release-v2-8-0-rc2.pages.dev";
  const isPagesPreview = host.endsWith("." + pagesProjectHost);
  const supplied = window.ROAMINGIQ_CONFIG || {};

  window.ROAMINGIQ_CONFIG = Object.assign({
    apiBase: "https://roamingiq-worker-gateway.roamingiqindia.workers.dev/api/v1",
    apkUrl: "/download-release-apk",
    brandName: "RoamingIQ"
  }, supplied, {
    previewMode: isPagesPreview,
    previewApiConfigured: false,
    ...(isPagesPreview ? { apiBase: "" } : {})
  });
})();
