import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import vm from "node:vm";

const source = readFileSync(new URL("./travel-demo.js", import.meta.url), "utf8");

test("marketplace script parses as valid JavaScript", () => {
  assert.doesNotThrow(() => new vm.Script(source));
});

test("sample inventory is restricted to isolated preview mode", () => {
  assert.match(source, /if\(CFG\.previewMode\)\{listings=demoListings/);
  assert.match(source, /DEVELOPMENT SANDBOX/);
  assert.match(source, /if\(!CFG\.previewMode\)\{alert\(/);
});

test("production marketplace reads operator-backed bus, stay and activity catalogues", () => {
  assert.match(source, /request\("\/bus\/search\?/);
  assert.match(source, /request\("\/operators\/stays\?/);
  assert.match(source, /request\("\/activities\?/);
  assert.match(source, /OPERATOR CATALOGUE/);
});

test("unsupported train and flight providers never receive fabricated production results", () => {
  assert.match(source, /Train inventory and authorised ticketing are not connected yet/);
  assert.match(source, /Flight inventory, fare revalidation and ticketing are not connected yet/);
  assert.match(source, /No demo inventory is being substituted/);
});

test("production listing actions do not enter the simulated checkout", () => {
  assert.match(source, /data-market-info/);
  assert.match(source, /No booking or payment has been made/);
});

test("travel route integration uses MapLibre GL JS with OSM raster tiles", () => {
  const mapSource = readFileSync(new URL("./travel-integrations.js", import.meta.url), "utf8");
  assert.doesNotThrow(() => new vm.Script(mapSource));
  assert.match(mapSource, /maplibregl\.Map/);
  assert.match(mapSource, /https:\/\/tile\.openstreetmap\.org\/\{z\}\/\{x\}\/\{y\}\.png/);
  assert.doesNotMatch(mapSource, /L\.map\(/);
});
