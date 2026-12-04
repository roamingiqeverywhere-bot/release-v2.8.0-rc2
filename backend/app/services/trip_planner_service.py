from typing import Dict, Any, List, Optional
from .inventory_connector import search_inventory, InventoryUnavailable
from .knowledge_service import search_documents

async def build_trip_plan(p: Dict[str, Any]) -> Dict[str, Any]:
    dest = p["destination"]
    days = p["duration_days"]
    people = p["travellers"]
    
    docs = search_documents(f"{dest} attractions beaches food seasons travel safety", 6)
    inventory = []
    error = None

    if p.get("include_live_inventory", True):
        try:
            inventory = await search_inventory(dest, p.get("start_date"), max(0, days - 1), people)
        except InventoryUnavailable:
            error = "Live inventory service is unavailable; no live options are shown."

    prices = [x["price_total"] for x in inventory if x.get("availability_status", "").lower() == "available"]
    lowest = min(prices) if prices else None
    budget = p.get("budget_inr")

    if budget is not None and lowest is not None and lowest <= budget:
        comparison = "At least one returned available option is within the total budget, but this is not the whole-trip cost."
    else:
        comparison = "A reliable full-trip total cannot be calculated from current data. Add verified transport, stay, food and activity prices."

    return {
        "trip": {
            "origin": p.get("origin", "Pune"),
            "destination": dest,
            "start_date": p.get("start_date"),
            "duration_days": days,
            "travellers": people,
            "preferences": p.get("preferences", [])
        },
        "research_context": [
            {
                "title": d.get("title", ""),
                "excerpt": d.get("content", "")[:900],
                "source_url": d.get("source_url"),
                "source_type": d.get("source_type"),
                "verified_at": d.get("verified_at")
            } for d in docs
        ],
        "inventory": inventory,
        "inventory_status": "connected_results" if inventory else ("service_unavailable" if error else "no_live_inventory"),
        "inventory_message": error or (None if inventory else "No live bus/stay inventory was returned. You can submit a custom trip request."),
        "budget": {
            "budget_inr": budget,
            "lowest_single_option_price_inr": lowest,
            "comparison": comparison,
            "is_full_trip_estimate": False
        },
        "next_action": "compare_live_options" if inventory else "request_custom_trip",
        "disclaimer": "Inventory and prices can change. This plan does not reserve or confirm a booking."
    }
