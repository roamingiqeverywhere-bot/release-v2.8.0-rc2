import test from 'node:test';
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import vm from 'node:vm';
const src=readFileSync(new URL('./hotel-discovery.js',import.meta.url),'utf8');
const html=readFileSync(new URL('../../hotels/index.html',import.meta.url),'utf8');
class Element {
  constructor(tag='div'){this.tagName=tag;this.children=[];this.listeners={};this.hidden=false;this.value='';this.textContent='';this.disabled=false;this.attrs={};}
  addEventListener(type,fn){this.listeners[type]=fn;}
  append(...nodes){this.children.push(...nodes);}
  replaceChildren(...nodes){this.children=nodes;}
  setAttribute(name,value){this.attrs[name]=value;}
}
const tick=()=>new Promise(r=>setImmediate(r));
const settle=async()=>{await tick();await tick();};
const descendants=e=>[e,...e.children.flatMap(descendants)];
function fixture(search=''){
  const ids=Object.fromEntries(['hotel-page-status','hotel-form','hotel-query','hotel-category','hotel-source','hotel-popular','hotel-cards','hotel-status','hotel-more','hotel-retry','hotel-submit','results-heading'].map(id=>[id,new Element()]));
  ids['hotel-query'].value='Beed';ids['hotel-category'].value='hotel';ids['hotel-source'].value='all';
  const requests=[],responses=[],history=[];
  const fetch=async(url,opts)=>{requests.push({url,opts});return responses.shift()??{ok:false};};
  const doc={getElementById:id=>ids[id],createElement:tag=>new Element(tag)};
  vm.runInNewContext(src,{document:doc,window:{ROAMINGIQ_CONFIG:{apiBase:'https://example.com/api/v1'},history:{replaceState(...args){history.push(args[2]);}}},location:{search},fetch,FormData:class{[Symbol.iterator](){return [['q',ids['hotel-query'].value],['source',ids['hotel-source'].value],['category',ids['hotel-category'].value]][Symbol.iterator]();}},URLSearchParams,URL,Intl,Number,Math,AbortController,setTimeout,clearTimeout});return {ids,requests,responses,history};
}
const row={source:'osm',name:'<img onerror=alert(1)>',category:'hotel',locality:'Beed',latitude:18.99,longitude:75.75,website:'javascript:alert(1)',phone:'abc',planning_budget:{min_inr:2000,max_inr:10000,unit:'room/night',source_url:'https://example.org'},booking_supported:false};
const success=(rows,more=false)=>({ok:true,json:async()=>({results:rows,has_more:more})});
test('search renders real response fields using text content, price disclaimers, safe links and pagination',async()=>{
  const {ids,requests,responses}=fixture();responses.push(success([row],true));ids['hotel-form'].listeners.submit({preventDefault(){}});await settle();
  assert.match(requests[0].url,/q=Beed/);assert.match(requests[0].url,/source=all/);assert.match(requests[0].url,/offset=0/);assert.equal(requests[0].opts.headers.Authorization,undefined);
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
