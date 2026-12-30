"""Real Chromium release checks, isolated SQLite and no gateway or production traffic."""
import json
import os
import secrets
import subprocess
import sys
import tempfile
import threading
import time
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit
import requests
from playwright.sync_api import sync_playwright, expect

ROOT=Path(__file__).resolve().parents[2]
SITE="http://127.0.0.1:8765"
API="http://127.0.0.1:8766/api/v1"
OUT=ROOT/"browser-release-results.json"
ADMIN="release-admin@example.test"
CUSTOMER="release-customer@example.test"
PASSWORD=secrets.token_urlsafe(24)+"Zz1!"
results=[]

def request(method,path,token=None,**kwargs):
    r=requests.request(method,API+path,headers={"Authorization":"Bearer "+token} if token else {},
                       timeout=12,**kwargs)
    assert r.ok, (method,path,r.status_code,r.text[:300])
    return r.json()

class LocalSite(SimpleHTTPRequestHandler):
    def __init__(self,*args,**kwargs):
        super().__init__(*args,directory=str(ROOT/"website"),**kwargs)
    def do_GET(self):
        if urlsplit(self.path).path=="/assets/js/config.js":
            self.send_response(200)
            self.send_header("Content-Type","application/javascript")
            self.end_headers()
            self.wfile.write(("window.ROAMINGIQ_CONFIG="+json.dumps({"apiBase":API,"brandName":"RoamingIQ","previewMode":False})+";").encode())
        else:
            super().do_GET()
    def log_message(self,*args):
        pass

def check(name,action):
    try:
        action()
        results.append({"check":name,"status":"PASS"})
        print("PASS",name,flush=True)
    except Exception as e:
        results.append({"check":name,"status":"FAIL","detail":str(e)[:700]})
        print("FAIL",name,str(e)[:350],flush=True)

def width(page):
    assert page.evaluate("document.documentElement.scrollWidth <= window.innerWidth + 2"), page.evaluate("({scroll:document.documentElement.scrollWidth,viewport:innerWidth})")

def context(browser,w,session=None):
    c=browser.new_context(viewport={"width":w,"height":900},service_workers="block")
    # Third-party static framework assets only. No request can reach production
    # RoamingIQ, the payment gateway or external booking/support services.
    def network(route):
        u=urlsplit(route.request.url)
        if u.hostname=="127.0.0.1" and u.port in (8765,8766):
            route.continue_()
        elif u.hostname in ("cdn.jsdelivr.net","fonts.googleapis.com","fonts.gstatic.com") and route.request.method=="GET":
            route.continue_()
        else:
            route.abort()
    c.route("**/*",network)
    if session:
        c.add_init_script("localStorage.setItem('ri_token',"+json.dumps(session["token"])+");localStorage.setItem('ri_user',"+json.dumps(json.dumps({k:session.get(k) for k in ("user_id","email","full_name","role")}))+");")
    c.set_default_timeout(10000)
    return c

def open_guide(p,d):
    p.goto(SITE+"/?guide="+d)
    expect(p.locator("#journeyPage .g-tabs")).to_be_visible(timeout=20000)

def tab(p,key,locked):
    p.locator('.g-tabs a[href="#'+key+'"]').click()
    panel=p.locator('[data-section="'+key+'"]')
    expect(panel).to_be_visible()
    expect(panel.locator(".g-lock")).to_have_count(1 if locked else 0)
    if key=="overview":
        expect(panel).to_contain_text("About")
        expect(panel.locator(".g-card").first).to_be_visible()
    width(p)

