(function(){
"use strict";
const $=s=>document.querySelector(s);
const esc=s=>String(s??"").replace(/[&<>]/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;"}[c]));
const providers=[
 {id:"osm",name:"OpenStreetMap + Nominatim",kind:"Maps, geocoding & place search",state:"demo",access:"No API key for standard preview use",note:"Public map and place-search endpoints. Apply fair-use limits or host a paid/commercial tile and geocoding service before production scale."},
 {id:"osrm",name:"OSRM routing",kind:"Road distance & route estimates",state:"demo",access:"No API key for public demo endpoint",note:"Public demo routing only. Production needs a reliable hosted routing provider and usage/SLA review."},
 {id:"opentripmap",name:"OpenTripMap",kind:"Attractions & destination discovery",state:"key",access:"Secret: OPENTRIPMAP_API_KEY",note:"Demo attraction catalogue works now. Add the key server-side to enable live attraction discovery."},
 {id:"bus",name:"Bus inventory & seat maps",kind:"Schedules, boarding points, seats & fares",state:"partner",access:"Supplier credentials: BUS_PROVIDER_API_KEY + BUS_PROVIDER_API_SECRET",note:"Demo layouts include seater, semi-sleeper and upper/lower sleeper maps. Live inventory needs an approved bus aggregator/operator contract and sandbox credentials."},
 {id:"rail",name:"Rail reservation partner",kind:"Train schedules, availability & ticketing",state:"partner",access:"Authorised rail partner credentials; not a public API key",note:"Demo trains/classes/berth preferences only. Live availability and ticket issuance require authorised IRCTC/rail B2B access."},
 {id:"flight",name:"Flight search & airline inventory",kind:"Schedules, fares, baggage & seat maps",state:"key",access:"Secrets: AMADEUS_CLIENT_ID + AMADEUS_CLIENT_SECRET",note:"Demo flight search and cabin/seat UI works locally. Add approved GDS/NDC credentials server-side for live fares and seat maps."},
 {id:"hotels",name:"Hotel room inventory",kind:"Rooms, occupancy, rates & reservations",state:"partner",access:"Supplier credentials: HOTEL_PROVIDER_API_KEY + HOTEL_PROVIDER_API_SECRET",note:"Demo room types, occupancy and guest forms work locally. Live room availability, cancellation rules and rates need supplier/affiliate approval."},
 {id:"hostels",name:"Hostel & dorm inventory",kind:"Beds, dorm types & property rates",state:"partner",access:"Supplier credentials: HOSTEL_PROVIDER_API_KEY + HOSTEL_PROVIDER_API_SECRET",note:"Demo dorm and private-room flows work locally. Live bed-level inventory needs an approved hostel supplier."},
 {id:"activities",name:"Activities & experiences",kind:"Tours, tickets & local experiences",state:"key",access:"Secret: VIATOR_API_KEY (or approved activity supplier credentials)",note:"Demo experience listings work locally. Live availability and ticket fulfilment require an approved supplier."},
 {id:"operators",name:"RoamingIQ operator catalogue",kind:"Operators, packages & local hosts",state:"demo",access:"Demo records only; production uses authenticated RoamingIQ API",note:"Sample operators and packages are isolated in this preview. No production operator records are read or changed."},
 {id:"payments",name:"Razorpay payment gateway",kind:"Checkout, verification, refunds & reconciliation",state:"key",access:"Server-side secrets: RAZORPAY_KEY_ID + RAZORPAY_KEY_SECRET + RAZORPAY_WEBHOOK_SECRET",note:"Demo checkout only; no money is collected. Integrate Razorpay test mode, verify order/signature and webhooks, test refunds and reconciliation, then enable live mode only after approval."},
 {id:"packages",name:"RoamingIQ package booking",kind:"Group trips & operator bookings",state:"demo",access:"Demo package catalogue only",note:"Sample package booking flow works locally. No real seats are held and no operator request is sent."}
];
function addPanel(){
 const shell=$(".marketplace-shell");if(!shell||$("#ri-integration-hub"))return;
 const section=document.createElement("section");section.id="ri-integration-hub";section.className="ri-integration-hub";
 section.innerHTML=`
 <div class="ri-hub-heading"><div><span class="market-results-kicker">CONNECTED TRAVEL SERVICES</span><h3>Explore, route & plan</h3><p>Live public map and routing services, with supplier connections clearly identified.</p></div><span class="ri-preview-chip">DEVELOPMENT SANDBOX</span></div>
 <div class="ri-map-layout"><div class="ri-map-box"><div id="riTravelMap" role="img" aria-label="OpenStreetMap travel map"></div><div class="ri-map-attribution">© OpenStreetMap contributors</div></div>
 <div class="ri-route-panel"><h4><i class="bi bi-signpost-split"></i> Road route planner</h4><label for="riRouteFrom">Starting point</label><input id="riRouteFrom" value="Pune, Maharashtra" autocomplete="off"><label for="riRouteTo">Destination</label><input id="riRouteTo" placeholder="e.g. Goa, India" autocomplete="off"><button id="riRouteButton" class="btn btn-brand w-100"><i class="bi bi-map me-2"></i>Calculate route</button><div id="riRouteResult" class="ri-route-result" aria-live="polite">Enter two places to calculate a road route using OSM + OSRM.</div><p class="ri-small-note">Approximate driving route only. Traffic, tolls and road closures are not included.</p></div></div>
 <div class="ri-provider-heading"><div><span class="market-results-kicker">INTEGRATION REGISTER</span><h3>Travel API connections</h3><p>All services have local demo adapters. Add credentials and partner approvals to activate live inventory.</p></div><button type="button" id="riRefreshProviders" class="btn btn-outline-secondary btn-sm"><i class="bi bi-arrow-clockwise me-1"></i>Refresh status</button></div>
 <div id="riProviderGrid" class="ri-provider-grid"></div>
 <div class="ri-operator-preview"><div><span class="market-results-kicker">OPERATOR & PACKAGE DATABASE</span><h3>Local demo catalogue</h3><p>Example records to demonstrate the operator marketplace. These are not production operators.</p></div><div id="riOperatorRows"></div></div>
 <div class="ri-connection-foot"><i class="bi bi-shield-lock"></i><span><strong>Preview isolation is active.</strong> All search and booking screens use local demo data in this preview. No production APIs or customer records are accessed. Live supplier services remain disabled until credentials are added as server-side secrets and partner access is approved.</span></div>`;
 shell.appendChild(section);
}
function renderProviders(){
 const grid=$("#riProviderGrid");if(!grid)return;
 const status={demo:["Demo adapter active","demo"],key:["Demo active · key needed","pending"],partner:["Demo active · partner access needed","pending"]};
 const icons={osm:"bi-map",osrm:"bi-signpost-split",opentripmap:"bi-binoculars",operators:"bi-people",bus:"bi-bus-front",rail:"bi-train-front",flight:"bi-airplane",hotels:"bi-building",hostels:"bi-house",activities:"bi-ticket-perforated",payments:"bi-credit-card",packages:"bi-suitcase-lg"};
 grid.innerHTML=providers.map(p=>{const s=status[p.state];return '<article class="ri-provider-card"><div class="ri-provider-top"><span class="ri-provider-icon"><i class="bi '+(icons[p.id]||"bi-plug")+'"></i></span><span class="ri-provider-status '+s[1]+'">'+s[0]+'</span></div><h4>'+p.name+'</h4><span class="ri-provider-kind">'+p.kind+'</span><p>'+p.note+'</p><div class="ri-provider-access"><strong>To enable live service</strong><code>'+p.access+'</code></div></article>'}).join("");
 const rows=[["Sahyadri Trails","Tour operator","Goa · Konkan","Demo approved"],["Hampi Local Experiences","Experience operator","Hampi","Demo review"],["Coastline Stays","Stay partner","Goa · Gokarna","Demo approved"]];
 $("#riOperatorRows").innerHTML='<div class="table-responsive"><table class="table align-middle mb-0"><thead><tr><th>Operator</th><th>Type</th><th>Coverage</th><th>Status</th></tr></thead><tbody>'+rows.map(r=>'<tr>'+r.map((v,i)=>'<td>'+(i===3?'<span class="ri-demo-state">'+v+'</span>':v)+'</td>').join("")+'</tr>').join("")+'</tbody></table></div>';
}
let map,maplibreReady=false,routeMarkers=[];
function loadMapLibre(){
 if(window.maplibregl){initMap();return}
 if(document.querySelector('script[data-ri-maplibre]'))return;
 const css=document.createElement("link");css.rel="stylesheet";css.href="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.css";document.head.appendChild(css);
 const script=document.createElement("script");script.src="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.js";script.dataset.riMaplibre="1";script.onload=initMap;script.onerror=()=>{$("#riTravelMap").innerHTML='<div class="ri-map-fallback">Interactive map library could not load. Try refreshing the page.</div>'};document.head.appendChild(script);
}
function initMap(){
 if(maplibreReady||!window.maplibregl||!$("#riTravelMap"))return;
 maplibreReady=true;
 map=new maplibregl.Map({container:"riTravelMap",style:{version:8,sources:{osm:{type:"raster",tiles:["https://tile.openstreetmap.org/{z}/{x}/{y}.png"],tileSize:256,attribution:"© OpenStreetMap contributors"}},layers:[{id:"osm-raster",type:"raster",source:"osm"}]},center:[73.8567,18.5204],zoom:6});
 map.addControl(new maplibregl.NavigationControl({showCompass:true}),"top-right");
 map.on("load",()=>{new maplibregl.Marker({color:"#e98224"}).setLngLat([73.8567,18.5204]).setPopup(new maplibregl.Popup().setText("Pune · Route starting area")).addTo(map)});
}
async function geocode(place){const u="https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q="+encodeURIComponent(place);const r=await fetch(u,{headers:{Accept:"application/json"}});if(!r.ok)throw Error("Place lookup unavailable ("+r.status+")");const d=await r.json();if(!d.length)throw Error('Could not find "'+place+'". Try a city or well-known place.');return {lat:Number(d[0].lat),lon:Number(d[0].lon),name:d[0].display_name};}
async function route(){
 const btn=$("#riRouteButton"),out=$("#riRouteResult"),from=$("#riRouteFrom").value.trim(),to=$("#riRouteTo").value.trim();if(!from||!to){out.textContent="Enter both starting point and destination.";return}
 btn.disabled=true;btn.innerHTML='<span class="spinner-border spinner-border-sm me-2"></span>Finding route…';out.textContent="Looking up both places…";
 try{const a=await geocode(from);await new Promise(resolve=>setTimeout(resolve,1100));const b=await geocode(to);const url='https://router.project-osrm.org/route/v1/driving/'+a.lon+','+a.lat+';'+b.lon+','+b.lat+'?overview=full&geometries=geojson&steps=false';const r=await fetch(url);if(!r.ok)throw Error("Routing service unavailable ("+r.status+")");const d=await r.json();if(d.code!=="Ok"||!d.routes?.length)throw Error("No driving route found for these places.");const x=d.routes[0],km=x.distance/1000,mins=Math.round(x.duration/60);out.innerHTML='<strong>'+km.toFixed(1)+' km</strong><span>Estimated driving time: '+(mins>=60?Math.floor(mins/60)+' hr '+mins%60+' min':mins+' min')+'</span><small>From '+esc(a.name.split(",").slice(0,2).join(","))+' to '+esc(b.name.split(",").slice(0,2).join(","))+'</small><span class="ri-live-label"><i class="bi bi-check-circle-fill"></i> Route calculated via OSRM</span>';if(map){routeMarkers.forEach(marker=>marker.remove());routeMarkers=[];if(map.getSource("ri-route"))map.getSource("ri-route").setData(x.geometry);else{map.addSource("ri-route",{type:"geojson",data:x.geometry});map.addLayer({id:"ri-route-line",type:"line",source:"ri-route",layout:{"line-join":"round","line-cap":"round"},paint:{"line-color":"#e98224","line-width":5}})}routeMarkers.push(new maplibregl.Marker({color:"#16845b"}).setLngLat([a.lon,a.lat]).setPopup(new maplibregl.Popup().setText("Start: "+from)).addTo(map));routeMarkers.push(new maplibregl.Marker({color:"#e98224"}).setLngLat([b.lon,b.lat]).setPopup(new maplibregl.Popup().setText("Destination: "+to)).addTo(map));const coords=x.geometry.coordinates;const bounds=coords.reduce((acc,c)=>acc.extend(c),new maplibregl.LngLatBounds(coords[0],coords[0]));map.fitBounds(bounds,{padding:25})}
 }catch(e){out.textContent=e.message+" Public preview services can be rate-limited; try again later."}
 finally{btn.disabled=false;btn.innerHTML='<i class="bi bi-map me-2"></i>Calculate route'}
}
document.addEventListener("DOMContentLoaded",()=>{addPanel();renderProviders();loadMapLibre();$("#riRouteButton")?.addEventListener("click",route);$("#riRefreshProviders")?.addEventListener("click",renderProviders)});
})();