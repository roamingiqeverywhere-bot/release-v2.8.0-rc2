import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
const src=readFileSync(new URL('./hotel-discovery.js',import.meta.url),'utf8');
const html=readFileSync(new URL('../../hotels/index.html',import.meta.url),'utf8');
class Element {
  constructor(tag='div'){this.tagName=tag;this.children=[];this.listeners={};this.hidden=false;this.value='';this.textContent='';this.disabled=false;this.attrs={};}
  addEventListener(type,fn){this.listeners[type]=fn;}
  prepend(...nodes){this.children.unshift(...nodes);}
  append(...nodes){this.children.push(...nodes);}
  replaceChildren(...nodes){this.children=nodes;}
  setAttribute(name,value){this.attrs[name]=value;}
}
const tick=()=>new Promise(r=>setImmediate(r));
const settle=async()=>{await tick();await tick();};
const descendants=e=>[e,...e.children.flatMap(descendants)];
function fixture(search='',media,token='test-token'){
  const ids=Object.fromEntries(['photo-searches','hotel-page-status','hotel-form','hotel-query','hotel-category','hotel-sort','hotel-source','hotel-popular','hotel-cards','hotel-status','hotel-more','hotel-retry','hotel-submit','results-heading'].map(id=>[id,new Element()]));
  ids['hotel-query'].value='Beed';ids['hotel-category'].value='hotel';ids['hotel-source'].value='all';ids['hotel-sort'].value='relevance';
  const requests=[],responses=[],history=[];
  const fetch=async(url,opts)=>{requests.push({url,opts});return responses.shift()??{ok:false};};
  const doc={getElementById:id=>ids[id],createElement:tag=>new Element(tag)};
  vm.runInNewContext(src,{document:doc,window:{RI_PROPERTY_MEDIA:media,ROAMINGIQ_CONFIG:{apiBase:'https://example.com/api/v1'},history:{replaceState(...args){history.push(args[2]);}}},location:{search},localStorage:{getItem:()=>token},fetch,FormData:class{[Symbol.iterator](){return [['q',ids['hotel-query'].value],['source',ids['hotel-source'].value],['category',ids['hotel-category'].value],['sort',ids['hotel-sort'].value]][Symbol.iterator]();}},URLSearchParams,URL,Intl,Number,Math,AbortController,setTimeout,clearTimeout});return {ids,requests,responses,history};
}
const row={source:'osm',name:'<img onerror=alert(1)>',category:'hotel',locality:'Beed',latitude:18.99,longitude:75.75,website:'javascript:alert(1)',phone:'abc',planning_budget:{min_inr:2000,max_inr:10000,unit:'room/night',source_url:'https://example.org'},booking_supported:false};
const success=(rows,more=false)=>({ok:true,json:async()=>({results:rows,has_more:more})});
test('search renders real response fields using text content, price disclaimers, safe links and pagination',async()=>{
  const {ids,requests,responses}=fixture();responses.push(success([row],true));ids['hotel-form'].listeners.submit({preventDefault(){}});await settle();
  assert.match(requests[0].url,/q=Beed/);assert.match(requests[0].url,/source=all/);assert.match(requests[0].url,/offset=0/);assert.match(requests[0].url,/\/hotel-discovery\/public\?/);assert.equal(requests[0].opts.headers.Authorization,undefined);
  const card=descendants(ids['hotel-cards'].children[0]);assert.equal(card.find(e=>e.tagName==='h3').textContent,row.name);assert.ok(card.some(e=>e.textContent.includes('not this property')));
  const links=card.filter(e=>e.tagName==='a');assert.equal(links.length,2);assert.ok(links.some(e=>e.href.includes('openstreetmap.org')));assert.ok(!links.some(e=>e.href.startsWith('javascript:')||e.href.startsWith('tel:')));
  assert.equal(ids['hotel-more'].hidden,false);responses.push(success([{...row,name:'Second'}]));ids['hotel-more'].listeners.click();await settle();
  assert.match(requests[1].url,/offset=1/);assert.equal(ids['hotel-cards'].children.length,2);assert.equal(ids['hotel-more'].hidden,true);
});
test('failed search can retry without showing fabricated availability; empty result is explicit',async()=>{
  const {ids,responses,requests}=fixture();responses.push({ok:false});ids['hotel-form'].listeners.submit({preventDefault(){}});await settle();
  assert.match(ids['hotel-status'].textContent,/unavailable/);assert.equal(ids['hotel-retry'].hidden,false);assert.equal(ids['hotel-cards'].children.length,0);
  responses.push(success([]));ids['hotel-retry'].listeners.click();await settle();assert.match(requests[1].url,/offset=0/);assert.match(ids['hotel-status'].textContent,/No matching/);assert.equal(ids['hotel-retry'].hidden,true);
});
test('popular city buttons preserve filter choice and shareable URL; validated contact actions expose phone',async()=>{
  const {ids,requests,responses,history}=fixture();ids['hotel-category'].value='hostel';ids['hotel-source'].value='overture';
  responses.push(success([{...row,source:'overture',category:'hostel',phone:'+91 9876543210',website:'https://example.org'}]));
  ids['hotel-popular'].listeners.click({target:{closest(){return {dataset:{city:'Goa'}};}}});await settle();
  assert.match(requests[0].url,/q=Goa/);assert.match(requests[0].url,/category=hostel/);assert.match(requests[0].url,/source=overture/);assert.match(history[0],/q=Goa/);assert.match(history[0],/category=hostel/);
  const card=descendants(ids['hotel-cards'].children[0]);assert.ok(card.some(x=>x.textContent==='+91 9876543210'));assert.ok(card.some(x=>x.href==='tel:+91 9876543210'));assert.ok(card.some(x=>x.href==='https://example.org/'));
  assert.ok(card.some(x=>x.textContent==='No verified property photo'));assert.equal(ids['hotel-submit'].disabled,false);
});
test('page contains no booking/pay UI, credits both sources and is mobile responsive',()=>{
  assert.match(html,/OpenStreetMap contributors/);assert.match(html,/Overture Maps Foundation/);assert.match(html,/not a quote/);assert.doesNotMatch(html,/<(?:button|a)[^>]*>\s*(?:Book now|Pay now|Checkout)/i);assert.match(html,/name="viewport"/);assert.match(readFileSync(new URL('../css/hotel-discovery.css',import.meta.url),'utf8'),/@media\(max-width:520px\)/);
});
test('failed next page retries at the same offset with previous listings retained',async()=>{
 const {ids,requests,responses}=fixture();
 responses.push(success([row],true),{ok:false},success([{...row,name:'Next'}]));
 ids['hotel-form'].listeners.submit({preventDefault(){}});
 assert.equal(ids['hotel-submit'].disabled,true);
 await settle();
 ids['hotel-more'].listeners.click();await settle();
 assert.equal(ids['hotel-more'].textContent,'Retry this page');
 assert.equal(ids['hotel-more'].hidden,false);
 assert.equal(ids['hotel-cards'].children.length,1);
 ids['hotel-more'].listeners.click();await settle();
 assert.equal(requests[1].url,requests[2].url);
 assert.match(requests[2].url,/offset=1/);
 assert.equal(ids['hotel-cards'].children.length,2);
 assert.equal(ids['hotel-page-status'].textContent,'');
});
test('homepage has one destination search and flag-controlled quick links',()=>{
 const home=readFileSync(new URL('../../index.html',import.meta.url),'utf8');
 const hero=home.split('id="home"')[1].split('</section>')[0];
 assert.equal((hero.match(/type="search"/g)||[]).length,1);
 assert.match(hero,/href="#trips"/);assert.match(hero,/href="#travel-services"/);
 assert.match(hero,/class="d-none" data-hotel-discovery-link href="\/hotels\/"/);
});
const mediaScope={window:{}};
vm.runInNewContext(readFileSync(new URL('./property-photos.js',import.meta.url),'utf8'),mediaScope);
const media=mediaScope.window.RI_PROPERTY_MEDIA;
test('reviewed assignments have attribution and a license for each property photo',()=>{
 for(const [key,r] of Object.entries(media.listings)){
  assert.match(key,/^(overture|osm):.+/);assert.ok(r.name&&r.city&&Number.isFinite(r.latitude)&&Number.isFinite(r.longitude));
  assert.ok(r.photos.length||r.gallery);
  for(const id of r.photos){
   const p=media.photos[id];assert.equal(p.status,'verified');
   assert.ok(p.author&&p.title&&p.reviewed&&p.license);
   assert.match(p.file_url,/^https:\/\/commons\.wikimedia\.org\/wiki\/File:/);
   assert.match(p.license_url,/^https:\/\/creativecommons\.org\/licenses\/by(-sa)?\/[234]\.0\/?$/);
  }
 }
});
test('same name elsewhere, changed name or changed source ID never inherit a reviewed image',async()=>{
 const {ids,responses}=fixture('',media);
 const [key,prop]=Object.entries(media.listings).find(([,item])=>item.photos.length>1);
 const [source,source_id]=key.split(':');
 const exact={...row,...prop,source,source_id};
 responses.push(success([exact,{...exact,latitude:exact.latitude+1},{...exact,name:'Annex'},{...exact,source_id:'other'}]));
 ids['hotel-form'].listeners.submit({preventDefault(){}});await settle();
 const cards=ids['hotel-cards'].children;
 assert.deepEqual(cards.map(c=>descendants(c).filter(e=>e.tagName==='img').length),[1,0,0,0]);
 assert.ok(descendants(cards[0]).find(e=>e.textContent==='Next'));
});
test('Baale shows only a direct owner gallery, with no unlicensed embedded image',async()=>{
 const {ids,responses}=fixture('',media);
 const [key,prop]=Object.entries(media.listings).find(([,item])=>item.name==='Baale Resort Goa');
 const [source,source_id]=key.split(':');
 responses.push(success([{...row,...prop,source,source_id}]));
 ids['hotel-form'].listeners.submit({preventDefault(){}});await settle();
 const nodes=descendants(ids['hotel-cards']);
 assert.ok(nodes.some(e=>e.href==='https://baaleresortgoa.com/image-gallery/'));
 assert.ok(!nodes.some(e=>e.tagName==='img'));
});
test('menu, hero and Explore use the same discovery switch and direct route',()=>{
 const home=readFileSync(new URL('../../index.html',import.meta.url),'utf8');
 for(const region of ['id="mainNav"','id="home"','id="explore"']){
  assert.match(home.split(region)[1].split('</section>')[0].split('</nav>')[0],/data-hotel-discovery-link href="\/hotels\/">.*Hotels &amp; Stays/);
 }
 assert.match(home,/cache:"no-store",credentials:"omit"/);
});
test('city photo shortcuts open real searches and do not change result counts',async()=>{
 const {ids,responses}=fixture('',media);
 ids['hotel-query'].value='Goa';ids['hotel-category'].value='';
 responses.push(success([{...row,name:'Test',locality:'Goa'}]));
 ids['hotel-form'].listeners.submit({preventDefault(){}});await settle();
 const shortcuts=ids['photo-searches'].children.filter(n=>n.tagName==='a');
 assert.ok(shortcuts.some(a=>a.href.includes('Goa+Marriott+Resort')));
 assert.ok(shortcuts.every(a=>a.href.startsWith('/hotels/?q=')));
 assert.equal(ids['hotel-cards'].children.length,1);
});

