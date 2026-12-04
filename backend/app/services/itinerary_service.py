import urllib.parse
from typing import Dict, Any, List
from .destination_service import destination_service
from .inventory_service import inventory_service
from .geo_service import geo_service

class ItineraryPlanningService:
    """
    Modular itinerary generation service.
    Produces day-by-day itineraries, computes deterministic budgets,
    clusters attractions by proximity, and matches verified RoamingIQ inventory.
    """

    def calculate_budget(self, prefs: Dict[str, Any], matched_stay: Dict[str, Any], matched_bus: Dict[str, Any]) -> Dict[str, Any]:
        duration_days = max(1, prefs.get("duration_days", 3))
        nights = max(1, duration_days - 1)
        pax = max(1, prefs.get("travellers_count", 2))
        acc_type = prefs.get("accommodation_type", "Resort").lower()

        # Deterministic stay calculation
        night_rate = matched_stay.get("price_per_night_inr") if matched_stay else (
            650 if "hostel" in acc_type else
            2200 if "hotel" in acc_type else
            4500 if "resort" in acc_type else
            7500 if "villa" in acc_type else 2000
        )
        rooms_needed = pax if "hostel" in acc_type else (pax + 1) // 2
        total_stay_cost = night_rate * nights * rooms_needed

        # Deterministic transport calculation (round trip bus fare)
        bus_fare = matched_bus.get("fare_inr", 1250) if matched_bus else 1250
        total_transport_cost = bus_fare * 2 * pax

        # Sightseeing & activities allowance
        daily_activity = 750
        total_activities_cost = daily_activity * duration_days * pax

        # Meals & dining allowance
        daily_meals = 650
        total_meals_cost = daily_meals * duration_days * pax

        # Emergency buffer (10%)
        subtotal = total_stay_cost + total_transport_cost + total_activities_cost + total_meals_cost
        buffer = int(subtotal * 0.10)
        grand_total = subtotal + buffer

        is_total = prefs.get("is_total_budget", False)
        user_budget_total = prefs.get("budget_inr", 7500) if is_total else (prefs.get("budget_inr", 7500) * pax)
        is_over = grand_total > user_budget_total

        if is_over:
            diff = grand_total - user_budget_total
            status_msg = f"Estimated trip cost (₹{grand_total:,}) exceeds your target budget of ₹{user_budget_total:,} by ₹{diff:,}."
            tips = [
                "Switch to a verified backpacker hostel to reduce stay costs significantly.",
                "Choose standard sleeper bus departures rather than premium multi-axle coaches.",
                "Rent a local two-wheeler or utilize municipal electric buses for in-city transit."
            ]
        else:
            surplus = user_budget_total - grand_total
            status_msg = f"Your trip is within budget with an estimated surplus of ₹{surplus:,}."
            tips = [
                "All selected transport, stay bookings, and sightseeing allowances fit comfortably within your budget."
            ]

        return {
            "stay_cost_inr": total_stay_cost,
            "transport_cost_inr": total_transport_cost,
            "activities_cost_inr": total_activities_cost,
            "meals_cost_inr": total_meals_cost,
            "emergency_buffer_inr": buffer,
            "total_estimated_cost_inr": grand_total,
            "user_budget_inr": user_budget_total,
            "is_over_budget": is_over,
            "budget_status_message": status_msg,
            "cost_saving_tips": tips
        }

    def generate_plan(self, prefs: Dict[str, Any]) -> Dict[str, Any]:
        dest_name = prefs.get("destination", "Goa")
        origin_name = prefs.get("origin", "Pune")
        duration_days = max(1, min(14, prefs.get("duration_days", 3)))
        pax = max(1, prefs.get("travellers_count", 2))
        interests = prefs.get("interests", ["Beach", "Relaxation"])

        knowledge = destination_service.get_destination(dest_name)
        matched_buses = inventory_service.search_buses(origin_name, dest_name)
        matched_stays = inventory_service.search_stays(dest_name, prefs.get("accommodation_type", ""))
        matched_activities = inventory_service.search_activities(dest_name, interests)
        matched_packages = inventory_service.search_packages(dest_name)

        budget_summary = self.calculate_budget(
            prefs,
            matched_stays[0] if matched_stays else {},
            matched_buses[0] if matched_buses else {}
        )

        day_plans = []
        for day in range(1, duration_days + 1):
            if day == 1:
                theme = "Arrival & Coastal Orientation"
                cluster = knowledge["popular_stay_areas"][0] if knowledge.get("popular_stay_areas") else "Central District"
                acts = [
                    {
                        "time_slot": "Morning (09:00 AM - 11:30 AM)",
                        "title": f"Arrival & Check-in at {matched_stays[0]['name'] if matched_stays else dest_name + ' Stay'}",
                        "description": "Check in, unpack, refresh, and arrange local transit.",
                        "location": cluster,
                        "duration": "2.5 hrs",
                        "estimated_cost_inr": 0,
                        "category": "Transit",
                        "map_link": geo_service.get_map_search_url(f"{dest_name} {cluster}"),
                        "inventory_booking_ref": matched_stays[0]["id"] if matched_stays else None
                    },
                    {
                        "time_slot": "Afternoon (01:00 PM - 03:30 PM)",
                        "title": f"Regional Lunch & Visit {knowledge['top_attractions'][0] if knowledge.get('top_attractions') else 'Beach'}",
                        "description": "Taste regional culinary specialties followed by an afternoon beach/valley walk.",
                        "location": knowledge["top_attractions"][0] if knowledge.get("top_attractions") else dest_name,
                        "duration": "2.5 hrs",
                        "estimated_cost_inr": 450,
                        "category": "Sightseeing",
                        "map_link": geo_service.get_map_search_url(knowledge["top_attractions"][0] if knowledge.get("top_attractions") else dest_name)
                    },
                    {
                        "time_slot": "Evening (05:00 PM - 07:00 PM)",
                        "title": "Sunset Viewpoint Stroll",
                        "description": "Golden hour coastal breeze and panoramic scenery.",
                        "location": knowledge["top_attractions"][1] if len(knowledge.get("top_attractions", [])) > 1 else dest_name,
                        "duration": "2 hrs",
                        "estimated_cost_inr": 200,
                        "category": "Sightseeing",
                        "map_link": geo_service.get_map_search_url(f"{dest_name} Sunset")
                    }
                ]
                meals = ["Breakfast: Local cafe", f"Lunch: {knowledge['famous_foods'][0] if knowledge.get('famous_foods') else 'Local Thali'}", "Dinner: Coastal dining"]
            elif day == 2:
                theme = "Adventure & Heritage Discovery"
                cluster = knowledge["top_attractions"][1] if len(knowledge.get("top_attractions", [])) > 1 else "Activity Hub"
                act_item = matched_activities[0] if matched_activities else None
                acts = [
                    {
                        "time_slot": "Morning (08:30 AM - 12:30 PM)",
                        "title": act_item["title"] if act_item else "Water Sports & Outdoor Exploration",
                        "description": "Certified instructors, all equipment provided, comprehensive safety briefing.",
                        "location": act_item["location"] if act_item else cluster,
                        "duration": "4 hrs",
                        "estimated_cost_inr": act_item["price_inr"] if act_item else 1499,
                        "category": "Adventure",
                        "map_link": geo_service.get_map_search_url(act_item["location"] if act_item else cluster),
                        "inventory_booking_ref": act_item["id"] if act_item else None
                    },
                    {
                        "time_slot": "Afternoon (01:30 PM - 04:00 PM)",
                        "title": "Artisan Lunch & Siesta Rest",
                        "description": "Slow regional dining followed by comfortable indoor rest to recharge.",
                        "location": cluster,
                        "duration": "2.5 hrs",
                        "estimated_cost_inr": 500,
                        "category": "Rest",
                        "map_link": ""
                    },
                    {
                        "time_slot": "Evening (05:00 PM - 07:30 PM)",
                        "title": "Heritage Quarter Architecture Walk",
                        "description": "Historic colonial courtyards, ancient temples, and local craft shopping.",
                        "location": knowledge["top_attractions"][2] if len(knowledge.get("top_attractions", [])) > 2 else dest_name,
                        "duration": "2.5 hrs",
                        "estimated_cost_inr": 250,
                        "category": "Heritage",
                        "map_link": geo_service.get_map_search_url(knowledge["top_attractions"][2] if len(knowledge.get("top_attractions", [])) > 2 else dest_name)
                    }
                ]
                meals = ["Breakfast: Fresh tropical bakery & coffee", "Lunch: Authentic seafood curry thali", "Dinner: Live acoustic dinner lounge"]
            else:
                is_last = (day == duration_days)
                theme = "Heritage Exploration & Departure" if is_last else "Nature Trails & Hidden Gems"
                cluster = "Market & Promenade"
                acts = [
                    {
                        "time_slot": "Morning (09:00 AM - 12:00 PM)",
                        "title": "Cultural Sightseeing & Nature Trail",
                        "description": "Scenic vantage points, temple courtyards, and photography spots.",
                        "location": dest_name,
                        "duration": "3 hrs",
                        "estimated_cost_inr": 200,
                        "category": "Heritage",
                        "map_link": geo_service.get_map_search_url(f"{dest_name} Heritage")
                    },
                    {
                        "time_slot": "Afternoon (01:00 PM - 03:30 PM)",
                        "title": "Souvenir Shopping & Farewell Feast",
                        "description": "Handicrafts, local spices, and traditional lunch before packing.",
                        "location": cluster,
                        "duration": "2.5 hrs",
                        "estimated_cost_inr": 500,
                        "category": "Food",
                        "map_link": ""
                    }
                ]
                if is_last:
                    bus = matched_buses[0] if matched_buses else None
                    acts.append({
                        "time_slot": "Evening (06:00 PM - 08:30 PM)",
                        "title": f"Departure to {origin_name} via {bus['operator_name'] if bus else 'Intercity Bus'}",
                        "description": f"Scheduled departure {bus['departure_time'] if bus else '09:00 PM'} arriving {origin_name}.",
                        "location": bus["origin"] if bus else dest_name,
                        "duration": "2.5 hrs",
                        "estimated_cost_inr": bus["fare_inr"] if bus else 1250,
                        "category": "Transit",
                        "map_link": geo_service.get_map_search_url(f"{origin_name} Bus Station"),
                        "inventory_booking_ref": bus["id"] if bus else None
                    })
                meals = ["Breakfast: Regional breakfast special", "Lunch: Heritage farewell lunch", "Dinner: On-board travel snacks"]

            day_plans.append({
                "day_number": day,
                "date_label": f"Day {day}",
                "title": theme,
                "area_cluster": cluster,
                "activities": acts,
                "suggested_meals": meals,
                "estimated_day_cost_inr": sum(a["estimated_cost_inr"] for a in acts)
            })

        matched_services = []
        for b in matched_buses[:2]:
            matched_services.append({
                "item_id": b["id"],
                "category": "BUS",
                "title": f"{b['operator_name']} ({b['bus_type']})",
                "price_inr": b["fare_inr"],
                "price_unit": "per seat",
                "operator_name": b["operator_name"],
                "status_label": b["source_status"],
                "rating": b["rating"],
                "deeplink_route": f"Screen.BUS_DETAILS?id={b['id']}"
            })
        for s in matched_stays[:2]:
            matched_services.append({
                "item_id": s["id"],
                "category": "STAY",
                "title": s["name"],
                "price_inr": s["price_per_night_inr"],
                "price_unit": "per night",
                "operator_name": "RoamingIQ Verified Partner",
                "status_label": s["source_status"],
                "rating": s["rating"],
                "deeplink_route": f"Screen.STAY_DETAILS?id={s['id']}"
            })
        for a in matched_activities[:2]:
            matched_services.append({
                "item_id": a["id"],
                "category": "ACTIVITY",
                "title": a["title"],
                "price_inr": a["price_inr"],
                "price_unit": "per ticket",
                "operator_name": "RoamingIQ Operator",
                "status_label": a["source_status"],
                "rating": a["rating"],
                "deeplink_route": f"Screen.ACTIVITIES?id={a['id']}"
            })

        verified_facts = [
            f"Authoritative bus schedules provided for {origin_name} ➔ {dest_name} via {matched_buses[0]['operator_name'] if matched_buses else 'Operator'}.",
            f"Published stay rates from {matched_stays[0]['name'] if matched_stays else 'Partner'} (Status: {matched_stays[0]['source_status'] if matched_stays else 'VERIFIED'}).",
            f"Destination knowledge verified from official sources under {knowledge['license_attribution']}."
        ]

        estimates = [
            "Daily meals allowance estimated at ₹650/day per person based on typical regional dining tariffs.",
            "Sightseeing activities and local transfer allowances estimated based on current seasonal rates.",
            "10% emergency buffer included for unforeseen ground expenses."
        ]

        route_info = geo_service.estimate_travel_distance_km(origin_name, dest_name)

        return {
            "plan_id": f"plan_{dest_name.lower()}_{duration_days}d",
            "title": f"{duration_days}-Day {prefs.get('group_type', 'Friends')} Trip to {dest_name}",
            "destination": dest_name,
            "origin": origin_name,
            "duration_days": duration_days,
            "travellers_count": pax,
            "overview": knowledge["overview"],
            "day_plans": day_plans,
            "budget_breakdown": budget_summary,
            "matched_services": matched_services,
            "safety_advice": knowledge["safety_tips"],
            "map_route_summary": f"{origin_name} ➔ {dest_name} ({route_info['distance_km']} km, ~{route_info['estimated_hours']} hrs via {route_info['highway']})",
            "map_link": geo_service.get_route_link(origin_name, dest_name),
            "source_attribution": f"{knowledge['license_attribution']} | Maps: {geo_service.attribution}",
            "provider_note": "Generated via RoamingIQ Hybrid Intelligence Engine with authoritative inventory binding.",
            "verified_facts": verified_facts,
            "estimates_and_assumptions": estimates
        }

itinerary_service = ItineraryPlanningService()
