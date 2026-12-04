from typing import List, Optional, Dict, Any

try:
    from pydantic import BaseModel, Field
except ImportError:
    # Graceful fallback mock for test harnesses without pydantic installed
    class BaseModel:
        def __init__(self, **data):
            for k, v in data.items():
                setattr(self, k, v)
        def dict(self):
            return self.__dict__
    def Field(default=None, **kwargs):
        return default

class TravelPreferencesSchema(BaseModel):
    origin: str = "Pune"
    destination: str = "Goa"
    start_date: str = "2026-11-28"
    duration_days: int = 3
    budget_inr: int = 7500
    travellers_count: int = 2
    group_type: str = "Friends"
    interests: List[str] = ["Beach", "Nightlife", "Relaxation"]
    accommodation_type: str = "Resort"
    activity_intensity: str = "Moderate"

class ChatRequestSchema(BaseModel):
    message: str
    current_preferences: Optional[TravelPreferencesSchema] = None
    user_id: str = "anon_user"

class ItineraryActivitySchema(BaseModel):
    time_slot: str
    title: str
    description: str
    location: str
    duration: str
    estimated_cost_inr: int
    category: str
    map_link: str = ""
    inventory_booking_ref: Optional[str] = None

class ItineraryDayPlanSchema(BaseModel):
    day_number: int
    date_label: str
    title: str
    area_cluster: str
    activities: List[ItineraryActivitySchema]
    suggested_meals: List[str]
    estimated_day_cost_inr: int

class BudgetBreakdownSchema(BaseModel):
    stay_cost_inr: int
    transport_cost_inr: int
    activities_cost_inr: int
    meals_cost_inr: int
    emergency_buffer_inr: int
    total_estimated_cost_inr: int
    user_budget_inr: int
    is_over_budget: bool
    budget_status_message: str
    cost_saving_tips: List[str] = []

class InventoryMatchSchema(BaseModel):
    item_id: str
    category: str
    title: str
    price_inr: int
    price_unit: str
    operator_name: str
    status_label: str # LIVE, OPERATOR_MANAGED, CURATED, ESTIMATED
    rating: float
    deeplink_route: str

class TravelPlanSchema(BaseModel):
    plan_id: str
    title: str
    destination: str
    origin: str
    duration_days: int
    travellers_count: int
    overview: str
    day_plans: List[ItineraryDayPlanSchema]
    budget_breakdown: BudgetBreakdownSchema
    matched_services: List[InventoryMatchSchema] = []
    safety_advice: List[str] = []
    map_route_summary: str = ""
    map_link: str = ""
    source_attribution: str = ""
    provider_note: str = ""
    verified_facts: List[str] = []
    estimates_and_assumptions: List[str] = []

class ChatResponseSchema(BaseModel):
    message_id: str
    text: str
    preferences: TravelPreferencesSchema
    missing_details: List[str] = []
    suggested_prompts: List[str] = []
    generated_plan: Optional[TravelPlanSchema] = None
    provider: str = "DETERMINISTIC_HYBRID"
    is_cached: bool = False
    ai_mode: Optional[str] = None
    fallback_reason: Optional[str] = None
    rag_grounded: Optional[bool] = None
    grounded_sources: List[Dict[str, Any]] = []
    retrieval_errors: List[str] = []
    model: Optional[str] = None

class DestinationKnowledgeSchema(BaseModel):
    id: str
    name: str
    state: str
    country: str = "India"
    overview: str
    history_culture: str
    top_attractions: List[str]
    famous_foods: List[str]
    popular_stay_areas: List[str]
    best_seasons: str
    weather_notes: str
    local_experiences: List[str]
    transport_access: str
    safety_tips: List[str]
    source_url: str
    license_attribution: str
    verified_date: str
    review_status: str = "VERIFIED"
    is_published: bool = True

class ChatMessage(BaseModel):
    role: str = "user"
    content: str = ""

    def model_dump(self, *args, **kwargs):
        if hasattr(super(), "model_dump"):
            return super().model_dump(*args, **kwargs)
        return {"role": self.role, "content": self.content}

class ResearchChatRequest(BaseModel):
    query: str
    conversation_id: Optional[str] = None
    history: List[ChatMessage] = []
    research: bool = True
    language: str = "auto"
    user_id: Optional[str] = None

class KnowledgeDocument(BaseModel):
    id: Optional[str] = None
    title: str = ""
    content: str = ""
    source_url: Optional[str] = None
    source_type: str = "unknown"
    region: Optional[str] = None
    tags: List[str] = []
    verified_at: Optional[str] = None
    expires_at: Optional[str] = None

    def model_dump(self, *args, **kwargs):
        if hasattr(super(), "model_dump"):
            return super().model_dump(*args, **kwargs)
        return {
            "id": self.id,
            "title": self.title,
            "content": self.content,
            "source_url": self.source_url,
            "source_type": self.source_type,
            "region": self.region,
            "tags": self.tags,
            "verified_at": self.verified_at,
            "expires_at": self.expires_at
        }

class KnowledgeImportRequest(BaseModel):
    documents: List[KnowledgeDocument] = []

class TripPlanRequest(BaseModel):
    origin: str = "Pune"
    destination: str = "Goa"
    start_date: Optional[str] = None
    duration_days: int = 3
    travellers: int = 1
    budget_inr: Optional[float] = None
    preferences: List[str] = []
    include_live_inventory: bool = True

    def model_dump(self, *args, **kwargs):
        if hasattr(super(), "model_dump"):
            return super().model_dump(*args, **kwargs)
        return {
            "origin": self.origin,
            "destination": self.destination,
            "start_date": self.start_date,
            "duration_days": self.duration_days,
            "travellers": self.travellers,
            "budget_inr": self.budget_inr,
            "preferences": self.preferences,
            "include_live_inventory": self.include_live_inventory
        }

class TripRequestCreate(BaseModel):
    owner_id: Optional[str] = None
    origin: str = "Pune"
    destination: str = "Goa"
    start_date: Optional[str] = None
    duration_days: int = 3
    travellers: int = 1
    budget_inr: Optional[float] = None
    preferences: List[str] = []
    notes: Optional[str] = None

