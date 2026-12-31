import test from "node:test";
import assert from "node:assert/strict";
import "./business.js";
const {cost,quote,latest,enquiry}=globalThis.RiqBusiness;
const data={stay:2000,transport:1400,fees:150,reserve:150,people:20,margin:20,route:"Pune to Goa",tier:"Budget",valid:"2099-01-01",verified:true,terms:"Terms supplied",includes:"Stay",excludes:"Food",notes:"SECRET",owner:"Staff"};
test("margin applies to selling price and contribution scales with group size",()=>{
 assert.deepEqual(cost(data),{total:3700,price:4625,payable:92500,contribution:18500});
 for(const invalid of [{margin:100},{people:0},{people:1.2}])assert.throws(()=>cost({...data,...invalid}));
});
test("customer quote omits private fields and rejects unchecked or expired terms",()=>{
 assert.doesNotMatch(quote(data),/SECRET|Staff|3,700|margin|reserve:/);
 assert.match(quote(data),/92,500/);
 assert.throws(()=>quote({...data,verified:false}));
 assert.throws(()=>quote({...data,valid:"2000-01-01"}));
});
test("only private staff records determine stage",()=>{
 const real={message_text:'RIQ-SALES/1 {"stage":"Contacted"}',sender_role:"ADMIN",is_internal_note:true};
 const fake={...real,message_text:'RIQ-SALES/1 {"stage":"Booked"}'};
 assert.equal(latest([real,{...fake,sender_role:"CUSTOMER"},{...fake,is_internal_note:false}]).stage,"Contacted");
 assert.equal(latest([{...fake,message_text:"RIQ-SALES/1 {"}]),null);
});
test("ordinary support stays unchanged and trip details survive",()=>{
 const initial={subject:"Payment",message:"Help",category:"PAYMENT"};
 assert.deepEqual(enquiry(Object.entries(initial)),initial);
 const request=enquiry(Object.entries({kind:"College group",place:"Goa",origin:"Pune",people:20,budget:5000,source:"Instagram",message:""}));
 assert.equal(request.category,"CUSTOM_TRIP");assert.match(request.message,/Travellers: 20/);assert.match(request.message,/Source: Instagram/);
});
test("daily operations separate trips from passes and refunds",()=>{
 const date=new Date(Date.now()+19800000).toISOString().slice(0,10);
 const summary=globalThis.RiqBusiness.operations([{date,status:"CONFIRMED"},{date,status:"PAID",booking_category:"MEMBERSHIP"},{date,status:"REFUND_PENDING"}]);
 assert.match(summary,/Starts today 1 .*Refund pending 1/);
});
test("AI prompt uses fixed choices and never reads thread or quote fields",async()=>{
 const fs=await import("node:fs");
 const source=fs.readFileSync(new URL("./business.js",import.meta.url),"utf8");
 const fn=source.slice(source.indexOf("function draftAssistant"),source.indexOf("function desk("));
 assert.match(fn,/details.querySelectorAll\("select"\)/);
 assert.doesNotMatch(fn,/messages|FormData|customer_name|message_text|\.notes/);
});
