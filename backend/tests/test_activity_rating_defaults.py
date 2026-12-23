from backend.app.api.endpoints.activities import ActivityCreateRequest


def _activity_payload(**overrides):
    payload = {
        "title": "Sample experience",
        "category": "Nature",
        "location": "Sample location",
        "destination": "Sample destination",
        "duration": "2 hours",
        "price_inr": 1000,
        "image_url": "https://example.com/activity.jpg",
        "description": "A test activity.",
    }
    payload.update(overrides)
    return payload


def test_new_activity_has_no_fabricated_rating_by_default():
    request = ActivityCreateRequest(**_activity_payload())
    assert request.rating is None


def test_new_activity_keeps_an_explicit_rating():
    request = ActivityCreateRequest(**_activity_payload(rating=4.6))
    assert request.rating == 4.6
