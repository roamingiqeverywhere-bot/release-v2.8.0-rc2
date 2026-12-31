/* RoamingIQ sales desk. Conversations remain the system of record. */
(function (root) {
"use strict";
const marker="RIQ-SALES/1 ";
const stages=["New","Contacted","Requirements collected","Quote shared","Negotiation","Follow-up","Payment pending","Booked","Travelling","Completed","Cancelled","Lost","Repeat customer"];
const closed=s=>["Completed","Cancelled","Lost"].includes(s);
const win=s=>["Booked","Travelling","Completed"].includes(s);
const today=()=>new Date(Date.now()+19800000).toISOString().slice(0,10);
const money=n=>"₹"+Number(n).toLocaleString("en-IN",{maximumFractionDigits:2});
function cost(data){
 const total=["stay","transport","extras","fees","reserve"].reduce((s,k)=>s+Number(data[k]||0),0);
 const margin=Number(data.margin),people=Number(data.people);
 if(["stay","transport","extras","fees","reserve"].some(k=>Number(data[k])<0)||!Number.isFinite(total)||total<=0||!(margin>=0&&margin<100)||!Number.isInteger(people)||people<1)throw Error("Check costs, margin and group size.");
 const price=Math.ceil(total*100/(100-margin));
 return {total,price,payable:price*people,contribution:(price-total)*people};
}
function latest(messages){
 for(const msg of [...messages].reverse()){
  const s=msg.message_text||msg.body||"";
  if(!msg.is_internal_note||!["ADMIN","SUPERADMIN"].includes(msg.sender_role)||!s.startsWith(marker))continue;
  try{const d=JSON.parse(s.slice(marker.length));if(stages.includes(d.stage))return d}catch{}
 }
 return null;
}
function quote(d){
 const x=cost(d);
 if(!d.verified||!d.valid||d.valid<today())throw Error("Verify availability and quotation validity first.");
 return ["RoamingIQ • "+d.tier+" quotation",d.route,d.people+" travellers × "+money(x.price)+" per person","Total payable "+money(x.payable),"Includes: "+d.includes,"Excludes: "+d.excludes,"Cancellation and refunds: "+d.terms,"Valid through "+d.valid+" IST, subject to availability.","Reply here to proceed or request changes. This quote does not reserve seats or confirm payment."].join("\n");
}
const esc=v=>String(v??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const options=(items,value)=>items.map(t=>'<option '+(value===t?'selected':'')+'>'+esc(t)+'</option>').join("");
const field=(label,name,value="",type="text",attrs="")=>'<label class="col-sm-6 small fw-semibold">'+label+(Array.isArray(type)?'<select class="form-select" name="'+name+'">'+options(type,value)+'</select>':'<input class="form-control" type="'+type+'" name="'+name+'" value="'+esc(value)+'" '+attrs+'>')+'</label>';
const group=html=>'<div class="row g-2 mb-3">'+html+'</div>';
const kinds=["Custom holiday","Join a group","Solo trip","Couple","Family","Friends","Corporate outing","College group","Pilgrimage","Stay only","Activity or rental"];
function intake(form,place,kind){
 const f=form.elements;

 f.subject.value="Custom trip";
 form.previousElementSibling.textContent="Your trip, your budget";
 f.message.required=false;
 f.message.placeholder="Activities, accessibility, meals or anything else we should know (optional)";
 for(const key of ["subject","category"])f[key].parentElement.hidden=true;
 f.message.parentElement.insertAdjacentHTML("beforebegin",group(
  field("Trip type","kind",kind,kinds)+field("Leaving from","origin","","text","required maxlength=60 pattern='.*[^ ].*'")+
  field("Destination","place",place,"text","required maxlength=60 pattern='.*[^ ].*'")+field("Travellers","people",1,"number","min=1 max=1000 required")+
  field("Start date","start","","date","required min="+today())+field("End date","end","","date","required min="+today())+
  field("Budget per person (₹)","budget","","number","min=1 max=10000000 required")+field("Stay","stay","",["Flexible","Hostel dorm","Private room","Hotel","Villa or resort","No stay"])+
  field("Transport","transport","",["Flexible","Bus","Train","Private vehicle","Self-arranged"])+field("Budget covers","basis","",["Whole trip","Stay and transport","Stay only","Activities only"])+
  field("How did you find us?","source","",["Website","Instagram","WhatsApp","YouTube","Search","Referral","Other"])
 )+'<p class="small text-muted">Free enquiry. We’ll reply in Messages with availability and pricing. No booking or payment is made.</p>');
 const channel=new URLSearchParams(location.search).get("utm_source")?.toLowerCase();
 const option=Array.from(f.source.options).find(o=>o.value.toLowerCase()===channel);
 if(option)f.source.value=option.value;
 f.start.oninput=()=>f.end.min=f.start.value||today();
 form.querySelector('[type=submit]').textContent="Request a quote";
}
function enquiry(fd){
 const a=Object.fromEntries(fd);
 if(!a.kind)return {subject:a.subject,category:a.category,message:a.message};
 return {subject:a.kind+" • "+a.origin.trim()+" → "+a.place.trim(),category:"CUSTOM_TRIP",message:[
 "Trip: "+a.kind,"From: "+a.origin.trim(),"Destination: "+a.place.trim(),"Dates: "+a.start+" to "+a.end,"Travellers: "+a.people,"Budget per person: "+money(a.budget)+" • "+a.basis,"Stay: "+a.stay,"Transport: "+a.transport,"Source: "+a.source,a.message.trim()].join("\n")};
}
function costing(d={}){
 return group(field("Travellers","people",d.people||1,"number","min=1 max=1000 required")+field("Target margin (%)","margin",d.margin??20,"number","min=0 max=99 step=0.01 required")+
 ["stay","transport","extras","fees","reserve"].map((k,i)=>field(["Stay","Transport","Activities","Fees and taxes","Contingency"][i]+" (₹ per person)",k,d[k]||0,"number","min=0 max=10000000 step=0.01 required")).join(""))+'<p class="alert alert-light border small" data-estimate aria-live="polite"></p>';
}
function calculator(form){
 const update=()=>{
  const out=form.querySelector("[data-estimate]");
  try{const x=cost(Object.fromEntries(new FormData(form)));
   out.textContent="Cost "+money(x.total)+" · Sell at "+money(x.price)+" per person · Group total "+money(x.payable)+" · Estimated contribution "+money(x.contribution);
  }catch(e){out.textContent="Enter costs to see a selling price and estimated contribution."}
 };
 form.addEventListener("input",update);update();
}
const cache=new Map();
function cacheStage(id,record){
 const {stage,source,priority,stop,due,reference,owner}=record||{};
 cache.set(id,{record:{stage,source,priority,stop,due,reference,owner},time:Date.now()});
}
function remember(id,text){
 cacheStage(id,latest([{message_text:text,is_internal_note:true,sender_role:"ADMIN"}]));
}
function operations(rows){
 const date=today(),tomorrow=new Date(Date.parse(date)+86400000).toISOString().slice(0,10);
 const trips=rows.filter(x=>["CONFIRMED","PAID"].includes(x.status)&&!["MEMBERSHIP","SUBSCRIPTION","ITINERARY_PASS"].includes(x.booking_category||x.category));
 return "On this page · Starts today "+trips.filter(x=>x.date===date).length+" · Tomorrow "+trips.filter(x=>x.date===tomorrow).length+" · In progress "+trips.filter(x=>x.date<date&&x.checkout_date>=date).length+" · Refund pending "+rows.filter(x=>x.status==="REFUND_PENDING").length;
}
function draftAssistant(host,ask,topic){
 if(!ask)return;
 const details=document.createElement("details");
 details.className="my-3 border rounded p-3";
 details.innerHTML='<summary>AI writing assistant</summary><p class="small mt-2">Generate a draft for review using the configured travel AI. Only the selected task and language are sent. Check all facts before sharing.</p>'+group(field("Task","purpose","",topic)+field("Language","language","",["English","Hindi","Marathi","Hinglish"]))+'<button type="button" class="btn btn-outline-dark">Generate draft</button><span role="status" class="small ms-2"></span><textarea rows="5" class="form-control mt-2" aria-label="AI draft for manual review" hidden></textarea>';
 host.append(details);
 const btn=details.querySelector("button"),status=details.querySelector("span"),out=details.querySelector("textarea");
 btn.onclick=async()=>{
  btn.disabled=true;status.textContent="Writing…";out.hidden=true;
  const [task,lang]=Array.from(details.querySelectorAll("select"),s=>s.value);
  try{
   out.value=await ask("Write a short "+lang+" travel message for RoamingIQ. Task: "+task+". Avoid promises, invented prices, dates, availability or booking confirmations. Use placeholders where details are missing. Output draft only.");
   out.hidden=false;status.textContent="Review before use.";
  }catch(e){status.textContent=e.message}finally{btn.disabled=false}
 };
}
function desk(detail,t,messages,save,ask){
 const reply=detail.querySelector("#adminSupportReplyForm");
 const d=latest(messages)||{},brief=messages[0]?.message_text||messages[0]?.body||"";
 const pick=label=>brief.split("\n").find(x=>x.startsWith(label+": "))?.slice(label.length+2)||"";
 const source=d.source||pick("Source")||"Website";
 const html='<details class="border rounded-3 p-3 my-3"><summary class="fw-bold">Sales & follow-up · '+esc(d.stage||"New")+'</summary>'+
 '<form class="mt-3" data-sales>'+group(field("Stage","stage",d.stage,stages)+field("Internal owner","owner",d.owner,"text","required maxlength=80")+field("Next action (IST)","due",d.due||today(),"date")+field("Channel","source",source,["Website","Instagram","WhatsApp","YouTube","Search","Referral","Other"])+field("Priority","priority",d.priority||(t.category==="PAYMENT"?"Urgent":"Normal"),["Normal","Urgent","Escalated"])+field("Booking reference","reference",d.reference,"text","maxlength=80"))+
 '<label class="w-100 small">Private notes or reason lost<textarea name="notes" class="form-control" maxlength="800">'+esc(d.notes)+'</textarea></label><label class="d-block my-2"><input type="checkbox" name="stop" '+(d.stop?"checked":"")+'> Stop sales reminders</label><button class="btn btn-brand" type="submit">Save privately</button> <span role="status"></span></form>'+
 '<form class="mt-4" data-quote><h6>Build a quotation</h6>'+group(field("Option","tier",d.tier,["Budget","Standard","Premium"])+field("Valid through","valid",d.valid,"date","required min="+today()))+
 '<label class="w-100 mb-2 small">Route and travel dates<input name="route" class="form-control" required maxlength="220" value="'+esc(d.route||[pick("From"),pick("Destination"),pick("Dates")].filter(Boolean).join(" · "))+'"></label>'+
 costing({...d,people:d.people||Number(pick("Travellers"))||1})+
 ["includes","excludes","terms"].map((k,i)=>'<label class="w-100 small mb-2">'+["Includes","Excludes","Cancellation and refunds"][i]+'<textarea name="'+k+'" maxlength="600" class="form-control" required>'+esc(d[k])+'</textarea></label>').join("")+
 '<label class="d-block small mb-2"><input name="verified" type="checkbox" required> I checked supplier terms, rates and availability.</label><button class="btn btn-outline-dark">Prepare reply for review</button><div role="status"></div></form></details>';
 reply.insertAdjacentHTML("beforebegin",html);
 const sales=detail.querySelector("[data-sales]"),q=detail.querySelector("[data-quote]");
 calculator(q);
 draftAssistant(detail,ask,["Ask for trip requirements","Explain dorms versus private rooms","Handle a discount request","Respond to a complaint","Request honest feedback"]);
 const shortcuts=document.createElement("div");
 shortcuts.className="d-flex flex-wrap gap-2 mb-2";
 for(const days of [1,3,7]){
  const b=document.createElement("button");b.type="button";b.className="btn btn-sm btn-outline-secondary";b.textContent="Follow up in "+days+(days===1?" day":" days");
  b.onclick=()=>{sales.elements.due.value=new Date(Date.parse(today())+days*86400000).toISOString().slice(0,10)};
  shortcuts.append(b);
 }
 sales.querySelector(".row").after(shortcuts);
 sales.onsubmit=async e=>{
  e.preventDefault();
  const data=Object.fromEntries(new FormData(sales)),status=sales.querySelector("span"),btn=sales.querySelector("button");
  if(!data.owner.trim()||(!data.due&&!closed(data.stage)&&!data.stop))return status.textContent="Enter an owner and next action.";
  if(win(data.stage)&&!data.reference.trim())return status.textContent="Enter the verified booking reference.";
  if(data.stage==="Lost"&&!data.notes.trim())return status.textContent="Record the reason in notes.";
  btn.disabled=true;
  try{
   const values=Object.fromEntries(new FormData(q));delete values.verified;
   await save(marker+JSON.stringify({...values,...data}));
   status.textContent="Saved privately.";
   sales.parentElement.querySelector("summary").textContent="Sales & follow-up · "+data.stage;
  }catch(err){status.textContent=err.message}finally{btn.disabled=false}
 };
 function draft(text){
  if(reply.elements.message_text.value&&!root.confirm("Replace the unsent reply?"))return;
  reply.elements.message_text.value=text;reply.elements.is_internal_note.checked=false;reply.elements.new_status.value="WAITING_FOR_CUSTOMER";reply.elements.message_text.focus();
 }
 q.onsubmit=e=>{e.preventDefault();try{draft(quote(Object.fromEntries(new FormData(q))))}catch(err){q.querySelector("[role=status]").textContent=err.message}};
 reply.insertAdjacentHTML("beforebegin",'<div class="d-flex flex-wrap gap-2 mb-2" data-templates></div>');
 for(const [label,text] of Object.entries({"Follow up":"Have you had a chance to review your trip options? We can adjust dates, accommodation or budget.","Payment help":"Please share your order reference and payment time. We’ll check the existing payment. Please don’t pay again or share a PIN or OTP.","Complaint":"We’ve recorded your concern under "+t.id+". Please share the booking reference so we can investigate.","Before departure":"Please check the travel dates, meeting point and stay on your voucher. Let us know if you need help.","Feedback":"How was your trip? We’d appreciate your honest feedback. If a friend is planning a trip, you can share https://roamingiq.in/."})){
  const button=document.createElement("button");button.className="btn btn-sm btn-outline-secondary";button.textContent=label;
  button.onclick=()=>{if(sales.elements.stop.checked&&["Follow up","Feedback"].includes(label))return;draft(text)};
  detail.querySelector("[data-templates]").append(button);
 }
}
function pipeline(host,threads,open,read){
 for(const [key,value] of cache)if(Date.now()-value.time>60000)cache.delete(key);
 const rows=threads.map(t=>({...t,record:"sales_note" in t?(t.sales_note?latest([t.sales_note]):null):cache.get(t.id)?.record,known:"sales_note" in t||cache.has(t.id)}));
 host.innerHTML='<div class="mb-3"><div class="d-flex gap-2 align-items-center flex-wrap"><h5 class="me-auto mb-0">Enquiries & follow-ups</h5><button class="btn btn-sm btn-outline-dark" data-sync>Load private stages</button></div><p class="small text-muted my-2">Latest '+rows.length+' conversations in this inbox filter. Sales stages are staff records. Use Bookings and Payments for verified totals.</p><div class="row g-2 mb-3">'+field("Search customer, owner or channel","query")+field("View","view","",["All","Due","Urgent","Sales","Stopped",...stages])+'</div><div data-totals role="status"></div><div data-breakdown class="small text-muted my-2"></div><div data-queue style="max-height:23rem;overflow:auto"></div></div>';
 const find=s=>host.querySelector(s);
 function render(){
  const query=find("[name=query]").value.trim().toLowerCase(),view=find("[name=view]").value;
  const all=rows.map(t=>{
   const d=t.record||{},stage=d.stage||(t.known?"New":"Unloaded"),urgent=["Urgent","Escalated"].includes(d.priority)||t.category==="PAYMENT";
   const active=!["CLOSED","RESOLVED"].includes(t.status)&&!closed(stage);
   const due=active&&!d.stop&&(t.status==="OPEN"&&!d.due||d.due&&d.due<=today());
   return {...t,d,stage,urgent:urgent&&active,due,sale:["CUSTOM_TRIP","PACKAGE"].includes(t.category)};
  });
  const leads=all.filter(x=>x.sale),won=leads.filter(x=>win(x.stage)).length;
  const unknown=all.filter(x=>!x.known).length;
  find("[data-totals]").textContent=all.filter(x=>x.due).length+" due · "+all.filter(x=>x.urgent).length+" urgent · "+leads.length+" sales enquiries · "+won+" booked or completed"+(unknown?" · "+unknown+" private stages not loaded. Counts are provisional.":leads.length?" · "+Math.round(100*won/leads.length)+"% conversion":"");
  const channels=new Map();
  for(const x of leads){
   const key=x.d.source||"Unassigned",v=channels.get(key)||[0,0];
   v[0]++;if(win(x.stage))v[1]++;channels.set(key,v);
  }
  find("[data-breakdown]").textContent=Array.from(channels,([key,[count,wins]])=>key+" · "+wins+"/"+count+" converted").join(" | ");
  const matches=all.filter(x=>(view==="All"||view===x.stage||view==="Due"&&x.due||view==="Urgent"&&x.urgent||view==="Sales"&&x.sale||view==="Stopped"&&x.d.stop)&&[x.id,x.subject,x.user_name,x.user_email,x.d.owner,x.d.source,x.d.reference].join(" ").toLowerCase().includes(query)).sort((a,b)=>Number(b.urgent)-Number(a.urgent)||Number(!!b.due)-Number(!!a.due)||String(a.d.due||"").localeCompare(b.d.due||""));
  find("[data-queue]").innerHTML=matches.map(x=>'<button class="btn w-100 text-start border mt-2" style="overflow-wrap:anywhere" data-ticket="'+esc(x.id)+'"><strong>'+esc(x.user_name)+' · '+esc(x.subject)+'</strong><small class="d-block">'+(x.unread_count>0?Number(x.unread_count)+" unread · ":"")+(x.urgent?"Urgent · ":"")+(x.due?"Due · ":"")+esc([x.stage,x.id,x.status,x.d.owner,x.d.source,x.d.stop?"Stopped":x.d.due].filter(Boolean).join(" · "))+'</small></button>').join("")||'<p class="mt-2">No matching conversations.</p>';
 }
 find("[data-queue]").onclick=e=>{const b=e.target.closest("[data-ticket]");if(b)open(b.dataset.ticket)};
 host.oninput=render;
 const sync=find("[data-sync]");
 sync.hidden=rows.every(x=>x.known);
 async function loadStages(limit){
  sync.disabled=true;
  const pending=rows.filter(x=>!x.known).slice(0,limit);
  let failed=false;
  async function load(){
   while(pending.length&&!failed&&host.contains(sync)){
    const t=pending.shift();
    try{
     const messages=(await read(t.id)).messages;
     if(!host.contains(sync))return;
     t.record=latest(messages);t.known=true;cacheStage(t.id,t.record);
     render();
    }catch{failed=true}
   }
  }
  await Promise.all([load(),load()]);
  if(!host.contains(sync))return;
  sync.disabled=false;sync.hidden=rows.every(x=>x.known);sync.textContent=failed?"Retry private stages":"Load remaining stages";render();
 }
 sync.onclick=()=>loadStages(100);
 render();
 if(!sync.hidden)loadStages(10);
}
function campaignText(date,channel,subject,slot){
 const day=new Date(date+"T00:00Z");
 if(isNaN(day))return "";
 const n=day.getUTCMonth()+1,season=n>=6&&n<=9?"monsoon":n>=3&&n<=5?"summer":"winter";
 const ideas=[
  "Compare the full trip cost, including local transport and meals, before deciding.",
  "Set aside a buffer for changes to transport and accommodation.",
  "Ask whether the room price is per person or per room and which meals are included.",
  "Travelling solo? Ask about group size, accommodation and the meeting point.",
  "For a short break, check arrival and return times before paying for a full day of sightseeing.",
  "Ask your group to pick one shared experience and keep time free for exploring.",
  "Check cancellation dates and refund terms before committing to a departure."
 ];
 const intro=slot==="09:00"?"Planning a "+season+" break? "+ideas[day.getUTCDay()]:"Ready to plan together? Send your starting city, dates, group size and budget per person for a free quote. We’ll check rates and availability.";
 return subject+" • RoamingIQ\n"+intro+"\nhttps://roamingiq.in/?utm_source="+encodeURIComponent(channel.toLowerCase())+"&utm_campaign="+date+"&utm_content="+(slot==="09:00"?"morning":"evening")+"#trips"+(channel==="Instagram"?"\n#RoamingIQ #IndiaTravel":"");
}
function workshop(host,packages,ask){
 if(!host)return;
 host.innerHTML='<details class="admin-card mb-3"><summary class="fw-bold">Package costing & campaign drafts</summary><form class="mt-3">'+costing()+'<button class="btn btn-outline-dark" type="reset">Clear costs</button></form><hr><h6>Marketing calendar · IST</h6><p class="small">Drafts only. Confirm departure dates, rates, rights to photos and availability before posting.</p><div class="row g-2">'+field("Campaign date","day",today(),"date","required")+field("Audience","audience","",kinds)+'<label class="col-sm-6 small fw-semibold">Published trip<select class="form-select" name="trip"><option value="">General enquiry</option></select></label>'+field("Channel","channel","",["Instagram","WhatsApp","YouTube","Email"])+'</div><textarea class="form-control my-2" rows="8" aria-label="Editable campaign drafts"></textarea><button type="button" class="btn btn-brand">Copy caption</button> <button type="button" class="btn btn-outline-dark" data-share-caption>Share caption…</button> <span role="status"></span></details>';
 const form=host.querySelector("form"),get=k=>host.querySelector('[name="'+k+'"]'),out=host.querySelector("textarea"),status=host.querySelector("span");
 calculator(form);
 draftAssistant(host.querySelector("details"),ask,["Instagram reel for a budget trip from Pune","Corporate travel proposal introduction","College group invitation","Travel partner outreach","Solo group trip promotion"]);
 form.onreset=()=>setTimeout(()=>form.dispatchEvent(new Event("input")),0);
 for(const p of packages.filter(p=>p.status==="PUBLISHED"&&p.title))get("trip").add(new Option(p.title,p.title));
 out.insertAdjacentHTML("beforebegin",group(field("Publishing time (IST)","slot","09:00",["09:00","19:00"])));
 const edits=new Map();
 let active="";
 out.oninput=()=>edits.set(active,out.value);
 function generate(){
  status.textContent="";
  const date=get("day").value,channel=get("channel").value,subject=get("trip").value||get("audience").value,slot=get("slot").value;
  active=JSON.stringify([date,channel,subject,slot]);
  out.value=edits.get(active)??campaignText(date,channel,subject,slot);
 }
 for(const key of ["day","channel","audience","trip","slot"])get(key).onchange=generate;
 generate();
 const share=host.querySelector("[data-share-caption]");
 share.hidden=typeof navigator.share!=="function";
 share.onclick=async()=>{
  if(!out.value.trim())return;
  try{await navigator.share({text:out.value});status.textContent="Share dialog closed."}
  catch(e){if(e.name!=="AbortError")status.textContent="Sharing unavailable. Copy the caption instead."}
 };
 host.querySelector('[type=button]').onclick=async()=>{try{await navigator.clipboard.writeText(out.value);status.textContent="Copied."}catch{out.select();status.textContent="Select Copy on your device."}};
}
function candidates(trips,input){
 const n=Number(input.people),budget=Number(input.budget),start=input.start,end=input.end,place=input.place.trim().toLowerCase();
 if(!place||!Number.isInteger(n)||n<1||budget<=0||!start||!end||end<start||start<today())return [];
 const days=(Date.parse(end)-Date.parse(start))/86400000+1;
 return trips.flatMap(p=>{
  const rate=Number(p.discounted_price_inr)>0?Number(p.discounted_price_inr):Number(p.price_inr);
  if(!p.title||!String(p.destination||"").toLowerCase().includes(place)||!Number.isFinite(rate)||!(rate>0&&rate<=budget)||Number(p.duration_days)!==days)return [];
  if(n<Number(p.min_group_size||1)||n>Number(p.max_group_size||Infinity))return [];
  if(input.kind==="Join a group"&&!(p.is_group_booking??(Number(p.max_group_size)>1)))return [];
  const w=p.booking_window;
  const windowOk=w?.status==="AVAILABLE"&&w.window_start_date<=start&&w.window_end_date>=end&&Number(w.available_slots)>=n;
  const fixed=p.departures?.some(x=>x.status==="AVAILABLE"&&x.departure_date===start&&Number(x.available_slots)>=n);
  return windowOk||fixed?[{title:p.title,rate}]:[];
 }).sort((a,b)=>a.rate-b.rate).slice(0,3);
}
function guide(form,load){
 const output=document.createElement("div");
 output.className="alert alert-light border small";output.setAttribute("role","status");
 form.querySelector("[type=submit]").before(output);
 let trips=null,failed=false;
 function update(){
  const d=Object.fromEntries(new FormData(form));
  if(!d.place.trim()||!d.start||!d.end||!(d.people>0&&d.budget>0)){
   output.textContent="Enter dates, destination, travellers and budget for a group estimate.";return;
  }
  if(d.start<today()||d.end<d.start){output.textContent="Check both travel dates.";return}
  const nights=(Date.parse(d.end)-Date.parse(d.start))/86400000;
  const intro=nights+" nights · "+money(d.people*d.budget)+" group budget for "+d.basis.toLowerCase()+". ";
  if(!trips){output.textContent=intro+(failed?"Catalogue unavailable. You can still request a quote.":"Checking published trips…");return}
  const hits=candidates(trips,d);
  output.textContent=intro+(hits.length?"Possible matches by destination, dates and price — "+hits.map(x=>x.title+" from "+money(x.rate)+" per person").join(" • ")+". Confirm origin, inclusions and availability with our team.":"No exact match in the loaded trips. Request a tailored option or try flexible dates.");
 }
 form.addEventListener("input",update);update();
 load().then(rows=>{trips=rows;update()}).catch(()=>{failed=true;update()});
}
function marginReport(metrics,entries){
 const credits=metrics.total_collections_inr,refunds=metrics.total_refunds_inr;
 if(![credits,refunds].every(x=>Number.isFinite(x)&&x>=0))throw Error("Ledger totals unavailable.");
 const inputs=entries.map(x=>x===""||x==null?NaN:Number(x));
 if(!inputs.every(x=>Number.isFinite(x)&&x>=0))throw Error("Enter each cost, including zero where applicable.");
 const net=credits-refunds;
 const result=Math.round((net-inputs.reduce((a,b)=>a+b,0))*100)/100;
 return {net,result,margin:net>0?100*result/net:null};
}
function partnerShare(gross,mode,value,paid){
 if(value===""||paid===""||![gross,Number(value),Number(paid)].every(x=>Number.isFinite(x)&&x>=0)||!["Commission %","Agreed supplier total (₹)"].includes(mode))throw Error("Enter the agreed rate and amount already settled.");
 if(mode==="Commission %"&&Number(value)>100)throw Error("Commission cannot exceed 100%.");
 const total=mode==="Commission %"?Math.round(gross*(100-Number(value)))/100:Number(value);
 return Math.round((total-paid)*100)/100;
}
function renderEvidence(host,data){
 const records=data.cases;
 const filters=["All reviews",...new Set(records.map(x=>x.issue))];
 host.innerHTML='<h6>Booking and pass checks</h6><p class="small">Latest '+records.length+(data.limited?' of more than 500':'')+' matching records. Review exceptions before any manual action. No transfers or pass changes occur here.</p>'+group(field("Check","issue","",filters))+'<div data-evidence class="table-responsive" style="max-height:20rem"></div><div data-partners></div>';
 const select=host.querySelector("select"),grid=host.querySelector("[data-evidence]");
 select.onchange=()=>{
  const list=records.filter(x=>!select.selectedIndex||x.issue===select.value);
  grid.innerHTML=list.length?'<table class="table table-sm"><thead><tr><th>Booking</th><th>Amount</th><th>Review</th></tr></thead><tbody>'+list.map(x=>'<tr><td>'+esc(x.reference)+'</td><td>'+money(x.amount)+'</td><td>'+esc(x.issue)+'</td></tr>').join("")+'</tbody></table>':'No matching records.';
 };
 select.onchange();
 const groups=new Map();
 for(const r of records.filter(x=>x.issue==="Review partner terms")){
  const g=groups.get(r.operator_id)||{title:r.operator,amount:0,refs:[]};
  g.amount+=r.amount;g.refs.push(r.reference);groups.set(r.operator_id,g);
 }
 const partners=host.querySelector("[data-partners]");
 if(!groups.size){partners.textContent="No completed partner bookings with matching evidence in this selection.";return}
 partners.innerHTML='<h6 class="mt-3">Partner statement estimates</h6><p class="small">Use agreed terms for the listed references only. Excludes all holds. Worksheet entries are temporary.</p>';
 for(const g of groups.values()){
  const panel=document.createElement("details");
  panel.className="p-3 border rounded mb-2";
  panel.innerHTML='<summary>'+esc(g.title)+' · '+money(g.amount)+'</summary><p class="small">'+esc(g.refs.join(", "))+'</p><form>'+group(field("Agreement","basis","",["Commission %","Agreed supplier total (₹)"])+field("Agreed value","value","","number","min=0 step=0.01 required")+field("Already settled (₹)","paid","","number","min=0 step=0.01 required"))+'<output></output></form>';
  const form=panel.querySelector("form");
  form.onsubmit=e=>e.preventDefault();
  form.oninput=()=>{
   const d=Object.fromEntries(new FormData(form)),out=form.querySelector("output");
   try{const balance=partnerShare(g.amount,d.basis,d.value,d.paid);out.textContent=balance<0?"Check possible overpayment of "+money(-balance):"Estimated outstanding "+money(balance)}catch(e){out.textContent=e.message}
  };
  partners.append(panel);
 }
}
function unmatchedBookings(bookings,orders){
 const success=new Set(["SUCCESS","CAPTURED","PAID","VERIFIED","BANK_SETTLED"]);
 return bookings.filter(b=>["CONFIRMED","COMPLETED","PAID"].includes(b.status)&&Number(b.amount_paid_inr)>0&&!orders.some(o=>
  o.booking_id===b.id&&b.user_id&&o.user_id===b.user_id&&o.verified_at&&success.has(o.status)&&o.currency==="INR"&&Number(o.amount_inr)===Number(b.amount_paid_inr)));
}
async function finance(host,read){
 if(!host)return;
 const card=document.createElement("div");card.className="admin-card mb-3";
 host.replaceChildren(card);
 card.innerHTML='<h5>Collections and costs</h5><div data-net>Checking ledger totals…</div><hr><div data-check>Checking payment evidence…</div>';
 const target=card.querySelector("[data-net]"),check=card.querySelector("[data-check]");
 await Promise.all([
  read("/admin/payments/metrics").then(m=>{
   const {net}=marginReport(m,[]);
   target.innerHTML='<p>All-time credits '+money(m.total_collections_inr)+' · Refunds '+money(m.total_refunds_inr)+' · Net collections <strong>'+money(net)+'</strong></p><p class="small text-muted">Use cumulative costs in rupees for the same period. This temporary worksheet estimates the operating result. Costs are not saved or sent.</p><form>'+group(["Supplier costs","Gateway fees","Marketing","Other operating costs"].map((label,i)=>field(label,"c"+i,"","number","min=0 step=0.01 required")).join(""))+'<output>Enter all costs to calculate.</output></form>';
   const f=target.querySelector("form"),out=f.querySelector("output");
   f.onsubmit=e=>e.preventDefault();
   f.oninput=()=>{try{const r=marginReport(m,[...new FormData(f).values()]);out.textContent="Estimated operating result "+money(r.result)+(r.margin===null?" · Margin unavailable":" · "+r.margin.toFixed(2)+"% margin")}catch(e){out.textContent=e.message}};
  }).catch(e=>{target.textContent=e.message}),
  read("/admin/payments/settlement-review").then(d=>renderEvidence(check,d)).catch(async err=>{
   if(err.status!==404){check.textContent="Evidence review unavailable. "+err.message;return}
   try{
    const d=await read("/admin/payments/transactions?limit=250");
    const pending=d.transactions.filter(x=>!x.verified_at&&["CREATED","INITIATED","PENDING","REVIEW","AUTHORIZED","PENDING_VERIFICATION"].includes(x.status));
    check.innerHTML='<h6>Orders awaiting verification</h6><p class="small">Latest '+d.transactions.length+' orders. Full ledger, invoice, partner and pass checks require the backend update.</p>';
    for(const x of pending){
     const line=document.createElement("p");line.className="small text-break";line.textContent=[x.booking_id,x.gateway,x.status,money(x.amount_inr)].join(" · ");check.append(line);
    }
    if(!pending.length)check.append("No pending orders in this selection.");
    try{
     const bookings=await read("/admin/bookings?limit=500");
     if(!Array.isArray(bookings))throw Error("Bookings unavailable");
     const missing=unmatchedBookings(bookings,d.transactions);
     const warning=document.createElement("div");warning.className="mt-3 small";
     warning.textContent=missing.length+" confirmed, paid or completed bookings lack a verified order match within the latest "+bookings.length+" bookings and "+d.transactions.length+" orders. Check historical and offline payments separately before settlement.";
     check.append(warning);
     for(const b of missing){
      const line=document.createElement("p");line.className="small text-break";line.textContent=[b.reference_number||b.id,b.payment_mode,b.status,money(b.amount_paid_inr)].join(" · ");check.append(line);
     }
    }catch{check.append(" Booking comparison unavailable. Check booking access or retry.")}

   }catch(e){check.textContent="Payment checks unavailable. "+e.message}
  })
 ]);
}
root.RiqBusiness={campaignText,unmatchedBookings,finance,marginReport,partnerShare,guide,candidates,remember,clear:()=>cache.clear(),operations,intake,enquiry,desk,pipeline,workshop,cost,quote,latest};
})(globalThis);
