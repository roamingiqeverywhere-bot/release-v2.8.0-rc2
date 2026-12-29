(function(){
"use strict";
const seasons={
 summer:{months:[3,4,5],title:"Summer escapes",range:"Mar – May",icon:"sun",categories:["hills","nature","beach"]},
 monsoon:{months:[6,7,8,9],title:"Monsoon getaways",range:"Jun – Sep",icon:"cloud-rain",categories:["nature","hills","heritage"]},
 winter:{months:[10,11,12,1,2],title:"Winter journeys",range:"Oct – Feb",icon:"snow",categories:["beach","wildlife","heritage","culture"]}
};
const months="Jan Feb Mar Apr May Jun Jul Aug Sep Oct Nov Dec".split(" ");
function travelMonths(value){
 const phrase=String(value||"").split("(")[0].trim().toLowerCase();
 if(/^(year.round|all year|throughout the year)$/.test(phrase))return months.map((_,i)=>i+1);
 if(/\b(avoid|except|closed|not)\b/.test(phrase))return [];
 const found=new Set();let previous,end;
 for(const pair of phrase.matchAll(/\b(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)\b/g)){
  const n=months.findIndex(x=>x.toLowerCase()===pair[0].slice(0,3))+1;
  if(previous&&/^\s*(?:to|through|[-–—])\s*$/.test(phrase.slice(end,pair.index))){
   for(let i=previous;i!==n;i=i%12+1)found.add(i);
  }
  found.add(n);previous=n;end=pair.index+pair[0].length;
 }
 return [...found];
}
function picks(rows,season,month,event){
 const {months:windowMonths,categories}=seasons[season];
 const names=new Set();
 const ranked=rows.flatMap(d=>{
  if(!d.id||!d.name||d.is_published===false||d.status&&d.status!=="PUBLISHED")return [];
  const allMonths=travelMonths(d.best_seasons||d.best_season);
  const valid=allMonths.filter(n=>windowMonths.includes(n));
  if(month?!valid.includes(month):valid.length<2)return [];
  const preferred=event==="sankranti"?["heritage","culture","temple","nature"]:event==="newyear"?["hills","beach","nature"]:categories;
  const rank=preferred.indexOf(String(d.category||"").toLowerCase());
  return [{d,valid:windowMonths.filter(n=>valid.includes(n)),score:(month?12-allMonths.length:valid.length*10)+(rank<0?0:(6-rank)*(event?4:1))}];
 }).sort((a,b)=>b.score-a.score||a.d.name.localeCompare(b.d.name)).filter(({d})=>{
  const k=[d.name.replace(/\s*\(expanded\)$/i,""),d.state,d.country].join("|").trim().toLowerCase();
  if(names.has(k))return false;
  names.add(k);return true;
 });
 // Show a mix of regions and experiences before repeating a category.
 const first=[],others=[],areas=new Set(),types=new Set();
 for(const x of ranked){
  if(first.length<4&&(!areas.has(x.d.state)||!types.has(x.d.category))){
   first.push(x);areas.add(x.d.state);types.add(x.d.category);
  }else others.push(x);
 }
 return first.concat(others);
}
if(typeof document==="undefined"){module.exports={picks,travelMonths};return}
const box=document.querySelector("#seasonalTrips");
if(!box)return;
const current=()=>Number(new Intl.DateTimeFormat("en-US",{month:"numeric",timeZone:"Asia/Kolkata"}).format(new Date()));
let selected,month,limit=4,records=[],retry;
const el=(tag,cls,text)=>{const n=document.createElement(tag);n.className=cls;if(text)n.textContent=text;return n};
function card({d,valid}){
 const article=el("article","weather-card"),link=el("a","weather-link");
 link.href="/?guide="+encodeURIComponent(d.id);
 const image=el("div","weather-image"),credit=String(d.license_attribution||"");
 image.append(el("span","","Photo unavailable"));
 const url=d.cover_image_url||d.image_url;
 if(/^https:\/\//i.test(url)&&credit&&!/placeholder|picsum|ai-illustrations/i.test(url)){
  const img=el("img","");img.alt="";img.loading="lazy";img.decoding="async";img.onerror=()=>img.remove();img.src=url;image.append(img);
  const details=el("details","weather-credit");
  details.append(el("summary","","Photo credit"));
  for(const part of credit.split(/(https?:\/\/[^\s;]+)/g)){
   if(/^https?:/.test(part)){
    const a=el("a","",part.includes("creativecommons.org")?"Licence":"Source");
    a.href=part;a.target="_blank";a.rel="noopener noreferrer";details.append(a);
   }else details.append(document.createTextNode(part));
  }
  article.append(details);
 }
 const body=el("div","weather-body");
 body.append(el("small","",[d.category,d.state].filter(Boolean).join(" · ")),el("h3","",d.name),
  el("div","weather-when",valid.map(n=>months[n-1]).join(" · ")),el("span","weather-action","Open guide →"));
 link.append(image,body);article.prepend(link);
 const planner=document.querySelector("#ai-planner");
 if(planner&&!planner.classList.contains("d-none")){
  const plan=el("a","season-plan","Plan with AI · Pass");
  plan.href="/?destination="+encodeURIComponent(d.name)+"#ai-planner";
  plan.setAttribute("aria-label","Plan "+d.name+" with AI, pass required");
  link.after(plan);
 }
 return article;
}
function render(){
 const preset=document.documentElement.dataset.appearance;
 const auto=Object.keys(seasons).find(k=>seasons[k].months.includes(current()));
 const key=selected||(preset==="christmas"?"winter":Object.hasOwn(seasons,preset)?preset:auto);
 const config=seasons[key],festive=preset==="christmas"&&key==="winter";
 const january=["newyear","sankranti"].includes(preset)&&key==="winter";
 const chosen=month??(festive?12:january?1:0);
 box.dataset.travel=key;
 box.querySelector("h2").textContent=festive&&chosen===12?"Where to go in December":january&&chosen===1?(preset==="sankranti"?"Sankranti trip ideas":"Start the year somewhere new"):config.title;
 box.querySelectorAll("[data-weather]").forEach(btn=>btn.setAttribute("aria-pressed",String(btn.dataset.weather===key)));
 const select=box.querySelector("select");
 select.replaceChildren(new Option(config.range,"0"),...config.months.map(n=>new Option(months[n-1],n)));
 select.value=String(chosen);
 const results=picks(records,key,chosen,january&&chosen===1?preset:null);
 const grid=box.querySelector(".weather-grid"),more=box.querySelector(".weather-more");
 grid.replaceChildren(...results.slice(0,limit).map(card));
 more.hidden=results.length<=limit;
 box.querySelector(".weather-status").textContent=!records.length?"Travel guides are unavailable.":!results.length?"No published guides match these months. Try another season.":"Recommended months from published guides."+(key==="monsoon"?" Check weather and local access before you travel.":"");
 box.querySelector(".weather-retry").hidden=!!records.length;
}
box.querySelectorAll("[data-weather]").forEach(b=>b.onclick=()=>{selected=b.dataset.weather;month=0;limit=4;render()});
box.querySelector("select").onchange=e=>{month=Number(e.target.value);limit=4;render()};
box.querySelector(".weather-more").onclick=()=>{
 const first=limit;limit+=4;render();box.querySelectorAll(".weather-link")[first]?.focus();
};
box.querySelector(".weather-retry").onclick=async e=>{
 const b=e.currentTarget;b.disabled=true;box.querySelector(".weather-status").textContent="Loading travel guides…";
 try{await retry()}finally{b.disabled=false;render()}
};
let lastPreset;
window.RISeasons={load(rows,again){records=rows;retry=again;render()},refresh(){
 const preset=document.documentElement.dataset.appearance;
 if(lastPreset!==preset){selected=undefined;month=undefined;limit=4;lastPreset=preset}
 if(retry)render()
}};
})();
