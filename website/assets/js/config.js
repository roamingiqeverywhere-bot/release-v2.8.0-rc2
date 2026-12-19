/* Isolated Cloudflare feature-review preview.
   API calls are intentionally kept local to this Pages preview so testing cannot
   create or change production accounts, bookings, packages, or payment records.
   Restore the Worker Gateway URL only when a segregated preview backend is ready. */
window.ROAMINGIQ_CONFIG = Object.assign({
  apiBase: "",
  apkUrl: "/download-release-apk",
  brandName: "RoamingIQ"
}, window.ROAMINGIQ_CONFIG || {});
