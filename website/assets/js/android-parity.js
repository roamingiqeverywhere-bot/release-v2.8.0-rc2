(function(){
 "use strict";
 const nav=document.querySelector(".ri-mobile-nav");
 if(!nav)return;
 const account=nav.querySelector("#riMobileAccount");
 account?.addEventListener("click",()=>{
   const trigger=document.querySelector("#accountButton");
   if(trigger)trigger.click();
   else window.location.hash="#home";
 });
 const links=[...nav.querySelectorAll('a[href^="#"]')];
 const targets=links.map(link=>({link,section:document.querySelector(link.getAttribute("href"))})).filter(x=>x.section);
 const setActive=link=>links.forEach(item=>item.classList.toggle("active",item===link));
 links.forEach(link=>link.addEventListener("click",()=>setActive(link)));
 if("IntersectionObserver" in window){
   const observer=new IntersectionObserver(entries=>{
     const visible=entries.filter(entry=>entry.isIntersecting).sort((a,b)=>b.intersectionRatio-a.intersectionRatio)[0];
     if(visible){const match=targets.find(item=>item.section===visible.target);if(match)setActive(match.link)}
   },{rootMargin:"-22% 0px -58% 0px",threshold:[0,.15,.35,.6]});
   targets.forEach(item=>observer.observe(item.section));
 }
})();