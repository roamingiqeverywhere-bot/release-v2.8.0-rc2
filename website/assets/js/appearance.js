(() => {
"use strict";
const palettes={
 signature:["Signature Orange","#bd4207","#09645b","Warm white · bold photography"],
 luxury:["Luxury Explorer","#132a49","#9a6816","Ivory · editorial serif"],
 nature:["Nature Escape","#185440","#995029","Soft cream · forest and clay"],
 minimal:["Modern Minimal","#08645f","#cf4705","White · geometric type"]
};
// Seasonal collections are editorial choices, not an event calendar.
const festivals={
 sankranti:["Makar Sankranti","#a53b07","#00647c","January · Kite skies","#ffc764","M16 1 29 14 16 29 3 14Z M3 14H29 M16 1V29 M9 26L5 30"],
 carnival:["Goa Carnival","#7434a8","#007572","February · Carnival masks","#7ef4db","M2 9Q9 6 16 12Q23 6 30 9Q29 30 16 20Q3 30 2 9Z M7 13L13 16Q7 19 7 13 M25 13L19 16Q25 19 25 13"],
 holi:["Holi","#af145d","#006999","March · Gulal skies","#ffb9de","M16 3Q2 19 16 19Q30 19 16 3Z M5 16Q-2 28 7 26Q13 24 5 16Z M27 16Q19 24 25 26Q34 28 27 16Z"],
 baisakhi:["Baisakhi","#8f4704","#256034","April · Golden harvest","#ffdb72","M16 30V6 M16 26Q5 25 5 17Q16 18 16 26 M16 26Q27 25 27 17Q16 18 16 26 M16 16Q7 15 7 7Q16 8 16 16 M16 16Q25 15 25 7Q16 8 16 16 M16 8V1"],
 maharashtra:["Maharashtra Day","#a1370b","#4e467f","May · Hill forts","#ffb380","M2 28L10 16H22L30 28Z M10 16V9H22V16 M16 9V1L26 4 16 7 M13 28V23A3 3 0 0 1 19 23V28"],
 yoga:["Yoga Day","#00685f","#855329","June · Sunrise retreats","#a1f5df","M2 21H30 M8 21A8 8 0 0 1 24 21 M16 3V8 M5 8L9 12 M27 8L23 12 M6 25H26 M11 29H21"],
 ratha:["Rath Yatra","#962135","#994f00","July · Chariot wheels","#ffcf79","M16 2A14 14 0 1 0 16.01 2 M16 7A9 9 0 1 0 16.01 7 M16 2V30 M2 16H30 M6 6L26 26 M26 6L6 26"],
 freedom:["Independence Day","#135181","#087344","August · India journeys","#ffc283","M3 26L11 12 15 17 20 8 30 26Z M20 8V1L28 3 20 5 M6 29H26"],
 ganesh:["Ganesh Utsav","#a83510","#822b62","September · Modak trails","#ffd389","M16 3C14 11 3 12 5 23Q16 30 27 23C29 12 18 11 16 3Z M16 3Q5 24 16 26Q27 24 16 3 M3 29H29"],
 diwali:["Diwali","#542981","#9c470c","October · Festival of lights","#ffda86","M2 18H30Q16 40 2 18Z M16 2Q5 15 16 15Q27 15 16 2Z M3 8L6 11 M29 8L26 11"],
 pushkar:["Pushkar Fair","#944123","#175871","November · Desert evenings","#ffd297","M2 26Q9 15 18 21T30 18 M2 30H30 M6 17A10 10 0 1 1 26 17 M16 2V16 M6 9L26 15 M26 9L6 15"],
 christmas:["Christmas","#99263a","#076144","December · Starlit escapes","#a7eacc","M16 2L20 12 30 13 22 20 25 30 16 24 7 30 10 20 2 13 12 12Z"]
};
festivals.newyear=["New Year","#193d68","#99600c","January · Fresh journeys","#ffe39c","M16 1V31 M1 16H31 M5 5L27 27 M5 27L27 5"];
const travel={
 summer:["Summer","#a63e05","#00746f","Mar – May · Summer escapes"],
 monsoon:["Monsoon","#005e53","#3b6193","Jun – Sep · Rainy season"],
 winter:["Winter","#1f4773","#07676b","Oct – Feb · Winter journeys"]
};
Object.assign(palettes,festivals,travel);
const fixed=[["christmas","12-18","12-29"],["newyear","12-30","01-05"],["sankranti","01-12","01-16"],["baisakhi","04-12","04-15"],["maharashtra","05-01","05-03"],["yoga","06-19","06-23"],["freedom","08-12","08-16"]];
function calendar(date=new Date(),windows=[]){
 const parts=Object.fromEntries(new Intl.DateTimeFormat("en-CA",{timeZone:"Asia/Kolkata",year:"numeric",month:"2-digit",day:"2-digit"}).formatToParts(date).map(x=>[x.type,x.value]));
 const today=parts.year+"-"+parts.month+"-"+parts.day,md=today.slice(5);
 const explicit=windows.find(w=>festivals[w.preset]&&w.start<=today&&today<=w.end);
 const festival=explicit?.preset||fixed.find(([k,start,end])=>start<=end?md>=start&&md<=end:md>=start||md<=end)?.[0]||"signature";
 const m=Number(parts.month);return {festival,season:m>=3&&m<=5?"summer":m>=6&&m<=9?"monsoon":"winter",year:Number(parts.year)+(md>="12-30"?1:0)};
}
const campaigns={christmas:["Christmas escapes","Make memories, not just plans.","Winter getaways and festive breaks."],newyear:["New Year trips","New year. New places.","Start the year with a journey worth remembering."],sankranti:["Kite skies & getaways","Chase the sunshine.","Celebrate Sankranti with heritage and countryside escapes."],holi:["Colours of India","Travel in full colour.","Discover spring journeys and local celebrations."],diwali:["Festival of lights","Light up your next journey.","Explore autumn getaways and cultural trails."]};
function decorateLogo(scope,key){
 scope.querySelectorAll(".brand-mark,.hotel-head .brand,.g-top .g-brand").forEach(mark=>{
 mark.querySelector(".festival-logo")?.remove();
 if(key==="christmas")mark.insertAdjacentHTML("beforeend",'<svg class="festival-logo" viewBox="0 0 48 34" aria-hidden="true"><path d="M4 23Q12 0 35 4L43 17 34 14 26 24Z" fill="#c51f38"/><path d="M4 22Q16 18 29 24L29 30Q15 26 3 29Z" fill="#fff"/><circle cx="43" cy="17" r="5" fill="#fff"/></svg>');
 else if(key==="sankranti")mark.insertAdjacentHTML("beforeend",'<svg class="festival-logo festival-kite" viewBox="0 0 42 52" aria-hidden="true"><path d="M21 1L41 17 21 38 1 17Z" fill="#ffae31" stroke="white" stroke-width="2"/><path d="M21 2V37L2 17Z" fill="#008e94"/><path d="M21 2V38Q33 45 15 51M2 17Q21 7 40 17" fill="none" stroke="#fff" stroke-width="2"/><path d="M14 35H28L21 42Z" fill="#ff6261"/></svg>');
 else if(key==="newyear")mark.insertAdjacentHTML("beforeend",'<span class="festival-logo festival-year" aria-hidden="true">'+calendar().year+'</span>');
 else if(festivals[key])mark.insertAdjacentHTML("beforeend",'<span class="festival-logo festival-emblem">'+motif(festivals[key][5])+'</span>');
 });
}
let lastValue={},baseHero=null;
function hero(scope,key,year){
 const title=scope.querySelector("#heroTitle"),sub=scope.querySelector("#heroSubtitle");
 if(!title||!sub)return;
 const copies={
  christmas:["Christmas away,","together.","Find December getaways, compare trips and plan your Christmas break."],
  newyear:["New Year "+year,"trips.","“Let the first sunrise of the year find you somewhere new.”"],
  sankranti:["Kites above,","roads ahead.","Celebrate Makar Sankranti with a January escape."],
  summer:["Follow the sun,","find the breeze.","Browse summer escapes by month, from the hills to the coast."],
  monsoon:["Chase the clouds,","take it slow.","Discover rainy-season journeys and check the best months to visit."],
  winter:["Cool mornings,","open roads.","Explore winter city breaks, wildlife trips and days by the sea."]
 };
 if(copies[key]){
  const [start,end,line]=copies[key],em=document.createElement("em");
  em.textContent=end;title.replaceChildren(start,document.createElement("br"),em);sub.textContent=line;
 }else if(campaigns[key]){title.textContent=campaigns[key][1];sub.textContent=campaigns[key][2]}
 else if(baseHero){title.innerHTML=baseHero[0];sub.textContent=baseHero[1]}
}
function snowfall(scope,key){
 const target=scope===document?document.body:scope;
 target.querySelector(".festival-snow")?.remove();
 if(key!=="christmas"||location.hash==="#admin"||location.pathname.startsWith("/admin"))return;
 const layer=document.createElement("div");layer.className="festival-snow";layer.setAttribute("aria-hidden","true");
 for(let i=0;i<48;i++){
  const flake=document.createElement("i");
  flake.style.cssText="--x:"+((i*37)%100)+"%;--delay:-"+((i*17)%13)+"s;--speed:"+(8+i%7)+"s;--size:"+(2+i%5)+"px";
  layer.append(flake);
 }
 target.append(layer);
}
function setHeroBase(branding){const title=document.querySelector("#heroTitle"),sub=document.querySelector("#heroSubtitle");if(title&&sub){
 if(!baseHero)baseHero=[title.innerHTML,sub.textContent];
 if(branding?.hero_title)baseHero[0]=title.innerHTML;
 if(branding?.hero_subtitle)baseHero[1]=sub.textContent;
}}

const layouts={
 balanced:["Balanced","Standard section order"],
 packages:["Packages first","Lead with tours and departures","#trips","#trips"],
 activities:["Activities first","Lead with experiences and activities","#travel-services","#travel-services"],
 hotels:["Hotels first","Highlight Hotel Finder when enabled. Pass rules still apply.","section[data-hotel-discovery-link]","/hotels/"],
 planner:["AI Planner first","Bring the planning form forward","#ai-planner","#ai-planner"],
 passes:["Passes first","Lead with itinerary pass options","#itinerary-plans","#itinerary-plans"],
 ads:["Advertising focus","Promote the existing home, package and footer ad positions. Ads still require configuration and applicable consent."]
};
function motif(path){
 return '<svg width="26" height="26" viewBox="0 0 32 32" fill="none" stroke="currentColor" stroke-width="2" stroke-linejoin="round" stroke-linecap="round" aria-hidden="true"><path d="'+path+'"/></svg>';
}
const anchors=new Map();
function move(node,before){
 if(!node||!before||node.parentNode!==before.parentNode||node===before)return;
 const marker=document.createComment("original position");
 node.before(marker);anchors.set(marker,node);before.before(node);
}
function decorate(scope,key,layout,preview=false){
 const home=scope.querySelector("#home");
 if(!home)return;
 home.querySelector(".season-art")?.remove();
 if(preview){decorateLogo(scope,key);hero(scope,key,calendar().year);snowfall(scope,key)}
 if(festivals[key]&&key!=="christmas"){
  const path=festivals[key][5];
  const charms=[[-1,23,18],[0,44,25],[1,15,16]].map(([k,y,r])=>{
   const x=65+k*42;
   return '<path d="M'+x+' 0V'+y+'" stroke="currentColor"/><circle cx="'+x+'" cy="'+y+'" r="2.4" fill="currentColor"/>'+
    '<g transform="translate('+(x-r/2)+' '+(y+4)+') scale('+(r/32)+')"><path d="'+path+'" stroke="currentColor" stroke-width="2" fill="var(--theme-brand)" stroke-linejoin="round"/></g>';
  });
  home.querySelector(".hero-shade")?.insertAdjacentHTML("afterend",'<svg aria-hidden="true" class="season-art" viewBox="0 0 130 84">'+charms.join("")+'</svg>');
 }
 const eyebrow=home.querySelector(".light-eyebrow");
 if(eyebrow){
  if(!eyebrow.dataset.original)eyebrow.dataset.original=eyebrow.innerHTML;
  eyebrow.innerHTML=travel[key]?travel[key][0]+" · "+travel[key][3].split(" · ")[0]:festivals[key]?motif(festivals[key][5])+festivals[key][0]:eyebrow.dataset.original;
 }
 const nav=home.querySelector(".hero-ctas");
 if(!nav)return;
 nav.querySelector("[data-focus-link]")?.remove();
 const [,,section,href]=layouts[layout];
 if(layout==="passes"){
  const source=scope.querySelector('a[href="#itinerary-plans"]');
  if(source&&!source.classList.contains("d-none")){
   const a=document.createElement("a");a.href=href;a.dataset.focusLink="";
   a.innerHTML='<i class="bi bi-ticket-perforated" aria-hidden="true"></i>Itinerary passes';
   nav.prepend(a);
  }
 }
 const link=href&&nav.querySelector('a[href="'+href+'"]');
 if(!preview){
  if(link&&link!==nav.firstElementChild&&!link.dataset.focusLink)move(link,nav.firstElementChild);

  if(section)move(scope.querySelector(section),scope.querySelector(".trust-strip"));
  if(layout==="ads"){
   move(scope.querySelector('[data-ad-slot="home"]'),scope.querySelector(".trust-strip"));
   move(scope.querySelector('[data-ad-slot="packages"]'),scope.querySelector("#ai-planner"));
  }
 }else if(link)nav.prepend(link);
}
let activeLayout;
function arrange(key,layout){
 if(activeLayout===layout&&document.querySelector("#home")?.dataset.season===key)return;
 for(const [marker,node] of anchors)marker.replaceWith(node);
 anchors.clear();
 activeLayout=layout;
 const home=document.querySelector("#home");
 if(home)home.dataset.season=key;
 decorate(document,key,layout);
}
const hex=c=>/^#[0-9a-f]{6}$/i.test(c);
function ink(color){
 const rgb=color.slice(1).match(/../g).map(x=>parseInt(x,16)/255).map(x=>x<=.04045?x/12.92:((x+.055)/1.055)**2.4);
 return .2126*rgb[0]+.7152*rgb[1]+.0722*rgb[2]>.179?"#000000":"#ffffff";
}
function apply(value,root=document.documentElement){
 const v=value||{};
 const c=calendar(new Date(),Array.isArray(v.windows)?v.windows:[]),auto=v.mode!=="manual";
 const key=auto?(c.festival==="signature"?c.season:c.festival):Object.hasOwn(palettes,v.preset)?v.preset:"signature";
 const [,name,accent]=palettes[key];
 const primary=!auto&&hex(v.primary)?v.primary:name,secondary=!auto&&hex(v.accent)?v.accent:accent;
 const layout=Object.hasOwn(layouts,v.layout)?v.layout:"balanced";
 root.dataset.appearance=key;
 root.dataset.focus=layout;
 root.toggleAttribute("data-festival",!!festivals[key]);
 root.style.setProperty("--festival-light",festivals[key]?.[4]||"#ffc272");
 if(root===document.documentElement){
  lastValue=v;arrange(key,layout);decorateLogo(document,key);hero(document,key,c.year);
  snowfall(document,key);window.RISeasons?.refresh();
 }
 for(const [k,c] of Object.entries({brand:primary,accent:secondary,onbrand:ink(primary),onaccent:ink(secondary)}))root.style.setProperty("--theme-"+k,c);
}
let updatePreview;
function studio(api,branding){
 const host=document.getElementById("appearanceStudio");
 if(!host||!branding)return;
 if(updatePreview){updatePreview(branding);return}
 host.innerHTML='<div class="theme-heading"><div><div class="eyebrow">WEBSITE ONLY</div><h3>Theme &amp; Appearance</h3><p>Preview the home screen before publishing. Your app colours and catalogue stay unchanged.</p></div><button id="themeReload" type="button">Reload saved theme</button></div>'+
 '<fieldset><legend class="visually-hidden">Website theme</legend><div class="theme-options">'+
 Object.entries(palettes).slice(0,4).map(([key,[name,main,accent,description]])=>'<button type="button" data-preset="'+key+'" aria-pressed="false"><span class="swatch" style="background:linear-gradient(115deg,'+main+' 62%,'+accent+' 62%)"></span><b>'+name+'</b><small>'+description+'</small></button>').join("")+
 '</div></fieldset><fieldset class="festive"><legend>Travel seasons</legend><p>Choose a seasonal headline and open the matching collection first. Visitors can switch seasons or pick a month.</p><div class="theme-options">'+
 Object.entries(travel).map(([key,[name,main,accent,description]])=>'<button type="button" data-preset="'+key+'" aria-pressed="false"><span class="swatch" style="background:linear-gradient(120deg,'+main+','+accent+')"></span><b>'+name+'</b><small>'+description+'</small></button>').join("")+
 '</div></fieldset><fieldset class="festive"><legend>Festival collections</legend><p>Choose a look for any month. Automatic mode uses India-time campaign windows; manual mode stays on the selected theme.</p><div class="theme-options">'+
 Object.entries(festivals).map(([key,[name,main,accent,description,glow,path]])=>'<button type="button" data-preset="'+key+'" aria-pressed="false"><span class="festival-art" style="color:'+glow+';background:linear-gradient(120deg,'+main+','+accent+')">'+motif(path)+'<strong>'+description.split(" · ")[0]+'</strong></span><b>'+name+'</b><small>'+description.split(" · ")[1]+'</small></button>').join("")+
 '</div></fieldset><div class="campaign-control"><label for="themeMode">Festival scheduling</label><select id="themeMode"><option value="auto">Automatic calendar</option><option value="manual">Manual override</option></select><label for="themeSeasonal">Seasonal discovery</label><select id="themeSeasonal"><option value="true">Show seasonal suggestions</option><option value="false">Hide seasonal discovery</option></select><label for="themeWindows">Custom festival windows (JSON, ISO dates)</label><textarea id="themeWindows" rows="2"></textarea><label for="themeFocus">Homepage focus</label><select id="themeFocus">'+Object.entries(layouts).map(([key,[title]])=>'<option value="'+key+'">'+title+'</option>').join("")+'</select><p id="themeLayoutHint"></p></div><div class="theme-actions"><label>Primary <input id="themePrimary" type="color"></label><label>Accent <input id="themeAccent" type="color"></label><label>Preview width <select id="themeWidth"><option value="390">Mobile · 390</option><option value="768">Tablet · 768</option><option value="1440">Desktop · 1440</option></select></label></div><div class="theme-frame"><iframe title="Homepage layout preview" tabindex="-1" sandbox="" loading="lazy"></iframe></div><div class="theme-actions"><button type="button" class="btn btn-brand" id="themePublish" disabled>Publish theme</button><button type="button" id="themeRestore" disabled>Restore previous theme</button></div><p id="themeFeedback" role="status"></p>';
 const get=id=>host.querySelector("#"+id),feedback=get("themeFeedback"),frame=host.querySelector("iframe");
 let draft,saved,busy=false;
 function preview(previewKey){
 const miniature=document.createElement("div");
 for(const selector of [".site-nav","#home"]){
  const node=document.querySelector(selector)?.cloneNode(true);
  if(!node)continue;
  node.querySelectorAll("script,iframe,object,embed,video").forEach(n=>n.remove());
  node.querySelectorAll("input").forEach(n=>n.removeAttribute("value"));
  node.querySelector("#hotelLinkPending")?.remove();
  const sections=branding.homepage_sections;
  for(const [href,field,section] of [["#trips","website_packages_enabled","packages"],["#travel-services","website_activities_enabled","activities"],["#ai-planner","website_ai_search_enabled","ai_search"],["#itinerary-plans","","itinerary_plans"]]){
   if(branding[field]===false||(Array.isArray(sections)&&sections.length&&!sections.includes(section)&&!(section==="ai_search"&&sections.includes("ai-planner"))))node.querySelectorAll('a[href="'+href+'"]').forEach(n=>n.classList.add("d-none"));
  }
  node.querySelectorAll("[data-hotel-discovery-link]").forEach(n=>n.classList.toggle("d-none",branding.website_hotel_discovery_enabled!==true));
  const title=node.querySelector("#heroTitle"),sub=node.querySelector("#heroSubtitle");
  if(title&&branding.hero_title)title.textContent=branding.hero_title;
  if(sub&&branding.hero_subtitle)sub.textContent=branding.hero_subtitle;
  const photo=node.querySelector(".hero-photo");
  if(photo&&/^https:\/\//i.test(branding.hero_banner_url))photo.style.backgroundImage="url("+JSON.stringify(branding.hero_banner_url)+")";
  miniature.append(node);
 }
 const nav=miniature.querySelector(".hero-ctas");
 if(nav){
  const targets=["#trips","#travel-services","/hotels/","#ai-planner"];
  nav.querySelector("[data-focus-link]")?.remove();
  for(const href of targets){
   const link=nav.querySelector('a[href="'+href+'"]');
   if(link)nav.append(link);
  }
 }
 decorate(miniature,previewKey,draft.layout,true);
 miniature.querySelectorAll("a").forEach(n=>n.removeAttribute("href"));
 return miniature.innerHTML;
 }
 // A scriptless preview with no credentials, forms, analytics or API calls.
 const styles=Array.from(document.head.querySelectorAll('link[rel="stylesheet"],style')).map(n=>n.outerHTML).join("");
 function fit(){
  const w=Number(get("themeWidth").value),ratio=Math.min(1,frame.parentElement.clientWidth/w);
  frame.style.width=w+"px";frame.style.height="790px";frame.style.transform="scale("+ratio+")";
  frame.parentElement.style.height=Math.ceil(790*ratio)+"px";
 }
 function paint(){
  host.querySelectorAll("[data-preset]").forEach(b=>b.setAttribute("aria-pressed",String(b.dataset.preset===draft.preset)));
  get("themePrimary").value=draft.primary;get("themeAccent").value=draft.accent;
  const sample=document.createElement("html");apply(draft,sample);
  draft.layout=sample.dataset.focus;
  get("themeFocus").value=draft.layout;get("themeMode").value=draft.mode||"auto";get("themeSeasonal").value=String(draft.seasonal!==false);get("themeWindows").value=JSON.stringify(draft.windows||[]);
  get("themeLayoutHint").textContent=layouts[draft.layout][1]+
   (draft.layout==="hotels"&&branding.website_hotel_discovery_enabled!==true?" Hotel discovery is currently off.":"")+
   (draft.layout==="ads"&&!branding.google_ads_enabled?" Advertising is currently off.":"");
  frame.srcdoc='<!doctype html><html data-appearance="'+sample.dataset.appearance+'" data-focus="'+draft.layout+'" '+(festivals[sample.dataset.appearance]?"data-festival":"")+' style="'+sample.style.cssText+'"><head><base href="'+location.origin+'/">'+styles+'</head><body inert>'+preview(sample.dataset.appearance)+'</body></html>';
  fit();
 }
 function choose(preset){
  const [,primary,accent]=palettes[preset];draft={...draft,preset,primary,accent,mode:"manual",layout:get("themeFocus").value};paint();
 }
 async function sync(action){
  if(busy)return;
  busy=true;
  host.querySelectorAll("button,input,select").forEach(el=>el.disabled=true);
  feedback.textContent=action?"Saving website appearance…":"Reading the published theme…";
  try{
   const data=await api("/admin/branding/appearance",action?{method:"PUT",body:JSON.stringify({action,version:saved.version,...draft})}:{cache:"no-store"});
   if(!data.current||!Object.hasOwn(palettes,data.current.preset)||!Number.isInteger(data.version))throw Error("Invalid theme response.");
   saved=data;draft={...saved.current};paint();apply(draft);
   feedback.textContent=palettes[draft.preset][0]+" · "+layouts[draft.layout][0]+" is published. Version "+saved.version+".";
  }catch(err){
   saved=null;
   feedback.textContent=err.status===404?"Theme publishing requires the updated backend. Preview is available.":err.status===403?"Publishing requires system settings permission.":(err.message||"Cannot read website appearance.")+" Reload before saving.";
  }finally{
   busy=false;host.querySelectorAll("button,input,select").forEach(el=>el.disabled=false);
   get("themePublish").disabled=!saved;get("themeRestore").disabled=!saved?.previous;
  }
 }
 host.querySelectorAll("[data-preset]").forEach(b=>b.onclick=()=>choose(b.dataset.preset));
 updatePreview=next=>{branding=next;paint()};
 get("themeMode").onchange=e=>{draft.mode=e.target.value;paint()};
 get("themeSeasonal").onchange=e=>{draft.seasonal=e.target.value==="true";paint()};
 get("themeWindows").onchange=e=>{try{const w=JSON.parse(e.target.value);if(!Array.isArray(w))throw Error();draft.windows=w;paint();feedback.textContent="Calendar windows updated in preview."}catch{feedback.textContent="Enter a valid JSON array of festival windows."}};
 get("themeFocus").onchange=e=>{draft.layout=e.target.value;paint()};
 get("themeWidth").onchange=fit;
 for(const [id,key] of [["themePrimary","primary"],["themeAccent","accent"]])get(id).onchange=e=>{draft[key]=e.target.value;paint()};
 get("themePublish").onclick=()=>sync("publish");
 get("themeRestore").onclick=()=>sync("restore");
 get("themeReload").onclick=()=>sync();
 if(window.ResizeObserver)new ResizeObserver(fit).observe(frame.parentElement);
 choose(document.documentElement.dataset.appearance||"signature");
 sync();
}
window.RIAppearance={apply,studio,calendar,setHeroBase};
setHeroBase();apply();
let todayIST="";
function rollover(){
 const next=indiaDate.format(new Date());
 if(todayIST&&todayIST!==next)apply(lastValue);
 todayIST=next;
}
const indiaDate=new Intl.DateTimeFormat("en-CA",{timeZone:"Asia/Kolkata"});
rollover();setInterval(rollover,60000);
document.addEventListener("visibilitychange",()=>{if(!document.hidden)rollover()});
if(document.querySelector("#journeyPage")){
 new MutationObserver(()=>decorateLogo(document.querySelector("#journeyPage"),document.documentElement.dataset.appearance))
 .observe(document.querySelector("#journeyPage"),{childList:true});
}
async function refresh(){
 const api=window.ROAMINGIQ_CONFIG?.apiBase;
 if(!api)return;
 try{
  const res=await fetch(api.replace(/\/$/,"")+"/admin/branding/public",{cache:"no-store",credentials:"omit",signal:AbortSignal.timeout(12000)});
  if(res.ok)apply((await res.json()).branding?.website_appearance);
 }catch{/* Preserve the current page if branding is offline. */}
}
if(location.pathname!=="/"||location.hash==="#admin")refresh();
document.addEventListener("visibilitychange",()=>{if(!document.hidden)refresh()});
})();
