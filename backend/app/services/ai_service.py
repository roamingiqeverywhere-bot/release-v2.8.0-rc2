import re
import hashlib
import json
import logging
import urllib.request
import urllib.error
from typing import Dict, Any, List, Optional
from ..core.config import settings
from ..core.cache import cache
from .itinerary_service import itinerary_service
from .destination_service import destination_service

logger = logging.getLogger("roamingiq.ai")

AI_DEFAULTS = {
    "enabled": True, "primary_provider": "openai", "fallback_provider": "gemini",
    "openai_model": getattr(settings, "OPENAI_MODEL", "") or "gpt-6-luna", "gemini_model": "gemini-1.5-flash",
    "temperature": 0.3, "max_output_tokens": 1200,
    "system_instructions": "You are RoamingIQ's travel assistant. Ground package names, prices, availability, and booking status in current backend data. Never invent inventory or confirm payments. Ask concise clarifying questions when essential details are missing."
}

def _ai_runtime_config() -> Dict[str, Any]:
    cfg = dict(AI_DEFAULTS)
    try:
        from ..core.db import connect
        with connect() as conn:
            row = conn.execute("SELECT value_json FROM platform_settings WHERE key='ai_assistant_config'").fetchone()
        if row and row["value_json"]:
            saved = json.loads(row["value_json"])
            if isinstance(saved, dict):
                cfg.update({k: v for k, v in saved.items() if k in AI_DEFAULTS})
    except Exception as exc:
        logger.warning("Could not load admin AI settings; using safe defaults: %s", type(exc).__name__)
    return cfg

def _chat_cache_key(
    message: str,
    user_id: str,
    preferences: Dict[str, Any],
    ai_config: Dict[str, Any],
    *,
    openai_configured: bool,
    gemini_configured: bool,
) -> str:
    """Build a cache key scoped to the exact request, user, config and provider readiness."""
    config_context = {
        "settings": ai_config,
        # A newly provisioned/rotated provider credential must invalidate local fallback answers.
        # Store only readiness booleans, never credential values.
        "provider_readiness": {
            "openai": bool(openai_configured),
            "gemini": bool(gemini_configured),
        },
    }
    config_fingerprint = hashlib.sha256(
        json.dumps(config_context, sort_keys=True, ensure_ascii=False, default=str).encode("utf-8")
    ).hexdigest()[:12]
    request_context = {
        "message": str(message or "").strip(),
        "user_id": str(user_id or "anon"),
        "preferences": preferences,
    }
    request_fingerprint = hashlib.sha256(
        json.dumps(request_context, sort_keys=True, ensure_ascii=False, default=str).encode("utf-8")
    ).hexdigest()[:16]
    return f"chat_{request_fingerprint}_{config_fingerprint}"


def _call_openai_grounded(prompt: str, config: Dict[str, Any]) -> Dict[str, Any]:
    api_key = (getattr(settings, "OPENAI_API_KEY", "") or "").strip()
    if not api_key:
        raise RuntimeError("OPENAI_API_KEY is not configured")
    body = {
        "model": config.get("openai_model") or getattr(settings, "OPENAI_MODEL", "gpt-6-luna"),
        "messages": [
            {"role": "system", "content": str(config.get("system_instructions") or AI_DEFAULTS["system_instructions"])},
            {"role": "user", "content": prompt},
        ],
        "max_completion_tokens": max(128, min(8192, int(config.get("max_output_tokens", 1200)))),
        "store": False,
    }
    if str(body["model"]).startswith(("gpt-6", "gpt-5")):
        body["reasoning_effort"] = "low"
    elif not str(body["model"]).startswith(("o1", "o3", "o4")):
        body["temperature"] = float(config.get("temperature", 0.3))
    req = urllib.request.Request(
        "https://api.openai.com/v1/chat/completions",
        data=json.dumps(body).encode("utf-8"),
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=30) as response:
            data = json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        # Never include provider response bodies or secrets in user-facing errors.
        raise RuntimeError(f"OpenAI request failed (HTTP {exc.code})") from exc
    choices = data.get("choices") or []
    answer = ((choices[0].get("message") or {}).get("content") or "").strip() if choices else ""
    if not answer:
        raise RuntimeError("OpenAI returned no answer")
    return {"answer": answer, "model": body["model"]}

