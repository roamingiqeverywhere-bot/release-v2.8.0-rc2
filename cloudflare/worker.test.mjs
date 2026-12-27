import test from "node:test";
import assert from "node:assert/strict";
import worker, { validateUpstreamBaseUrl } from "./worker.ts";

test("validateUpstreamBaseUrl rejects secrets, DB URIs, placeholders, http, loopback and strips /api/v1", () => {
  assert.equal(validateUpstreamBaseUrl("").valid, false);
  assert.equal(validateUpstreamBaseUrl("AIzaSyFakeGoogleKey1234567890").valid, false);
  assert.equal(validateUpstreamBaseUrl("postgresql://user:pass@host/db").valid, false);
  assert.equal(validateUpstreamBaseUrl("eyJhbGciOiJIUzI1NiJ9.a.b").valid, false);
  assert.equal(validateUpstreamBaseUrl("cf_secret_token_123").valid, false);
  assert.equal(validateUpstreamBaseUrl("http://127.0.0.1:8080").valid, false);
  assert.equal(validateUpstreamBaseUrl("https://localhost:8080").valid, false);
  assert.equal(validateUpstreamBaseUrl("https://roamingiq.example.com").valid, false);
  assert.equal(validateUpstreamBaseUrl("https://workers.dev").valid, false);
  assert.equal(validateUpstreamBaseUrl("https://api.roamingiq.in/api/v1/").normalized, "https://api.roamingiq.in");
});

test("CORS OPTIONS preflight returns 204 with Access-Control-Allow headers", async () => {
  const resp = await worker.fetch(
    new Request("https://gateway.test.workers.dev/api/v1/auth/login", { method: "OPTIONS" }),
    { ENVIRONMENT: "production" }
  );
  assert.equal(resp.status, 204);
  assert.equal(resp.headers.get("Access-Control-Allow-Origin"), "*");
  assert.match(resp.headers.get("Access-Control-Allow-Methods") || "", /POST/);
});

test("Missing or invalid UPSTREAM_API_BASE returns 503 and never reports ready/healthy", async () => {
  const env = { ENVIRONMENT: "production", UPSTREAM_API_BASE: "AIzaSyCorruptedSecret" };
  const healthResp = await worker.fetch(new Request("https://gateway.test.workers.dev/api/v1/health"), env);
  assert.equal(healthResp.status, 503);
  const healthJson = await healthResp.json();
  assert.equal(healthJson.upstream_configured, false);
  assert.equal(healthJson.ready, false);
  assert.equal(healthJson.status, "degraded_missing_upstream");

  const readyResp = await worker.fetch(new Request("https://gateway.test.workers.dev/ready"), env);
  assert.equal(readyResp.status, 503);
  const readyJson = await readyResp.json();
  assert.equal(readyJson.ready, false);
});

test("edge=1 probe distinguishes worker online from unchecked FastAPI", async () => {
  const env = { ENVIRONMENT: "production", UPSTREAM_API_BASE: "https://origin.roamingiq.in" };
  const resp = await worker.fetch(new Request("https://gateway.test.workers.dev/api/v1/health?edge=1"), env);
  assert.equal(resp.status, 200);
  const data = await resp.json();
  assert.equal(data.worker_status, "online");
  assert.equal(data.upstream_status, "unchecked");
  assert.equal(data.fastapi_checked, false);
  assert.equal(data.ready, false);

  const readyEdge = await worker.fetch(new Request("https://gateway.test.workers.dev/api/v1/ready?edge=1"), env);
  assert.equal(readyEdge.status, 503);
});

