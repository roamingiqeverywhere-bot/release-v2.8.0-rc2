(() => {
"use strict";
const palettes={
 signature:["Signature Orange","#bd4207","#09645b","Warm white · bold photography"],
 luxury:["Luxury Explorer","#132a49","#9a6816","Ivory · editorial serif"],
 nature:["Nature Escape","#185440","#995029","Soft cream · forest and clay"],
 minimal:["Modern Minimal","#08645f","#cf4705","White · geometric type"]
};
const hex=c=>/^#[0-9a-f]{6}$/i.test(c);
function ink(color){
 const rgb=color.slice(1).match(/../g).map(x=>parseInt(x,16)/255).map(x=>x<=.04045?x/12.92:((x+.055)/1.055)**2.4);
 return .2126*rgb[0]+.7152*rgb[1]+.0722*rgb[2]>.179?"#000000":"#ffffff";
}
function apply(value,root=document.documentElement){
 const v=value||{};
 const key=Object.hasOwn(palettes,v.preset)?v.preset:"signature";
 const [,name,accent]=palettes[key];
 const primary=hex(v.primary)?v.primary:name,secondary=hex(v.accent)?v.accent:accent;
 root.dataset.appearance=key;
 for(const [k,c] of Object.entries({brand:primary,accent:secondary,onbrand:ink(primary),onaccent:ink(secondary)}))root.style.setProperty("--theme-"+k,c);
}
let adminInit=false;
function studio(api){
 const host=document.getElementById("appearanceStudio");
 if(!host||adminInit)return;
 adminInit=true;
 host.innerHTML='<div class="theme-heading"><div><div class="eyebrow">WEBSITE ONLY</div><h3>Theme &amp; Appearance</h3><p>Preview the home screen before publishing. Your app colours and catalogue stay unchanged.</p></div><button id="themeReload" type="button">Reload saved theme</button></div>'+
 '<fieldset><legend class="visually-hidden">Website theme</legend><div class="theme-options">'+
 Object.entries(palettes).map(([key,[name,main,accent,description]])=>'<button type="button" data-preset="'+key+'" aria-pressed="false"><span class="swatch" style="background:linear-gradient(115deg,'+main+' 62%,'+accent+' 62%)"></span><b>'+name+'</b><small>'+description+'</small></button>').join("")+
 '</div></fieldset><div class="theme-actions"><label>Primary <input id="themePrimary" type="color"></label><label>Accent <input id="themeAccent" type="color"></label><label>Preview width <select id="themeWidth"><option value="390">Mobile · 390</option><option value="768">Tablet · 768</option><option value="1440">Desktop · 1440</option></select></label></div><div class="theme-frame"><iframe title="Homepage layout preview" tabindex="-1" sandbox="" loading="lazy"></iframe></div><div class="theme-actions"><button type="button" class="btn btn-brand" id="themePublish" disabled>Publish theme</button><button type="button" id="themeRestore" disabled>Restore previous theme</button></div><p id="themeFeedback" role="status"></p>';
 const get=id=>host.querySelector("#"+id),feedback=get("themeFeedback"),frame=host.querySelector("iframe");
 let draft,saved,busy=false;
 const miniature=document.createElement("div");
 for(const selector of [".site-nav","#home"]){
  const node=document.querySelector(selector)?.cloneNode(true);
  if(!node)continue;
  node.querySelectorAll("script,iframe,object,embed,video").forEach(n=>n.remove());
  node.querySelectorAll("input").forEach(n=>n.removeAttribute("value"));
  node.querySelectorAll("a").forEach(n=>n.removeAttribute("href"));
  miniature.append(node);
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
  frame.srcdoc='<!doctype html><html data-appearance="'+sample.dataset.appearance+'" style="'+sample.style.cssText+'"><head><base href="'+location.origin+'/">'+styles+'</head><body inert>'+miniature.innerHTML+'</body></html>';
  fit();
 }
 function choose(preset){
  const [,primary,accent]=palettes[preset];draft={preset,primary,accent};paint();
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
   feedback.textContent=palettes[draft.preset][0]+" is published. Version "+saved.version+".";
  }catch(err){
   saved=null;
   feedback.textContent=err.status===404?"Theme publishing requires the updated backend. Preview is available.":err.status===403?"Publishing requires system settings permission.":(err.message||"Cannot read website appearance.")+" Reload before saving.";
  }finally{
   busy=false;host.querySelectorAll("button,input,select").forEach(el=>el.disabled=false);
   get("themePublish").disabled=!saved;get("themeRestore").disabled=!saved?.previous;
  }
 }
 host.querySelectorAll("[data-preset]").forEach(b=>b.onclick=()=>choose(b.dataset.preset));
 get("themeWidth").onchange=fit;
 for(const [id,key] of [["themePrimary","primary"],["themeAccent","accent"]])get(id).onchange=e=>{draft[key]=e.target.value;paint()};
 get("themePublish").onclick=()=>sync("publish");
 get("themeRestore").onclick=()=>sync("restore");
 get("themeReload").onclick=()=>sync();
 if(window.ResizeObserver)new ResizeObserver(fit).observe(frame.parentElement);
 choose(document.documentElement.dataset.appearance||"signature");
 sync();
}
window.RIAppearance={apply,studio};
apply();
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
