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


test("public website keeps packages and activities while hiding legacy transport and stay options", () => {
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  assert.match(page, /id="trips"/, "package catalogue must remain available");
  assert.match(page, /id="travel-services"/, "activities catalogue must remain available");
  for (const legacyId of [
    'id="travel-marketplace"',
    'data-market-category="bus"',
    'data-market-category="train"',
    'data-market-category="flight"',
    'data-market-category="hotel"',
    'data-market-category="hostel"',
    'id="serviceTransportSearch"',
    'data-admin-tab="transport"',
    'data-admin-tab="stays"',
    'id="admin-transport"',
    'id="admin-stays"',
  ]) {
    assert.equal(page.includes(legacyId), false, `legacy option must be absent: ${legacyId}`);
  }
  assert.equal(page.includes("travel-demo.js"), false, "legacy demo marketplace script must not load");
});


test("package publishing blocks incomplete customer-facing content but permits drafts", () => {
  const start = source.indexOf("async function savePackage(");
  assert.notEqual(start, -1, "package editor save handler must exist");
  const end = source.indexOf("\nasync function loadAdminBookings", start);
  const body = source.slice(start, end);
  assert.match(body, /status\|\|""\)\.toUpperCase\(\)==="PUBLISHED"/);
  assert.match(body, /cover_image_url/);
  assert.match(body, /b\.highlights\.length/);
  assert.match(body, /b\.itinerary\.length/);
  assert.match(body, /b\.inclusions\.length/);
  assert.match(body, /b\.departure_dates\.some\(value=>value>=localDateKey\(\)\)/);
  assert.match(body, /at least one future departure date/);
  assert.match(body, /YYYY-MM-DD/);
});

test("admin package catalogue explains the publishing workflow and keeps the package-first controls", () => {
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  assert.match(page, /package-readiness-panel/);
  assert.match(page, /data-admin-tab="packages"/);
  assert.match(page, /data-admin-tab="activities"/);
  assert.match(page, /data-admin-tab="customers"/);
  assert.match(page, /data-admin-tab="operators"/);
  assert.match(page, /data-admin-tab="payments"/);
  assert.match(page, /id="admin-payments"/);
  assert.match(page, /data-admin-tab="subscriptions"/);
  assert.match(page, /id="admin-subscriptions"/);
  assert.match(page, /data-admin-tab="ads"/);
});


