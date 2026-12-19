import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";

const source = readFileSync(new URL("./app.js", import.meta.url), "utf8");

test("multi-element customer and destination handlers use the collection selector", () => {
  assert.equal((source.match(/(?<!\$)\$\("\[data-customer-tab\]"\)\.forEach/g) || []).length, 0);
  assert.equal((source.match(/(?<!\$)\$\("\[data-destination\]"\)\.forEach/g) || []).length, 0);
  assert.match(source, /\$\$\("\[data-customer-tab\]"\)\.forEach/);
  assert.match(source, /\$\$\("\[data-destination\]"\)\.forEach/);
});

test("service directory is a no-op on pages without the customer results container", () => {
  const start = source.indexOf("async function loadServiceDirectory(");
  assert.notEqual(start, -1, "loadServiceDirectory must exist");
  const body = source.slice(start, start + 700);
  assert.match(body, /const box=\$\("#serviceResults"\)[\s\S]*?if\(!box\)return;/);
});
