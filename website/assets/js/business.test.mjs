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
test("group matches require dates, budget, capacity and an active offer",()=>{
 const {candidates}=globalThis.RiqBusiness;
 const query={place:"Goa",people:3,budget:4500,start:"2099-01-10",end:"2099-01-14",kind:"Join a group"};
 const trip={title:"Coast",destination:"North Goa",duration_days:5,max_group_size:10,price_inr:4499,booking_window:{status:"AVAILABLE",window_start_date:"2099-01-10",window_end_date:"2099-01-14",available_slots:3}};
 assert.equal(candidates([trip],query)[0].rate,4499);
 for(const patch of [{people:4},{budget:4000},{place:"Beed"},{start:"2099-01-11"},{end:"2099-01-15"}])
  assert.deepEqual(candidates([trip],{...query,...patch}),[]);
 assert.deepEqual(candidates([{...trip,is_group_booking:false}],query),[]);
 assert.deepEqual(candidates([{...trip,booking_window:null}],query),[]);
});
test("financial reporting never assumes missing costs or unknown refunds are zero",()=>{
 const {marginReport}=globalThis.RiqBusiness;
 const m={total_collections_inr:1100,total_refunds_inr:100};
 assert.deepEqual(marginReport(m,["600","100","100","0"]),{net:1000,result:200,margin:20});
 assert.throws(()=>marginReport(m,["",0]));
 assert.throws(()=>marginReport({total_collections_inr:100},[1]));
 assert.equal(marginReport({...m,total_collections_inr:100},[10]).margin,null);
});
test("partner worksheet deducts previous settlements and signals overpayment",()=>{
 const {partnerShare}=globalThis.RiqBusiness;
 assert.equal(partnerShare(1000,"Commission %",15,250),600);
 assert.equal(partnerShare(1000,"Agreed supplier total (₹)",750,800),-50);
 assert.throws(()=>partnerShare(1000,"Commission %",110,0));
 assert.throws(()=>partnerShare(1000,"Commission %","",0));
});
test("campaign slots produce two customer captions without publishing instructions",()=>{
 const {campaignText}=globalThis.RiqBusiness;
 const args=["2027-01-01","Instagram","Goa"];
 const morning=campaignText(...args,"09:00"),evening=campaignText(...args,"19:00");
 assert.match(morning,/utm_content=morning/);
 assert.match(evening,/utm_content=evening/);
 assert.doesNotMatch(morning+evening,/Reel idea|Caption:|09:00|19:00/);
 assert.equal(campaignText("","WhatsApp","Goa","09:00"),"");
});
test("legacy report does not count unverified or mismatched orders",()=>{
 const {unmatchedBookings}=globalThis.RiqBusiness;
 const b={id:"b",user_id:"customer",amount_paid_inr:99,status:"CONFIRMED"};
 const o={booking_id:"b",user_id:"customer",amount_inr:99,status:"SUCCESS",verified_at:1,currency:"INR"};
 assert.deepEqual(unmatchedBookings([b],[o]),[]);
 for(const patch of [{user_id:"other"},{amount_inr:98},{currency:"USD"},{verified_at:null},{status:"CREATED"}])
  assert.equal(unmatchedBookings([b],[{...o,...patch}]).length,1);
});
