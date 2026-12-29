import test from "node:test";
import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
const src=readFileSync(new URL("./appearance.js",import.meta.url),"utf8");
const calendar=Function("festivals",src.slice(src.indexOf("const fixed="),src.indexOf("const campaigns="))+";return calendar")({christmas:1,newyear:1,sankranti:1,diwali:1});
test("India-time festival campaigns roll over at midnight, including New Year",()=>{
 assert.equal(calendar(new Date("2026-12-25T00:00:00Z")).festival,"christmas");
 const newyear=calendar(new Date("2026-12-29T18:30:00Z"));
 assert.equal(newyear.festival,"newyear");assert.equal(newyear.year,2027);
 assert.equal(calendar(new Date("2027-01-14T00:00:00Z")).festival,"sankranti");
});
test("Season changes and explicit movable festival windows",()=>{
 assert.equal(calendar(new Date("2027-04-20T00:00:00Z")).season,"summer");
 assert.equal(calendar(new Date("2027-07-20T00:00:00Z")).season,"monsoon");
 assert.equal(calendar(new Date("2027-11-01T00:00:00Z"),[{preset:"diwali",start:"2027-10-30",end:"2027-11-02"}]).festival,"diwali");
});
test("India-time event boundaries, explicit override and season fallback",()=>{
 for(const [instant,key] of [
  ["2026-12-29T18:29:59Z","christmas"],["2026-12-29T18:30:00Z","newyear"],
  ["2027-01-05T18:30:00Z","signature"],["2027-01-11T18:30:00Z","sankranti"],
  ["2027-01-15T12:00:00Z","sankranti"],["2027-01-16T18:30:00Z","signature"],
  ["2027-05-03T12:00:00Z","maharashtra"],["2027-05-04T12:00:00Z","signature"]
 ]) assert.equal(calendar(new Date(instant)).festival,key,instant);
 assert.equal(calendar(new Date("2026-12-30T09:00:00Z"),[{preset:"christmas",start:"2026-12-30",end:"2026-12-30"}]).festival,"christmas")
});
