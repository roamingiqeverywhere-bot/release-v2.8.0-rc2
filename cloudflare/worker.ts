/**
 * RoamingIQ 2.1 — Cloudflare Worker API Gateway (Free Tier TypeScript)
 * Stateless edge routing, environment isolation, and authenticated proxy
 * under strict ₹0/month Cloudflare Workers Free Plan constraints.
 */

export interface Env {
  ENVIRONMENT: string;
  UPSTREAM_API_BASE?: string;
  FIRESTORE_DATABASE_ID?: string;
}

type RuntimeEnvironment = "demo" | "preview" | "production";

function resolveAuthoritativeEnvironment(rawEnv?: string): RuntimeEnvironment {
  const normalized = (rawEnv || "production").trim().toLowerCase();
  if (normalized === "demo") return "demo";
  if (normalized === "preview" || normalized === "staging" || normalized === "development") {
    return "preview";
  }
  return "production";
}

function collectionPrefixFor(envName: RuntimeEnvironment): string {
  if (envName === "preview") return "preview_";
  if (envName === "demo") return "demo_readonly_";
  return "";
}

function withCorsHeaders(headers?: HeadersInit): Headers {
  const out = new Headers(headers);
  out.set("Access-Control-Allow-Origin", "*");
  out.set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS, HEAD");
  out.set(
    "Access-Control-Allow-Headers",
    "Content-Type, Authorization, X-App-Key, X-Admin-Key, X-Bank-Signature, X-Idempotency-Key"
  );
  out.set("Access-Control-Max-Age", "86400");
  return out;
}

function jsonResponse(payload: unknown, status: number): Response {
  const headers = withCorsHeaders({ "Content-Type": "application/json" });
  headers.set("X-Edge-Gateway", "cloudflare-workers");
  return new Response(JSON.stringify(payload), { status, headers });
}

export function validateUpstreamBaseUrl(raw?: string): { valid: boolean; normalized: string; reason: string } {
  const trimmed = (raw || "").trim().replace(/\/+$/, "");
  if (!trimmed) {
    return { valid: false, normalized: "", reason: "UPSTREAM_API_BASE is not configured." };
  }
  if (/\s/.test(trimmed)) {
    return { valid: false, normalized: "", reason: "UPSTREAM_API_BASE must not contain whitespace." };
  }
  const lower = trimmed.toLowerCase();
  if (
    /^AIza/i.test(trimmed) ||
    trimmed.startsWith("eyJ") ||
    lower.startsWith("bearer ") ||
    lower.startsWith("postgres://") ||
    lower.startsWith("postgresql://") ||
    /^(sk_|pk_|rk_|rzp_|whsec_|cf_|ghp_)/i.test(trimmed)
  ) {
    return { valid: false, normalized: "", reason: "UPSTREAM_API_BASE contains an API key, token, or database URI instead of an HTTPS URL." };
  }
  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return { valid: false, normalized: "", reason: "UPSTREAM_API_BASE is not a valid URL." };
  }
  const host = parsed.hostname.toLowerCase();
  if (
    parsed.protocol !== "https:" ||
    !host ||
    host === "localhost" ||
    host === "127.0.0.1" ||
    host === "10.0.2.2" ||
    host === "0.0.0.0" ||
    host.endsWith(".invalid") ||
    host.endsWith(".example") ||
    host === "example.com" ||
    host.endsWith(".example.com") ||
    host.endsWith(".example.org") ||
    host.endsWith(".example.net") ||
    host === "workers.dev" ||
    host.includes("your-subdomain")
  ) {
    return { valid: false, normalized: "", reason: "UPSTREAM_API_BASE must be a public https:// tunnel or origin hostname." };
  }
  const cleanPath = parsed.pathname.replace(/\/+$/, "").replace(/\/api\/v1$/i, "");
  return { valid: true, normalized: `${parsed.origin}${cleanPath}`, reason: "" };
}

