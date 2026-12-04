import json
from typing import List, Dict, Any, Optional
from ..core.config import settings
from .inventory_service import inventory_service

class InventoryUnavailable(RuntimeError):
    pass

class InventoryConnector:

    async def search_inventory(
        self,
        destination: str,
        start_date: Optional[str],
        nights: int,
        travellers: int
    ) -> List[Dict[str, Any]]:
        # 1. If remote inventory API is configured, call it
        if settings.ROAMINGIQ_INVENTORY_API_URL:
            try:
                # Use standard urllib or httpx if available
                import urllib.request
                import urllib.error

                headers = {"Content-Type": "application/json"}
                if settings.ROAMINGIQ_INVENTORY_API_KEY:
                    headers["Authorization"] = f"Bearer {settings.ROAMINGIQ_INVENTORY_API_KEY}"

                payload = {
                    "destination": destination,
                    "start_date": start_date,
                    "nights": max(0, nights),
                    "travellers": travellers,
                    "categories": ["bus", "stay"]
                }
                req = urllib.request.Request(
                    settings.ROAMINGIQ_INVENTORY_API_URL,
                    data=json.dumps(payload).encode("utf-8"),
                    headers=headers,
                    method="POST"
                )
                with urllib.request.urlopen(req, timeout=settings.INVENTORY_TIMEOUT_SECONDS) as resp:
                    data = json.loads(resp.read().decode("utf-8"))
                
                items = data.get("items", []) if isinstance(data, dict) else []
                out = []
                for x in items:
                    if not isinstance(x, dict) or not x.get("id") or not x.get("name"):
                        continue
                    price = x.get("price_total")
                    if not isinstance(price, (int, float)) or price < 0:
                        continue
                    out.append({
                        "id": str(x["id"]),
                        "category": str(x.get("category", "unknown")),
                        "name": str(x["name"]),
                        "price_total": float(price),
                        "currency": str(x.get("currency", "INR")),
                        "availability_status": str(x.get("availability_status", "unknown")),
                        "source": str(x.get("source", "Connected inventory"))
                    })
                return out[:50]
            except Exception as exc:
                raise InventoryUnavailable("Connected inventory service is temporarily unavailable") from exc

        # 2. Local Authoritative RoamingIQ inventory fallback
        results: List[Dict[str, Any]] = []

        # Find matching stays in authoritative RoamingIQ catalog
        stays = inventory_service.search_stays(destination, "")
        for stay in stays[:3]:
            per_night = stay.get("price_per_night_inr", 1500)
            total = float(per_night * max(1, nights))
            results.append({
                "id": stay.get("item_id", f"stay_{destination}"),
                "category": "stay",
                "name": stay.get("title", f"Verified Stay in {destination}"),
                "price_total": total,
                "currency": "INR",
                "availability_status": "available",
                "source": "RoamingIQ Authoritative Inventory"
            })

        # Find matching buses in authoritative RoamingIQ catalog
        buses = inventory_service.search_buses("Pune", destination)
        if not buses:
            buses = inventory_service.search_buses("Mumbai", destination)
        for bus in buses[:2]:
            fare = bus.get("fare_inr", 1200)
            total = float(fare * travellers)
            results.append({
                "id": bus.get("item_id", f"bus_{destination}"),
                "category": "bus",
                "name": f"{bus.get('operator_name', 'RoamingIQ Bus')} ({bus.get('bus_type', 'Sleeper')})",
                "price_total": total,
                "currency": "INR",
                "availability_status": "available",
                "source": "RoamingIQ Authoritative Inventory"
            })

        return results

inventory_connector = InventoryConnector()

async def search_inventory(destination: str, start_date: Optional[str], nights: int, travellers: int) -> List[Dict[str, Any]]:
    return await inventory_connector.search_inventory(destination, start_date, nights, travellers)