test("popular cities survive taps before deferred scripts and avoid duplicate navigation afterwards",async()=>{
 assert.equal((html.match(/type="submit" formnovalidate name="city"/g)||[]).length,6);
 const {ids,requests}=fixture("?q=Other&city=Pune");
 assert.match(requests[0].url,/q=Pune/);
 let stopped=false;
 ids["hotel-popular"].listeners.click({preventDefault(){stopped=true},target:{closest:()=>({dataset:{city:"Goa"}})}});
 await settle();
 assert.ok(stopped);
 assert.equal(requests.length,2);
 assert.match(requests[1].url,/q=Goa/);
});

 test('sort selection restarts paging with the requested order',async()=>{const {ids,requests,responses}=fixture();responses.push(success([]));ids['hotel-sort'].value='price_asc';ids['hotel-sort'].listeners.change();await settle();assert.match(requests[0].url,/sort=price_asc/);assert.match(requests[0].url,/offset=0/);});

test("switching city removes the stale single-destination scope",async()=>{
 const {ids,requests}=fixture("?q=Pune&destination_id=dest_pune");
 await settle();
 assert.match(requests[0].url,/destination_id=dest_pune/);
 ids["hotel-query"].value="Goa";
 ids["hotel-form"].listeners.submit({preventDefault(){}});
 await settle();
 assert.match(requests[1].url,/q=Goa/);
 assert.doesNotMatch(requests[1].url,/destination_id=/);
});

test('guests search free standalone hotels without authentication; guide links still require a pass',async()=>{
 const free=fixture('',undefined,'');free.responses.push(success([row]));free.ids['hotel-form'].listeners.submit({preventDefault(){}});await settle();
 assert.match(free.requests[0].url,/hotel-discovery\/public\?/);assert.equal(free.requests[0].opts.headers.Authorization,undefined);assert.equal(free.ids['hotel-cards'].children.length,1);
 const guide=fixture('?q=Pune&destination_id=dest_pune',undefined,'');await settle();
 assert.equal(guide.requests.length,0);assert.match(guide.ids['hotel-status'].textContent,/Sign in/);
});