def main():
    with tempfile.TemporaryDirectory(prefix="roamingiq-browser-") as tmp:
        os.environ.update(ENVIRONMENT="preview",APP_ENV="preview",DATABASE_URL="",
            DATABASE_PATH=str(Path(tmp)/"isolated.db"),JWT_SECRET_KEY=secrets.token_hex(32),
            ALLOWED_ORIGINS=SITE,SEED_ON_STARTUP="false",AUTO_MIGRATE_ON_STARTUP="true",
            RAZORPAY_KEY_ID="",RAZORPAY_KEY_SECRET="",RAZORPAY_WEBHOOK_SECRET="",RAZORPAY_CHECKOUT_ENABLED="false",
            BOOTSTRAP_ADMIN_EMAIL=ADMIN,BOOTSTRAP_ADMIN_PASSWORD=PASSWORD)
        from backend.app.core.db import init_db,connect
        from backend.scripts.bootstrap_admin import provision_initial_admin
        init_db()
        provision_initial_admin(role="SUPERADMIN")
        http=ThreadingHTTPServer(("127.0.0.1",8765),LocalSite)
        threading.Thread(target=http.serve_forever,daemon=True).start()
        with open(Path(tmp)/"api.log","w+") as log:
            proc=subprocess.Popen([sys.executable,"-m","uvicorn","backend.app.main:app","--host","127.0.0.1","--port","8766"],cwd=ROOT,stdout=log,stderr=log)
            try:
                for _ in range(100):
                    try:
                        if requests.get(API+"/health",timeout=1).ok: break
                    except requests.RequestException: pass
                    time.sleep(.25)
                else: raise RuntimeError("Isolated backend did not start")
                admin=request("POST","/auth/admin/login",json={"email":ADMIN,"password":PASSWORD})
                guest=request("POST","/auth/register",json={"email":CUSTOMER,"password":PASSWORD,"full_name":"Browser QA"})
                a=admin["token"];g=guest["token"]
                request("PUT","/admin/branding",a,json={"website_hotel_discovery_enabled":True})
                def destination(name):
                    return request("POST","/destinations",a,json={"name":name,"overview":"Isolated browser fixture",
                        "status":"PUBLISHED","is_published":True,"avg_cost_per_day_inr":2000,"guide":{
                        "tagline":"Release fixture","description":"A browser test destination","duration":"2 days",
                        "rich_attractions":[{"id":"qa_attraction","name":"QA temple","category":"Temple","description":"Private attraction content","opening_hours":"9 AM","map_query":"QA temple"},
                                            {"id":"qa_nature","name":"QA lake","category":"Nature","description":"Private nature content"}],
                        "day_itinerary":[{"day_number":1,"title":"QA day","stops":[{"time":"09:00","title":"QA stop","description":"Private itinerary content"}]}]}})["destination"]["id"]
                d=destination("Release QA Town")
                other=destination("Release Other Town")
                # Create an unpaid order using the real API, then insert a synthetic
                # entitlement in this disposable database only. No payment activation.
                order=request("POST","/bookings",g,json={"category":"MEMBERSHIP","item_id":"plan_daily","sub_item_id":d,
                   "item_title":"Daily pass","amount_paid_inr":99,"operator_id":"","date":"2099-12-30","guest_name":"Browser QA"})["booking_id"]
                with connect() as db:
                    db.execute("INSERT INTO membership_entitlements(id,user_id,plan_id,booking_id,status,granted_by,granted_at) VALUES (?,?,?,?,?,?,?)",
                       ("browser_fixture",guest["user_id"],"plan_daily",order,"ACTIVE","isolated-test",time.time()))
                pkg=request("POST","/packages",a,json={"title":"Release QA package","category":"Group","destination":"Release QA Town",
                   "description":"Fixture package","cover_image_url":"https://example.test/photo.jpg","price_inr":4499,
                   "duration_days":5,"duration_nights":4,"itinerary":[{"day":1,"title":"Arrival"}],
                   "booking_window_start":"2099-12-30","booking_window_end":"2100-01-04","booking_window_capacity":20})["package_id"]
                request("PUT","/packages/"+pkg,a,json={"status":"PUBLISHED"})
                activity=request("POST","/activities",a,json={"title":"Release QA activity","category":"Nature","location":"Release QA Town",
                   "destination":"Release QA Town","duration":"1 hour","price_inr":100,"image_url":"https://example.test/photo.jpg",
                   "description":"Fixture activity","availability_type":"ENQUIRY_ONLY","available_slots":0})["activity_id"]
                request("PUT","/activities/"+activity,a,json={"status":"PUBLISHED"})
                with sync_playwright() as pw:
                    browser=pw.chromium.launch(executable_path=os.environ.get('RI_BROWSER_EXECUTABLE') or None)
                    for w in (320,390,430,768,1024,1440):
                        c=context(browser,w);p=c.new_page()
                        def home():
                            p.goto(SITE+"/");expect(p.locator("#destinationSearch")).to_be_visible()
                            width(p)
                        check(f"Homepage document width {w}",home)
                        check(f"Public guide document width {w}",lambda:(open_guide(p,d),width(p)))
                        for key in ("overview","attractions","itinerary","stays","food","transport","safety","budget"):
                            check(f"Public guide {key} {w}",lambda key=key:tab(p,key,key not in ("overview","budget")))
                        def hotels():
                            p.goto(SITE+"/hotels/?q=Pune")
                            expect(p.locator("#hotel-sort")).to_be_visible()
                            expect(p.locator("#hotel-access-label")).to_have_text("FREE HOTEL FINDER · INDIA")
                            expect(p.locator("#hotel-status")).not_to_contain_text("Sign in")
                            width(p)
                        check(f"Free hotels guest access and document width {w}",hotels)
                        def partner():
                            p.goto(SITE+"/operator/")
                            expect(p.locator("#operatorLoginForm")).to_be_visible()
                            width(p)
                        check(f"Partner sign-in document width {w}",partner)
                        c.close()
                    c=context(browser,1440);p=c.new_page()
                    open_guide(p,d)
                    def budget():
                        tab(p,"budget",False)
                        p.locator('[data-amount="days"]').fill("3")
                        p.locator('[data-amount="people"]').fill("4")
                        p.locator("[data-budget-style]").select_option("1.8")
                        expect(p.locator("[data-guide-total]")).to_contain_text("43,200")
                        p.locator(".g-cost-details summary").click()
                        p.locator('[data-amount="0"]').fill("1000")
                        expect(p.locator("[data-total]")).to_contain_text("2,000")
                    check("Free budget style and expense calculations",budget)
                    def pass_select():
                        open_guide(p,d);tab(p,"attractions",True)
                        p.locator('[data-section="attractions"] [data-buy-guide]').click()
                        expect(p).to_have_url(__import__("re").compile(r"pass_destination="))
                        expect(p.locator("#itineraryPlanCards")).to_contain_text("Unlock Release QA Town",timeout=20000)
                        expect(p.locator('[data-membership-plan="plan_daily"]')).to_be_disabled()
                    check("Scoped pass navigation, canonical name and disabled checkout",pass_select)
                    def signup_login():
                        p.goto(SITE+"/");p.locator("#accountButton").click()
                        expect(p.locator("#authModal")).to_be_visible()
                        p.locator('#authForm [name="email"]').fill(CUSTOMER)
                        p.locator('#authForm [name="password"]').fill(PASSWORD)
                        p.locator("#authSubmit").click()
                        expect(p.locator("#authModal")).not_to_be_visible()
                        p.locator("#accountButton").click()
                        expect(p.locator("#accountModal")).to_be_visible()
                    check("Customer login and account entry",signup_login)
                    for key in ("bookings","membership","saved","messages","notifications","expenses","community","support","profile"):
                        def panel(key=key):
                            b=p.locator('#customerHubNav [data-customer-tab="'+key+'"]')
                            b.click();expect(b).to_have_class("active")
                            expect(p.locator("#accountContent .spinner-border")).to_have_count(0,timeout=18000)
                            assert not p.locator("#accountContent .text-danger").count(),p.locator("#accountContent").inner_text()[:300]
                        check("Customer account "+key,panel)
                    c.close()
                    c=context(browser,390,guest);p=c.new_page()
                    open_guide(p,d)
                    for key in ("overview","attractions","itinerary","stays","food","transport","safety","budget"):
                        check("Daily pass own destination "+key,lambda key=key:tab(p,key,False))
                    def filters():
                        tab(p,"attractions",False)
                        p.locator('[data-place-category="Temple"]').click()
                        expect(p.locator('.g-place[data-category="Temple"]')).to_be_visible()
                        expect(p.locator('.g-place[data-category="Nature"]')).not_to_be_visible()
                        b=p.locator('.g-place[data-category="Temple"] [data-pin]')
                        b.click();expect(b).to_contain_text("Saved")
                        b.click();expect(b).to_contain_text("Save on device")
                    check("Attraction category filter and save/unsave",filters)
                    def isolation():
                        open_guide(p,other);tab(p,"attractions",True);tab(p,"budget",False)
                    check("Daily pass cannot unlock another destination",isolation)
                    c.close()
                    c=context(browser,1440,guest);p=c.new_page()
                    def package():
                        p.goto(SITE+"/?package="+pkg)
                        expect(p.locator("#packageDetailModal")).to_be_visible(timeout=20000)
                        expect(p.locator("#packageDetailTitle")).to_have_text("Release QA package")
                        expect(p.locator("#packageDetailContent")).to_contain_text("Arrival")
                        width(p)
                    check("Package deep link and live fixture detail",package)
                    def activity_detail():
                        p.goto(SITE+"/#travel-services")
                        p.locator("#serviceQuery").fill("Release QA Town")
                        p.locator("#serviceSearchButton").click()
                        card=p.locator(".service-card").filter(has_text="Release QA activity")
                        expect(card).to_be_visible(timeout=20000)
                        card.locator("[data-service-detail]").click()
                        expect(p.locator("#serviceDetailModal")).to_contain_text("Release QA activity")
                    check("Activity search and detail dialog",activity_detail)
                    c.close()
                    for w in (390,768,1440):
                        c=context(browser,w);p=c.new_page()
                        def login():
                            p.goto(SITE+"/#admin")
                            expect(p.locator("#adminLoginForm")).to_be_visible()
                            p.locator('#adminLoginForm [name="email"]').fill(ADMIN)
                            p.locator('#adminLoginForm [name="password"]').fill(PASSWORD)
                            p.locator('#adminLoginForm button[type="submit"],#adminLoginForm button.btn-brand').first.click()
                            expect(p.locator("#adminModal")).to_be_visible(timeout=20000)
                        check(f"Superadmin sign-in {w}",login)
                        keys=p.locator(".admin-nav[data-admin-tab]").evaluate_all("(nodes)=>nodes.map(n=>n.dataset.adminTab)")
                        for key in keys:
                            def panel(key=key):
                                nav=p.locator('.admin-nav[data-admin-tab="'+key+'"]')
                                if nav.is_visible(): nav.click()
                                else: p.locator("#adminJump").select_option(key)
                                expect(p.locator("#admin-"+key)).to_be_visible()
                                width(p)
                            check(f"Admin navigation {key} {w}",panel)
                        if w==1440:
                            def studio():
                                panel("branding")
                                expect(p.locator("#themePublish")).to_be_enabled(timeout=6000)
                                for size in ("390","768","1440"):
                                    p.select_option("#themeWidth",size)
                                    expect(p.locator("#appearanceStudio iframe")).to_have_css("width",size+"px")
                            check("Theme preview sizes",studio)
                            for version,preset in enumerate(("signature","luxury","nature","minimal"),1):
                                def publish():
                                    p.locator('[data-preset="'+preset+'"]').click(timeout=3000)
                                    if preset=="signature": p.locator("#themePrimary").fill("#ad4210")
                                    p.locator("#themePublish").click(timeout=3000)
                                    expect(p.locator("#themeFeedback")).to_contain_text("Version "+str(version)+".")
                                check("Publish "+preset,publish)
                                for view in (320,390,430,768,1024,1440):
                                    def verify():
                                        session=context(browser,view)
                                        try:
                                            page=session.new_page()
                                            def capture(label):
                                                expect(page.locator("html")).to_have_attribute("data-appearance",preset,timeout=2500)
                                                width(page)
                                                if os.environ.get("RI_SCREENSHOT_DIR"):
                                                    page.screenshot(path=Path(os.environ["RI_SCREENSHOT_DIR"])/f"{preset}-{view}-{label}.png")
                                            page.goto(SITE+"/")
                                            expect(page.locator("#destinationSearch")).to_be_visible()
                                            expect(page.locator("#home [data-hotel-discovery-link]")).to_be_visible()
                                            capture("home")
                                            if view==1440:
                                                expect(page.locator("#accountButton")).to_be_visible()
                                                assert page.locator("#accountButton").evaluate("(n)=>getComputedStyle(n).color !== getComputedStyle(n).backgroundColor")
                                            open_guide(page,d)
                                            tab(page,"overview",False)
                                            expect(page.locator('link[rel="canonical"]')).to_have_attribute("href","https://roamingiq.in/?guide="+d)
                                            capture("overview")
                                            tab(page,"attractions",True)
                                            tab(page,"budget",False)
                                            capture("budget")
                                            page.goto(SITE+"/hotels/?q=Pune")
                                            expect(page.locator("#hotel-access-label")).to_have_text("FREE HOTEL FINDER · INDIA")
                                            expect(page.locator("#hotel-status")).not_to_contain_text("Sign in")
                                            capture("hotels")
                                        finally:
                                            session.close()
                                    check(f"Theme {preset} discovery, access and layout {view}",verify)
                            def restore():
                                p.locator("#themeRestore").click(timeout=3000)
                                expect(p.locator("html")).to_have_attribute("data-appearance","nature")
                            check("Theme restore",restore)
                            keys = ("sankranti","carnival","holi","baisakhi","maharashtra","yoga",
                                    "ratha","freedom","ganesh","diwali","pushkar","christmas")
                            focuses = ("packages","activities","hotels","planner","passes","ads","balanced")
                            selectors = ("#trips","#travel-services","section[data-hotel-discovery-link]",
                                         "#ai-planner","#itinerary-plans",'[data-ad-slot="home"]',None)
                            for i,season in enumerate(keys):
                                focus = focuses[i % len(focuses)]
                                def campaign():
                                    p.locator('[data-preset="'+season+'"]').click(timeout=3500)
                                    p.select_option("#themeFocus", focus)
                                    frame=p.frame_locator("#appearanceStudio iframe")
                                    expect(frame.locator("html")).to_have_attribute("data-focus",focus)
                                    expect(frame.locator("#hotelLinkPending")).to_have_count(0)
                                    expect(frame.locator("#home [data-hotel-discovery-link]")).to_be_visible()
                                    p.locator("#themePublish").click(timeout=3500)
                                    expect(p.locator("#themeFeedback")).to_contain_text("Version "+str(6+i)+".")
                                    session=context(browser,390)
                                    try:
                                        page=session.new_page()
                                        page.goto(SITE+"/")
                                        expect(page.locator("html")).to_have_attribute("data-appearance",season)
                                        expect(page.locator("html")).to_have_attribute("data-focus",focus)
                                        expect(page.locator("#home .light-eyebrow svg")).to_be_visible()
                                        expect(page.locator("#home [data-hotel-discovery-link]")).to_be_visible()
                                        expect(page.locator("#home input[type=search]")).to_have_count(1)
                                        expect(page.locator('[data-ad-slot]:visible')).to_have_count(0)
                                        target=selectors[i % len(focuses)]
                                        if target:
                                            expect(page.locator("main>"+target+" + .trust-strip")).to_have_count(1)
                                        for size in (320,390,430,768,1024,1440):
                                            page.set_viewport_size({"width":size,"height":900})
                                            width(page)
                                            if size==390 and os.environ.get("RI_SCREENSHOT_DIR"):
                                                page.screenshot(path=Path(os.environ["RI_SCREENSHOT_DIR"])/f"festival-{season}.png")
                                    finally:
                                        session.close()
                                check(f"Festival {season} and {focus}",campaign)
                            def off():
                                request("PUT","/admin/branding",a,json={"website_hotel_discovery_enabled":False})
                                p.select_option("#themeFocus","hotels")
                                p.locator("#themePublish").click(timeout=3500)
                                expect(p.locator("#themeFeedback")).to_contain_text("Version 18.")
                                with context(browser,320) as visitor:
                                    page=visitor.new_page()
                                    page.goto(SITE+"/")
                                    expect(page.locator("html")).to_have_attribute("data-focus","hotels")
                                    expect(page.locator("#home [data-hotel-discovery-link]")).to_be_hidden()
                                    expect(page.locator("section[data-hotel-discovery-link]")).to_be_hidden()
                                    expect(page.locator('#home a[href="#trips"]')).to_be_visible()
                            check("Hotels focus respects disabled discovery",off)
                        c.close()
                    browser.close()
            finally:
                proc.terminate()
                try: proc.wait(timeout=10)
                except subprocess.TimeoutExpired: proc.kill()
                http.shutdown()
                OUT.write_text(json.dumps(results,indent=2))
    failed=[r for r in results if r["status"]=="FAIL"]
    print(f"Browser verification: {len(results)-len(failed)} passed, {len(failed)} failed")
    if failed or not results: sys.exit(1)

if __name__=="__main__":
    main()
