import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";

const configSource = readFileSync(new URL("./config.js", import.meta.url), "utf8");
const appSource = readFileSync(new URL("./app.js", import.meta.url), "utf8");
const releaseMetadata = JSON.parse(readFileSync(new URL("../../release.json", import.meta.url), "utf8"));
const productionApi = "https://roamingiq-worker-gateway.roamingiqindia.workers.dev/api/v1";

function loadConfig(hostname, overrides = {}) {
  const window = {
    location: { hostname },
    ROAMINGIQ_CONFIG: overrides,
  };
  vm.runInNewContext(configSource, { window });
  return window.ROAMINGIQ_CONFIG;
}

test("Cloudflare Pages branch and commit previews fail closed", () => {
  const previewHosts = [
    "fix-bus-inventory-truth-and.release-v2-8-0-rc2.pages.dev",
    "8975eede.release-v2-8-0-rc2.pages.dev",
  ];

  for (const hostname of previewHosts) {
    const config = loadConfig(hostname, { apiBase: productionApi });
    assert.equal(config.previewMode, true, hostname);
    assert.equal(config.previewApiConfigured, true, hostname);
    assert.equal(config.apiBase, productionApi, hostname);
  }
});

test("the production Pages project hostname retains the configured API", () => {
  const config = loadConfig("release-v2-8-0-rc2.pages.dev");
  assert.equal(config.previewMode, false);
  assert.equal(config.apiBase, productionApi);
});

test("custom production domains retain an explicit API override", () => {
  const customApi = "https://api.roamingiq.in/api/v1";
  const config = loadConfig("www.roamingiq.in", { apiBase: customApi });
  assert.equal(config.previewMode, false);
  assert.equal(config.apiBase, customApi);
});

test("the website API wrapper blocks preview requests before fetch", () => {
  const guard = appSource.indexOf("if(CFG.previewMode&&!previewRead)throw new Error");
  const networkFetch = appSource.indexOf("fetch(API+path");
  assert.notEqual(guard, -1);
  assert.notEqual(networkFetch, -1);
  assert.ok(guard < networkFetch, "preview guard must execute before network fetch");
});

test("admin health checks use the guarded API wrapper", () => {
  const checks=appSource.slice(appSource.indexOf("async function loadHealth("),appSource.indexOf("async function loadAdminAll("));
  assert.match(checks,/await api\(path,/);
  assert.doesNotMatch(checks,/fetch\(/);
  assert.ok(checks.includes("/admin/status"));
});

test("checked-in release metadata is fail-closed and uses the production package ID", () => {
  assert.equal(releaseMetadata.release_ready, false);
  assert.equal(releaseMetadata.packageName, "com.roamingiq.app.next");
  assert.equal(releaseMetadata.sha256, "");
  assert.equal(releaseMetadata.downloadPath, "");
});

test("preview blocks private reads and all writes, allows only anonymous public catalogue reads",async()=>{
 const src=appSource.slice(appSource.indexOf("async function requestApi"),appSource.indexOf("function applyWebsiteFeatureFlags"));
 let calls=0;
 const request=Function("CFG","API","getToken","fetch",src+";return requestApi")({previewMode:true},"",()=>"private",async (path,opts)=>{
  calls++;assert.equal(opts.headers.has("Authorization"),false);return {ok:true,text:async()=>"[]"};
 });
 await assert.rejects(request("/admin/status"),/read-only/);
 await assert.rejects(request("/packages",{method:"POST"}),/read-only/);
 assert.equal(calls,0);
 await request("/packages",{headers:{Authorization:"private"}});
 assert.equal(calls,1);
});
