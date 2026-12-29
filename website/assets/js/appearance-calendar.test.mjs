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