test("Forwards valid requests without /api/v1 duplication, sanitizes env headers, and blocks demo writes / unauth admin", async () => {
  const originalFetch = globalThis.fetch;
  let capturedUrl = "";
  let capturedHeaders = null;

  globalThis.fetch = async (req) => {
    capturedUrl = req.url;
    capturedHeaders = req.headers;
    return new Response(JSON.stringify({ status: "ok", ready: true }), {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  };

  try {
    const prodEnv = { ENVIRONMENT: "production", UPSTREAM_API_BASE: "https://tunnel.roamingiq.in/api/v1" };
    const resp = await worker.fetch(
      new Request("https://gateway.test.workers.dev/api/v1/api/v1/auth/login?src=app", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-App-Environment": "demo",
          "X-Environment": "demo",
        },
        body: JSON.stringify({ email: "a@b.com", password: "secret" }),
      }),
      prodEnv
    );
    assert.equal(resp.status, 200);
    assert.equal(capturedUrl, "https://tunnel.roamingiq.in/api/v1/auth/login?src=app");
    assert.equal(capturedHeaders.get("X-App-Environment"), null);
    assert.equal(capturedHeaders.get("X-Environment"), null);
    assert.equal(capturedHeaders.get("X-Verified-Environment"), "production");
    assert.equal(resp.headers.get("Access-Control-Allow-Origin"), "*");

    const demoBlocked = await worker.fetch(
      new Request("https://gateway.test.workers.dev/api/v1/bookings", { method: "POST", body: "{}" }),
      { ENVIRONMENT: "demo", UPSTREAM_API_BASE: "https://tunnel.roamingiq.in" }
    );
    assert.equal(demoBlocked.status, 403);

    const adminUnauth = await worker.fetch(
      new Request("https://gateway.test.workers.dev/api/v1/admin/status"),
      prodEnv
    );
    assert.equal(adminUnauth.status, 401);
    for(const [method,path,expected] of [
      ["GET","admin/services/public",200],["GET","admin/branding/public",200],
      ["PUT","admin/services/public",401],["GET","admin/services/public/other",401],
      ["POST","operators/applications",200],["GET","operators/applications",401],
      ["GET","operators/admin/applications",401],["POST","operators/applications/approve",401]
    ]){
      const r=await worker.fetch(new Request("https://gateway.test.workers.dev/api/v1/"+path,{method}),prodEnv);
      assert.equal(r.status,expected,method+" "+path);
    }
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("Upstream network failure returns 502 and AbortError returns 504", async () => {
  const originalFetch = globalThis.fetch;
  const prodEnv = { ENVIRONMENT: "production", UPSTREAM_API_BASE: "https://tunnel.roamingiq.in" };

  try {
    globalThis.fetch = async () => {
      throw new Error("DNS/ECONNREFUSED");
    };
    const r502 = await worker.fetch(new Request("https://gateway.test.workers.dev/api/v1/health"), prodEnv);
    assert.equal(r502.status, 502);
    const j502 = await r502.json();
    assert.equal(j502.status, "UPSTREAM_UNREACHABLE");
    assert.equal(j502.ready, false);

    globalThis.fetch = async () => {
      const err = new Error("Aborted");
      err.name = "AbortError";
      throw err;
    };
    const r504 = await worker.fetch(new Request("https://gateway.test.workers.dev/api/v1/health"), prodEnv);
    assert.equal(r504.status, 504);
    const j504 = await r504.json();
    assert.equal(j504.status, "GATEWAY_TIMEOUT");
  } finally {
    globalThis.fetch = originalFetch;
  }
});

test("public search and guide exclude paid plans and unverifiable pins",async()=>{
 const original=globalThis.fetch;
 const guide={day_itinerary:[{title:"Premium"}],description:"public"};
 const env={ENVIRONMENT:"production",UPSTREAM_API_BASE:"https://api.roamingiq.in"};
 try{
  for(const [path,body] of [
   ["guides/public/goa",{guide,destination:{guide}}],
   ["places/search?q=abc",{results:[{type:"attraction",latitude:18,longitude:73,details:{},guide,destination:{guide}}]}]
  ]){
   globalThis.fetch=async()=>Response.json(body);
   const resp=await worker.fetch(new Request("https://gateway.test.workers.dev/api/v1/destinations/"+path),env);
   const data=await resp.json();
   assert.equal(resp.status,200);
   assert.doesNotMatch(JSON.stringify(data),/Premium|day_itinerary/);
   if(data.results)assert.equal(data.results[0].latitude,null);
   else assert.equal(data.guide.description,"public");
  }
 }finally{globalThis.fetch=original}
});

test("only anonymous web catalogue pages share the edge cache",async()=>{
 const original=globalThis.fetch,previous=globalThis.caches;
 const env={ENVIRONMENT:"production",UPSTREAM_API_BASE:"https://api.roamingiq.in"};
 const url="https://gateway.test.workers.dev/api/v1/destinations/catalog?page=1&limit=100&view=web";
 let calls=0,stored;
 globalThis.caches={default:{match:async()=>stored?.clone(),put:async(k,v)=>{stored=v}}};
 try{
  globalThis.fetch=async()=>{calls++;return Response.json({destinations:[{name:"Goa",id:"goa",guide:{day_itinerary:["paid"]}}]})};
  const ctx={waitUntil:()=>{}};
  for(let i=0;i<2;i++){
   const body=await (await worker.fetch(new Request(url),env,ctx)).json();
   assert.deepEqual(body.destinations,[{name:"Goa",id:"goa"}]);
  }
  assert.equal(calls,1);
  await worker.fetch(new Request(url,{headers:{Authorization:"Bearer fixture"}}),env,ctx);
  await worker.fetch(new Request(url+"&search=Goa"),env,ctx);
  assert.equal(calls,3);
 }finally{globalThis.fetch=original;globalThis.caches=previous}
});