export default {
  async fetch(request: Request, env: Env, _ctx?: ExecutionContext): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: withCorsHeaders() });
    }

    const url = new URL(request.url);
    const path = url.pathname.replace(/^\/api\/v1\/api\/v1(?=\/|$)/i, "/api/v1") || "/";

    // Never trust client-supplied environment headers as a security boundary
    const sanitizedHeaders = new Headers(request.headers);
    sanitizedHeaders.delete("X-App-Environment");
    sanitizedHeaders.delete("X-Environment");

    const runtimeEnv = resolveAuthoritativeEnvironment(env.ENVIRONMENT);
    const collectionPrefix = collectionPrefixFor(runtimeEnv);
    const writesEnabled = runtimeEnv !== "demo";
    const namedDatabaseId =
      (env.FIRESTORE_DATABASE_ID || "").trim() ||
      "ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40";

    if (namedDatabaseId === "(default)") {
      return jsonResponse(
        {
          status: "BLOCKED",
          detail: "Refusing (default) Firestore database target; named database is required.",
        },
        503
      );
    }

    const upstreamValidation = validateUpstreamBaseUrl(env.UPSTREAM_API_BASE);
    const upstreamBase = upstreamValidation.valid ? upstreamValidation.normalized : "";
    const edgeOnlyProbe = url.searchParams.get("edge") === "1";

    if (path === "/api/v1/environment") {
      return jsonResponse(
        {
          environment: runtimeEnv,
          firestore_database_id: namedDatabaseId,
          collection_prefix: collectionPrefix,
          writes_enabled: writesEnabled,
          // Payment processing is intentionally disabled until secure production release verification.
          real_payments_enabled: false,
          upstream_configured: Boolean(upstreamBase),
        },
        200
      );
    }

    // Edge-only or unconfigured-upstream health & readiness checks never claim FastAPI is healthy
    if (!upstreamBase || edgeOnlyProbe) {
      if (path === "/health" || path === "/api/v1/health") {
        return jsonResponse(
          {
            status: upstreamBase ? "edge_online_upstream_unchecked" : "degraded_missing_upstream",
            worker_status: "online",
            upstream_status: upstreamBase ? "unchecked" : "missing",
            fastapi_checked: false,
            ready: false,
            runtime: "cloudflare-workers",
            environment: runtimeEnv,
            firestore_database_id: namedDatabaseId,
            collection_prefix: collectionPrefix,
            writes_enabled: writesEnabled,
            upstream_configured: Boolean(upstreamBase),
            upstream_error: upstreamBase ? null : upstreamValidation.reason,
            timestamp: Date.now(),
          },
          upstreamBase ? 200 : 503
        );
      }

      if (path === "/ready" || path === "/api/v1/ready") {
        return jsonResponse(
          {
            ready: false,
            worker_status: "online",
            upstream_status: upstreamBase ? "unchecked" : "missing",
            fastapi_checked: false,
            status: upstreamBase ? "NOT_CHECKED_EDGE_ONLY" : "NOT_READY_MISSING_UPSTREAM",
            environment: runtimeEnv,
            firestore_database_id: namedDatabaseId,
            collection_prefix: collectionPrefix,
            writes_enabled: writesEnabled,
            upstream_configured: Boolean(upstreamBase),
            upstream_error: upstreamBase ? null : upstreamValidation.reason,
          },
          503
        );
      }
    }

    // Demo worker runtime strictly refuses state mutations and staff/payment operations
    if (runtimeEnv === "demo" && request.method !== "GET" && request.method !== "HEAD") {
      return jsonResponse(
        {
          detail: "Demo Environment: Write operations and payment mutations are disabled.",
          environment: runtimeEnv,
        },
        403
      );
    }

    // Enforce Bearer auth for staff/operator routes. Only the exact public website methods below are exempt.
    const authHeader = sanitizedHeaders.get("Authorization");
    const isPublicRead = request.method === "GET" && (path === "/api/v1/admin/branding/public" || path === "/api/v1/admin/services/public");
    const isPartnerApplication = request.method === "POST" && path === "/api/v1/operators/applications";
    if (!isPublicRead && !isPartnerApplication && (path.startsWith("/api/v1/admin") || path.startsWith("/api/v1/operator"))) {
      if (!authHeader || !authHeader.startsWith("Bearer ")) {
        return jsonResponse({ detail: "Unauthorized: Bearer token required" }, 401);
      }
    }

    if (!upstreamBase) {
      return jsonResponse(
        {
          status: "BLOCKED",
          worker_status: "online",
          upstream_status: "missing",
          detail:
            "Cloudflare Worker gateway is active, but UPSTREAM_API_BASE is not configured for backend API forwarding.",
          path,
          environment: runtimeEnv,
          collection_prefix: collectionPrefix,
        },
        503
      );
    }

    sanitizedHeaders.set("X-Verified-Environment", runtimeEnv);
    const targetUrl = `${upstreamBase}${path}${url.search}`;
    // The only shared entries are anonymous, fixed public catalogue pages.
    const cacheable = runtimeEnv === "production" && request.method === "GET" &&
      !authHeader && !request.headers.has("Cookie") && !request.headers.has("X-Admin-Key") &&
      path === "/api/v1/destinations/catalog" && /^\?page=(1|2)&limit=100&view=web$/.test(url.search);
    const edge = cacheable && typeof caches !== "undefined" ? caches.default : null;
    if (edge) {
      const hit = await edge.match(request.url).catch(() => null);
      if (hit) return hit;
      // Never forward caller-specific headers into a shared response.
      for (const key of Array.from(sanitizedHeaders.keys())) sanitizedHeaders.delete(key);
      sanitizedHeaders.set("X-Verified-Environment",runtimeEnv);
      sanitizedHeaders.set("Accept","application/json");
    }
    const controller = new AbortController();
    // Allow cold starts and transient Cloud Run startup latency before returning a gateway timeout.
    const timeoutId = setTimeout(() => controller.abort(), 45000);
    try {
      const hasBody = request.method !== "GET" && request.method !== "HEAD" && request.body !== null;
      const upstreamInit: RequestInit & { duplex?: "half" } = {
        method: request.method,
        headers: sanitizedHeaders,
        redirect: "manual",
        signal: controller.signal,
      };
      if (hasBody) {
        upstreamInit.body = request.body;
        upstreamInit.duplex = "half";
      }
      const upstreamResp = await fetch(new Request(targetUrl, upstreamInit));
      const respHeaders = withCorsHeaders(upstreamResp.headers);
      respHeaders.set("X-Edge-Gateway", "cloudflare-workers");
      respHeaders.set("X-Verified-Environment", runtimeEnv);
      if (edge && upstreamResp.status === 200 && !respHeaders.has("set-cookie") &&
          respHeaders.get("content-type")?.includes("application/json")) {
        const data: any = await upstreamResp.json();
        const items = data.destinations;
        if (!Array.isArray(items)) return jsonResponse({detail:"Invalid catalogue"},502);
        const fields = ["id","name","slug","state","country","latitude","longitude",
          "overview","category","cover_image_url","license_attribution"];
        const destinations = items.map((item: Record<string, unknown>) => Object.fromEntries(fields.map(k => [k,item[k]])));
        const response = jsonResponse({destinations,total:data.total,page:data.page,
          limit:data.limit,has_more:data.has_more,status:data.status},200);
        response.headers.set("Cache-Control","public, max-age=30, s-maxage=120");
        _ctx?.waitUntil(edge.put(request.url,response.clone()).catch(() => {}));
        return response;
      }
      // Never forward premium day plans from public endpoints, including older upstream revisions.
      const publicGuide = /^\/api\/v1\/destinations\/guides\/public\/[^/]+\/?$/.test(path);
      const placeSearch = /^\/api\/v1\/destinations\/places\/search\/?$/.test(path);
      if (upstreamResp.status === 200 && (publicGuide || placeSearch)) {
        const data: any = await upstreamResp.json();
        if (publicGuide) {
          if (data.guide) delete data.guide.day_itinerary;
          if (data.destination?.guide) delete data.destination.guide.day_itinerary;
        } else {
          for (const item of data.results || []) {
            delete item.guide;
            delete item.destination;
            if (item.type === "attraction") {
              item.latitude = item.details?.latitude ?? item.details?.lat ?? null;
              item.longitude = item.details?.longitude ?? item.details?.lng ?? null;
            }
          }
        }
        for (const header of ["content-encoding","content-length","etag","content-md5"]) respHeaders.delete(header);
        respHeaders.set("Content-Type","application/json; charset=utf-8");
        respHeaders.set("Cache-Control","private, max-age=60");
        return new Response(JSON.stringify(data), {status:200,headers:respHeaders});
      }
      return new Response(upstreamResp.body, {
        status: upstreamResp.status,
        statusText: upstreamResp.statusText,
        headers: respHeaders,
      });
    } catch (err: unknown) {
      const isTimeout = err instanceof Error && err.name === "AbortError";
      if (isTimeout) {
        return jsonResponse(
          {
            ready: false,
            worker_status: "online",
            upstream_status: "timeout",
            status: "GATEWAY_TIMEOUT",
            detail: "Upstream FastAPI server timed out after 45s.",
            path,
            environment: runtimeEnv,
          },
          504
        );
      }
      const headers502 = withCorsHeaders({ "Content-Type": "application/json" });
      headers502.set("X-Edge-Gateway", "cloudflare-workers");
      return new Response(
        JSON.stringify({
          ready: false,
          worker_status: "online",
          upstream_status: "unreachable",
          status: "UPSTREAM_UNREACHABLE",
          detail: "Cloudflare Worker gateway could not reach the upstream FastAPI server.",
          path,
          environment: runtimeEnv,
        }),
        { status: 502, headers: headers502 }
      );
    } finally {
      clearTimeout(timeoutId);
    }
  },
};
