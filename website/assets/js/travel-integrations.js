(function(){
"use strict";
const $=s=>document.querySelector(s);\nconst esc=s=>String(s??"").replace(/[&<>]/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;"}[c]));
const providers=[
 {id:"osm",name:"OpenStreetMap",kind:"Maps & geocoding",state:"ready",note:"Live public map tiles and place lookup for preview."},
 {id:"osrm",name:"OSRM",kind:"Road routing",state:"ready",note:"Live road route and distance estimates through the public demo endpoint; not production SLA."},
 {id:"opentripmap",name:"OpenTripMap",kind:"Tourist attractions",state:"key",note:"Adapter slot prepared. Requires an authorised API key and server-side proxy; no key is present in this preview."},
 {id:"operators",name:"RoamingIQ operator catalogue",kind:"Operators & packages",state:"demo",note:"Preview-only sample operators. Production operator records are deliberately isolated."},
 {id:"bus",name:"Bus inventory partner",kind:"Schedules, seats & fares",state:"partner",note:"Requires approved aggregator/operator credentials and sandbox access."},
 {id:"irctc",name:"IRCTC / authorised rail partner",kind:"Train availability & ticketing",state:"partner",note:"Requires an authorised agent/B2B partner integration. No ticketing is enabled."},
 {id:"hotels",name:"Hotel & hostel supplier",kind:"Rooms, rates & reservations",state:"partner",note:"Requires affiliate/supplier approval, credentials and sandbox access."},
 {id:"packages",name:"RoamingIQ package booking",kind:"Group trips & operator bookings",state:"demo",note:"Preview catalogue only; no production booking or payment request is sent."}
];
function addPanel(){
 const shell=$(".marketplace-shell");if(!shell||$("#ri-integration-hub"))return;
 const section=document.createElement("section");section.id="ri-integration-hub";section.className="ri-integration-hub";
 section.innerHTML=`
 <div class="ri-hub-heading"><div><span class="market-results-kicker">CONNECTED TRAVEL SERVICES</span><h3>Explore, route & plan</h3><p>Live public map and routing services, with supplier connections clearly identified.</p></div><span class="ri-preview-chip">DEVELOPMENT SANDBOX</span></div>
 <div class="ri-map-layout"><div class="ri-map-box"><div id="riTravelMap" role="img" aria-label="OpenStreetMap travel map"></div><div class="ri-map-attribution">© OpenStreetMap contributors</div></div>
 <div class="ri-route-panel"><h4><i class="bi bi-signpost-split"></i> Road route planner</h4><label for="riRouteFrom">Starting point</label><input id="riRouteFrom" value="Pune, Maharashtra" autocomplete="off"><label for="riRouteTo">Destination</label><input id="riRouteTo" placeholder="e.g. Goa, India" autocomplete="off"><button id="riRouteButton" class="btn btn-brand w-100"><i class="bi bi-map me-2"></i>Calculate route</button><div id="riRouteResult" class="ri-route-result" aria-live="polite">Enter two places to calculate a road route using OSM + OSRM.</div><p class="ri-small-note">Approximate driving route only. Traffic, tolls and road closures are not included.</p></div></div>
 <div class="ri-provider-heading"><div><span class="market-results-kicker">INTEGRATION REGISTER</span><h3>Travel API connections</h3><p>What is connected in this preview and what still needs supplier access.</p></div><button type="button" id="riRefreshProviders" class="btn btn-outline-secondary btn-sm"><i class="bi bi-arrow-clockwise me-1"></i>Refresh status</button></div>
 <div id="riProviderGrid" class="ri-provider-grid"></div>
 <div class="ri-operator-preview"><div><span class="market-results-kicker">OPERATOR & PACKAGE DATABASE</span><h3>Local demo catalogue</h3><p>Example records to demonstrate the operator marketplace. These are not production operators.</p></div><div id="riOperatorRows"></div></div>
 <div class="ri-connection-foot"><i class="bi bi-shield-lock"></i><span><strong>Preview isolation is active.</strong> This page does not call RoamingIQ production APIs, read production operator records, create bookings, process payments or issue tickets. Supplier APIs requiring credentials remain inactive until securely configured server-side.</span></div>`;
 shell.appendChild(section);
}
function renderProviders(){
 const grid=$("#riProviderGrid");if(!grid)return;
 const status={ready:["Connected in preview","success"],demo:["Demo data only","demo"],key:["API key required","pending"],partner:["Partner access required","pending"]};
 grid.innerHTML=providers.map(p=>{const s=status[p.state];return '<article class="ri-provider-card"><div class="ri-provider-top"><span class="ri-provider-icon"><i class="bi '+({osm:"bi-map",osrm:"bi-signpost-split",opentripmap:"bi-binoculars",operators:"bi-people",bus:"bi-bus-front",irctc:"bi-train-front",hotels:"bi-building",packages:"bi-suitcase-lg"}[p.id])+'"></i></span><span class="ri-provider-status '+s[1]+'">'+s[0]+'</span></div><h4>'+p.name+'</h4><span class="ri-provider-kind">'+p.kind+'</span><p>'+p.note+'</p></article>'}).join("");
 const rows=[["Sahyadri Trails","Tour operator","Goa · Konkan","Demo approved"],["Hampi Local Experiences","Experience operator","Hampi","Demo review"],["Coastline Stays","Stay partner","Goa · Gokarna","Demo approved"]];
 $("#riOperatorRows").innerHTML='<div class="table-responsive"><table class="table align-middle mb-0"><thead><tr><th>Operator</th><th>Type</th><th>Coverage</th><th>Status</th></tr></thead><tbody>'+rows.map(r=>'<tr>'+r.map((v,i)=>'<td>'+(i===3?'<span class="ri-demo-state">'+v+'</span>':v)+'</td>').join("")+'</tr>').join("")+'</tbody></table></div>';
}
let map,leafletReady=false;
function loadLeaflet(){
 if(window.L){initMap();return}
 if(document.querySelector('script[data-ri-leaflet]'))return;
 const css=document.createElement("link");css.rel="stylesheet";css.href="https://unpkg.com/leaflet@1.9.4/dist/leaflet.css";document.head.appendChild(css);
 const s=document.createElement("script");s.src="https://unpkg.com/leaflet@1.9.4/dist/leaflet.js";s.dataset.riLeaflet="1";s.onload=initMap;s.onerror=()=>{$("#riTravelMap").innerHTML='<div class="ri-map-fallback">Map library could not load. Try refreshing the preview.</div>'};document.head.appendChild(s);
}
function initMap(){if(leafletReady||!window.L||!$("#riTravelMap"))return;leafletReady=true;map=L.map("riTravelMap").setView([18.5204,73.8567],6);L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png",{maxZoom:18,attribution:'© <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'}).addTo(map);L.marker([18.5204,73.8567]).addTo(map).bindPopup("Pune · Route starting area");}
async function geocode(place){const u="https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q="+encodeURIComponent(place);const r=await fetch(u,{headers:{Accept:"application/json"}});if(!r.ok)throw Error("Place lookup unavailable ("+r.status+")");const d=await r.json();if(!d.length)throw Error('Could not find "'+place+'". Try a city or well-known place.');return {lat:Number(d[0].lat),lon:Number(d[0].lon),name:d[0].display_name};}
async function route(){
 const btn=$("#riRouteButton"),out=$("#riRouteResult"),from=$("#riRouteFrom").value.trim(),to=$("#riRouteTo").value.trim();if(!from||!to){out.textContent="Enter both starting point and destination.";return}
 btn.disabled=true;btn.innerHTML='<span class="spinner-border spinner-border-sm me-2"></span>Finding route…';out.textContent="Looking up both places…";
 try{const a=await geocode(from);await new Promise(resolve=>setTimeout(resolve,1100));const b=await geocode(to);const url='https://router.project-osrm.org/route/v1/driving/'+a.lon+','+a.lat+';'+b.lon+','+b.lat+'?overview=full&geometries=geojson&steps=false';const r=await fetch(url);if(!r.ok)throw Error("Routing service unavailable ("+r.status+")");const d=await r.json();if(d.code!=="Ok"||!d.routes?.length)throw Error("No driving route found for these places.");const x=d.routes[0],km=x.distance/1000,mins=Math.round(x.duration/60);out.innerHTML='<strong>'+km.toFixed(1)+' km</strong><span>Estimated driving time: '+(mins>=60?Math.floor(mins/60)+' hr '+mins%60+' min':mins+' min')+'</span><small>From '+esc(a.name.split(",").slice(0,2).join(","))+' to '+esc(b.name.split(",").slice(0,2).join(","))+'</small><span class="ri-live-label"><i class="bi bi-check-circle-fill"></i> Route calculated via OSRM</span>';if(map){map.eachLayer(l=>{if(l instanceof L.Polyline||l instanceof L.Marker)map.removeLayer(l)});const coords=x.geometry.coordinates.map(c=>[c[1],c[0]]);const line=L.polyline(coords,{color:"#e98224",weight:5}).addTo(map);L.marker([a.lat,a.lon]).addTo(map).bindPopup("Start: "+from);L.marker([b.lat,b.lon]).addTo(map).bindPopup("Destination: "+to);map.fitBounds(line.getBounds(),{padding:[25,25]})}
 }catch(e){out.textContent=e.message+" Public preview services can be rate-limited; try again later."}
 finally{btn.disabled=false;btn.innerHTML='<i class="bi bi-map me-2"></i>Calculate route'}
}
document.addEventListener("DOMContentLoaded",()=>{addPanel();renderProviders();loadLeaflet();$("#riRouteButton")?.addEventListener("click",route);$("#riRefreshProviders")?.addEventListener("click",renderProviders)});
})();