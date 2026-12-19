import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";

const configSource = readFileSync(new URL("./config.js", import.meta.url), "utf8");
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
    assert.equal(config.previewApiConfigured, false, hostname);
    assert.equal(config.apiBase, "", hostname);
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
