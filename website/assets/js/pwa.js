(function(){
"use strict";
let installPrompt=null;
const button=document.getElementById("installRoamingIQ");
const note=document.getElementById("installRoamingIQNote");
const setNote=(message)=>{if(note)note.textContent=message;};
window.addEventListener("beforeinstallprompt",(event)=>{event.preventDefault();installPrompt=event;if(button){button.innerHTML='<i class="bi bi-phone me-2"></i>Install RoamingIQ';}});
if(button)button.addEventListener("click",async()=>{
 if(installPrompt){installPrompt.prompt();const choice=await installPrompt.userChoice;setNote(choice&&choice.outcome==="accepted"?"RoamingIQ is being added to your home screen.":"You can install RoamingIQ whenever you are ready.");installPrompt=null;return;}
 const standalone=window.matchMedia("(display-mode: standalone)").matches||window.navigator.standalone;
 if(standalone){setNote("RoamingIQ is already running from your home screen.");return;}
 const ios=/iphone|ipad|ipod/i.test(navigator.userAgent);
 setNote(ios?"On Safari, tap Share, then choose Add to Home Screen.":"In Chrome, open the browser menu (⋮) and choose Install app or Add to Home screen.");
 });
if("serviceWorker" in navigator&&location.protocol==="https:"){window.addEventListener("load",()=>navigator.serviceWorker.register("/sw.js").catch(()=>{}));}
})();
