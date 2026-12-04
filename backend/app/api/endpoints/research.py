import json
import time
try:
    from fastapi import APIRouter, Depends, HTTPException, Request
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
    def Depends(d=None): return d
    class Request: pass
    class HTTPException(Exception):
        def __init__(self, status_code: int, detail: str = ""):
            self.status_code = status_code
            self.detail = detail
from ...core.config import settings
from ...core.db import cache_get, cache_set, stable_hash, log_usage, rate_limit
from ...core.auth import require_app_key
from ...models.schemas import ResearchChatRequest
from ...services.knowledge_service import search_documents
from ...services.gemini_research import generate_research_answer, GeminiError

router = APIRouter(prefix="/research", tags=["Research AI"])

@router.post("/chat", dependencies=[Depends(require_app_key)])
async def research_chat(body: ResearchChatRequest, request: Request):
    started = time.perf_counter()
    if len(body.query) > settings.MAX_QUERY_CHARS:
        raise HTTPException(status_code=413, detail="Query is too long")
        
    client = request.client.host if request.client else "unknown"
    if not rate_limit(client, settings.MAX_REQUESTS_PER_MINUTE):
        raise HTTPException(status_code=429, detail="Rate limit exceeded; retry shortly")
        
    cache_payload = {
        "query": body.query,
        "research": body.research,
        "language": body.language,
        "history": [m.model_dump() for m in body.history[-settings.MAX_HISTORY_MESSAGES:]],
        "model": settings.GEMINI_MODEL
    }
    key = stable_hash(json.dumps(cache_payload, sort_keys=True, ensure_ascii=False))
    cached = cache_get(key)
    if cached:
        cached["cache_hit"] = True
        log_usage(
            "/api/v1/research/chat",
            "ok",
            body.query,
            True,
            settings.GEMINI_MODEL,
            int((time.perf_counter() - started) * 1000)
        )
        return cached

    docs = search_documents(body.query, 5)
    local_citations = [
        {
            "title": d["title"],
            "url": d.get("source_url"),
            "source_type": d.get("source_type", "local_knowledge"),
            "verified_at": d.get("verified_at")
        }
        for d in docs if d.get("source_url")
    ]

    try:
        if settings.GEMINI_API_KEY:
            result = await generate_research_answer(
                body.query,
                [m.model_dump() for m in body.history],
                body.language,
                body.research
            )
            if docs:
                result["local_knowledge_matches"] = [
                    {
                        "title": d["title"],
                        "excerpt": d["content"][:700],
                        "source_url": d.get("source_url"),
                        "verified_at": d.get("verified_at")
                    }
                    for d in docs
                ]
            result["mode"] = "gemini_grounded" if result["grounded"] else "gemini_without_citations"
        elif docs:
            result = {
                "answer": "I can only answer from RoamingIQ's saved knowledge because Gemini is not configured.\n\n" +
                          "\n\n".join(f"### {d['title']}\n{d['content'][:1200]}" for d in docs) +
                          "\n\nFor current details, configure live research or verify with an official source.",
                "citations": local_citations,
                "search_queries": [],
                "grounded": bool(local_citations),
                "model": None,
                "mode": "local_knowledge_only",
                "local_knowledge_matches": [
                    {
                        "title": d["title"],
                        "excerpt": d["content"][:700],
                        "source_url": d.get("source_url"),
                        "verified_at": d.get("verified_at")
                    }
                    for d in docs
                ]
            }
        else:
            result = {
                "answer": "Research AI is not configured for live research yet. Add GEMINI_API_KEY on the backend or import trusted documents. I will not invent an answer or citations.",
                "citations": [],
                "search_queries": [],
                "grounded": False,
                "model": None,
                "mode": "not_configured",
                "local_knowledge_matches": []
            }

        result["cache_hit"] = False
        cache_set(key, result, settings.RESEARCH_CACHE_TTL_SECONDS)
        log_usage(
            "/api/v1/research/chat",
            "ok",
            body.query,
            False,
            settings.GEMINI_MODEL,
            int((time.perf_counter() - started) * 1000)
        )
        return result
    except GeminiError as exc:
        log_usage(
            "/api/v1/research/chat",
            "provider_error",
            body.query,
            False,
            settings.GEMINI_MODEL,
            int((time.perf_counter() - started) * 1000)
        )
        if docs:
            return {
                "answer": "Live research is unavailable. These are saved knowledge excerpts; verify time-sensitive details.\n\n" +
                          "\n\n".join(f"### {d['title']}\n{d['content'][:1000]}" for d in docs),
                "citations": local_citations,
                "search_queries": [],
                "grounded": bool(local_citations),
                "model": settings.GEMINI_MODEL,
                "mode": "local_fallback",
                "cache_hit": False
            }
        raise HTTPException(status_code=503, detail=str(exc))
