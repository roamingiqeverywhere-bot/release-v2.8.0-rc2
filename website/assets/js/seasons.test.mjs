import test from "node:test";
import assert from "node:assert/strict";
import seasons from "./seasons.js";
const {travelMonths,picks}=seasons;
test("year wrap, abbreviations and no dates invented from commentary",()=>{
 assert.deepEqual(travelMonths("Nov – Feb (avoid June)"),[11,12,1,2]);
 assert.deepEqual(travelMonths("July to March"),[7,8,9,10,11,12,1,2,3]);
 assert.deepEqual(travelMonths("unknown"),[]);
 assert.deepEqual(travelMonths("Avoid May"),[]);
});
const rows=["October to June","November to February","July to September","March only",""].map((best_seasons,i)=>({id:"d"+i,name:"N"+i,best_seasons}));
test("season requires two months and exact month requires explicit coverage",()=>{
 assert.deepEqual(picks(rows,"summer",0).map(x=>x.d.id),["d0"]);
 assert.deepEqual(picks(rows,"summer",3).map(x=>x.d.id),["d3","d0"]);
 assert.deepEqual(picks(rows,"monsoon",0).map(x=>x.d.id),["d2"]);
 assert.deepEqual(picks(rows,"winter",12).map(x=>x.d.id),["d1","d0"]);
});
test("drafts, missing travel windows and expanded duplicates stay out",()=>{
 assert.equal(picks([rows[0],{...rows[0],name:"N0 (Expanded)"},{...rows[1],status:"DRAFT"},rows[4]],"winter",0).length,1);
});
