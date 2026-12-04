try:
    from fastapi import APIRouter
except ImportError:
    class APIRouter:
        def __init__(self, *args, **kwargs): pass
        def post(self, *args, **kwargs): return lambda f: f
        def get(self, *args, **kwargs): return lambda f: f
from ...models.schemas import TravelPreferencesSchema, TravelPlanSchema, BudgetBreakdownSchema
from ...services.itinerary_service import itinerary_service
from ...services.inventory_service import inventory_service

router = APIRouter(prefix="/plan", tags=["Planner"])

@router.post("", response_model=TravelPlanSchema)
async def generate_itinerary_endpoint(preferences: TravelPreferencesSchema):
    prefs_dict = preferences.dict()
    plan_data = itinerary_service.generate_plan(prefs_dict)
    return plan_data

@router.post("/budget", response_model=BudgetBreakdownSchema)
async def calculate_budget_endpoint(preferences: TravelPreferencesSchema):
    prefs_dict = preferences.dict()
    matched_stays = inventory_service.search_stays(prefs_dict["destination"], prefs_dict.get("accommodation_type", ""))
    matched_buses = inventory_service.search_buses(prefs_dict["origin"], prefs_dict["destination"])
    budget_data = itinerary_service.calculate_budget(
        prefs_dict,
        matched_stays[0] if matched_stays else {},
        matched_buses[0] if matched_buses else {}
    )
    return budget_data
