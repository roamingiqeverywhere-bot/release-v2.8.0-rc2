(function(){
"use strict";
const CFG=window.ROAMINGIQ_CONFIG||{},API=(CFG.apiBase||"/api/v1").replace(/\/$/,"");
const state={token:"",user:null,adminToken:"",operatorToken:"",branding:{},packages:[],adminPackages:[],bookings:[],users:[],operators:[],settings:{},authMode:"login",adsAccepted:false,pendingPackageEnquiryId:"",pendingPackageBookingId:""};
window.DEFAULT_ITINERARY_PLANS=[
 {plan_id:"plan_daily",title:"Daily Itinerary Pass",price_inr:99,duration_days:1,credits:0,description:"One selected destination for 24 hours.",features:["Itinerary search"],is_active:true},
 {plan_id:"plan_monthly",title:"Monthly Itinerary Pass",price_inr:999,duration_days:30,credits:0,description:"Access RoamingIQ itinerary search for 30 days.",features:["Itinerary search"],is_active:true},
 {plan_id:"plan_six_month",title:"6-Month Itinerary Pass",price_inr:4999,duration_days:180,credits:0,description:"Access RoamingIQ itinerary search for 180 days.",features:["Itinerary search"],is_active:true},
 {plan_id:"plan_yearly",title:"1-Year Itinerary Pass",price_inr:10999,duration_days:365,credits:0,description:"Access RoamingIQ itinerary search for 365 days.",features:["Itinerary search"],is_active:true}
];
const $=(s,r=document)=>r.querySelector(s),$$=(s,r=document)=>Array.from(r.querySelectorAll(s));
const money=n=>"₹"+Number(n||0).toLocaleString("en-IN");
const esc=s=>String(s??"").replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const getToken=()=>state.adminToken||state.operatorToken||state.token;
function toast(message,type="success"){const id="t"+Date.now();$("#toastArea").insertAdjacentHTML("beforeend",'<div id="'+id+'" class="toast align-items-center text-bg-'+(type==="error"?"danger":"light")+'" role="alert"><div class="d-flex"><div class="toast-body">'+esc(message)+'</div><button class="btn-close '+(type==="error"?"btn-close-white":"")+' me-2 m-auto" data-bs-dismiss="toast"></button></div></div>');const el=$("#"+id);const t=new bootstrap.Toast(el,{delay:4200});t.show();el.addEventListener("hidden.bs.toast",()=>el.remove())}
const pendingReads=new Map();
function api(path,options={}){
 const method=String(options.method||"GET").toUpperCase();
 if(method!=="GET"){tripCacheUntil=0;pendingReads.clear();return requestApi(path,options)}
 if(options.signal||options.headers||options.cache==="no-store")return requestApi(path,options);
 const key=JSON.stringify([path,options.auth===false?null:options.customerSession?state.token:getToken(),options.timeoutMs||0]);
 if(pendingReads.has(key))return pendingReads.get(key);
 const request=requestApi(path,options).finally(()=>{if(pendingReads.get(key)===request)pendingReads.delete(key)});
 pendingReads.set(key,request);
 return request;
}
function loadWhenNear(selector,load){
 const el=$(selector);if(!el)return;
 if(!window.IntersectionObserver){load();return}
 const observer=new IntersectionObserver(entries=>{
  if(entries.some(x=>x.isIntersecting)){observer.disconnect();load()}
 },{rootMargin:"400px"});
 observer.observe(el);
}
function bindImageUploads(){
 const folders={main_logo_url:"branding",splash_logo_url:"branding",login_logo_url:"branding",splash_background_url:"branding",login_background_url:"branding",hero_banner_url:"banners",cover_image_url:"packages",gallery_text:"packages",image_url:"activities"};
 for(const [name,folder] of [...Object.entries(folders),["gallery_text","activities"],["gallery_text","destinations"],["cover_image_url","destinations"]]){
  const form=$(folder==="destinations"?"#destEdit":folder==="packages"?"#packageEditForm":folder==="activities"?"#activityEditForm":"#brandingForm");
  const target=form?.elements[name];if(!target||target.dataset.hasPicker)continue;
  target.dataset.hasPicker="1";
  const multi=name==="gallery_text",area=document.createElement("div");
  area.className="my-2";
  area.innerHTML='<label class="small fw-semibold">Upload '+(multi?'photos':'image')+'<input class="form-control form-control-sm mt-1" type="file" accept="image/jpeg,image/png,image/webp" '+(multi?'multiple':'')+'></label><div class="small mt-1" role="status">JPG, PNG or WebP · up to 5 MB each</div><img hidden width="112" height="74" style="object-fit:contain" alt="Uploaded image preview">';
  target.after(area);
  const picker=area.querySelector("input"),status=area.querySelector("[role=status]"),preview=area.querySelector("img");
  if(multi){
   const grid=document.createElement("div");grid.className="d-flex gap-2 flex-wrap mt-2";area.append(grid);
   const cover=form.elements[folder==="activities"?"image_url":"cover_image_url"];
   function paint(){
    const urls=target.value.split(/\r?\n/).map(s=>s.trim()).filter(Boolean);grid.replaceChildren();
    urls.forEach((url,i)=>{
     if(!/^https:\/\//i.test(url))return;
     const tile=document.createElement("div");
     tile.innerHTML='<img loading="lazy" referrerpolicy="no-referrer" alt="Photo '+(i+1)+'" width="96" height="72" class="rounded d-block object-fit-cover"><div class="d-flex flex-wrap gap-1 mt-1"></div>';
     tile.querySelector("img").src=url;
     function action(label,fn){const b=document.createElement("button");b.type="button";b.className="btn btn-sm btn-outline-dark";b.textContent=label;b.onclick=()=>{fn();target.value=urls.join("\n");paint()};tile.lastChild.append(b)}
     if(i)action("Move earlier",()=>{[urls[i-1],urls[i]]=[urls[i],urls[i-1]]});
     action("Use as cover",()=>{cover.value=url;cover.dispatchEvent(new Event("input",{bubbles:true}))});
     action("Remove",()=>urls.splice(i,1));grid.append(tile);
    });
   }
   target.addEventListener("input",paint);form.addEventListener("reset",()=>setTimeout(paint,0));
   form.closest(".modal")?.addEventListener("shown.bs.modal",paint);
  }else target.addEventListener("input",()=>{preview.hidden=!/^https:\/\//i.test(target.value);if(!preview.hidden)preview.src=target.value});
  let generation=0;
  form.addEventListener("reset",()=>{generation++;preview.hidden=true;status.textContent="JPG, PNG or WebP · up to 5 MB each"});
  picker.addEventListener("change",async()=>{
   const files=Array.from(picker.files||[]);if(!files.length)return;
   if(files.some(f=>!["image/jpeg","image/png","image/webp"].includes(f.type)||!f.size||f.size>5242880)){
    status.textContent="Choose JPG, PNG or WebP files up to 5 MB each.";picker.value="";return;
   }
   const version=generation,token=state.adminToken;
   if(!token||CFG.previewMode){status.textContent="Sign in on RoamingIQ.in to upload.";return}
   picker.disabled=true;form.dataset.uploads=String(Number(form.dataset.uploads||0)+1);
   let count=0;
   try{
    for(const file of files){
     if(version!==generation||token!==state.adminToken)return;
     status.textContent="Uploading "+(count+1)+" of "+files.length+"…";
     const body=new FormData();body.append("folder",folder);body.append("file",file);
     const result=await api("/media/upload",{method:"POST",body,timeoutMs:60000});
     if(version!==generation||token!==state.adminToken)return;
     const url=String(result.secure_url||result.url||"");
     if(!url.startsWith("https://")||result.approval_status!=="APPROVED")throw Error("No approved HTTPS image returned.");
     target.value=multi?[target.value.trim(),url].filter(Boolean).join("\n"):url;
     target.dispatchEvent(new Event("input",{bubbles:true}));preview.src=url;preview.hidden=false;count++;
    }
    status.textContent=count+" uploaded. Save this form to apply.";
   }catch(e){if(version===generation)status.textContent=count+" uploaded. "+(e.status===503?"Image storage is unavailable. Use an HTTPS URL.":e.status===403?"Upload permission required.":"Upload failed. Retry or paste an HTTPS URL.")}
   finally{form.dataset.uploads=String(Math.max(0,Number(form.dataset.uploads)-1));picker.value="";picker.disabled=false}
  });
  if(!form.dataset.uploadGuard){
   form.dataset.uploadGuard="1";
   form.addEventListener("submit",event=>{if(Number(form.dataset.uploads)>0){event.preventDefault();event.stopImmediatePropagation();toast("Wait for the image uploads to finish.","error")}},true);
  }
 }
}
async function requestApi(path,options={}){const method=String(options.method||"GET").toUpperCase();const previewRead=method==="GET"&&(/^\/destinations\/guides\/public\/[a-zA-Z0-9_-]+$/.test(path)||["/admin/services/public","/payments/memberships/plans","/packages","/activities","/admin/branding/public","/destinations/catalog"].includes(String(path).split("?")[0]));if(CFG.previewMode&&!previewRead)throw new Error("Preview is read-only: only published public catalogue data can be loaded. Sign-in, bookings and account changes are disabled here.");const headers=new Headers(options.headers||{});if(options.body&&!(options.body instanceof FormData))headers.set("Content-Type","application/json");if(CFG.previewMode)headers.delete("Authorization");const requestToken=options.customerSession?state.token:getToken();if(!CFG.previewMode&&options.auth!==false&&requestToken)headers.set("Authorization","Bearer "+requestToken);const controller=new AbortController(),timeoutMs=options.timeoutMs||((path.startsWith("/admin/")||path.startsWith("/support/threads")||path.startsWith("/destinations/admin/")||path.startsWith("/activities?include_all_status"))?18000:40000),timeout=setTimeout(()=>controller.abort(),timeoutMs);try{const response=await fetch(API+path,{...options,headers,signal:controller.signal});const raw=await response.text();let data={};try{data=raw?JSON.parse(raw):{}}catch{data={detail:raw||response.statusText}}if(!response.ok){const error=new Error(data.detail||data.message||("Request failed ("+response.status+")"));error.status=response.status;throw error;}return data}catch(error){if(error?.name==="AbortError")throw new Error("The server did not respond within "+Math.ceil(timeoutMs/1000)+" seconds. Check your connection and try again.");throw error}finally{clearTimeout(timeout)}}
function applyWebsiteFeatureFlags(b){
 const enabled=(key,fallback)=>b[key]===undefined?fallback:!!b[key];
 const sections=Array.isArray(b.homepage_sections)?b.homepage_sections.map(x=>String(x||"").trim()).filter(Boolean):[];
 const sectionOn=(key)=>sections.length===0||sections.includes(key);
 const showPackages=state.services?.packages!==false&&enabled("website_packages_enabled",true)&&sectionOn("packages"),showActivities=state.services?.activities!==false&&enabled("website_activities_enabled",true)&&sectionOn("activities"),showAi=enabled("website_ai_search_enabled",true)&&(sectionOn("ai_search")||sectionOn("ai-planner")),showSearch=enabled("website_search_enabled",true);
 // Bus, stays, trains, flights and hotel inventory are intentionally paused.
 // Keep legacy feature keys disabled even if older branding records contain true values.
 const extras=false;
 document.querySelectorAll("[data-hotel-discovery-link]").forEach(el=>el.classList.toggle("d-none",b.website_hotel_discovery_enabled!==true));
 window.ROAMINGIQ_FEATURES={bus:false,stays:false,train:false,flights:false,hotels:false,hostels:false};
 const hide=(selector,visible)=>{const el=$(selector);if(el)el.classList.toggle("d-none",!visible)};
 if($("#seasonalTrips"))$("#seasonalTrips").hidden=!sectionOn("explore")||!showSearch||b.website_appearance?.seasonal===false;
 hide("#trips",showPackages);hide("#travel-services",showActivities);hide("#ai-planner",showAi);hide("#itinerary-plans",sectionOn("itinerary_plans"));hide("#tripSearchForm",showSearch);
 state.hideGroup=state.services?.group===false||!enabled("website_group_packages_enabled",true);
 state.hidePackages=!showPackages;
 for(const [anchor,visible] of [["#trips",showPackages],["#travel-services",showActivities],["#ai-planner",showAi],["#itinerary-plans",sectionOn("itinerary_plans")]]){
  document.querySelectorAll('a[href="'+anchor+'"]').forEach(a=>a.classList.toggle("d-none",!visible));
 }
 if(!showSearch)$("#destination-discovery")?.setAttribute("hidden","");else if($("#guideResults")?.children.length)$("#destination-discovery")?.removeAttribute("hidden");
 if(state.packages?.length&&$("#tripGrid")?.getAttribute("aria-busy")!=="true")renderPackages();hide("#travel-marketplace",extras);
 ["how-it-works","experiences","explore","partners","app","contact"].forEach(key=>{
 hide("#"+key,sectionOn(key));document.querySelectorAll('a[href="#'+key+'"]').forEach(a=>a.classList.toggle("d-none",!sectionOn(key)));
 });
 $$(".ad-slot-wrap").forEach(el=>el.classList.add("d-none"));
 const groupFilter=$("#packageTypeFilter");if(groupFilter){groupFilter.disabled=state.hideGroup;if(state.hideGroup)groupFilter.value=""}
 $$("[data-market-category]").forEach(btn=>{const k=btn.dataset.marketCategory,flags=window.ROAMINGIQ_FEATURES||{};btn.hidden=k==="all"?false:k==="bus"?!flags.bus:k==="train"?!flags.train:k==="flight"?!flags.flights:k==="hotel"?!flags.hotels&&!flags.stays:k==="hostel"?!flags.hostels&&!flags.stays:true});
 window.dispatchEvent(new Event("ri:website-features-updated"));
}
let detailSEO=false;
function shareMeta(title,kind,item){
 const url="https://roamingiq.in/?"+kind+"="+encodeURIComponent(item.id);
 const fields=new Map();
 function set(selector,attr,value){
  const node=document.querySelector(selector);
  if(!node||!value)return;
  fields.set(node,[attr,node.getAttribute(attr)]);
  node.setAttribute(attr,value);
 }
 const previous=document.title,active=detailSEO;
 detailSEO=true;
 document.title=title;
 set('link[rel="canonical"]','href',url);
 const desc=String(item.description||item.short_description||title).slice(0,165);
 set('meta[name="description"]','content',desc);
 const image=item.cover_image_url||item.image_url||item.hero_image_url;
 for(const [key,val] of Object.entries({url,title,description:desc,image:/^https:\/\//.test(image)?image:null})){
  set('meta[property="og:'+key+'"]','content',val);
  set('meta[name="twitter:'+key+'"]','content',val);
 }
 return ()=>{detailSEO=active;document.title=previous;fields.forEach(([attr,value],el)=>el.setAttribute(attr,value))};
}
function setBranding(b){state.branding=b||{};applyWebsiteFeatureFlags(state.branding);const root=document.documentElement;const map={primary_color_hex:"--ri-orange",secondary_color_hex:"--ri-teal",background_color_hex:"--ri-ink",card_color_hex:"--ri-card"};Object.keys(map).forEach(k=>{if(/^#[0-9a-f]{6}$/i.test(b[k]||""))root.style.setProperty(map[k],b[k])});if(b.brand_name){$$("[data-brand-name]").forEach(el=>el.innerHTML=esc(b.brand_name).replace(/IQ$/,'<span class="brand-iq">IQ</span>')+'<small>TRAVEL, YOUR WAY</small>');if(!detailSEO)document.title=b.brand_name+" — "+(b.tagline||"Travel Smarter. Explore More.")}if(b.hero_title)$("#heroTitle").innerHTML=esc(b.hero_title).replace(/\n/g,"<br>");if(b.hero_subtitle)$("#heroSubtitle").textContent=b.hero_subtitle;if(b.hero_banner_url) $(".hero-photo").style.backgroundImage="url("+JSON.stringify(b.hero_banner_url)+")";if(b.contact_email)$("#supportEmail").textContent=b.contact_email;if(b.contact_phone)$("#supportPhone").textContent=b.contact_phone;if(!detailSEO&&b.website_meta_title)document.title=b.website_meta_title;if(!detailSEO&&b.website_meta_description){const meta=document.querySelector('meta[name="description"]');if(meta)meta.content=b.website_meta_description}if(b.main_logo_url){$$(".brand-mark").forEach(el=>{el.innerHTML='<img alt="" src="'+esc(b.main_logo_url)+'" style="width:100%;height:100%;object-fit:contain;border-radius:inherit">';})}window.RIAppearance?.setHeroBase(b);window.RIAppearance?.apply(b?.website_appearance);}
let brandingVersion=0;
async function loadBranding(){
 const version=++brandingVersion,first=window.riFirstBranding;
 delete window.riFirstBranding;
 const pending=$("#hotelLinkPending");
 try{
  const initial=first?await first:null;
  if(version!==brandingVersion)return;
  const d=initial?.branding?initial:await api("/admin/branding/public",{auth:false,cache:"no-store",credentials:"omit",timeoutMs:12000});
  if(version!==brandingVersion)return;
  if(!d?.branding)throw Error("No public branding");
  if(pending)pending.hidden=true;
  setBranding(d.branding);const consentNeeded=!!state.branding.google_ads_enabled&&state.branding.google_ads_consent_required!==false&&!state.adsAccepted&&localStorage.getItem("ri_ads_consent")!=="essential";$("#cookieConsent").classList.toggle("d-none",!consentNeeded);renderAds()}catch(e){if(version!==brandingVersion)return;
  console.warn("Public branding unavailable",e.message);
  if(pending&&!pending.hidden){
   const retry=document.createElement("button");
   retry.className="btn btn-light btn-sm";retry.textContent="Retry stays";
   retry.onclick=()=>{pending.textContent="Checking stays…";loadBranding()};
   pending.replaceChildren(retry);
  }
 }}
function localDateKey(){const d=new Date();return d.getFullYear()+"-"+String(d.getMonth()+1).padStart(2,"0")+"-"+String(d.getDate()).padStart(2,"0")}
function availablePackageDepartures(p){const today=localDateKey();return (Array.isArray(p?.departures)?p.departures:[]).filter(d=>{const date=String(d?.departure_date||"");return date.length===10&&date[4]==="-"&&date[7]==="-"&&date>=today&&String(d?.status||"AVAILABLE").toUpperCase()==="AVAILABLE"&&Number(d?.available_slots)>0}).sort((a,b)=>String(a.departure_date).localeCompare(String(b.departure_date)))}
function cataloguePhoto(url){
 if(typeof url!=="string"||!/^https:\/\//i.test(url)||/ai-illustrations|placeholder|picsum|images\.unsplash\.com/i.test(url))return "";
 try{return new URL(url).href.replace(/"/g,"%22")}catch{return ""}
}
function coverArt(img,title){
 return img?'<img class="ri-cover" loading="lazy" decoding="async" src="'+esc(img)+'" alt="'+esc(title)+'" onerror="this.remove()">':"";
}
function packageCard(p){const img=cataloguePhoto(p.cover_image_url||p.gallery?.[0]);const price=Number(p.discounted_price_inr)>0?p.discounted_price_inr:p.price_inr;const duration=p.duration_days?String(p.duration_days)+"D / "+String(p.duration_nights??Math.max(0,Number(p.duration_days)-1))+"N":"Curated journey";const nextDeparture=availablePackageDepartures(p)[0]?.departure_date;const groupSize=Number(p.max_group_size||0);const groupLabel=groupSize>1?"Group departure":"Flexible journey";const inclusions=Array.isArray(p.inclusions)?p.inclusions.length:0;const dateLabel=nextDeparture?new Date(nextDeparture+"T00:00:00").toLocaleDateString("en-IN",{day:"numeric",month:"short",year:"numeric"}):"";return '<div class="col-md-6 col-xl-4"><article class="trip-card" style="cursor:pointer" data-book="'+esc(p.id)+'"><div class="trip-image">'+coverArt(img,p.title)+'<span class="trip-tag">'+esc(p.category||"CURATED TRIP")+'</span><span class="trip-price-tag">'+esc(duration)+'</span></div><div class="trip-body"><div class="trip-meta"><span><i class="bi bi-geo-alt me-1"></i>'+esc(p.destination||"India")+'</span><span><i class="bi bi-people me-1"></i>'+esc(groupLabel)+'</span></div><h4>'+esc(p.title||"RoamingIQ journey")+'</h4><p>'+esc((p.description||"A thoughtfully curated RoamingIQ journey.").slice(0,135))+(p.description&&p.description.length>135?"…":"")+'</p><div class="d-flex flex-wrap gap-2 small text-muted mb-3">'+(dateLabel?'<span><i class="bi bi-calendar-event me-1"></i>Next: '+esc(dateLabel)+'</span>':p.booking_window?.status==="AVAILABLE"&&Number(p.booking_window.available_slots)>0?'<span>Travel window: '+esc(p.booking_window.window_start_date)+' to '+esc(p.booking_window.window_end_date)+'</span>':'<span>Check dates</span>')+(inclusions?'<span><i class="bi bi-check2-circle me-1"></i>'+inclusions+' inclusions</span>':"")+(groupSize>1?'<span><i class="bi bi-people me-1"></i>Up to '+groupSize+' travellers</span>':"")+'</div><div class="trip-foot"><div><strong>'+money(price)+'</strong><small class="d-block text-muted">per person · package details</small></div><button data-book="'+esc(p.id)+'">Explore package <i class="bi bi-arrow-up-right"></i></button></div></div></article></div>'}
let destinationSearchTimer=null;
async function searchDestinations(query){
 const box=$("#destinationSuggestions");if(!box)return;
 if(!query||query.length<2){box.classList.add("d-none");box.innerHTML="";return}
 try{
  const rows=guideIndex.filter(d=>matchesGuide(d,query)).slice(0,5);
  if(!rows.length){box.classList.add("d-none");return}
  box.innerHTML=rows.map(x=>{const name=x.name||x.destination_name||x.title||"";const area=[x.city,x.state].filter(Boolean).join(", ");return '<button type="button" class="destination-suggestion" role="option" data-destination-choice="'+esc(name)+'"><strong>'+esc(name)+'</strong>'+(area?'<small>'+esc(area)+'</small>':"")+'</button>'}).join("");
  box.classList.remove("d-none");
 }catch(e){console.warn("Destination catalogue search unavailable",e.message);box.classList.add("d-none")}
}
let packageLoadSequence=0;
function normalizePackageResponse(payload){
 const candidates=[payload,payload?.packages,payload?.items,payload?.result,payload?.result?.packages,payload?.data?.packages];
 const rows=candidates.find(Array.isArray);
 if(!rows)throw new Error("The trip service returned an unexpected response. Please try again.");
 return rows;
}

function renderExploreDestinations(rows){
 const grid=$("#exploreDestinationGrid");if(!grid)return;
 const cards=rows.slice(0,8);
 grid.innerHTML=cards.length?cards.map((d,i)=>{const name=d.name||"Explore India",image=d.cover_image_url||d.image_url||"",tag=d.category||"DESTINATION GUIDE",description=d.overview||d.short_description||d.description||"Explore local highlights and curated travel information.";return '<a class="destination-card" href="#destination-discovery" data-destination="'+esc(name)+'" style="'+(image?'background-image:url(&quot;'+esc(image)+'&quot;)':'')+'"><div><span>'+esc(String(tag).toUpperCase())+'</span><h3>'+esc(name)+'</h3><p>'+esc(description)+'</p></div><i class="bi bi-arrow-up-right-circle"></i></a>'}).join(""):'<div class="destination-loading">Published destination guides will appear here when added in Admin CMS.</div>';
}

let currentGuideRows=[];
function renderGuideResults(rows){
 currentGuideRows=rows;
 const host=$("#guideResults");if(!host)return;
 host.innerHTML=rows.length?'<div class="destination-results-heading"><strong>'+rows.length+' matching places</strong><span>Curated from RoamingIQ</span></div>'+rows.map(d=>{
  const attraction=d.type==="attraction",name=d.name||"Place",location=[d.location_label,d.destination_name,d.state,d.country].filter(Boolean).join(", "),guideId=attraction?d.destination_id:d.id,guideName=attraction?(d.destination_name||name):name;
  const mapSearchQuery=[d.map_query,name,d.destination_name,d.location_label,d.state,d.country].filter(Boolean).join(", ");
  const pin=resolveDestinationCoords(d);
  const meta=[d.category,d.visit_duration,d.entry_fee].filter(Boolean).join(" · "),hours=d.opening_hours||"",description=d.description||"Explore this RoamingIQ-curated place.";
  return '<article class="destination-result-card"><div class="destination-result-top"><div class="destination-result-icon" aria-hidden="true"><i class="bi '+(attraction?'bi-geo-alt':'bi-compass')+'"></i></div><div class="destination-result-title"><div class="destination-result-kicker">'+esc(attraction?(d.category||"ATTRACTION"):"DESTINATION GUIDE")+'</div><h5>'+esc(name)+'</h5><div class="destination-result-location"><i class="bi bi-geo-alt"></i> '+esc(location||"Location details in RoamingIQ guide")+'</div></div></div><p class="destination-result-description">'+esc(description)+'</p><div class="destination-result-facts">'+(meta?'<span><i class="bi bi-info-circle"></i>'+esc(meta)+'</span>':"")+(hours?'<span><i class="bi bi-clock"></i>'+esc(hours)+'</span>':"")+(d.best_time?'<span><i class="bi bi-sun"></i>Best: '+esc(d.best_time)+'</span>':"")+'</div><div class="destination-result-actions"><button type="button" class="btn btn-brand btn-sm" data-destination-guide="'+esc(guideId||"")+'" data-destination-name="'+esc(guideName)+'">'+(attraction?'Unlock place details':'Explore overview & budget')+' <i class="bi bi-arrow-up-right ms-1"></i></button>'+(attraction?'':pin?'<a class="btn btn-outline-dark btn-sm" data-map-route-to target="_blank" rel="noopener noreferrer" href="https://www.google.com/maps/dir/?api=1&destination='+encodeURIComponent(pin)+'">Directions</a>':'<small>No verified pin yet</small><a target="_blank" rel="noopener noreferrer" href="https://www.google.com/maps/search/?api=1&query='+encodeURIComponent(mapSearchQuery)+'">Find exact place on map</a>')+'</div></article>';
 }).join(""):'<div class="destination-empty"><i class="bi bi-search"></i><strong>No matching RoamingIQ places found</strong><span>Try a destination, beach, fort or landmark name.</span></div>';
}
function destinationPhoto(d){
 const url=String(d?.cover_image_url||d?.image_url||"");
 if(!/^https:\/\//i.test(url))return "";
 const credit=String(d?.image_attribution||d?.license_attribution||"").split(" | Cover: ").pop();
 const caption=[d?.image_caption,credit].filter(Boolean).join(" · ");
 const license=/^https:\/\//i.test(d?.image_license_url||"")?' <a href="'+esc(d.image_license_url)+'" target="_blank" rel="noopener noreferrer">License</a>':"";
 return '<figure class="mb-3"><img class="img-fluid rounded w-100" style="max-height:320px;object-fit:contain" loading="lazy" decoding="async" src="'+esc(url)+'" alt="'+esc(d.name||"Destination")+'" onerror="this.closest(\'figure\').hidden=true">'+(caption||license?'<figcaption class="small text-muted mt-1">'+esc(caption)+license+'</figcaption>':"")+'</figure>';
}
function destinationGallery(d){
 let photos=d?.gallery||d?.gallery_json||[];
 if(typeof photos==="string"){try{photos=JSON.parse(photos)}catch{return ""}}
 if(!Array.isArray(photos))return "";
 const figures=photos.slice(0,12).map(p=>typeof p==="string"?{image_url:p}:p).filter(p=>p&&typeof p==="object").map(p=>destinationPhoto({name:p.name||p.title||d.name,cover_image_url:p.url||p.image_url||p.cover_image_url,license_attribution:p.license_attribution||[p.author,p.license,p.source_url].filter(Boolean).join(" · ")})).filter(Boolean);
 return figures.length?'<h6 class="mt-4">Photo gallery</h6><div class="row row-cols-1 row-cols-sm-2 g-2">'+figures.map(f=>'<div class="col">'+f+'</div>').join("")+'</div>':"";
}
function resolveDestinationCoords(item={}){
 const lat=item.latitude??item.lat,lon=item.longitude??item.lng??item.lon;
 const numeric=x=>typeof x==="number"||typeof x==="string"&&x.trim()!=="";
 if(!numeric(lat)||!numeric(lon)||!(Math.abs(Number(lat))<=90&&Math.abs(Number(lon))<=180))return null;
 return Number(lat)+","+Number(lon);
}
function guideRouteLinks(d,name){
 const destination=resolveDestinationCoords(d);
 const fuel='<details open class="mb-3"><summary>Distance &amp; fuel</summary><label class="form-label">Route distance (km)<input data-fuel type="number" min="0" class="form-control"></label><label class="form-label">Mileage (km/L)<input data-fuel type="number" min="0" class="form-control"></label><label class="form-label">Fuel price (₹/L, editable estimate)<input data-fuel type="number" min="0" class="form-control"></label><p data-fuel-result role="status" class="small">Enter route distance, mileage and fuel price.</p></details>';
 const fares='<h6 class="mt-3">Estimated one-way travel costs</h6><label class="form-label">Departure date and time (local)<input type="datetime-local" data-departure class="form-control"></label><p class="small text-muted">Enter route distance in the calculator above. Indicative per-person fares, not live quotes; vehicle fuel is per vehicle.</p><div data-fare-estimates role="status">Enter distance to calculate estimates.</div>';
 if(!destination)return '<p>No verified pin yet · open the exact place in Google Maps</p><a target="_blank" rel="noopener noreferrer" href="https://www.google.com/maps/search/?api=1&query='+encodeURIComponent([name,d.state,d.country].filter(Boolean).join(", "))+'">Search Google Maps</a><section data-journey >'+fuel+fares+'</section>';
 const base="https://www.google.com/maps/dir/?api=1&destination="+encodeURIComponent(destination);
 return '<section data-journey data-dest-coords="'+esc(destination)+'" class="border rounded p-3 mb-3"><h6>Plan your journey</h6><label class="form-label">Starting location<input data-origin class="form-control" placeholder="City, address or latitude,longitude"></label><button type="button" data-gps class="btn btn-outline-dark btn-sm ms-2">Use current location</button><p data-origin-status role="status" class="small"></p><button type="button" data-road-route class="btn btn-outline-dark btn-sm mb-2"'+(CFG.roadRoutingBase?'':' hidden')+'>Calculate road route</button><p data-road-status class="small" role="status"></p>'+fuel+'<p class="small text-muted">Google Maps uses your current location when available. Check live directions and travel times there.</p><div class="d-flex flex-wrap gap-2">'+[["driving","Car / road"],["two-wheeler","Motorbike"],["transit","Public transport"],["walking","Walking"]].map(([mode,label])=>'<a class="btn btn-outline-dark btn-sm" target="_blank" rel="noopener noreferrer" href="'+esc(base+"&travelmode="+mode)+'">'+esc(label)+'</a>').join("")+'</div><p class="small text-muted mt-2 mb-0">Transit coverage varies. Flight, bus and train fares are not verified by RoamingIQ.</p>'+fares+'<h6 class="mt-3">Possible sightseeing stops</h6><div data-corridor role="status" class="small">Select current location to discover nearby corridor destinations.</div></section>';
}
function bindGuideJourney(host){
 const section=host.querySelector("[data-journey]");if(!section)return;
 const origin=section.querySelector("[data-origin]"),status=section.querySelector("[data-origin-status]");
 const fields=[...section.querySelectorAll("[data-fuel]")];
 const links=[...section.querySelectorAll('a[href^="https://www.google.com/maps/dir/"]')];
 const refresh=()=>{for(const a of links){const u=new URL(a.href);if(origin.value.trim())u.searchParams.set("origin",origin.value.trim());else u.searchParams.delete("origin");a.href=u.href}};
 const corridor=()=>{const out=section.querySelector("[data-corridor]");const parse=v=>{const parts=v.split(",");if(parts.some(x=>!x.trim()))return null;const p=parts.map(Number);return p.length===2&&p.every(Number.isFinite)&&Math.abs(p[0])<=90&&Math.abs(p[1])<=180?p:null};const start=parse(origin.value),end=parse(section.dataset.destCoords||"");if(!start||!end){out.textContent="Select GPS location and a mapped destination.";return}const scale=Math.cos((start[0]+end[0])*Math.PI/360),dx=(end[1]-start[1])*scale,dy=end[0]-start[0],len=dx*dx+dy*dy;if(len<0.0001){out.textContent="Journey too short for corridor suggestions.";return}const seen=new Set();const matches=[...currentGuideRows,...guideIndex].filter(d=>d.latitude!=null&&d.longitude!=null).map(d=>{const x=(Number(d.longitude)-start[1])*scale,y=Number(d.latitude)-start[0],t=(x*dx+y*dy)/len;return {d,t,offset:111*Math.hypot(x-t*dx,y-t*dy)}}).filter(p=>p.t>.05&&p.t<.95&&p.offset<=25).sort((a,b)=>a.t-b.t).filter(p=>{const k=String(p.d.name).toLowerCase();if(seen.has(k))return false;seen.add(k);return true}).slice(0,8);out.innerHTML=matches.length?'<p>Approximate straight-line corridor suggestions, not verified road stops.</p>'+matches.map(({d,offset})=>'<p><a target="_blank" rel="noopener noreferrer" href="https://www.google.com/maps/search/?api=1&query='+encodeURIComponent(d.latitude+","+d.longitude)+'">'+esc(d.name)+'</a> · '+Math.round(offset)+' km from estimated corridor</p>').join(""):"No matching catalogue destinations in the approximate corridor.";};const coordinateDistance=()=>{const parse=v=>{const p=v.split(",");if(p.length!==2||p.some(x=>!x.trim()))return null;const [a,b]=p.map(Number);return Number.isFinite(a)&&Number.isFinite(b)&&Math.abs(a)<=90&&Math.abs(b)<=180?[a,b]:null};const start=parse(origin.value),end=parse(section.dataset.destCoords||"");if(!start||!end)return false;const rad=Math.PI/180,a=start[0]*rad,b=end[0]*rad,h=Math.sin((b-a)/2)**2+Math.cos(a)*Math.cos(b)*Math.sin((end[1]-start[1])*rad/2)**2;fields[0].value=Math.ceil(12742*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))))*1.3);return true};origin?.addEventListener("input",()=>{section.querySelector("[data-road-status]").textContent="";refresh();corridor();fields[0].value="";const ok=coordinateDistance();calculate();estimate();status.textContent=ok?"Approximate road distance (straight-line × 1.3). Edit using actual route distance.":"Starting point changed. Enter the new route distance or use GPS.";});
 if(origin){
 section.querySelector("[data-gps]").addEventListener("click",()=>{
 if(!navigator.geolocation){status.textContent="Location unavailable. Enter your starting point.";return}
 status.textContent="Requesting location…";
 navigator.geolocation.getCurrentPosition(p=>{origin.value=p.coords.latitude+","+p.coords.longitude;refresh();corridor();warmGuides().then(()=>{if(section.isConnected)corridor()});status.textContent="Current location selected.";const target=section.dataset.destCoords;if(target){const [lat,lon]=target.split(",").map(Number),rad=Math.PI/180,a=p.coords.latitude*rad,b=lat*rad,h=Math.sin((b-a)/2)**2+Math.cos(a)*Math.cos(b)*Math.sin((lon-p.coords.longitude)*rad/2)**2,air=12742*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))));if(Number.isFinite(air)&&air>0){fields[0].value=Math.ceil(air*1.3);calculate();estimate();status.textContent="Approximate distance based on straight-line distance × 1.3. Edit using actual Google Maps route distance.";}}},()=>{status.textContent="Location unavailable. Enter your starting point."},{timeout:10000,maximumAge:60000});
 });
 const cities=document.createElement("datalist");cities.id="gOrigins";section.append(cities);origin.setAttribute("list",cities.id);
 origin.addEventListener("focus",async()=>{await warmGuides();if(!section.isConnected)return;cities.replaceChildren(...guideIndex.filter(x=>resolveDestinationCoords(x)).map(item=>new Option(item.name,item.name)))},{once:true});
 origin.addEventListener("change",()=>{const item=guideIndex.find(x=>x.name.toLowerCase()===origin.value.trim().toLowerCase());if(item&&resolveDestinationCoords(item)){origin.title=item.name;origin.value=resolveDestinationCoords(item);origin.dispatchEvent(new Event("input"));status.textContent=item.name+" · "+status.textContent}});
 }
 fields[2].value="105"; fields[1].value="18";
 const distanceLabel=fields[0].closest("label");if(distanceLabel)distanceLabel.title="Enter actual road distance when known";
 const calculate=()=>{const [km,mileage,price]=fields.map(f=>Number(f.value));section.querySelector("[data-fuel-result]").textContent=km>0&&mileage>0&&price>0?"Estimated fuel: ₹"+Math.round(km/mileage*price).toLocaleString("en-IN")+" ("+(km/mileage).toFixed(1)+" L). Excludes tolls and parking.":"Enter route distance, mileage and fuel price."};
 const estimate=()=>{const km=Number(fields[0].value),price=Number(fields[2].value),out=section.querySelector("[data-fare-estimates]");if(!out)return;if(!Number.isFinite(km)||km<=0){out.textContent="Enter distance to calculate estimates.";return}const money=n=>"₹"+Math.round(n).toLocaleString("en-IN");const range=(a,b)=>money(a)+" – "+money(b);const rows=[["Bus",range(Math.max(100,km*1.5),Math.max(200,km*4))],["Train",range(Math.max(50,km*.5),Math.max(150,km*3))],["Flight",range(Math.max(2500,km*4),Math.max(5000,km*12))]];if(Number.isFinite(price)&&price>0){rows.push(["Motorbike fuel",range(km/50*price,km/30*price)],["Car fuel",range(km/18*price,km/12*price)])}else{rows.push(["Motorbike fuel","Enter fuel price"],["Car fuel","Enter fuel price"])}const duration=h=>{const minutes=Math.ceil(h*60);return Math.floor(minutes/60)+"h "+minutes%60+"m"};const departure=new Date(section.querySelector("[data-departure]").value).getTime();const arrival=h=>new Date(departure+h*3600000).toLocaleString("en-IN",{day:"numeric",month:"short",hour:"numeric",minute:"2-digit"});const times={"Bus":[km/65,km/35],"Train":[km/85,km/40],"Flight":[2+km/1.3/850,4+km/1.3/550],"Motorbike fuel":[km/55,km/30],"Car fuel":[km/75,km/40]};out.innerHTML=rows.map(([label,value])=>'<div class="d-flex justify-content-between border-bottom py-2"><div><strong>'+esc(label)+'</strong><div class="small text-muted">'+esc(times[label].map(duration).join(" – "))+(Number.isFinite(departure)?'<br>Est. arrival: '+esc(times[label].map(arrival).join(" – ")):"")+'</div></div><span>'+esc(value)+'</span></div>').join("")+'<p class="small text-muted mt-2">Illustrative distance-based fares and durations, not scheduled or traffic-aware arrival times. Flight uses road distance as a rough proxy and includes estimated airport time. Service availability, dates, class, tolls and demand can change actual costs.</p>'};
 section.querySelector("[data-road-route]")?.addEventListener("click",async()=>{const button=section.querySelector("[data-road-route]"),out=section.querySelector("[data-road-status]");const parse=v=>{const p=v.split(",");if(p.length!==2||p.some(x=>!x.trim()))return null;const [lat,lon]=p.map(Number);return Number.isFinite(lat)&&Number.isFinite(lon)&&Math.abs(lat)<=90&&Math.abs(lon)<=180?[lon,lat]:null};const start=parse(origin.value),end=parse(section.dataset.destCoords||"");if(!start||!end){out.textContent="Select GPS or enter valid coordinates first.";return}const original=origin.value;let base;try{base=new URL(CFG.roadRoutingBase);if(base.protocol!=="https:"||base.username||base.password)throw Error()}catch{out.textContent="Road routing is not configured.";return}if(!window.confirm("Send your starting and destination coordinates to "+base.hostname+" to calculate a road route?"))return;button.disabled=true;out.textContent="Calculating road route…";const controller=new AbortController(),timer=setTimeout(()=>controller.abort(),12000);try{const url=new URL(base.href.replace(/\/$/,"")+"/route/v1/driving/"+start.join(",")+";"+end.join(","));url.searchParams.set("overview","full");url.searchParams.set("geometries","geojson");url.searchParams.set("steps","false");const res=await fetch(url,{signal:controller.signal,credentials:"omit",referrerPolicy:"no-referrer"});if(!res.ok)throw Error();const data=await res.json(),route=data.routes?.[0];if(data.code!=="Ok"||!route||!Number.isFinite(route.distance)||route.distance<=0||!Number.isFinite(route.duration)||route.duration<0)throw Error();if(!section.isConnected||origin.value!==original)return;fields[0].value=(route.distance/1000).toFixed(1);calculate();estimate();const geometry=route.geometry?.coordinates;if(Array.isArray(geometry)&&geometry.length>=2&&geometry.every(p=>Array.isArray(p)&&p.length>=2&&Number.isFinite(p[0])&&Number.isFinite(p[1]))){const renderStops=()=>{if(!section.isConnected||origin.value!==original)return;const points=geometry.filter((p,i)=>i===0||i===geometry.length-1||i%Math.max(1,Math.ceil(geometry.length/3000))===0);const candidates=[...currentGuideRows,...guideIndex].filter(d=>d.latitude!=null&&d.longitude!=null&&Number.isFinite(Number(d.latitude))&&Number.isFinite(Number(d.longitude))).map(d=>{let best=Infinity,order=0;const lat=Number(d.latitude),lon=Number(d.longitude),scale=Math.cos(lat*Math.PI/180);for(let i=1;i<points.length;i++){const x=(points[i-1][0]-lon)*scale,y=points[i-1][1]-lat,dx=(points[i][0]-points[i-1][0])*scale,dy=points[i][1]-points[i-1][1],len=dx*dx+dy*dy,t=len?Math.max(0,Math.min(1,-(x*dx+y*dy)/len)):0,dist=111*Math.hypot(x+t*dx,y+t*dy);if(dist<best){best=dist;order=i-1+t}}return {d,best,order}}).filter(p=>p.best<=15&&p.order>0&&p.order<points.length-1).sort((a,b)=>a.order-b.order);const seen=new Set(),stops=candidates.filter(p=>{const k=String(p.d.name).toLowerCase();if(seen.has(k))return false;seen.add(k);return true}).slice(0,8);section.querySelector("[data-corridor]").innerHTML=stops.length?"<p>Places near the calculated road route (straight-line proximity, not detour distance).</p>"+stops.map(({d,best})=>'<p><a target="_blank" rel="noopener noreferrer" href="https://www.google.com/maps/search/?api=1&query='+encodeURIComponent(d.latitude+","+d.longitude)+'">'+esc(d.name)+'</a> · '+Math.round(best)+' km from route</p>').join(""):"No catalogue destinations found within 15 km of the calculated route.";};renderStops();warmGuides().then(renderStops);}out.textContent="Road route: "+fields[0].value+" km · "+Math.round(route.duration/60)+" minutes estimated driving time (not live traffic).";}catch{out.textContent="Road routing unavailable. Existing indicative calculator remains available."}finally{clearTimeout(timer);button.disabled=false}});
 section.querySelector("[data-departure]").addEventListener("input",estimate);fields.forEach(f=>f.addEventListener("input",()=>{calculate();estimate()}));estimate();
}
let guideOpenSequence=0;
const guideTabs=[["overview","bi-compass","Overview"],["attractions","bi-camera","Attractions"],["itinerary","bi-calendar2-week","Itinerary"],["stays","bi-house-door","Stays"],["food","bi-cup-hot","Food"],["transit","bi-car-front","Transit"],["safety","bi-shield-check","Safety"],["budget","bi-wallet2","Budget"]];
const guideFreeTabs=new Set(["overview","budget"]);
function guideMapLink(query,mode=""){return "https://www.google.com/maps/"+(mode?"dir/?api=1&destination="+encodeURIComponent(query)+"&travelmode="+encodeURIComponent(mode):"search/?api=1&query="+encodeURIComponent(query))}
function guideList(value){return Array.isArray(value)?value:[]}
function guidePhotoCard(item,hero=false){
 const url=String(item.cover_image_url||item.image_url||"");
 if(!/^https:\/\//i.test(url))return hero?'<div class="dg-photo-fallback"><i class="bi bi-image"></i><span>Destination photo pending</span></div>':"";
 const ai=item.image_rights==="AI_GENERATED"||url.includes("/ai-illustrations/");
 const raw=String(item.image_attribution||item.license_attribution||"").split(" | Cover: ").pop();
 const credit=raw.replace(/https?:\/\/[^\s;]+/g,"").replace(/[;\s]+$/,"").trim();
 const urls=raw.match(/https:\/\/[^\s;]+/g)||[];
 const source=item.image_source_url||urls.find(x=>!x.includes("creativecommons.org"))||"";
 const license=item.image_license_url||urls.find(x=>x.includes("creativecommons.org"))||"";
 const link=(u,t)=>/^https:\/\//i.test(u)?' <a href="'+esc(u)+'" target="_blank" rel="noopener noreferrer">'+t+'</a>':"";
 return '<figure class="dg-photo'+(hero?" dg-hero-photo":"")+(ai?" dg-ai-photo":"")+'"><img src="'+esc(url)+'" alt="'+esc((ai?"AI illustration of ":"")+(item.name||"Destination"))+'" loading="'+(hero?"eager":"lazy")+'" decoding="async" onerror="this.hidden=true;this.nextElementSibling.hidden=false"><div class="dg-photo-fallback" hidden><i class="bi bi-image"></i> Photo unavailable</div><figcaption>'+(ai?'<strong class="dg-ai-label">AI illustration · not actual site</strong>':"")+(item.image_caption&&!ai?'<span>'+esc(item.image_caption)+'</span>':"")+(credit?'<details><summary>Photo credit</summary><span>'+esc(credit)+link(source,"Source")+link(license,"Licence")+'</span></details>':link(source,"Source")+link(license,"Licence"))+'</figcaption></figure>';
}
function renderDestinationExperience(host,d,g,paid,actions){
 const name=d.name||"Destination",arr=guideList(g.rich_attractions),days=guideList(g.day_itinerary),stays=guideList(g.stay_recommendations),foods=guideList(g.local_food_guide);
 const highlights=guideList(g.highlights).length?g.highlights:guideList(d.highlights);
 const base=Math.max(0,Number(d.avg_cost_per_day_inr||d.budget_per_day_inr||0)||0);
 let people=2,nights=Math.max(1,Math.min(30,days.length||2)),style="moderate",category="All",dayIndex=0,tab="overview";
 const factors={budget:.7,moderate:1,luxury:1.8};
 const total=()=>Math.round(base*people*nights*factors[style]);
 const maps=(q,t="Directions")=>'<a class="dg-link" target="_blank" rel="noopener noreferrer" href="'+esc(guideMapLink(q,"driving"))+'"><i class="bi bi-signpost-2"></i> '+t+'</a>';
 const search=(q,t)=>'<a class="dg-link" target="_blank" rel="noopener noreferrer" href="'+esc(guideMapLink(q))+'">'+t+' <i class="bi bi-box-arrow-up-right"></i></a>';
 const empty=t=>'<div class="dg-empty"><i class="bi bi-info-circle"></i><p>'+esc(t)+'</p></div>';
 const heading=(t,sub)=>'<header class="dg-section-heading"><h2>'+esc(t)+'</h2><p>'+esc(sub)+'</p></header>';
 const locked=(key)=>{const descriptions={attractions:"Explore attraction photos, visiting times, fees and directions.",safety:"Read destination-specific precautions and practical travel tips.",itinerary:"Open day-by-day plans, estimated daily budgets and alternative stops.",stays:"Compare curated accommodation suggestions, price ranges and amenities.",food:"Explore regional dishes, estimated prices and local places to try them.",transit:"See destination-specific transport guidance, directions and a fuel estimator.",budget:"Adjust travellers, trip duration and travel style to estimate your total spend."};return heading(guideTabs.find(x=>x[0]===key)[2],"Included with an active itinerary pass")+'<div class="dg-lock"><i class="bi bi-lock"></i><h3>Unlock the full travel guide</h3><p>'+esc(descriptions[key])+'</p><p>Also includes personalized itinerary generation and saved trip plans. Prices and availability are estimates, not bookings.</p>'+(!state.token&&!CFG.previewMode?'<button type="button" class="btn btn-outline-dark" data-guide-login>Sign in</button>':"")+'<button type="button" class="btn btn-brand" data-guide-plans>Compare itinerary passes</button><button type="button" class="btn btn-outline-dark" data-guide-single>Unlock '+esc(name)+' for ₹99 · 24 hours</button></div>'};
 const pill=(v)=>'<span class="dg-chip">'+esc(v)+'</span>';
 const query=a=>[a.map_query||a.name,a.location_label,d.name,d.state,d.country].filter(Boolean).join(", ");
 const renderOverview=()=>heading("Discover "+name,"Your starting point for exploring the destination")+'<article class="dg-card"><h3><i class="bi bi-info-circle"></i> About '+esc(name)+'</h3><p>'+esc(g.description||d.description||d.overview||"No overview published yet.")+'</p></article><div class="dg-facts"><article class="dg-card"><small>Best time to visit</small><strong>'+esc(g.best_time_to_visit||d.best_seasons||"Not listed")+'</strong></article><article class="dg-card"><small>Suggested duration</small><strong>'+esc(g.duration||"Not listed")+'</strong></article></div>'+(highlights.length?'<div class="dg-card"><h3>Highlights</h3><div class="dg-chips">'+highlights.map(pill).join("")+'</div></div>':"")+'<div class="dg-card"><h3>Make this trip your own</h3><p>Overview and budget are free. Unlock attractions, detailed itineraries, stays, food and transport with a destination pass.</p><button class="btn btn-brand" type="button" data-dg-tab="itinerary">Explore itinerary options</button></div>';
 const renderAttractions=()=>{const categories=["All",...new Set(arr.map(a=>a.category).filter(Boolean))],filtered=arr.filter(a=>category==="All"||a.category===category);return heading("Top places ("+arr.length+")",paid?"Curated attractions, local timings and directions":"Unlock the full attraction guide with a pass")+'<div class="dg-chips dg-filter">'+categories.map(c=>'<button type="button" class="dg-chip'+(category===c?" selected":"")+'" data-dg-cat="'+esc(c)+'" aria-pressed="'+(category===c)+'">'+esc(c)+'</button>').join("")+'</div><div class="dg-grid">'+(filtered.length?filtered.map(a=>'<article class="dg-card dg-attraction">'+guidePhotoCard(a)+'<div class="dg-card-inner"><span class="dg-kicker">'+esc(a.category||"Attraction")+'</span><h3>'+esc(a.name)+'</h3><p class="dg-muted"><i class="bi bi-geo-alt"></i> '+esc(a.location_label||name)+'</p><p>'+esc(a.description||"")+'</p>'+(paid?'<div class="dg-chips">'+[a.visit_duration,a.entry_fee,a.opening_hours,a.best_time].filter(Boolean).map(pill).join("")+'</div>':"")+'<div class="dg-actions">'+(resolveDestinationCoords(a)?maps(resolveDestinationCoords(a)):search(query(a),"Find on Google Maps"))+(!paid?'<button type="button" class="dg-link" data-dg-tab="itinerary">Plan visit</button>':"")+'</div>'+(paid?guideList(a.image_gallery).slice(0,12).map(p=>guidePhotoCard({...p,name:a.name})).join(""):"")+'</div></article>').join(""):empty("No attractions in this category."))+'</div>'};
 const renderItinerary=()=>heading("Your day-by-day itinerary","Curated sample plans · timings and costs are estimates")+(days.length?'<div class="dg-chips dg-filter">'+days.map((day,i)=>'<button type="button" data-dg-day="'+i+'" aria-pressed="'+(dayIndex===i)+'" class="dg-chip'+(dayIndex===i?" selected":"")+'">Day '+esc(day.day_number||i+1)+' · '+esc(day.theme||day.title||"Explore")+'</button>').join("")+'</div>'+(()=>{const day=days[dayIndex]||days[0];return '<div class="dg-card dg-day-title"><div><span class="dg-kicker">DAY '+esc(day.day_number||dayIndex+1)+'</span><h3>'+esc(day.title||"Explore")+'</h3><p>'+esc(day.theme||"")+'</p></div>'+(Number(day.estimated_budget_inr)>0?'<strong>'+money(day.estimated_budget_inr)+' est.</strong>':"")+'</div><div class="dg-timeline">'+guideList(day.stops).map(stop=>'<article class="dg-card dg-stop"><span class="dg-stop-icon"><i class="bi bi-geo-alt"></i></span><div class="dg-stop-top"><strong>'+esc(stop.time||"Flexible")+'</strong><span class="dg-chip">'+esc(stop.category||"Stop")+'</span></div><h3>'+esc(stop.title)+'</h3><p>'+esc(stop.description||"")+'</p><small>'+esc(stop.duration||"")+'</small>'+(stop.travel_tip&&!/^isMeal\s*=/.test(stop.travel_tip)?'<p class="dg-tip"><i class="bi bi-lightbulb"></i> '+esc(stop.travel_tip)+'</p>':"")+'</article>').join("")+'</div>'+(guideList(day.alternative_options).length?'<div class="dg-card"><h3>Alternative stops</h3><ul>'+day.alternative_options.map(a=>'<li>'+esc(a)+'</li>').join("")+'</ul></div>':"")})():empty("No day-by-day plan has been published for this destination yet."))+'<button type="button" class="btn btn-brand" data-guide-ai>Customize with AI</button>';
 const renderStays=()=>heading("Where to stay in "+name,"Curated suggestions · confirm availability and prices directly")+(stays.length?'<div class="dg-grid">'+stays.map(s=>'<article class="dg-card">'+guidePhotoCard(s)+'<div class="dg-stop-top"><span class="dg-kicker">'+esc(s.category||"Stay")+'</span><strong>'+esc(s.price_range||"Price not listed")+'</strong></div><h3>'+esc(s.name)+'</h3><p class="dg-muted"><i class="bi bi-geo-alt"></i> '+esc(s.location||name)+'</p><div class="dg-chips">'+guideList(s.amenities).map(pill).join("")+'</div><div class="dg-actions">'+search([s.name,s.location,name,d.state].filter(Boolean).join(", "),"Find this stay")+'</div></article>').join("")+'</div>':empty("No curated stays have been published."))+'<a class="btn btn-outline-dark" href="/hotels/?'+new URLSearchParams({q:name,destination_id:d.id})+'">Browse hotels in '+esc(name)+'</a>';
 const renderFood=()=>heading("Local cuisine to try","Regional suggestions · indicative prices")+(foods.length?'<div class="dg-grid">'+foods.map(f=>'<article class="dg-card">'+guidePhotoCard(f)+'<div class="dg-stop-top"><span class="dg-kicker">'+(f.is_veg===true?"Vegetarian":f.is_veg===false?"Non-vegetarian":"Local cuisine")+'</span><strong>'+esc(f.estimated_price||"")+'</strong></div><h3>'+esc(f.name)+'</h3><p>'+esc(f.description||"")+'</p>'+(f.recommended_places?'<p class="dg-tip">Try: '+esc(f.recommended_places)+'</p>':"")+'</article>').join("")+'</div>':empty("No local cuisine recommendations have been published."));
 const renderTransit=()=>heading("How to reach "+name,"Transport guidance and route planning")+'<div class="dg-grid">'+Object.entries(g.transport_guide||{}).map(([k,v])=>'<article class="dg-card"><h3><i class="bi bi-signpost"></i> '+esc(k.replaceAll("_"," ").replace(/^./,x=>x.toUpperCase()))+'</h3><p>'+esc(v)+'</p></article>').join("")+'</div><article class="dg-card dg-route"><h3>Plan your journey</h3><label for="dgOrigin">Starting city or address</label><div class="dg-actions"><input id="dgOrigin" class="form-control" placeholder="Enter starting point"><button type="button" class="btn btn-outline-dark" data-dg-gps><i class="bi bi-crosshair"></i> GPS</button></div><label for="dgMode">Travel mode</label><select id="dgMode" class="form-select"><option value="driving">Car / road</option><option value="two-wheeler">Motorbike</option><option value="transit">Public transport</option><option value="walking">Walking</option></select><p data-dg-route-status role="status" class="dg-muted"></p><button class="btn btn-brand" type="button" data-dg-route>Open route in Google Maps</button><details class="dg-fuel"><summary>Estimate fuel cost</summary><div class="dg-facts"><label>Actual route distance (km)<input type="number" min="0" class="form-control" data-dg-fuel="km" placeholder="From Maps"></label><label>Mileage (km/L)<input type="number" min="1" class="form-control" data-dg-fuel="mileage" value="18"></label><label>Fuel price (₹/L)<input type="number" min="1" class="form-control" data-dg-fuel="price" placeholder="Local price"></label></div><p data-dg-fuel-result role="status">Enter actual distance and fuel price.</p></details><p class="dg-muted">Live route, travel time and service availability are provided by Google Maps where available. Fuel is an estimate per vehicle; tolls and parking are excluded.</p></article>';
 const renderSafety=()=>heading("Travel safely","Local precautions and practical advice")+'<div class="dg-card"><h3>Safety essentials</h3>'+(guideList(g.safety_tips).length?'<ul>'+g.safety_tips.map(x=>'<li>'+esc(x)+'</li>').join("")+'</ul>':empty("No destination-specific safety guidance has been published."))+'</div>'+(paid&&guideList(g.travel_tips).length?'<div class="dg-card"><h3>Local travel tips</h3><ul>'+g.travel_tips.map(x=>'<li>'+esc(x)+'</li>').join("")+'</ul></div>':"");
 const renderBudget=()=>heading("Dynamic budget planner","Estimate your spend for the group · not a live quote")+'<article class="dg-card"><div class="dg-counter"><label for="dgPeople">Travellers</label><div><button type="button" data-dg-step="people:-1" aria-label="Fewer travellers">−</button><input id="dgPeople" type="number" min="1" max="20" value="'+people+'"><button type="button" data-dg-step="people:1" aria-label="More travellers">+</button></div></div><div class="dg-counter"><label for="dgDays">Trip duration (days)</label><div><button type="button" data-dg-step="days:-1" aria-label="Fewer days">−</button><input id="dgDays" type="number" min="1" max="30" value="'+nights+'"><button type="button" data-dg-step="days:1" aria-label="More days">+</button></div></div><h3>Travel style</h3><div class="dg-chips">'+Object.keys(factors).map(k=>'<button type="button" class="dg-chip'+(k===style?" selected":"")+'" data-dg-style="'+k+'" aria-pressed="'+(k===style)+'">'+k[0].toUpperCase()+k.slice(1)+'</button>').join("")+'</div><div class="dg-budget-total"><small>Estimated trip total</small><strong data-dg-total>'+ (base?money(total()):"Not available")+'</strong><span data-dg-per-person>'+(base?money(Math.round(total()/people))+" per person":"No published daily budget")+'</span></div><div data-dg-breakdown></div><p class="dg-muted">Calculated from the catalogue daily per-person budget ('+(base?money(base):"not listed")+'), scaled by travellers, days and style. The 40/25/20/15 split is illustrative; actual costs vary.</p></article><button type="button" class="btn btn-brand" '+(paid?'data-guide-ai':'data-guide-plans')+'>Build a personalized itinerary</button>';
 const renderers={overview:renderOverview,attractions:renderAttractions,itinerary:renderItinerary,stays:renderStays,food:renderFood,transit:renderTransit,safety:renderSafety,budget:renderBudget};
 host.innerHTML='<div class="dg-shell"><div class="dg-hero">'+guidePhotoCard(d,true)+'<div class="dg-hero-content"><span class="dg-kicker">'+esc([d.state,d.country].filter(Boolean).join(" · "))+'</span><h1>'+esc(name)+'</h1><p>'+esc(g.tagline||d.overview||"Explore your next journey")+'</p><div class="dg-chips">'+highlights.slice(0,5).map(pill).join("")+'</div><span class="dg-access">'+(paid?"<i class=\"bi bi-unlock\"></i> Full guide unlocked":"<i class=\"bi bi-compass\"></i> Free discovery preview")+'</span></div></div><nav class="dg-tabs" aria-label="Destination guide sections">'+guideTabs.map(([key,icon,label])=>'<button type="button" class="dg-tab" data-dg-tab="'+key+'" aria-pressed="false"><i class="bi '+icon+'"></i> '+label+(!paid&&!guideFreeTabs.has(key)?' <i class="bi bi-lock-fill dg-mini-lock"></i>':"")+'</button>').join("")+'</nav><div class="dg-panel" data-dg-panel></div><footer class="dg-footer"><div><small>'+(paid?"Estimated trip":"Destination guide")+'</small><strong data-dg-footer-total>'+(paid&&base?money(total()):"Explore "+esc(name))+'</strong><span data-dg-footer-meta>'+(paid?people+" travellers · "+nights+" days":"Free preview")+'</span></div><div class="dg-footer-actions">'+(resolveDestinationCoords(d)?maps(resolveDestinationCoords(d),"Map"):search([name,d.state,d.country].filter(Boolean).join(", "),"Map"))+'<button class="btn btn-outline-dark" type="button" data-guide-trips>Packages</button><button class="btn btn-brand" type="button" '+(paid?"data-guide-ai":"data-guide-plans")+'>'+(paid?"Plan with AI":"Unlock pass")+'</button></div></footer></div>';
 const panel=host.querySelector("[data-dg-panel]");
 function updateBudget(){const t=total(),format=base?money(t):"Not available";host.querySelector("[data-dg-footer-total]").textContent=base?format:"Explore "+name;host.querySelector("[data-dg-footer-meta]").textContent=people+" travellers · "+nights+" days"+(paid?"":" · Free estimate");const el=panel.querySelector("[data-dg-total]");if(!el)return;el.textContent=format;panel.querySelector("[data-dg-per-person]").textContent=base?money(Math.round(t/people))+" per person":"No published daily budget";const parts=[["Stays & accommodation",40],["Transport",25],["Food & dining",20],["Activities & other",15]];let assigned=0;panel.querySelector("[data-dg-breakdown]").innerHTML=parts.map(([label,p],i)=>{const amount=i===3?t-assigned:Math.round(t*p/100);assigned+=amount;return '<div class="dg-cost-row"><span>'+label+' ('+p+'%)</span><strong>'+(base?money(amount):"—")+'</strong></div>'}).join("")}
 function show(key,scroll=false){tab=key;host.querySelectorAll(".dg-tab").forEach(b=>{const active=b.dataset.dgTab===key;b.classList.toggle("selected",active);b.setAttribute("aria-pressed",String(active));if(active&&scroll)b.scrollIntoView({block:"nearest",inline:"nearest"})});panel.innerHTML=!paid&&!guideFreeTabs.has(key)?locked(key):renderers[key]();updateBudget();if(scroll){const tabs=host.querySelector(".dg-tabs");host.scrollTop=tabs.offsetTop;}}
 host.oninput=e=>{if(e.target.matches("#dgPeople,#dgDays")){const max=e.target.id==="dgPeople"?20:30;const val=Number(e.target.value);if(!Number.isInteger(val)||val<1||val>max)return;if(e.target.id==="dgPeople")people=val;else nights=val;updateBudget()}if(e.target.matches("[data-dg-fuel]")){const num=k=>Number(panel.querySelector('[data-dg-fuel="'+k+'"]').value);const km=num("km"),m=num("mileage"),p=num("price");panel.querySelector("[data-dg-fuel-result]").textContent=km>0&&m>0&&p>0?"Estimated fuel: "+money(Math.round(km/m*p)):"Enter actual distance, mileage and fuel price."}};
 host.onclick=e=>{const t=e.target.closest("button");if(!t)return;
  if(t.dataset.dgTab){show(t.dataset.dgTab,true);return}
  if(t.hasAttribute("data-guide-single")){state.passDestination={id:d.id,name};modal("destinationGuideModal").hide();if(!state.token){state.pendingGuide={id:d.id,name};authOpen();return}startMembershipCheckout("plan_daily");return}
  if(t.hasAttribute("data-guide-plans")){state.passDestination={id:d.id,name};modal("destinationGuideModal").hide();document.querySelector("#itinerary-plans")?.scrollIntoView({block:"start"});return}
  if(t.hasAttribute("data-guide-login")){state.pendingGuide={id:d.id,name};modal("destinationGuideModal").hide();authOpen();return}
  if(t.hasAttribute("data-guide-trips")){modal("destinationGuideModal").hide();$("#destinationSearch").value=name;loadPackages();document.querySelector("#trips")?.scrollIntoView({block:"start"});return}
  if(t.hasAttribute("data-guide-ai")&&paid){modal("destinationGuideModal").hide();if($("#riAiDetailedPlanner"))$("#riAiDetailedPlanner").open=true;$("#aiDestination").value=name;$("#aiTravelers").value=people;const opts=[...$("#aiDays").options];if(opts.some(o=>Number(o.value)===nights))$("#aiDays").value=nights;if(base)$("#aiBudget").value=Math.max(500,Math.min(500000,Math.round(total()/people)));document.querySelector("#ai-planner")?.scrollIntoView({block:"start"});return}
  if(t.dataset.dgCat){category=t.dataset.dgCat;show("attractions");return}
  if(!paid&&tab!=="budget")return;
  if(t.dataset.dgDay!==undefined){dayIndex=Number(t.dataset.dgDay);show("itinerary");return}
  if(t.dataset.dgStyle){style=t.dataset.dgStyle;show("budget");return}
  if(t.dataset.dgStep){const [field,delta]=t.dataset.dgStep.split(":");if(field==="people")people=Math.max(1,Math.min(20,people+Number(delta)));else nights=Math.max(1,Math.min(30,nights+Number(delta)));show("budget");return}
  if(t.hasAttribute("data-dg-route")){const origin=panel.querySelector("#dgOrigin").value.trim(),mode=panel.querySelector("#dgMode").value;const u=new URL(guideMapLink(resolveDestinationCoords(d)||[name,d.state,d.country].filter(Boolean).join(", "),mode));if(origin)u.searchParams.set("origin",origin);window.open(u.href,"_blank","noopener,noreferrer");return}
  if(t.hasAttribute("data-dg-gps")){const out=panel.querySelector("[data-dg-route-status]"),input=panel.querySelector("#dgOrigin");if(!navigator.geolocation){out.textContent="Location unavailable. Enter your starting point.";return}out.textContent="Requesting location…";navigator.geolocation.getCurrentPosition(p=>{if(!input.isConnected)return;input.value=p.coords.latitude+","+p.coords.longitude;out.textContent="Current location selected.";},()=>{if(out.isConnected)out.textContent="Location unavailable. Enter a starting point instead.";},{timeout:10000,maximumAge:60000})}
 };
 show("overview");
}
async function openPaidDestinationGuide(id,name){
 if(CFG.previewMode&&!new URL(location.href).searchParams.has("guide")){
 const host=$("#destinationGuideContent"),title=$("#destinationGuideTitle"),seq=++guideOpenSequence;
 const summary=[...currentGuideRows,...guideIndex].find(x=>String(x.id)===String(id))||{};
 title.textContent=name+" · Travel guide";
 host.oninput=null;host.onclick=null;
 host.innerHTML='<div class="dg-loading" role="status"><span class="spinner-border text-warning"></span><p>Preparing your destination guide…</p></div>';
 modal("destinationGuideModal").show();
 try{
  let result,paid=false;
  if(!CFG.previewMode&&state.token){
   try{result=await api("/destinations/guides/"+encodeURIComponent(id),{customerSession:true,timeoutMs:9000,cache:"no-store"});paid=true}
   catch(e){if(![401,403,402].includes(e.status))throw e}
  }
  if(!result)result=await api("/destinations/guides/public/"+encodeURIComponent(id),{auth:false,cache:"no-store"});
  if(seq!==guideOpenSequence)return;
  renderDestinationExperience(host,{...summary,...result.destination,id,name:result.destination?.name||name},result.guide||{},paid);
 }catch(e){if(seq===guideOpenSequence){host.innerHTML='<div class="dg-loading"><p>Unable to load the destination guide.</p><button class="btn btn-outline-dark" data-guide-retry>Retry guide</button></div>';host.onclick=e=>{if(e.target.closest("[data-guide-retry]"))openPaidDestinationGuide(id,name)}}}
 return;}
 const url=new URL(location.href);
 if(url.searchParams.get("guide")!==String(id)){
  location.assign("/?guide="+encodeURIComponent(id));return;
 }
 const seq=++guideOpenSequence;
 let page=$("#journeyPage");
 if(!page){
  document.body.classList.add("reading-guide");
  page=document.createElement("article");page.id="journeyPage";document.body.prepend(page);
 }
 const top='<header class="g-top"><a href="/" class="g-brand"><i class="bi bi-compass-fill"></i> Roaming<span>IQ</span></a><a href="/#explore">Explore India</a><button data-share><i class="bi bi-share"></i> Share</button></header>';
 page.innerHTML=top+'<section class="g-card g-loading" role="status">Opening your destination guide…</section>';
 page.onclick=async e=>{
  if(e.target.closest("[data-share]")){
   try{if(navigator.share)await navigator.share({url:location.href,title:document.title});else{await navigator.clipboard.writeText(location.href);toast("Guide link copied")}}
   catch(error){if(error.name!=="AbortError")window.prompt("Copy this guide link",location.href)}
  }
  if(e.target.closest("[data-retry-guide]"))openPaidDestinationGuide(id,name);
  if(e.target.closest("[data-sign-guide]")){state.pendingGuide={id,name};authOpen()}
  if(e.target.closest("[data-buy-guide]")){const target=e.target.closest("[data-buy-guide]");location.assign(target.dataset.passUrl)}
 };
 try{
  const base="/destinations/guides/",key=encodeURIComponent(id);
  let result,paid=false;
  if(state.token&&!CFG.previewMode){
   try{result=await api(base+key,{customerSession:true,cache:"no-store"});paid=true}
   catch(err){if(![401,402,403].includes(err.status))throw err}
  }
  if(!result)result=await api(base+"public/"+key,{auth:false,cache:"no-store"});
  if(seq!==guideOpenSequence)return;
  const d=result.destination,g=result.guide||{},list=x=>Array.isArray(x)?x:[],str=x=>typeof x==="string"?x.trim():"";
  const text=x=>esc(str(x)),para=x=>str(x)?'<p>'+text(x)+'</p>':"";
  const tags=items=>'<div class="g-tags">'+[...new Set(items.filter(str))].map(x=>'<span>'+text(x)+'</span>').join("")+'</div>';
  const row=(k,v)=>str(v)?'<div class="g-line"><strong>'+esc(k)+'</strong><span>'+text(v)+'</span></div>':"";
  const block=(title,html)=>html?'<section class="g-card"><h2>'+esc(title)+'</h2>'+html+'</section>':"";
  const external=(href,label)=>'<a class="g-link" href="'+esc(href)+'" target="_blank" rel="noopener noreferrer">'+esc(label)+' <i class="bi bi-arrow-up-right"></i></a>';
  const maps=a=>resolveDestinationCoords(a)?external(guideMapLink(resolveDestinationCoords(a),"driving"),"Directions"):a.map_query?'<a class="g-link" href="https://www.google.com/maps/search/?api=1&query='+encodeURIComponent(String(a.map_query))+'" target="_blank" rel="noopener noreferrer">Find on Google Maps ↗</a>':"";
  const safe=x=>/^https:\/\//i.test(str(x))&&!/unsplash|placeholder|picsum/i.test(x);
  function photo(x,hero=false){
   const src=x.cover_image_url||x.image_url;if(!safe(src)||x.image_rights==="AI_GENERATED"||src.includes("/ai-illustrations/"))return "";if(x.image_rights==="AI_GENERATED"||src.includes("/ai-illustrations/"))return guidePhotoCard(x,hero);
   const credit=str(x.image_attribution||x.license_attribution).split(" | Cover: ").pop();
   const links=credit.match(/https:\/\/[^\s;]+/g)||[];
   const source=x.image_source_url||links.find(x=>x.includes("commons.wikimedia.org"))||src;
   const licence=x.image_license_url||links.find(x=>x.includes("creativecommons.org"));
   return '<figure><img '+(hero?'fetchpriority="high"':'loading="lazy"')+' decoding="async" src="'+esc(src)+'" alt="'+text(x.name||x.title||d.name)+'" onerror="this.closest(\'figure\').hidden=true"><figcaption>'+text(x.image_caption)+' '+text(credit.replace(/https:\/\/\S+/g,"").replace(/[; |]+$/,"").replace(/_/g," "))+' '+(safe(source)?external(source,"Source"):"")+' '+(safe(licence)?external(licence,"Licence"):"")+'</figcaption></figure>';
  }
  const places=paid?list(g.rich_attractions):[],days=paid?list(g.day_itinerary):[],stays=list(g.stay_recommendations),food=list(g.local_food_guide);
  const where=[d.name,d.state,d.country].filter(Boolean).join(", "),pin=resolveDestinationCoords(d);
  const mapUrl="https://www.google.com/maps/search/?api=1&query="+encodeURIComponent(pin||where);
  const ai="/?destination="+encodeURIComponent(d.name)+"#ai-planner";
  const tabs=["Overview","Attractions","Itinerary","Stays","Food","Transport","Safety","Budget"];
  const icons=["compass","camera","calendar3","buildings","cup-hot","signpost-split","shield-check","wallet2"];
  const suggested=Number.parseInt(g.duration)||days.length||1,rate=Number(d.avg_cost_per_day_inr||d.budget_per_day_inr)||0;
  const highlights=[...list(g.highlights),...list(d.highlights),...list(d.tags)];
  const season=g.best_time_to_visit||d.best_seasons||d.best_season;
  const passUrl="/?pass_destination="+encodeURIComponent(d.id||id)+"&pass_name="+encodeURIComponent(d.name)+"#itinerary-plans";
  const locked=(title,reason,preview=false)=>'<section class="g-card '+(preview?"g-upgrade":"g-lock")+'"><span class="g-kicker"><i class="bi bi-lock"></i> Itinerary pass</span><h2>'+esc(title)+'</h2><p>'+esc(reason)+'</p><div class="g-pass-benefits"><span>Full attraction details</span><span>Day-by-day plans</span><span>Stay & transport advice</span><span>Personalized AI planning</span></div><div class="g-lock-actions"><button type="button" class="g-cta" data-buy-guide data-pass-url="'+esc(passUrl)+'">Unlock '+text(d.name)+'</button><a href="'+esc(passUrl)+'">Compare passes</a>'+(!state.token&&!CFG.previewMode?'<button data-sign-guide>Already have a pass? Sign in</button>':'')+'</div><small>Overview and budget are free. Travel and accommodation are not included.</small></section>';
  const intro=block("About "+d.name,para([g.description,d.description,d.overview].find(v=>str(v)&&str(v)!==str(g.tagline||d.overview)))+para(d.history_culture)+tags(highlights)+row("Best time",season)+row("Suggested stay",g.duration)+row("Weather",d.weather_notes)+row("Daily estimate",rate?money(rate)+" per person":"")+row("Last reviewed",g.last_verified_date||d.verified_date));
  const tips=[...new Set([...list(g.safety_tips),...list(d.safety_tips),...list(g.travel_tips),...list(d.local_experiences)])].map(para).join("");
  const gallery=list(d.gallery).map(x=>photo(typeof x==="string"?{image_url:x}:x)).join("");
  function attraction(a,i){
   const pics=[a,...list(a.image_gallery)].map(x=>photo(x)).join("");
   return '<section class="g-card g-place" data-category="'+esc(str(a.category))+'">'+(pics?'<div class="g-gallery">'+pics+'</div>':"")+'<span class="g-kicker">'+text(a.category||d.category)+'</span><h2>'+text(a.name)+'</h2>'+para(a.location_label)+(paid?para(a.description)+row("Hours",a.opening_hours)+row("Entry",a.entry_fee)+row("Visit length",a.visit_duration)+row("Best time",a.best_time):"")+maps(a)+' <button data-pin="'+i+'">Save on device</button></section>';
  }
  const attractionGrid='<div class="g-grid">'+places.slice(0,paid?places.length:2).map(attraction).join("")+'</div>';
  const categories=[...new Set(places.map(a=>str(a.category)).filter(Boolean))];
  const attractionFilter=categories.length?'<div class="g-filter" role="group" aria-label="Filter attractions">'+["All",...categories].map((c,i)=>'<button type="button" data-place-category="'+esc(c)+'" aria-pressed="'+(i===0)+'">'+esc(c)+'</button>').join("")+'</div>':"";
  const itinerary=days.length?'<div class="g-days">'+days.map((day,i)=>'<button data-day="'+i+'" aria-pressed="'+(i===0)+'">Day '+esc(day.day_number||i+1)+'</button>').join("")+'</div>'+days.map((day,i)=>'<section class="g-card" data-schedule '+(i?"hidden":"")+'><span class="g-kicker">'+text(day.theme)+'</span><h2>'+text(day.title)+'</h2>'+row("Day estimate",day.estimated_budget_inr?money(day.estimated_budget_inr):"")+list(day.stops).map(stop=>'<div class="g-stop"><b>'+text(stop.time)+'</b><div><small>'+text(stop.category)+(stop.is_meal?" · Meal":"")+' '+text(stop.duration)+'</small><h3>'+text(stop.title)+'</h3>'+para(stop.description)+para(stop.travel_tip)+photo(stop)+'</div></div>').join("")+list(day.alternative_options).map(para).join("")+'</section>').join(""):block("Build your itinerary",para("No day-by-day schedule is published for this guide yet."));
  const hotels='<a data-hotel-discovery-link class="g-cta '+(state.branding?.website_hotel_discovery_enabled===true?'':'d-none')+'" href="/hotels/?q='+encodeURIComponent(d.name)+'&destination_id='+encodeURIComponent(d.id)+'">Find hotels in '+text(d.name)+'</a>';
  const stayCards=stays.map(a=>block(a.name,para([a.category,a.location].filter(Boolean).join(" · "))+row("Indicative rate",a.price_range)+tags(list(a.amenities).filter(x=>JSON.stringify(a.amenities)!==JSON.stringify(["WiFi","AC","Sea View","Home Cooked Meals"])))+maps({map_query:a.map_query||[a.name,a.location,d.name].filter(Boolean).join(", ")})+(safe(a.website)?external(a.website,"Property website"):""))).join("");
  const foodCards=food.map(a=>block(a.name,para(a.description)+tags([a.is_veg?"Vegetarian":"",a.is_specialty?"Local speciality":""])+row("Try at",a.recommended_places)+row("Indicative price",a.estimated_price))).join("");
  const transport=g.transport_guide||{};
  const travel=Object.entries({by_road:"Road",by_bus:"Bus",by_train:"Rail",by_air:"Air",by_ferry:"Ferry",local_getting_around:"Local transport"}).map(([k,label])=>row(label,transport[k])).join("");
  const costs=["Stay per room per night","Return transport per person","Food per person per day","Activities per person","Other group costs"];
  const field=(label,key,value,min,max)=>'<label>'+esc(label)+'<input type="number" inputmode="numeric" min="'+min+'" max="'+max+'" value="'+value+'" data-amount="'+key+'" placeholder="Enter ₹"></label>';
  const budget=block("Your trip budget",'<p>Free planning estimate for your group. The published daily budget is a starting point, not a booking price.</p><div class="g-fields">'+field("Days","days",suggested,1,365)+field("Travellers","people",2,1,100)+field("Rooms","rooms",1,1,100)+'<label>Travel style<select data-budget-style><option value="0.7">Budget (70% of guide estimate)</option><option value="1" selected>Moderate (guide estimate)</option><option value="1.8">Luxury (180% of guide estimate)</option></select></label></div><div class="g-budget-summary" data-guide-total aria-live="polite"></div><details class="g-cost-details"><summary>Customize each expense</summary><p>Enter your own amounts in ₹. Blank costs are excluded. One night fewer than travel days is assumed.</p><div class="g-fields">'+costs.map((x,i)=>field(x,i,"",0,10000000)).join("")+'</div><div data-total role="status"></div></details>');
  const panels=[
   intro+(paid&&gallery?'<div class="g-gallery">'+gallery+'</div>':"")+(!paid?locked("Plan beyond the highlights","Unlock attractions, daily routes, local food, stays and transport. Overview and budget are free.",true):""),
   paid?(attractionFilter+attractionGrid+(!places.length?block("Places to explore",tags(list(d.top_attractions))+"<p>No detailed attraction profiles published.</p>"):"")):locked("Explore the full guide","Unlock attraction photos, visiting hours, costs and directions."),
   paid?itinerary+'<a class="g-cta" href="'+ai+'">Personalize with AI</a>':locked("Turn places into a day plan","Unlock available day-by-day stops, meal breaks and route alternatives."),
   paid?hotels+block("Where to stay",para("Confirm prices and availability directly. Hotel Finder is discovery only.")+tags(list(d.popular_stay_areas)))+'<div class="g-grid">'+(stayCards||para("No curated stays published yet."))+'</div>':locked("Choose your base","Compare curated areas, amenities and indicative nightly prices where published."),
   paid?'<div class="g-grid">'+(foodCards||block("Local food",tags(list(d.famous_foods))+para("No detailed food recommendations published.")))+'</div>':locked("Eat like a local","Find regional specialities and published recommendations for where to try them."),
   paid?block("Getting there",travel+para(d.transport_access))+block("Route planner",guideRouteLinks(d,d.name)):locked("Local transport advice","Unlock destination-specific travel options and connections."),
   paid?block("Travel notes",tips||para("No detailed travel tips published.")):locked("Travel safely","Unlock destination-specific travel advice."),
   budget
  ];
  shareMeta(d.name+" travel guide · RoamingIQ","guide",d);
  page.innerHTML=top+'<div class="g-wrap"><section class="g-hero"><div><span class="g-kicker">'+text([d.state,d.country].filter(Boolean).join(" · "))+'</span><h1>'+text(d.name)+'</h1>'+para(g.tagline||d.overview)+tags([d.category,g.duration,paid?"Pass access":"Free preview"])+'</div>'+photo(d,true)+'</section><nav class="g-tabs" aria-label="Guide sections">'+tabs.map((x,i)=>'<a href="#'+x.toLowerCase()+'"><i class="bi bi-'+icons[i]+'" aria-hidden="true"></i>'+x+(!paid&&!["Overview","Budget"].includes(x)?' <i class="bi bi-lock-fill g-tab-lock" aria-label="Pass required"></i>':"")+'</a>').join("")+'</nav>'+panels.map((body,i)=>'<div class="g-panel" data-section="'+tabs[i].toLowerCase()+'" hidden>'+body+'</div>').join("")+'</div><nav class="g-dock" aria-label="Plan this trip"><a href="#budget" data-summary></a>'+(paid?external(mapUrl,"Map"):'<a href="#attractions">Attractions</a>')+'<a href="/#trips">Packages</a>'+(paid?'<a class="g-cta" href="'+ai+'">Plan with AI</a>':'<a class="g-cta" href="'+esc(passUrl)+'">Unlock pass</a>')+'</nav>';
  const amount=k=>Number(page.querySelector('[data-amount="'+k+'"]')?.value||1);
  function update(){
   const n=amount("people"),t=amount("days"),style=Number(page.querySelector("[data-budget-style]")?.value||1),ref=Math.round(rate*t*n*style);
   const summary=page.querySelector("[data-summary]"),total=page.querySelector("[data-total]");
   summary.textContent=rate?money(ref)+" est.":"Budget";
   if(!total)return;
   const estimate=page.querySelector("[data-guide-total]");
   estimate.innerHTML=rate?'<small>Estimated group budget</small><strong>'+money(ref)+'</strong><span>'+money(Math.round(ref/n))+' per traveller · '+t+' day(s)</span>':"<span>No published daily estimate. Enter your own expenses below.</span>";
   if(page.querySelector("input[data-amount]:invalid,[data-amount=days]:placeholder-shown,[data-amount=rooms]:placeholder-shown,[data-amount=people]:placeholder-shown")){total.textContent="Check the amounts and traveller counts.";estimate.textContent="Check your traveller and day counts.";summary.textContent="Budget";return}
   const values=costs.map((_,i)=>page.querySelector('[data-amount="'+i+'"]').value);
   const sums=values.map((v,i)=>Number(v)*[(t-1)*amount("rooms"),n,t*n,n,1][i]),sum=sums.reduce((a,b)=>a+b,0);
   total.innerHTML=(rate?row("Guide estimate",money(ref)):"")+sums.map((v,i)=>row(costs[i].split(" per ")[0],values[i]?money(v):"Excluded")).join("")+row("Your subtotal",money(sum))+row("Per traveller",money(Math.round(sum/n)));
   if(values.some(Boolean))summary.textContent=money(sum)+" subtotal";
  }
  update();page.oninput=update;
  function select(){
   const tab=tabs.find(x=>"#"+x.toLowerCase()===location.hash)||tabs[0];
   for(const el of page.querySelectorAll("[data-section]"))el.hidden=el.dataset.section!==tab.toLowerCase();
   for(const a of page.querySelectorAll(".g-tabs a"))a.setAttribute("aria-current",String(a.getAttribute("href")==="#"+tab.toLowerCase()));
  }
  select();window.onhashchange=()=>{select();window.scrollTo(0,Math.max(0,page.querySelector(".g-tabs").getBoundingClientRect().top+scrollY-8))};
  page.querySelector(".g-filter")?.addEventListener("click",e=>{
   const b=e.target.closest("[data-place-category]");if(!b)return;
   page.querySelectorAll("[data-place-category]").forEach(x=>x.setAttribute("aria-pressed",String(x===b)));
   page.querySelectorAll(".g-place").forEach(x=>x.hidden=b.dataset.placeCategory!=="All"&&x.dataset.category!==b.dataset.placeCategory);
  });
  page.querySelector(".g-days")?.addEventListener("click",e=>{
   if(!e.target.matches("[data-day]"))return;
   page.querySelectorAll("[data-day]").forEach((b,i)=>b.setAttribute("aria-pressed",String(e.target===b)));
   page.querySelectorAll("[data-schedule]").forEach((el,i)=>el.hidden=i!==Number(e.target.dataset.day));
  });
  page.querySelectorAll("[data-pin]").forEach(b=>{
   const a=places[b.dataset.pin],key="ri:place:"+d.id+":"+(a.id||a.name);
   const refresh=()=>{try{b.textContent=localStorage.getItem(key)?"Saved ✓":"Save on device"}catch{b.disabled=true;b.textContent="Storage unavailable"}};
   refresh();b.onclick=()=>{try{if(localStorage.getItem(key))localStorage.removeItem(key);else localStorage.setItem(key,a.name);page.querySelectorAll('[data-pin="'+b.dataset.pin+'"]').forEach(x=>x.textContent=localStorage.getItem(key)?"Saved ✓":"Save on device")}catch{toast("Unable to save on this device","error")}};
  });
  bindGuideJourney(page);
 }catch(err){
  if(seq===guideOpenSequence)page.innerHTML=top+'<section class="g-card g-loading"><h2>Guide unavailable</h2><p>'+esc(err.message)+'</p><button data-retry-guide>Try again</button></section>';
 }
}
let guideIndex=[],guideSequence=0,guideRequest;
function matchesGuide(d,q){
 return [d.name,d.city,d.state,d.district,d.location_label,d.country].some(x=>String(x||"").toLowerCase().includes(q.toLowerCase()));
}
let pendingCitySearch=null;
function warmGuides(seasons=false){
 if(guideRequest)return guideRequest;
 const pageSize=100, pages=new Map();
 const read=async page=>{
  const response=await api("/destinations/catalog?page="+page+"&limit=100"+(seasons?"":"&view=web"),{auth:false});
  const rows=Array.isArray(response)?response:response.destinations||response.items;
  if(!Array.isArray(rows))throw new Error("Invalid catalogue");
  pages.set(page,rows);
  const ordered=[...pages.keys()].sort((a,b)=>a-b).flatMap(key=>pages.get(key));
  guideIndex=[...new Map(ordered.filter(d=>d.id).map(d=>[d.id,d])).values()];
  renderExploreDestinations(guideIndex);refreshPassSelector();
  pendingCitySearch?.();
  return Number(response.total||0);
 };
 const first=read(1),second=read(2).catch(()=>null);
 guideRequest=first.then(async total=>{
  if(total>pageSize&&await second===null)await read(2);
  for(let page=3;page<=Math.ceil(total/pageSize);page++)await read(page);
  return guideIndex;
 }).catch(()=>{guideRequest=null;return guideIndex});
 return guideRequest;
}
function searchExternalCityOverview(query){
 // A voluntary external lookup keeps the search term private until a link is selected.
 const term=encodeURIComponent(query);
 return '<aside class="p-3"><strong>Search OpenStreetMap and Wikipedia</strong><p>External results · Not a RoamingIQ-verified guide</p><a target="_blank" rel="noopener noreferrer" href="https://www.openstreetmap.org/search?query='+term+'">Look up location</a> · <a target="_blank" rel="noopener noreferrer" href="https://en.wikipedia.org/wiki/Special:Search?search='+term+'">Read city background</a></aside>';
}
async function findGuides(q){
 const query=q;
 const id=++guideSequence,host=$("#guideResults"),status=$("#guideStatus");
 const show=rows=>{
  if(id!==guideSequence)return;
  status.textContent="Places matching “"+q+"”";
  renderGuideResults([...rows].sort((a,b)=>Number(b.name?.toLowerCase()===q.toLowerCase())-Number(a.name?.toLowerCase()===q.toLowerCase())));
  if(!rows.length&&query.trim())host.insertAdjacentHTML("beforeend",searchExternalCityOverview(query));
 };
 host.replaceChildren();
 status.textContent="Searching for “"+q+"”…";
 const matching=()=>guideIndex.filter(d=>matchesGuide(d,q));
 const displayCity=()=>{
  const matches=matching();
  if(matches.length)show(matches);
  return matches.some(d=>d.name?.toLowerCase()===q.toLowerCase());
 };
 pendingCitySearch=displayCity;
 if(displayCity()){pendingCitySearch=null;return}
 const catalogue=warmGuides();
 await catalogue;
 if(id!==guideSequence)return;
 if(displayCity()){pendingCitySearch=null;return}
 try{
  // Only query detailed attraction text if the public city index has no exact match.
  const data=CFG.previewMode?null:await api("/destinations/places/search?q="+encodeURIComponent(q)+"&limit=60",{auth:false});
  if(id!==guideSequence)return;
  if(data?.results?.length){show(data.results);return}
  if(!guideIndex.length&&!data)throw new Error("No catalogue");
  show(matching());
 }catch{
  if(id!==guideSequence||displayCity())return;
  status.textContent="Couldn’t load guides for “"+q+"”";
  host.innerHTML='<div><button type="button" id="retryGuide" class="btn btn-brand">Try again</button></div>';
 }finally{if(id===guideSequence)pendingCitySearch=null}
}
let publishedTrips,tripCacheUntil=0;
async function publicTrips(q){
 if(Date.now()>=tripCacheUntil){
  tripCacheUntil=Date.now()+30000;
  publishedTrips=api("/packages?limit=60",{auth:false}).catch(error=>{tripCacheUntil=0;throw error});
 }
 const data=await publishedTrips;
 const rows=normalizePackageResponse(data);
 if((data.total??rows.length)>rows.length&&q.size>1)return api("/packages?"+q,{auth:false});
 const search=(q.get("search")||"").toLowerCase(),category=(q.get("category")||"").toLowerCase();
 return rows.filter(p=>(!search||[p.title,p.destination,p.description].some(x=>String(x||"").toLowerCase().includes(search)))&&
   (!category||category==="all"||String(p.category||"").toLowerCase().split(",").map(x=>x.trim()).includes(category))&&
   (!q.get("max_price")||Number(p.discounted_price_inr||p.price_inr)<=Number(q.get("max_price"))));
}
async function loadPackages(){
 const grid=$("#tripGrid");if(!grid)return;
 const requestId=++packageLoadSequence;
 const q=new URLSearchParams({limit:"60"}),dest=$("#destinationSearch")?.value.trim(),max=$("#budgetSearch")?.value,cat=$("#categoryFilter")?.value,date=$("#dateSearch")?.value;
 if(dest)q.set("search",dest);if(max)q.set("max_price",max);if(cat)q.set("category",cat);
 grid.setAttribute("aria-busy","true");grid.setAttribute("aria-live","polite");
 $("#tripEmpty")?.classList.add("d-none");
 grid.innerHTML='<div class="col-12 text-center py-5" role="status"><div class="spinner-border text-warning" aria-hidden="true"></div><p class="text-muted mt-3 mb-0">Finding your next journey…</p></div>';
 try{
  const response=await publicTrips(q);
  if(requestId!==packageLoadSequence)return;
  state.packages=normalizePackageResponse(response).filter(p=>!date||
   (p.booking_window?.status==="AVAILABLE"&&p.booking_window.available_slots>0&&p.booking_window.window_end_date>date)||
   availablePackageDepartures(p).some(d=>d.departure_date>=date));
  renderPackages();
 }catch(error){
  if(requestId!==packageLoadSequence)return;
  state.packages=[];
  const message=error?.message||"Please check your connection and try again.";
  grid.innerHTML='<div class="col-12"><div class="alert alert-warning d-flex flex-column flex-sm-row align-items-sm-center justify-content-between gap-3" role="alert"><span>We could not load trips. '+esc(message)+'</span><button type="button" class="btn btn-outline-dark btn-sm" id="retryPackages">Try again</button></div></div>';
  console.error("Public trip catalogue failed:",message);
 }finally{
  if(requestId===packageLoadSequence)grid.removeAttribute("aria-busy");
 }
}
function renderPackages(){
 const grid=$("#tripGrid");if(!grid)return;
 const groupOnly=$("#packageTypeFilter")?.value==="group",savedOnly=$("#packageTypeFilter")?.value==="saved",saved=savedPackageIds(),sort=$("#packageSortFilter")?.value||"recommended";
 const rows=state.packages.filter(p=>{const group=p.is_group_booking==null?Number(p.max_group_size||0)>1:!!p.is_group_booking;return (!state.hideGroup||!group)&&(!groupOnly||group)&&(!savedOnly||saved.has(String(p.id)))});
 const price=p=>{const n=Number(p.discounted_price_inr)>0?Number(p.discounted_price_inr):Number(p.price_inr);return Number.isFinite(n)&&n>0?n:Number.POSITIVE_INFINITY};
 const departure=p=>p.booking_window?.window_start_date||availablePackageDepartures(p)[0]?.departure_date||"9999-12-31";
 const duration=p=>Number(p.duration_days)||Number.POSITIVE_INFINITY;
 if(sort==="price-low")rows.sort((a,b)=>price(a)-price(b));
 else if(sort==="price-high")rows.sort((a,b)=>price(b)-price(a));
 else if(sort==="departure")rows.sort((a,b)=>departure(a).localeCompare(departure(b)));
 else if(sort==="duration")rows.sort((a,b)=>duration(a)-duration(b));
 grid.innerHTML=rows.map(packageCard).join("");
 $("#tripEmpty")?.classList.toggle("d-none",rows.length>0);
 const count=$("#packageResultCount");if(count)count.textContent=rows.length+" "+(rows.length===1?"journey":"journeys")+" shown";
 const summary=[];
 const destination=$("#destinationSearch")?.value.trim();if(destination)summary.push("Destination: "+destination);
 const budget=$("#budgetSearch")?.value;if(budget)summary.push("Up to "+money(Number(budget)));
 const date=$("#dateSearch")?.value;if(date)summary.push("From "+date);
 if(groupOnly)summary.push("Group packages");if(savedOnly)summary.push("Saved on this device");
 const category=$("#categoryFilter")?.value;if(category)summary.push(category);
 $("#packageFilterSummary").textContent=summary.join(" · ");
}

function modal(id){
 const el=$("#"+id);
 // Keep editor dialogs out of the full-screen portal's clipped grid and stacking context.
 if(el&&["packageEditModal","activityEditModal","packageDepartureModal"].includes(id)){
  el.classList.add("admin-editor");
  if(el.parentElement!==document.body)document.body.append(el);
 }
 if(globalThis.bootstrap?.Modal)return bootstrap.Modal.getOrCreateInstance(el);
 // Keep the admin/operator portals usable if the Bootstrap bundle CDN is blocked.
 return {
  show(){
   el.classList.add("show");
   el.style.cssText="position:fixed;inset:0;z-index:1055;display:block;overflow:auto;background:rgba(15,23,42,.58)";
   el.removeAttribute("aria-hidden");
   el.setAttribute("aria-modal","true");
   document.body.classList.add("modal-open");
  },
  hide(){
   el.classList.remove("show");
   el.style.display="none";
   el.removeAttribute("aria-modal");
   el.setAttribute("aria-hidden","true");
   document.body.classList.remove("modal-open");
  }
 };
}
function authOpen(mode="login"){state.authMode=mode;$$("[data-auth-tab]").forEach(b=>b.classList.toggle("active",b.dataset.authTab===mode));$("#nameField").classList.toggle("d-none",mode!=="register");$("#authSubmit").textContent=mode==="register"?"Create account":"Sign in";$("#authStatus").textContent="";modal("authModal").show()}
async function authSubmit(e){e.preventDefault();const f=new FormData(e.currentTarget);const payload=Object.fromEntries(f.entries());try{const path=state.authMode==="register"?"/auth/register":"/auth/login";const d=await api(path,{method:"POST",auth:false,body:JSON.stringify(payload)});state.token=d.token;state.user={user_id:d.user_id,email:d.email,full_name:d.full_name,role:d.role};localStorage.setItem("ri_token",state.token);localStorage.setItem("ri_user",JSON.stringify(state.user));modal("authModal").hide();updateAccountButton();loadPublicMembershipPlans();toast("Welcome to RoamingIQ, "+(d.full_name||"traveller")+"!");if(state.pendingQuote){const {kind}=state.pendingQuote;state.pendingQuote=null;openCustomTripRequest(kind);return}if(state.pendingPassPlan){const pending=state.pendingPassPlan;state.pendingPassPlan=null;await loadPublicMembershipPlans();if(state.membershipCheckoutEnabled)await startMembershipCheckout(pending);return}if(state.pendingExperience){const a=state.pendingExperience;state.pendingExperience=null;a.enquiry?requestActivityEnquiry(a.id):startActivityBooking(a.id);return}if(state.pendingGuide){const g=state.pendingGuide;state.pendingGuide=null;openPaidDestinationGuide(g.id,g.name);return}if(state.pendingPackageBookingId){const pending=state.pendingPackageBookingId;state.pendingPackageBookingId="";await startBooking(pending);return}if(state.pendingPackageEnquiryId){const pending=state.pendingPackageEnquiryId;state.pendingPackageEnquiryId="";requestPackageEnquiry(pending);}}catch(err){$("#authStatus").textContent=err.message;$("#authStatus").className="small mt-3 text-danger"}}
function restoreSession(){state.token=localStorage.getItem("ri_token")||"";const restoring=state.token;try{if(restoring)state.user=JSON.parse(localStorage.getItem("ri_user")||"null")}catch{}updateAccountButton();if(state.token)api("/auth/me",{customerSession:true}).then(d=>{if(state.token!==restoring)return;state.user=d.user||state.user;localStorage.setItem("ri_user",JSON.stringify(state.user));updateAccountButton()}).catch(error=>{if(error.status===401||error.status===403)logout();else console.warn("Customer session verification temporarily unavailable",error.message);})}
function logout(){resetAiChat();state.passOrder=null;state.pendingPassPlan=null;state.passDestination=null;state.token="";state.user=null;localStorage.removeItem("ri_token");localStorage.removeItem("ri_user");updateAccountButton();loadPublicMembershipPlans();toast("You have signed out.")}
function bindCustomerLogout(){
document.addEventListener("click", event => {
  if (!event.target.closest?.("#navLogout, #userLogout")) return;
  event.preventDefault();
  logout();
  // Discard private panels and outstanding requests before rendering the guest view.
  window.location.reload();
});
window.addEventListener("storage", event => {
  if (event.storageArea === localStorage && (event.key === "ri_token" || event.key === null)
      && state.token && state.token !== localStorage.getItem("ri_token")) window.location.reload();
});
}
function updateAccountButton(){
 const exit = $("#navLogout");
 if (exit) exit.hidden = !state.token;
 $("#accountButton").innerHTML=state.user?'<i class="bi bi-person-check me-1"></i>'+esc((state.user.full_name||"Account").split(" ")[0]):'<i class="bi bi-person-circle me-1"></i>Sign in'}
async function showAccount(){if(!state.token||!state.user){authOpen();return}try{const session=await api("/auth/me",{customerSession:true});state.user=session.user||state.user;localStorage.setItem("ri_user",JSON.stringify(state.user));updateAccountButton();modal("accountModal").show();$$("[data-customer-tab]").forEach(b=>b.classList.toggle("active",b.dataset.customerTab==="bookings"));loadCustomerPanel("bookings")}catch(error){if(error.status===401||error.status===403){logout();authOpen();toast("Please sign in again to open your customer area.","error")}else{toast("Account service temporarily unavailable. Please try again.","error")}}}
function savedPaymentAction(b){
 if(!b.id||b.payment_mode!=="UNPAID"||!["PACKAGE","ACTIVITY","MEMBERSHIP"].includes(b.category))return "";
 const amount=Number(b.amount_paid_inr),expires=Number(b.reservation_expires_at)*1000;
 const eligible=["REQUESTED","ACCEPTED","PAYMENT_PENDING","PENDING_PAYMENT","PAYMENT_FAILED"].includes(b.status)&&
    !(b.item_id==="plan_daily"&&!b.sub_item_id)&&Number.isSafeInteger(amount)&&amount>0&&Number.isFinite(expires)&&expires>Date.now();
 return '<div class="mt-3" data-payment-slot>'+(eligible?'<button type="button" class="btn btn-brand" data-resume-payment="'+esc(b.id)+'" data-total="'+amount+'" data-until="'+expires+'" hidden>Pay '+money(amount)+' with PayPur</button>':'')+
  '<span class="small d-block" role="status">'+(eligible?'Checking payment availability…':'Reservation unavailable for a new payment.')+'</span>'+
  '<button type="button" class="btn btn-sm btn-outline-primary mt-2" data-check-existing-payment="'+esc(b.id)+'">Already paid? Check payment</button> <button type="button" class="btn btn-link btn-sm mt-2" data-review-payment="'+esc(b.id)+'" data-reference="'+esc(b.reference_number||b.id)+'">Contact support about this payment</button></div>';
}
async function reviewSavedPayment(button){
 if(button.disabled||!state.token)return;
 const session=state.token,id=button.dataset.reviewPayment,ref=button.dataset.reference;
 const subject="Payment review · "+ref;
 button.disabled=true;
 try{
  const data=await api("/support/threads",{customerSession:true,cache:"no-store"});
  if(!button.isConnected||session!==state.token)return;
  const ticket=data.threads?.find(t=>t.category==="PAYMENT"&&t.subject===subject&&!["CLOSED","RESOLVED"].includes(t.status));
  if(ticket){await openCustomerSupport(ticket.id);return}
  openNewCustomerSupport();
  const form=$("#customerSupportCreate");
  form.elements.category.value="PAYMENT";
  form.elements.subject.value=subject;
  form.elements.message.value="Please review the original payment for booking "+ref+" ("+id+").\nPayment date and time: \nTransaction reference, if available: ";
  form.elements.message.before(Object.assign(document.createElement("p"),{className:"small text-muted",textContent:"If your account was debited, do not pay again. Never share a PIN, OTP or card number. Check your message before submitting."}));
  form.elements.message.focus();
 }catch(e){toast("Could not check previous requests. Open Messages to retry.","error")}
 finally{button.disabled=false}
}
async function checkSavedPayment(button){
 if(button.disabled)return;
 const slot=button.closest("[data-payment-slot]"),status=slot.querySelector("[role=status]"),pay=slot.querySelector("[data-resume-payment]");
 const cancel=button.closest(".list-group-item")?.querySelector("[data-customer-cancel]");
 if(pay?.disabled)return;
 button.disabled=true;
 if(pay){pay.disabled=true;pay.hidden=true;pay.dataset.review="checking"}
 if(cancel)cancel.disabled=true;
 status.textContent="Checking the original payment with PayPur…";
 try{
  const result=await customerPost("/payments/paypur/booking/"+encodeURIComponent(button.dataset.checkExistingPayment)+"/refresh",{});
  if(result.booking_id!==button.dataset.checkExistingPayment)throw Error("Payment reference mismatch.");
  if(result.bank_settled===true||(result.status==="SUCCESS"&&result.verification_status==="VERIFIED")){
   toast("Payment verified. Your booking and invoice have been updated.");
   if(button.isConnected)await loadCustomerPanel("bookings");
   return;
  }
  if(result.status==="NO_ORDER"){
   if(pay){
    delete pay.dataset.review;
    pay.hidden=pay.dataset.ready!=="yes"||Number(pay.dataset.until)<=Date.now();
   }
   status.textContent="No PayPur order found. If money was deducted, contact support before paying.";
  }else{
   if(pay)pay.hidden=true;
   if(cancel)cancel.hidden=true;
   status.textContent="Payment not yet confirmed by PayPur. If you already paid, do not pay again. Check later or contact support.";
  }
 }catch(error){
  if(pay)pay.hidden=true;
  if(cancel)cancel.hidden=true;
  status.textContent="Could not verify the original payment. Do not pay again if money was deducted.";
 }finally{
  button.disabled=false;
  if(pay){
   if(pay.dataset.review)pay.dataset.review="hold";
   pay.disabled=false;
  }
  if(cancel)cancel.disabled=false;
 }
}
async function prepareSavedPayments(box){
 for(const button of box.querySelectorAll("[data-review-payment]"))button.addEventListener("click",()=>reviewSavedPayment(button));
 const checks=[...box.querySelectorAll("[data-check-existing-payment]")];
 for(const button of checks)button.addEventListener("click",()=>checkSavedPayment(button));
 const buttons=[...box.querySelectorAll("[data-resume-payment]")];
 if(!buttons.length)return;
 const ready=await loadPaymentReadiness();
 for(const button of buttons){
  if(!button.isConnected)continue;
  const expired=Number(button.dataset.until)<=Date.now();
  button.dataset.ready=ready===true?"yes":"no";
  if(button.dataset.review)continue;
  button.hidden=expired||ready!==true;
  button.nextElementSibling.textContent=expired?"Reservation expired. Check availability again.":
   ready===true?"Pay before "+new Date(Number(button.dataset.until)).toLocaleString("en-IN",{timeZone:"Asia/Kolkata",dateStyle:"medium",timeStyle:"short"})+" IST.":
   ready===false?"Online payments are paused. This reservation remains unpaid until it expires.":"Could not check payment availability. Reopen Bookings to retry.";
 }
}
async function resumeSavedPayment(button){
 if(button.disabled||button.hidden||button.dataset.review)return;
 const status=button.nextElementSibling;
 const cancel=button.closest(".list-group-item")?.querySelector("[data-customer-cancel]");
 button.disabled=true;
 if(cancel)cancel.disabled=true;
 status.textContent="Checking your reservation…";
 try{
  if(await loadPaymentReadiness()!==true)throw Error("Checkout unavailable. Reopen Bookings to check again.");
  if(!button.isConnected)return;
  if(Number(button.dataset.until)<=Date.now()){
   button.hidden=true;
   throw Error("Reservation expired. Check availability again.");
  }
  await checkoutBooking(button.dataset.resumePayment,Number(button.dataset.total));
  status.textContent="Opening PayPur…";
 }catch(error){
  status.textContent=error.message||"Could not open PayPur. Check your booking before retrying.";
 }finally{
  button.disabled=false;
  if(cancel)cancel.disabled=false;
 }
}
async function loadCustomerPanel(tab){const box=$("#accountContent");if(!box)return;box.innerHTML='<div class="text-center py-5"><div class="spinner-border text-warning"></div><p class="small text-muted mt-2">Loading your '+esc(tab)+'…</p></div>';try{let d,rows=[];if(tab==="bookings"){d=await api("/bookings?limit=100",{customerSession:true});rows=Array.isArray(d)?d:(d.bookings||[]);box.innerHTML='<div class="d-flex justify-content-between align-items-center mb-3"><div><strong>'+esc(state.user.full_name||state.user.email)+'</strong><div class="small text-muted">'+esc(state.user.email)+'</div></div><button class="btn btn-sm btn-outline-secondary" id="userLogout">Sign out</button></div><h6 class="mb-3">Your bookings</h6><p class="small text-muted">Track each request, departure and payment state here.</p>'+(rows.length?'<div class="list-group">'+rows.map(b=>{const status=String(b.status||"REQUESTED").toUpperCase(),canCancel=["REQUESTED","PENDING_OPERATOR_CONFIRMATION","ACCEPTED","PAYMENT_PENDING","PENDING_PAYMENT","PAYMENT_FAILED","PAYMENT_REJECTED","AWAITING_UPI_VERIFICATION"].includes(status);return '<div class="list-group-item"><div class="d-flex justify-content-between align-items-start gap-2"><div><strong>'+esc(b.item_title||b.package_title||"Trip")+'</strong><div class="small text-muted">'+esc(b.reference_number||b.id)+' · '+esc(b.date||"Date pending")+'</div></div><span class="badge text-bg-light">'+esc(status.replaceAll("_"," "))+'</span></div><div class="row g-2 mt-2 small"><div class="col-6"><span class="text-muted d-block">Booking amount</span><strong>'+money(b.amount_paid_inr||0)+'</strong></div><div class="col-6"><span class="text-muted d-block">Travellers</span><strong>'+Number(b.passenger_count||1)+'</strong></div><div class="col-6"><span class="text-muted d-block">Category</span><strong>'+esc(b.category||"TRIP")+'</strong></div><div class="col-6"><span class="text-muted d-block">Payment mode</span><strong>'+esc(String(b.payment_mode||"UNPAID").replaceAll("_"," "))+'</strong></div></div>'+(status==="CONFIRMED"?'<div class="small text-success mt-2">Your booking is confirmed.</div>':status==="PAID"?'<div class="small text-success mt-2">Payment has been recorded.</div>':"")+((status==="PAID"||status==="CONFIRMED")?'<button class="btn btn-sm btn-outline-primary mt-3 me-2" data-customer-invoice="'+esc(b.id)+'">'+(["PACKAGE","ACTIVITY"].includes(b.category)&&["RAZORPAY","PAYPUR_UPI"].includes(b.payment_mode)?"View invoice &amp; ticket":"View invoice")+'</button>':"")+savedPaymentAction(b)+(canCancel?'<button class="btn btn-sm btn-outline-danger mt-3" data-customer-cancel="'+esc(b.id)+'">Cancel booking</button>':'')+'</div>'}).join("")+'</div>':'<div class="customer-empty"><i class="bi bi-suitcase"></i><h6>No bookings yet</h6><p>Explore curated trips and reserve your first adventure.</p><a class="btn btn-brand rounded-pill" href="#trips" data-bs-dismiss="modal">Explore trips</a></div>');prepareSavedPayments(box)}else if(tab==="membership"){
 d=await api("/payments/memberships/me",{customerSession:true});
 const subscription=d.current_subscription,entitlements=d.active_entitlements||[],now=Date.now()/1000;
 const planData=await api("/payments/memberships/plans",{auth:false});
 const durations=Object.fromEntries((planData.plans||[]).map(p=>[p.plan_id,Number(p.duration_days||0)]));durations.plan_lifetime=durations.plan_lifetime||36500;
 const validCurrent=subscription&&String(subscription.status||"").toUpperCase()==="ACTIVE"&&Number(subscription.expires_at||0)>now;
 const legacyEntitlement=!subscription&&entitlements.find(x=>!x.destination_id&&String(x.status||"").toUpperCase()==="ACTIVE"&&durations[x.plan_id]>0&&Number(x.granted_at||0)+durations[x.plan_id]*86400>now);
 const displaySubscription=validCurrent?subscription:(legacyEntitlement?legacyEntitlement:null);
 const expiry=validCurrent?new Date(Number(subscription.expires_at)*1000).toLocaleString():legacyEntitlement?"Valid for the remaining purchased duration":"—";
 const daily=entitlements.filter(x=>x.destination_id&&x.plan_id==="plan_daily"&&x.status==="ACTIVE"&&Number(x.granted_at)<=now&&Number(x.granted_at)+86400>now);
 const dailyCards=daily.map(e=>'<article class="admin-card mb-3"><strong>24-hour pass · '+esc(guideIndex.find(g=>g.id===e.destination_id)?.name||e.destination_id)+'</strong><p>Expires '+esc(new Date((Number(e.granted_at)+86400)*1000).toLocaleString())+'</p><a class="btn btn-brand" href="/?guide='+encodeURIComponent(e.destination_id)+'">Open guide</a></article>').join("");
 box.innerHTML=dailyCards+'<h6 class="mb-3">Your itinerary subscription</h6>'+(displaySubscription?'<div class="admin-card mb-3"><div class="d-flex justify-content-between align-items-start gap-2"><div><strong>'+esc(displaySubscription.plan_id||"Itinerary pass")+'</strong><div class="small text-muted">Expires '+esc(expiry)+'</div></div><span class="badge text-bg-success">Active</span></div></div>':'<div class="customer-empty mb-3"><h6>No active subscription</h6><p>Choose an itinerary pass to access RoamingIQ itinerary search and custom trip support.</p><a class="btn btn-brand rounded-pill" href="#itinerary-plans" data-bs-dismiss="modal">View subscription plans</a></div>')+'<h6 class="mt-3">Membership history</h6>'+(entitlements.length?'<div class="list-group">'+entitlements.map(x=>'<div class="list-group-item d-flex justify-content-between"><span>'+esc(x.plan_id||"Itinerary pass")+'</span><small class="text-muted">'+esc(x.status||"")+'</small></div>').join("")+'</div>':'<p class="small text-muted">No completed membership purchases yet.</p>');
}else if(tab==="saved"){
const [a,b]=await Promise.all([api("/ai/saved-trips",{customerSession:true}),api("/destinations/saved/me",{customerSession:true})]);const trips=a.trips||[],dest=b.saved_destinations||b.destinations||b.saved||[];box.innerHTML='<h6>Saved itineraries</h6>'+(trips.length?'<div class="list-group mb-4">'+trips.map(t=>'<div class="list-group-item d-flex justify-content-between align-items-center gap-2"><div><strong>'+esc(t.title||"Saved trip")+'</strong><div class="small text-muted">'+esc(t.destination||"")+'</div></div><button class="btn btn-sm btn-outline-danger" data-delete-saved="'+esc(t.id)+'" aria-label="Delete saved itinerary"><i class="bi bi-trash"></i></button></div>').join("")+'</div>':'<p class="text-muted small">No saved itineraries yet. Create one with the AI planner.</p>')+'<h6>Saved destinations</h6>'+(dest.length?'<div class="d-flex flex-wrap gap-2">'+dest.map(x=>'<span class="badge rounded-pill text-bg-light border p-2">'+esc(x.destination_name||x.name||x.destination||x.title||"Destination")+'</span>').join("")+'</div>':'<p class="text-muted small">No saved destinations yet.</p>')}else if(tab==="notifications"){d=await api("/notifications/me");rows=d.notifications||[];box.innerHTML='<div class="d-flex justify-content-between align-items-center mb-3"><h6 class="mb-0">Notifications</h6><button class="btn btn-sm btn-outline-secondary" id="markAllNotifications">Mark all read</button></div>'+(rows.length?'<div class="list-group">'+rows.map(n=>'<div class="list-group-item '+(n.is_read?"":"border-start border-warning border-3")+'"><div class="d-flex justify-content-between gap-2"><strong>'+esc(n.title||"RoamingIQ update")+'</strong>'+(n.is_read?"":'<button class="btn btn-sm btn-link" data-read-notification="'+esc(n.id)+'">Mark read</button>')+'</div><p class="small mb-1">'+esc(n.body||n.message||"")+'</p><small class="text-muted">'+esc(n.created_at||"")+'</small></div>').join("")+'</div>':'<p class="text-muted">You are all caught up.</p>')}else if(tab==="messages"){d=await api("/chat/conversations");rows=d.conversations||[];box.innerHTML='<h6>Your conversations</h6>'+(rows.length?'<div class="list-group">'+rows.map(c=>'<button class="list-group-item list-group-item-action text-start" data-open-conversation="'+esc(c.id)+'" data-conversation-name="'+esc(c.other_user_name||"Traveller")+'"><strong>'+esc(c.other_user_name||"Traveller")+'</strong><div class="small text-muted">'+esc(c.last_message||"Start a conversation")+'</div></button>').join("")+'</div>':'<div class="customer-empty"><i class="bi bi-chat-dots"></i><h6>No messages yet</h6><p>Your conversations with other travellers will appear here.</p></div>')}else if(tab==="expenses"){d=await api("/expenses");rows=d.expenses||[];const sm=d.summary||{};box.innerHTML='<div class="d-flex justify-content-between align-items-center mb-3"><h6 class="mb-0">Trip expenses</h6><strong>'+money(sm.total_inr||0)+'</strong></div><form id="customerExpenseForm" class="row g-2 mb-4"><div class="col-md-5"><input class="form-control" name="title" placeholder="Expense title" required></div><div class="col-md-3"><select class="form-select" name="category"><option>Food</option><option>Transport</option><option>Stay</option><option>Activities</option><option>Shopping</option><option>Other</option></select></div><div class="col-md-4"><input class="form-control" name="amount_inr" type="number" min="1" placeholder="Amount ₹" required></div><div class="col-md-8"><input class="form-control" name="paid_by" value="'+esc(state.user.full_name||"Me")+'" required></div><div class="col-md-4"><button class="btn btn-brand w-100">Add expense</button></div></form>'+(rows.length?'<div class="list-group">'+rows.map(x=>'<div class="list-group-item d-flex justify-content-between"><span><strong>'+esc(x.title)+'</strong><small class="d-block text-muted">'+esc(x.category||"Other")+' · '+esc(x.expense_date||"")+'</small></span><strong>'+money(x.amount_inr)+'</strong></div>').join("")+'</div>':'<p class="text-muted small">No expenses recorded yet.</p>')}else if(tab==="community"){d=await api("/community/posts");rows=d.posts||[];box.innerHTML='<h6>Travel community</h6><form id="customerPostForm" class="mb-3"><textarea class="form-control mb-2" name="caption" rows="2" placeholder="Share a travel moment or ask the community…" required></textarea><input class="form-control mb-2" name="destination_tag" placeholder="Destination (optional)"><button class="btn btn-brand btn-sm">Share post</button></form>'+(rows.length?rows.map(p=>'<article class="customer-post"><strong>'+esc(p.author_name||"Traveller")+'</strong><small class="text-muted ms-2">'+esc(p.destination_tag||"")+'</small><p class="mb-2 mt-2">'+esc(p.caption||"")+'</p><small class="text-muted">'+esc(p.likes_count||0)+' likes · '+esc(p.comments_count||0)+' comments</small><button class="btn btn-sm btn-link" data-like-post="'+esc(p.id)+'">Like</button></article>').join(""):'<p class="text-muted">Be the first to share a travel story.</p>')}else if(tab==="support"){d=await api("/support/threads",{customerSession:true});rows=d.threads||[];box.innerHTML='<div class="d-flex justify-content-between align-items-center mb-3"><h6 class="mb-0">Support centre</h6><button class="btn btn-brand btn-sm" id="newSupportThread">New request</button></div>'+(rows.length?'<div class="list-group">'+rows.map(t=>'<button class="list-group-item list-group-item-action text-start" data-open-support="'+esc(t.id)+'"><strong>'+esc(t.subject||"Support request")+'</strong>'+(t.unread_count>0?'<span class="badge text-bg-warning ms-2">'+Number(t.unread_count)+' unread</span>':'')+'<span class="badge text-bg-light float-end">'+esc(t.status||"OPEN")+'</span><small class="d-block text-muted">'+esc(t.updated_at||t.created_at||"")+'</small></button>').join("")+'</div>':'<p class="text-muted">No support requests. Create one if you need help.</p>')}else if(tab==="profile"){d=await api("/auth/me");const u=d.user||d;box.innerHTML='<div class="row g-3"><div class="col-md-6"><label class="form-label">Full name</label><input class="form-control" value="'+esc(u.full_name||"")+'" readonly></div><div class="col-md-6"><label class="form-label">Email</label><input class="form-control" value="'+esc(u.email||"")+'" readonly></div><div class="col-md-6"><label class="form-label">Role</label><input class="form-control" value="'+esc(u.role||"CUSTOMER")+'" readonly></div><div class="col-12"><button class="btn btn-outline-secondary" id="userLogout">Sign out</button></div></div>'}}catch(e){box.innerHTML='<div class="alert alert-warning">'+esc(e.message)+'</div>'}}
async function viewCustomerInvoice(id,admin=false){const win=window.open("","_blank");if(!win){toast("Allow pop-ups to open your invoice.","error");return}try{const d=await api("/bookings/"+encodeURIComponent(id)+"/invoice",{customerSession:!admin,cache:"no-store"}),v=d.invoice||{};const safe=x=>String(x==null?"":x).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));const date=v.issued_at?new Date(Number(v.issued_at)*1000).toLocaleDateString():"—";const rows=[["Invoice",v.invoice_number||v.id||"—"],["Issued",date],["Customer",v.customer_name||"—"],["Item",v.item_title||"Booking"],["Category",v.category||"—"],["Base amount",money(v.base_amount_inr||0)],["Tax",money(v.tax_amount_inr||0)],["Total paid",money(v.total_amount_inr||0)],["Payment status",v.payment_status||"PAID"]];const t=d.ticket;if(t)rows.push(["RoamingIQ booking ticket",t.number],["Guest",t.guest],["Trip",t.item],["Travel dates",t.start+(t.end?" to "+t.end:"")],["Travellers",t.travellers],["Booking status",t.status],["Valid for","RoamingIQ booking only. Separate carrier tickets may be required."]);win.document.title="RoamingIQ Invoice";win.document.body.innerHTML="<main style='font:15px Arial,sans-serif;max-width:760px;margin:40px auto;padding:24px;color:#182433'><h1 style='color:#e87524'>RoamingIQ</h1><h2>Tax Invoice</h2>"+rows.map(r=>"<p><b>"+safe(r[0])+":</b> "+safe(r[1])+"</p>").join("")+"<button onclick='window.print()'>Print / Save PDF</button></main>"}catch(e){win.close();toast(e.message||"Invoice unavailable.","error")}}async function cancelCustomerBooking(id){if(!confirm("Cancel this booking request? This cannot be undone from the website."))return;try{await api("/bookings/"+encodeURIComponent(id)+"/cancel",{customerSession:true,method:"POST",body:JSON.stringify({reason:"Cancelled by customer from account"})});toast("Booking cancellation recorded.");await loadCustomerPanel("bookings")}catch(e){toast(e.message,"error")}}function openNewCustomerSupport(){const box=$("#accountContent");box.innerHTML='<button class="btn btn-sm btn-link px-0" data-customer-tab="support">← All support requests</button><h6 class="mt-2">Create a support request</h6><form id="customerSupportCreate" class="mt-3"><div class="mb-3"><label class="form-label">Subject</label><input class="form-control" name="subject" maxlength="160" required placeholder="What do you need help with?"></div><div class="mb-3"><label class="form-label">Category</label><select class="form-select" name="category"><option value="GENERAL">General</option><option value="BOOKING">Booking</option><option value="PACKAGE">Package</option><option value="CUSTOM_TRIP">Custom trip</option><option value="PAYMENT">Payment</option></select></div><div class="mb-3"><label class="form-label">Message</label><textarea class="form-control" name="message" rows="4" required placeholder="Describe your question or issue…"></textarea></div><button class="btn btn-brand" type="submit">Submit support request</button><div class="small mt-2" id="supportCreateStatus"></div></form>'}async function acknowledgeSupport(id,messages,customerSession,host){
 const ids=messages.filter(m=>m.unread===1&&!m.is_internal_note&&m.id).map(m=>m.id);
 if(!ids.length||!host.isConnected)return;
 const token=customerSession?state.token:state.adminToken;
 try{
  for(let i=0;i<ids.length;i+=200){
   if(!token||token!==(customerSession?state.token:state.adminToken)||host.dataset.ticket!==String(id))return;
   await api("/support/threads/"+encodeURIComponent(id)+"/read",{method:"POST",customerSession,body:JSON.stringify({message_ids:ids.slice(i,i+200)})});
  }
 }catch{if(host.dataset.ticket===String(id))toast("Read status could not be saved. Reopen the conversation to retry.","error")}
}
async function openCustomerSupport(id){const activeToken=state.token,box=$("#accountContent");box.dataset.ticket=String(id);box.innerHTML='<button class="btn btn-sm btn-link px-0" data-customer-tab="support">← All support requests</button><div class="text-center py-3"><div class="spinner-border text-warning"></div></div>';try{const d=await api("/support/threads/"+encodeURIComponent(id),{customerSession:true});if(!activeToken||activeToken!==state.token||box.dataset.ticket!==String(id))return;const t=d.thread||d,m=d.messages||t.messages||[];box.innerHTML='<button class="btn btn-sm btn-link px-0" data-customer-tab="support">← All support requests</button><div class="d-flex justify-content-between gap-2 align-items-start"><div><h6>'+esc(t.subject||"Support request")+'</h6><small class="text-muted">'+esc(t.category||"GENERAL")+'</small></div><span class="badge text-bg-light">'+esc(t.status||"OPEN")+'</span></div><div class="customer-chat-list py-3">'+m.filter(x=>!x.is_internal_note).map(x=>'<div style="white-space:pre-wrap;overflow-wrap:anywhere" class="customer-chat-bubble"><small>'+esc(x.sender_name||x.sender_role||"Support")+'</small><div>'+esc(x.body||x.message_text||"")+'</div></div>').join("")+'</div><form id="customerSupportReply" class="d-flex gap-2"><input type="hidden" name="thread_id" value="'+esc(id)+'"><input class="form-control" name="message_text" placeholder="Reply to support…" required><button class="btn btn-brand">Send</button></form>';void acknowledgeSupport(id,m,true,box)}catch(e){box.innerHTML='<div class="alert alert-warning">'+esc(e.message)+'</div>'}}
async function openCustomerConversation(id,name){const box=$("#accountContent");box.innerHTML='<button class="btn btn-sm btn-link px-0" data-customer-tab="messages">← All conversations</button><h6>'+esc(name)+'</h6><div id="conversationMessages" class="customer-chat-list py-3">Loading messages…</div><form id="customerMessageForm" class="d-flex gap-2"><input type="hidden" name="receiver_id"><input class="form-control" name="message_text" placeholder="Write a message…" required><button class="btn btn-brand">Send</button></form>';try{const d=await api("/chat/conversations/"+encodeURIComponent(id)+"/messages");$("#conversationMessages").innerHTML=(d.messages||[]).map(m=>'<div style="white-space:pre-wrap;overflow-wrap:anywhere" class="customer-chat-bubble"><small>'+esc(m.sender_name||"Traveller")+'</small><div>'+esc(m.message_text||"")+'</div></div>').join("")||'<p class="text-muted small">No messages yet.</p>';const conv=(await api("/chat/conversations")).conversations?.find(x=>x.id===id);$("#customerMessageForm [name=receiver_id]").value=conv?.other_user_id||"";$("#customerMessageForm").dataset.receiverId=conv?.other_user_id||"";$("#customerMessageForm").dataset.conversationId=id;$("#customerMessageForm").dataset.conversationName=name}catch(e){$("#conversationMessages").textContent=e.message}}
function packageDetailList(items,emptyText="Details will be confirmed by RoamingIQ."){return Array.isArray(items)&&items.length?'<ul class="package-detail-list">'+items.map(x=>'<li>'+esc(typeof x==="string"?x:(x.title||x.name||JSON.stringify(x)))+'</li>').join("")+'</ul>':'<p class="small text-muted mb-2">'+esc(emptyText)+'</p>'}
function packageDetailGallery(p){
 const images=[p.cover_image_url,...(Array.isArray(p.gallery)?p.gallery:[])].map(cataloguePhoto).filter((x,i,a)=>x&&a.indexOf(x)===i).slice(0,6);
 if(!images.length)return "";
 return '<div class="package-detail-gallery" aria-label="Package photo gallery">'+images.map((url,i)=>'<img src="'+esc(url)+'" alt="'+esc((p.title||"Package")+" photo "+(i+1))+'" loading="lazy" onerror="this.remove()">').join("")+'</div>';
}
function packageDetailFaqs(p){
 const rows=Array.isArray(p.faqs)?p.faqs:Array.isArray(p.faq)?p.faq:[];
 if(!rows.length)return "";
 return '<section class="package-detail-section"><h6>Frequently asked questions</h6>'+rows.map((item,i)=>{const q=typeof item==="string"?item:(item.question||item.q||"");const a=typeof item==="string"?"":(item.answer||item.a||"");return q?'<details class="package-faq"><summary>'+esc(q)+'</summary><p>'+esc(a||"Our team will confirm this when you enquire.")+'</p></details>':""}).join("")+'</section>';
}
function requestPackageEnquiry(id){
 const p=state.packages.find(x=>String(x.id)===String(id));
 if(!p)return;
 if(!state.user){state.pendingPackageEnquiryId=String(id);authOpen();toast("Sign in first; your package enquiry will continue automatically.");return}
 modal("bookingModal").hide();
 modal("accountModal").show();
 openNewCustomerSupport();
 const form=$("#customerSupportCreate");
 if(form){
  form.elements.subject.value="Package enquiry — "+(p.title||p.destination||"RoamingIQ package");
  form.elements.category.value="PACKAGE";
  form.elements.message.value="I'd like to enquire about this RoamingIQ package.\n\nPackage: "+(p.title||"") +"\nDestination: "+(p.destination||"") +"\nDisplayed indicative price: "+money(Number(p.discounted_price_inr)>0?p.discounted_price_inr:p.price_inr)+" per person\n\nPlease confirm the next available departure, transport, accommodation, activity suppliers, final inclusions and confirmed price before accepting payment.";
 }
}
function flexiblePrice(price,start,end,duration){
 const nights=(Date.parse(end)-Date.parse(start))/86400000;
 return nights>0&&nights<=duration?Math.round(price*nights/duration):0;
}
function savedPackageIds(){
 try{const ids=JSON.parse(localStorage.getItem("ri_saved_packages")||"[]");return new Set(Array.isArray(ids)?ids.map(String):[])}catch{return new Set()}
}
function updatePackageSave(id){
 const button=$("#packageDetailModal [data-package-save]");if(!button)return;
 const saved=savedPackageIds().has(String(id));button.dataset.packageId=String(id);button.setAttribute("aria-pressed",String(saved));button.setAttribute("aria-label",saved?"Remove saved package":"Save package");button.title=saved?"Remove saved package":"Save on this device";
 const icon=button.querySelector("i");if(icon){icon.classList.toggle("bi-heart",!saved);icon.classList.toggle("bi-heart-fill",saved)}
}
function togglePackageSave(id){
 if(!id)return;const ids=savedPackageIds(),key=String(id);if(ids.has(key))ids.delete(key);else ids.add(key);
 try{localStorage.setItem("ri_saved_packages",JSON.stringify([...ids]));updatePackageSave(key);renderPackages();toast(ids.has(key)?"Package saved on this device. Find it using Saved packages.":"Package removed from saved packages.")}
 catch{toast("Your browser could not save this package.","error")}
}
async function sharePackage(id){
 if(!id)return;
 const url=new URL("https://roamingiq.in/");url.searchParams.set("package",String(id));
 const p=state.packages.find(x=>String(x.id)===String(id)),title=p?.title||"RoamingIQ package";
 try{if(navigator.share){await navigator.share({title,url:url.href});return}}catch(error){if(error?.name==="AbortError")return}
 try{await navigator.clipboard.writeText(url.href);toast("Package link copied.");return}catch{}
 window.prompt("Copy this package link",url.href);
}
function syncPackageSectionLinks(){
 for(const link of $$("#packageDetailModal .ri-detail-tabs a[href^='#ri']")){link.hidden=!document.getElementById(link.hash.slice(1));link.classList.toggle("d-none",link.hidden)}
}
async function startBooking(id){
 if(state.hidePackages)return toast("Packages are currently paused.","error");
 let p=state.packages.find(x=>String(x.id)===String(id));if(!p)return;
 $("#packageDetailModal").addEventListener("hidden.bs.modal",shareMeta(p.title+" · RoamingIQ","package",p),{once:true});
 $("#packageDetailTitle").textContent=p.title;
 updatePackageSave(p.id);const share=$("#packageDetailModal [data-package-share]");if(share)share.dataset.packageId=String(p.id);
 $("#packageDetailSubtitle").textContent=p.destination||"";
 $("#packageDetailContent").innerHTML='<p class="p-3">'+esc(p.description||"")+'</p><p class="px-3" role="status">Checking dates and availability…</p>';
 $("#packageDetailPrice").textContent=money(p.discounted_price_inr||p.price_inr);
 syncPackageSectionLinks();
 const reserve=$("#packageDetailModal [data-open-package-booking]");
 reserve.disabled=true;reserve.textContent="Checking dates…";
 modal("packageDetailModal").show();
 // Refresh the authoritative package record before opening the reservation form.
 // The catalogue card can be cached/stale and omit a newly configured flexible window.
 if(!CFG.previewMode&&!p.booking_window&&!p.departures?.length)try{
  const latest=await api("/packages/"+encodeURIComponent(id),{auth:false,timeoutMs:5000});
  if(latest&&String(latest.id)===String(id)){
   p={...p,...latest};
   state.packages=state.packages.map(item=>String(item.id)===String(id)?p:item);
  }
 }catch(error){
  console.warn("Could not refresh package booking availability; using the published catalogue record.",error.message);
 }
 const available=availablePackageDepartures(p),windowData=p.booking_window,flexible=!!(windowData&&String(windowData.status||"").toUpperCase()==="AVAILABLE"&&Number(windowData.available_slots)>0);
 const price=Number(p.discounted_price_inr||p.price_inr||0);
 const itinerary=Array.isArray(p.itinerary)&&p.itinerary.length?'<section class="package-detail-section"><h6>Day-by-day journey</h6><div class="package-itinerary">'+p.itinerary.map((d,i)=>'<article class="package-itinerary-day"><span class="package-day-number">DAY '+esc(d.day||i+1)+'</span><div><strong>'+esc(d.title||d.name||"Explore")+'</strong>'+(d.description?'<p>'+esc(d.description)+'</p>':"")+(Array.isArray(d.activities)&&d.activities.length?packageDetailList(d.activities):"")+'</div></article>').join("")+'</div></section>':'';
 const highlights=Array.isArray(p.highlights)&&p.highlights.length?'<section class="package-detail-section"><h6>Trip highlights</h6><div class="package-highlight-grid">'+p.highlights.map(x=>'<span><i class="bi bi-check2-circle"></i>'+esc(typeof x==="string"?x:(x.title||x.name||"Experience"))+'</span>').join("")+'</div></section>':"";
 const inclusions='<section class="package-detail-section"><h6>What is included</h6>'+packageDetailList(p.inclusions)+'</section>';
 const exclusions='<section class="package-detail-section"><h6>Not included</h6>'+packageDetailList(p.exclusions)+'</section>';
 const terms=Array.isArray(p.terms)&&p.terms.length?'<section class="package-detail-section"><h6>Important trip terms</h6>'+packageDetailList(p.terms)+'</section>':"";
 const cancellation=p.cancellation_policy?'<section class="package-detail-section"><h6>Cancellation policy</h6><p class="small mb-0">'+esc(p.cancellation_policy)+'</p></section>':"";
 const dateLabel=flexible?"Flexible dates · "+Number(windowData.available_slots)+" places in window":(available.length?available.length+" upcoming departure"+(available.length===1?"":"s")+" with seats available":"No upcoming departure currently has seats available");
 const enquiryCta=CFG.previewMode||available.length||flexible?"":'<div class="d-flex justify-content-center my-3"><button type="button" class="btn btn-outline-dark rounded-pill px-4" data-package-enquiry="'+esc(p.id)+'">Ask about future dates</button></div>';
 $("#bookingTitle").textContent=p.title;
 const departureCards=available.length?'<section class="package-detail-section" id="riDepartures"><h6>Available departures</h6><div class="ri-departure-list">'+available.map(d=>'<button type="button" class="ri-departure-card" data-select-package-date="'+esc(d.departure_date)+'"><span><i class="bi bi-calendar-event"></i> '+esc(d.departure_date)+'</span><strong>'+money(price)+'</strong><small>'+(Number(d.available_slots)>0?esc(d.available_slots)+' slots left':'Availability to be confirmed')+'</small></button>').join('')+'</div></section>':(flexible?'<section class="package-detail-section" id="riDepartures"><h6>Choose your travel window</h6><div class="ri-flex-window"><i class="bi bi-calendar-range"></i><span>'+esc(windowData.window_start_date)+' to '+esc(windowData.window_end_date)+'</span><small>'+esc(windowData.available_slots)+' places available · Select your own start and end dates</small></div></section>':'<section class="package-detail-section" id="riDepartures"><h6>Departures</h6><p>Ask RoamingIQ about upcoming departures.</p></section>');
 const itineraryBlock=itinerary.replace('<section class="package-detail-section"><h6>Day-by-day journey</h6>','<section class="package-detail-section" id="riItinerary"><h6>Day-by-day journey</h6>');
 const inclusionBlock=inclusions.replace('<section class="package-detail-section"><h6>What is included</h6>','<section class="package-detail-section" id="riInclusions"><h6>What is included</h6>');
 const policyBlock=terms.replace('<section class="package-detail-section"><h6>Important trip terms</h6>','<section class="package-detail-section" id="riPolicy"><h6>Important trip terms</h6>');
 $("#packageDetailContent").innerHTML='<div class="package-detail-hero"><div class="package-detail-cover"><img src="'+esc(p.cover_image_url||"")+'" alt="'+esc(p.title||"Package cover")+'" onerror="this.style.display=\'none\'"></div><div class="package-detail-overview"><div class="package-detail-kicker">'+esc(p.category||"CURATED JOURNEY")+' · '+esc(p.destination||"India")+'</div><h5>'+esc(p.title)+'</h5><p>'+esc(p.description||"A curated RoamingIQ travel package.")+'</p><div class="package-detail-price">'+money(price)+' <small>per traveller</small></div><div class="package-detail-facts"><span><i class="bi bi-calendar3"></i>'+esc(p.duration_days||"Flexible")+' days / '+esc(p.duration_nights??"")+' nights</span><span><i class="bi bi-people"></i>'+(Number(p.max_group_size)>1?"Up to "+Number(p.max_group_size)+" travellers":"Flexible group size")+'</span><span><i class="bi bi-calendar-check"></i>'+esc(dateLabel)+'</span></div></div></div>'+highlights+departureCards+'<div class="package-detail-columns">'+inclusionBlock+exclusions+'</div>'+itineraryBlock+packageDetailFaqs(p)+policyBlock+cancellation+'<section class="package-detail-section" id="riReviews"><h6>Traveller reviews</h6><p>Verified traveller reviews will appear here when available.</p></section><div class="package-request-note"><i class="bi bi-info-circle"></i><span>Your reservation is recorded against live package capacity and held for up to 30 minutes. We check payment availability before you reserve. An unpaid reservation does not confirm a ticket.</span></div>'+enquiryCta;
 syncPackageSectionLinks();
 if($("#activitySessions")){$("#activitySessions").hidden=true;$("#activitySession").disabled=true;}
 $("#bookingForm [name=package_id]").value=p.id;
 $("#bookingPackageName").textContent=p.title||"RoamingIQ package";
 const originalPrice=Number(p.price_inr||price),discount=Math.max(0,originalPrice-price);
 $("#bookingPriceSummary").innerHTML=price>0?'<div class="ri-price-line"><span>Original rate per person:</span><del>'+money(originalPrice)+'</del></div>'+(discount>0?'<div class="ri-price-promo">Discount: -'+money(discount)+'</div>':'')+'<div class="ri-price-line"><span>Net rate per person:</span><strong>'+money(price)+'</strong></div><div class="ri-price-total"><span>Total for 1 traveller:</span><strong>'+money(price)+'</strong></div><div class="small text-muted mt-2">Final amount is subject to package availability and confirmation.</div>':'<div class="ri-price-total"><span>Package price</span><strong>To be confirmed</strong></div><div class="small text-muted mt-2">RoamingIQ will confirm the price before accepting your booking. No payment is collected here.</div>';
$("#bookingForm [name=booking_category]").value="PACKAGE";$("#bookingForm").dataset.submitting="";$("#bookingForm").dataset.bookingSubmitted="";$("#bookingForm").dataset.bookingId="";$("#bookingForm [type=submit]").textContent=state.user?"Reserve my spot":"Sign in to reserve this package";$("#bookingViewAccount")?.remove();
 const dateInput=$("#bookingForm [name=date]"),checkoutInput=$("#bookingForm [name=checkout_date]"),checkoutField=$("#bookingCheckoutField"),dateField=dateInput.closest(".mb-3");let dateNotice=$("#bookingDateNotice");if(!dateNotice){dateNotice=document.createElement("div");dateNotice.id="bookingDateNotice";dateNotice.className="small rounded-3 p-3 mt-2";dateField?.after(dateNotice)}dateInput.disabled=!(available.length||flexible);dateInput.required=!!(available.length||flexible);dateInput.min=flexible?(windowData.window_start_date>localDateKey()?windowData.window_start_date:localDateKey()):(available[0]?.departure_date||localDateKey());if(flexible){const deadline=new Date(localDateKey()+"T00:00:00Z");deadline.setUTCDate(deadline.getUTCDate()+Number(p.booking_deadline_days||0));dateInput.min=[dateInput.min,deadline.toISOString().slice(0,10)].sort()[1]}const latestStart=flexible?new Date(windowData.window_end_date+"T00:00:00Z"):null;if(latestStart)latestStart.setUTCDate(latestStart.getUTCDate()-(p.prorated_windows?1:Number(p.duration_nights)));const latestStartKey=latestStart?latestStart.toISOString().slice(0,10):"";dateInput.max=flexible?latestStartKey:(available[available.length-1]?.departure_date||"");checkoutField.hidden=!flexible;checkoutInput.required=flexible;checkoutInput.value="";checkoutInput.min=dateInput.min;checkoutInput.max=flexible?windowData.window_end_date:"";const requestedDate=String($("#dateSearch")?.value||"");const dateAllowed=flexible?(requestedDate>=dateInput.min&&requestedDate<=dateInput.max&&requestedDate>=localDateKey()):available.some(d=>String(d.departure_date||"")===requestedDate);dateInput.value=dateAllowed?requestedDate:"";
 if(!dateInput.value&&flexible&&dateInput.min===dateInput.max)dateInput.value=dateInput.min;
 $("#bookingSelectedDeparture").textContent="Selected Departure: "+(dateInput.value||"Choose your travel dates");const countInput=$("#bookingForm [name=passenger_count]");
 countInput.value="1";
 const updateQuote=()=>{
  const count=Number(countInput.value);
  const amount=flexible?flexiblePrice(price,dateInput.value,checkoutInput.value,p.duration_nights):price;
  const total=$("#bookingPriceSummary .ri-price-total strong");
  if(total){
   total.textContent=amount&&count>0?money(amount*count):"Choose dates";
   $("#bookingPriceSummary .ri-price-total span").textContent="Total for "+count+" traveller"+(count===1?"":"s");
  }
  $("#bookingSelectedDeparture").textContent=flexible&&amount?"Travel dates: "+dateInput.value+" to "+checkoutInput.value:"Selected departure: "+(dateInput.value||"Choose dates");
 };
 checkoutInput.onchange=updateQuote;
 dateInput.onchange=()=>{
  if(flexible){
   const shift=n=>new Date(Date.parse(dateInput.value)+n*86400000).toISOString().slice(0,10);
   if(dateInput.value){
    checkoutInput.min=shift(p.prorated_windows?1:Number(p.duration_nights));
    checkoutInput.max=[shift(Number(p.duration_nights)),windowData.window_end_date].sort()[0];
    checkoutInput.value=checkoutInput.max;
   }else checkoutInput.value="";
  }
  updateQuote();
 };
 if(dateInput.value)dateInput.dispatchEvent(new Event("change",{bubbles:true}));
 if(dateField)dateField.hidden=false;dateNotice.hidden=false;dateNotice.className="small rounded-3 p-3 mt-2 "+((available.length||flexible)?"text-success bg-light":"text-warning bg-light");dateNotice.textContent=flexible?"Select start and end dates within the published flexible travel window.":available.length?"Choose one of the published departures above.":"No confirmed date inventory is available yet. The date field is disabled; you can still ask about future dates. No booking will be submitted without a valid date.";
 $("#bookingForm [name=passenger_count]").max=String(Math.max(1,Math.min(20,Number(p.max_group_size||20))));
 countInput.oninput=updateQuote;
 if(flexible){
  countInput.max=String(Math.min(Number(countInput.max),Number(windowData.available_slots)));
  dateNotice.textContent=!p.prorated_windows?"This package requires "+p.duration_nights+" nights. The end date follows your selected start date.":"Choose up to "+p.duration_nights+" nights within the published window. Shorter stays are priced proportionally per traveller.";
 }
 updateQuote();
 const hasBookableDates=available.length>0||flexible&&dateInput.min<=dateInput.max;$("#bookingForm [type=submit]").disabled=false;$("#bookingForm [type=submit]").textContent=hasBookableDates?(state.user?"Reserve my spot":"Sign in to reserve this package"):"Ask about future dates";$("#bookingStatus").textContent=flexible?(state.user?"Choose your travel dates and traveller count. Your places are held for up to 30 minutes while RoamingIQ confirms it.":"Sign in to reserve your selected travel dates."):available.length?(state.user?"Choose a published departure and traveller count to reserve your places.":"Sign in to reserve this published departure."):"No departure is published yet. You can still ask about future dates.";
 $("#bookingStatus").className="small mt-3 "+(hasBookableDates?"text-muted":"text-warning");$("#packageDetailTitle").textContent=p.title||"Package details";$("#packageDetailSubtitle").textContent=(p.duration_days||"")+(p.duration_days?" Days · ":"")+(p.destination||"India");$("#packageDetailPrice").textContent=money(price);
 reserve.disabled=!CFG.previewMode&&!hasBookableDates;
 reserve.textContent=CFG.previewMode?"Check dates on RoamingIQ.in":hasBookableDates?"Book now":"No dates available";
 if(!hasBookableDates)$("#packageDetailContent").insertAdjacentHTML("afterbegin",'<div class="alert alert-warning mb-2" role="status">No bookable dates or seats are listed for this package.</div>');
 reserve.dataset.packageId=String(id);
 reserve.dataset.available=hasBookableDates?"yes":"no";
 if(CFG.previewMode&&hasBookableDates){
  reserve.textContent="View booking options";
  const form=$("#bookingForm"),btn=form.querySelector("[type=submit]");
  for(const name of ["guest_name","passenger_phone"])if(form.elements[name])form.elements[name].disabled=true;
  btn.formNoValidate=true;
  btn.textContent="Continue on RoamingIQ.in";
  $("#bookingStatus").textContent="Read-only preview. Confirm your dates and travellers on the live site before paying.";
 }
}
function activitySessions(item,today=localDateKey()){
 if(item.availability_type==="ENQUIRY_ONLY"||!(Number(item.available_slots)>0)||!(Number(item.discounted_price_inr||item.price_inr)>0))return [];
 return [...new Set((Array.isArray(item.schedules)?item.schedules:[]).map(x=>String(x).trim()).filter(x=>{
  const date=x.slice(0,10);
  if(!/^\d{4}-\d{2}-\d{2}(?: (?:[01]\d|2[0-3]):[0-5]\d-(?:[01]\d|2[0-3]):[0-5]\d)?$/.test(x)||date<today)return false;
  return Number.isFinite(Date.parse(date))&&new Date(date).toISOString().slice(0,10)===date&&(x.length===10||(x.slice(11,16)<x.slice(17)&&Date.parse(date+"T"+x.slice(11,16)+":00+05:30")>Date.now()));
 }))].sort();
}
function startActivityBooking(id){
 const activity=serviceItems.find(x=>String(x.id)===String(id));
 if(!activity)return;
 if(!state.user){state.pendingExperience={id,enquiry:false};modal("serviceDetailModal").hide();authOpen();toast("Sign in to book this experience.");return}
 const today=localDateKey(),schedules=activitySessions(activity);
 const slots=Math.max(0,Number(activity.available_slots||0));
 if(!schedules.length||slots<1){requestActivityEnquiry(id);return}
 $("#serviceDetailModal")&&modal("serviceDetailModal").hide();
 $("#bookingTitle").textContent=activity.title||"Book activity";
 $("#bookingSummary").innerHTML='<div class="package-detail-overview"><div class="package-detail-kicker">ROAMINGIQ EXPERIENCE · '+esc(activity.destination||activity.location||"India")+'</div><h5>'+esc(activity.title||"Activity")+'</h5><p>'+esc(activity.description||"A RoamingIQ experience.")+'</p><div class="package-detail-price">'+money(Number(activity.discounted_price_inr)>0?activity.discounted_price_inr:activity.price_inr)+' <small>per traveller</small></div><div class="small text-muted mt-2">'+slots+' places currently listed · '+esc(activity.duration||"Flexible duration")+'</div></div>';
 const form=$("#bookingForm");
 form.elements.package_id.value=activity.id;
 form.elements.booking_category.value="ACTIVITY";
 form.dataset.submitting="";form.dataset.bookingSubmitted="";form.dataset.bookingId="";
 const dateInput=form.elements.date;
 const packageDateField=dateInput.closest(".mb-3");if(packageDateField)packageDateField.hidden=false;dateInput.required=true;const packageDateNotice=$("#bookingDateNotice");if(packageDateNotice)packageDateNotice.hidden=true;
 dateInput.disabled=false;dateInput.min=schedules[0].slice(0,10);dateInput.max=schedules.at(-1).slice(0,10);
 const session=form.elements.activity_session;
 $("#activitySessions").hidden=false;session.disabled=false;session.required=true;
 session.innerHTML=schedules.map(v=>'<option value="'+esc(v)+'">'+esc(v)+'</option>').join("");
 session.onchange=()=>{dateInput.value=session.value.slice(0,10)};
 dateInput.onchange=()=>{session.value=schedules.find(v=>v.startsWith(dateInput.value))||""};
 session.onchange();
 const price=Number(activity.discounted_price_inr||activity.price_inr);
 $("#bookingPackageName").textContent=activity.title;
 form.elements.passenger_count.oninput=()=>{
  $("#bookingPriceSummary").textContent="Total: "+money(price*Number(form.elements.passenger_count.value));
  $("#bookingSelectedDeparture").textContent="Select a published session below.";
 };
 const checkoutField=$("#bookingCheckoutField");if(checkoutField)checkoutField.hidden=true;const checkoutInput=form.elements.checkout_date;if(checkoutInput){checkoutInput.required=false;checkoutInput.value="";}
 form.elements.passenger_count.value="1";
 form.elements.passenger_count.max=String(Math.max(1,Math.min(20,slots)));
 form.querySelector('[type=submit]').disabled=false;
 form.elements.passenger_count.oninput();form.querySelector('[type=submit]').textContent="Continue to booking";
 $("#bookingStatus").textContent="Choose a published session. Availability is checked before checkout.";
 $("#bookingStatus").className="small mt-3 text-muted";
 modal("bookingModal").show();
}
function requestActivityEnquiry(id){
 const activity=serviceItems.find(x=>String(x.id)===String(id));
 if(!state.user){state.pendingExperience={id,enquiry:true};modal("serviceDetailModal").hide();authOpen();toast("Sign in to ask about this experience.");return}
 modal("serviceDetailModal")&&modal("serviceDetailModal").hide();
 modal("accountModal").show();openNewCustomerSupport();
 const form=$("#customerSupportCreate");
 if(form){
  form.elements.subject.value="Activity enquiry — "+(activity?.title||"RoamingIQ experience");
  form.elements.category.value="CUSTOM_TRIP";
  form.elements.message.value="Please help me confirm this activity before I book.\\n\\nActivity: "+(activity?.title||"")+
   "\\nDestination: "+(activity?.destination||activity?.location||"")+
   "\\nDisplayed price: "+money(activity?.discounted_price_inr||activity?.price_inr||0)+
   "\\nPreferred date and time: "+
   "\\n\\nPlease confirm supplier, availability, inclusions, safety requirements and the final price.";
 }
}
async function loadPaymentReadiness(){
 state.paymentReadyCheckedAt=0;
 state.paymentReady=false;
 state.paymentReadiness=null;
 if(CFG.previewMode)return false;
 try{
  const p=await api("/payments/paypur/readiness",{auth:false,cache:"no-store"});
  if(p?.gateway!=="PAYPUR")return null;
  if(p.checkout_enabled===false&&p.mode==="STANDBY_DISABLED")return false;
  if(p.checkout_enabled!==true||p.merchant_configured!==true||p.mode!=="ACTIVE")return null;
  state.paymentReadiness=p;
  state.paymentReady=true;
  state.paymentReadyCheckedAt=Date.now();
  return true;
 }catch(error){
  // Backends predating PayPur can only offer the explicit unpaid reservation flow.
  if(error.status===404)return false;
  return null;
 }
}
let checkoutScript;
function loadRazorpay(){
 if(window.Razorpay)return Promise.resolve();
 if(!checkoutScript)checkoutScript=new Promise((resolve,reject)=>{
  const script=document.createElement("script");
  script.src="https://checkout.razorpay.com/v1/checkout.js";
  script.onload=()=>window.Razorpay?resolve():script.onerror();
  script.onerror=()=>{script.remove();checkoutScript=null;reject(new Error("Could not load Razorpay. Please retry."))};
  document.head.append(script);
 });
 return checkoutScript;
}
const customerPost=(path,body)=>api(path,{method:"POST",customerSession:true,body:JSON.stringify(body)});
function checkBookingPrice(booking,expected){
 if(!Number.isSafeInteger(expected)||expected<=0||booking.amount_paid_inr!==expected)
  throw new Error("The price changed. Review the saved reservation in My bookings before paying.");
}
async function checkoutBooking(id,expected){
 if(state.paymentReadiness?.gateway==="PAYPUR"&&state.paymentReadiness.mode==="ACTIVE"&&state.paymentReadiness.checkout_enabled===true&&state.paymentReadiness.merchant_configured===true){
  const order=await customerPost("/payments/paypur/initiate",{booking_id:id});
  const url=new URL(order.pay_url);
  if(order.gateway!=="PAYPUR"||order.booking_id!==id||!/^pp_ord_[a-f0-9]{16}$/.test(order.order_id)||order.status!=="SUCCESS"||Number(order.amount_inr)!==expected||url.protocol!=="https:"||url.hostname!=="upi.paypur.in"||url.username||url.password||url.port)throw new Error("Payment order could not be verified.");
  if(order.upi_intent&&typeof document!=="undefined"&&/Android|iPhone|iPad|Mobile/i.test(navigator.userAgent)){
   const intent=new URL(order.upi_intent);
   if(intent.protocol==="upi:"&&intent.hostname==="pay"&&!intent.username&&!intent.password&&!intent.port&&!intent.pathname&&!intent.hash&&intent.searchParams.get("tr")===order.order_id&&intent.searchParams.get("cu")==="INR"&&Number(intent.searchParams.get("am"))===expected){
    showMobileUpiChoice(order,expected);
    return {redirecting:true};
   }
  }
  window.location.assign(url.href);
  return {redirecting:true};
 }
 const testing=state.paymentReadiness?.mode==="TEST";
 if(!testing||!CFG.isolatedTester)throw new Error("Payment order changed. Check your booking before retrying.");
 if(testing&&!window.confirm("Razorpay Test Mode · Use test payment details only. No real booking or charge."))throw new Error("Test checkout cancelled.");
 await loadRazorpay();
 const order=await customerPost("/payments/create-order",{booking_id:id,currency:"INR"});
 if(order.mode!==(testing?"TEST":"PRODUCTION")||!String(order.key_id).startsWith(testing?"rzp_test_":"rzp_live_")||order.booking_id!==id||!order.key_id||!order.order_id||order.amount_paise!==expected*100||order.currency!=="INR")throw new Error("The order changed. Review your booking before paying.");
 const response=await new Promise((resolve,reject)=>{
  const widget=new window.Razorpay({key:order.key_id,order_id:order.order_id,amount:order.amount_paise,currency:"INR",name:testing?"RoamingIQ · TEST ONLY":"RoamingIQ",theme:{color:"#e95d0f"},handler:resolve,modal:{ondismiss:()=>reject(new Error("Checkout closed. Check your booking before retrying."))}});
  widget.open();
 });
 const result=await customerPost("/payments/verify",{booking_id:id,razorpay_order_id:response.razorpay_order_id,razorpay_payment_id:response.razorpay_payment_id,razorpay_signature:response.razorpay_signature});
 if(result.booking_id!==id||!["PAID","CONFIRMED"].includes(result.booking_status))throw new Error("Verification pending. Check your booking before retrying.");
}
function showMobileUpiChoice(order,expected){
 const existing=document.getElementById("mobileUpiCheckout");
 if(existing){existing.focus();return;}
 const dialog=document.createElement("dialog");
 dialog.id="mobileUpiCheckout";
 dialog.setAttribute("aria-label","Secure UPI payment");
 dialog.style.cssText="width:min(92vw,460px);max-height:85dvh;border:1px solid #ddd;border-radius:20px;padding:24px;box-shadow:0 16px 60px #0005";
 const title=document.createElement("h4");title.textContent="Pay "+money(expected)+" with UPI";
 const note=document.createElement("p");note.textContent="Choose any installed UPI app, such as Google Pay, PhonePe, Paytm or BHIM. Return here after payment to verify your booking.";
 const pay=document.createElement("a");pay.className="btn btn-brand d-block mb-2";pay.href=order.upi_intent;pay.textContent="Open UPI app";
 const qr=document.createElement("a");qr.className="btn btn-outline-secondary d-block mb-2";qr.href=order.pay_url;qr.textContent="Use PayPur QR instead";
 const verify=document.createElement("button");verify.type="button";verify.className="btn btn-outline-primary w-100 mb-2";verify.textContent="Check payment status";
 const status=document.createElement("p");status.setAttribute("role","status");status.className="small mt-2";status.textContent="Do not pay again if your UPI app shows success.";
 const close=document.createElement("button");close.type="button";close.className="btn btn-link";close.textContent="Close and view bookings";
 let timer=0,busy=false,finished=false,attempts=0;
 async function check(){
  if(busy||finished||!dialog.isConnected)return;
  busy=true;verify.disabled=true;status.textContent="Checking payment with PayPur…";
  try{
   const p=await customerPost("/payments/paypur/refresh/"+encodeURIComponent(order.order_id),{});
   if(p.order_id!==order.order_id)throw Error("Payment reference mismatch.");
   if(p.bank_settled===true||(p.status==="SUCCESS"&&p.verification_status==="VERIFIED")){
    finished=true;status.textContent="Payment verified. Your booking is ready.";pay.remove();qr.remove();verify.hidden=true;
    close.textContent="View booking and invoice";
   }else if(p.status==="EXPIRED"){finished=true;pay.remove();qr.remove();status.textContent="PayPur order expired. If debited, do not pay again. Contact support for a bank review."}
   else{status.textContent="Payment verification pending. If paid, do not pay again."}
  }catch{status.textContent="Verification temporarily unavailable. If paid, do not pay again."}
  finally{busy=false;verify.disabled=false}
 }
 function schedule(){clearTimeout(timer);if(!finished&&attempts++<8&&dialog.isConnected&&!document.hidden)timer=setTimeout(async()=>{await check();schedule()},12000)}
 function returned(){if(!document.hidden&&dialog.isConnected&&!finished){check();schedule()}}
 pay.addEventListener("click",()=>{pay.style.setProperty("display","none","important");qr.style.setProperty("display","none","important");status.textContent="Return here after payment. We will check your status. Do not pay twice.";schedule()});
 verify.addEventListener("click",check);
 close.addEventListener("click",()=>dialog.close());
 dialog.addEventListener("close",()=>{clearTimeout(timer);document.removeEventListener("visibilitychange",returned);window.removeEventListener("focus",returned);dialog.remove();showAccount()},{once:true});
 document.addEventListener("visibilitychange",returned);window.addEventListener("focus",returned);
 dialog.append(title,note,pay,qr,verify,status,close);document.body.append(dialog);dialog.showModal();
}
async function submitBooking(e){
 e.preventDefault();
 if(CFG.previewMode){const f=e.currentTarget;if(f.elements.booking_category.value==="PACKAGE")location.assign("https://roamingiq.in/?package="+encodeURIComponent(f.elements.package_id.value));return}
 const form=e.currentTarget;
 if(form.dataset.submitting==="1"||form.dataset.bookingSubmitted==="1")return;
 if(!state.user){const pendingId=String(form.elements.package_id?.value||"");if(pendingId)state.pendingPackageBookingId=pendingId;authOpen();toast("Sign in to continue your reservation. Your package will reopen after sign-in.");return}
 const f=new FormData(form),category=String(f.get("booking_category")||"PACKAGE").toUpperCase();
 if(!["PACKAGE","ACTIVITY"].includes(category))return;
 const itemId=String(f.get("package_id")||"");
 const item=category==="PACKAGE"
  ?state.packages.find(x=>String(x.id)===itemId)
  :serviceItems.find(x=>String(x.id)===itemId);
 if(!item)return;
 const flexibleWindow=category==="PACKAGE"&&item.booking_window&&String(item.booking_window.status||"").toUpperCase()==="AVAILABLE"&&Number(item.booking_window.available_slots)>0;if(category==="PACKAGE"&&!availablePackageDepartures(item).length&&!flexibleWindow){requestPackageEnquiry(itemId);return}

 const count=Math.max(1,Math.min(20,Number(f.get("passenger_count")||1)));
 const selectedDate=String(f.get("date")||"");
 let bookingId=String(form.dataset.bookingId||"").trim();
 if(!bookingId){
  if(category==="PACKAGE"){
   if(flexibleWindow){const checkout=String(f.get("checkout_date")||""),start=new Date(selectedDate+"T00:00:00Z"),end=new Date(checkout+"T00:00:00Z");if(!selectedDate||!checkout||Number.isNaN(start.getTime())||Number.isNaN(end.getTime())||end<=start||Math.round((end-start)/86400000)>Number(item.duration_nights)||selectedDate<item.booking_window.window_start_date||checkout>item.booking_window.window_end_date||selectedDate<localDateKey()){$("#bookingStatus").textContent="Choose a valid start and end date inside the published window. The range cannot exceed the package duration.";$("#bookingStatus").className="small mt-3 text-danger";return}if(count>Number(item.booking_window.available_slots)){$("#bookingStatus").textContent="Not enough places remain in this booking window.";$("#bookingStatus").className="small mt-3 text-danger";return}}
   else{const departures=Array.isArray(item.departures)?item.departures:[];const selected=departures.find(d=>String(d.departure_date||"")===selectedDate&&String(d.status||"AVAILABLE").toUpperCase()==="AVAILABLE"&&Number(d.available_slots)>=count);if(!selected){$("#bookingStatus").textContent="This departure no longer has enough available slots. Choose another date or reduce the traveller count.";$("#bookingStatus").className="small mt-3 text-danger";return}}
  }else{
   const selectedSession=String(f.get("activity_session")||"");
   const schedules=activitySessions(item).filter(v=>v===selectedSession).map(v=>v.slice(0,10));
   if(!schedules.includes(selectedDate)||selectedDate<localDateKey()){ $("#bookingStatus").textContent="Choose one of the published future activity dates.";$("#bookingStatus").className="small mt-3 text-danger";return}
   if(Number(item.available_slots||0)<count){$("#bookingStatus").textContent="Not enough activity places remain. Reduce the traveller count or ask RoamingIQ about another date.";$("#bookingStatus").className="small mt-3 text-danger";return}
  }
 }
 const fullPrice=Number(item.discounted_price_inr)>0?Number(item.discounted_price_inr):Number(item.price_inr);
 const unitPrice=flexibleWindow?flexiblePrice(fullPrice,selectedDate,String(f.get("checkout_date")),Number(item.duration_nights)):fullPrice;
 if(!Number.isFinite(unitPrice)||unitPrice<=0){$("#bookingStatus").textContent="The final price has not been confirmed yet. Please send an enquiry; RoamingIQ will confirm the amount before accepting a reservation.";$("#bookingStatus").className="small mt-3 text-warning";if(category==="PACKAGE")requestPackageEnquiry(itemId);else requestActivityEnquiry(itemId);return}
 const body={
  item_id:item.id,item_title:item.title,category,sub_item_id:category==="ACTIVITY"?String(f.get("activity_session")||""):"",
  amount_paid_inr:unitPrice*count,operator_id:item.operator_id||"",
  date:selectedDate,checkout_date:category==="PACKAGE"&&flexibleWindow?String(f.get("checkout_date")||""):"",guest_name:f.get("guest_name"),passenger_count:count,
  passenger_phone:f.get("passenger_phone")||"",payment_mode:"UNPAID",
  notes:category==="ACTIVITY"?"Website activity booking":"Website package checkout"
 };
 const submit=form.querySelector('[type="submit"]');
 form.dataset.submitting="1";
 submit.disabled=true;
 submit.textContent="Checking payment options…";
 const paymentReady=await loadPaymentReadiness();
 if(paymentReady===null||(!paymentReady&&bookingId)){
  form.dataset.submitting="";
  submit.disabled=false;
  submit.textContent="Check again";
  $("#bookingStatus").textContent=bookingId?"Check your existing booking before trying again.":"Could not verify payment availability. No booking was created.";
  $("#bookingStatus").className="small mt-3 text-warning";
  return;
 }
 if(!paymentReady&&!window.confirm("Online payment is paused. Save an unpaid reservation for up to 30 minutes? This will not confirm a ticket.")){
  form.dataset.submitting="";
  submit.disabled=false;submit.textContent="Reserve my spot";
  $("#bookingStatus").textContent="No reservation was made.";
  return;
 }
 submit.textContent=bookingId?(paymentReady?"Opening secure checkout…":"Saving booking request…"):"Creating booking…";
 $("#bookingStatus").textContent=bookingId?(paymentReady?"Preparing secure payment for your saved booking…":"Saving your booking request…"):(paymentReady?"Creating booking and preparing secure payment…":"Sending your booking request…");
 $("#bookingStatus").className="small mt-3 text-muted";
 try{
  if(!bookingId){
   const created=await customerPost("/bookings",body);
   bookingId=String(created.booking_id||created.id||"").trim();
   if(!bookingId)throw new Error("The booking was saved but no booking number was returned. Contact support before retrying.");
   form.dataset.bookingId=bookingId;
   if(paymentReady){
    form.dataset.serverAmount=String(created.amount_paid_inr);
   }
  }
  if(!paymentReady){
   form.dataset.submitting="";form.dataset.bookingSubmitted="1";
   submit.disabled=true;submit.textContent="Request submitted";
   $("#bookingStatus").textContent=(category==="ACTIVITY"?"Activity booking request ":"Booking request ")+bookingId+" has been recorded. RoamingIQ will confirm availability and the final amount before arranging payment. No payment has been collected.";
   $("#bookingStatus").className="small mt-3 text-success";
   return;
  }
  checkBookingPrice({amount_paid_inr:Number(form.dataset.serverAmount)},unitPrice*count);
  if((await checkoutBooking(bookingId,unitPrice*count))?.redirecting)return;
  form.dataset.bookingSubmitted="1";
  submit.textContent="Payment verified";
  $("#bookingStatus").textContent="Payment verified for "+bookingId+". View your booking and invoice in your account.";
 }catch(err){
  form.dataset.submitting="";
  submit.disabled=false;
  submit.textContent=bookingId?(paymentReady?"Retry secure payment":"Retry booking request"):"Retry booking";
  $("#bookingStatus").textContent=bookingId?(paymentReady?"Booking "+bookingId+" is saved, but secure payment could not start: "+err.message+". Retry payment or contact support.":"Booking request could not be completed: "+err.message):"Booking could not be created: "+err.message;
  $("#bookingStatus").className="small mt-3 text-danger";
 }
}
async function adminLogin(e){e.preventDefault();const f=new FormData(e.currentTarget);try{const d=await api("/auth/admin/login",{method:"POST",auth:false,body:JSON.stringify({email:f.get("email"),password:f.get("password")})});if(!["ADMIN","SUPERADMIN"].includes(String(d.role||"").toUpperCase()))throw new Error("Administrator role required");state.adminToken=d.token;state.user={user_id:d.user_id,email:d.email,full_name:d.full_name,role:d.role};try{localStorage.removeItem("ri_admin_token");localStorage.removeItem("ri_admin_user");sessionStorage.removeItem("ri_admin_token");sessionStorage.removeItem("ri_admin_user");const store=f.get("remember_admin_session")?localStorage:sessionStorage;store.setItem("ri_admin_token",d.token);store.setItem("ri_admin_user",JSON.stringify(state.user))}catch(storageError){console.warn("Admin session storage unavailable.",storageError)}$("#adminIdentity").textContent=d.full_name||d.email;setPortalModal("adminLoginModal",false);setPortalModal("adminModal",true);loadAdminAll();}catch(e){$("#adminLoginStatus").textContent=e.message;$("#adminLoginStatus").className="small text-danger mt-2"}}
function setPortalModal(id,visible){
 const el=$("#"+id);if(!el)return;
 if(visible){
  if(!el.dataset.portalCloseBound){el.addEventListener("hidden.bs.modal",()=>document.body.classList.remove("modal-open","admin-portal-open"));el.dataset.portalCloseBound="1";}el.classList.add("show");el.style.setProperty("display","block","important");el.style.setProperty("opacity","1","important");el.style.setProperty("visibility","visible","important");el.style.setProperty("position","fixed","important");el.style.setProperty("inset","0","important");el.style.setProperty("z-index","2055","important");el.style.setProperty("overflow-y","auto","important");el.removeAttribute("aria-hidden");el.setAttribute("aria-modal","true");document.body.classList.add("modal-open","admin-portal-open");
 }else{
  el.classList.remove("show");el.style.removeProperty("display");el.style.removeProperty("opacity");el.style.removeProperty("visibility");el.style.removeProperty("position");el.style.removeProperty("inset");el.style.removeProperty("z-index");el.style.removeProperty("overflow-y");el.removeAttribute("aria-modal");el.setAttribute("aria-hidden","true");document.body.classList.remove("modal-open","admin-portal-open");
 }
}
async function restoreAdminSession(){let token="",savedUser=null;try{token=localStorage.getItem("ri_admin_token")||sessionStorage.getItem("ri_admin_token")||"";const raw=localStorage.getItem("ri_admin_user")||sessionStorage.getItem("ri_admin_user");savedUser=raw?JSON.parse(raw):null}catch(error){console.warn("Admin session storage unavailable.",error)}if(!token)return false;state.adminToken=token;try{const d=await api("/auth/me");const user=d.user||d;if(!["ADMIN","SUPERADMIN"].includes(String(user.role||savedUser?.role||"").toUpperCase()))throw new Error("Administrator role required");state.user={...savedUser,...user,role:user.role||savedUser?.role};$("#adminIdentity").textContent=state.user.full_name||state.user.email||"Administrator";setPortalModal("adminLoginModal",false);setPortalModal("adminModal",true);await loadAdminAll();return true}catch(error){state.adminToken="";state.user=null;if(![401,403].includes(error.status)&&error.message!=="Administrator role required"){toast("Session check failed. Retry when connected.","error");return false}try{localStorage.removeItem("ri_admin_token");localStorage.removeItem("ri_admin_user");sessionStorage.removeItem("ri_admin_token");sessionStorage.removeItem("ri_admin_user")}catch{}console.info("Saved administrator session needs a fresh sign-in.",error.message);return false}}
async function businessDraft(message){
 const session=state.adminToken;
 if(!session||CFG.previewMode)throw Error("Admin session required.");
 const result=await api("/ai/chat",{method:"POST",timeoutMs:65000,body:JSON.stringify({message,history:[]})});
 if(state.adminToken!==session||result.source!=="ai"||!result.reply?.trim())throw Error("AI unavailable. Use the editable templates.");
 return result.reply.trim();
}
function logoutAdmin(){
 window.RiqBusiness?.clear();
 for(const id of ["adminFinance","adminReportsContent","salesQueue","adminSupportDetail","adminSupportList","salesWorkshop"])document.getElementById?.(id)?.replaceChildren();
 state.adminToken="";state.user=null;pendingReads.clear();
 for(const kind of ["localStorage","sessionStorage"])try{const storage=window[kind];storage.removeItem("ri_admin_token");storage.removeItem("ri_admin_user")}catch{}
 setPortalModal("adminModal",false);setPortalModal("adminLoginModal",true);toast("Admin session closed.");
}
function showAdmin(){if(state.adminToken){setPortalModal("adminModal",true);loadAdminAll()}else setPortalModal("adminLoginModal",true)}
async function loadAdminRbac(){
 if(String(state.user?.role||"").toUpperCase()!=="SUPERADMIN"){$("#adminRbacNav")?.classList.add("d-none");return}
 $("#adminRbacNav")?.classList.remove("d-none");
 const staff=$("#rbacStaff"),perm=$("#rbacPermission");
 $("#rbacStaffStatus").textContent="Loading staff and assignable permissions…";
 try{
  const [users,permissions]=await Promise.all([api("/admin/users"),api("/admin/rbac/permissions")]);
  const staffRows=(Array.isArray(users)?users:users.users||[]).filter(u=>String(u.role||"").toUpperCase()==="ADMIN"&&String(u.status||"ACTIVE").toUpperCase()==="ACTIVE");
  staff.innerHTML='<option value="">Select an admin</option>'+staffRows.map(u=>'<option value="'+esc(u.id)+'">'+esc(u.full_name||u.email||u.id)+' — '+esc(u.email||"")+'</option>').join("");
  const keys=permissions.permissions||[];
  perm.innerHTML='<option value="">Select permission</option>'+keys.map(k=>'<option value="'+esc(k)+'">'+esc(k)+'</option>').join("");
  $("#rbacStaffStatus").textContent=staffRows.length+" active admin account(s) available.";
  if(!staffRows.length)$("#rbacGrants").innerHTML='<tr><td colspan="3" class="text-muted">No active ADMIN staff accounts found.</td></tr>';
  else if(staff.value)await loadStaffGrants();
 }catch(e){staff.innerHTML='<option value="">Staff unavailable</option>';$("#rbacStaffStatus").textContent=e.message;$("#rbacGrants").innerHTML='<tr><td colspan="3" class="text-danger">'+esc(e.message)+'</td></tr>'}
}
async function loadStaffGrants(){
 const id=$("#rbacStaff").value,body=$("#rbacGrants");if(!id){body.innerHTML='<tr><td colspan="3" class="text-muted">Select a staff member.</td></tr>';return}
 try{const d=await api("/admin/rbac/staff/"+encodeURIComponent(id)+"/grants");const rows=d.grants||[];
 body.innerHTML=rows.length?rows.map(g=>'<tr><td><code>'+esc(g.permission_key)+'</code></td><td><span class="admin-table-status '+(g.is_active?"":"inactive")+'">'+(g.is_active?"Active":"Revoked")+'</span></td><td>'+(g.is_active?'<button class="btn btn-sm btn-outline-danger" type="button" data-rbac-revoke="'+esc(g.permission_key)+'">Revoke</button>':'—')+'</td></tr>').join(""):'<tr><td colspan="3" class="text-muted">No explicit grants. The staff member retains only their role baseline permissions.</td></tr>';
 }catch(e){body.innerHTML='<tr><td colspan="3" class="text-danger">'+esc(e.message)+'</td></tr>'}
}
async function grantStaffPermission(){
 const staff_user_id=$("#rbacStaff").value,permission_key=$("#rbacPermission").value,status=$("#rbacActionStatus");
 if(!staff_user_id||!permission_key){status.textContent="Select a staff member and permission.";status.className="small mt-2 text-danger";return}
 try{await api("/admin/rbac/grants",{method:"POST",body:JSON.stringify({staff_user_id,permission_key})});status.textContent="Permission granted.";status.className="small mt-2 text-success";await loadStaffGrants()}
 catch(e){status.textContent=e.message;status.className="small mt-2 text-danger"}
}
async function revokeStaffPermission(permission_key){
 const staff_user_id=$("#rbacStaff").value,status=$("#rbacActionStatus");
 if(!staff_user_id)return;
 if(!confirm("Revoke "+permission_key+" from this staff member?"))return;
 try{await api("/admin/rbac/grants/revoke",{method:"POST",body:JSON.stringify({staff_user_id,permission_key})});status.textContent="Permission revoked.";status.className="small mt-2 text-success";await loadStaffGrants()}
 catch(e){status.textContent=e.message;status.className="small mt-2 text-danger"}
}
let adminActivities=[];async function loadAdminActivities(){const body=$("#adminActivities");body.innerHTML='<tr><td colspan="7">Loading…</td></tr>';try{const d=await api("/activities?include_all_status=true&limit=300");adminActivities=d.activities||d.items||[];body.innerHTML=adminActivities.map(x=>'<tr><td><strong>'+esc(x.title)+'</strong><div class="small text-muted">'+esc(x.id)+'</div></td><td>'+esc(x.destination)+'</td><td>'+esc(x.category)+'</td><td>'+money(x.discounted_price_inr||x.price_inr||0)+'</td><td>'+Number(x.available_slots||0)+'</td><td><span class="admin-table-status '+(x.status==="PUBLISHED"?"":"pending")+'">'+esc(x.status||"")+'</span></td><td><button class="btn btn-sm btn-outline-secondary" data-edit-activity="'+esc(x.id)+'">Edit</button>'+(x.status!=="ARCHIVED"?'<button class="btn btn-sm btn-outline-danger" data-archive-activity="'+esc(x.id)+'">Archive</button>':"")+'</td></tr>').join("")||'<tr><td colspan="7">No activities found.</td></tr>'}catch(e){body.innerHTML='<tr><td colspan="7" class="text-danger">'+esc(e.message)+'</td></tr><tr><td colspan="7"><button type="button" class="btn btn-sm btn-outline-secondary" data-admin-activities-retry>Retry activities</button></td></tr>'}}function openActivityEditor(id){
 const x=adminActivities.find(v=>String(v.id)===String(id))||{},f=$("#activityEditForm");f.reset();$("#activityEditModal .modal-title").textContent=id?"Edit activity":"Create activity";
 Object.keys(x).forEach(k=>{if(f.elements[k])f.elements[k].value=x[k]??""});
 f.elements.id.value=x.id||"";
 f.elements.status.value=x.status||"DRAFT";f.elements.price_inr.value=x.price_inr??0;f.elements.available_slots.value=x.available_slots??0;
 f.elements.availability_type.value=x.id&&x.availability_type!=="ENQUIRY_ONLY"?"ADMIN_MANAGED":"ENQUIRY_ONLY";
 f.elements.gallery_text.value=(x.gallery||[]).join("\n");f.elements.difficulty.value=x.difficulty||"Easy";
 f.elements.schedules_text.value=(Array.isArray(x.schedules)?x.schedules:[]).join("\n");
 f.elements.highlights_text.value=(Array.isArray(x.highlights)?x.highlights:[]).join("\n");
 f.elements.inclusions_text.value=(Array.isArray(x.inclusions)?x.inclusions:[]).join("\n");
 f.elements.is_group_booking.checked=x.is_group_booking!==false;
 f.elements.is_standalone.checked=x.is_standalone!==false;
 modal("activityEditModal").show()
}
async function saveActivity(e){
 e.preventDefault();const f=e.currentTarget,id=f.elements.id.value,b={};
 new FormData(f).forEach((v,k)=>{if(k!=="id"&&!["schedules_text","highlights_text","inclusions_text"].includes(k))b[k]=v});
 const lines=value=>String(value||"").split(/\r?\n/).map(x=>x.trim()).filter(Boolean);
 b.schedules=lines(f.elements.schedules_text.value);
 b.highlights=lines(f.elements.highlights_text.value);
 b.inclusions=lines(f.elements.inclusions_text.value);
 ["price_inr","discounted_price_inr","available_slots"].forEach(k=>b[k]=Number(b[k]||0));
 b.gallery=lines(f.elements.gallery_text.value);delete b.gallery_text;
 if(b.gallery.some(url=>!/^https:\/\//i.test(url))){toast("Use HTTPS gallery links.","error");return}
 b.is_group_booking=!!f.elements.is_group_booking.checked;b.is_standalone=!!f.elements.is_standalone.checked;
 b.linked_package_id=String(f.elements.linked_package_id.value||"").trim()||null;
 b.operator_id=String(f.elements.operator_id.value||"").trim();
 b.availability_type=f.elements.availability_type.value;
 try{
  await api("/activities"+(id?"/"+encodeURIComponent(id):""),{method:id?"PUT":"POST",body:JSON.stringify(b)});
  $("#activityEditStatus").textContent="Activity saved.";$("#activityEditStatus").className="small text-success";
  await loadAdminActivities();toast("Activity saved successfully.")
 }catch(err){$("#activityEditStatus").textContent=err.message;$("#activityEditStatus").className="small text-danger"}
}
let adminStays=[];async function loadAdminStays(){const body=$("#adminStays");if(!body)return;body.innerHTML='<tr><td colspan="7">Loading…</td></tr>';try{const d=await api("/operators/stays?include_pending=true&limit=200");adminStays=d.stays||[];body.innerHTML=adminStays.map(x=>'<tr><td><strong>'+esc(x.name)+'</strong><div class="small text-muted">'+esc(x.id)+'</div></td><td>'+esc(x.destination)+'</td><td>'+esc(x.category)+'</td><td>'+money(x.price_per_night_inr)+'</td><td>'+Number(x.available_rooms||0)+'</td><td><span class="admin-table-status '+(String(x.approval_status||x.status).toUpperCase()==="APPROVED"||x.status==="PUBLISHED"?"":"pending")+'">'+esc(x.approval_status||x.status||"")+'</span></td><td><div class="d-flex gap-1 flex-wrap"><button class="btn btn-sm btn-outline-secondary" data-edit-stay="'+esc(x.id)+'">Edit</button><button class="btn btn-sm btn-success" data-approve-stay="'+esc(x.id)+'">Approve</button><button class="btn btn-sm btn-outline-danger" data-reject-stay="'+esc(x.id)+'">Reject</button></div></td></tr>').join("")||'<tr><td colspan="7">No properties found.</td></tr>'}catch(e){body.innerHTML='<tr><td colspan="7" class="text-danger">'+esc(e.message)+'</td></tr>'}}async function loadApprovedOperatorOptions(select,selectedId=""){select.replaceChildren(new Option("Select an approved operator",""));const d=await api("/admin/operators"),rows=Array.isArray(d)?d:[],approved=rows.filter(o=>String(o.status||"").toUpperCase()==="APPROVED");approved.forEach(o=>select.add(new Option((o.business_name||o.name||"Operator")+" · "+o.id,o.id)));if(selectedId&&!approved.some(o=>String(o.id)===String(selectedId)))select.add(new Option("Existing assignment · "+selectedId,selectedId));select.value=selectedId||"";return approved.length}async function openStayEditor(id){const x=adminStays.find(v=>String(v.id)===String(id))||{},f=$("#stayEditForm");f.reset();["id","name","category","destination","location","price_per_night_inr","available_rooms","rating","image_url","description","status"].forEach(k=>{if(f.elements[k])f.elements[k].value=x[k]??(k==="status"?"PUBLISHED":"")});f.elements.amenities_text.value=(x.amenities||[]).join(", ");const select=f.elements.operator_id;select.disabled=false;try{await loadApprovedOperatorOptions(select,x.operator_id||"")}catch(err){select.disabled=true;$("#stayEditStatus").textContent="Unable to load operator assignments: "+err.message;$("#stayEditStatus").className="small text-danger"}modal("stayEditModal").show()}async function saveStay(e){e.preventDefault();const f=e.currentTarget,id=f.elements.id.value,b={},operatorId=String(f.elements.operator_id.value||"").trim();if(!operatorId){$("#stayEditStatus").textContent="Select an operator before saving this property.";$("#stayEditStatus").className="small text-danger";return}new FormData(f).forEach((v,k)=>{if(k!=="id"&&k!=="amenities_text")b[k]=v});b.operator_id=operatorId;["price_per_night_inr","available_rooms"].forEach(k=>b[k]=Number(b[k]||0));b.rating=Number(b.rating||4.7);b.amenities=String(f.elements.amenities_text.value||"").split(",").map(x=>x.trim()).filter(Boolean);b.gallery=[];b.rooms=[];try{await api("/operators/stays"+(id?"/"+encodeURIComponent(id):""),{method:id?"PUT":"POST",body:JSON.stringify(b)});$("#stayEditStatus").textContent="Property saved.";$("#stayEditStatus").className="small text-success";await loadAdminStays();toast("Property saved successfully.")}catch(err){$("#stayEditStatus").textContent=err.message;$("#stayEditStatus").className="small text-danger"}}let adminBusSchedules=[];async function loadAdminBusSchedules(){const el=$("#adminBusSchedules");if(!el)return;el.innerHTML='<tr><td colspan="8">Loading…</td></tr>';try{const d=await api("/buses/schedules?include_pending=true&limit=500");adminBusSchedules=d.buses||[];el.innerHTML=adminBusSchedules.map(x=>'<tr><td>'+esc(x.operator_name||"")+'<div class="small text-muted">'+esc(x.operator_id||"")+'</div></td><td><strong>'+esc(x.origin)+' → '+esc(x.destination)+'</strong><div class="small text-muted">'+esc(x.bus_type)+'</div></td><td>'+esc(x.departure_time)+'</td><td>'+esc(x.arrival_time)+'</td><td>'+money(x.price_inr)+'</td><td>'+Number(x.available_seats||0)+' / '+Number(x.total_seats||0)+'</td><td><span class="admin-table-status '+(x.approval_status==="APPROVED"||x.is_active?"":"pending")+'">'+esc(x.approval_status||(x.is_active?"Active":"Inactive"))+'</span></td><td><div class="d-flex gap-1 flex-wrap"><button class="btn btn-sm btn-outline-secondary" data-edit-bus-schedule="'+esc(x.id)+'">Edit</button><button class="btn btn-sm btn-success" data-approve-bus="'+esc(x.id)+'">Approve</button><button class="btn btn-sm btn-outline-danger" data-reject-bus="'+esc(x.id)+'">Reject</button></div></td></tr>').join("")||'<tr><td colspan="8">No schedules found.</td></tr>'}catch(e){el.innerHTML='<tr><td colspan="8" class="text-danger">'+esc(e.message)+'</td></tr>'}}async function openBusScheduleEditor(id){const x=adminBusSchedules.find(v=>String(v.id)===String(id))||{},f=$("#busScheduleEditForm");f.reset();["id","operator_name","origin","destination","bus_type","departure_time","arrival_time","duration","price_inr","total_seats","available_seats"].forEach(k=>{if(f.elements[k])f.elements[k].value=x[k]??(k==="bus_type"?"AC Sleeper":"")});const select=f.elements.operator_id;select.disabled=false;try{await loadApprovedOperatorOptions(select,x.operator_id||"")}catch(err){select.disabled=true;$("#busScheduleEditStatus").textContent="Unable to load operator assignments: "+err.message;$("#busScheduleEditStatus").className="small text-danger"}f.elements.is_active.value=String(x.is_active!==false);modal("busScheduleEditModal").show()}async function saveBusSchedule(e){e.preventDefault();const f=e.currentTarget,id=f.elements.id.value,b={},operatorId=String(f.elements.operator_id.value||"").trim();if(!operatorId){$("#busScheduleEditStatus").textContent="Select an operator before saving this bus schedule.";$("#busScheduleEditStatus").className="small text-danger";return}new FormData(f).forEach((v,k)=>{if(k!=="id"&&k!=="is_active")b[k]=v});b.operator_id=operatorId;["price_inr","total_seats","available_seats"].forEach(k=>b[k]=Number(b[k]||0));b.is_active=f.elements.is_active.value==="true";try{await api("/buses/schedules",{method:"POST",body:JSON.stringify({...b,id:id||null})});$("#busScheduleEditStatus").textContent="Schedule saved.";$("#busScheduleEditStatus").className="small text-success";await loadAdminBusSchedules();toast("Bus schedule saved.")}catch(err){$("#busScheduleEditStatus").textContent=err.message;$("#busScheduleEditStatus").className="small text-danger"}}async function reviewAdminInventory(kind,id,decision){const label=kind==="stay"?"property":"bus schedule";if(!confirm((decision==="APPROVED"?"Approve ":"Reject ")+label+"?"))return;try{await api("/admin/"+(kind==="stay"?"stays/":"buses/")+encodeURIComponent(id)+"/approval",{method:"POST",body:JSON.stringify({decision})});toast(label+" "+decision.toLowerCase()+".");if(kind==="stay")await loadAdminStays();else await loadAdminBusSchedules()}catch(err){adminAlert("Could not update "+label+": "+err.message,"error")}}async function loadAdminSupport(){const activeToken=state.adminToken;const list=$("#adminSupportList"),detail=$("#adminSupportDetail");if(!list||!detail)return;$("#salesQueue")?.replaceChildren();list.hidden=false;list.innerHTML='<p class="small text-muted">Loading support requests…</p>';try{const filter=$("#adminSupportFilter")?.value||"ALL";const d=await api("/support/threads?status_filter="+encodeURIComponent(filter));const rows=d.threads||[];
 if(!state.adminToken||state.adminToken!==activeToken||filter!==($("#adminSupportFilter")?.value||"ALL"))return;
 const queue=$("#salesQueue");
 list.hidden=!!(queue&&window.RiqBusiness);if(queue)window.RiqBusiness?.pipeline(queue,rows,id=>{openAdminSupport(id);detail.scrollIntoView({block:"start"})},id=>api("/support/threads/"+encodeURIComponent(id),{cache:"no-store"}));
 list.innerHTML=rows.length?rows.map(t=>'<button type="button" class="list-group-item list-group-item-action text-start w-100 mb-2 border rounded" data-admin-support-open="'+esc(t.id)+'"><div class="d-flex justify-content-between gap-2"><strong>'+esc(t.subject||"Support request")+'</strong>'+(t.unread_count>0?'<span class="badge text-bg-warning ms-2">'+Number(t.unread_count)+' unread</span>':'')+'<span class="badge text-bg-light">'+esc(t.status||"OPEN")+'</span></div><div class="small text-muted mt-1">'+esc(t.user_name||t.customer_name||"Customer")+' · '+esc(t.user_email||"")+'</div><div class="small text-muted">'+esc(t.category||"GENERAL")+' · '+Number(t.messages_count||0)+' messages</div></button>').join(""):'<p class="small text-muted">No support requests found.</p>';if(!list.dataset.bound){list.dataset.bound="1";list.addEventListener("click",e=>{const b=e.target.closest("[data-admin-support-open]");if(b)openAdminSupport(b.dataset.adminSupportOpen)})}}catch(e){list.innerHTML='<div class="alert alert-danger mb-2">'+esc(e.message)+'</div><button type="button" class="btn btn-sm btn-outline-secondary" id="retryAdminSupport">Retry support inbox</button>'}}async function openAdminSupport(id){const activeToken=state.adminToken,detail=$("#adminSupportDetail");detail.dataset.ticket=String(id);detail.innerHTML='<div class="text-center py-4"><div class="spinner-border text-warning"></div></div>';try{const d=await api("/support/threads/"+encodeURIComponent(id));if(!activeToken||activeToken!==state.adminToken||detail.dataset.ticket!==String(id))return;const t=d.thread||{},messages=d.messages||[];detail.innerHTML='<div class="d-flex flex-wrap justify-content-between gap-2 align-items-start"><div><div class="eyebrow">CUSTOMER CONVERSATION</div><h5 class="mb-1">'+esc(t.subject||"Support request")+'</h5><div class="small text-muted">'+esc(t.user_name||t.customer_name||"Customer")+' · '+esc(t.user_email||"")+'</div><div class="small text-muted">'+esc(t.category||"GENERAL")+' · '+esc(t.id||id)+'</div></div><span class="badge text-bg-light">'+esc(t.status||"OPEN")+'</span></div><div class="customer-chat-list py-3 my-3" style="max-height:48vh;overflow:auto">'+(messages.length?messages.filter(m=>!(m.is_internal_note&&String(m.message_text||m.body||"").startsWith("RIQ-SALES/1 "))).map(m=>'<div style="white-space:pre-wrap;overflow-wrap:anywhere" class="customer-chat-bubble mb-2 '+(m.is_internal_note?'border border-warning':'')+'"><small>'+esc(m.sender_name||m.sender_role||"User")+' · '+esc(m.sender_role||"")+(m.is_internal_note?' · INTERNAL NOTE':'')+'</small><div>'+esc(m.message_text||m.body||"")+'</div></div>').join(""):'<p class="small text-muted">No messages in this request.</p>')+'</div><form id="adminSupportReplyForm" data-thread-id="'+esc(id)+'"><label class="form-label">Reply to customer</label><textarea class="form-control mb-2" name="message_text" rows="3" required placeholder="Write your response…"></textarea><div class="row g-2 align-items-end"><div class="col-md-5"><label class="form-label small">Update status</label><select class="form-select" name="new_status"><option value="WAITING_FOR_CUSTOMER">Waiting for customer</option><option value="IN_PROGRESS">In progress</option><option value="RESOLVED">Resolved</option><option value="CLOSED">Closed</option><option value="OPEN">Open</option></select></div><div class="col-md-4"><div class="form-check mb-2"><input class="form-check-input" type="checkbox" name="is_internal_note" id="adminSupportInternal"><label class="form-check-label small" for="adminSupportInternal">Internal note only</label></div></div><div class="col-md-3"><button class="btn btn-brand w-100" type="submit">Send reply</button></div></div><div class="small mt-2" id="adminSupportReplyStatus"></div></form>';void acknowledgeSupport(id,messages,false,detail);window.RiqBusiness?.desk(detail,t,messages,async message_text=>{
  if(!state.adminToken||!["ADMIN","SUPERADMIN"].includes(String(state.user?.role).toUpperCase()))throw Error("Admin access required.");
  await api("/support/threads/"+encodeURIComponent(id)+"/reply",{method:"POST",body:JSON.stringify({message_text,is_internal_note:true})});
  window.RiqBusiness.remember(id,message_text);await loadAdminSupport();
 },businessDraft);
 const form=detail.querySelector("#adminSupportReplyForm");form.addEventListener("submit",async e=>{e.preventDefault();const f=new FormData(form),btn=form.querySelector('[type="submit"]');btn.disabled=true;btn.textContent="Sending…";try{await api("/support/threads/"+encodeURIComponent(id)+"/reply",{method:"POST",body:JSON.stringify({message_text:f.get("message_text"),new_status:f.get("new_status"),is_internal_note:f.get("is_internal_note")==="on"})});await openAdminSupport(id);await loadAdminSupport();toast(f.get("is_internal_note")==="on"?"Internal note saved.":"Customer reply sent.")}catch(err){$("#adminSupportReplyStatus").textContent=err.message;$("#adminSupportReplyStatus").className="small text-danger mt-2";btn.disabled=false;btn.textContent="Send reply"}})}catch(e){detail.innerHTML='<div class="alert alert-danger">'+esc(e.message)+'</div>'}}
async function loadAdminCommunity(){const box=$("#adminCommunityPosts");if(!box)return;box.innerHTML='<p class="small text-muted">Loading community posts…</p>';try{const d=await api("/community/posts");const rows=d.posts||[];box.innerHTML=rows.length?'<div class="table-responsive"><table class="table align-middle"><thead><tr><th>Post</th><th>Author</th><th>Destination</th><th>Engagement</th><th>Moderation</th></tr></thead><tbody>'+rows.map(p=>'<tr><td style="min-width:220px"><strong>'+esc(p.caption||"Photo post")+'</strong><div class="small text-muted">'+esc(p.id)+'</div></td><td>'+esc(p.author_name||p.user_id||"Traveler")+'</td><td>'+esc(p.destination_tag||"—")+'</td><td>'+Number(p.likes_count||0)+' likes · '+Number(p.comments_count||0)+' comments</td><td><button class="btn btn-sm btn-outline-danger" data-admin-community-remove="'+esc(p.id)+'">Remove post</button></td></tr>').join("")+'</tbody></table></div>':'<p class="small text-muted mb-0">No published community posts found.</p>'}catch(e){box.innerHTML='<div class="alert alert-danger mb-0">'+esc(e.message)+'</div>'}}async function removeAdminCommunityPost(id){if(!confirm("Remove this community post? Its likes and comments will also be removed."))return;try{await api("/community/posts/"+encodeURIComponent(id),{method:"DELETE"});toast("Community post removed.");await loadAdminCommunity()}catch(e){toast(e.message,"error")}}
let paymentViewVersion=0;
async function loadAdminPayments(){
 const credentialsForm=$("#razorpayCredentialsForm");
 if(credentialsForm&&!credentialsForm.dataset.bound){credentialsForm.dataset.bound="1";credentialsForm.onsubmit=async e=>{
  e.preventDefault();const button=credentialsForm.querySelector("button[type=submit]"),message=$("#razorpayCredentialsFeedback");button.disabled=true;message.textContent="Checking and securely saving credentials…";
  const data=Object.fromEntries(new FormData(credentialsForm));
  try{const result=await api("/admin/payments/razorpay/credentials",{method:"PUT",body:JSON.stringify(data)});credentialsForm.reset();message.textContent=result.checkout_enabled?"Saved securely. Checkout active.":"Saved securely. Activation requested; release safety interlock is still closed.";await loadAdminPayments();}catch(err){credentialsForm.reset();message.textContent=err.message||"Unable to save credentials."}finally{button.disabled=false}
 }}

 const status=$("#adminPaymentStatusFilter")?.value||"ALL";
 $("#adminPaymentRows").innerHTML='<tr><td colspan="6" class="text-muted">Loading read-only transaction history…</td></tr>';
 const version=++paymentViewVersion;
 await Promise.allSettled([(async()=>{const [statusResult]=await Promise.allSettled([api("/admin/payments/razorpay/status")]);if(version!==paymentViewVersion)return;
 if(statusResult.status==="fulfilled"){
  const c=statusResult.value;
  $("#adminRazorpayStatus").innerHTML='<span class="admin-table-status">Razorpay · '+(c.checkout_enabled?"Checkout enabled":"Checkout disabled")+'</span> <span class="text-muted ms-2">Key ID: '+(c.key_id_configured?"configured":"missing")+' · Secret: '+(c.key_secret_configured?"configured":"missing")+' · Webhook: '+(c.webhook_secret_configured?"configured":"missing")+'</span>';
  $("#adminRazorpayNotice").textContent=c.mode==="TEST"?"Test Mode · Approved testers only. No live transactions.":c.notice||"Checkout paused";
  const control=$("#checkoutSwitch");
  control.disabled=!c.checkout_enabled&&!c.can_activate;
  control.textContent=c.checkout_enabled?"Pause checkout":c.can_activate?"Enable checkout":"Checkout paused";
  control.onclick=async()=>{
   control.disabled=true;
   try{
    await api("/admin/payments/razorpay/activation",{method:"PUT",body:JSON.stringify({enabled:!c.checkout_enabled})});
   }catch(error){toast(error.message,"error")}
   await loadAdminPayments();
  };
 }else{$("#adminRazorpayStatus").textContent="Razorpay status unavailable: "+(statusResult.reason?.message||"API error");$("#adminRazorpayNotice").textContent="Checkout remains disabled.";}

})(),
(async()=>{const host=$("#adminRazorpayNotice");if(!host)return;let line=$("#adminPayPurReadiness");if(!line){line=document.createElement("p");line.id="adminPayPurReadiness";line.className="small mt-2";host.after(line)}line.textContent="Checking PayPur…";try{const p=await api("/payments/paypur/readiness",{auth:false,cache:"no-store"});if(version===paymentViewVersion)line.textContent="PayPur · "+(p.checkout_enabled?"Live checkout enabled":p.merchant_configured?"Configured; checkout paused":"Credentials missing")}catch{if(version===paymentViewVersion)line.textContent="PayPur readiness unavailable"}})(),
(async()=>{const [metricsResult]=await Promise.allSettled([api("/admin/payments/metrics")]);if(version!==paymentViewVersion)return;
 if(metricsResult.status==="fulfilled"){
  const m=metricsResult.value;
  const kpis=[["Verified collections",money(m.total_collections_inr||0),"bi-cash-stack"],["Successful orders",m.successful_transactions||0,"bi-check-circle"],["Pending orders",m.pending_payments||0,"bi-hourglass-split"],["Failed orders",m.failed_transactions||0,"bi-exclamation-circle"]];
  $("#adminPaymentMetrics").innerHTML=kpis.map(x=>'<div class="col-6 col-xl-3"><div class="admin-kpi"><i class="bi '+x[2]+'"></i><span>'+x[0]+'</span><strong>'+esc(x[1])+'</strong></div></div>').join("");
 }else{$("#adminPaymentMetrics").innerHTML='<div class="col-12"><div class="alert alert-warning">'+esc(metricsResult.reason?.message||"Payment metrics unavailable")+'</div></div>';}

})(),
(async()=>{const [transactionsResult]=await Promise.allSettled([api("/admin/payments/transactions?limit=250")]);if(version!==paymentViewVersion)return;
 if(transactionsResult.status==="fulfilled"){
  let rows=Array.isArray(transactionsResult.value.transactions)?transactionsResult.value.transactions:[];
  if(status!=="ALL")rows=rows.filter(t=>String(t.status||"").toUpperCase()===status);
  $("#adminPaymentRows").innerHTML=rows.map(t=>{const created=t.created_at?new Date(Number(t.created_at)*1000).toLocaleString():"—";return '<tr><td><strong>'+esc(t.payment_id||t.order_id||"—")+'</strong><small class="d-block text-muted">'+esc(t.gateway||"LEGACY")+' · '+esc(t.order_id||"")+'</small></td><td>'+esc(t.booking_id||"—")+'</td><td>'+esc(t.user_id||"—")+'</td><td>'+money(t.amount_inr||0)+'</td><td><span class="badge text-bg-light">'+esc(String(t.status||"UNKNOWN").replaceAll("_"," "))+'</span></td><td class="small">'+esc(created)+'</td></tr>';}).join("")||'<tr><td colspan="6" class="text-muted">No payment orders found. Historical ledger totals remain available above.</td></tr>';
  for(const [i,row] of rows.entries()){
   if(row.gateway!=="PAYPUR"||row.status!=="REVIEW"||!/^ord_pp_ord_[a-f0-9]{16}$/.test(row.order_id))continue;
   const button=document.createElement("button");
   button.type="button";button.className="btn btn-outline-secondary btn-sm d-block mt-2";button.textContent="Apply cleared bank review";
   button.onclick=async()=>{
    if(!confirm("Apply an independently verified bank credit for this destination pass? This issues an invoice and activates access."))return;
    button.disabled=true;
    try{const reply=await api("/admin/payments/bank-review/"+encodeURIComponent(row.order_id.slice(4)),{method:"POST"});
     if(reply.status!=="BANK_SETTLED")throw Error("Bank review not confirmed.");
     button.textContent="Bank settled · PayPur expired";
    }catch(error){button.disabled=false;toast(error.message||"Bank review unavailable","error")}
   };
   $("#adminPaymentRows").rows[i].cells[4].append(button);
  }
 }else{$("#adminPaymentRows").innerHTML='<tr><td colspan="6" class="text-danger">'+esc(transactionsResult.reason?.message||"Transactions unavailable")+'</td></tr>';}
})()]);
}
async function loadAdminSubscriptions(){
 try{
  const data=await api("/admin/membership-stats");
  const controlsReady=Number(data.membership_admin_control_version||0)>=2;
  state.membershipAdminControlsReady=controlsReady;
  $("#membershipGrantCard")?.classList.toggle("d-none",!controlsReady);
  if(!controlsReady&&$("#adminMembershipStatus"))$("#adminMembershipStatus").textContent="Subscription grants and cancellations will activate after the backend release. Plan editing and existing subscription review are available now.";
  const returnedPlans=data.plans||[];
  const plansById=Object.fromEntries(window.DEFAULT_ITINERARY_PLANS.map(p=>[p.plan_id,p]));
  returnedPlans.forEach(p=>{plansById[p.plan_id]=p});
  const plans=Object.values(plansById);
  const subs=data.subscribers||[],audit=data.audit_logs||[];
  state.membershipPlans=plans;
  $("#adminMembershipPlans").innerHTML=plans.map(p=>'<tr><td><strong>'+esc(p.title||p.plan_id)+'</strong><small class="d-block text-muted">'+esc(p.plan_id)+'</small></td><td>'+money(p.price_inr||0)+'</td><td>'+Number(p.duration_days||0)+' days</td><td><span class="badge text-bg-light">'+(p.is_active?"Active":"Inactive")+'</span></td><td><button class="btn btn-sm btn-outline-primary" data-edit-membership-plan="'+esc(p.plan_id)+'">Edit</button></td></tr>').join("")||'<tr><td colspan="5" class="text-muted">No itinerary plans configured.</td></tr>';
  $("#membershipGrantPlan").innerHTML=plans.filter(p=>p.is_active!==false).map(p=>'<option value="'+esc(p.plan_id)+'">'+esc(p.title)+' · '+money(p.price_inr||0)+'</option>').join("")||'<option value="">No active plans</option>';
  $("#adminSubscribers").innerHTML=subs.map(s=>'<tr><td><code>'+esc(s.user_id)+'</code></td><td>'+esc(s.plan_id)+'</td><td><span class="badge text-bg-light">'+esc(s.status||"—")+'</span></td><td class="small">'+(s.expires_at?esc(new Date(Number(s.expires_at)*1000).toLocaleDateString()):"—")+'</td><td>'+((String(s.status||"").toUpperCase()==="ACTIVE")?(controlsReady?'<button class="btn btn-sm btn-outline-danger" data-cancel-membership="'+esc(s.user_id)+'">Cancel</button>':"Backend update pending"):"—")+'</td></tr>').join("")||'<tr><td colspan="5" class="text-muted">No customer subscriptions recorded yet.</td></tr>';
  $("#adminMembershipAudit").innerHTML=audit.slice(0,12).map(a=>'<div class="border-bottom py-2"><strong>'+esc(a.action||"Activity")+'</strong><span class="text-muted ms-2">'+esc(a.details||"")+'</span><small class="d-block text-muted">'+(a.timestamp?esc(new Date(Number(a.timestamp)*1000).toLocaleString()):"")+'</small></div>').join("")||"No subscription activity recorded.";
 }catch(err){$("#adminMembershipPlans").innerHTML='<tr><td colspan="5" class="text-danger">'+esc(err.message)+'</td></tr>';$("#adminMembershipStatus")&&($("#adminMembershipStatus").textContent=err.message)}
}
function resetMembershipPlanForm(){
 const f=$("#membershipPlanForm");if(!f)return;f.reset();f.elements.plan_id.readOnly=false;f.elements.credits.value=0;f.elements.is_active.checked=true;$("#membershipPlanFormTitle").textContent="Add itinerary plan";$("#membershipPlanStatus").textContent="";
}
function editMembershipPlan(id){
 const p=(state.membershipPlans||[]).find(x=>String(x.plan_id)===String(id));if(!p)return;
 const f=$("#membershipPlanForm");f.elements.plan_id.value=p.plan_id||"";f.elements.plan_id.readOnly=true;f.elements.title.value=p.title||"";f.elements.price_inr.value=Number(p.price_inr||0);f.elements.duration_days.value=Number(p.duration_days||1);f.elements.credits.value=Number(p.credits||0);f.elements.description.value=p.description||"";f.elements.features.value=(p.features||[]).join(", ");f.elements.is_active.checked=p.is_active!==false;$("#membershipPlanFormTitle").textContent="Edit itinerary plan";$("#membershipPlanForm").scrollIntoView({behavior:"smooth",block:"start"});
}
async function saveMembershipPlan(e){
 e.preventDefault();const f=e.currentTarget,planId=f.elements.plan_id.value.trim();
 const body={title:f.elements.title.value.trim(),price_inr:Number(f.elements.price_inr.value),duration_days:Number(f.elements.duration_days.value),credits:Number(f.elements.credits.value),description:f.elements.description.value.trim(),features:f.elements.features.value.split(",").map(x=>x.trim()).filter(Boolean),is_active:!!f.elements.is_active.checked};
 try{await api("/admin/membership-plans/"+encodeURIComponent(planId),{method:"PUT",body:JSON.stringify(body)});$("#membershipPlanStatus").textContent="Subscription plan saved.";$("#membershipPlanStatus").className="small mt-2 text-success";await loadAdminSubscriptions();resetMembershipPlanForm();loadPublicMembershipPlans();$("#membershipPlanStatus").textContent="Subscription plan saved."}
 catch(err){$("#membershipPlanStatus").textContent=err.message;$("#membershipPlanStatus").className="small mt-2 text-danger"}
}
async function grantMembership(e){
 e.preventDefault();if(!state.membershipAdminControlsReady){toast("Subscription grant controls will activate after the backend release.","error");return}const f=e.currentTarget;
 try{await api("/admin/memberships/grant",{method:"POST",body:JSON.stringify({user_id:f.elements.user_id.value.trim(),plan_id:f.elements.plan_id.value,reason:f.elements.reason.value.trim()})});$("#membershipGrantStatus").textContent="Subscription access granted.";$("#membershipGrantStatus").className="small mt-2 text-success";f.reset();await loadAdminSubscriptions()}
 catch(err){$("#membershipGrantStatus").textContent=err.message;$("#membershipGrantStatus").className="small mt-2 text-danger"}
}
async function cancelMembership(userId){
 if(!state.membershipAdminControlsReady){toast("Subscription cancellation controls will activate after the backend release.","error");return}
 if(!confirm("Cancel the active itinerary subscription for this customer?"))return;
 try{await api("/admin/memberships/"+encodeURIComponent(userId)+"/cancel",{method:"POST",body:JSON.stringify({reason:"Cancelled by admin from subscription control centre"})});toast("Subscription cancelled.");await loadAdminSubscriptions()}
 catch(err){toast(err.message,"error")}
}
function refreshPassSelector(){
 const select=$("#dailyDestination");if(!select)return;
 const current=state.passDestination;
 const choices=guideIndex.slice().sort((a,b)=>a.name.localeCompare(b.name));
 if(current&&!choices.some(d=>d.id===current.id))choices.unshift(current);
 select.replaceChildren(new Option("Select a destination",""),...choices.map(d=>new Option([d.name,d.state].filter(Boolean).join(" · "),d.id)));
 select.value=current?.id||"";
 select.onchange=()=>{
  const destination=choices.find(d=>d.id===select.value);
  state.passDestination=destination?{id:destination.id,name:destination.name}:null;
  state.passOrder=null;
  const url=new URL(location.href);
  for(const [k,v] of Object.entries({pass_destination:destination?.id,pass_name:destination?.name})){
   if(v)url.searchParams.set(k,v);else url.searchParams.delete(k);
  }
  history.replaceState(null,"",url);
  renderPublicMembershipPlans(state.publicMembershipPlans);
  $("#dailyDestination")?.focus({preventScroll:true});
 };
}
function renderPublicMembershipPlans(plans){
 const box=$("#itineraryPlanCards");if(!box)return;
 box.innerHTML=plans.filter(p=>p.is_active!==false).map(p=>{
  const days=Number(p.duration_days),title=p.title||"Itinerary pass",daily=p.plan_id==="plan_daily",target=state.passDestination;
  return '<div class="col-12 col-sm-6 col-xl-3"><article class="package-card h-100 p-4 d-flex flex-column"><div class="eyebrow">'+esc(days===1?"1 day":days+" days")+'</div><h4>'+esc(title)+'</h4><div class="display-6 fw-bold my-3">'+money(p.price_inr)+'</div><p>'+(p.plan_id==='plan_daily'?(target?'Unlock '+esc(target.name)+' for 24 hours.':'Choose one destination for 24 hours.'):'Full catalogue access for '+days+' days.')+' Attractions, stays, food, transport and day plans. Overview and budget are free. Travel costs are separate.</p>'+(daily?'<label class="mb-3">Your destination<select class="form-select" id="dailyDestination"></select></label>':"")+'<button type="button" class="btn btn-brand mt-auto" data-membership-plan="'+esc(p.plan_id)+'" '+(state.membershipCheckoutEnabled?'':'disabled')+'>'+(state.membershipCheckoutEnabled?(daily&&!target?'Choose a destination':'Buy pass'):'Purchase paused')+'</button>'+(daily?'<a class="g-plan-select" href="/#explore">'+(target?'Change destination':'Explore destinations')+'</a>':"")+'</article></div>';
 }).join("")||'<p>No passes are available right now.</p>';refreshPassSelector();
}
let planRequest=0;
async function loadPublicMembershipPlans(){
 const box=$("#itineraryPlanCards"),status=$("#itineraryPlanStatus");if(!box)return;
 const version=++planRequest;
 state.membershipCheckoutEnabled=false;
 state.publicMembershipPlans=[];
 box.replaceChildren();
 status.textContent="Checking available passes…";
 try{
  const [data,ready,scope]=await Promise.all([api("/payments/memberships/plans",{auth:false,cache:"no-store"}),loadPaymentReadiness(),state.passDestination?.id?api("/destinations/guides/public/"+encodeURIComponent(state.passDestination.id),{auth:false,cache:"no-store"}).catch(()=>null):Promise.resolve(null)]);
  if(version!==planRequest)return;
  if(state.passDestination?.id){const d=scope?.destination;state.passDestination=d?.id&&d?.name?{id:d.id,name:d.name}:null;}
  if(!(data.catalog_version>=2)||!Array.isArray(data.plans))throw new Error();
  const plans=data.plans.filter(p=>p.plan_id&&p.title&&p.is_active!==false&&p.is_active!==0&&Number.isSafeInteger(p.price_inr)&&p.price_inr>0&&Number.isSafeInteger(p.duration_days)&&p.duration_days>0);
  state.publicMembershipPlans=plans;
  state.membershipCheckoutEnabled=ready===true;
  renderPublicMembershipPlans(plans);
  status.textContent=!plans.length?"":ready?(state.paymentReadiness.mode==="TEST"?"Razorpay Test Mode · No real charge or travel entitlement.":"Pay securely with "+(state.paymentReadiness.gateway==="PAYPUR"?"PayPur":"Razorpay")+". Renew by purchasing another pass."):ready===null?"Could not verify checkout. Purchases are paused.":"Online purchases are paused. Existing pass holders can still sign in.";
 }catch{
  if(version!==planRequest)return;
  status.textContent="Cannot load pass prices right now.";
  const retry=document.createElement("button");
  retry.type="button";retry.className="btn btn-outline-brand";retry.textContent="Retry";
  retry.onclick=loadPublicMembershipPlans;box.append(retry);
 }
}
async function startMembershipCheckout(planId,button=null){
 const plan=(state.publicMembershipPlans||[]).find(p=>String(p.plan_id)===String(planId));
 if(!plan)return;
 const status=$("#itineraryPlanStatus");
 const target=planId==="plan_daily"?state.passDestination:null;
 if(planId==="plan_daily"&&!target?.id){toast("Choose your destination for your 24-hour pass.");$("#dailyDestination")?.focus();return}
 if(!state.user){state.pendingPassPlan=planId;authOpen();toast("Sign in or create an account before purchasing an itinerary pass.");return}
 if(state.buyingPass||!state.token)return;
 state.buyingPass=true;
 const originalLabel=button?.textContent;
 if(button){button.disabled=true;button.textContent="Opening payment…";button.setAttribute("aria-busy","true");}
 status.textContent="Preparing your secure payment…";
 try{
  // The rendered card already states its exact price and destination. Reuse only
  // a recent positive readiness response; initiation always revalidates server-side.
  const checked=Number(state.paymentReadyCheckedAt||0),age=Date.now()-checked;
  const recentlyReady=state.membershipCheckoutEnabled===true&&state.paymentReady===true&&state.paymentReadiness?.gateway==="PAYPUR"&&state.paymentReadiness.mode==="ACTIVE"&&state.paymentReadiness.checkout_enabled===true&&state.paymentReadiness.merchant_configured===true&&age>=0&&age<30000;
  if(!recentlyReady&&!await loadPaymentReadiness())throw new Error("Checkout is paused.");
  const key=JSON.stringify([state.user.id||state.user.user_id,planId,plan.price_inr,plan.duration_days,target?.id||""]);
  if(state.passOrder?.key!==key){
   status.textContent="Creating your reservation…";
   const booking=await customerPost("/bookings",{category:"MEMBERSHIP",item_id:planId,sub_item_id:target?.id||"",item_title:plan.title,amount_paid_inr:plan.price_inr,guest_name:state.user.full_name||state.user.name||"Traveller",operator_id:"platform_roamingiq",date:localDateKey(),payment_mode:"UNPAID"});
   if(!booking.booking_id)throw new Error("Unable to confirm your pass order.");
   state.passOrder={key,id:booking.booking_id,amount_paid_inr:booking.amount_paid_inr};
  }
  status.textContent="Connecting to PayPur…";
  checkBookingPrice(state.passOrder,plan.price_inr);
  if((await checkoutBooking(state.passOrder.id,plan.price_inr))?.redirecting)return;
  state.passOrder=null;status.textContent="Payment verified. View your pass in your account.";
 }catch(e){status.textContent=e.message;toast(e.message||"Checkout unavailable. Check your booking before retrying.","error")}finally{state.buyingPass=false;if(button){button.disabled=state.membershipCheckoutEnabled!==true;button.textContent=originalLabel;button.removeAttribute("aria-busy");}}
}
async function openCustomTripRequest(kind=""){
 if(!state.user||!state.token){state.pendingQuote={kind};authOpen();toast("Sign in to request your free quote.");return}
 modal("accountModal").show();openNewCustomerSupport();
 const form=$("#customerSupportCreate");
 if(form){form.elements.category.value="CUSTOM_TRIP";form.elements.subject.value="Custom trip";}
 if(form)window.RiqBusiness?.intake(form,$("#destinationSearch")?.value||$("#aiDestination")?.value||"",kind);
 if(form)window.RiqBusiness?.guide(form,async()=>{
  const rows=normalizePackageResponse(await publicTrips(new URLSearchParams({limit:"60"})));
  return rows.filter(p=>!state.hideGroup||!(p.is_group_booking??(Number(p.max_group_size)>1)));
 });
}
function syncAdminJump(){
 const jump=$("#adminJump");if(!jump)return;
 const buttons=$$(".admin-nav[data-admin-tab]").filter(b=>!b.hidden&&!b.classList.contains("d-none"));
 jump.replaceChildren(...buttons.map(b=>new Option(b.textContent.trim(),b.dataset.adminTab,false,b.classList.contains("active"))));
}
function adminTab(name){
 const jump=$("#adminJump");if(jump)jump.value=name;
 const layout=$("#adminModal .admin-layout");if(layout)layout.scrollTop=0;
 if(name==="overview")loadAdminOverview();if(name==="destinations"){loadAdminDestinations();loadAttractionPhotos()}if(name==="custom-requests")loadAdminCustomRequests();if(name==="ai-knowledge")loadAdminKnowledge();if(name==="ai-config")loadAdminAiConfig();if(name==="ai-engine")loadAdminAiEngine();if(name==="reports")loadAdminReports();if(name==="website")loadAdminWebsite();const adminMain=$("#adminModal .admin-main");if(adminMain)adminMain.scrollTop=0;const adminModal=$("#adminModal");if(adminModal)adminModal.scrollTop=0;$$(".admin-nav[data-admin-tab]").forEach(b=>b.classList.toggle("active",b.dataset.adminTab===name));$$(".admin-pane").forEach(p=>p.classList.toggle("active",p.id==="admin-"+name));if(name==="branding")loadAdminBranding();if(name==="ads")loadAdminBranding();if(name==="packages")loadAdminPackages();if(name==="activities")loadAdminActivities();if(name==="stays")loadAdminStays();if(name==="transport")loadAdminBusSchedules();if(name==="bookings")loadAdminBookings();if(name==="payments")loadAdminPayments();if(name==="subscriptions")loadAdminSubscriptions();if(name==="support")loadAdminSupport();if(name==="community")loadAdminCommunity();if(name==="customers")loadAdminUsers();if(name==="operators")loadAdminOperators();if(name==="operator-applications")loadAdminOperatorApplications();if(name==="staff")loadAdminStaff();if(name==="settings")loadAdminSettings();if(name==="health")loadHealth();if(name==="rbac")loadAdminRbac()}
function adminAlert(message,type="success"){const el=$("#adminAlert");el.className="alert alert-"+(type==="error"?"danger":"success");el.textContent=message;el.classList.remove("d-none");setTimeout(()=>el.classList.add("d-none"),5000)}
let websiteView=0;
function showModuleSummary(){
 const host=$("#websiteVisibility");
 if(!host)return;
 const b=state.websiteBrand,services=state.websiteServices;
 if(!b||!services){host.textContent="See published services above for availability.";return}
 const sections=b.homepage_sections||[],visible=k=>!sections.length||sections.includes(k);
 const flags=[
  ["Packages",services.packages&&b.website_packages_enabled!==false&&visible("packages")],
  ["Group packages",services.group&&services.packages&&b.website_group_packages_enabled!==false&&b.website_packages_enabled!==false&&visible("packages")],
  ["Activities",services.activities&&b.website_activities_enabled!==false&&visible("activities")],
  ["AI planner",b.website_ai_search_enabled!==false&&(visible("ai_search")||visible("ai-planner"))],
  ["Search",b.website_search_enabled!==false],["Itinerary passes",visible("itinerary_plans")]];
 host.innerHTML=flags.map(([label,on])=>'<span class="badge '+(on?'text-bg-success':'text-bg-secondary')+'">'+label+' · '+(on?'On':'Off')+'</span>').join("");
}
async function loadAdminWebsite(){
 const version=++websiteView,host=$("#adminWebsiteSnapshot");if(!host)return;
 state.websiteBrand=null;state.websiteServices=null;
 host.innerHTML='<div class="row g-3">'+[["packages","Packages"],["activities","Activities"],["branding","Homepage sections"]].map(([key,title])=>'<div class="col-12 col-lg-4"><h6>'+title+'</h6><div class="d-flex flex-wrap gap-2 mb-2" role="status" id="web_'+key+'">Loading…</div><button class="btn btn-outline-dark btn-sm" data-admin-tab-link="'+key+'">Manage '+title.toLowerCase()+'</button></div>').join("")+'</div>';
 const show=async(key,path,read)=>{
  const cell=$("#web_"+key);
  try{
   const result=await api(path);
   if(version!==websiteView)return;
   if(key==="branding"){
    if(!result.branding)throw Error();
    state.websiteBrand=result.branding;
    cell.innerHTML='<div id="websiteVisibility" class="d-flex flex-wrap gap-2"></div>';
    showModuleSummary();return;
   }
   const rows=read(result);
   const count=status=>rows.filter(r=>String(r.status).toUpperCase()===status).length;
   cell.textContent=count("PUBLISHED")+" published · "+count("DRAFT")+" drafts · "+rows.length+" loaded";
  }catch(err){if(version===websiteView)cell.textContent=err.status===403?"Access required":"Unavailable. Refresh live data to retry."}
 };
 await Promise.allSettled([loadModulePanel(),show("packages","/packages?include_all_status=true&limit=200",normalizePackageResponse),show("activities","/activities?include_all_status=true&limit=300",d=>Array.isArray(d)?d:d.activities||d.items),show("branding","/admin/branding")]);
}
async function loadAdminOverview(){
 const metricsHost=$("#adminKpis"),bookingsHost=$("#overviewBookings"),healthHost=$("#overviewHealth");
 if(metricsHost)metricsHost.innerHTML='<div class="col-12 small text-muted" role="status">Loading business metrics…</div>';
 if(bookingsHost)bookingsHost.innerHTML='<p class="small text-muted" role="status">Loading recent bookings…</p>';
 if(healthHost)healthHost.innerHTML='<p class="small text-muted" role="status">Checking platform health…</p>';
 const bounded=(promise,label)=>Promise.race([promise,new Promise((_,reject)=>setTimeout(()=>reject(new Error(label+" timed out after 18 seconds. Retry when the API is responsive.")),18000))]);
 // Update each dashboard card as its own request completes; a slow aggregate report
 // must never hold the health panel or recent bookings in a loading state.
 const summaryRequest=api("/admin/dashboard/summary").catch(error=>{if(/404|not found|no route/i.test(String(error.message||"")))return api("/admin/reports");throw error});
 const reportsTask=bounded(summaryRequest,"Business metrics").then(value=>{
  if(!metricsHost)return;const r=value.stats||value;legacyBookings=r.summary_source==="read_only_database_aggregates"&&r.pending_bookings===undefined;
  const kpis=[["Customers",r.total_registered_users??r.total_users??r.total_customers??"—","bi-people"],["Bookings",r.total_bookings_count??r.total_bookings??"—","bi-ticket-perforated"],["Confirmed trips",r.confirmed_bookings_count??r.confirmed_bookings??"—","bi-check2-circle"],["Live Razorpay captures",r.live_paise==null?"—":money(r.live_paise/100),"bi-cash-stack"],["Pending bookings",r.pending_bookings??"—","bi-clock"],["Active passes",r.active_passes??"—","bi-calendar"],["Published packages",r.published_packages??"—","bi-box"],["Published activities",r.published_activities??"—","bi-compass"],["Open support threads",r.open_threads??"—","bi-chat"],["Failed orders",r.failed_orders??"—","bi-exclamation-circle"],["Registered operators",r.registered_operators??"—","bi-shop"],["Approved partners",r.active_verified_operators??r.total_operators??r.total_ops??"—","bi-shop"]];
  metricsHost.innerHTML=kpis.map(x=>'<div class="col-6 col-xl-3"><div class="admin-kpi"><i class="bi '+x[2]+'"></i><span>'+x[0]+'</span><strong>'+esc(x[1])+'</strong></div></div>').join("");
 }).catch(error=>{if(metricsHost)metricsHost.innerHTML='<div class="col-12"><div class="alert alert-warning mb-0">Business metrics unavailable: '+esc(error.message)+' <button type="button" class="btn btn-sm btn-outline-dark ms-2" id="retryAdminOverview">Retry</button></div></div>'});
 const bookingsTask=bounded(api("/admin/bookings?limit=8"),"Recent bookings").then(value=>{
  if(!bookingsHost)return;const rows=Array.isArray(value)?value:(value.bookings||[]);
  bookingsHost.innerHTML=rows.slice(0,6).map(b=>'<div class="d-flex justify-content-between border-bottom py-2 gap-3 small"><span><strong>'+esc(b.item_title||"Trip")+'</strong><small class="d-block text-muted">'+esc(b.reference_number||b.id)+'</small></span><span>'+money(b.amount_paid_inr)+'</span></div>').join("")||'<p class="text-muted small">No booking records returned.</p>';
 }).catch(error=>{if(bookingsHost)bookingsHost.innerHTML='<div class="small text-danger">Bookings unavailable: '+esc(error.message)+'</div>'});
 const healthTask=bounded(api("/admin/status"),"Platform health").then(status=>{
  if(healthHost)healthHost.innerHTML='<div class="mb-2"><span class="admin-table-status">API connected</span></div><div>Environment: <strong>'+esc(status.environment||"unknown")+'</strong></div><div>Database: <strong>'+esc(status.database?.status||status.database?.engine||"See diagnostics")+'</strong></div><div class="small text-muted mt-2">Live platform status. No sample data is generated.</div>';
 }).catch(error=>{if(healthHost)healthHost.innerHTML='<div class="text-danger">Platform status unavailable: '+esc(error.message)+' <button type="button" class="btn btn-sm btn-outline-dark ms-2" id="retryAdminOverview">Retry</button></div>'});
 await Promise.allSettled([reportsTask,bookingsTask,healthTask]);
}
async function loadAdminBranding(){const editor=$("#brandingForm");if(Number(editor.dataset.uploads)>0)return;editor.dataset.ready="";for(const el of editor.elements)if(el.id!=="brandReload")el.disabled=true;$("#brandSaveStatus").textContent="Loading saved branding…";try{const d=await api("/admin/branding");window.RIAppearance?.studio(api,d.branding);if(!d.branding||!Object.keys(d.branding).length)throw Error("No saved branding returned.");const b=d.branding;const f=$("#brandingForm");Object.keys(b).forEach(k=>{const el=f.elements[k];if(el)el.value=b[k]??""});["website_packages_enabled","website_group_packages_enabled","website_activities_enabled","website_ai_search_enabled","website_search_enabled"].forEach(k=>{if(f.elements[k])f.elements[k].checked=b[k]===undefined?["website_packages_enabled","website_group_packages_enabled","website_activities_enabled","website_ai_search_enabled","website_search_enabled"].includes(k):!!b[k]});const homepageSections=new Set((b.homepage_sections||[]).map(x=>String(x||"").trim()));const sectionMap={itinerary_plans:"itinerary_plans",how_it_works:"how-it-works",experiences:"experiences",explore:"explore",partners:"partners",app:"app",contact:"contact"};Object.entries(sectionMap).forEach(([key,id])=>{const el=f.elements["website_section_"+key];if(el)el.checked=!homepageSections.size||homepageSections.has(id)});if(homepageSections.size)for(const key of ["packages","activities","ai_search"]){
 const toggle=f.elements["website_"+key+"_enabled"];if(toggle)toggle.checked=toggle.checked&&(homepageSections.has(key)||(key==="ai_search"&&homepageSections.has("ai-planner")));
 }
 f.dataset.finder=b.website_hotel_discovery_enabled===true?"on":"off";
 if(f.elements.website_hotel_discovery_enabled)f.elements.website_hotel_discovery_enabled.checked=b.website_hotel_discovery_enabled===true;
 if(f.elements.homepage_sections)f.elements.homepage_sections.value=(b.homepage_sections||[]).join(", ");const ads=$("#adsForm");["google_ads_enabled","google_ads_consent_required"].forEach(k=>{if(ads.elements[k])ads.elements[k].checked=!!b[k]});["google_ads_client_id","google_ads_slot_home","google_ads_slot_packages","google_ads_slot_content","google_ads_slot_footer"].forEach(k=>{if(ads.elements[k])ads.elements[k].value=b[k]||""});updateAdsPreview(b);for(const el of editor.elements)el.disabled=false;editor.dataset.ready="yes";$("#brandSaveStatus").textContent=""}catch(e){$("#brandSaveStatus").textContent=e.message;$("#brandSaveStatus").className="small text-danger"}}
async function verifyFinder(preview){
 const endpoint=preview?"/admin/accommodation-directory/preview":"/hotel-discovery";
 const status=$("#brandSaveStatus");
 async function read(city,filters=""){
  status.textContent=(preview?"Previewing ":"Checking live search for ")+city+"…";
  const d=await api(endpoint+"?q="+encodeURIComponent(city)+"&limit=5"+filters,{auth:true,cache:"no-store",timeoutMs:15000});
  if(!Array.isArray(d.results)||!d.results.length||d.results.some(r=>r.booking_supported!==false||r.price_inr!==null||r.available_rooms!==null||r.availability_state!=="NOT_VERIFIED"||!Number.isFinite(r.latitude)||!Number.isFinite(r.longitude)||Math.abs(r.latitude)>90||Math.abs(r.longitude)>180))throw Error("Hotel listing checks failed for "+city);
  return d.results;
 }
 const keys=new Set();
 for(const city of ["Pune","Beed","Goa","Mumbai","Delhi","Bengaluru"]){
  const rows=await read(city);
  if(city==="Pune")rows.forEach(r=>keys.add(r.source+":"+r.source_id));
 }
 const next=await read("Pune","&offset=5");
 if(next.some(r=>keys.has(r.source+":"+r.source_id)))throw Error("Duplicate hotel page.");
 const hotels=await read("Goa","&source=overture&category=hotel");
 if(hotels.some(r=>r.source!=="overture"||!r.planning_budget)||!hotels.some(r=>r.phone||r.website))throw Error("Contact or budget checks failed.");
 for(const [place,id] of [["JW Marriott Pune","way/211082516"],["Four Points by Sheraton Delhi","way/1211582154"]]){
  const rows=await read(place,"&source=osm");
  if(!rows.some(r=>r.source==="osm"&&r.source_id===id&&r.photo?.image_url&&r.photo.license_url))throw Error("Reviewed photo unavailable for "+place);
 }
}
async function saveCheckedBranding(b,f){
 const key="website_hotel_discovery_enabled",enabling=b[key]&&f.dataset.finder!=="on";
 const put=body=>api("/admin/branding",{method:"PUT",body:JSON.stringify(body)});
 if(!enabling)return put(b);
 await verifyFinder(true);
 try{
  const saved=await put(b);
  if(saved.branding?.[key]!==true||saved.branding.website_hotels_enabled||saved.branding.website_stays_enabled)throw Error("Discovery-only configuration was not applied.");
  await verifyFinder(false);
  return saved;
 }catch(error){
  try{
   const reverted=await put({[key]:false,website_hotels_enabled:false,website_stays_enabled:false});
   if(reverted.branding?.[key]!==false)throw Error();
   f.elements[key].checked=false;f.dataset.finder="off";setBranding(reverted.branding);
  }catch{throw Error("Hotel discovery rollback could not be confirmed. Disable it in Branding and verify immediately.")}
  throw Error("Hotel discovery disabled. "+error.message);
 }
}
async function saveBranding(e){e.preventDefault();if(e.currentTarget.dataset.ready!=="yes")return;const f=e.currentTarget,b={};new FormData(f).forEach((v,k)=>b[k]=v);["primary_color_hex","secondary_color_hex","background_color_hex","card_color_hex"].forEach(k=>{b[k]=f.elements[k].value});b.homepage_sections=String(f.elements.homepage_sections.value).split(",").map(x=>x.trim()).filter(Boolean);const sectionMap={itinerary_plans:"itinerary_plans",how_it_works:"how-it-works",experiences:"experiences",explore:"explore",partners:"partners",app:"app",contact:"contact"};const selectedSections=new Set(b.homepage_sections);
 for(const [key,id] of [["packages","packages"],["activities","activities"],["ai_search","ai_search"]]){
  if(f.elements["website_"+key+"_enabled"].checked)selectedSections.add(id);else selectedSections.delete(id);
 }
 selectedSections.delete("ai-planner");selectedSections.delete("none");Object.entries(sectionMap).forEach(([key,id])=>{if(f.elements["website_section_"+key]?.checked)selectedSections.add(id);else selectedSections.delete(id)});b.homepage_sections=selectedSections.size?Array.from(selectedSections):["none"];b.website_hotel_discovery_enabled=!!f.elements.website_hotel_discovery_enabled?.checked;["website_packages_enabled","website_group_packages_enabled","website_activities_enabled","website_ai_search_enabled","website_search_enabled","website_bus_enabled","website_stays_enabled","website_train_enabled","website_flights_enabled","website_hotels_enabled","website_hostels_enabled"].forEach(k=>b[k]=!!f.elements[k]?.checked);["website_bus_enabled","website_stays_enabled","website_train_enabled","website_flights_enabled","website_hotels_enabled","website_hostels_enabled"].forEach(k=>b[k]=false);if(f.dataset.saving)return;f.dataset.saving="yes";try{const d=await saveCheckedBranding(b,f);f.dataset.finder=d.branding?.website_hotel_discovery_enabled?"on":"off";setBranding(d.branding||b);const frame=$("#adminWebsiteFrame");if(frame?.hasAttribute("src"))frame.src="/?previewRefresh="+Date.now();$("#brandSaveStatus").textContent="Saved to shared platform branding.";$("#brandSaveStatus").className="small text-success";toast("Brand settings saved.")}catch(err){$("#brandSaveStatus").textContent=err.message;$("#brandSaveStatus").className="small text-danger"}finally{delete f.dataset.saving}}
function updateAdsPreview(b){const enabled=!!b.google_ads_enabled;$("#adsPreview").innerHTML=enabled?'<span class="admin-table-status">Enabled in configuration</span><p class="mt-2 mb-0">Publisher: '+esc(b.google_ads_client_id||"Not configured")+'</p><p class="small text-muted">Live rendering also requires valid AdSense account approval and ad slot IDs.</p>':'<span class="text-muted">Ads are currently disabled.</span>'}
async function saveAds(e){e.preventDefault();const f=e.currentTarget,b={};["google_ads_enabled","google_ads_consent_required"].forEach(k=>b[k]=f.elements[k].checked);["google_ads_client_id","google_ads_slot_home","google_ads_slot_packages","google_ads_slot_content","google_ads_slot_footer"].forEach(k=>b[k]=f.elements[k].value.trim());try{await api("/admin/branding",{method:"PUT",body:JSON.stringify(b)});Object.assign(state.branding,b);updateAdsPreview(state.branding);$("#adsSaveStatus").textContent="Advertising settings saved.";$("#adsSaveStatus").className="small text-success";renderAds()}catch(e){$("#adsSaveStatus").textContent=e.message;$("#adsSaveStatus").className="small text-danger"}}
function renderAds(){
 const b=state.branding||{},client=String(b.google_ads_client_id||"");
 const consentOk=!b.google_ads_consent_required||state.adsAccepted;
 const validClient=/^ca-pub-\d+$/.test(client),enabled=!!b.google_ads_enabled&&validClient&&consentOk;
 $$("[data-ad-slot]").forEach(w=>{
  const slot=b["google_ads_slot_"+w.dataset.adSlot],target=w.querySelector(".ad-slot");
  w.classList.toggle("d-none",!enabled||!slot||!target);
  if(!enabled||!slot||!target||target.dataset.loaded)return;
  target.innerHTML='<ins class="adsbygoogle" style="display:block" data-ad-client="'+esc(client)+'" data-ad-slot="'+esc(slot)+'" data-ad-format="auto" data-full-width-responsive="true"></ins>';
  target.dataset.loaded="true";
  try{(window.adsbygoogle=window.adsbygoogle||[]).push({})}catch(e){console.warn(e)}
 });
 if(!enabled)return;
 if(!document.querySelector('script[data-adsense]')){
  const s=document.createElement("script");s.async=true;s.crossOrigin="anonymous";s.dataset.adsense="true";s.src="https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js?client="+encodeURIComponent(client);document.head.appendChild(s);
 }
}
function openPackageDepartureManager(packageId){
 const p=state.adminPackages.find(x=>String(x.id)===String(packageId));if(!p)return;
 $("#packageDepartureTitle").textContent=(p.title||"Package")+" · departures";
 const rows=Array.isArray(p.departures)?p.departures:[];
 $("#packageDepartureRows").innerHTML=rows.map(d=>'<form class="admin-card mb-3 package-departure-row" data-departure-id="'+esc(d.id)+'" data-package-id="'+esc(p.id)+'"><div class="row g-2 align-items-end"><div class="col-md-4"><label class="form-label small">Departure date</label><input class="form-control" type="date" name="departure_date" value="'+esc(d.departure_date||"")+'" required></div><div class="col-md-3"><label class="form-label small">Total capacity</label><input class="form-control" type="number" name="total_capacity" min="0" max="100" value="'+Number(d.total_capacity||0)+'" required></div><div class="col-md-3"><label class="form-label small">Status</label><select class="form-select" name="status">'+["PENDING_CONFIRMATION","AVAILABLE","SOLD_OUT","CANCELLED"].map(s=>'<option value="'+s+'" '+(String(d.status||"").toUpperCase()===s?"selected":"")+'>'+s.replaceAll("_"," ")+'</option>').join("")+'</select></div><div class="col-md-2"><button class="btn btn-brand w-100" type="submit">Save</button></div></div><div class="small text-muted mt-2">Currently available: '+Number(d.available_slots||0)+' · departure ID: '+esc(d.id)+'</div><div class="small mt-1" data-departure-status></div></form>').join("")||'<div class="alert alert-light">No departures have been created for this package yet. Add a departure date in the package editor first.</div>';
 modal("packageDepartureModal").show();
}
async function savePackageDeparture(form){
 const id=form.dataset.departureId,packageId=form.dataset.packageId,fd=new FormData(form),btn=form.querySelector('[type="submit"]'),status=form.querySelector("[data-departure-status]");
 const payload={departure_date:String(fd.get("departure_date")||""),total_capacity:Number(fd.get("total_capacity")),status:String(fd.get("status")||"")};
 if(!payload.departure_date||!Number.isInteger(payload.total_capacity)||payload.total_capacity<0){status.textContent="Enter a valid date and whole-number capacity.";status.className="small mt-1 text-danger";return}
 btn.disabled=true;status.textContent="Saving…";status.className="small mt-1 text-muted";
 try{await api("/packages/"+encodeURIComponent(packageId)+"/departures/"+encodeURIComponent(id),{method:"PUT",body:JSON.stringify(payload)});status.textContent="Saved. Inventory recalculated against active bookings.";status.className="small mt-1 text-success";await loadAdminPackages();await loadPackages();openPackageDepartureManager(packageId)}catch(err){status.textContent=err.message;status.className="small mt-1 text-danger"}finally{btn.disabled=false}
}
async function loadAdminPackages(){try{const d=await api("/packages?include_all_status=true&limit=200");state.adminPackages=Array.isArray(d)?d:(d.packages||[]);window.RiqBusiness?.workshop($("#salesWorkshop"),state.adminPackages,businessDraft);loadAdminLaunchReadiness().catch(err=>console.warn('Launch readiness check unavailable',err));const packageSelect=$("#adminPackageServicePackage");if(packageSelect){const previous=packageSelect.value;packageSelect.innerHTML='<option value="">Select package</option>'+state.adminPackages.map(p=>'<option value="'+esc(p.id)+'">'+esc(p.title+" · "+p.destination+" · "+p.status)+'</option>').join("");if(previous)packageSelect.value=previous;}$("#adminPackages").innerHTML=state.adminPackages.map(p=>'<tr><td><strong>'+esc(p.title)+'</strong><div class="small text-muted">'+esc(p.id)+'</div></td><td>'+esc(p.destination)+'</td><td>'+money(p.price_inr)+'</td><td><span class="admin-table-status '+(p.status==="PUBLISHED"?"":"pending")+'">'+esc(p.status)+'</span></td><td><div class="d-flex gap-1"><button class="btn btn-sm btn-outline-secondary" data-edit-package="'+esc(p.id)+'">Edit</button><button class="btn btn-sm btn-outline-primary" data-manage-departures="'+esc(p.id)+'">Departures</button>'+(p.status!=="ARCHIVED"?'<button class="btn btn-sm btn-outline-danger" data-archive-package="'+esc(p.id)+'">Archive</button>':"")+'</div></td></tr>').join("")||'<tr><td colspan="5">No packages found.</td></tr>'}catch(e){$("#adminPackages").innerHTML='<tr><td colspan="5" class="text-danger">'+esc(e.message)+'</td></tr>'}}
async function loadAdminLaunchReadiness(){
 const box=$("#packageReadinessSummary");if(!box)return;
 const packages=Array.isArray(state.adminPackages)?state.adminPackages:[];
 const published=packages.filter(p=>String(p.status||"").toUpperCase()==="PUBLISHED");
 const today=localDateKey();
 const missingImages=published.filter(p=>!String(p.cover_image_url||"").trim()).length;
 box.innerHTML='<div class="col-12 small text-muted">Checking activities, approved partners and payment gateway…</div>';
 const results=await Promise.allSettled([
  api("/activities?include_all_status=true&limit=300"),
  api("/payments/paypur/readiness",{auth:false,cache:"no-store"}),
  api("/admin/operators")
 ]);
 const activities=results[0].status==="fulfilled"?(results[0].value.activities||results[0].value.items||[]):null;
 const publishedActivities=activities?activities.filter(x=>String(x.status||"").toUpperCase()==="PUBLISHED"):null;
 const payment=results[1].status==="fulfilled"?results[1].value:null;
 const operatorPayload=results[2].status==="fulfilled"?results[2].value:null;
 const operators=operatorPayload?(Array.isArray(operatorPayload)?operatorPayload:(operatorPayload.operators||operatorPayload.items||[])):null;
 const approvedOperators=operators?operators.filter(x=>["APPROVED","ACTIVE"].includes(String(x.status||"").toUpperCase())):null;
 const approvedIds=new Set((approvedOperators||[]).map(x=>String(x.id||"").trim()).filter(Boolean));
 const hasOwner=p=>String(p.operator_name||"").trim().toLowerCase()==="roamingiq official"||approvedIds.has(String(p.operator_id||"").trim());
 const ownerCheckAvailable=operators!==null;
 const unassigned=ownerCheckAvailable?published.filter(p=>!hasOwner(p)).length:null;
 const futureBookable=published.filter(p=>hasOwner(p)&&(Array.isArray(p.departures)?p.departures:[]).some(d=>String(d.departure_date||"")>=today&&String(d.status||"AVAILABLE").toUpperCase()==="AVAILABLE"&&Number(d.available_slots||0)>0));
 const paymentReady=payment?.gateway==="PAYPUR"&&payment.mode==="ACTIVE"&&payment.merchant_configured===true&&payment.checkout_enabled===true;
 const cells=[
  ["Published packages",published.length+" / "+packages.length],
  ["Packages bookable by date and owner",futureBookable.length+" / "+published.length],
  ["Published activities",publishedActivities===null?"Unavailable":String(publishedActivities.length)],
  ["Approved operators",approvedOperators===null?"Unavailable":String(approvedOperators.length)],
  ["Published packages without valid owner",unassigned===null?"Unverified":String(unassigned)],
  ["Package images missing",String(missingImages)],
  ["Online payments",paymentReady?"Gateway ready":"Disabled / credentials missing"]
 ];
 box.innerHTML=cells.map(x=>'<div class="col-6 col-lg-4"><div class="border rounded-3 p-2 h-100 bg-white"><div class="small text-muted">'+esc(x[0])+'</div><strong class="d-block mt-1">'+esc(x[1])+'</strong></div></div>').join("");
 const blockers=[];
 if(!futureBookable.length)blockers.push("No published package is both assigned to RoamingIQ or an approved operator and scheduled with future available seats.");
 if(publishedActivities!==null&&!publishedActivities.length)blockers.push("No activities are currently published.");
 if(approvedOperators!==null&&!approvedOperators.length)blockers.push("No approved operator account is available.");
 if(unassigned)blockers.push(unassigned+" published package(s) need a valid RoamingIQ Official or approved-operator owner.");
 if(missingImages)blockers.push(missingImages+" published package(s) need a cover image.");
 if(!paymentReady)blockers.push("Online payment is not active. Check PayPur backend deployment and merchant verification.");
 box.querySelectorAll("[data-readiness-details]").forEach(node=>node.remove());
 const notice=document.createElement("div");
 notice.className="col-12 small "+(blockers.length?"text-warning":"text-success");
 notice.textContent=blockers.length?"Launch checks: "+blockers.join(" "):"Catalogue, partner and payment checks are ready.";
 box.appendChild(notice);
 const errors=results.map((r,i)=>r.status==="rejected"?["activities","payments","operators"][i]+": "+(r.reason?.message||"unavailable"):null).filter(Boolean);
 if(errors.length){const warning=document.createElement("div");warning.className="col-12 small text-danger";warning.textContent="Some launch checks could not be verified: "+errors.join(" · ");box.appendChild(warning)}
}
async function loadAdminPackageServices(){
 const packageId=$("#adminPackageServicePackage")?.value,date=$("#adminPackageServiceDate")?.value,host=$("#adminPackageServices"),ready=$("#adminPackageServiceReadiness");
 if(!packageId||!date){if(host)host.innerHTML='<tr><td colspan="6" class="text-muted">Select a package and departure date.</td></tr>';if(ready)ready.textContent="Select a package and departure to inspect service readiness.";return}
 host.innerHTML='<tr><td colspan="6">Loading assigned services…</td></tr>';
 try{
  const [data,gate]=await Promise.all([
   api("/admin/package-operations/packages/"+encodeURIComponent(packageId)+"/services?departure_date="+encodeURIComponent(date)),
   api("/admin/package-operations/packages/"+encodeURIComponent(packageId)+"/readiness")
  ]);
  const rows=data.services||[];
  host.innerHTML=rows.length?rows.map(x=>'<tr><td><strong>'+esc(x.service_type)+'</strong><div class="small">'+esc(x.service_name||"")+'</div><div class="small text-muted">'+esc(x.service_date||"")+'</div></td><td>'+esc(x.supplier_name||"—")+'<div class="small text-muted">'+esc(x.operator_id||"")+'</div></td><td>'+esc(x.availability_status)+'</td><td>'+esc(x.confirmation_status)+'</td><td>'+money(x.unit_cost_inr)+' / '+money(x.customer_price_inr)+'</td><td>'+esc(x.inventory_reference||"—")+(x.evidence_url?'<div><a href="'+esc(x.evidence_url)+'" target="_blank" rel="noopener">Evidence</a></div>':"")+'</td></tr>').join(""):'<tr><td colspan="6" class="text-muted">No services assigned for this departure yet.</td></tr>';
  const d=gate.departures||{},g=d[date]||{service_count:rows.length,confirmed_service_count:rows.filter(x=>x.availability_status==="AVAILABLE"&&x.confirmation_status==="CONFIRMED").length,ready:false};
  ready.innerHTML='Departure readiness: <strong>'+(g.ready?"READY":"NOT READY")+'</strong> · '+Number(g.confirmed_service_count||0)+' / '+Number(g.service_count||0)+' services confirmed. Customer booking: '+(gate.customer_booking_enabled?"enabled":"disabled")+' · Payment: '+(gate.payment_enabled?"enabled":"disabled")+'.';
 }catch(error){host.innerHTML='<tr><td colspan="6" class="text-danger">'+esc(error.message)+'</td></tr>';ready.textContent="Service readiness could not be loaded."}
}
async function setPackageRequestBooking(enabled){
 const packageId=$("#adminPackageServicePackage")?.value;if(!packageId){toast("Select a package first.","error");return}
 const buttons=[$("#enablePackageRequestBooking"),$("#disablePackageRequestBooking")].filter(Boolean);buttons.forEach(b=>b.disabled=true);
 try{
  const result=await api("/admin/package-operations/packages/"+encodeURIComponent(packageId)+"/booking-config",{method:"PUT",body:JSON.stringify({booking_method:"ADMIN_CONFIRMED",customer_booking_enabled:!!enabled,payment_enabled:false,minimum_confirmed_services:1,customer_terms:"Unpaid booking request only. RoamingIQ and the assigned operators must confirm all package services. No online payment is collected."})});
  toast(enabled?"Unpaid package booking requests enabled.":"Customer package booking disabled.");
  await loadAdminPackageServices();
 }catch(error){toast(error.message,"error")}finally{buttons.forEach(b=>b.disabled=false)}
}
async function createAdminPackageService(e){
 e.preventDefault();const form=e.currentTarget,packageId=$("#adminPackageServicePackage")?.value,date=$("#adminPackageServiceDate")?.value;
 if(!packageId||!date){toast("Select a package and departure date first.","error");return}
 const f=new FormData(form),body={departure_date:date};
 ["service_type","service_name","supplier_name","operator_id","booking_method","service_date","availability_status","confirmation_status","inventory_reference","evidence_url","notes"].forEach(k=>{const v=String(f.get(k)||"").trim();if(v)body[k]=v});
 ["quantity","unit_cost_inr","customer_price_inr"].forEach(k=>body[k]=Number(f.get(k)||0));
 const btn=form.querySelector('button[type="submit"]');btn.disabled=true;
 try{await api("/admin/package-operations/packages/"+encodeURIComponent(packageId)+"/services",{method:"POST",body:JSON.stringify(body)});form.reset();toast("Package service assignment added.");await loadAdminPackageServices()}catch(error){toast(error.message,"error")}finally{btn.disabled=false}
}
async function seedMaharashtraPackageStarters(){
 const button=$("#seedMaharashtraPackages"),status=$("#seedMaharashtraStatus");button.disabled=true;status.textContent="Creating draft package blueprints…";
 try{const result=await api("/packages/admin/seed-maharashtra-starters",{method:"POST",body:JSON.stringify({})});status.textContent=result.created_count+" created · "+result.existing_count+" already existed. All remain DRAFT with booking and payment disabled.";toast("Maharashtra package starters are ready for admin review.");await loadAdminPackages()}catch(error){status.textContent=error.message;toast(error.message,"error")}finally{button.disabled=false}
}
function renderPackageItineraryBuilder(days=[]){
 const host=$("#packageItineraryBuilder");if(!host)return;
 const rows=Array.isArray(days)?days:[];
 host.innerHTML=rows.map((day,index)=>{
  const activities=Array.isArray(day?.activities)?day.activities.map(x=>typeof x==="string"?x:(x?.title||x?.name||"")).filter(Boolean).join("\n"):"";
  return '<article class="package-builder-day" data-package-day data-original="'+encodeURIComponent(JSON.stringify(day||{}))+'"><div class="package-builder-day-head"><strong>Day '+(index+1)+'</strong><button class="btn btn-sm btn-outline-danger" type="button" data-remove-package-day>Remove day</button></div><div class="row g-2"><div class="col-12"><label class="form-label small">Day title</label><input class="form-control" data-package-day-title value="'+esc(day?.title||day?.name||"")+'" placeholder="Arrival, beach day, sightseeing…"></div><div class="col-12"><label class="form-label small">What happens this day?</label><textarea class="form-control" data-package-day-description rows="2" placeholder="Describe the plan, transfers and key details">'+esc(day?.description||"")+'</textarea></div><div class="col-12"><label class="form-label small">Activities (one per line)</label><textarea class="form-control" data-package-day-activities rows="2" placeholder="Sunset viewpoint\nGuided local walk">'+esc(activities)+'</textarea></div></div></article>';
 }).join("")||'<p class="small text-muted mb-0">No itinerary days added yet. Select “Add day” to build your trip itinerary.</p>';
}
function collectPackageItineraryBuilder(){
 return Array.from($("#packageItineraryBuilder")?.querySelectorAll("[data-package-day]")||[]).map((row,index)=>{
  let original={};try{original=JSON.parse(decodeURIComponent(row.dataset.original||"%7B%7D"))}catch{}
  const activities=String(row.querySelector("[data-package-day-activities]")?.value||"").split("\n").map(x=>x.trim()).filter(Boolean);
  return {...original,day:Number(original.day)||index+1,title:String(row.querySelector("[data-package-day-title]")?.value||"").trim(),description:String(row.querySelector("[data-package-day-description]")?.value||"").trim(),activities};
 });
}
function addPackageItineraryDay(){
 const days=collectPackageItineraryBuilder();days.push({day:days.length+1,title:"",description:"",activities:[]});renderPackageItineraryBuilder(days);
}
function renderPackageMediaPreview(form){
 const host=$("#packageMediaPreview");if(!host||!form)return;
 const cover=String(form.elements.cover_image_url?.value||"").trim();
 const gallery=String(form.elements.gallery_text?.value||"").split(/\r?\n/).map(x=>x.trim()).filter(Boolean);
 const images=[...(cover?[{url:cover,label:"Cover"}]:[]),...gallery.map((url,i)=>({url,label:"Gallery "+(i+1)}))];
 host.innerHTML=images.length?images.map(x=>'<figure class="package-media-thumb"><img src="'+esc(x.url)+'" alt="'+esc(x.label)+'" loading="lazy" onerror="this.closest(\'figure\').classList.add(\'is-broken\')"><figcaption>'+esc(x.label)+'</figcaption></figure>').join(""):'<span class="small text-muted">No package photos added yet. Add a cover URL and optional gallery URLs above.</span>';
}
function openPackageEditor(id){
 const p=state.adminPackages.find(x=>String(x.id)===String(id))||{},f=$("#packageEditForm");f.reset();
 const map={highlights_text:p.highlights||[],gallery_text:p.gallery||[],inclusions_text:p.inclusions||[],exclusions_text:p.exclusions||[],terms_text:p.terms||[],itinerary_json:p.itinerary||[]};
 Object.keys(p).forEach(k=>{if(f.elements[k]){if(f.elements[k].type==="checkbox")f.elements[k].checked=!!p[k];else if(k!=="departures")f.elements[k].value=p[k]??""}});
 Object.entries(map).forEach(([k,v])=>{if(f.elements[k])f.elements[k].value=k==="itinerary_json"?JSON.stringify(v,null,2):v.join("\n")});
 f.elements.id.value=p.id||"";if(f.elements.departure_dates)f.elements.departure_dates.value=(p.departures||[]).map(d=>d.departure_date).join(", ");if(f.elements.operator_name&&!String(p.operator_id||"").trim()&&!String(p.operator_name||"").trim())f.elements.operator_name.value="RoamingIQ Official";
 if(f.elements.status)f.elements.status.value=p.status||"DRAFT";if(f.elements.booking_window_start)f.elements.booking_window_start.value=p.booking_window?.window_start_date||"";if(f.elements.booking_window_end)f.elements.booking_window_end.value=p.booking_window?.window_end_date||"";if(f.elements.booking_window_capacity)f.elements.booking_window_capacity.value=p.booking_window?.total_capacity??0;renderPackageItineraryBuilder(p.itinerary||[]);renderPackageMediaPreview(f);modal("packageEditModal").show()
}
async function savePackage(e){
 e.preventDefault();const f=e.currentTarget,id=f.elements.id.value,b={};
 new FormData(f).forEach((v,k)=>{if(k!=="id"&&!k.endsWith("_text")&&k!=="itinerary_json"&&k!=="departure_dates")b[k]=v});
 ["price_inr","discounted_price_inr","duration_days","duration_nights","min_group_size","max_group_size","booking_deadline_days"].forEach(k=>b[k]=Number(b[k]||0));
 if((b.booking_window_start||b.booking_window_end||Number(b.booking_window_capacity))&&(!b.booking_window_start||!b.booking_window_end||Number(b.booking_window_capacity)<1||Date.parse(b.booking_window_end)-Date.parse(b.booking_window_start)<b.duration_nights*86400000)){
  $("#packageEditStatus").textContent="Enter both dates and a positive capacity. The window must fit the full package duration.";return
 }
 if(String(b.booking_window_start||"").trim()&&String(b.booking_window_end||"").trim()&&Number(b.booking_window_capacity)>0){b.booking_window_capacity=Number(b.booking_window_capacity)}else{delete b.booking_window_start;delete b.booking_window_end;delete b.booking_window_capacity}
 ["is_featured","is_trending","is_recommended"].forEach(k=>b[k]=f.elements[k].checked);
 const lines=k=>String(f.elements[k]?.value||"").split("\n").map(x=>x.trim()).filter(Boolean);
 b.highlights=lines("highlights_text");b.gallery=lines("gallery_text");b.inclusions=lines("inclusions_text");b.exclusions=lines("exclusions_text");b.terms=lines("terms_text");
 const builtItinerary=collectPackageItineraryBuilder();if($("#packageItineraryBuilder"))f.elements.itinerary_json.value=JSON.stringify(builtItinerary,null,2);
 try{b.itinerary=JSON.parse(f.elements.itinerary_json?.value||"[]");if(!Array.isArray(b.itinerary))throw new Error("Itinerary must be a JSON array of day objects.");if(b.itinerary.some(day=>!day||typeof day!=="object"||Array.isArray(day)))throw new Error("Each itinerary entry must be a day object.")}catch(err){$("#packageEditStatus").textContent="Itinerary format: "+err.message;$("#packageEditStatus").className="small text-danger";return}
 b.departure_dates=String(f.elements.departure_dates?.value||"").split(",").map(x=>x.trim()).filter(Boolean);
 const invalidDates=b.departure_dates.filter(value=>!/^\d{4}-\d{2}-\d{2}$/.test(value)||Number.isNaN(Date.parse(value+"T00:00:00"))||new Date(value+"T00:00:00").toISOString().slice(0,10)!==value);
 if(invalidDates.length){$("#packageEditStatus").textContent="Use real departure dates in YYYY-MM-DD format. Check: "+invalidDates.join(", ");$("#packageEditStatus").className="small text-danger";return}
 if(String(b.status||"").toUpperCase()==="PUBLISHED"){
  const missing=[];
  if(!String(b.cover_image_url||"").trim())missing.push("a cover image URL");
  if(!b.highlights.length)missing.push("at least one trip highlight");
  if(!b.itinerary.length&&!state.adminPackages.some(p=>String(p.id)===id&&p.status==="PUBLISHED"&&!p.itinerary?.length))missing.push("a day-wise itinerary");
  if(!b.inclusions.length)missing.push("the inclusions list");
  if(!b.exclusions?.length)missing.push("exclusions or an explicit statement that there are none");
  if(!String(b.cancellation_policy||"").trim())missing.push("cancellation and refund terms");
  const flexibleWindow=!!(b.booking_window_start&&b.booking_window_end&&b.booking_window_capacity>0);if(!b.departure_dates.some(value=>value>=localDateKey())&&!flexibleWindow)missing.push("at least one future departure date or a configured flexible travel window");
  if(missing.length){$("#packageEditStatus").textContent="Before publishing, add "+missing.join(", ")+". You can save this package as DRAFT meanwhile.";$("#packageEditStatus").className="small text-danger";return}
 }
 try{await api("/packages"+(id?"/"+encodeURIComponent(id):""),{method:id?"PUT":"POST",body:JSON.stringify(b)});$("#packageEditStatus").textContent="Package saved. Refreshing package catalogue…";$("#packageEditStatus").className="small text-success";await loadAdminPackages();await loadPackages();modal("packageEditModal").hide();toast("Package saved successfully.")}catch(err){$("#packageEditStatus").textContent=err.message;$("#packageEditStatus").className="small text-danger"}
}
let bookingOffset=0,bookingVersion=0,bookingRows=[],legacyBookings=false;
function bookingQuery(){
 const f=$("#bookingFilters");
 return new URLSearchParams(new FormData(f));
}
async function readBookingPage(params,offset,limit){
 const query=new URLSearchParams(params);query.set("limit",limit);query.set("offset",offset);
 if(!legacyBookings)try{
  const page=await api("/admin/bookings/page?"+query,{cache:"no-store"});
  if(!Array.isArray(page.bookings))throw new Error("Unexpected booking response. Please refresh.");
  return page;
 }catch(e){
  if(e.status!==404)throw e;legacyBookings=true;
 }
 {
  // During a rolling deployment older servers support only the original array endpoint.
  const rows=await api("/admin/bookings?limit=500",{cache:"no-store"});
  if(!Array.isArray(rows))throw new Error("Unexpected booking response.");
  const groups={PENDING:["PENDING","REQUESTED","PENDING_OPERATOR_CONFIRMATION","ACCEPTED","PAYMENT_PENDING","AWAITING_UPI_VERIFICATION"],CONFIRMED:["PAID","CONFIRMED"],CANCELLED:["CANCELLED","REJECTED"],FAILED:["PAYMENT_FAILED","PAYMENT_REJECTED","FAILED","EXPIRED"]};
  const status=params.get("status"),q=params.get("q").trim().toLowerCase(),travel=params.get("travel");
  const list=rows.filter(b=>(!status||(groups[status]||[status]).includes(b.status))&&(!travel||b.date===travel)&&[b.id,b.reference_number,b.guest_name,b.item_title,b.date,b.user_id].some(v=>String(v||"").toLowerCase().includes(q)));
  if(params.get("sort")==="amount")list.sort((a,b)=>b.amount_paid_inr-a.amount_paid_inr);
  if(params.get("sort")==="oldest")list.reverse();
  if(params.get("sort")==="travel")list.sort((a,b)=>String(a.date).localeCompare(String(b.date)));
  return {bookings:list.slice(offset,offset+limit),more:list.length>offset+limit,limited:rows.length===500,legacy:true};
 }
}
async function loadAdminBookings(offset=0){
 const version=++bookingVersion,feedback=$("#bookingFeedback"),host=$("#adminBookings");
 host.replaceChildren();bookingRows=[];feedback.textContent="Loading bookings…";feedback.classList.remove("text-danger");
 $("#bookingPrev").disabled=$("#bookingNext").disabled=$("#bookingExport").disabled=true;
 const start=performance.now();
 try{
  const page=await readBookingPage(bookingQuery(),offset,25);
  if(version!==bookingVersion)return;
  bookingRows=page.bookings;bookingOffset=offset;
  $("#bookingPrev").disabled=!offset;$("#bookingNext").disabled=!page.more;$("#bookingExport").disabled=!bookingRows.length;
  feedback.textContent=(bookingRows.length?("Bookings "+(offset+1)+"–"+(offset+bookingRows.length)+" · "+((performance.now()-start)/1000).toFixed(2)+" s"):"No bookings found.")+(page.limited?" · Limited to the latest 500 records until the backend update.":"");
  const reminders=window.RiqBusiness?.operations(bookingRows);
  if(reminders)feedback.textContent+=" · "+reminders;
  host.innerHTML=bookingRows.map((b,i)=>{
   const actions=["REQUESTED","PENDING_OPERATOR_CONFIRMATION"].includes(b.status)?["ACCEPTED","REJECTED","CANCELLED"]:["PENDING","ACCEPTED","PAYMENT_PENDING","PAYMENT_FAILED"].includes(b.status)?["CANCELLED"]:[];
   const manage=(actions.length?'<select aria-label="Update booking" class="form-select form-select-sm" data-booking-status="'+esc(b.id)+'"><option value="">Update…</option>'+actions.map(x=>'<option>'+x+'</option>').join("")+'</select>':"")+
    (["PAID","CONFIRMED"].includes(b.status)?'<button class="btn btn-outline-dark btn-sm" data-record-invoice="'+i+'">Invoice / ticket</button>':"")+
    (!page.legacy?'<button class="btn btn-outline-dark btn-sm" data-record-history="'+i+'">Payment & history</button>':"");
   const cells=[["Reference",esc(b.id)+(b.reference_number?"<br>"+esc(b.reference_number):"")],["Traveller",esc(b.guest_name||"—")+" × "+esc(b.passenger_count||1)],["Trip",esc(b.item_title)],["Amount",money(b.amount_paid_inr)],["Status",esc(b.status)],["Travel",esc([b.date,b.checkout_date].filter(Boolean).join(" – "))],["Manage",manage||"—"]];
   return "<tr>"+cells.map(([label,value])=>'<td data-label="'+label+'"><div>'+value+'</div></td>').join("")+"</tr>";
  }).join("");
 }catch(e){if(version===bookingVersion){feedback.classList.add("text-danger");feedback.textContent="Bookings unavailable. "+e.message+" Use Refresh to retry.";$("#bookingPrev").disabled=!offset}}
}
async function bookingHistory(button){
 const record=bookingRows[Number(button.dataset.recordHistory)];if(!record)return;
 const info=document.createElement("div");button.replaceWith(info);info.textContent="Loading history…";
 try{
  const data=await api("/admin/bookings/"+encodeURIComponent(record.id)+"/history",{cache:"no-store"});
  info.textContent=[...data.payments.map(p=>[p.status,p.order_id,p.payment_id].filter(Boolean).join(" · ")),...data.events.map(e=>new Date(e.timestamp*1000).toLocaleString()+" · "+e.event_type+" · "+e.status)].join("\n")||"No payment or audit events recorded.";
 }catch(e){info.textContent=e.message;info.append(button)}
}
function initBookingControls(){
 const f=$("#bookingFilters");f.addEventListener("submit",e=>{e.preventDefault();loadAdminBookings()});
 f.addEventListener("reset",()=>setTimeout(()=>loadAdminBookings(),0));
 $("#bookingPrev").onclick=()=>loadAdminBookings(Math.max(0,bookingOffset-25));
 $("#bookingNext").onclick=()=>loadAdminBookings(bookingOffset+25);
 $("#bookingExport").onclick=()=>downloadAdminCsv("roamingiq-booking-page.csv",["ID","Reference","Guest","Travellers","Trip","Start","End","Status","Amount INR"],bookingRows.map(b=>[b.id,b.reference_number,b.guest_name,b.passenger_count,b.item_title,b.date,b.checkout_date,b.status,b.amount_paid_inr]));
 $("#adminBookings").onclick=e=>{
  const invoice=e.target.closest("[data-record-invoice]"),history=e.target.closest("[data-record-history]");
  if(invoice)viewCustomerInvoice(bookingRows[Number(invoice.dataset.recordInvoice)].id,true);
  if(history)bookingHistory(history);
 };
}
function csvCell(v){let value=String(v??"");if(/^[\s]*[=+\-@]/.test(value))value="'"+value;return '"'+value.replace(/"/g,'""')+'"'}
function downloadAdminCsv(filename,headers,rows){const csv=String.fromCharCode(0xFEFF)+[headers,...rows].map(r=>r.map(csvCell).join(",")).join("\r\n");const blob=new Blob([csv],{type:"text/csv;charset=utf-8;"});const url=URL.createObjectURL(blob);const a=document.createElement("a");a.href=url;a.download=filename;a.click();URL.revokeObjectURL(url)}
async function loadAdminUsers(){try{$("#adminUserCount").textContent="Loading accounts…";const d=await api("/admin/users");const rows=Array.isArray(d)?d:[];state.adminUsers=rows;renderAdminUsers(rows)}catch(e){$("#adminUserCount").textContent="Accounts unavailable. Reopen this section to retry.";$("#adminCustomers").innerHTML='<tr><td colspan="7" class="text-danger">'+esc(e.message)+'</td></tr>'}}
function getFilteredAdminUsers(rows){const q=String($("#adminUserSearch")?.value||"").trim().toLowerCase(),role=String($("#adminUserRoleFilter")?.value||"").toUpperCase(),status=String($("#adminUserStatusFilter")?.value||"").toUpperCase(),from=$("#adminUserDateFrom")?.value,to=$("#adminUserDateTo")?.value;return rows.filter(u=>{const matchesText=[u.full_name,u.email,u.role,u.status,u.phone].some(v=>String(v||"").toLowerCase().includes(q));const matchesRole=!role||String(u.role||"").toUpperCase()===role;const matchesStatus=!status||String(u.status||"").toUpperCase()===status;const created=Number(u.created_at||0)*1000;const matchesFrom=!from||created>=new Date(from+"T00:00:00").getTime();const matchesTo=!to||created<new Date(to+"T00:00:00").getTime()+86400000;return matchesText&&matchesRole&&matchesStatus&&matchesFrom&&matchesTo})}
function renderAdminUsers(rows,offset=0){const filtered=getFilteredAdminUsers(rows);
 const prev=$("#usersPrev"),next=$("#usersNext");
 prev.disabled=offset===0;next.disabled=offset+25>=filtered.length;
 prev.onclick=()=>renderAdminUsers(rows,Math.max(0,offset-25));next.onclick=()=>renderAdminUsers(rows,offset+25);
 $("#adminUserCount").textContent=filtered.length+" of "+rows.length+" accounts";$("#adminCustomers").innerHTML=filtered.slice(offset,offset+25).map(u=>'<tr><td>'+esc(u.full_name||"")+'</td><td>'+esc(u.email||"")+'</td><td>'+esc(u.role||"")+'</td><td>'+esc(u.status||"")+'</td><td>'+esc(u.created_at?new Date(Number(u.created_at)*1000).toLocaleDateString():"")+'</td><td>'+esc(u.trips_count??0)+'</td><td><div class="d-flex flex-wrap gap-1"><button class="btn btn-sm btn-outline-primary" data-user-activity="'+esc(u.id)+'">View activity</button><button class="btn btn-sm btn-outline-secondary" data-user-status="'+esc(u.id)+'" data-next-status="'+(u.status==="ACTIVE"?"SUSPENDED":"ACTIVE")+'">'+(u.status==="ACTIVE"?"Suspend":"Activate")+'</button></div></td></tr>').join("")||'<tr><td colspan="7">No platform accounts found.</td></tr>'}
async function viewUserActivity(id){const body=$("#adminUserActivity");body.innerHTML='<tr><td colspan="5">Loading recorded activity…</td></tr>';try{const d=await api("/admin/management/users/"+encodeURIComponent(id)+"/activity");state.adminUserActivity=d.activities||[];$("#userActivityTitle").textContent="Activity: "+(d.user?.full_name||d.user?.email||id);$("#userActivityNote").textContent=d.note||"Recorded account activity";$("#exportUserActivityCsv").classList.remove("d-none");body.innerHTML=state.adminUserActivity.map(a=>'<tr><td>'+esc(a.timestamp?new Date(Number(a.timestamp)*1000).toLocaleString():"")+'</td><td>'+esc(a.event_type||a.activity_type||"Activity")+'</td><td>'+esc(a.actor_role||"")+'</td><td>'+esc(a.status||"")+'</td><td>'+esc(a.details||"")+'</td></tr>').join("")||'<tr><td colspan="5">No recorded activity found for this account.</td></tr>'}catch(e){body.innerHTML='<tr><td colspan="5" class="text-danger">'+esc(e.message)+'</td></tr>';$("#userActivityNote").textContent="Activity could not be loaded."}}
async function exportAdminUsers(){const rows=getFilteredAdminUsers(state.adminUsers||[]);downloadAdminCsv("roamingiq-platform-users.csv",["User ID","Full name","Email","Phone","Role","Status","Registered at","Confirmed trips","Home city","Travel style"],rows.map(u=>[u.id,u.full_name,u.email,u.phone,u.role,u.status,u.created_at?new Date(Number(u.created_at)*1000).toISOString():"",u.trips_count,u.home_city,u.travel_style]))}
async function exportAdminOperators(){const rows=state.adminOperators||[];downloadAdminCsv("roamingiq-operator-register.csv",["Operator ID","Business","Contact name","Email","Category","Status","Created at"],rows.map(o=>[o.id,o.business_name,o.contact_name,o.contact_email,o.category,o.status,o.created_at?new Date(Number(o.created_at)*1000).toISOString():""]))}
async function exportAdminUserActivity(){const rows=state.adminUserActivity||[];downloadAdminCsv("roamingiq-user-activity.csv",["Timestamp","Event","Actor role","Status","Details","Target"],rows.map(a=>[a.timestamp?new Date(Number(a.timestamp)*1000).toISOString():"",a.event_type,a.actor_role,a.status,a.details,a.target_resource_id]))}
async function loadAdminStaff(){const role=String(state.user?.role||"").toUpperCase();if(!["SUPERADMIN","ADMIN"].includes(role)){$("#adminStaffNav")?.classList.add("d-none");return}$("#adminStaffNav")?.classList.remove("d-none");$("#adminStaffCreateForm")?.classList.add("d-none");try{const d=await api("/admin/management/staff");$("#adminStaffCreateForm")?.classList.remove("d-none");const rows=d.staff||[];$("#adminStaffRows").innerHTML=rows.map(u=>'<tr><td>'+esc(u.full_name||"")+'</td><td>'+esc(u.email||"")+'</td><td>'+esc(u.role||"")+'</td><td>'+esc(u.status||"")+'</td><td>'+esc(u.created_at?new Date(Number(u.created_at)*1000).toLocaleDateString():"")+'</td><td>'+(u.role==="ADMIN"?'<button class="btn btn-sm btn-outline-secondary" data-staff-status="'+esc(u.id)+'" data-next-status="'+(u.status==="ACTIVE"?"SUSPENDED":"ACTIVE")+'">'+(u.status==="ACTIVE"?"Deactivate":"Reactivate")+'</button>':"Protected")+'</td></tr>').join("")||'<tr><td colspan="6">No staff accounts found.</td></tr>'}catch(e){if(/forbidden|superadmin|permission/i.test(String(e.message||""))){$("#adminStaffCreateForm")?.classList.add("d-none");$("#adminStaffRows").innerHTML='<tr><td colspan="6"><div class="alert alert-info mb-0">Your account does not have permission to manage admin staff accounts. Ask the Superadmin to review your staff access.</div></td></tr>';return}$("#adminStaffRows").innerHTML='<tr><td colspan="6" class="text-danger">'+esc(e.message)+'</td></tr>'}}
async function submitAdminStaff(e){e.preventDefault();const form=e.currentTarget,status=$("#adminStaffCreateStatus");const body=Object.fromEntries(new FormData(form).entries());try{await api("/admin/management/staff",{method:"POST",body:JSON.stringify(body)});status.textContent="Admin account created.";status.className="small ms-3 text-success";form.reset();await loadAdminStaff()}catch(err){status.textContent=err.message;status.className="small ms-3 text-danger"}}
async function changeAdminStaffStatus(id,status){if(!confirm("Change admin account status to "+status+"?"))return;try{await api("/admin/management/staff/"+encodeURIComponent(id)+"/status",{method:"POST",body:JSON.stringify({status})});await loadAdminStaff();toast("Admin account updated.")}catch(e){toast(e.message,"error")}}
async function submitAdminOperator(e){e.preventDefault();const form=e.currentTarget,status=$("#operatorCreateStatus");const body=Object.fromEntries(new FormData(form).entries());try{await api("/admin/management/operators",{method:"POST",body:JSON.stringify(body)});status.textContent="Operator created and awaiting approval.";status.className="small ms-3 text-success";form.reset();await loadAdminOperators()}catch(err){status.textContent=err.message;status.className="small ms-3 text-danger"}}
async function removeAdminOperator(id){if(!confirm("Deactivate this operator? Existing bookings and historical records will be retained."))return;try{await api("/admin/management/operators/"+encodeURIComponent(id)+"/remove",{method:"POST"});toast("Operator deactivated; historical records retained.");await loadAdminOperators()}catch(e){toast(e.message,"error")}}
async function editAdminOperator(id){const o=(state.adminOperators||[]).find(x=>String(x.id)===String(id));if(!o)return;const business_name=prompt("Business name",o.business_name||o.name||"");if(business_name===null)return;const category=prompt("Category",o.category||"");if(category===null)return;const contact_name=prompt("Contact name",o.contact_name||"");if(contact_name===null)return;const contact_email=prompt("Contact email",o.contact_email||"");if(contact_email===null)return;try{await api("/admin/management/operators/"+encodeURIComponent(id),{method:"PUT",body:JSON.stringify({business_name,category,contact_name,contact_email})});toast("Operator profile updated.");await loadAdminOperators()}catch(e){toast(e.message,"error")}}
async function loadAdminOperators(){try{const d=await api("/admin/operators");const rows=Array.isArray(d)?d:[];state.adminOperators=rows;$("#adminOperators").innerHTML=rows.map(o=>'<tr><td>'+esc(o.business_name||o.name)+'</td><td>'+esc(o.contact_email||"")+'</td><td>'+esc(o.category||"")+'</td><td><span class="admin-table-status '+(o.status==="APPROVED"?"":"pending")+'">'+esc(o.status)+'</span></td><td><select class="form-select form-select-sm" data-operator-status="'+esc(o.id)+'"><option value="">Change status…</option><option value="APPROVED">Approve</option><option value="REJECTED">Reject</option><option value="SUSPENDED">Suspend</option><option value="SUBMITTED">Return to review</option></select></td><td><div class="d-flex gap-1"><button class="btn btn-sm btn-outline-primary" data-user-activity="'+esc(o.id)+'">Activity</button><button class="btn btn-sm btn-outline-secondary" data-operator-edit="'+esc(o.id)+'">Edit</button><button class="btn btn-sm btn-outline-danger" data-operator-remove="'+esc(o.id)+'" '+(o.status==="SUSPENDED"?"disabled":"")+'>Remove</button></div></td></tr>').join("")||'<tr><td colspan="6">No operators returned.</td></tr>'}catch(e){$("#adminOperators").innerHTML='<tr><td colspan="6" class="text-danger">'+esc(e.message)+'</td></tr>'}}
async function changeBookingStatus(id,status){if(!status)return;if(!confirm("Update booking "+id+" to "+status+"?"))return;try{await api("/bookings/"+encodeURIComponent(id)+"/status",{method:"POST",body:JSON.stringify({status,reason:"Updated from RoamingIQ website admin"})});toast("Booking status updated.");await loadAdminBookings(bookingOffset)}catch(e){toast(e.message,"error");await loadAdminBookings(bookingOffset)}}
async function changeUserStatus(id,status){if(!confirm("Change this customer account to "+status+"?"))return;try{await api("/admin/users/"+encodeURIComponent(id)+"/status",{method:"POST",body:JSON.stringify({status})});toast("Customer status updated.");await loadAdminUsers()}catch(e){toast(e.message,"error")}}
async function changeOperatorStatus(id,status){if(!status)return;if(!confirm("Set this travel partner to "+status+"?"))return;try{await api("/admin/operators/"+encodeURIComponent(id)+"/status",{method:"POST",body:JSON.stringify({status})});toast("Partner status updated.");await loadAdminOperators()}catch(e){toast(e.message,"error")}}
let policyLoad;
function loadAdminSettings(){
 if(policyLoad)return policyLoad;
 const f=$("#platformSettingsForm"),status=$("#settingsStatus"),token=state.adminToken;
 const lock=locked=>{for(const el of f.elements)el.disabled=locked};
 lock(true);f.dataset.loaded="";status.className="small";status.textContent="Loading saved settings…";
 policyLoad=(async()=>{
  try{
   let result;
   for(let attempt=0;attempt<2;attempt++){
    try{result=await api("/admin/settings",{timeoutMs:attempt?24000:12000,cache:"no-store"});break}
    catch(e){if(attempt||token!==state.adminToken||(e.status&&e.status<500))throw e;status.textContent="Settings are taking longer than usual. Retrying once…"}
   }
   if(token!==state.adminToken)return;
   const data=result.settings;
   const fields=["commission_rate","cancellation_window_hours","service_fee_percentage"];
   if(!Array.isArray(data?.supported_cities)||fields.some(k=>data[k]==null||data[k]===""||!Number.isFinite(Number(data[k]))))throw Error("Incomplete settings returned. Reload before editing.");
   state.settings=data;
   for(const k of fields){f.elements[k].value=data[k];f.elements[k].required=true}
   f.elements.supported_cities.value=data.supported_cities.join(", ");
   f.dataset.loaded="yes";lock(false);status.textContent="Saved settings loaded.";
  }catch(e){status.className="small text-danger";status.textContent=e.status===403?"This account does not have permission to edit platform settings.":"Settings unavailable. Reload settings to retry."}
  finally{policyLoad=null}
 })();
 return policyLoad;
}
async function saveSettings(e){e.preventDefault();if(e.currentTarget.dataset.loaded!=="yes")return;const f=e.currentTarget,b={commission_rate:Number(f.elements.commission_rate.value),cancellation_window_hours:Number(f.elements.cancellation_window_hours.value),service_fee_percentage:Number(f.elements.service_fee_percentage.value),supported_cities:f.elements.supported_cities.value.split(",").map(x=>x.trim()).filter(Boolean)};try{await api("/admin/settings",{method:"PUT",body:JSON.stringify(b)});$("#settingsStatus").textContent="Settings saved.";$("#settingsStatus").className="small text-success"}catch(e){$("#settingsStatus").textContent=e.message;$("#settingsStatus").className="small text-danger"}}
const modules={packages:"Packages",group:"Group packages",activities:"Activities"};
let serviceVersion=0,healthVersion=0;
async function readModules(){
 const data=await api("/admin/services/public",{auth:false,timeoutMs:40000});
 if(!Object.keys(modules).every(k=>typeof data.services?.[k]==="boolean"))throw Error("Service settings could not be verified.");
 return data.services;
}
async function loadModulePanel(){
 const form=$("#moduleControls"),status=$("#moduleStatus"),rev=++serviceVersion;
 form.querySelector("fieldset").disabled=true;status.textContent="Checking published settings…";
 try{
  const data=await readModules();if(rev!==serviceVersion)return;state.websiteServices=data;showModuleSummary();
  Object.keys(modules).forEach(k=>{form.elements[k].checked=data[k];form.elements[k].defaultChecked=data[k]});
  form.querySelector("fieldset").disabled=false;status.textContent="Settings loaded. Website visibility also depends on Branding.";
 }catch(e){if(rev===serviceVersion){status.textContent=e.message;state.websiteServices=null;const panel=$("#websiteVisibility");if(panel)panel.textContent="Service status unavailable. Reload settings."}}
}
async function saveModules(e){
 e.preventDefault();
 const form=e.currentTarget,status=$("#moduleStatus"),changes={};
 for(const key of Object.keys(modules)){const input=form.elements[key];if(input.checked!==input.defaultChecked)changes[key]=input.checked}
 if(!Object.keys(changes).length){status.textContent="No changes to save.";return}
 const rev=++serviceVersion;form.querySelector("fieldset").disabled=true;status.textContent="Saving and checking published settings…";
 let saved=false;
 try{
  await api("/admin/services",{method:"PUT",body:JSON.stringify({services:changes}),timeoutMs:15000});saved=true;
  const current=await readModules();if(rev!==serviceVersion)return;
  if(!Object.keys(changes).every(k=>changes[k]===current[k]))throw Error("Published settings differ. Refresh to check.");
  for(const key of Object.keys(modules)){form.elements[key].checked=current[key];form.elements[key].defaultChecked=current[key]}
  state.websiteServices=current;showModuleSummary();status.textContent="Saved and verified against the public service settings.";
  const frame=$("#adminWebsiteFrame");if(frame?.hasAttribute("src"))frame.src="/?previewRefresh="+Date.now();
 }catch(err){if(rev===serviceVersion)status.textContent=(saved?"Saved but verification failed. ":"Could not confirm the change. ")+err.message}
 finally{if(rev===serviceVersion)form.querySelector("fieldset").disabled=false}
}
async function submitOperatorApplication(event){
 event.preventDefault();const form=event.currentTarget,status=$("#operatorApplicationStatus"),button=form.querySelector("[type=submit]");
 if(CFG.previewMode){status.innerHTML='<a href="https://roamingiq.in/#partners">Apply on RoamingIQ.in</a>';return}
 if(button.disabled)return;button.disabled=true;status.textContent="Submitting application…";
 try{
  const payload=Object.fromEntries(new FormData(form));
  payload.message=[payload.message,...["partnerBasis","partnerRates","partnerCapacity","partnerTerms"].map(id=>{
   const el=document.getElementById(id);
   return el?.value.trim()?el.labels[0].textContent+": "+el.value.trim():"";
  }).filter(Boolean)].join("\n");
  const data=await api("/operators/applications",{method:"POST",auth:false,body:JSON.stringify(payload),timeoutMs:18000});
  if(!data.application_id)throw Error("No application reference returned.");
  form.reset();status.textContent="Submitted for review. Reference "+data.application_id;
 }catch(e){status.textContent=e.message}finally{button.disabled=false}
}
let applicationVersion=0;
async function loadAdminOperatorApplications(){
 const host=$("#adminOperatorApplications"),rev=++applicationVersion;
 host.innerHTML='<tr><td colspan="6">Loading applications…</td></tr>';
 try{
  const d=await api("/operators/admin/applications",{timeoutMs:12000});
  if(rev!==applicationVersion)return;
  if(!Array.isArray(d.applications))throw Error("Unexpected application response.");
  host.innerHTML=d.applications.map(a=>'<tr><td>'+esc(a.business_name)+'</td><td>'+[a.contact_name,a.contact_email,a.phone].map(x=>esc(x||"")).join("<br>")+'</td><td>'+esc(a.category)+'<br>'+esc(a.city)+'</td><td style="white-space:pre-wrap;overflow-wrap:anywhere">'+esc(a.message||"")+'<br>'+esc(a.website||"")+'</td><td>'+esc(a.status)+'</td><td>'+([["IN_REVIEW","Review"],["APPROVED","Approve"],["REJECTED","Reject"]].filter(([code])=>code!==a.status).map(([code,label])=>'<button type="button" class="btn btn-sm btn-outline-dark m-1" data-operator-application-status="'+esc(a.id)+'" data-status="'+code+'">'+label+'</button>').join(""))+'</td></tr>').join("")||'<tr><td colspan="6">No applications yet.</td></tr>';
 }catch(e){if(rev===applicationVersion)host.innerHTML='<tr><td colspan="6">'+esc(e.message)+'</td></tr>'}
}
async function loadHealth(){
 const host=$("#healthDetails"),version=++healthVersion;
 const list=(key)=>d=>Array.isArray(d)||Array.isArray(d[key])?"Responding":"Unexpected response";
 const checks=[
 ["Admin API","/admin/status",d=>d.status||d.environment?"Responding":"Unexpected response","overview"],
 ["Published packages","/packages?limit=1",d=>normalizePackageResponse(d).length?"Published data returned":"No published results","packages"],
 ["Activities","/activities?limit=1",list("activities"),"activities"],
 ["Destination guides","/destinations/catalog?page=1&limit=1",list("destinations"),"destinations"],
 ["Bookings","/admin/bookings?limit=1",list("bookings"),"bookings"],
 ["Partner applications","/operators/admin/applications",list("applications"),"operator-applications"],
 ["Support inbox","/support/threads?status_filter=ALL",list("threads"),"support"],
 ["AI configuration","/admin/ai/config",d=>d.config?"Settings accessible · generation untested":"Unavailable","ai-config"],
 ["Itinerary passes","/payments/memberships/plans",list("plans"),"subscriptions"],
 ["PayPur","/payments/paypur/readiness",d=>d.gateway!=="PAYPUR"?"Unexpected provider":(d.checkout_enabled===true?"Backend enabled · payment untested":"Checkout paused")+(d.merchant_configured?" · credentials configured":" · setup incomplete"),"payments"]
 ];
 host.innerHTML='<h5>Integration checks</h5><p class="small">Checks read access only. Payments, messages and bookings are never submitted.</p>'+checks.map(([label,,,tab],i)=>'<div class="ri-check"><strong>'+label+'</strong><span role="status" id="riCheck'+i+'">Checking…</span><button class="btn btn-sm btn-outline-dark" data-admin-tab-link="'+tab+'">Manage</button></div>').join("");
 async function runCheck([label,path,describe],i){
  const cell=$("#riCheck"+i);
  try{const d=await api(path,{timeoutMs:12000,cache:"no-store"});if(version===healthVersion)cell.textContent=describe(d)}
  catch(e){if(version===healthVersion)cell.textContent=[401,403].includes(e.status)?"Access required":e.status?"Unavailable (HTTP "+e.status+")":"No response · retry"}
 }
 let next=0;
 async function worker(){while(version===healthVersion&&next<checks.length){const i=next++;await runCheck(checks[i],i)}}
 await Promise.allSettled([worker(),worker()]);
}
async function loadAdminAll(){const role=String(state.user?.role||"").toUpperCase(),isSuper=role==="SUPERADMIN",canManageStaff=["SUPERADMIN","ADMIN"].includes(role);$("#adminStaffNav")?.classList.toggle("d-none",!canManageStaff);$("#adminRbacNav")?.classList.toggle("d-none",!isSuper);syncAdminJump();await loadAdminOverview()}
async function ensureItineraryPass(){
 const role=String(state.user?.role||"CUSTOMER").toUpperCase();
 if(["ADMIN","SUPERADMIN"].includes(role))return true;
 try{
  const membershipCheck=Promise.all([api("/payments/memberships/me",{customerSession:true}),api("/payments/memberships/plans",{auth:false})]);const [membership,planResult]=await Promise.race([membershipCheck,new Promise((_,reject)=>setTimeout(()=>reject(new Error("Membership verification timed out. Please retry.")),12000))]);
  const now=Date.now()/1000,subscription=membership.current_subscription;
  if(subscription&&String(subscription.status||"").toUpperCase()==="ACTIVE"&&Number(subscription.expires_at||0)>now)return true;
  if(subscription)return false;
  const durations=Object.fromEntries((planResult.plans||[]).map(p=>[p.plan_id,Number(p.duration_days||0)]));
  durations.plan_lifetime=durations.plan_lifetime||36500;
  return (membership.active_entitlements||[]).some(ent=>{
   const duration=durations[ent.plan_id]||0;
   return String(ent.status||"").toUpperCase()==="ACTIVE"&&duration>0&&Number(ent.granted_at||0)+duration*86400>now;
  });
 }catch(err){console.warn("Unable to verify itinerary pass",err);return false}
}
// Keep chat history in memory only; do not persist private conversation or reuse it across accounts.
const riChat={history:[],token:"",generation:0,busy:false};
function appendAiMessage(role,content,source=""){
 const host=$("#riAiMessages");if(!host)return;
 const row=document.createElement("div");row.className="ri-ai-message "+(role==="user"?"user":"assistant");
 const title=document.createElement("span");title.textContent=role==="user"?"You":source==="ai"?"RoamingIQ AI":source==="offline_smart_planner"?"RoamingIQ offline suggestions":"RoamingIQ";
 const body=document.createElement("p");body.textContent=String(content||"");
 row.append(title,body);host.append(row);host.scrollTop=host.scrollHeight;
 return {row,title,body,host};
}
function updateAiMessage(message,content,source="",offerPass=false){
 if(!message)return;
 message.title.textContent=source==="ai"?"RoamingIQ AI":source==="offline_smart_planner"?"RoamingIQ offline suggestions":"RoamingIQ";
 message.body.textContent=content;
 if(offerPass){const link=document.createElement("a");link.href="#itinerary-plans";link.className="btn btn-sm btn-outline-dark mt-2";link.textContent="View itinerary passes";message.row.append(link);}
 message.host.scrollTop=message.host.scrollHeight;
}
function resetAiChat(){
 riChat.history=[];riChat.token=state.token;riChat.generation++;riChat.busy=false;
 const host=$("#riAiMessages");if(host){host.replaceChildren();appendAiMessage("assistant","Hi! Tell me where you would like to travel, or ask me to suggest a destination. We can build and revise the trip together.");}
 const input=$("#riAiInput"),status=$("#riAiStatus"),send=$("#riAiSend");
 if(input)input.value="";if(status)status.textContent="";if(send){send.disabled=false;send.textContent="Send ↑";}
}
async function sendAiChat(e){
 e?.preventDefault();
 const input=$("#riAiInput"),status=$("#riAiStatus"),send=$("#riAiSend");if(!input||!status||!send||riChat.busy)return;
 const message=input.value.trim().slice(0,4000);if(!message)return;
 if(!state.user||!state.token){appendAiMessage("assistant","Sign in to continue chatting.");authOpen();status.textContent="Sign in to continue chatting.";return;}
 if(riChat.token!==state.token)resetAiChat();
 const token=state.token,version=++riChat.generation;
 const history=riChat.history.slice(-12);
 riChat.busy=true;send.disabled=true;send.textContent="Thinking…";input.value="";
 appendAiMessage("user",message);const pending=appendAiMessage("assistant","Planning your reply…");status.textContent="Planning your reply…";
 try{
  const reply=await api("/ai/chat",{method:"POST",customerSession:true,timeoutMs:65000,body:JSON.stringify({message,history,destination:$("#riAiScope")?.value?.trim()||undefined})});
  if(version!==riChat.generation||state.token!==token)return;
  if(typeof reply.reply!=="string"||!reply.reply.trim())throw Error("The assistant returned no reply. Please retry.");
  if(reply.source==="ai"){
   updateAiMessage(pending,reply.reply,reply.source);
   riChat.history=[...history,{role:"user",content:message},{role:"assistant",content:reply.reply.slice(0,4000)}].slice(-12);
   status.textContent="";
  }else{
   // Preserve the request for a later genuine AI response, but never label a rules fallback as live AI.
   const notice=/मला|करून|माझ|द्य|आहे/.test(message)?"सध्या AI उपलब्ध नाही. तुमचा प्रश्न जतन केला आहे. पुन्हा पाठवा.":/[ऀ-ॿ]/.test(message)?"अभी AI उपलब्ध नहीं है। आपका सवाल नीचे है। फिर से भेजें।":"Live AI is unavailable. Your message is below. Select Send to retry.";
   status.textContent=notice;
   updateAiMessage(pending,notice,"");
   input.value=message;
  }
 }catch(err){
  if(version!==riChat.generation||state.token!==token)return;
  input.value=message;
  if(err.status===402){const notice="Your account does not currently have an active pass for this selection. Enter the destination on your daily pass. Please check your subscription before continuing. If you already paid, use Account → Bookings → Check payment. Do not pay again for the same order.";status.textContent=notice;updateAiMessage(pending,notice,"",true);}
  else {const notice=err.status===401?"Your session has expired. Please sign in again.":err.status===429?"AI usage is currently limited. Please try again later.":err.message||"Unable to reach the AI assistant. Please retry.";status.textContent=notice;updateAiMessage(pending,notice);}
 }finally{
  if(version===riChat.generation&&state.token===token){riChat.busy=false;send.disabled=false;send.textContent="Send ↑";}
 }
}
async function generatePublicItinerary(e){
 e.preventDefault();if(!state.user){authOpen();toast("Sign in to create your personal itinerary.");return}
 const form=e.currentTarget,box=$("#publicAiResult"),button=$("#aiGenerateButton"),originalButton='<i class="bi bi-stars me-2"></i>Create my itinerary';
 button.disabled=true;button.innerHTML='<span class="spinner-border spinner-border-sm me-2"></span>Checking itinerary access…';
 box.innerHTML='<div class="text-center py-5" role="status"><div class="spinner-border text-warning"></div><p class="text-muted mt-3">Checking your itinerary access…</p></div>';
 try{
  const f=new FormData(form),p={origin:String(f.get("origin")||"Pune"),destination:String(f.get("destination")||"").trim(),days:Number(f.get("days")||5),travelers:Number(f.get("travelers")||2),budget_per_person_inr:Number(f.get("budget_per_person_inr")||12000),mood:String(f.get("mood")||"Balanced"),interests:String(f.get("interests")||"").split(",").map(x=>x.trim().slice(0,60)).filter(Boolean).slice(0,8)};
  if(!p.destination)throw new Error("Enter a destination before creating your itinerary.");
  button.innerHTML='<span class="spinner-border spinner-border-sm me-2"></span>Creating your itinerary…';
  box.innerHTML='<div class="text-center py-5" role="status"><div class="spinner-border text-warning"></div><p class="text-muted mt-3">Building your day-by-day route and budget. This can take a little while…</p></div>';
  const generation=api("/ai/itinerary",{method:"POST",customerSession:true,timeoutMs:55000,body:JSON.stringify(p)}),timeout=new Promise((_,reject)=>setTimeout(()=>reject(new Error("Itinerary generation took too long. Please retry; the request is not confirmed as saved.")),55000));
  const d=await Promise.race([generation,timeout]),it=d.itinerary||d.payload||d;state.publicItinerary=it;
  const first=f.get("start_date"),dayLabel=i=>{if(!first)return "";const dt=new Date(first+"T12:00:00");dt.setDate(dt.getDate()+i);return " · "+dt.toLocaleDateString("en-IN",{day:"numeric",month:"short"})};const days=Array.isArray(it.days)?it.days:[];
  if(!days.length)throw new Error("The itinerary service returned no day-by-day plan. Please retry.");
  box.innerHTML='<div class="ai-result-content"><div class="d-flex flex-wrap justify-content-between align-items-start gap-3"><div><span class="eyebrow">YOUR ROAMINGIQ PLAN</span><h3>'+esc(it.title||("Your "+p.destination+" journey"))+'</h3><p class="text-muted">'+esc(it.overview||"A day-by-day plan shaped around your preferences.")+'</p></div><div class="ai-total-cost"><small>Estimated per person</small><strong>'+money(it.budget_summary?.per_person_inr||Math.round((it.estimated_cost_inr||0)/p.travelers))+'</strong></div></div><div class="ai-day-list">'+days.map((day,i)=>'<article class="ai-day"><div class="ai-day-heading"><span>DAY '+esc(day.day)+esc(dayLabel(i))+'</span><strong>'+esc(day.title)+'</strong><small>'+esc(day.area_focus||"")+'</small></div><div class="ai-day-slots">'+["morning","afternoon","evening"].map(part=>(day[part]||[]).map(slot=>'<div><small>'+esc(slot.time||part)+'</small><b>'+esc(slot.title)+'</b><span>'+esc(slot.location||slot.description||"")+'</span></div>').join("")).join("")+'</div></article>').join("")+'</div>'+(it.travel_tips?.length?'<h6 class="mt-4">Travel tips</h6><ul>'+it.travel_tips.map(x=>'<li>'+esc(x)+'</li>').join("")+'</ul>':"")+'<button class="btn btn-outline-dark rounded-pill mt-3" id="savePublicItinerary"><i class="bi bi-bookmark me-2"></i>Save itinerary</button></div>';
 }catch(err){box.innerHTML='<div class="alert alert-warning m-3 d-flex flex-column flex-sm-row align-items-sm-center justify-content-between gap-3" role="alert"><span>'+esc(err.message||"We could not create your itinerary.")+'</span><button type="button" class="btn btn-outline-dark btn-sm" data-ai-retry>Try again</button></div>'}
 finally{button.disabled=false;button.innerHTML=originalButton}
}
let activeServiceTab="activities";let serviceItems=[];async function loadServiceDirectory(tab=activeServiceTab){activeServiceTab=tab;const box=$("#serviceResults"),query=$("#serviceQuery")?.value.trim()||"",category=$("#serviceCategory")?.value||"";if(!box)return;$("#serviceTabs")?.querySelectorAll("[data-service-tab]").forEach(b=>b.classList.toggle("active",b.dataset.serviceTab===tab));$("#serviceSearch")?.classList.toggle("d-none",tab==="transport");$("#serviceTransportSearch")?.classList.toggle("d-none",tab!=="transport");box.innerHTML='<div class="col-12 text-center py-5"><div class="spinner-border text-warning"></div><p class="text-muted mt-2">Finding options…</p></div>';try{let rows=[];if(tab==="activities"){const q=new URLSearchParams({limit:"60"});if(query)q.set("destination",query);if(category)q.set("category",category);const d=await api("/activities?"+q.toString(),{auth:false});rows=d.activities||[]}else if(tab==="stays"){const q=new URLSearchParams({limit:"60"});if(query)q.set("destination",query);const d=await api("/operators/stays?"+q.toString(),{auth:false});rows=d.stays||[]}else{const q=new URLSearchParams();if($("#busOrigin").value.trim())q.set("origin",$("#busOrigin").value.trim());if($("#busDestination").value.trim())q.set("destination",$("#busDestination").value.trim());if($("#busDate").value)q.set("date",$("#busDate").value);const d=await api("/buses/search?"+q.toString(),{auth:false});rows=d.buses||[]}serviceItems=rows;box.innerHTML=rows.length?rows.map((x,i)=>{const title=x.title||x.name||((x.origin_name||x.origin)+" to "+(x.destination_name||x.destination));const img=cataloguePhoto(x.image_url||x.cover_image_url||x.gallery?.[0]);const price=x.discounted_price_inr||x.price_inr||x.min_fare_inr||x.price_from_inr||0;const meta=tab==="transport"?(x.departure_time||x.departure||"Scheduled service")+" · "+(x.duration||""):(x.destination||x.location||x.category||"RoamingIQ partner");return '<div class="col-md-6 col-xl-4"><article class="service-card h-100"><div class="service-card-image">'+coverArt(img,title)+'</div><div class="p-3"><div class="small text-muted mb-1">'+esc(meta)+'</div><h5>'+esc(title)+'</h5><p class="small text-muted">'+esc((x.description||x.route_name||x.operator_name||x.category||"Explore this option with RoamingIQ.").slice(0,115))+'</p><div class="d-flex justify-content-between align-items-center"><strong>'+(price?money(price):"View details")+'</strong><button class="btn btn-sm btn-outline-dark rounded-pill" data-service-detail="'+i+'">Details</button></div></div></article></div>'}).join(""):(tab==="activities"?'<div class="col-12"><div class="service-empty"><i class="bi bi-compass"></i><h5>No published activities yet</h5><p>Tell us what you would like to experience. RoamingIQ will confirm the supplier, availability and final price before you commit.</p><button type="button" class="btn btn-outline-dark rounded-pill px-4 mt-2" data-request-activity>Request an activity</button></div></div>':'<div class="col-12"><div class="service-empty"><i class="bi bi-search"></i><h5>No '+(tab==="stays"?"stays":"bus schedules")+' found</h5><p>Try another destination or search again later.</p></div></div>') }catch(e){box.innerHTML='<div class="col-12"><div class="alert alert-warning d-flex flex-column flex-sm-row align-items-sm-center justify-content-between gap-3" role="alert"><span>'+esc(e.message)+'</span><button type="button" class="btn btn-outline-dark btn-sm" data-service-retry>Try again</button></div></div>'}}
function requestActivityQuote(){
 const destination=$("#serviceQuery")?.value.trim()||"";
 const category=$("#serviceCategory")?.value||"";
 if(!state.user){authOpen();toast("Sign in to request an activity.");return}
 modal("accountModal").show();
 openNewCustomerSupport();
 const form=$("#customerSupportCreate");
 if(form){
  form.elements.subject.value="Activity request"+(destination?" — "+destination:"");
  form.elements.category.value="CUSTOM_TRIP";
  form.elements.message.value="I'd like RoamingIQ to arrange an activity or local experience.\n\nDestination / keyword: "+(destination||"To be discussed")+"\nPreferred activity category: "+(category||"Any") +"\n\nPlease suggest verified operators, available dates, inclusions, safety requirements and the final price before confirming any booking or payment.";
 }
}
function showServiceDetail(i){
 const x=serviceItems[i];if(!x)return;
 const title=x.title||x.name||((x.origin_name||x.origin)+" to "+(x.destination_name||x.destination));
 const isActivity=activeServiceTab==="activities";
 const dates=activitySessions(x);
 const price=Number(x.discounted_price_inr)>0?x.discounted_price_inr:x.price_inr;
 const highlights=Array.isArray(x.highlights)&&x.highlights.length?'<h6 class="mt-3">Highlights</h6><ul>'+x.highlights.map(v=>'<li>'+esc(v)+'</li>').join("")+'</ul>':"";
 const inclusions=Array.isArray(x.inclusions)&&x.inclusions.length?'<h6 class="mt-3">Included</h6><ul>'+x.inclusions.map(v=>'<li>'+esc(v)+'</li>').join("")+'</ul>':"";
 const activityMeta=isActivity?'<div class="small text-muted mb-2">'+esc(x.duration||"Duration on confirmation")+' · '+(dates.length?Number(x.available_slots)+" places across all sessions":"Enquiries only")+'</div><div class="small"><strong>Published dates:</strong> '+(dates.length?dates.map(esc).join(" · "):"On request")+'</div>':"";
 const gallery=isActivity?packageDetailGallery({...x,cover_image_url:x.image_url||x.cover_image_url}):"";
 const exclusions=Array.isArray(x.exclusions)&&x.exclusions.length?'<h6>Not included</h6><ul>'+x.exclusions.map(v=>'<li>'+esc(v)+'</li>').join("")+'</ul>':"";
 const body=gallery+'<div class="d-flex gap-3 align-items-start"><div class="flex-grow-1"><h5>'+esc(title)+'</h5><p class="text-muted">'+esc(x.description||x.route_name||x.operator_name||"RoamingIQ travel option")+'</p><p>'+esc(x.location||x.destination||x.category||"")+'</p><strong>'+(price?money(price)+" per traveller":"Price on request")+'</strong>'+activityMeta+highlights+inclusions+exclusions+'</div></div>';
 const action=isActivity?(dates.length&&Number(x.available_slots||0)>0?'<button class="btn btn-brand rounded-pill" data-book-activity="'+esc(x.id)+'">Book this experience</button>':'<button class="btn btn-brand rounded-pill" data-enquire-activity="'+esc(x.id)+'">Ask about availability</button>'):"";
 const modalHtml='<div class="modal fade" id="serviceDetailModal" tabindex="-1"><div class="modal-dialog modal-dialog-centered modal-dialog-scrollable modal-lg"><div class="modal-content auth-modal"><div class="modal-header"><h5 class="modal-title">Explore details</h5><button class="btn-close" data-bs-dismiss="modal"></button></div><div class="modal-body">'+body+'</div><div class="modal-footer"><button class="btn btn-outline-secondary" data-bs-dismiss="modal">Close</button>'+action+'</div></div></div></div>';
 $("#serviceDetailModal")?.remove();document.body.insertAdjacentHTML("beforeend",modalHtml);modal("serviceDetailModal").show();
}
async function operatorLogin(e){e.preventDefault();const f=new FormData(e.currentTarget),status=$("#operatorLoginStatus");try{const d=await api("/auth/operator/login",{method:"POST",auth:false,body:JSON.stringify({email:f.get("email"),password:f.get("password")})});state.operatorToken=d.token;localStorage.setItem("ri_operator_token",d.token);$("#operatorBusinessName").textContent=d.business_name||"Partner workspace";$("#operatorLoginView").classList.add("d-none");$("#operatorDashboard").classList.remove("d-none");await loadOperatorDashboard()}catch(err){status.textContent=err.message;status.className="small mt-3 text-danger"}}async function loadOperatorDashboard(){loadOperatorPackageServices().catch(()=>{});const results=await Promise.allSettled([api("/operators/me/profile"),api("/operators/me/reports"),api("/operators/me/bookings?limit=100"),api("/operators/me/inventory"),api("/operators/me/settlements")]);if(results.every(x=>x.status==="rejected"))throw results[0].reason;const value=n=>results[n].status==="fulfilled"?results[n].value:{};const p=value(0),r=value(1),b=results[2].status==="fulfilled"?results[2].value:[],i=value(3),s=value(4);const failed=results.map((x,n)=>x.status==="rejected"?["profile","reports","bookings","inventory","settlements"][n]:null).filter(Boolean);if(failed.length)toast("Some partner data could not be loaded: "+failed.join(", ")+". Use Refresh to retry.","error");$("#operatorBusinessName").textContent=p.business_name||"Partner workspace";$("#operatorProfile").innerHTML='<form id="operatorProfileForm" class="small"><div class="mb-2"><label class="form-label">Business name</label><input class="form-control form-control-sm" name="business_name" maxlength="120" required value="'+esc(p.business_name||"")+'"></div><div class="mb-2"><label class="form-label">Contact person</label><input class="form-control form-control-sm" name="contact_name" maxlength="120" required value="'+esc(p.contact_name||"")+'"></div><div class="mb-2"><label class="form-label">Business category</label><input class="form-control form-control-sm" name="category" maxlength="80" required value="'+esc(p.category||"")+'"></div><div class="mb-2"><label class="form-label">Login email</label><input class="form-control form-control-sm" value="'+esc(p.contact_email||"")+'" disabled></div><span class="badge text-bg-light mb-2">'+esc(p.status||"")+'</span><button class="btn btn-sm btn-outline-dark w-100" type="submit">Save business profile</button></form>';const k=[["Bookings",r.total_bookings||0],["Confirmed",r.confirmed_bookings||0],["Gross revenue",money(r.gross_revenue_inr||0)],["Published stays",r.published_stays||0]];$("#operatorKpis").innerHTML=k.map(x=>'<div class="col-6 col-xl-3"><div class="operator-kpi"><small>'+x[0]+'</small><strong>'+x[1]+'</strong></div></div>').join("");const rows=Array.isArray(b)?b:[];$("#operatorBookings").innerHTML=rows.length?rows.map(x=>'<tr><td>'+esc(x.reference_number||x.id)+'</td><td>'+esc(x.guest_name||"Customer")+'</td><td>'+esc(x.item_title||"Booking")+'</td><td>'+money(x.amount_paid_inr||0)+'</td><td>'+esc(x.status||"")+'</td><td>'+(["REQUESTED","PENDING_OPERATOR_CONFIRMATION"].includes(String(x.status||"").toUpperCase())?'<button class="btn btn-sm btn-success" data-operator-action="ACCEPT" data-booking-id="'+esc(x.id)+'">Accept</button> <button class="btn btn-sm btn-outline-danger" data-operator-action="REJECT" data-booking-id="'+esc(x.id)+'">Reject</button> ':"")+'<button class="btn btn-sm btn-outline-secondary mt-1" data-operator-notes="'+esc(x.id)+'" data-current-notes="'+esc(x.operational_notes||"")+'">Notes</button>'+'</td></tr>').join(""):'<tr><td colspan="6" class="text-muted">No bookings assigned yet.</td></tr>';const inv=i||{},stays=inv.stays||[],buses=inv.transport_schedules||[];const opType=String(inv.operator_type||p.operator_type||"").toUpperCase();const packageRows=inv.packages||[],activityRows=inv.activities||[];const packageForm=opType==="PACKAGE_PROVIDER"?'<div class="border rounded-3 p-3 mt-3"><h6 class="mb-1">Create a travel package</h6><p class="small text-muted">New operator packages are submitted as drafts for review.</p><form id="operatorPackageForm" class="row g-2"><div class="col-12"><label class="form-label small">Package title</label><input class="form-control form-control-sm" name="title" required maxlength="140"></div><div class="col-md-6"><label class="form-label small">Destination</label><input class="form-control form-control-sm" name="destination" required></div><div class="col-md-6"><label class="form-label small">Category</label><input class="form-control form-control-sm" name="category" value="GROUP" required></div><div class="col-md-4"><label class="form-label small">Price (₹)</label><input class="form-control form-control-sm" type="number" min="1" name="price_inr" required></div><div class="col-md-4"><label class="form-label small">Discounted price (₹)</label><input class="form-control form-control-sm" type="number" min="0" name="discounted_price_inr" value="0"></div><div class="col-md-4"><label class="form-label small">Days</label><input class="form-control form-control-sm" type="number" min="1" name="duration_days" value="3" required></div><div class="col-md-4"><label class="form-label small">Nights</label><input class="form-control form-control-sm" type="number" min="0" name="duration_nights" value="2" required></div><div class="col-md-4"><label class="form-label small">Min group</label><input class="form-control form-control-sm" type="number" min="1" name="min_group_size" value="1"></div><div class="col-md-4"><label class="form-label small">Max group</label><input class="form-control form-control-sm" type="number" min="1" name="max_group_size" value="20"></div><div class="col-12"><label class="form-label small">Cover image URL</label><input class="form-control form-control-sm" type="url" name="cover_image_url" placeholder="https://…" required></div><div class="col-12"><label class="form-label small">Description</label><textarea class="form-control form-control-sm" name="description" rows="3" required></textarea></div><div class="col-12"><label class="form-label small">Highlights (one per line)</label><textarea class="form-control form-control-sm" name="highlights" rows="2"></textarea></div><div class="col-12"><label class="form-label small">Departure dates (YYYY-MM-DD, one per line)</label><textarea class="form-control form-control-sm" name="departure_dates" rows="2"></textarea></div><div class="col-12"><button class="btn btn-sm btn-brand" type="submit">Submit package for review</button></div></form></div>':'<div class="small text-muted mt-3">Package creation is available to Package Provider accounts.</div>';const activityForm=opType==="STAYS_PROVIDER"?'<div class="border rounded-3 p-3 mt-3"><h6 class="mb-1">Create an activity</h6><p class="small text-muted">New activities are submitted as drafts for review.</p><form id="operatorActivityForm" class="row g-2"><div class="col-12"><label class="form-label small">Activity title</label><input class="form-control form-control-sm" name="title" required maxlength="140"></div><div class="col-md-6"><label class="form-label small">Category</label><input class="form-control form-control-sm" name="category" value="Adventure" required></div><div class="col-md-6"><label class="form-label small">Destination</label><input class="form-control form-control-sm" name="destination" required></div><div class="col-md-6"><label class="form-label small">Location</label><input class="form-control form-control-sm" name="location" required></div><div class="col-md-6"><label class="form-label small">Duration</label><input class="form-control form-control-sm" name="duration" placeholder="3 hours" required></div><div class="col-md-4"><label class="form-label small">Price (₹)</label><input class="form-control form-control-sm" type="number" min="0" name="price_inr" required></div><div class="col-md-4"><label class="form-label small">Discounted price (₹)</label><input class="form-control form-control-sm" type="number" min="0" name="discounted_price_inr" value="0"></div><div class="col-md-4"><label class="form-label small">Available slots</label><input class="form-control form-control-sm" type="number" min="0" name="available_slots" value="15"></div><div class="col-12"><label class="form-label small">Image URL</label><input class="form-control form-control-sm" type="url" name="image_url" placeholder="https://…" required></div><div class="col-12"><label class="form-label small">Description</label><textarea class="form-control form-control-sm" name="description" rows="3" required></textarea></div><div class="col-12"><button class="btn btn-sm btn-brand" type="submit">Submit activity for review</button></div></form></div>':'<div class="small text-muted mt-3">Activity creation is available to Stays Provider accounts.</div>';$("#operatorInventory").innerHTML='<div class="d-flex justify-content-between align-items-center mb-2"><span class="small text-muted">'+stays.length+' stays · '+buses.length+' transport schedules · '+activityRows.length+' activities · '+packageRows.length+' packages</span></div>'+(stays.length?'<h6 class="mt-3">Stay availability</h6>'+stays.map(x=>'<form class="operator-inventory-form border rounded-3 p-3 mb-2" data-inventory-kind="stay" data-inventory-id="'+esc(x.id)+'"><strong>'+esc(x.name||x.title||"Stay")+'</strong><div class="row g-2 mt-1"><div class="col-6"><label class="form-label small mb-1">Available rooms</label><input class="form-control form-control-sm" type="number" min="0" name="available_rooms" value="'+Number(x.available_rooms||0)+'" required></div><div class="col-6"><label class="form-label small mb-1">Price / night (₹)</label><input class="form-control form-control-sm" type="number" min="0" name="price_per_night_inr" value="'+Number(x.price_per_night_inr||0)+'" required></div></div><button class="btn btn-sm btn-outline-dark rounded-pill mt-2">Save stay availability</button></form>').join(""):'<p class="small text-muted mt-3">No stays registered.</p>')+(buses.length?'<h6 class="mt-4">Transport seat availability</h6>'+buses.map(x=>'<form class="operator-inventory-form border rounded-3 p-3 mb-2" data-inventory-kind="bus" data-inventory-id="'+esc(x.id)+'"><strong>'+esc((x.origin_name||"Origin")+" → "+(x.destination_name||"Destination"))+'</strong><div class="row g-2 mt-1"><div class="col-6"><label class="form-label small mb-1">Available seats</label><input class="form-control form-control-sm" type="number" min="0" name="available_seats" value="'+Number(x.live_available_seats||0)+'" required></div><div class="col-6"><label class="form-label small mb-1">Fare (₹)</label><input class="form-control form-control-sm" type="number" min="0" name="price_inr" value="'+Number(x.min_fare_inr||0)+'" required></div></div><button class="btn btn-sm btn-outline-dark rounded-pill mt-2">Save seat availability</button></form>').join(""):'<p class="small text-muted mt-3">No transport schedules registered.</p>')+'<h6 class="mt-4">Your listings</h6><div class="small">'+(packageRows.length?packageRows.map(x=>'<div class="d-flex justify-content-between align-items-center gap-2 border-bottom py-2"><span class="text-truncate">'+esc(x.title||"Package")+' <span class="badge text-bg-light">'+esc(x.status||"")+'</span></span><button type="button" class="btn btn-sm btn-outline-dark" data-operator-edit="package" data-operator-id="'+esc(x.id)+'">Edit</button></div>').join(""):'<div class="text-muted py-1">No packages yet.</div>')+(activityRows.length?activityRows.map(x=>'<div class="d-flex justify-content-between align-items-center gap-2 border-bottom py-2"><span class="text-truncate">'+esc(x.title||"Activity")+' <span class="badge text-bg-light">'+esc(x.status||"")+"</span></span><button type=\"button\" class=\"btn btn-sm btn-outline-dark\" data-operator-edit=\"activity\" data-operator-id=\""+esc(x.id)+"\">Edit</button></div>").join(""):'<div class="text-muted py-1">No activities yet.</div>')+'</div>'+packageForm+activityForm;$("#operatorSettlements").innerHTML='<div class="d-flex justify-content-between"><span>Gross volume</span><strong>'+money(s.total_gross_volume_inr||0)+'</strong></div><div class="d-flex justify-content-between mt-2"><span>Platform fee ('+esc(s.commission_rate_percent||10)+'%)</span><strong>'+money(s.platform_commission_inr||0)+'</strong></div><hr><div class="d-flex justify-content-between"><strong>Net payable</strong><strong>'+money(s.net_payable_inr||0)+'</strong></div><small class="text-muted d-block mt-2">'+esc(s.next_settlement_cycle||"Settlement schedule pending")+'</small>'}async function loadOperatorPackageServices(){
 const host=$("#operatorPackageServices");if(!host)return;
 host.innerHTML='<span class="text-muted">Loading assigned package services…</span>';
 try{
  const response=await api("/operators/me/package-services");
  const rows=Array.isArray(response)?response:(response.services||[]);
  host.innerHTML=rows.length?rows.map(x=>'<form class="border rounded-3 p-3 mb-2 operator-package-service" data-service-id="'+esc(x.id)+'"><div class="d-flex justify-content-between gap-2"><div><strong>'+esc(x.package_title||"Package")+'</strong><div class="small text-muted">'+esc(x.package_destination||"")+' · '+esc(x.departure_date||"")+'</div></div><span class="badge text-bg-light align-self-start">'+esc(x.service_type||"SERVICE")+'</span></div><div class="mt-2">'+esc(x.service_name||x.supplier_name||"Assigned service")+'</div><div class="small text-muted mb-2">Availability: '+esc(x.availability_status||"UNVERIFIED")+' · Fulfilment: '+esc(x.confirmation_status||"PENDING")+'</div><div class="row g-2"><div class="col-md-6"><label class="form-label small mb-1">Supplier / booking reference</label><input class="form-control form-control-sm" name="inventory_reference" value="'+esc(x.inventory_reference||"")+'" placeholder="Supplier PNR / voucher / booking ref"></div><div class="col-md-6"><label class="form-label small mb-1">Evidence URL (optional)</label><input class="form-control form-control-sm" type="url" name="evidence_url" value="'+esc(x.evidence_url||"")+'" placeholder="https://…"></div><div class="col-12"><label class="form-label small mb-1">Availability</label><select class="form-select form-select-sm" name="availability_status"><option '+(x.availability_status==="UNVERIFIED"?"selected":"")+' value="UNVERIFIED">Unverified</option><option '+(x.availability_status==="AVAILABLE"?"selected":"")+' value="AVAILABLE">Available</option><option '+(x.availability_status==="ON_HOLD"?"selected":"")+' value="ON_HOLD">On hold</option><option '+(x.availability_status==="SOLD_OUT"?"selected":"")+' value="SOLD_OUT">Sold out</option></select></div></div><div class="d-flex gap-2 mt-2"><button class="btn btn-sm btn-outline-dark" type="submit">Save update</button><button class="btn btn-sm btn-success" type="button" data-confirm-package-service>Confirm fulfilled</button></div></form>').join(""):'<div class="text-muted py-2">No package services have been assigned to your operator account yet. RoamingIQ admin assigns services to the relevant package and departure.</div>';
 }catch(error){host.innerHTML='<div class="alert alert-warning mb-0">'+esc(error.message||"Package service assignments are unavailable.")+'</div>'}
}
async function saveOperatorPackageService(form,confirm){
 const id=encodeURIComponent(form.dataset.serviceId),data=new FormData(form);
 const body={availability_status:String(data.get("availability_status")||"UNVERIFIED"),inventory_reference:String(data.get("inventory_reference")||"").trim(),evidence_url:String(data.get("evidence_url")||"").trim()};
 if(confirm){if(!body.inventory_reference&&!body.evidence_url){toast("Add a supplier reference or evidence URL before confirming.","error");return}body.confirmation_status="CONFIRMED";body.availability_status="AVAILABLE"}
 const buttons=form.querySelectorAll("button");buttons.forEach(b=>b.disabled=true);
 try{await api("/operators/me/package-services/"+id,{method:"PATCH",body:JSON.stringify(body)});toast(confirm?"Package service marked fulfilled.":"Package service update saved.");await loadOperatorPackageServices()}catch(error){toast(error.message,"error")}finally{buttons.forEach(b=>b.disabled=false)}
}
async function editOperatorListing(kind,id){try{const item=await api((kind==="package"?"/packages/":"/activities/")+encodeURIComponent(id)+(kind==="package"?"/manage":""));const ask=(label,value)=>{const v=prompt(label,value==null?"":String(value));return v===null?null:v.trim()};const title=ask("Listing title",item.title);if(title===null)return;const destination=ask("Destination",item.destination);if(destination===null)return;const priceText=ask("Price in INR",item.price_inr);if(priceText===null)return;const price=Number(priceText);if(!Number.isInteger(price)||price<0){toast("Enter a valid whole-number price.","error");return}const description=ask("Description",item.description);if(description===null)return;const body={title,destination,price_inr:price,description};if(kind==="package"){const image=ask("Cover image URL",item.cover_image_url);if(image===null)return;body.cover_image_url=image}else{const location=ask("Activity location",item.location);if(location===null)return;body.location=location;const image=ask("Image URL",item.image_url);if(image===null)return;body.image_url=image;const sessions=ask("Sessions (YYYY-MM-DD HH:MM-HH:MM, separated by commas)",(item.schedules||[]).join(", "));if(sessions===null)return;body.schedules=sessions.split(",").map(s=>s.trim()).filter(Boolean);const places=ask("Remaining places shared across sessions",item.available_slots);if(places===null)return;body.available_slots=Number(places);if(!Number.isInteger(body.available_slots)||body.available_slots<0)return toast("Enter a valid capacity.","error")}await api((kind==="package"?"/packages/":"/activities/")+encodeURIComponent(id),{method:"PUT",body:JSON.stringify(body)});toast(kind==="package"?"Package updated and returned to draft for admin review.":"Activity updated.");await loadOperatorDashboard()}catch(err){toast(err.message,"error")}}async function editOperatorBookingNotes(id,currentNotes){const notes=prompt("Operational notes for this booking (visible to your operations team):",currentNotes||"");if(notes===null)return;try{await api("/operators/me/bookings/"+encodeURIComponent(id)+"/notes",{method:"PATCH",body:JSON.stringify({operational_notes:notes})});toast("Booking notes saved.");await loadOperatorDashboard()}catch(e){toast(e.message,"error")}}async function operatorAction(id,action){const reason=action==="REJECT"?prompt("Reason for rejecting this booking?")||"":"";if(action==="REJECT"&&!reason)return;try{await api("/operators/me/bookings/"+encodeURIComponent(id)+"/action",{method:"POST",body:JSON.stringify({action,reason})});toast("Booking "+action.toLowerCase()+"ed.");await loadOperatorDashboard()}catch(e){toast(e.message,"error")}}async function submitOperatorListing(e){const form=e.target;if(!["operatorPackageForm","operatorActivityForm"].includes(form.id))return;e.preventDefault();const f=new FormData(form),get=k=>String(f.get(k)||"").trim(),num=(k,d=0)=>Number(f.get(k)??d),lines=k=>get(k).split(/\r?\n/).map(x=>x.trim()).filter(Boolean),btn=form.querySelector('button[type="submit"]');let path,body;if(form.id==="operatorPackageForm"){if(num("discounted_price_inr")>0&&num("discounted_price_inr")>num("price_inr")){toast("Discounted price cannot exceed the package price.","error");return}body={title:get("title"),destination:get("destination"),category:get("category"),description:get("description"),highlights:lines("highlights"),cover_image_url:get("cover_image_url"),gallery:[],price_inr:num("price_inr"),discounted_price_inr:num("discounted_price_inr"),duration_days:num("duration_days"),duration_nights:num("duration_nights"),inclusions:[],exclusions:[],terms:[],itinerary:[],min_group_size:num("min_group_size",1),max_group_size:num("max_group_size",20),status:"DRAFT",booking_deadline_days:3,departure_dates:lines("departure_dates")};path="/packages"}else{body={title:get("title"),category:get("category"),location:get("location"),destination:get("destination"),duration:get("duration"),price_inr:num("price_inr"),discounted_price_inr:num("discounted_price_inr"),rating:4.8,difficulty:"Easy",image_url:get("image_url"),gallery:[],description:get("description"),highlights:[],inclusions:[],is_group_booking:true,is_standalone:true,availability_type:"ADMIN_MANAGED",available_slots:num("available_slots",15),schedules:[],status:"DRAFT"};path="/activities"}if(!body.title||!body.destination||!body.description||body.price_inr<0){toast("Please complete the required listing details.","error");return}btn.disabled=true;try{const result=await api(path,{method:"POST",body:JSON.stringify(body)});toast((form.id==="operatorPackageForm"?"Package":"Activity")+" submitted as a draft for admin review.");form.reset();await loadOperatorDashboard()}catch(err){toast(err.message,"error")}finally{btn.disabled=false}}
async function saveOperatorProfile(e){if(e.target.id!=="operatorProfileForm")return;e.preventDefault();const form=e.target,f=new FormData(form),btn=form.querySelector("button[type=submit]");btn.disabled=true;try{await api("/operators/me/profile",{method:"PUT",body:JSON.stringify({business_name:String(f.get("business_name")||"").trim(),contact_name:String(f.get("contact_name")||"").trim(),category:String(f.get("category")||"").trim()})});toast("Business profile updated.");await loadOperatorDashboard()}catch(err){toast(err.message,"error")}finally{btn.disabled=false}}
async function saveOperatorInventory(e){const form=e.target.closest(".operator-inventory-form");if(!form)return;e.preventDefault();const data=Object.fromEntries(new FormData(form).entries());Object.keys(data).forEach(k=>data[k]=Number(data[k]));const kind=form.dataset.inventoryKind,id=encodeURIComponent(form.dataset.inventoryId);const path=kind==="stay"?"/operators/me/stays/"+id+"/availability":"/operators/me/buses/"+id+"/availability";const btn=form.querySelector("button");btn.disabled=true;try{await api(path,{method:"PATCH",body:JSON.stringify(data)});toast("Availability updated.");await loadOperatorDashboard()}catch(err){toast(err.message,"error")}finally{btn.disabled=false}}
function showOperator(){state.operatorToken=localStorage.getItem("ri_operator_token")||"";if(state.operatorToken){$("#operatorLoginView").classList.add("d-none");$("#operatorDashboard").classList.remove("d-none");loadOperatorDashboard().catch(e=>{localStorage.removeItem("ri_operator_token");state.operatorToken="";$("#operatorDashboard").classList.add("d-none");$("#operatorLoginView").classList.remove("d-none");$("#operatorLoginStatus").textContent=e.message})}}


let attractionPhotoOffset=0,attractionPhotoVersion=0,attractionPhotoBusy=false;
async function loadAttractionPhotos(offset=0){
 const host=$("#attractionPhotoRows"),status=$("#attractionPhotoStatus");
 if(!host||attractionPhotoBusy)return;
 const version=++attractionPhotoVersion,limit=20;
 host.textContent="Loading attraction photos…";
 $("#attractionPhotoPrev").disabled=true;$("#attractionPhotoNext").disabled=true;
 const params=new URLSearchParams({search:$("#attractionPhotoQuery").value.trim(),needs_photo:$("#attractionPhotoFilter").value,limit,offset});
 try{
  const data=await api("/destinations/admin/attraction-photos?"+params,{cache:"no-store"});
  if(version!==attractionPhotoVersion)return;
  const rows=data.items||[];
  if(!rows.length&&offset>0){return loadAttractionPhotos(Math.max(0,offset-limit))}
  attractionPhotoOffset=offset;
  status.textContent=data.pending+" of "+data.catalogue_total+" attractions need photos. "+(rows.length?(offset+1)+"–"+(offset+rows.length)+" of "+data.total+" matching records.":"No matching records.");
  host.replaceChildren();
  rows.forEach(a=>{
   const card=document.createElement("form");
   card.className="border rounded-3 p-3 mb-2";
   card.innerHTML='<div class="d-flex flex-wrap gap-2 align-items-start"><div class="flex-grow-1"><strong>'+esc(a.name)+'</strong><div class="small text-muted">'+esc(a.destination)+' · '+esc(a.location||a.slug)+'</div><span class="badge text-bg-'+(a.needs_photo?'warning':'success')+'">'+(a.needs_photo?'Needs photo':'Photo available')+'</span></div><div data-current></div></div><div class="small my-2">'+esc((a.image_gallery||[]).length)+' additional photos</div><label class="w-100">Upload photos<input type="file" name="photos" multiple accept="image/jpeg,image/png,image/webp" class="form-control" required></label><div data-previews class="d-flex flex-wrap gap-2 my-2"></div><label class="w-100">Photo action<select name="mode" class="form-select"><option value="replace">Replace main photo (keep genuine old photo in gallery)</option><option value="append">Add to existing gallery</option></select></label><label class="w-100">Photographer / owner<input name="attribution" maxlength="300" class="form-control" required placeholder="Name or RoamingIQ, if owned by RoamingIQ"></label><label class="w-100">Caption (optional)<input name="caption" maxlength="500" class="form-control"></label><label class="w-100">License URL (optional for owned or expressly permitted photos)<input type="url" name="license_url" maxlength="1000" class="form-control"></label><label class="form-check my-2"><input type="checkbox" name="rights" class="form-check-input" required><span class="form-check-label">I confirm these photos show this attraction and I have permission to publish them.</span></label><button type="submit" class="btn btn-brand">Upload & save photos</button><p data-photo-result class="small mt-2 mb-0" role="status"></p>';
   const current=card.querySelector("[data-current]");
   if(/^https:\/\//i.test(a.image_url||"")){
    const img=document.createElement("img");img.src=a.image_url;img.alt=a.needs_photo?"Current stock image":"Current attraction photo";img.width=110;img.height=78;img.className="rounded object-fit-cover";img.loading="lazy";img.referrerPolicy="no-referrer";current.append(img);
   }else current.textContent="No photo";
   const picker=card.elements.photos,result=card.querySelector("[data-photo-result]"),button=card.querySelector("[type=submit]"),preview=card.querySelector("[data-previews]");
   if(a.needs_photo)card.elements.mode.value="replace";
   let uploaded=[],selected=[],objectUrls=[];
   const clearPreviews=()=>{objectUrls.forEach(u=>URL.revokeObjectURL(u));objectUrls=[];preview.replaceChildren()};
   picker.addEventListener("change",()=>{
    clearPreviews();uploaded=[];selected=Array.from(picker.files||[]);
    if(selected.length>5||selected.some(f=>!["image/jpeg","image/png","image/webp"].includes(f.type)||!f.size||f.size>5242880)){
     picker.value="";selected=[];result.textContent="Choose one to five JPG, PNG or WebP photos up to 5 MB each.";return
    }
    for(const file of selected){
     const img=document.createElement("img"),url=URL.createObjectURL(file);objectUrls.push(url);img.src=url;img.width=80;img.height=60;img.className="rounded object-fit-cover";img.alt=file.name;preview.append(img);
    }
    result.textContent=selected.length+" selected. First photo becomes main when replacing.";
   });
   card.onsubmit=async e=>{
    e.preventDefault();
    if(attractionPhotoBusy)return;
    if(!state.adminToken||CFG.previewMode){result.textContent="Sign in as an administrator on RoamingIQ.in.";return}
    if(!selected.length||!card.elements.rights.checked)return;
    const token=state.adminToken,metadata={mode:card.elements.mode.value,expected_image_url:a.image_url||"",attribution:card.elements.attribution.value.trim(),caption:card.elements.caption.value.trim(),license_url:card.elements.license_url.value.trim(),rights_confirmed:true};
    if(!metadata.attribution){result.textContent="Enter a photographer or owner.";return}
    attractionPhotoBusy=true;button.disabled=true;
    const controls=Array.from(card.querySelectorAll("input,select,button"));controls.forEach(el=>el.disabled=true);
    let saved=false;
    try{
     for(let i=uploaded.length;i<selected.length;i++){
      if(token!==state.adminToken||!card.isConnected)throw Error("Admin session changed. Sign in again.");
      result.textContent="Uploading "+(i+1)+" of "+selected.length+"…";
      const body=new FormData();body.append("folder","destinations");body.append("listing_id",a.destination_id);body.append("target_entity_type","attraction");body.append("file",selected[i]);
      const asset=await api("/media/upload",{method:"POST",body,timeoutMs:60000});
      if(!asset.asset_id||asset.approval_status!=="APPROVED"||!/^https:\/\//i.test(asset.secure_url||asset.url||""))throw Error("Storage did not return an approved photo.");
      uploaded.push(asset.asset_id);
     }
     if(token!==state.adminToken||!card.isConnected)throw Error("Admin session changed. Sign in again.");
     result.textContent="Saving attraction photos…";
     await api("/destinations/admin/attraction-photos/"+encodeURIComponent(a.destination_id)+"/"+encodeURIComponent(a.attraction_id),{method:"PATCH",body:JSON.stringify({...metadata,asset_ids:uploaded})});
     saved=true;clearPreviews();toast("Attraction photos saved.");
    }catch(err){result.textContent=(err.message||"Photo upload failed.")+(uploaded.length?" "+uploaded.length+" file(s) uploaded; retry Save without selecting files again.":"")}
    finally{attractionPhotoBusy=false;controls.forEach(el=>el.disabled=false);button.disabled=false}
    if(saved)await loadAttractionPhotos(attractionPhotoOffset);
   };
   host.append(card);
  });
  $("#attractionPhotoPrev").disabled=offset===0;$("#attractionPhotoNext").disabled=offset+rows.length>=data.total;
 }catch(e){if(version===attractionPhotoVersion){host.textContent="Photo manager unavailable: "+e.message;status.textContent="Use Refresh photos to retry."}}
}
function initAttractionPhotos(){
 const search=$("#attractionPhotoSearch");if(!search)return;
 search.onsubmit=e=>{e.preventDefault();loadAttractionPhotos()};
 $("#attractionPhotoFilter").onchange=()=>loadAttractionPhotos();
 $("#attractionPhotoRefresh").onclick=()=>loadAttractionPhotos(attractionPhotoOffset);
 $("#attractionPhotoPrev").onclick=()=>loadAttractionPhotos(Math.max(0,attractionPhotoOffset-20));
 $("#attractionPhotoNext").onclick=()=>loadAttractionPhotos(attractionPhotoOffset+20);
}
function attractionPhotos(a){
 const primary={...a,license_attribution:a.image_attribution||a.license_attribution||""};
 if(/unsplash/i.test(a.image_url||""))primary.image_caption="Illustrative stock photo — genuine attraction photograph pending.";
 const gallery=Array.isArray(a.image_gallery)?a.image_gallery:[];
 return destinationPhoto(primary)+gallery.slice(0,12).map(p=>destinationPhoto({...p,name:a.name,license_attribution:p.image_attribution||""})).join("");
}

let destinationOffset=0,destinationVersion=0;
async function loadAdminDestinations(offset=0){
 const host=$("#adminDestinationsTable"),version=++destinationVersion;
 host.textContent="Loading destinations…";
 const params=new URLSearchParams({limit:25,offset,search:$("#destQuery").value.trim(),status:$("#destFilter").value});
 try{
  const d=await api("/destinations/admin/list?"+params,{cache:"no-store"});
  if(version!==destinationVersion)return;
  const rows=d.destinations;destinationOffset=offset;
  $("#destPrev").disabled=!offset;$("#destNext").disabled=offset+rows.length>=d.total;
  $("#destCount").textContent=rows.length?(offset+1)+"–"+(offset+rows.length)+" of "+d.total:"No matching destinations";
  host.innerHTML=rows.map(x=>{
   const id=esc(x.id),published=x.status==="PUBLISHED";
   return '<div class="py-3 border-bottom d-flex flex-wrap justify-content-between gap-2"><div><strong>'+esc(x.name)+'</strong><small class="d-block">'+esc(x.state)+' · '+esc(x.status)+'</small></div><div class="d-flex flex-wrap gap-2"><button class="btn btn-sm btn-outline-dark" data-dest-edit="'+id+'">Preview & edit</button><button class="btn btn-sm btn-outline-dark" data-destination-status="'+id+'" data-next-status="'+(published?"DRAFT":"PUBLISHED")+'">'+(published?"Unpublish":"Publish")+'</button>'+(x.status==="ARCHIVED"?'':'<button class="btn btn-sm btn-outline-danger" data-destination-status="'+id+'" data-next-status="ARCHIVED">Archive</button>')+'</div></div>';
  }).join("");
 }catch(e){if(version===destinationVersion)host.textContent="Destinations unavailable. "+e.message}
}
function initDestinations(){
 initAttractionPhotos();
 const form=$("#destEdit"),notice=$("#destNotice");
 let editing="",version=0,original=[];
 $("#destSearch").onsubmit=e=>{e.preventDefault();loadAdminDestinations()};
 $("#destNext").onclick=()=>loadAdminDestinations(destinationOffset+25);
 $("#destPrev").onclick=()=>loadAdminDestinations(Math.max(0,destinationOffset-25));
 $("#destCancel").onclick=()=>{version++;form.reset();form.hidden=true};
 async function edit(id){
  const ticket=++version;form.hidden=true;form.reset();notice.textContent=id?"Opening guide…":"";
  try{
   const data=id?(await api("/destinations/"+encodeURIComponent(id)+"/preview",{cache:"no-store"})).preview:{};
   if(version!==ticket)return;
   editing=id;original=data.gallery||[];
   for(const k of ["name","state","overview","description","cover_image_url"])form.elements[k].value=data[k]||"";
   form.elements.gallery_text.value=original.map(photoUrl).join("\n");
   form.elements.gallery_text.dispatchEvent(new Event("input"));
   notice.textContent=id?"Editing "+data.name+" · "+data.status:"New draft";form.hidden=false;form.scrollIntoView({block:"start"});
  }catch(e){notice.textContent=e.message}
 }
 function photoUrl(x){return typeof x==="string"?x:x.url||x.image_url||x.cover_image_url||""}
 $("#destCreate").onclick=()=>edit("");
 $("#adminDestinationsTable").onclick=e=>{const b=e.target.closest("[data-dest-edit]");if(b)edit(b.dataset.destEdit)};
 form.onsubmit=async e=>{
  e.preventDefault();const payload=Object.fromEntries(new FormData(form));
  const urls=payload.gallery_text.split(/\r?\n/).map(v=>v.trim()).filter(Boolean);
  if([payload.cover_image_url,...urls].some(u=>u&&!/^https:\/\//i.test(u))){notice.textContent="Use secure HTTPS image links.";return}
  if(original.some(x=>!photoUrl(x))){notice.textContent="Unrecognized existing media. Save blocked to preserve these records.";return}
  payload.gallery=urls.map(u=>original.find(x=>photoUrl(x)===u)||u);delete payload.gallery_text;
  if(!editing)payload.status="DRAFT";
  const button=form.querySelector('[type=submit]');button.disabled=true;
  try{
   await api("/destinations"+(editing?"/"+encodeURIComponent(editing):""),{method:editing?"PUT":"POST",body:JSON.stringify(payload)});
   form.hidden=true;notice.textContent="Saved. Publish drafts to show them on the website.";await loadAdminDestinations();
  }catch(e){notice.textContent=e.message}finally{button.disabled=false}
 };
}
async function loadAdminCustomRequests(){const host=$("#adminCustomRequestsTable");if(!host)return;host.innerHTML='<p class="text-muted">Loading requests…</p>';try{const d=await api("/trips/requests"),rows=d.requests||[];host.innerHTML=rows.length?'<table class="table align-middle"><thead><tr><th>Request</th><th>Traveller</th><th>Destination</th><th>Dates / duration</th><th>Status</th><th>Admin notes</th><th></th></tr></thead><tbody>'+rows.map(x=>'<tr data-custom-request="'+esc(x.id)+'"><td><strong>'+esc(x.id)+'</strong><small class="d-block text-muted">'+esc(x.created_at?new Date(Number(x.created_at)*1000).toLocaleDateString():"")+'</small></td><td>'+esc(x.owner_id||"—")+'</td><td>'+esc(x.destination||"—")+'</td><td>'+esc(x.duration_days||"—")+' days</td><td><select class="form-select form-select-sm" data-request-status>'+["RECEIVED","IN_REVIEW","PROPOSAL_SENT","ACCEPTED","REJECTED","CANCELLED"].map(v=>'<option '+(String(x.status).toUpperCase()===v?'selected':'')+'>'+v+'</option>').join("")+'</select></td><td><input class="form-control form-control-sm" data-request-notes value="'+esc(x.admin_notes||"")+'" placeholder="Internal note"></td><td><button class="btn btn-sm btn-brand" data-save-request="'+esc(x.id)+'">Save</button></td></tr>').join("")+'</tbody></table>':'<p class="text-muted">No custom trip requests are currently recorded.</p>'}catch(e){host.innerHTML='<div class="alert alert-warning">'+esc(e.message)+'</div>'}}
async function loadAdminKnowledge(){const host=$("#adminKnowledgeTable");if(!host)return;host.innerHTML='<p class="text-muted">Loading knowledge documents…</p>';try{const d=await api("/knowledge/documents?limit=200"),rows=d.documents||[];host.innerHTML=rows.length?'<table class="table align-middle"><thead><tr><th>Document</th><th>Category</th><th>Region</th><th>Enabled</th><th></th></tr></thead><tbody>'+rows.map(x=>'<tr><td><strong>'+esc(x.title||x.name||x.id)+'</strong><small class="d-block text-muted">'+esc(x.source||x.file_name||x.id)+'</small></td><td>'+esc(x.category||"—")+'</td><td>'+esc(x.region||"—")+'</td><td>'+((x.is_enabled??x.enabled)?"Enabled":"Disabled")+'</td><td><button class="btn btn-sm btn-outline-dark" data-knowledge-toggle="'+esc(x.id)+'" data-enabled="'+String(!(x.is_enabled??x.enabled))+'">'+((x.is_enabled??x.enabled)?"Disable":"Enable")+'</button></td></tr>').join("")+'</tbody></table>':'<p class="text-muted">No knowledge documents are indexed yet.</p>'}catch(e){host.innerHTML='<div class="alert alert-warning">'+esc(e.message)+'</div>'}}
async function loadAdminAiConfig(){const form=$("#adminAiConfigForm");if(!form)return;for(const el of form.elements)el.disabled=true;$("#adminAiConfigStatus").textContent="Loading AI settings…";try{const d=await api("/admin/ai/config"),c=d.config;if(!c||!Object.keys(c).length)throw Error("AI configuration unavailable.");Object.entries(c).forEach(([k,v])=>{const el=form.elements[k];if(!el||k==="credentials")return;if(el.type==="checkbox")el.checked=!!v;else el.value=v??""});const cr=c.credentials||{};$("#adminAiCredentials").textContent="Secret configuration: OpenAI "+(cr.openai_configured?"configured":"not configured")+" · Gemini "+(cr.gemini_configured?"configured":"not configured")+". Credentials are managed outside this admin form.";for(const el of form.elements)el.disabled=false;$("#adminAiConfigStatus").textContent="Loaded from backend."}catch(e){$("#adminAiConfigStatus").textContent=e.message;$("#adminAiConfigStatus").className="small ms-3 text-danger"}}
async function saveAdminAiConfig(e){e.preventDefault();const f=e.currentTarget,b={enabled:f.elements.enabled.value==="true",primary_provider:f.elements.primary_provider.value,fallback_provider:f.elements.fallback_provider.value,openai_model:f.elements.openai_model.value.trim(),gemini_model:f.elements.gemini_model.value.trim(),temperature:Number(f.elements.temperature.value),max_output_tokens:Number(f.elements.max_output_tokens.value),daily_limit_per_user:Number(f.elements.daily_limit_per_user.value),system_instructions:f.elements.system_instructions.value,require_admin_approval_for_publish:f.elements.require_admin_approval_for_publish.checked,allow_ai_package_drafts:f.elements.allow_ai_package_drafts.checked};try{await api("/admin/ai/config",{method:"PUT",body:JSON.stringify(b)});$("#adminAiConfigStatus").textContent="Saved successfully.";$("#adminAiConfigStatus").className="small ms-3 text-success"}catch(e){$("#adminAiConfigStatus").textContent=e.message;$("#adminAiConfigStatus").className="small ms-3 text-danger"}}
async function loadAdminReports(){
 const session=state.adminToken;
 if(session)window.RiqBusiness?.finance($("#adminFinance"),path=>{
  if(session!==state.adminToken)throw Error("Session changed.");
  return api(path,{cache:"no-store"});
 });
 const host=$("#adminReportsContent");if(!host)return;host.innerHTML='<div class="col-12"><div class="admin-card">Loading reports…</div></div>';try{const d=await api("/admin/reports"),r=d.stats||d;const cards=[["Registered users",r.total_registered_users??r.total_users??r.total_customers],["Bookings",r.total_bookings_count??r.total_bookings],["Confirmed bookings",r.confirmed_bookings_count??r.confirmed_bookings],["Verified ledger credits",r.verified_ledger_credits_inr===undefined?null:money(r.verified_ledger_credits_inr)],["Operators",r.total_operators??r.active_verified_operators]];host.innerHTML=cards.map(x=>'<div class="col-6 col-xl-4"><div class="admin-kpi"><span>'+esc(x[0])+'</span><strong>'+esc(x[1]??"—")+'</strong></div></div>').join("")+'<div class="col-12"><div class="admin-card"><p class="small text-muted mb-0">These are live reporting API values. A dash means the backend did not return that metric; no sample figures are inserted.</p></div></div>'}catch(e){host.innerHTML='<div class="col-12"><div class="alert alert-warning">'+esc(e.message)+'</div></div>'}}

async function testAdminAiEngine(e){
 e.preventDefault();
 const form=e.currentTarget,button=$("#adminAiTestButton"),status=$("#adminAiTestResult"),token=state.adminToken;
 if(!button||!status||button.disabled)return;
 if(!token||CFG.previewMode){status.textContent="Sign in as an administrator on RoamingIQ.in.";return;}
 const message=String(form.elements.message.value||"").trim().slice(0,4000);
 if(!message){status.textContent="Enter a travel question.";return;}
 button.disabled=true;status.textContent="Testing configured AI engine…";
 try{
  const config=await api("/admin/ai/config",{timeoutMs:12000});
  if(token!==state.adminToken)return;
  const provider=config.config?.primary_provider,model=config.config?.openai_model;
  const d=await api("/ai/chat",{method:"POST",timeoutMs:65000,body:JSON.stringify({message,history:[]})});
  if(token!==state.adminToken)return;
  if(d.source==="ai"&&typeof d.reply==="string"&&d.reply.trim()){
   status.textContent="Live AI response received. Configured primary: "+String(provider||"unknown")+(provider==="openai"?" · "+String(model||"unknown"):"")+(d.provider?" · Served by "+d.provider+" / "+d.model+" · "+d.duration_ms+" ms":". Actual serving provider is not reported by this endpoint.")+"\n\n"+d.reply;
  }else{status.textContent="Live AI not confirmed. Response source: "+String(d.source||"unknown")+(d.error_category?" · "+d.error_category:"")+". Offline results hidden. Retry when the provider is available.";}
 }catch(error){if(token===state.adminToken)status.textContent="AI test failed: "+String(error.message||"Request failed.");}
 finally{button.disabled=false;}
}
async function loadAdminAiEngine(){
 const host=$("#adminAiEngineContent"),token=state.adminToken;
 if(!host||!token)return;
 const version=String(Number(host.dataset.version||0)+1);
 host.dataset.version=version;
 host.innerHTML='<div class="col-12" role="status">Checking monitoring and alerts…</div>';
 const paths=["/admin/monitoring/summary","/admin/usage","/admin/services/public","/admin/alerts"];
 const titles=["Platform monitoring","AI usage","Public services","System alerts"];
 const reads=await Promise.allSettled(paths.map(path=>api(path,{cache:"no-store",timeoutMs:15000})));
 if(token!==state.adminToken||version!==host.dataset.version)return;
 // Older summaries counted only Razorpay. Never use those totals for PayPur.
 const metrics=reads[0].value?.metrics;
 if(metrics && metrics.alerts_available===undefined){
  let orders;
  try{orders=await api("/admin/payments/metrics",{cache:"no-store",timeoutMs:8000});}catch{}
  if(token!==state.adminToken||version!==host.dataset.version)return;
  reads[0].value={...reads[0].value,metrics:{...metrics,pending_payments:orders?.pending_payments,failed_payments:orders?.failed_transactions}};
 }
 const line=(label,value)=>'<div class="d-flex justify-content-between gap-2 py-2 border-bottom"><span>'+esc(label)+'</span><strong class="text-end text-break">'+esc(value??"Unavailable")+'</strong></div>';
 const ms=n=>Number.isFinite(n)?Math.round(n)+" ms":null;
 host.innerHTML=reads.map((r,i)=>{
  let body="";
  if(r.status!=="fulfilled"||!r.value)body='<p class="text-danger" role="alert">'+esc(r.reason?.message||"Unavailable. Refresh to retry.")+'</p>';
  else{
   const d=r.value,m=d.metrics||{};
   if(i===0){
    body=line("Service",d.service_status)+line("API",d.api_health)+line("Backend revision",d.revision)+line("Database",d.database_status?.connected===true?"Connected":d.database_status?.connected===false?"Disconnected":null)+line("Database check",ms(d.database_latency_ms))+line("Open alerts",m.alerts_available===false?null:m.active_system_alerts)+line("Pending payments",m.pending_payments)+line("Failed payments",m.failed_payments);
    body+='<h6 class="mt-3">Chat over the last 24 hours</h6>';
    body+=d.ai_chat_24h?.length?d.ai_chat_24h.map(x=>line((x.model||"Unknown")+" · "+x.status,x.requests+" requests · "+(ms(x.average_ms)||"No timing"))).join(""):"No chat measurements available.";
   }else if(i===1){
    body=line("Usage events",d.total_events)+line("Cache hits",d.cache_hits);
    body+=(d.recent||[]).slice(0,5).map(x=>line(x.model||x.route,(x.status||"Unknown")+" · "+(ms(x.duration_ms)||"No timing"))).join("");
   }else if(i===2){
    body=Object.entries(d.services||{}).map(([name,on])=>line(name.replaceAll("_"," "),on===true?"Enabled":on===false?"Disabled":null)).join("")||"Service settings unavailable.";
   }else{
    const open=(d.alerts||[]).filter(a=>a.status!=="RESOLVED");
    body=open.map(a=>'<div class="border-bottom py-2 text-break"><strong>'+esc(a.severity)+" · "+esc(a.category)+'</strong><p class="mb-2">'+esc(a.message)+'</p><button class="btn btn-outline-secondary btn-sm" data-resolve-alert="'+esc(a.id)+'">Mark resolved</button></div>').join("")||(!Array.isArray(d.alerts)?"Alert data unavailable.":"No open items in the latest "+d.alerts.length+" records.");
   }
  }
  return '<div class="col-12 col-xl-6"><div class="admin-card h-100 text-break"><h5>'+titles[i]+'</h5>'+body+'</div></div>';
 }).join("");
 host.querySelectorAll("[data-resolve-alert]").forEach(button=>button.onclick=async()=>{
  if(token!==state.adminToken||!confirm("Mark this alert resolved? This does not change the booking or payment."))return;
  button.disabled=true;
  try{await api("/admin/alerts/"+encodeURIComponent(button.dataset.resolveAlert)+"/resolve",{method:"POST"});await loadAdminAiEngine()}
  catch(err){button.disabled=false;toast(err.message||"Could not resolve this alert.","error")}
 });
}

function initOperatorEvents(){
 $("#operatorLoginForm")?.addEventListener("submit",operatorLogin);$("#operatorLogout")?.addEventListener("click",()=>{state.operatorToken="";localStorage.removeItem("ri_operator_token");$("#operatorDashboard").classList.add("d-none");$("#operatorLoginView").classList.remove("d-none")});$("#operatorRefresh")?.addEventListener("click",()=>loadOperatorDashboard().catch(e=>toast(e.message,"error")));$("#operatorPackageServiceRefresh")?.addEventListener("click",()=>loadOperatorPackageServices());$("#operatorPackageServices")?.addEventListener("submit",e=>{const f=e.target.closest(".operator-package-service");if(f){e.preventDefault();saveOperatorPackageService(f,false)}});$("#operatorPackageServices")?.addEventListener("click",e=>{const b=e.target.closest("[data-confirm-package-service]");if(b){const f=b.closest(".operator-package-service");if(f)saveOperatorPackageService(f,true)}});$("#operatorBookings")?.addEventListener("click",e=>{const n=e.target.closest("[data-operator-notes]");if(n){editOperatorBookingNotes(n.dataset.operatorNotes,n.dataset.currentNotes);return}const b=e.target.closest("[data-operator-action]");if(b)operatorAction(b.dataset.bookingId,b.dataset.operatorAction)});$("#operatorInventory")?.addEventListener("click",e=>{const b=e.target.closest("[data-operator-edit]");if(b)editOperatorListing(b.dataset.operatorEdit,b.dataset.operatorId)});$("#operatorInventory")?.addEventListener("submit",saveOperatorInventory);$("#operatorInventory")?.addEventListener("submit",submitOperatorListing);$("#operatorProfile")?.addEventListener("submit",saveOperatorProfile);
}
function initEvents(){
 bindImageUploads();
 $("#openSitePreview")?.addEventListener("click",event=>{
  const frame=$("#adminWebsiteFrame"),holder=frame.parentElement;
  const open=holder.classList.toggle("d-none")===false;
  event.currentTarget.textContent=open?"Close preview":"Load preview";
  event.currentTarget.setAttribute("aria-expanded",String(open));
  if(open)frame.src="/";else frame.removeAttribute("src");
 });
 $("#previewBrandColor")?.addEventListener("click",e=>{
  const f=$("#brandingForm"),card=e.currentTarget.closest(".brand-preview");
  card.style.setProperty("background",f.elements.secondary_color_hex.value,"important");
  e.currentTarget.style.setProperty("background",f.elements.primary_color_hex.value,"important");
 });
 $("#adminModal").addEventListener("click",async e=>{
  const b=e.target.closest("[data-archive-package],[data-archive-activity]");if(!b)return;
  if(!confirm("Archive this listing and remove it from the public catalogue?"))return;
  b.disabled=true;
  const pkg=b.dataset.archivePackage;
  try{
   await api((pkg?"/packages/":"/activities/")+encodeURIComponent(pkg||b.dataset.archiveActivity),{method:"PUT",body:JSON.stringify({status:"ARCHIVED"})});
   toast("Listing archived.");await (pkg?loadAdminPackages():loadAdminActivities());
  }catch(e){toast(e.message,"error")}finally{b.disabled=false}
 });
 initBookingControls();initDestinations();
 $("#adminFind").addEventListener("input",e=>{
  const term=e.target.value.trim().toLowerCase();
  $$(".admin-nav[data-admin-tab]").forEach(b=>b.hidden=!b.textContent.toLowerCase().includes(term));
  syncAdminJump();const jump=$("#adminJump");jump.prepend(new Option(jump.options.length?"Choose section":"No matches","",true,true));
 });
 $("#adminJump")?.addEventListener("change",e=>e.target.value&&adminTab(e.target.value));
 $("#reloadPolicies")?.addEventListener("click",loadAdminSettings);
 $("#moduleControls")?.addEventListener("submit",saveModules);
 $("#reloadModules")?.addEventListener("click",loadModulePanel);
 $("#adminModal")?.addEventListener("click",async e=>{const b=e.target.closest("[data-admin-activities-retry],#retryAdminSupport,[data-destination-status],[data-save-request],[data-knowledge-toggle],[data-admin-destinations-refresh],[data-import-android-destinations],[data-admin-custom-refresh],[data-admin-knowledge-refresh],[data-admin-ai-config-refresh],[data-admin-reports-refresh]");if(!b)return;try{if(b.hasAttribute("data-admin-activities-retry"))return loadAdminActivities();if(b.id==="retryAdminSupport")return loadAdminSupport();if(b.hasAttribute("data-admin-destinations-refresh"))return loadAdminDestinations();if(b.hasAttribute("data-import-android-destinations")){if(!confirm("Import the 110 Android-curated destination guides into the shared database? Existing destination IDs and linked bookings will be preserved."))return;b.disabled=true;try{const result=await api("/destinations/admin/seed-android",{method:"POST"});adminAlert("Imported "+result.imported_count+" Android destination guides.","success");await loadAdminDestinations();}catch(err){adminAlert(err.message,"error");}finally{b.disabled=false;}return;}if(b.hasAttribute("data-admin-custom-refresh"))return loadAdminCustomRequests();if(b.hasAttribute("data-admin-knowledge-refresh"))return loadAdminKnowledge();if(b.hasAttribute("data-admin-ai-config-refresh"))return loadAdminAiConfig();if(b.hasAttribute("data-admin-reports-refresh"))return loadAdminReports();if(b.dataset.destinationStatus){if(!confirm("Change this guide to "+b.dataset.nextStatus+"?"))return;await api("/destinations/"+encodeURIComponent(b.dataset.destinationStatus)+"/status",{method:"PATCH",body:JSON.stringify({status:b.dataset.nextStatus})});adminAlert("Destination status updated.");return loadAdminDestinations();}if(b.dataset.saveRequest){const row=b.closest("[data-custom-request]");await api("/trips/requests/"+encodeURIComponent(b.dataset.saveRequest)+"/status",{method:"PUT",body:JSON.stringify({status:row.querySelector("[data-request-status]").value,admin_notes:row.querySelector("[data-request-notes]").value})});adminAlert("Custom trip request updated.");}if(b.dataset.knowledgeToggle){await api("/knowledge/documents/"+encodeURIComponent(b.dataset.knowledgeToggle)+"/toggle",{method:"PUT",body:JSON.stringify({is_enabled:b.dataset.enabled==="true"})});adminAlert("Knowledge document updated.");return loadAdminKnowledge();}}catch(err){adminAlert(err.message,"error");}});
 $("#adminAiConfigForm")?.addEventListener("submit",saveAdminAiConfig);$("#adminAiTestForm")?.addEventListener("submit",testAdminAiEngine);
 $("#adminModal")?.addEventListener("click",e=>{if(e.target.closest("[data-admin-ai-engine-refresh]"))loadAdminAiEngine();});

 $("#packageDetailModal")?.addEventListener("click",e=>{const save=e.target.closest("[data-package-save]"),share=e.target.closest("[data-package-share]");if(save)togglePackageSave(save.dataset.packageId);if(share)sharePackage(share.dataset.packageId)});
 $("#packageDetailModal")?.addEventListener("click",e=>{const b=e.target.closest("[data-open-package-booking]");if(b){if(CFG.previewMode&&b.dataset.available!=="yes"){location.assign("https://roamingiq.in/?package="+encodeURIComponent(b.dataset.packageId));return}modal("packageDetailModal").hide();modal("bookingModal").show();}});
 $("#packageDetailModal")?.addEventListener("click",e=>{const b=e.target.closest("[data-select-package-date]");if(!b)return;if(CFG.previewMode){location.assign("https://roamingiq.in/?package="+encodeURIComponent($("#packageDetailModal [data-open-package-booking]").dataset.packageId));return}const date=$("#bookingForm [name=date]");if(date){date.value=b.dataset.selectPackageDate;date.dispatchEvent(new Event("change",{bubbles:true}));$("#bookingSelectedDeparture").textContent="Selected Departure: "+date.value;}modal("packageDetailModal").hide();modal("bookingModal").show();});
 $("#packageDetailModal")?.querySelector(".ri-detail-tabs")?.addEventListener("click",e=>{const a=e.target.closest("a[href^='#ri']");if(!a)return;const target=document.querySelector(a.getAttribute("href"));e.preventDefault();if(target){target.scrollIntoView({behavior:"smooth",block:"start"});}});

 $("#bookingModal")?.addEventListener("click",e=>{const b=e.target.closest("[data-traveller-step]");if(!b)return;const input=$("#bookingTravellerCount");if(!input)return;const min=Number(input.min||1),max=Number(input.max||20),next=Math.max(min,Math.min(max,Number(input.value||1)+Number(b.dataset.travellerStep||0)));input.value=String(next);input.dispatchEvent(new Event("change",{bubbles:true}));});

 $("#adminPaymentRefresh")?.addEventListener("click",loadAdminPayments);$("#adminOperatorApplicationsRefresh")?.addEventListener("click",loadAdminOperatorApplications);$("#operatorApplicationForm")?.addEventListener("submit",submitOperatorApplication);$("#partners")?.addEventListener("click",e=>{if(e.target.closest("[data-open-operator-application]"))modal("operatorApplicationModal").show()});$("#exploreDestinationGrid")?.addEventListener("click",e=>{const card=e.target.closest("[data-destination]");if(!card)return;e.preventDefault();runPublicDestinationSearch(card.dataset.destination);});$("#guideResults")?.addEventListener("click",e=>{const b=e.target.closest("[data-destination-guide]");if(b){openPaidDestinationGuide(b.dataset.destinationGuide,b.dataset.destinationName||"Destination");return}if(e.target.closest("#retryGuide"))runPublicDestinationSearch($("#destinationSearch").value)});$("#adminOperatorApplications")?.addEventListener("click",async e=>{const b=e.target.closest("[data-operator-application-status]");if(!b)return;if(b.dataset.status==="APPROVED"&&!confirm("Confirm you verified the business, supplier rates, capacity, cancellation terms and service agreement before approval."))return;b.disabled=true;try{await api("/operators/admin/applications/"+encodeURIComponent(b.dataset.operatorApplicationStatus),{method:"PATCH",body:JSON.stringify({status:b.dataset.status})});await loadAdminOperatorApplications();toast("Partner application "+b.dataset.status.toLowerCase()+".")}catch(err){toast(err.message,"error");b.disabled=false}});
 $("#adminPaymentStatusFilter")?.addEventListener("change",loadAdminPayments);
 $("#adminMembershipRefresh")?.addEventListener("click",loadAdminSubscriptions);
 
 $("#membershipPlanForm")?.addEventListener("submit",saveMembershipPlan);
 $("#membershipPlanReset")?.addEventListener("click",resetMembershipPlanForm);
 $("#membershipGrantForm")?.addEventListener("submit",grantMembership);
 $("#itineraryPlanCards")?.addEventListener("click",e=>{const b=e.target.closest("[data-membership-plan]");if(b)startMembershipCheckout(b.dataset.membershipPlan,b)});
 document.addEventListener("click",e=>{
  
  const editPlan=e.target.closest("[data-edit-membership-plan]");if(editPlan){editMembershipPlan(editPlan.dataset.editMembershipPlan);return}
  const cancelSub=e.target.closest("[data-cancel-membership]");if(cancelSub){cancelMembership(cancelSub.dataset.cancelMembership);return}
  const customTrip=e.target.closest("[data-custom-trip-request]");if(customTrip){openCustomTripRequest(customTrip.dataset.customTripRequest);return}
 });
 $("#adsForm")?.addEventListener("submit",saveAds);$("#publicAiForm")?.addEventListener("submit",generatePublicItinerary);$("#riAiChatForm")?.addEventListener("submit",sendAiChat);$("#riAiScope")?.addEventListener("change",resetAiChat);$("#riAiNewChat")?.addEventListener("click",resetAiChat);$("#riAiSuggestions")?.addEventListener("click",e=>{const prompt=e.target.closest("[data-ai-prompt]");if(prompt&&!riChat.busy){$("#riAiInput").value=prompt.dataset.aiPrompt;$("#riAiInput").focus();}});$("#packageTypeFilter")?.addEventListener("change",renderPackages);$("#categoryFilter")?.addEventListener("change",loadPackages);$("#packageSortFilter")?.addEventListener("change",renderPackages);$("#clearPackageFilters")?.addEventListener("click",()=>{["destinationSearch","budgetSearch","dateSearch"].forEach(id=>{const el=$("#"+id);if(el)el.value=""});["packageTypeFilter","categoryFilter","packageSortFilter"].forEach(id=>{const el=$("#"+id);if(el)el.value=id==="packageSortFilter"?"recommended":""});$("#maharashtraDestinationChips")?.querySelectorAll("[data-maharashtra-destination]").forEach(b=>b.classList.remove("active"));loadPackages();});$("#maharashtraDestinationChips")?.addEventListener("click",e=>{const b=e.target.closest("[data-maharashtra-destination]");if(!b)return;const city=b.dataset.maharashtraDestination;$("#maharashtraDestinationChips")?.querySelectorAll("[data-maharashtra-destination]").forEach(chip=>chip.classList.toggle("active",chip===b));const dest=$("#destinationSearch");if(dest)dest.value=city;const service=$("#serviceQuery");if(service)service.value=city;loadPackages();loadServiceDirectory(activeServiceTab);$("#trips")?.scrollIntoView({behavior:"smooth",block:"start"});});$("#publicAiResult")?.addEventListener("click",e=>{if(e.target.closest("[data-ai-retry]"))$("#publicAiForm")?.requestSubmit()});$("#adminLoginForm")?.addEventListener("submit",adminLogin);$("#seedMaharashtraPackages")?.addEventListener("click",seedMaharashtraPackageStarters);$("#loadPackageServices")?.addEventListener("click",loadAdminPackageServices);$("#refreshPackageServices")?.addEventListener("click",loadAdminPackageServices);$("#adminPackageServicePackage")?.addEventListener("change",loadAdminPackageServices);$("#adminPackageServiceDate")?.addEventListener("change",loadAdminPackageServices);$("#adminPackageServiceForm")?.addEventListener("submit",createAdminPackageService);$("#enablePackageRequestBooking")?.addEventListener("click",()=>setPackageRequestBooking(true));$("#disablePackageRequestBooking")?.addEventListener("click",()=>setPackageRequestBooking(false));$("#serviceTabs")?.addEventListener("click",e=>{const b=e.target.closest("[data-service-tab]");if(b)loadServiceDirectory(b.dataset.serviceTab)});$("#serviceSearchButton")?.addEventListener("click",()=>loadServiceDirectory(activeServiceTab));$("#busSearchButton")?.addEventListener("click",()=>loadServiceDirectory("transport"));$("#serviceResults")?.addEventListener("click",e=>{if(e.target.closest("[data-service-retry]")){loadServiceDirectory(activeServiceTab);return}const b=e.target.closest("[data-service-detail]");if(b)showServiceDetail(Number(b.dataset.serviceDetail))});document.addEventListener("input",e=>{if(e.target.matches("#adminUserSearch,#adminUserRoleFilter,#adminUserStatusFilter,#adminUserDateFrom,#adminUserDateTo"))renderAdminUsers(state.adminUsers||[])});document.addEventListener("submit",e=>{const departureForm=e.target.closest(".package-departure-row");if(departureForm){e.preventDefault();savePackageDeparture(departureForm);return}if(e.target.matches("#adminStaffCreateForm")){submitAdminStaff(e);return}if(e.target.matches("#adminOperatorCreateForm")){submitAdminOperator(e);return}});document.addEventListener("change",e=>{const bk=e.target.closest("[data-booking-status]");if(bk&&bk.value){changeBookingStatus(bk.dataset.bookingStatus,bk.value);return}const op=e.target.closest("[data-operator-status]");if(op&&op.value){changeOperatorStatus(op.dataset.operatorStatus,op.value);op.value=""}});document.addEventListener("click",e=>{const activityBook=e.target.closest("[data-book-activity]");if(activityBook){startActivityBooking(activityBook.dataset.bookActivity);return}const activityEnquiry=e.target.closest("[data-enquire-activity]");if(activityEnquiry){requestActivityEnquiry(activityEnquiry.dataset.enquireActivity);return}const activityRequest=e.target.closest("[data-request-activity]");if(activityRequest){requestActivityQuote();return}const communityRemove=e.target.closest("[data-admin-community-remove]");if(communityRemove){removeAdminCommunityPost(communityRemove.dataset.adminCommunityRemove);return}const packageEnquiry=e.target.closest("[data-package-enquiry]");if(packageEnquiry){requestPackageEnquiry(packageEnquiry.dataset.packageEnquiry);return}const book=e.target.closest("[data-book]");if(book){startBooking(book.dataset.book).catch(()=>toast("Package details could not load. Please retry.","error"));return}const approveStay=e.target.closest("[data-approve-stay]");if(approveStay){reviewAdminInventory("stay",approveStay.dataset.approveStay,"APPROVED");return}const rejectStay=e.target.closest("[data-reject-stay]");if(rejectStay){reviewAdminInventory("stay",rejectStay.dataset.rejectStay,"REJECTED");return}const approveBus=e.target.closest("[data-approve-bus]");if(approveBus){reviewAdminInventory("bus",approveBus.dataset.approveBus,"APPROVED");return}const rejectBus=e.target.closest("[data-reject-bus]");if(rejectBus){reviewAdminInventory("bus",rejectBus.dataset.rejectBus,"REJECTED");return}const departureManager=e.target.closest("[data-manage-departures]");if(departureManager){openPackageDepartureManager(departureManager.dataset.manageDepartures);return}const edit=e.target.closest("[data-edit-package]");if(edit){openPackageEditor(edit.dataset.editPackage);return}const userStatus=e.target.closest("[data-user-status]");if(userStatus){changeUserStatus(userStatus.dataset.userStatus,userStatus.dataset.nextStatus);return}const userActivity=e.target.closest("[data-user-activity]");if(userActivity){if(userActivity.closest("#admin-operators"))adminTab("customers");viewUserActivity(userActivity.dataset.userActivity);return}const staffStatus=e.target.closest("[data-staff-status]");if(staffStatus){changeAdminStaffStatus(staffStatus.dataset.staffStatus,staffStatus.dataset.nextStatus);return}const operatorEdit=e.target.closest("[data-operator-edit]");if(operatorEdit){editAdminOperator(operatorEdit.dataset.operatorEdit);return}const operatorRemove=e.target.closest("[data-operator-remove]");if(operatorRemove){removeAdminOperator(operatorRemove.dataset.operatorRemove);return}if(e.target.closest("#exportUsersCsv")){exportAdminUsers();return}if(e.target.closest("#exportOperatorsCsv")){exportAdminOperators();return}if(e.target.closest("#exportUserActivityCsv")){exportAdminUserActivity();return}const tab=e.target.closest("[data-admin-tab]");if(tab){adminTab(tab.dataset.adminTab);return}const link=e.target.closest("[data-admin-tab-link]");if(link){adminTab(link.dataset.adminTabLink);return}const supportCreateButton=e.target.closest("#newSupportThread");if(supportCreateButton){openNewCustomerSupport();return}const customerTab=e.target.closest("[data-customer-tab]");if(customerTab){const tab=customerTab.dataset.customerTab;$$("[data-customer-tab]").forEach(b=>b.classList.toggle("active",b.dataset.customerTab===tab));loadCustomerPanel(tab);return}const conv=e.target.closest("[data-open-conversation]");if(conv){openCustomerConversation(conv.dataset.openConversation,conv.dataset.conversationName);return}const savedDel=e.target.closest("[data-delete-saved]");if(savedDel){api("/ai/saved-trips/"+encodeURIComponent(savedDel.dataset.deleteSaved),{method:"DELETE"}).then(()=>loadCustomerPanel("saved")).catch(err=>toast(err.message,"error"));return}const readN=e.target.closest("[data-read-notification]");if(readN){api("/notifications/"+encodeURIComponent(readN.dataset.readNotification)+"/read",{method:"PUT"}).then(()=>loadCustomerPanel("notifications")).catch(err=>toast(err.message,"error"));return}const like=e.target.closest("[data-like-post]");if(like){api("/community/posts/"+encodeURIComponent(like.dataset.likePost)+"/like",{method:"POST"}).then(()=>loadCustomerPanel("community")).catch(err=>toast(err.message,"error"));return}const openSupport=e.target.closest("[data-open-support]");if(openSupport){openCustomerSupport(openSupport.dataset.openSupport);return}const markAll=e.target.closest("#markAllNotifications");if(markAll){api("/notifications/mark-all-read",{method:"POST"}).then(()=>loadCustomerPanel("notifications")).catch(err=>toast(err.message,"error"));return}const newSupport=e.target.closest("#newSupportThread");if(newSupport){const subject=prompt("What do you need help with?");if(subject)api("/support/threads",{method:"POST",body:JSON.stringify({subject,message:subject})}).then(()=>loadCustomerPanel("support")).catch(err=>toast(err.message,"error"));return}const saveIt=e.target.closest("#savePublicItinerary");if(saveIt&&state.publicItinerary){const it=state.publicItinerary;api("/ai/saved-trips",{method:"POST",body:JSON.stringify({title:it.title||"RoamingIQ itinerary",destination:it.destination||$("#aiDestination").value,params:{},itinerary:it})}).then(()=>toast("Itinerary saved to your account.")).catch(err=>toast(err.message,"error"));return}const action=e.target.closest("[data-action]");if(action){if(action.dataset.action==="account")showAccount();if(action.dataset.action==="admin")showAdmin();return}});$$("[data-auth-tab]").forEach(b=>b.addEventListener("click",()=>authOpen(b.dataset.authTab)));$("#accountContent").addEventListener("click",e=>{const pay=e.target.closest("[data-resume-payment]");if(pay){resumeSavedPayment(pay);return}const inv=e.target.closest("[data-customer-invoice]");if(inv){viewCustomerInvoice(inv.dataset.customerInvoice);return}const b=e.target.closest("[data-customer-cancel]");if(b)cancelCustomerBooking(b.dataset.customerCancel)});$("#accountContent").addEventListener("submit",async e=>{if(e.target.id==="customerSupportCreate"){e.preventDefault();const form=e.target,f=new FormData(form),btn=form.querySelector('[type="submit"]');btn.disabled=true;btn.textContent="Submitting…";try{const d=await api("/support/threads",{customerSession:true,method:"POST",body:JSON.stringify(window.RiqBusiness?.enquiry(f)||Object.fromEntries(f))});toast("Support request submitted.");await openCustomerSupport(d.thread_id)}catch(err){if(/active RoamingIQ itinerary pass/i.test(err.message)){toast("An active itinerary pass is required. Open the Itinerary Plans section to continue.","error")}else toast(err.message,"error");btn.disabled=false;btn.textContent=f.has("kind")?"Request a quote":"Submit support request"}return}if(e.target.id==="customerSupportReply"){e.preventDefault();const f=new FormData(e.target),id=f.get("thread_id");try{await api("/support/threads/"+encodeURIComponent(id)+"/reply",{customerSession:true,method:"POST",body:JSON.stringify({message_text:f.get("message_text")})});openCustomerSupport(id)}catch(err){toast(err.message,"error")}return}if(e.target.id==="customerExpenseForm"){e.preventDefault();const f=new FormData(e.target);try{await api("/expenses",{method:"POST",body:JSON.stringify({trip_id:"general",title:f.get("title"),category:f.get("category"),amount_inr:Number(f.get("amount_inr")),paid_by:f.get("paid_by"),split_type:"EQUAL",participants:[]})});loadCustomerPanel("expenses")}catch(err){toast(err.message,"error")}}else if(e.target.id==="customerPostForm"){e.preventDefault();const f=new FormData(e.target);try{await api("/community/posts",{method:"POST",body:JSON.stringify({caption:f.get("caption"),destination_tag:f.get("destination_tag"),media_urls:[],hashtags:[]})});loadCustomerPanel("community")}catch(err){toast(err.message,"error")}}else if(e.target.id==="customerMessageForm"){e.preventDefault();const f=new FormData(e.target);try{await api("/chat/messages",{method:"POST",body:JSON.stringify({receiver_id:e.target.dataset.receiverId,message_text:f.get("message_text")})});const form=$("#customerMessageForm"),convId=form.dataset.conversationId,convName=form.dataset.conversationName;if(convId)openCustomerConversation(convId,convName)}catch(err){toast(err.message,"error")}}});$("#authForm").addEventListener("submit",authSubmit);$("#bookingForm").addEventListener("submit",submitBooking);$("#brandingForm").addEventListener("submit",saveBranding);$("#adsForm").addEventListener("submit",saveAds);$("#packageEditForm").addEventListener("submit",savePackage);$("#platformSettingsForm").addEventListener("submit",saveSettings);$("#newPackageButton").addEventListener("click",()=>openPackageEditor(""));$("#addPackageItineraryDay")?.addEventListener("click",addPackageItineraryDay);$("#packageEditForm [name=itinerary_json]")?.addEventListener("change",e=>{try{const days=JSON.parse(e.target.value||"[]");if(Array.isArray(days))renderPackageItineraryBuilder(days)}catch{}});$("#packageEditForm [name=cover_image_url]")?.addEventListener("input",()=>renderPackageMediaPreview($("#packageEditForm")));$("#packageEditForm [name=gallery_text]")?.addEventListener("input",()=>renderPackageMediaPreview($("#packageEditForm")));$("#packageItineraryBuilder")?.addEventListener("click",e=>{const remove=e.target.closest("[data-remove-package-day]");if(!remove)return;const days=collectPackageItineraryBuilder();const row=remove.closest("[data-package-day]");const index=Array.from($("#packageItineraryBuilder").querySelectorAll("[data-package-day]")).indexOf(row);days.splice(index,1);renderPackageItineraryBuilder(days)});$("#brandReload").addEventListener("click",loadAdminBranding);$("#newActivityButton")?.addEventListener("click",()=>openActivityEditor(""));$("#adminActivities")?.addEventListener("click",e=>{const b=e.target.closest("[data-edit-activity]");if(b)openActivityEditor(b.dataset.editActivity)});$("#activityEditForm")?.addEventListener("submit",saveActivity);$("#newStayButton")?.addEventListener("click",()=>openStayEditor(""));$("#newBusScheduleButton")?.addEventListener("click",()=>openBusScheduleEditor(""));$("#adminBusSchedules")?.addEventListener("click",e=>{const b=e.target.closest("[data-edit-bus-schedule]");if(b)openBusScheduleEditor(b.dataset.editBusSchedule)});$("#busScheduleEditForm")?.addEventListener("submit",saveBusSchedule);$("#adminStays")?.addEventListener("click",e=>{const b=e.target.closest("[data-edit-stay]");if(b)openStayEditor(b.dataset.editStay)});$("#stayEditForm")?.addEventListener("submit",saveStay);$("#adminLogout")?.addEventListener("click",logoutAdmin);$$("[data-admin-refresh]").forEach(b=>b.addEventListener("click",()=>adminTab(b.closest(".admin-pane").id.replace("admin-",""))));$("#adminSupportRefresh")?.addEventListener("click",loadAdminSupport);$("#adminSupportFilter")?.addEventListener("change",loadAdminSupport);$("#adminCommunityRefresh")?.addEventListener("click",loadAdminCommunity);$("#refreshAdminWebsite")?.addEventListener("click",()=>{loadAdminWebsite();const frame=$("#adminWebsiteFrame");if(frame?.hasAttribute("src"))frame.src="/?previewRefresh="+Date.now()});$("#categoryFilter").addEventListener("change",loadPackages);$("#packageTypeFilter")?.addEventListener("change",renderPackages);$("#packageSortFilter")?.addEventListener("change",renderPackages);$("#rbacStaff")?.addEventListener("change",loadStaffGrants);$("#rbacGrant")?.addEventListener("click",grantStaffPermission);$("#rbacRefresh")?.addEventListener("click",loadAdminRbac);$("#rbacGrants")?.addEventListener("click",e=>{const b=e.target.closest("[data-rbac-revoke]");if(b)revokeStaffPermission(b.dataset.rbacRevoke)});$("#destinationSearch").addEventListener("input",e=>{clearTimeout(destinationSearchTimer);destinationSearchTimer=setTimeout(()=>searchDestinations(e.target.value.trim()),220)});$("#destinationSuggestions").addEventListener("click",e=>{const choice=e.target.closest("[data-destination-choice]");if(!choice)return;$("#destinationSearch").value=choice.dataset.destinationChoice;$("#destinationSuggestions").classList.add("d-none");runPublicDestinationSearch(choice.dataset.destinationChoice)});document.addEventListener("click",e=>{if(!e.target.closest("#tripSearchForm"))$("#destinationSuggestions")?.classList.add("d-none")});$$("[data-destination]").forEach(a=>{if(a.matches(".destination-card"))return;a.addEventListener("click",()=>{setTimeout(()=>{$("#destinationSearch").value=a.dataset.destination;loadPackages()},100)})});$("#contactForm").addEventListener("submit",async e=>{e.preventDefault();const form=e.currentTarget,d=Object.fromEntries(new FormData(form));
 if(state.token&&state.user){
  const btn=form.querySelector("[type=submit]"),status=$("#contactStatus");
  if(btn.disabled)return;
  btn.disabled=true;status.textContent="Saving enquiry…";
  try{
   const category={"Trip enquiry":"PACKAGE","Custom itinerary":"CUSTOM_TRIP","Existing booking":"BOOKING","Partner with us":"OPERATOR_SUPPORT"}[d.topic]||"GENERAL";
   const ticket=await api("/support/threads",{method:"POST",customerSession:true,body:JSON.stringify({category,subject:d.topic,message:[d.name,d.email,d.message].join("\n")})});
   status.textContent="Saved in Messages · "+ticket.thread_id;form.reset();
  }catch(err){status.textContent=err.message}finally{btn.disabled=false}
  return;
 }
 const subject=encodeURIComponent("RoamingIQ website enquiry — "+d.topic);const body=encodeURIComponent("Name: "+d.name+"\nEmail: "+d.email+"\nTopic: "+d.topic+"\n\n"+d.message);location.href="mailto:"+(state.branding.contact_email||"support@roamingiq.in")+"?subject="+subject+"&body="+body;$("#contactStatus").textContent="Opening your email application…"});$("#acceptAds").addEventListener("click",()=>{state.adsAccepted=true;localStorage.setItem("ri_ads_consent","accepted");$("#cookieConsent").classList.add("d-none");renderAds()});$("#rejectAds").addEventListener("click",()=>{$("#cookieConsent").classList.add("d-none");localStorage.setItem("ri_ads_consent","essential")});}
function runPublicDestinationSearch(query){
 const q=query.trim();if(!q)return;
 clearTimeout(destinationSearchTimer);
 $("#destinationSuggestions").classList.add("d-none");
 $("#destinationSearch").value=q;
 const section=$("#destination-discovery");
 section.hidden=false;
 findGuides(q);
 loadPackages();
 section.scrollIntoView({block:"start"});
}
function bindPublicDestinationSearch(){
 $("#tripSearchForm")?.addEventListener("submit",e=>{e.preventDefault();runPublicDestinationSearch($("#destinationSearch").value)});
 for(const selector of ["#dateSearch","#budgetSearch"])$(selector)?.addEventListener("change",()=>loadPackages());
 $("#clearPackageFilters")?.addEventListener("click",()=>{guideSequence++;$("#destination-discovery").hidden=true});
}
function init(){
 document.querySelectorAll("[data-sales-link]").forEach(btn=>btn.addEventListener("click",()=>adminTab("support")));
 bindPublicDestinationSearch();
 $("#adminModal")?.addEventListener("click",e=>{if(e.target.closest("#retryAdminOverview"))loadAdminOverview()});
 $("#publicAiForm")?.addEventListener("click",e=>{if(e.target.closest("[data-ai-retry]"))$("#publicAiForm").requestSubmit()});
 const year=$("#year");if(year)year.textContent=new Date().getFullYear();
 const route=location.pathname.replace(/\/+$/,"");
 const adminRoute=location.hash==="#admin"||route==="/admin";
 if(route!=="/operator"&&!CFG.previewMode){
  // The portal and public page initialise different sessions, controls and data.
  window.addEventListener("hashchange",()=>{
   if((location.hash==="#admin"||route==="/admin")!==adminRoute)location.reload();
  });
  if(adminRoute){
   for(const close of $$("#adminModal .admin-topbar .btn-close,#adminLoginModal .btn-close")){
    close.removeAttribute("data-bs-dismiss");
    close.setAttribute("aria-label","Return to website");
    close.onclick=()=>location.assign("/");
   }
  }
 }
 if(route==="/operator"){
  initOperatorEvents();showOperator();return;
 }
 if(adminRoute){
  try{initEvents()}catch(error){console.error("Portal event setup failed:",error)}
  restoreAdminSession().then(restored=>{if(!restored)showAdmin()});
  return;
 }
 bindCustomerLogout();
 try{restoreSession()}catch(error){state.token="";state.user=null;console.warn("Session restore unavailable; continuing as guest.",error)}
 try{state.adsAccepted=localStorage.getItem("ri_ads_consent")==="accepted"}catch{state.adsAccepted=false}
 $("#tripGrid")?.addEventListener("click",event=>{if(event.target.closest("#retryPackages")){tripCacheUntil=0;loadPackages()}});
 const params=new URLSearchParams(location.search);
 if(params.get("paypur_order")&&!CFG.previewMode){
  const orderId=params.get("paypur_order");
  if(/^pp_ord_[a-f0-9]{16}$/.test(orderId)){
   if(state.token&&state.user){
    customerPost("/payments/paypur/refresh/"+encodeURIComponent(orderId),{}).then(p=>{
     if(p.order_id!==orderId)throw Error("Payment reference mismatch");
     if(p.bank_settled===true||(p.status==="SUCCESS"&&p.verification_status==="VERIFIED"))toast("Payment verified. Check your booking and invoice.");
     else if(["FAILED","CANCELLED"].includes(p.status))toast("Payment "+p.status.toLowerCase()+". Check your booking before retrying.","error");
     else toast("Payment verification pending. Check your account before paying again.");
     showAccount();
    }).catch(()=>toast("Unable to verify the payment yet. Check your account before retrying.","error"));
   }else toast("Sign in to view your payment and booking status.");
  }
 }
 if(params.get("pass_destination")&&params.get("pass_name")){state.passDestination={id:params.get("pass_destination").slice(0,160),name:params.get("pass_name").slice(0,160)};}
 // Resolve the admin-controlled links independently of catalogue pagination.
 loadBranding();
 window.addEventListener("pageshow",event=>{if(event.persisted)loadBranding()});
 window.addEventListener("online",()=>{if($("#hotelLinkPending")?.hidden===false)loadBranding()});
 const menu=$("#mainNav");
 menu?.addEventListener("click",event=>{
  const link=event.target.closest('a[href^="#"]');
  if(!link||!menu.classList.contains("show")||!window.bootstrap?.Collapse)return;
  const section=document.getElementById(link.hash.slice(1));
  if(section)menu.addEventListener("hidden.bs.collapse",()=>section.scrollIntoView(),{once:true});
  bootstrap.Collapse.getOrCreateInstance(menu,{toggle:false}).hide();
 });
 if(params.get("guide")){
  initEvents();openPaidDestinationGuide(params.get("guide"),params.get("place")||"Destination");return;
 }
 if(params.get("destination")){$("#aiDestination").value=params.get("destination").slice(0,120);if($("#riAiDetailedPlanner"))$("#riAiDetailedPlanner").open=true;}
 const catalogueReady=warmGuides(true);
 const seasonFeed=()=>warmGuides(true).then(rows=>window.RISeasons?.load(rows,seasonFeed));
 catalogueReady.then(rows=>window.RISeasons?.load(rows,seasonFeed));
 const initialPackages=loadPackages();
 if(!CFG.previewMode&&params.get("package"))initialPackages.then(()=>{
 const id=params.get("package");
 if(state.packages.some(p=>String(p.id)===id))return startBooking(id);
 toast("This package is no longer listed.","error");
 });

 try{initEvents()}catch(error){console.error("Website event setup failed; trip catalogue remains active.",error)}
 if(location.hash==="#itinerary-plans"||params.has("pass_destination")){loadPublicMembershipPlans().then(()=>{if(location.hash==="#itinerary-plans")$("#itinerary-plans")?.scrollIntoView()})}else loadWhenNear("#itinerary-plans",loadPublicMembershipPlans);
 loadWhenNear("#travel-services",()=>loadServiceDirectory("activities"));
 // Avoid competing with the first catalogue and booking requests during a cold start.
 Promise.allSettled([catalogueReady,initialPackages]).then(async()=>{
  try{state.services=await readModules();applyWebsiteFeatureFlags(state.branding||{});if(state.branding)renderAds()}
  catch{console.warn("Service settings unavailable")}
 });
}
document.addEventListener("DOMContentLoaded",init);
})();