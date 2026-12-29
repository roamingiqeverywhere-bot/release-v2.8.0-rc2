import json
from backend.app.services import razorpay_settings as gateway
from backend.scripts.consolidate_destination_guides import merge_guides

def test_credential_cipher_is_encrypted_and_round_trips(monkeypatch):
    monkeypatch.setenv("ROAMINGIQ_PAYMENT_ENCRYPTION_KEY","a"*48)
    payload={"key_id":"rzp_test_fixture","key_secret":"private-secret","webhook_secret":"private-webhook"}
    token=gateway._cipher().encrypt(json.dumps(payload).encode())
    assert b"private-secret" not in token and b"private-webhook" not in token
    assert json.loads(gateway._cipher().decrypt(token))==payload

def test_merge_preserves_unique_places_and_prefers_real_photo():
    a={"rich_attractions":[{"name":"Lake","image_url":"https://example/ai-illustrations/lake","image_rights":"AI_GENERATED"}],"day_itinerary":[{"title":"Day 1"}]}
    b={"rich_attractions":[{"name":"Lake","image_url":"https://example/photo.jpg","image_rights":"CC BY","image_attribution":"Author"},{"name":"Fort"}],"day_itinerary":[{"title":"Alternate day"},{"title":"Day 2"}]}
    merged=merge_guides(a,b)
    assert len(merged["rich_attractions"])==2
    assert merged["rich_attractions"][0]["image_attribution"]=="Author"
    assert len(merged["day_itinerary"])==2
    assert merged["alternate_itineraries"]==[a["day_itinerary"]]