class TravelAiIntelligenceService:
    """
    Travel intelligence engine:
    Extracts intent & preferences, retrieves destination knowledge, binds real inventory,
    invokes Gemini with backend-only API integration when configured, and falls back to
    structured deterministic rules when offline or when the AI provider is unavailable.
    """

    def extract_intent(self, text: str, current: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        prefs = current.copy() if current else {
            "origin": "Pune",
            "destination": "Goa",
            "start_date": "2026-11-28",
            "duration_days": 3,
            "budget_inr": 7500,
            "travellers_count": 2,
            "group_type": "Friends",
            "interests": ["Beach", "Relaxation"],
            "accommodation_type": "Resort",
            "activity_intensity": "Moderate"
        }
        lower = text.lower()

        # Destination extraction
        known = ["goa", "gokarna", "hampi", "manali", "kashmir", "udaipur", "pune", "mumbai", "jaipur"]
        for k in known:
            if k in lower:
                prefs["destination"] = k.title()
                break

        # Origin extraction
        orig_match = re.search(r'\b(?:from|leaving|departing)\s+([A-Za-z]+)\b', text, re.IGNORECASE)
        if orig_match:
            cand = orig_match.group(1).title()
            if len(cand) > 2 and cand.lower() not in ["pax", "people"]:
                prefs["origin"] = cand

        # Duration extraction
        dur_match = re.search(r'(\d+)\s*(?:day|days|d\b)', lower)
        if dur_match:
            prefs["duration_days"] = min(14, max(1, int(dur_match.group(1))))
        elif "weekend" in lower:
            prefs["duration_days"] = 2

        # Budget extraction
        b_match_k = re.search(r'(?:₹|inr|budget|under|below|for)\s*(\d{1,2})k\b', lower)
        if b_match_k:
            prefs["budget_inr"] = int(b_match_k.group(1)) * 1000
        else:
            b_match_full = re.search(r'(?:₹|inr|budget|under|below|around)\s*(\d{3,6})\b', lower)
            if b_match_full:
                prefs["budget_inr"] = int(b_match_full.group(1))

        # Travellers & Group Type
        pax_match = re.search(r'(\d+)\s*(?:people|person|persons|traveller|travellers|pax|friends|adults)', lower)
        if pax_match:
            prefs["travellers_count"] = max(1, min(12, int(pax_match.group(1))))

        if "solo" in lower:
            prefs["travellers_count"] = 1
            prefs["group_type"] = "Solo"
        elif "couple" in lower or "romantic" in lower:
            prefs["travellers_count"] = 2
            prefs["group_type"] = "Couple"
        elif "family" in lower:
            prefs["group_type"] = "Family"
            prefs["travellers_count"] = max(3, prefs["travellers_count"])
        elif "friends" in lower:
            prefs["group_type"] = "Friends"

        # Interests
        interests = list(prefs.get("interests", []))
        if any(w in lower for w in ["beach", "sea", "ocean", "coastal"]) and "Beach" not in interests:
            interests.append("Beach")
        if any(w in lower for w in ["party", "nightlife", "club", "pub"]) and "Nightlife" not in interests:
            interests.append("Nightlife")
        if any(w in lower for w in ["adventure", "water sports", "scuba", "trek", "hike"]) and "Adventure" not in interests:
            interests.append("Adventure")
        if any(w in lower for w in ["temple", "ruins", "heritage", "fort", "history"]) and "Heritage" not in interests:
            interests.append("Heritage")
        if any(w in lower for w in ["mountain", "hills", "valley", "nature"]) and "Nature" not in interests:
            interests.append("Nature")
        prefs["interests"] = interests if interests else ["Beach", "Relaxation"]

        # Accommodation
        if any(w in lower for w in ["hostel", "dorm", "backpacker"]):
            prefs["accommodation_type"] = "Hostel"
        elif any(w in lower for w in ["resort", "luxury", "pool"]):
            prefs["accommodation_type"] = "Resort"
        elif any(w in lower for w in ["villa"]):
            prefs["accommodation_type"] = "Villa"
        elif any(w in lower for w in ["hotel", "room"]):
            prefs["accommodation_type"] = "Hotel"

        return prefs

    def find_missing_information(self, text: str, prefs: Dict[str, Any]) -> List[str]:
        missing = []
        lower = text.lower()
        if not any(k in lower for k in ["goa", "gokarna", "hampi", "manali", "kashmir", "udaipur", "to", "in"]):
            missing.append("Destination (e.g. Goa, Gokarna, Hampi)")
        if not re.search(r'\d+\s*(?:day|days|d\b|night|weekend)', lower) and len(text.split()) <= 4:
            missing.append("Duration (e.g. 3 Days)")
        if not re.search(r'(?:₹|inr|budget|k\b|\d{4})', lower) and len(text.split()) <= 4:
            missing.append("Budget per person (e.g. ₹7,500)")
        if not re.search(r'\d+\s*(?:people|pax|traveller|couple|solo|family|friends)', lower) and len(text.split()) <= 4:
            missing.append("Number of travellers (e.g. 2 travellers)")
        return missing

    def _build_grounded_prompt(
        self,
        message: str,
        prefs: Dict[str, Any],
        plan: Dict[str, Any],
        rag: Dict[str, Any],
    ) -> str:
        docs = rag.get("knowledge_documents", [])[:4]
        catalog = rag.get("catalog_matches", {})
        doc_snippets = "\n".join(
            f"- [{d.get('title', 'Guide')} | {d.get('region', '')}]: {str(d.get('content', ''))[:400]}"
            for d in docs
        ) or "No verified knowledge base documents matched."
        catalog_lines = []
        for d in catalog.get("destinations", [])[:3]:
            catalog_lines.append(f"Destination: {d.get('name')} ({d.get('state', '')}) - Best: {d.get('best_seasons', '')}")
        for p in catalog.get("packages", [])[:3]:
            catalog_lines.append(f"Package: {p.get('title')} - ₹{p.get('price_inr')} ({p.get('duration_days')} days)")
        for s in catalog.get("stays", [])[:3]:
            catalog_lines.append(f"Stay: {s.get('name')} ({s.get('location', '')}) - ₹{s.get('price_per_night_inr')}/night")
        for a in catalog.get("activities", [])[:3]:
            catalog_lines.append(f"Activity: {a.get('title')} - ₹{a.get('price_inr')}")
        catalog_summary = "\n".join(catalog_lines) or "No published inventory records matched."

        return (
            f"User travel request: {message}\n"
            f"Parsed preferences: destination={prefs.get('destination')}, duration_days={prefs.get('duration_days')}, "
            f"budget_inr={prefs.get('budget_inr')}, travellers={prefs.get('travellers_count')}, style={prefs.get('group_type')}.\n"
            f"Estimated itinerary cost: ₹{plan['budget_breakdown']['total_estimated_cost_inr']:,}.\n\n"
            f"Verified RoamingIQ Knowledge Base Context:\n{doc_snippets}\n\n"
            f"Published RoamingIQ Catalog:\n{catalog_summary}\n\n"
            f"Write a concise, helpful, grounded response (4-6 bullet points max). "
            f"Only cite prices/packages present in the catalog above; do not fabricate live availability or bookings."
        )

    def _build_local_fallback_response(
        self,
        message: str,
        prefs: Dict[str, Any],
        plan: Dict[str, Any],
        rag: Dict[str, Any],
        fallback_reason: str = "GEMINI_UNCONFIGURED",
    ) -> Dict[str, Any]:
        citations = rag.get("citations", [])
        catalog_matches = rag.get("catalog_matches", {})
        live_dest_count = len(catalog_matches.get("destinations", []))
        live_pkg_count = len(catalog_matches.get("packages", []))
        live_act_count = len(catalog_matches.get("activities", []))
        live_stay_count = len(catalog_matches.get("stays", []))
        has_live_grounding = bool(rag.get("grounded"))

        grounding_line = (
            f"• **Verified Knowledge & Live Catalog:** Grounded in {len(citations)} verified guide(s), "
            f"{live_dest_count} destination(s), {live_pkg_count} published package(s), "
            f"{live_act_count} activity(ies), and {live_stay_count} stay(s) from the RoamingIQ database."
            if has_live_grounding
            else "• **Catalog Notice:** No verified packages or knowledge guides are published yet for this destination in the live database. Showing a structured draft estimate — contact RoamingIQ Support or submit a Custom Trip Request for verified pricing."
        )

        intro = (
            f"Here is your personalized {prefs.get('duration_days', 3)}-Day itinerary for **{prefs.get('destination', 'Goa')}**!\n\n"
            f"• **Travel Style:** {prefs.get('group_type', 'Friends')} ({', '.join(prefs.get('interests', ['Beach', 'Relaxation']))})\n"
            f"• **Budget Status:** ₹{plan['budget_breakdown']['total_estimated_cost_inr']:,} "
            f"({'⚠️ Over budget' if plan['budget_breakdown']['is_over_budget'] else '✓ Within budget'})\n"
            f"{grounding_line}"
        )

        return {
            "message_id": f"msg_{abs(hash(message)) % 100000}",
            "text": intro,
            "preferences": prefs,
            "missing_details": [],
            "suggested_prompts": [
                "Save itinerary to My Trips",
                "Show me cheaper stay options",
                "Add water sports activity",
                "Regenerate itinerary"
            ],
            "generated_plan": plan,
            "grounded_sources": citations,
            "catalog_matches": catalog_matches,
            "rag_grounded": has_live_grounding,
            "retrieval_errors": rag.get("retrieval_errors", []),
            "ai_mode": "local_fallback",
            "fallback_reason": fallback_reason,
            "provider": "LOCAL_POSTGRES_RAG_FALLBACK",
            "is_cached": False,
        }

    async def generate_chat_response_async(
        self,
        message: str,
        current_prefs: Optional[Dict[str, Any]] = None,
        user_id: str = "anon",
    ) -> Dict[str, Any]:
        prefs = self.extract_intent(message, current_prefs)
        missing = self.find_missing_information(message, prefs)

        ai_config = _ai_runtime_config()
        openai_configured = bool((getattr(settings, "OPENAI_API_KEY", "") or "").strip())
        gemini_configured = bool((settings.GEMINI_API_KEY or "").strip())
        if not ai_config.get("enabled", True):
            ai_config["primary_provider"] = "local"
        cache_key = _chat_cache_key(
            message, user_id, prefs, ai_config,
            openai_configured=openai_configured,
            gemini_configured=gemini_configured,
        )
        cached = cache.get(cache_key)
        if cached:
            out = dict(cached)
            out["is_cached"] = True
            return out

        lower = message.lower()
        is_direct_plan_request = any(w in lower for w in ["plan", "itinerary", "trip", "schedule", "book"]) or len(message.split()) > 5

        if missing and not is_direct_plan_request:
            reply_text = f"I'm excited to help you plan your journey to {prefs['destination']}! To tailor the ideal experience, could you share:\n\n• " + "\n• ".join(missing)
            return {
                "message_id": f"msg_{abs(hash(message)) % 100000}",
                "text": reply_text,
                "preferences": prefs,
                "missing_details": missing,
                "suggested_prompts": [
                    f"3 Days in {prefs['destination']} under ₹7,000",
                    f"Solo trip to {prefs['destination']}",
                    f"Couple getaway to {prefs['destination']}"
                ],
                "generated_plan": None,
                "ai_mode": "deterministic_clarification",
                "provider": "DETERMINISTIC_RULES",
                "is_cached": False,
            }

        from .knowledge_service import knowledge_service
        rag = knowledge_service.retrieve_grounded_context(
            query=message,
            destination=prefs.get("destination"),
            limit=5,
            user_id=user_id,
        )
        plan = itinerary_service.generate_plan(prefs)
        res = self._build_local_fallback_response(
            message=message,
            prefs=prefs,
            plan=plan,
            rag=rag,
            fallback_reason="GEMINI_UNCONFIGURED" if not gemini_configured else "GEMINI_FALLBACK",
        )

        if ai_config.get("enabled", True):
            grounded_prompt = self._build_grounded_prompt(message, prefs, plan, rag)
            providers = [ai_config.get("primary_provider", "openai"), ai_config.get("fallback_provider", "gemini")]
            # Never call the same provider twice; local RAG is the final safe fallback.
            tried = set()
            for provider in providers:
                if provider in tried or provider == "local":
                    continue
                tried.add(provider)
                try:
                    if provider == "openai":
                        # Missing credentials are a provider-readiness state, not a transport error.
                        if not openai_configured:
                            logger.info("OpenAI provider skipped: credential is not configured")
                            continue
                        llm_res = _call_openai_grounded(grounded_prompt, ai_config)
                    elif provider == "gemini":
                        if not gemini_configured:
                            logger.info("Gemini provider skipped: credential is not configured")
                            res["fallback_reason"] = "GEMINI_UNCONFIGURED"
                            continue
                        from .gemini_research import generate_research_answer
                        llm_res = await generate_research_answer(
                            query=grounded_prompt, history=[], language="auto", use_search=False,
                            model=ai_config.get("gemini_model"),
                            temperature=float(ai_config.get("temperature", 0.3)),
                            max_output_tokens=int(ai_config.get("max_output_tokens", 1200)),
                            system_instructions=str(ai_config.get("system_instructions") or AI_DEFAULTS["system_instructions"]),
                        )
                    else:
                        continue
                    answer_text = (llm_res.get("answer") or "").strip()
                    if answer_text:
                        res["text"] = answer_text
                        res["provider"] = f"{provider.upper()}_POSTGRES_RAG"
                        res["ai_mode"] = f"{provider}_grounded"
                        res["fallback_reason"] = None if provider == providers[0] else f"PRIMARY_{providers[0].upper()}_UNAVAILABLE"
                        res["model"] = llm_res.get("model", ai_config.get(f"{provider}_model"))
                        break
                except Exception as exc:
                    logger.warning("%s chat synthesis failed; trying configured fallback: %s", provider, type(exc).__name__)
                    res["fallback_reason"] = f"{provider.upper()}_ERROR:{type(exc).__name__}"

        cache.set(cache_key, res, ttl=settings.CACHE_TTL_SECONDS)
        return res

    def generate_chat_response(
        self,
        message: str,
        current_prefs: Optional[Dict[str, Any]] = None,
        user_id: str = "anon",
    ) -> Dict[str, Any]:
        """Synchronous chat response path using grounded RAG + honest local fallback attribution."""
        prefs = self.extract_intent(message, current_prefs)
        missing = self.find_missing_information(message, prefs)

        ai_config = _ai_runtime_config()
        if not ai_config.get("enabled", True):
            ai_config["primary_provider"] = "local"
        cache_key = "sync_" + _chat_cache_key(
            message, user_id, prefs, ai_config,
            openai_configured=bool((getattr(settings, "OPENAI_API_KEY", "") or "").strip()),
            gemini_configured=bool((settings.GEMINI_API_KEY or "").strip()),
        )
        cached = cache.get(cache_key)
        if cached:
            out = dict(cached)
            out["is_cached"] = True
            return out

        lower = message.lower()
        is_direct_plan_request = any(w in lower for w in ["plan", "itinerary", "trip", "schedule", "book"]) or len(message.split()) > 5

        if missing and not is_direct_plan_request:
            reply_text = f"I'm excited to help you plan your journey to {prefs['destination']}! To tailor the ideal experience, could you share:\n\n• " + "\n• ".join(missing)
            return {
                "message_id": f"msg_{abs(hash(message)) % 100000}",
                "text": reply_text,
                "preferences": prefs,
                "missing_details": missing,
                "suggested_prompts": [
                    f"3 Days in {prefs['destination']} under ₹7,000",
                    f"Solo trip to {prefs['destination']}",
                    f"Couple getaway to {prefs['destination']}"
                ],
                "generated_plan": None,
                "ai_mode": "deterministic_clarification",
                "provider": "DETERMINISTIC_RULES",
                "is_cached": False,
            }

        from .knowledge_service import knowledge_service
        rag = knowledge_service.retrieve_grounded_context(
            query=message,
            destination=prefs.get("destination"),
            limit=5,
            user_id=user_id,
        )
        plan = itinerary_service.generate_plan(prefs)
        res = self._build_local_fallback_response(
            message=message,
            prefs=prefs,
            plan=plan,
            rag=rag,
            fallback_reason="SYNC_LOCAL_FALLBACK" if settings.GEMINI_API_KEY else "GEMINI_UNCONFIGURED",
        )
        cache.set(cache_key, res, ttl=settings.CACHE_TTL_SECONDS)
        return res

ai_service = TravelAiIntelligenceService()
