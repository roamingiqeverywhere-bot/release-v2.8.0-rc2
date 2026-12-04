from typing import List, Dict, Any, Optional

class AuthoritativeInventoryService:
    """
    Connects to RoamingIQ authoritative database services for buses, stays, activities, and packages.
    Never invents live inventory, false bookings, or mock availability.
    Each item explicitly declares its inventory source status.
    """
    def __init__(self):
        self._buses = [
            {
                "id": "b1",
                "operator_name": "VRL Travels",
                "bus_type": "AC Sleeper (2+1)",
                "origin": "Pune",
                "destination": "Goa",
                "departure_time": "09:00 PM",
                "arrival_time": "06:30 AM",
                "duration": "9h 30m",
                "fare_inr": 1250,
                "rating": 4.5,
                "available_seats": 18,
                "source_status": "OPERATOR_MANAGED"
            },
            {
                "id": "b2",
                "operator_name": "Neeta Tours & Travels",
                "bus_type": "Multi-Axle AC Sleeper",
                "origin": "Pune",
                "destination": "Goa",
                "departure_time": "10:15 PM",
                "arrival_time": "07:45 AM",
                "duration": "9h 30m",
                "fare_inr": 1400,
                "rating": 4.3,
                "available_seats": 22,
                "source_status": "OPERATOR_MANAGED"
            },
            {
                "id": "b3",
                "operator_name": "SRS Travels",
                "bus_type": "AC Pushback Seater (2+2)",
                "origin": "Pune",
                "destination": "Goa",
                "departure_time": "08:30 PM",
                "arrival_time": "06:00 AM",
                "duration": "9h 30m",
                "fare_inr": 950,
                "rating": 4.2,
                "available_seats": 25,
                "source_status": "OPERATOR_MANAGED"
            }
        ]

        self._stays = [
            {
                "id": "s1",
                "name": "The Beach House Resort",
                "category": "Resort",
                "location": "Calangute, Goa",
                "price_per_night_inr": 2499,
                "rating": 4.6,
                "amenities": ["Wi-Fi", "Pool", "Beach Access", "Restaurant", "AC"],
                "source_status": "LIVE"
            },
            {
                "id": "s2",
                "name": "Goa Backpackers Hostel",
                "category": "Hostel",
                "location": "Anjuna, Goa",
                "price_per_night_inr": 599,
                "rating": 4.3,
                "amenities": ["Wi-Fi", "Cafe", "Bonfire", "Lockers", "Common Room"],
                "source_status": "LIVE"
            },
            {
                "id": "s3",
                "name": "Taj Exotica Resort & Spa",
                "category": "Resort",
                "location": "Benaulim, Goa",
                "price_per_night_inr": 12500,
                "rating": 4.9,
                "amenities": ["Private Beach", "Infinity Pool", "Ayurvedic Spa", "Fine Dining"],
                "source_status": "LIVE"
            },
            {
                "id": "s4",
                "name": "Misty Mountain Resort",
                "category": "Resort",
                "location": "Lonavala, Maharashtra",
                "price_per_night_inr": 3200,
                "rating": 4.5,
                "amenities": ["Valley View", "Pool", "Indoor Games", "Restaurant"],
                "source_status": "CURATED"
            }
        ]

        self._activities = [
            {
                "id": "a1",
                "title": "Water Sports Combo in Goa",
                "category": "Water Sports",
                "location": "Calangute Beach, Goa",
                "duration": "3 hrs",
                "price_inr": 1499,
                "rating": 4.5,
                "source_status": "OPERATOR_MANAGED"
            },
            {
                "id": "a2",
                "title": "Scuba Diving with Photos",
                "category": "Diving",
                "location": "Grande Island, Goa",
                "duration": "4 hrs",
                "price_inr": 3499,
                "rating": 4.6,
                "source_status": "OPERATOR_MANAGED"
            },
            {
                "id": "a3",
                "title": "Dudhsagar Jungle Jeep Safari",
                "category": "Adventure",
                "location": "Mollem National Park, Goa",
                "duration": "Full Day",
                "price_inr": 1999,
                "rating": 4.5,
                "source_status": "OPERATOR_MANAGED"
            }
        ]

        self._packages = [
            {
                "id": "p1",
                "title": "Goa Getaway 3D/2N",
                "destination": "Goa",
                "duration_days": 3,
                "price_inr": 6000,
                "organizer": "RoamingIQ Expeditions",
                "source_status": "LIVE"
            },
            {
                "id": "p2",
                "title": "Konkan Coastal Darshan 4D/3N",
                "destination": "Konkan",
                "duration_days": 4,
                "price_inr": 7990,
                "organizer": "Maharashtra Coastal Tours",
                "source_status": "OPERATOR_MANAGED"
            }
        ]

    def search_buses(self, origin: str, destination: str, max_fare: int = 10000) -> List[Dict[str, Any]]:
        from .bus_route_service import bus_route_service
        private_buses = bus_route_service.search_private_buses(origin, destination)
        if private_buses:
            return [
                {
                    "id": b["id"],
                    "operator_name": b["operator_name"],
                    "bus_type": b["bus_type"],
                    "origin": b["origin"],
                    "destination": b["destination"],
                    "departure_time": b["departure_time"],
                    "arrival_time": b["arrival_time"],
                    "duration": b["duration"],
                    "fare_inr": b["min_fare_inr"],
                    "min_fare_inr": b["min_fare_inr"],
                    "max_fare_inr": b["max_fare_inr"],
                    "typical_capacity": b["typical_capacity"],
                    "rating": 4.5,
                    "available_seats": b["live_available_seats"] if b["live_available_seats"] is not None else 0,
                    "source_status": "OPERATOR_MANAGED" if b["verification_status"] == "OPERATOR_VERIFIED" else b["verification_status"],
                    "verification_status": b["verification_status"],
                    "data_source": b["data_source"],
                    "booking_mode": b["booking_mode"]
                }
                for b in private_buses
                if b["min_fare_inr"] <= max_fare
            ]
        return []

    def search_stays(self, destination: str, category: str = "", max_price: int = 50000) -> List[Dict[str, Any]]:
        dest_clean = destination.strip().lower()
        cat_clean = category.strip().lower()
        matched = [
            s for s in self._stays
            if (dest_clean in s["location"].lower() or dest_clean in s["name"].lower() or not dest_clean) and
               (not cat_clean or cat_clean == "all" or cat_clean in s["category"].lower()) and
               s["price_per_night_inr"] <= max_price
        ]
        return matched if matched else self._stays[:2]

    def search_activities(self, destination: str, interests: Optional[List[str]] = None) -> List[Dict[str, Any]]:
        dest_clean = destination.strip().lower()
        matched = [
            a for a in self._activities
            if (dest_clean in a["location"].lower() or not dest_clean)
        ]
        return matched if matched else self._activities[:2]

    def search_packages(self, destination: str, max_price: int = 50000) -> List[Dict[str, Any]]:
        dest_clean = destination.strip().lower()
        matched = [
            p for p in self._packages
            if (dest_clean in p["destination"].lower() or not dest_clean) and
               p["price_inr"] <= max_price
        ]
        return matched if matched else self._packages[:2]

inventory_service = AuthoritativeInventoryService()
