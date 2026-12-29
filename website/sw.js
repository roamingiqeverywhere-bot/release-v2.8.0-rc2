const CACHE="roamingiq-shell-v3";
const SHELL=["/","/manifest.webmanifest","/icons/roamingiq.svg"];
self.addEventListener("install",event=>{event.waitUntil(caches.open(CACHE).then(cache=>cache.addAll(SHELL)).then(()=>self.skipWaiting()));});
self.addEventListener("activate",event=>{event.waitUntil(caches.keys().then(keys=>Promise.all(keys.filter(key=>key.startsWith("roamingiq-shell-")&&key!==CACHE).map(key=>caches.delete(key)))).then(()=>self.clients.claim()));});
self.addEventListener("fetch",event=>{
 const request=event.request,url=new URL(request.url);
 if(request.method!=="GET"||url.origin!==self.location.origin||request.headers.has("Authorization"))return;
 const home=request.mode==="navigate"&&url.pathname==="/"&&!url.search;
 if(!home&&!SHELL.includes(url.pathname)&&!/^\/assets\/(css|js)\/[^/]+\.(css|js)$/.test(url.pathname))return;
 const key=home?"/":request;
 event.respondWith((async()=>{
  const cache=await caches.open(CACHE);
  let response;
  try{response=await fetch(request,{cache:"no-cache"})}
  catch(error){const saved=await cache.match(key);if(saved)return saved;throw error}
  if(response.ok&&!response.redirected&&!/private|no-store/i.test(response.headers.get("Cache-Control")||"")){
   try{await cache.put(key,response.clone())}catch{/* A full offline cache must not block navigation. */}
  }
  return response;
 })());
});
