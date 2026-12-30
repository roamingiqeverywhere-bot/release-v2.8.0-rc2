(() => {
  'use strict';
  const $=id=>document.getElementById(id);
  const form=$('hotel-form'),query=$('hotel-query'),cards=$('hotel-cards'),status=$('hotel-status'),more=$('hotel-more');
  const sort=$('hotel-sort'),category=$('hotel-category'),source=$('hotel-source'),popular=$('hotel-popular'),heading=$('results-heading'),retry=$('hotel-retry'),submit=$('hotel-submit');
  const pageStatus=$('hotel-page-status');
  const apiBase=window.ROAMINGIQ_CONFIG?.apiBase;
  const initialParams=new URLSearchParams(location.search),initialScope=initialParams.get('destination_id')||'',scopeQuery=(initialParams.get('q')||'').trim();
  const scopeMatches=q=>initialScope&&q.trim().toLowerCase()===scopeQuery.toLowerCase();
  const passLink=q=>scopeMatches(q)?'/?pass_destination='+encodeURIComponent(initialScope)+'&pass_name='+encodeURIComponent(q)+'#itinerary-plans':'/#explore';
  let offset=0,current=null,run=0,pending=null,loading=false;
  const money=n=>new Intl.NumberFormat('en-IN',{style:'currency',currency:'INR',maximumFractionDigits:0}).format(n);
  const node=(tag,value,cls)=>{const el=document.createElement(tag);if(value!=null)el.textContent=String(value);if(cls)el.className=cls;return el;};
  const link=(label,url,cls)=>{const a=node('a',label,cls);a.href=url;a.target='_blank';a.rel='noopener noreferrer';return a;};
  function safeWebsite(value){try{const u=new URL(value);return ['https:','http:'].includes(u.protocol)&&!u.username&&!u.password?u.href:null;}catch{return null;}}
  function validPhone(value){return typeof value==='string'&&value.length<=80&&/^[+0-9 ()\-;.]+$/.test(value)&&/\d{5}/.test(value.replace(/\D/g,''));}
  function reviewed(row){
    const item=window.RI_PROPERTY_MEDIA?.listings?.[row.source+':'+row.source_id];
    if(!item || item.name!==row.name || !Number.isFinite(row.latitude) || !Number.isFinite(row.longitude)
        || Math.abs(row.latitude-item.latitude)>0.00005 || Math.abs(row.longitude-item.longitude)>0.00005)return null;
    return item;
  }
  function photoCard(row){
    const box=node('div',null,'hotel-photo'),item=reviewed(row);
    const placeholder=()=>{
      box.replaceChildren(node('span','No verified property photo','photo-placeholder'));
      const url=safeWebsite(item?.gallery);
      if(url&&new URL(url).protocol==='https:')box.append(link('View official photo gallery ↗',url,'official-gallery'));
    };
    const photos=(item?.photos||[]).map(k=>window.RI_PROPERTY_MEDIA.photos[k]).filter(p=>p?.status==='verified');
    if(row.photo&&!photos.some(p=>p.file_url===row.photo.file_url))photos.push(row.photo);
    const valid=photos.filter(p=>{
      const uri=safeWebsite(p.image_url),file=safeWebsite(p.file_url),license=safeWebsite(p.license_url);
      return uri&&file&&license&&/^https:\/\/(thumb|upload)\.wikimedia\.org\/wikipedia\/commons\//.test(uri)
        &&file.startsWith('https://commons.wikimedia.org/wiki/File:')
        &&/^https:\/\/creativecommons\.org\/(licenses\/by(-sa)?\/[234]\.0|publicdomain\/zero\/1\.0)\/?$/.test(license)
        &&p.author&&p.license;
    });
    function show(i){
      if(!valid.length){placeholder();return;}
      const p=valid[i],img=node('img');
      img.alt=row.name+': '+(p.caption||'Property photograph');
      img.loading='lazy';img.decoding='async';img.referrerPolicy='no-referrer';
      img.addEventListener('error',()=>{
        if(img.parentNode!==box)return;
        valid.splice(i,1);show(0);
      });
      const credit=node('small');
      credit.append(link(p.title||p.caption||'Photograph',p.file_url),node('span',' · '+p.author+' · '),link(p.license,p.license_url));
      box.replaceChildren(img);
      if(valid.length>1){
        const bar=node('div',null,'gallery-bar');
        const step=(label,delta)=>{
          const button=node('button',label);
          button.type='button';button.setAttribute('aria-label',label+' photo of '+row.name);
          button.addEventListener('click',()=>{show((i+delta+valid.length)%valid.length);box.querySelectorAll('button')[delta===1?1:0]?.focus({preventScroll:true});});
          return button;
        };
        bar.append(step('Previous',-1),node('span',(i+1)+' / '+valid.length),step('Next',1));
        box.append(bar);
      }
      box.append(credit);
      img.src=p.image_url;
    }
    show(0);return box;
  }
  function card(row){
    const a=node('article',null,'hotel-card');
    a.append(photoCard(row),node('span',`${String(row.category||'stay').replaceAll('_',' ')} · ${row.source==='osm'?'OpenStreetMap':'Overture Maps'}`,'tag'),node('h3',row.name));
    const addr=[row.address,row.locality,row.region,row.postcode].filter(Boolean).filter((x,i,r)=>r.indexOf(x)===i).join(', ');
    a.append(node('p',addr||'Mapped location; address not provided','address'));
    const budget=row.planning_budget,box=node('div',null,'budget-box');
    box.append(node('span','Planning budget','budget-label'));
    if(budget&&Number.isFinite(budget.min_inr)&&Number.isFinite(budget.max_inr)){
      box.append(node('p',`${money(budget.min_inr)}–${money(budget.max_inr)}`,'budget'),node('small',budget.unit||'per night'),node('small','General range only, not this property’s rate.'));
      const u=safeWebsite(budget.source_url);if(u)box.append(link('Budget guide source',u,'budget-source'));
    }else box.append(node('small','Approximate price unavailable; contact property.'));
    a.append(box,node('small','Room availability and opening status not verified.','availability'));
    const phone=validPhone(row.phone)?row.phone:null,website=safeWebsite(row.website);
    if(phone)a.append(node('span',phone,'phone-number'));
    else if(!website)a.append(node('small','No public phone or website provided.'));
    const contact=node('div',null,'contact');
    if(phone){const call=node('a','Call property','primary-action');call.href='tel:'+phone;contact.append(call);}
    if(website)contact.append(link('Website',website));
    if(Number.isFinite(row.latitude)&&Number.isFinite(row.longitude)&&Math.abs(row.latitude)<=90&&Math.abs(row.longitude)<=180)
      contact.append(link('Directions',`https://www.openstreetmap.org/directions?to=${row.latitude}%2C${row.longitude}#map=17/${row.latitude}/${row.longitude}`));
    const save=node('button','Save hotel','primary-action');save.type='button';
    save.addEventListener('click',async()=>{
      save.disabled=true;
      try{
        const token=localStorage.getItem('ri_token')||'';
        if(!token)throw Error('Sign in first');
        const r=await fetch(apiBase.replace(/\/$/,'')+'/destinations/saved/toggle',{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify({item_type:'HOTEL_DIRECTORY',item_id:row.source+':'+row.source_id,title:row.name,subtitle:addr})});
        if(!r.ok)throw Error('Unable to save');const result=await r.json();save.textContent=result.saved?'Saved ✓':'Save hotel';
      }catch(e){save.textContent='Retry save';}finally{save.disabled=false;}
    });contact.append(save);
    a.append(contact);return a;
  }
  // Photo-index links launch fresh API searches. They are not inventory or extra result rows.
  function showPhotoSearches(params){
    const host=$('photo-searches');
    if(!host)return;
    host.replaceChildren();host.hidden=true;
    if(params.get('category')||params.get('source')!=='all')return;
    const city=params.get('q').toLowerCase(),seen=new Set();
    for(const [key,item] of Object.entries(window.RI_PROPERTY_MEDIA?.listings||{})){
      if(item.city.toLowerCase()!==city||!key.startsWith('overture:'))continue;
      const id=item.photos[0],photo=window.RI_PROPERTY_MEDIA.photos[id];
      if(!id||seen.has(id)||photo?.status!=='verified')continue;
      seen.add(id);
      const a=node('a',item.name);
      a.href='/hotels/?'+new URLSearchParams({q:item.name,source:'overture'});
      host.append(a);
    }
    if(seen.size){
      host.prepend(node('strong','Search properties with reviewed photos'));
      host.hidden=false;
    }
  }
  function setBusy(busy){loading=busy;if(submit)submit.disabled=busy;if(more)more.disabled=busy;cards.setAttribute?.('aria-busy',String(busy));}
  async function load(reset){
    if(!reset&&loading)return;
    if(reset){
      const next=new URLSearchParams(new FormData(form));const q=(next.get('q')||'').trim();
      if(q.length<2||q.length>160){status.textContent='Enter at least two characters to find stays.';return;}
      pending?.abort();current=next;
      if($('photo-searches'))$('photo-searches').hidden=true;
      current.set('q',q);current.set('limit','25');if(scopeMatches(q))current.set('destination_id',initialScope);offset=0;cards.replaceChildren();more.textContent='Load more stays';
      const access=$('hotel-access-label');if(access)access.textContent=current.has('destination_id')?'DESTINATION GUIDE · PASS ACCESS':'FREE HOTEL FINDER · INDIA';
      if(heading)heading.textContent=`Stays matching “${q}”`;
      const publicParams=new URLSearchParams(current);publicParams.delete('limit');if(!publicParams.get('category'))publicParams.delete('category');if(publicParams.get('source')==='all')publicParams.delete('source');
      window.history?.replaceState(null,'',`?${publicParams}`);
    }
    if(!current)return;
    const request=++run;pending=new AbortController();const controller=pending;const timer=setTimeout(()=>controller.abort(),15000);
    setBusy(true);more.hidden=true;if(retry)retry.hidden=true;status.textContent=offset?'Loading more mapped stays…':'Searching mapped stays across India…';
    if(pageStatus)pageStatus.textContent=offset?'Loading more stays…':'';
    if(offset)more.hidden=false;
    else if(submit)submit.textContent='Searching…';
    const params=new URLSearchParams(current);params.set('offset',String(offset));
    try{
      if(!apiBase)throw Error('missing API');
      let token='';try{token=localStorage.getItem('ri_token')||'';}catch{}
      const scoped=current.has('destination_id');
      if(scoped&&!token){status.textContent='Sign in and unlock a destination or catalogue pass to search hotels.';const a=node('a',' Open RoamingIQ to sign in or choose a pass','primary-action');a.href=passLink(current.get('q')||'');status.append(a);return;}
      const endpoint=scoped?'/hotel-discovery':'/hotel-discovery/public';
      const headers=scoped?{Accept:'application/json',Authorization:'Bearer '+token}:{Accept:'application/json'};
      const res=await fetch(`${apiBase.replace(/\/$/,'')}${endpoint}?${params}`,{signal:controller.signal,headers,cache:'no-store',credentials:'omit'});
      if(scoped&&(res.status===401||res.status===402||res.status===403)){status.textContent='An active pass covering this destination is required. ';const a=node('a','Choose or renew a pass','primary-action');a.href=passLink(current.get('q')||'');status.append(a);return;}
      if(!res.ok)throw Error('unavailable');
      const data=await res.json();if(request!==run)return;if(!Array.isArray(data.results))throw Error('invalid response');
      if(reset&&data.results.length&&!current.has('destination_id'))showPhotoSearches(current);
      // Promote only actual matches on this API page. Keep server pagination intact.
      const hasPhoto=r=>Number(Boolean(r.photo||reviewed(r)?.photos.length));
      const batch=data.results.map(card);cards.append(...batch);offset+=data.results.length;
      status.textContent=offset?`${offset} mapped listings shown${data.has_more?' · more available to explore':''}.${current.get('sort')==='popularity'?' Ranked by RoamingIQ user saves; ties use relevance.':''}`:'No matching locations found. Try another city, nearby town or property name.';
      if(pageStatus)pageStatus.textContent='';
      more.hidden=!data.has_more;more.textContent='Load more stays';
    }catch(e){
      if(request!==run)return;status.textContent='Directory unavailable right now. Please try again.';if(offset&&pageStatus){
        pageStatus.textContent='Could not load more stays. ';
        more.textContent='Retry this page';more.hidden=false;
      }else if(retry)retry.hidden=false;
    }finally{clearTimeout(timer);if(request===run){setBusy(false);if(submit)submit.textContent='Find stays →';}}
  }
  form.addEventListener('submit',e=>{e.preventDefault();load(true);});
  sort?.addEventListener('change',()=>{if(query.value.trim().length>=2)load(true);});
  more.addEventListener('click',()=>load(false));
  retry?.addEventListener('click',()=>load(false));
  popular?.addEventListener('click',e=>{const city=e.target?.closest?.('button[data-city]')?.dataset?.city;if(city){e.preventDefault?.();query.value=city;load(true);}});
  const initial=new URLSearchParams(location.search),initialQuery=initial.get('city')||initial.get('q');
  if(category&&['','hotel','hostel','resort','guest_house','other'].includes(initial.get('category')))category.value=initial.get('category');
  if(source&&['all','overture','osm'].includes(initial.get('source')))source.value=initial.get('source');
  if(sort&&['relevance','price_asc','price_desc','popularity'].includes(initial.get('sort')))sort.value=initial.get('sort');
  if(initialQuery&&initialQuery.length>=2&&initialQuery.length<=160){query.value=initialQuery;load(true);}
})();
