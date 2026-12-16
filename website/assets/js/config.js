/* Runtime configuration. Set apiBase to the existing Worker Gateway API URL for production. */
window.ROAMINGIQ_CONFIG = Object.assign({
  apiBase: "/api/v1",
  apkUrl: "/download-release-apk",
  brandName: "RoamingIQ"
}, window.ROAMINGIQ_CONFIG || {});