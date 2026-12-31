from unittest.mock import patch, MagicMock
import pytest
from backend.app.services import ai_planner_service as svc
from backend.app.services.destination_service import destination_service


def test_marathi_grounding_and_followup():
    question = "मला बीडची दोन दिवसांची ट्रिप प्लॅन करून दे."
    assert svc.catalogue_place_text("बीडमध्ये") == "beed"
    assert svc.catalogue_place_text("पुण्याहून गोव्याला") == "pune goa"
    assert svc.catalogue_place_text("बीडकर") == "बीडकर"
    db = MagicMock()
    db.__enter__.return_value.execute.return_value.fetchall.return_value = [
        {"id":"goa","name":"Goa"}, {"id":"beed","name":"Beed"}]
    with patch.object(svc,"connect",return_value=db), patch.object(
            destination_service,"get_by_id_or_slug",return_value={"name":"Beed"}) as read:
        for req in [svc.AiChatRequest(message=question),
                    svc.AiChatRequest(message="Make it cheaper",history=[svc.AiChatMessage(content=question)])]:
            assert "Beed" in svc.AiPlannerService._chat_destination_context(req)
            read.assert_called_with("beed",include_drafts=False,include_guide=True)


def test_limit_from_admin():
    db = MagicMock()
    db.__enter__.return_value.execute.return_value.fetchone.return_value = {"value_json":'{"daily_limit_per_user":3}'}
    with patch.object(svc,"connect",return_value=db), patch.object(
            svc.ai_daily_rate_limiter,"check_and_increment",return_value=(True,0)) as call:
        assert svc.ai_planner_service.check_daily_rate_limit("fixture") == (True,3)
        assert call.call_args.kwargs["limit"] == 3


@pytest.mark.parametrize("fallback",[False,True])
def test_provider_attribution(fallback):
    trace = {}
    params = dict(prompt="Beed",system_instruction="travel",timeout_seconds=5,trace=trace,
                  config={"openai_model":"gpt-6-luna","gemini_model":"fixture"})
    with patch.object(svc.settings,"OPENAI_API_KEY","fixture"), patch.object(
            svc.settings,"GEMINI_API_KEY","fixture" if fallback else ""), patch.object(
            svc,"_call_openai_raw_sync",side_effect=RuntimeError("quota")) as primary, patch.object(
            svc,"_call_gemini_raw_sync", return_value="ok") as secondary:
        if fallback:
            assert svc._configured_ai_raw_sync(**params) == "ok"
            assert trace == {"provider":"gemini","model":"fixture","primary_error_category":"quota"}
        else:
            with pytest.raises(RuntimeError):
                svc._configured_ai_raw_sync(**params)
            assert trace == {"provider":"openai","model":"gpt-6-luna","error_category":"quota"}
            secondary.assert_not_called()
        primary.assert_called_once()
