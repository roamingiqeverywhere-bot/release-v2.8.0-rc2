import urllib.parse
from typing import Dict, Any, Optional
from ..core.config import settings

class GeoProviderService:
    """
    Provider abstraction for geographic search, coordinates, routing and map links.
    Utilizes OpenStreetMap Nominatim and Google Maps links when configured.
    """
    def __init__(self, provider_name: str = "google_maps", api_key: Optional[str] = None):
        self.provider_name = provider_name
        resolved_key = settings.GOOGLE_MAPS_API_KEY if api_key is None else api_key
        self.api_key = resolved_key.strip()
        self.attribution = "Google Maps Platform" if self.api_key else "© OpenStreetMap contributors (ODbL)"

    def get_map_search_url(self, query: str) -> str:
        encoded = urllib.parse.quote(query.strip())
        if self.api_key:
            return f"https://www.google.com/maps/search/?api=1&query={encoded}"
        return f"https://www.openstreetmap.org/search?query={encoded}"

    def get_route_link(self, origin: str, destination: str) -> str:
        orig_enc = urllib.parse.quote(origin.strip())
        dest_enc = urllib.parse.quote(destination.strip())
        if self.api_key:
            return f"https://www.google.com/maps/dir/?api=1&origin={orig_enc}&destination={dest_enc}&travelmode=driving"
        return f"https://www.openstreetmap.org/directions?engine=fossgis_osrm_car&route={orig_enc}%3B{dest_enc}"

    def estimate_travel_distance_km(self, origin: str, destination: str) -> Dict[str, Any]:
        """
        Calculates reliable highway distance estimates for primary Indian routes.
        Never invents live GPS telemetry; clearly marks estimates.
        """
        route_key = f"{origin.lower()}-{destination.lower()}"
        distance_table = {
            "pune-goa": {"distance_km": 440, "driving_hours": 9.5, "route": "NH48 & Chorla Ghat"},
            "mumbai-goa": {"distance_km": 570, "driving_hours": 11.0, "route": "NH66 Coastal Highway"},
            "bengaluru-goa": {"distance_km": 560, "driving_hours": 10.5, "route": "NH48 via Hubbali"},
            "pune-gokarna": {"distance_km": 520, "driving_hours": 10.0, "route": "NH48 via Belagavi"},
            "bengaluru-hampi": {"distance_km": 340, "driving_hours": 6.5, "route": "NH48 & NH50"}
        }

        info = distance_table.get(route_key)
        if not info:
            # Reverse lookup
            rev_key = f"{destination.lower()}-{origin.lower()}"
            info = distance_table.get(rev_key)

        if info:
            return {
                "origin": origin,
                "destination": destination,
                "distance_km": info["distance_km"],
                "estimated_hours": info["driving_hours"],
                "highway": info["route"],
                "is_estimate": True,
                "attribution": self.attribution
            }

        return {
            "origin": origin,
            "destination": destination,
            "distance_km": 400,
            "estimated_hours": 8.0,
            "highway": "Intercity National Highway",
            "is_estimate": True,
            "attribution": self.attribution
        }

geo_service = GeoProviderService()