test("footer legal links resolve to the published policy pages", () => {
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  assert.match(page, /href="\/privacy\//);
  assert.match(page, /href="\/terms\//);
  assert.equal(page.includes('href="#privacy"'), false);
  assert.equal(page.includes('href="#terms"'), false);
});


test("website admin exposes protected Razorpay read-only transaction and subscription controls", () => {
  assert.equal(source.includes("async function loadAdminPayments("), true);
  assert.equal(source.includes("/admin/payments/razorpay/status"), true);
  assert.equal(source.includes("/admin/payments/transactions"), true);
  assert.equal(source.includes("/admin/payments/metrics"), true);
  assert.equal(source.includes("/admin/payments/paypur/"), false);
  assert.equal(source.includes("async function loadAdminSubscriptions("), true);
  assert.equal(source.includes("savePayPurConfig"), false);
  assert.equal(source.includes("reconcilePayPur"), false);
});


test("customer checkout requires verified PayPur activation", () => {
  assert.match(source, /payments\/paypur\/initiate/);
  assert.match(source, /paymentReadiness.mode==="ACTIVE"/);
  assert.match(source, /async function startMembershipCheckout\(/);
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  assert.match(page, /id="itinerary-plans"/);
  assert.match(source, /data-membership-plan=/);
});

test("online checkout fails closed while unpaid package requests remain available and itinerary search requires a pass", () => {
  assert.match(source, /async function loadPaymentReadiness\(/);
  assert.match(source, /\/payments\/paypur\/readiness/);
  const start = source.indexOf("async function submitBooking(");
  const end = source.indexOf("\nasync function adminLogin", start);
  const body = source.slice(start, end);
  assert.match(body, /const paymentReady=await loadPaymentReadiness\(\)/);
  assert.match(body, /if\(!paymentReady\)[\s\S]*?No payment has been collected/);
  assert.match(source, /async function ensureItineraryPass\(/);
  assert.ok(source.includes("api(\"/ai/itinerary\""));
});

test("flexible package windows show booking-request copy instead of future-date enquiry copy", () => {
  const start = source.indexOf("function startBooking(");
  const body = source.slice(start, source.indexOf("function startActivityBooking(",start));
  assert.notEqual(start, -1);
  assert.ok(body.includes("const hasBookableDates=available.length>0||flexible"));
  assert.ok(body.includes('flexible?(state.user?"Choose your travel dates'));
  assert.ok(body.includes('hasBookableDates?"text-muted":"text-warning"'));
});

test("package booking requests remain available when secure online payments are not configured", () => {
  const start = source.indexOf("async function submitBooking(");
  const end = source.indexOf("\nasync function adminLogin", start);
  const body = source.slice(start, end);
  assert.match(body, /const paymentReady=await loadPaymentReadiness\(\)/);
  assert.match(body, /if\(!paymentReady\)[\s\S]*?No payment has been collected/);
  assert.match(body, /payment_mode:"UNPAID"/);
  assert.doesNotMatch(body, /\/payments\/paypur\//);
  assert.match(body, /bookingSubmitted/);
});

test("packages without dates and empty activity catalogues provide support enquiry paths", () => {
  assert.match(source, /function requestPackageEnquiry\(/);
  assert.match(source, /data-package-enquiry=/);
  assert.match(source, /function requestActivityQuote\(/);
  assert.match(source, /data-request-activity/);
});

test("admin package catalogue displays live launch readiness instead of static sample status", () => {
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  assert.match(page, /id="packageReadinessSummary"/);
  assert.match(source, /async function loadAdminLaunchReadiness\(/);
  assert.match(source, /Packages bookable by date and owner/);
  assert.match(source, /Published packages without valid owner/);
  assert.match(source, /No published package is both assigned to RoamingIQ or an approved operator/);
  assert.match(source, /Online payment is not active/);
});


test("custom package requests do not invoke itinerary pass checks", () => {
  const start = source.indexOf("async function openCustomTripRequest(");
  const end = source.indexOf("\nfunction adminTab(", start);
  const body = source.slice(start, end);
  assert.notEqual(start, -1);
  assert.doesNotMatch(body, /ensureItineraryPass/);
  assert.match(body, /category.value="CUSTOM_TRIP"/);
});

test("existing unassigned platform package records default to RoamingIQ Official in the admin editor", () => {
  const start = source.indexOf("function openPackageEditor(");
  const end = source.indexOf("\nasync function savePackage(", start);
  const body = source.slice(start, end);
  assert.notEqual(start, -1);
  assert.match(body, /!String\(p\.operator_id\|\|""\)\.trim\(\)/);
  assert.match(body, /!String\(p\.operator_name\|\|""\)\.trim\(\)/);
  assert.match(body, /f\.elements\.operator_name\.value="RoamingIQ Official"/);
});

test("activity details expose booking only for scheduled experiences and use ACTIVITY bookings", () => {
  const start = source.indexOf("function startActivityBooking(");
  const end = source.indexOf("\nfunction requestActivityEnquiry(", start);
  const body = source.slice(start, end);
  assert.notEqual(start, -1);
  assert.match(body, /form\.elements\.booking_category\.value="ACTIVITY"/);
  assert.match(body, /schedules/);
  assert.match(body, /available_slots/);
  assert.match(source, /data-book-activity/);
  assert.match(source, /item_title:item\.title,category/);
  assert.match(source, /if\(!\["PACKAGE","ACTIVITY"\]\.includes\(category\)\)/);
});

test("normal admins can access staff account management without exposing superadmin-only RBAC", () => {
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  assert.match(page, /id="adminStaffNav"/);
  assert.match(source, /\["SUPERADMIN","ADMIN"\]\.includes\(role\)/);
  assert.match(source, /async function loadAdminRbac/);
  const loadAll = source.slice(source.indexOf("async function loadAdminAll("), source.indexOf("async function ensureItineraryPass"));
  assert.match(loadAll, /canManageStaff=\["SUPERADMIN","ADMIN"\]\.includes\(role\)/);
  assert.match(loadAll, /adminStaffNav.*!canManageStaff/);
  assert.match(loadAll, /adminRbacNav.*!isSuper/);
});


test("website API uses the currently deployed Cloud Run gateway", () => {
  const config = readFileSync(new URL("./config.js", import.meta.url), "utf8");
  assert.match(config, /https:\/\/roamingiq-worker-gateway\.roamingiqindia\.workers\.dev\/api\/v1/);
  assert.doesNotMatch(config, /release-v2-8-0-rc2\.roamingiqindia\.workers\.dev/);
});

test("public package catalogue never fabricates a package when the API omits it", () => {
  assert.doesNotMatch(source, /roamingiq-goa-escape-001/);
  assert.match(source, /api\("\/packages\?"/);
  assert.match(source, /normalizePackageResponse/);
  assert.match(source, /tripEmpty/);
  assert.match(source, /retryPackages/);
  assert.match(source, /aria-busy/);
});


test("admin live website control centre reads the real catalogue and exposes a refreshable preview", () => {
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  assert.match(source, /async function loadAdminWebsite\(/);
  assert.match(source, /api\("\/packages\?include_all_status=true&limit=200"\)/);
  assert.match(source, /api\("\/activities\?include_all_status=true&limit=300"\)/);
  assert.match(source, /if\(name==="website"\)loadAdminWebsite\(\)/);
  assert.match(page, /data-admin-tab="website"/);
  assert.match(page, /id="adminWebsiteFrame"/);
  assert.match(page, /id="adminWebsiteSnapshot"/);
});

test("admin homepage section visibility persists through the existing homepage_sections branding field", () => {
  const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
  const admin = readFileSync(new URL("../../../backend/app/api/endpoints/admin.py", import.meta.url), "utf8");
  assert.match(source, /const sectionMap=\{itinerary_plans:"itinerary_plans",how_it_works:"how-it-works",experiences:"experiences",explore:"explore",partners:"partners",app:"app",contact:"contact"\}/);
  assert.match(source, /selectedSections\.add\(id\)/);
  assert.match(source, /selectedSections\.delete\(id\)/);
  assert.match(page, /name="website_section_how_it_works"/);
  assert.match(page, /name="website_section_contact"/);
  assert.match(admin, /"homepage_sections":\s*\[/);
  assert.doesNotMatch(admin, /website_section_visibility/);
});


test("multi-element loops use the collection selector", () => {
  for (const selector of [
    '".ad-slot-wrap"',
    '"[data-market-category]"',
    '".admin-nav[data-admin-tab]"',
    '".admin-pane"',
    '"[data-ad-slot]"',
    '"[data-admin-refresh]"'
  ]) {
    const badIndex = source.indexOf("$(" + selector + ").forEach");
    assert.ok(badIndex === -1 || source[badIndex - 1] === "$", "single-element selector used as a collection: " + selector);
    assert.equal(source.includes("$$(" + selector + ").forEach"), true, "collection selector missing: " + selector);
  }
});


test("destination styles do not reference the broken Hampi image", () => {
  const styles = readFileSync(new URL("../css/roamingiq.css", import.meta.url), "utf8");
  assert.equal(styles.includes("photo-1600100397608-f010f1f9f7a0"), false);
  assert.match(styles, /photo-1721195807515-70bcc589bb08/);
});

 
test("package booking carries the selected homepage date into the reservation form", () => {
  assert.match(source, /const requestedDate=String\(\$\("#dateSearch"\)\?\.value\|\|""\)/);
  assert.match(source, /dateInput\.value=dateAllowed\?requestedDate:""/);
  assert.match(source, /dateInput\.dispatchEvent\(new Event\("change"/);
  assert.match(source, /Reserve my spot/);
  assert.match(source, /held for up to 30 minutes/);
});

test("journey planner only routes to verified coordinates returned by RoamingIQ", () => {
  const body=source.slice(source.indexOf("function resolveDestinationCoords("),source.indexOf("function bindGuideJourney("));
  assert.doesNotMatch(body, /nominatim|fetch\(/i);
  const render=Function("esc","CFG",body+";return guideRouteLinks")(String,{});
  for(const d of [{},{latitude:null,longitude:1},{lat:" ",lng:1},{lat:91,lng:0},{lat:0,lng:-181}]){
    const html=render(d,"Test");
    assert.match(html,/No verified pin yet/);
    assert.doesNotMatch(html,/maps\/dir|data-road-route/);
  }
  assert.match(render({latitude:0,longitude:73},"Test"),/destination=0%2C73/);
  assert.match(render({lat:"18.5",lng:"73.8"},"Test"),/destination=18.5%2C73.8/);
});

test("destination results expose guide details and only offer routing for verified coordinates", () => {
  const body=source.slice(source.indexOf("function renderGuideResults(rows)"),source.indexOf("function destinationPhoto("));
  assert.match(body,/pin\?[^:]*data-map-route-to/);
  assert.match(body, /data-destination-guide/);
  assert.match(body, /data-map-route-to/);
  assert.match(body, /resolveDestinationCoords\(d\)/);
  assert.match(body, /No verified pin yet/);
  assert.match(body, /d\.opening_hours/);
  assert.match(body, /d\.best_time/);
});


test("API timeout message reports seconds, not raw milliseconds", () => {
  assert.match(source, /Math\.ceil\(timeoutMs\/1000\)/);
  assert.doesNotMatch(source, /within \"\+timeoutMs\+\" seconds/);
});

test("removed OSM map cannot leave a blank tile container or load external tiles", () => {
 const page = readFileSync(new URL("../../index.html", import.meta.url), "utf8");
 assert.doesNotMatch(page+source,/leaflet|tile\.openstreetmap|id="destinationMap"|destinationTileLayer/i);
 assert.match(page,/id="guideResults"/);
});

test("destination workspace separates free discovery from paid planning and uses curated map links", () => {
 const start=source.indexOf("let guideOpenSequence=0;");
 const end=source.indexOf("\nlet guideIndex=",start);
 const body=source.slice(start,end);
 assert.notEqual(start,-1);
 assert.ok(body.includes('guideFreeTabs=new Set(["overview","budget"])'));
 assert.ok(body.includes("!paid&&!guideFreeTabs.has(key)?locked(key)"));
 for(const key of ["itinerary","stays","food","transit","budget"])assert.ok(body.includes('["'+key+'"'));
 assert.ok(body.includes("renderBudget"));
 assert.ok(body.includes("renderItinerary"));
 assert.ok(body.includes("AI illustration · not actual site"));
 assert.ok(body.includes('resolveDestinationCoords(a)?maps(resolveDestinationCoords(a)):search(query(a),"Find on Google Maps")'));
 const helper=body.slice(body.indexOf("function guideMapLink("),body.indexOf("function guideList("));
 const link=Function(helper+";return guideMapLink")();
 assert.equal(new URL(link("Fort, Wai")).searchParams.get("query"),"Fort, Wai");
 assert.equal(new URL(link("18.5,73.8","driving")).searchParams.get("destination"),"18.5,73.8");
 assert.ok(body.includes('target="_blank" rel="noopener noreferrer"'));
 assert.ok(body.includes('customerSession:true,timeoutMs:9000,cache:"no-store"'));
});

test("cold exact city search reuses both published pages without a third query",async()=>{
 const slice=source.slice(source.indexOf("let guideIndex="),source.indexOf("let publishedTrips"));
 const calls=[],seen=[];
 const api=async path=>{
  calls.push(path);
  const page=new URL("https://example.test"+path).searchParams.get("page");
  return {total:108,destinations:[{id:page,name:page==="1"?"Pune":"Goa"}]};
 };
 const host={replaceChildren(){},insertAdjacentHTML(){throw Error("Unexpected fallback")}};
 const run=Function("api","CFG","$","renderGuideResults","renderExploreDestinations",slice+";return {warmGuides,findGuides}")(api,{},()=>host,rows=>seen.push(rows[0].name),()=>{});
 await Promise.all([run.warmGuides(),run.findGuides("Goa")]);
 assert.deepEqual(calls,["/destinations/catalog?page=1&limit=100&view=web","/destinations/catalog?page=2&limit=100&view=web"]);
 assert.equal(seen.at(-1),"Goa");
});

test("only explicit PayPur standby can offer an unpaid reservation",async()=>{
 const body=source.slice(source.indexOf("async function loadPaymentReadiness("),source.indexOf("let checkoutScript;"));
 const check=api=>Function("api","CFG","state",body+";return loadPaymentReadiness()")(api,{},{});
 assert.equal(await check(async()=>{throw new Error("timeout")}),null);
 assert.equal(await check(async()=>({gateway:"UNKNOWN",checkout_enabled:false})),null);
 assert.equal(await check(async()=>({gateway:"RAZORPAY",checkout_enabled:true})),null);
 assert.equal(await check(async()=>({gateway:"RAZORPAY",checkout_enabled:false})),null);
 assert.equal(await check(async()=>({gateway:"RAZORPAY",checkout_enabled:true,merchant_configured:true})),null);
 assert.equal(await check(async()=>({gateway:"PAYPUR",mode:"STANDBY_DISABLED",checkout_enabled:false})),false);
 const ready={gateway:"PAYPUR",mode:"ACTIVE",checkout_enabled:true,merchant_configured:true};
 assert.equal(await check(async()=>ready),true);
 assert.equal(await check(async()=>({...ready,merchant_configured:false})),null);
 assert.equal(await check(async()=>({...ready,mode:"TEST"})),null);
 const submit=source.slice(source.indexOf("async function submitBooking("),source.indexOf("async function adminLogin("));
 assert.match(submit,/paymentReady===null[\s\S]*?return;[\s\S]*?!window.confirm[\s\S]*?return;[\s\S]*?customerPost\("\/bookings"/);
});

test("booking refresh only loads the active pane and preserves the mobile feedback area",()=>{
 const html=readFileSync(new URL("../../index.html",import.meta.url),"utf8");
 assert.match(source,/adminTab\(b\.closest\("\.admin-pane"\)/);
 assert.doesNotMatch(source,/loadAdminOverview\(\);loadHealth\(\);loadAdminBookings/);
 assert.match(html,/id="bookingFeedback" role="status"[\s\S]*?<table[^>]*>[\s\S]*?id="adminBookings"/);
 assert.match(source,/if\(version!==bookingVersion\)return/);
 const activity=html.split('id="activityEditForm"')[1].split('</form>')[0];
 const offer=html.split('id="packageEditForm"')[1].split('</form>')[0];
 assert.doesNotMatch(activity,/booking_window_start/);
 assert.match(offer,/booking_window_start/);
 assert.match(activity,/ENQUIRY_ONLY/);
});
test("dated sessions and four-night prices use bookable inventory",()=>{
 const sessions=Function(source.slice(source.indexOf("function activitySessions("),source.indexOf("function startActivityBooking("))+";return activitySessions")();
 const item={available_slots:10,price_inr:100,schedules:["09:00-12:00","2099-02-30","2099-01-01 09:00-12:00","2099-01-01 13:00-12:00"]};
 assert.deepEqual(sessions(item,"2099-01-01"),["2099-01-01 09:00-12:00"]);
 assert.deepEqual(sessions({...item,availability_type:"ENQUIRY_ONLY"},"2099-01-01"),[]);
 const price=Function(source.slice(source.indexOf("function flexiblePrice("),source.indexOf("async function startBooking("))+";return flexiblePrice")();
 assert.equal(price(4499,"2026-12-31","2027-01-04",4),4499);
 assert.equal(price(4499,"2026-12-31","2027-01-03",4),3374);
 assert.equal(price(4499,"2026-12-30","2027-01-04",4),0);
});

test("Branding verifies preview first and reverts the discovery flag on a failing public check",async()=>{
 const saveCode=source.slice(source.indexOf("async function saveCheckedBranding("),source.indexOf("async function saveBranding("));
 const calls=[],key="website_hotel_discovery_enabled",form={dataset:{finder:"off"},elements:{[key]:{checked:true}}};
 const save=Function("api","setBranding","verifyFinder",saveCode+";return saveCheckedBranding")(
 async(path,options)=>{assert.equal(path,"/admin/branding");const branding=JSON.parse(options.body);calls.push(branding[key]);return {branding}},
 ()=>{},async preview=>{calls.push(preview?"preview":"public");if(!preview)throw Error("missing")});
 await assert.rejects(save({[key]:true},form),/disabled/);
 assert.deepEqual(calls,["preview",true,"public",false]);
 assert.equal(form.elements[key].checked,false);
});

test("operator route binds operator controls independently of missing admin-only elements", async () => {
  const vm = await import("node:vm");
  const elements = new Map();
  for (const id of ["operatorLoginForm", "operatorLogout", "operatorRefresh", "operatorPackageServiceRefresh", "operatorPackageServices", "operatorBookings", "operatorInventory", "operatorProfile"]) {
    elements.set("#"+id, {handlers:{}, addEventListener(name,handler){(this.handlers[name] ||= []).push(handler);}});
  }
  const doc = {querySelector:s=>elements.get(s)||null, querySelectorAll:()=>[],addEventListener(){}};
  const context = {window:{}, document:doc, console};
  vm.runInNewContext(source.replace('document.addEventListener("DOMContentLoaded",init);','window.testBindings={initOperatorEvents,init};'),context);
  context.window.testBindings.initOperatorEvents();
  assert.equal(elements.get("#operatorLoginForm").handlers.submit.length,1);
  assert.equal(elements.get("#operatorLogout").handlers.click.length,1);
  assert.equal(elements.get("#operatorInventory").handlers.submit.length,2);
  assert.match(context.window.testBindings.init.toString(),/if\(route==="\/operator"\)\{\s*initOperatorEvents\(\);showOperator\(\);return;/);
});

test("admin logout clears both session stores and returns to login without a runtime error", async () => {
  const vm = await import("node:vm");
  const removed=[], visible=[], notes=[];
  const storage = kind=>({removeItem:key=>removed.push(kind+":"+key)});
  const context={window:{localStorage:storage("local"),sessionStorage:storage("session")},document:{addEventListener(){}},console};
  vm.runInNewContext(source.replace('document.addEventListener("DOMContentLoaded",init);','setPortalModal=(id,on)=>window.visible.push([id,on]);toast=(msg)=>window.notes.push(msg);window.testBindings={logoutAdmin,state};'),{...context,window:Object.assign(context.window,{visible,notes})});
  context.window.testBindings.state.adminToken="test-only";
  context.window.testBindings.logoutAdmin();
  assert.equal(context.window.testBindings.state.adminToken,"");
  assert.deepEqual(removed,["local:ri_admin_token","local:ri_admin_user","session:ri_admin_token","session:ri_admin_user"]);
  assert.equal(JSON.stringify(visible),JSON.stringify([["adminModal",false],["adminLoginModal",true]]));
  assert.deepEqual(notes,["Admin session closed."]);
});

test("package save toggle persists safely and share uses the real package deep link", async () => {
  const vm=await import("node:vm");const store=new Map(),shared=[],notes=[];
  const button={dataset:{},setAttribute(){},querySelector(){return null}};
  const context={window:{notes},document:{querySelector:q=>q.includes("data-package-save")?button:null,querySelectorAll:()=>[],addEventListener(){}},localStorage:{getItem:k=>store.get(k),setItem:(k,v)=>store.set(k,v)},navigator:{share:async x=>shared.push(x)},URL,console};
  vm.runInNewContext(source.replace('document.addEventListener("DOMContentLoaded",init);','toast=msg=>window.notes.push(msg);renderPackages=()=>{};window.testBindings={togglePackageSave,sharePackage,savedPackageIds};'),context);
  context.window.testBindings.togglePackageSave("package 123");
  assert.equal(context.window.testBindings.savedPackageIds().has("package 123"),true);
  await context.window.testBindings.sharePackage("package 123");
  assert.equal(new URL(shared[0].url).searchParams.get("package"),"package 123");
  assert.equal(new URL(shared[0].url).origin,"https://roamingiq.in");
  context.window.testBindings.togglePackageSave("package 123");
  assert.equal(context.window.testBindings.savedPackageIds().has("package 123"),false);
});

test("pass cards follow admin visibility and pricing, including a partial catalogue", async()=>{
 const code=source.slice(source.indexOf("let planRequest="),source.indexOf("async function startMembershipCheckout"));
 const state={paymentReadiness:{mode:"TEST"}},status={},box={replaceChildren(){}};
 const run=new Function("state","$","api","loadPaymentReadiness","renderPublicMembershipPlans",code+";return loadPublicMembershipPlans()");
 const plan={plan_id:"plan_daily",title:"Day",price_inr:120,duration_days:1};
 await run(state,id=>id==="#itineraryPlanCards"?box:status,async()=>({catalog_version:2,plans:[plan,{...plan,is_active:false}]}),async()=>true,()=>{});
 assert.deepEqual(state.publicMembershipPlans,[plan]);
 assert.match(status.textContent,/Test Mode/);
});

test("test-mode checkout rejects a live key before opening a widget",async()=>{
 const code=source.slice(source.indexOf("async function checkoutBooking"),source.indexOf("async function submitBooking"));
 const run=new Function("state","window","loadRazorpay","customerPost","const CFG={isolatedTester:true};"+code+';return checkoutBooking("booking",99)');
 await assert.rejects(run({paymentReadiness:{mode:"TEST"}},{confirm:()=>true},async()=>{},async()=>({booking_id:"booking",key_id:"rzp_live_invalid",mode:"TEST",amount_paise:9900,order_id:"order",currency:"INR"})),/order changed/);
});

test("admin editors are mounted above the fullscreen portal, outside clipped panels",()=>{
 const css=readFileSync(new URL("../css/roamingiq.css",import.meta.url),"utf8");
 assert.match(css,/admin-portal-open>[^{}]+:not\(\.admin-editor\):not\(\.modal-backdrop\)/);
 assert.match(css,/admin-portal-open>\.admin-editor\{z-index:3020/);
 const code=source.slice(source.indexOf("function modal(id)"),source.indexOf("function authOpen",source.indexOf("function modal(id)")));
 for(const id of ["activityEditModal","packageDepartureModal","packageEditModal"]){
  const el={classList:{add(x){assert.equal(x,"admin-editor")}}};
  let mounted=false;
  new Function("$","document",code+";return modal('"+id+"')")(()=>el,{body:{append(x){mounted=x===el}}});
  assert.ok(mounted);
 }
});

test("decorative partner art cannot intercept application taps",()=>{
 const css=readFileSync(new URL("../css/roamingiq.css",import.meta.url),"utf8");
 assert.match(css,/\.partner-art\{pointer-events:none\}/);
 assert.match(css,/\.partner-panel \.partner-art\{display:none\}/);
});

test("every destination has manual trip estimates even without a verified map pin", () => {
  const body=source.slice(source.indexOf("function resolveDestinationCoords("),source.indexOf("function bindGuideJourney("));
  const render=Function("esc","CFG",body+";return guideRouteLinks")(String,{});
  for(const place of [{},{latitude:18,longitude:74}]){
    const html=render(place,"City");
    assert.equal((html.match(/data-fuel type/g)||[]).length,3);
    assert.match(html,/data-fare-estimates/);
    assert.match(html,/data-departure/);
  }
});

test("shareable guide requests paid data without caching and limits public previews",()=>{
  const guide=source.slice(source.indexOf("async function openPaidDestinationGuide"));
  assert.ok(guide.includes('location.assign("/?guide="+encodeURIComponent(id))'));
  assert.ok(guide.includes('customerSession:true,cache:"no-store"'));
  assert.ok(guide.includes('places.slice(0,paid?places.length:2)'));
  assert.ok(guide.includes('["Overview","Attractions","Itinerary","Stays","Food","Transport","Safety","Budget"]'));
  assert.ok(guide.includes('paid?(attractionFilter+attractionGrid+'));
  assert.ok(guide.includes('paid?hotels+block('));
  assert.ok(guide.includes('   budget\n  ];'));
});

test("guide pass links carry destination selection and retain free budget",()=>{
 const guide=source.slice(source.indexOf("async function openPaidDestinationGuide"),source.indexOf("let guideIndex="));
 assert.match(guide,/pass_destination=/);
 assert.match(guide,/data-pass-url/);
 assert.match(guide,/data-budget-style/);
 assert.match(guide,/data-place-category/);
 assert.match(guide,/Overview and budget are free/);
 const checkout=source.slice(source.indexOf("async function startMembershipCheckout"),source.indexOf("async function openCustomTripRequest"));
 assert.match(checkout,/state\.passDestination/);
 assert.doesNotMatch(checkout,/sessionStorage/);
});
test("daily purchase carries the selected guide across sign-in and never reuses a different destination order",()=>{
  assert.match(source,/state\.pendingPassPlan/);
  assert.match(source,/id="dailyDestination"/);
  assert.match(source,/sub_item_id:target\?\.id/);
  assert.match(source,/plan\.duration_days,target\?\.id/);
  assert.match(source,/state\.passOrder=null/);
  assert.match(source,/data-membership-plan/);
});

test("catalogue covers omit non-property fallbacks and reject unsafe URLs",()=>{
  const photo=Function(source.slice(source.indexOf("function cataloguePhoto("),source.indexOf("function coverArt("))+";return cataloguePhoto")();
  for(const bad of ["",null,"http://example.test/x.jpg","javascript:alert(1)","https://images.unsplash.com/photo","https://example.test/ai-illustrations/test.jpg"])assert.equal(photo(bad),"");
  assert.equal(photo("https://example.test/cover.jpg"),"https://example.test/cover.jpg");
});

test("PayPur checkout redirects only to a matching verified provider order",async()=>{
 const code=source.slice(source.indexOf("async function checkoutBooking"),source.indexOf("async function submitBooking"));
 const go=new Function("state","window","customerPost",code+';return checkoutBooking("bk",99)');
 const ready={paymentReadiness:{gateway:"PAYPUR",checkout_enabled:true,merchant_configured:true,mode:"ACTIVE"}};
 const urls=[],browser={location:{assign:url=>urls.push(url)}};
 const order={gateway:"PAYPUR",booking_id:"bk",order_id:"pp_ord_abcdef0123456789",status:"SUCCESS",amount_inr:99,pay_url:"https://upi.paypur.in/pay/example"};
 for(const proposal of [{amount_inr:1},{booking_id:"other"},{pay_url:"https://upi.paypur.in.example.com/"},{order_id:""}])
  await assert.rejects(go(ready,browser,async()=>({...order,...proposal})),/verified/);
 assert.deepEqual(urls,[]);
 await go(ready,browser,async(path,body)=>{
  assert.equal(path,"/payments/paypur/initiate");assert.deepEqual(body,{booking_id:"bk"});return order;
 });
 assert.deepEqual(urls,[order.pay_url]);
});

test("hotel launch preview and post-save search both use the admin session",async()=>{
 const code=source.slice(source.indexOf("async function verifyFinder"),source.indexOf("async function saveCheckedBranding"));
 const paths=[];
 const verify=Function("api","$",code+";return verifyFinder")(async(path,opts)=>{
  assert.equal(opts.auth,true);assert.equal(opts.cache,"no-store");
  paths.push(path.split("?")[0]);
  const id=path.includes("Marriott")?"way/211082516":path.includes("Sheraton")?"way/1211582154":path.includes("offset")?"second":"first";
  return {results:[{booking_supported:false,price_inr:null,available_rooms:null,availability_state:"NOT_VERIFIED",latitude:18,longitude:73,planning_budget:{},website:"https://example.org",source_id:id,source:path.includes("source=osm")?"osm":"overture",photo:{image_url:"image",license_url:"license"}}]};
 },()=>({}));
 await verify(true);await verify(false);
 assert.equal(paths.filter(x=>x==="/admin/accommodation-directory/preview").length,10);
 assert.equal(paths.filter(x=>x==="/hotel-discovery").length,10);
});

const savedCode=source.slice(source.indexOf("function savedPaymentAction"),source.indexOf("async function loadCustomerPanel"));
test("saved checkout only offers eligible unexpired unpaid reservations",()=>{
 const render=Function("esc","money",savedCode+";return savedPaymentAction")(String,String);
 const b={id:"saved",amount_paid_inr:3374,category:"PACKAGE",payment_mode:"UNPAID",status:"REQUESTED",reservation_expires_at:Date.now()/1000+60};
 for(const category of ["PACKAGE","ACTIVITY","MEMBERSHIP"])assert.match(render({...b,category}),/data-resume-payment="saved".*3374/);
 for(const patch of [{status:"CONFIRMED"},{status:"CANCELLED"},{category:"STAY"},{payment_mode:"PAYPUR_UPI"},{item_id:"plan_daily"},{reservation_expires_at:1},{amount_paid_inr:0}])assert.doesNotMatch(render({...b,...patch}),/data-resume-payment/);
});
test("saved payment checks readiness again and blocks double clicks without a new booking",async()=>{
 let ready=false;
 const calls=[],btn={nextElementSibling:{},isConnected:true,dataset:{resumePayment:"original",total:"3374",until:Date.now()+30000},closest:()=>null};
 const resume=Function("loadPaymentReadiness","checkoutBooking",savedCode+";return resumeSavedPayment")(async()=>ready,async(...args)=>calls.push(args));
 await resume(btn);
 assert.equal(calls.length,0);
 ready=true;
 await Promise.all([resume(btn),resume(btn)]);
 assert.deepEqual(calls,[["original",3374]]);
 btn.dataset.until=1;
 await resume(btn);
 assert.equal(calls.length,1);
 assert.match(btn.nextElementSibling.textContent,/expired/);
});

test("new reservations check the server price before opening PayPur",()=>{
 const check=Function(source.slice(source.indexOf("function checkBookingPrice"),source.indexOf("async function checkoutBooking"))+";return checkBookingPrice")();
 for(const price of [99,999,4999,10999,4499,500]){
  check({amount_paid_inr:price},price);
  for(const amount of [undefined,0,price+1,NaN])assert.throws(()=>check({amount_paid_inr:amount},price),/price changed/);
 }
 assert.match(source,/checkBookingPrice\(state.passOrder,plan.price_inr\);\s*if\(\(await checkoutBooking/);
 assert.match(source,/checkBookingPrice\(.*serverAmount.*unitPrice\*count\);\s*if\(\(await checkoutBooking/);
 assert.doesNotMatch(source,/online payment is currently disabled/);
});


test("pass checkout skips only fresh active readiness and retains price validation",async()=>{
 const body=source.slice(source.indexOf("async function startMembershipCheckout"),source.indexOf("async function openCustomTripRequest"));
 const run=new Function("state","$","loadPaymentReadiness","customerPost","checkBookingPrice","checkoutBooking","toast","localDateKey",body+";return startMembershipCheckout('plan_daily')");
 const ready={gateway:"PAYPUR",mode:"ACTIVE",checkout_enabled:true,merchant_configured:true};
 for(const [age,enabled,expectedChecks,allowed] of [[1000,true,0,true],[31000,true,1,true],[1000,false,1,false],[-1000,true,1,true]]){
  const calls=[],status={};
  const state={user:{user_id:"u"},token:"t",publicMembershipPlans:[{plan_id:"plan_daily",title:"Daily",price_inr:99,duration_days:1}],passDestination:{id:"goa",name:"Goa"},membershipCheckoutEnabled:enabled,paymentReady:true,paymentReadiness:ready,paymentReadyCheckedAt:Date.now()-age};
  await run(state,()=>status,async()=>{calls.push("readiness");return allowed},async(path,payload)=>{calls.push("booking");assert.equal(payload.sub_item_id,"goa");return {booking_id:"bk",amount_paid_inr:99}},(booking,price)=>{calls.push("price");assert.equal(booking.amount_paid_inr,price)},async(id,price)=>{calls.push("checkout");assert.equal(id,"bk");assert.equal(price,99);return {redirecting:true}},()=>{},()=>"2026-12-31");
  assert.equal(calls.filter(x=>x==="readiness").length,expectedChecks);
  assert.deepEqual(calls.filter(x=>x!=="readiness"),allowed?["booking","price","checkout"]:[]);
  assert.equal(state.buyingPass,false);
 }
});

test("conversational planner uses customer session, remembers follow-ups and labels offline responses",async()=>{
 const body=source.slice(source.indexOf("const riChat="),source.indexOf("async function generatePublicItinerary"));
 const calls=[],nodes={};
 function node(){return {children:[],textContent:"",value:"",append(...items){this.children.push(...items)},replaceChildren(){this.children=[]},scrollTop:0,scrollHeight:0}}
 const doc={createElement:node,createTextNode:value=>({textContent:value})};
 const get=id=>nodes[id]||(nodes[id]=node());
 const state={token:"customer1",user:{user_id:"u"}};
 let response={source:"ai",reply:"Day 1: Explore the city."};
 const chat=Function("$","document","state","api","authOpen",body+";return {sendAiChat,resetAiChat,riChat}")(get,doc,state,async(path,opts)=>{calls.push({path,opts,body:JSON.parse(opts.body)});return response},()=>{});
 get("#riAiInput").value="Plan a Goa trip";
 await chat.sendAiChat();
 get("#riAiInput").value="Make it cheaper";
 await chat.sendAiChat();
 assert.equal(calls[0].path,"/ai/chat");
 assert.equal(calls[0].opts.customerSession,true);
 assert.equal(calls[1].body.history[0].content,"Plan a Goa trip");
 assert.equal(calls[1].body.history[1].role,"assistant");
 response={source:"offline_smart_planner",reply:"Offline tips"};
 get("#riAiInput").value="Add beaches";
 await chat.sendAiChat();
 assert.match(get("#riAiStatus").textContent,/Send to retry/);
 assert.equal(get("#riAiInput").value,"Add beaches");
 assert.doesNotMatch(JSON.stringify(get("#riAiMessages")),/Offline tips/);
 get("#riAiInput").value="मला बीडची ट्रिप करून दे";
 await chat.sendAiChat();
 assert.match(get("#riAiStatus").textContent,/पुन्हा पाठवा/);
 assert.equal(chat.riChat.history.length,4);
 state.token="customer2";
 get("#riAiInput").value="Plan Hampi";
 response={source:"ai",reply:"Hampi plan"};
 await chat.sendAiChat();
 assert.deepEqual(calls.at(-1).body.history,[]);
});

test("AI chat shows pending state and pass rejection inside conversation",async()=>{
 const body=source.slice(source.indexOf("const riChat="),source.indexOf("async function generatePublicItinerary"));
 const nodes={};
 function node(){return {children:[],textContent:"",value:"",append(...items){this.children.push(...items)},replaceChildren(){this.children=[]},scrollTop:0,scrollHeight:0}}
 const doc={createElement:node,createTextNode:value=>({textContent:value})};
 const get=id=>nodes[id]||(nodes[id]=node());
 const state={token:"customer1",user:{user_id:"u"}};
 let reject;
 const chat=Function("$","document","state","api","authOpen",body+";return {sendAiChat,riChat}")(get,doc,state,()=>new Promise((_,r)=>{reject=r}),()=>{});
 get("#riAiInput").value="Plan Beed";
 const request=chat.sendAiChat();
 const pending=get("#riAiMessages").children.at(-1);
 assert.equal(pending.children[1].textContent,"Planning your reply…");
 reject(Object.assign(new Error("Pass required"),{status:402}));
 await request;
 assert.match(pending.children[1].textContent,/does not currently have an active/);
 assert.equal(pending.children[2].href,"#itinerary-plans");
 assert.equal(get("#riAiInput").value,"Plan Beed");
 assert.equal(get("#riAiSend").disabled,false);
 assert.equal(chat.riChat.history.length,0);
});

test("admin AI test requires an admin session and distinguishes fallback from live response",async()=>{
 const body=source.slice(source.indexOf("async function testAdminAiEngine"),source.indexOf("async function loadAdminAiEngine"));
 const state={adminToken:""},cfg={previewMode:false},button={disabled:false},status={textContent:""},calls=[];
 const get=id=>id==="#adminAiTestButton"?button:status;
 let response={source:"offline_smart_planner",reply:"Offline plan"};
 const run=Function("$","state","CFG","api",body+";return testAdminAiEngine")(get,state,cfg,async(path,options)=>{calls.push({path,options});return path==="/admin/ai/config"?{config:{primary_provider:"openai",openai_model:"gpt-6-luna"}}:response});
 const event={preventDefault(){},currentTarget:{elements:{message:{value:"Plan Beed"}}}};
 await run(event);
 assert.equal(calls.length,0);
 state.adminToken="admin-fixture";
 cfg.previewMode=true;
 await run(event);
 assert.equal(calls.length,0);
 cfg.previewMode=false;
 await run(event);
 assert.match(status.textContent,/Live AI not confirmed/);
 assert.doesNotMatch(status.textContent,/Offline plan/);
 assert.equal(calls[1].path,"/ai/chat");
 assert.equal(JSON.parse(calls[1].options.body).message,"Plan Beed");
 assert.equal(button.disabled,false);
 response={source:"ai",reply:"A two-day itinerary"};
 await run(event);
 assert.match(status.textContent,/Live AI response received/);
 assert.match(status.textContent,/Actual serving provider is not reported/);
});

test("AI monitoring presents partial outages without raw JSON or false healthy counts",async()=>{
 const host={dataset:{},querySelectorAll:()=>[]};
 const body=source.slice(source.indexOf("async function loadAdminAiEngine()"),source.indexOf("function initOperatorEvents()"));
 const run=Function("$","state","api","esc",body+";return loadAdminAiEngine")(()=>host,{adminToken:"fixture"},async path=>{
  if(path.endsWith("/alerts"))throw Error("Missing permission");
  if(path.endsWith("/summary"))return {service_status:"DEGRADED",metrics:{active_system_alerts:null,alerts_available:false,pending_payments:3}};
  return {services:{packages:true},total_events:0,cache_hits:0};
 },String);
 await run();
 assert.match(host.innerHTML,/DEGRADED/);
 assert.match(host.innerHTML,/Open alerts<\/span><strong[^>]*>Unavailable/);
 assert.match(host.innerHTML,/Missing permission/);
 assert.doesNotMatch(host.innerHTML,/<pre|alerts_available/);
});

test("legacy monitoring uses all orders or shows unavailable without payment access",async()=>{
 const host={dataset:{},querySelectorAll:()=>[]};
 let allowed=true;
 const body=source.slice(source.indexOf("async function loadAdminAiEngine()"),source.indexOf("function initOperatorEvents()"));
 const run=Function("$","state","api","esc",body+";return loadAdminAiEngine")(()=>host,{adminToken:"fixture"},async path=>{
  if(path.endsWith("/summary"))return {metrics:{pending_payments:0,failed_payments:0}};
  if(path.endsWith("/payments/metrics")){
   if(!allowed)throw Error("Forbidden");
   return {pending_payments:13,failed_transactions:2};
  }
  return {alerts:[],services:{},total_events:0,cache_hits:0};
 },String);
 await run();
 assert.match(host.innerHTML,/Pending payments<\/span><strong[^>]*>13/);
 allowed=false;
 await run();
 assert.match(host.innerHTML,/Pending payments<\/span><strong[^>]*>Unavailable/);
});

test("support read receipts skip legacy and private messages and stop when the thread changes",async()=>{
 const code=source.slice(source.indexOf("async function acknowledgeSupport("),source.indexOf("async function openCustomerSupport("));
 const host={dataset:{ticket:"t"},isConnected:true},calls=[];
 const run=Function("state","api","toast",code+";return acknowledgeSupport")({token:"customer"},async(path,options)=>{
  calls.push({path,options});host.dataset.ticket="new";
 },()=>assert.fail("Unexpected receipt failure"));
 await run("t",[{id:"legacy"},{id:"private",unread:1,is_internal_note:true}],true,host);
 assert.equal(calls.length,0);
 await run("t",Array.from({length:201},(_,i)=>({id:String(i),unread:1})),true,host);
 assert.equal(calls.length,1);
 assert.equal(calls[0].path,"/support/threads/t/read");
 assert.equal(calls[0].options.customerSession,true);
 assert.equal(JSON.parse(calls[0].options.body).message_ids.length,200);
});
test("a delayed gateway readiness result cannot unhide a payment under review",async()=>{
 let complete;
 const ready=new Promise(resolve=>complete=resolve);
 const status={},pay={hidden:true,dataset:{until:Date.now()+50000},isConnected:true,nextElementSibling:status};
 const slot={querySelector:s=>s==="[role=status]"?status:pay};
 const check={dataset:{checkExistingPayment:"original"},addEventListener(){},closest:s=>s==="[data-payment-slot]"?slot:null};
 const box={querySelectorAll:s=>s==="[data-review-payment]"?[]:s==="[data-resume-payment]"?[pay]:[check]};
 const {prepareSavedPayments,checkSavedPayment}=Function("loadPaymentReadiness","customerPost",savedCode+";return {prepareSavedPayments,checkSavedPayment}")(()=>ready,async()=>({booking_id:"original",status:"PENDING"}));
 const loading=prepareSavedPayments(box);
 await checkSavedPayment(check);
 complete(true);await loading;
 assert.equal(pay.hidden,true);
 assert.equal(pay.dataset.review,"hold");
 assert.match(status.textContent,/do not pay again/);
});
test("payment review reopens an existing case without posting or retrying checkout",async()=>{
 const calls=[];
 const review=Function("state","api","openCustomerSupport",savedCode+";return reviewSavedPayment")({token:"test"},async(path,options)=>{
  calls.push([path,options.customerSession,options.method]);
  return {threads:[{category:"PAYMENT",subject:"Payment review · REF-A",id:"case1",status:"OPEN"}]};
 },async id=>calls.push(id));
 await review({dataset:{reviewPayment:"A",reference:"REF-A"},isConnected:true});
 assert.deepEqual(calls,[["/support/threads",true,undefined],"case1"]);
});
