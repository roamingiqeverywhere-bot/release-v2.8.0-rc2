from unittest.mock import patch
import pytest
from backend.scripts import release_cloud_run as deploy


def snapshot(revision="old", candidate=False):
    traffic = [{"revisionName": revision, "percent": 100}]
    new = deploy.SERVICE + "-verify-0123456789-000000"
    if candidate:
        traffic.append({"revisionName": new, "tag": "verify-0123456789-000000", "url": "https://tag"})
    env = [{"name": k, "value": "false"} for k in ("SEED_ON_STARTUP", "AUTO_MIGRATE_ON_STARTUP")]
    env.append({"name": "ENVIRONMENT", "value": "production"})
    env.append({"name": "DATABASE_URL", "valueFrom": {}})
    return {"metadata": {"generation": 1},
            "spec": {"template": {"spec": {"containers": [{"env": env}]}}},
            "status": {"url": "https://service", "traffic": traffic, "latestReadyRevisionName": new if candidate else revision}}


@pytest.mark.parametrize("failure", ["candidate", "live", None])
def test_release_traffic(failure):
    new = snapshot(candidate=True)["status"]["latestReadyRevisionName"]
    states = [snapshot(), snapshot(candidate=True), snapshot(candidate=True),
              snapshot(new), snapshot(new), snapshot()]
    with patch.object(deploy, "verify_source_bucket"), patch.object(deploy, "describe", side_effect=states), patch.object(deploy, "run") as run, \
            patch.object(deploy.os, "urandom", return_value=bytes(3)), \
            patch.object(deploy.subprocess, "run"), patch.object(deploy, "check") as check:
        if failure:
            check.side_effect = ([None] if failure == "live" else []) + [RuntimeError("unhealthy")]
            with pytest.raises(RuntimeError, match="unhealthy"):
                deploy.release("0123456789", "/src")
        else:
            deploy.release("0123456789", "/src")
        assert "--no-traffic" in run.call_args_list[0].args
        promotions = [c.args[4] for c in run.call_args_list if "--to-revisions" in c.args]
        expected = [] if failure == "candidate" else [new + "=100"]
        if failure == "live":
            expected.append("old=100")
        assert promotions == expected


def test_refuse_startup_writes():
    before = snapshot()
    before["spec"]["template"]["spec"]["containers"][0]["env"][0]["value"] = "true"
    with patch.object(deploy, "describe", return_value=before), patch.object(deploy, "run") as run:
        with pytest.raises(RuntimeError, match="SEED_ON_STARTUP"):
            deploy.release("0123456789", "/src")
        run.assert_not_called()


def test_refuse_missing_source_bucket():
    with patch.object(deploy, "output", return_value="another-bucket"):
        with pytest.raises(RuntimeError, match="No bucket created"):
            deploy.verify_source_bucket(snapshot())


def test_use_previous_build_bucket():
    before = snapshot()
    before["metadata"]["annotations"] = {"run.googleapis.com/build-source-location": "gs://existing/source.zip"}
    with patch.object(deploy, "output", return_value="existing"):
        deploy.verify_source_bucket(before)


def test_production_lifespan_honors_disabled_startup_writes():
    import asyncio
    from backend.app import main
    from backend.scripts import seed_android_curated_destinations as seed

    async def probe():
        async with main.lifespan(main.app):
            await asyncio.sleep(0)

    with patch.object(main, "validate_database_engine"), patch.object(main, "is_production_environment", return_value=True), \
            patch.object(main.settings, "should_auto_migrate_on_startup", return_value=False), \
            patch.object(main.settings, "should_seed_on_startup", return_value=False), \
            patch.object(main, "run_package_reservation_expiry_worker"), patch.object(main, "init_db") as init, \
            patch.object(main, "connect") as connect, patch.object(seed, "seed_missing_android_curated_destinations") as sync:
        asyncio.run(probe())
        init.assert_not_called()
        connect.assert_not_called()
        sync.assert_not_called()


def test_unserved_revision_blocks_deploy():
    with patch.object(deploy, "describe", return_value=snapshot(candidate=True)), patch.object(deploy, "run") as run:
        with pytest.raises(RuntimeError, match="different revision"):
            deploy.release("0123456789", "/src")
        run.assert_not_called()


@pytest.mark.parametrize("mode", ["test", "live"])
def test_gateway_probe_is_read_only_in_live_mode(mode, capsys):
    import base64
    from io import BytesIO
    refs = {key:(key, "1") for key in deploy.PAYMENT_KEYS}
    credentials = [base64.urlsafe_b64encode(value) for value in
                   (f"rzp_{mode}_fixture".encode(), b"private_fixture")]
    with patch.object(deploy.subprocess, "check_output", side_effect=credentials), \
            patch("http.client.HTTPSConnection") as http:
        response = BytesIO(b'{"amount":9900,"currency":"INR","status":"created"}')
        response.status = 200
        http.return_value.getresponse.return_value = response
        assert deploy.verify_gateway(refs) == (mode == "live")
        args = http.return_value.request.call_args.args
        assert args == (("GET", "/v1/orders?count=1") if mode == "live" else ("POST", "/v1/orders"))
        assert "fixture" not in capsys.readouterr().out


def test_binding_versions_and_missing_secrets():
    import json
    names = "\n".join(k.lower().replace("_","-") for k in deploy.PAYMENT_KEYS)
    version = json.dumps({"name":"projects/1/secrets/secret/versions/2","state":"ENABLED"})
    with patch.object(deploy, "output", side_effect=[names,version,version,version]):
        refs = deploy.payment_bindings({})
        assert refs["RAZORPAY_WEBHOOK_SECRET"] == ("razorpay-webhook-secret","2")
    with patch.object(deploy, "output", return_value=""):
        with pytest.raises(RuntimeError, match="no unique"):
            deploy.payment_bindings({})


def test_reject_test_keys_before_staging():
    with patch.object(deploy, "describe", return_value=snapshot()), \
            patch.object(deploy, "payment_bindings", return_value={}), \
            patch.object(deploy, "verify_gateway", return_value=False), patch.object(deploy, "run") as run:
        with pytest.raises(RuntimeError, match="Test credentials"):
            deploy.release("0123456789", "/src", bind=True)
        run.assert_not_called()


def test_finder_route_must_exist_even_when_disabled():
    import io
    from urllib.error import HTTPError
    for status,detail in [(401,"Authentication required"),(403,"Pass required"),(404,"Not Found"),(503,"Database unavailable"),(503,"Hotel discovery is not enabled yet.")]:
        response=HTTPError("https://tag",status,"",{},io.BytesIO(deploy.json.dumps({"detail":detail}).encode()))
        with patch.object(deploy,"urlopen",side_effect=response):
            if status in (401,403):
                deploy.check_directory("https://tag",{})
            else:
                with pytest.raises(RuntimeError,match="Unexpected unauthenticated hotel discovery state"):
                    deploy.check_directory("https://tag",{})
    with patch.object(deploy,"urlopen"):
        with pytest.raises(RuntimeError,match="Hotel inventory must require"):
            deploy.check_directory("https://tag",{})
    with pytest.raises(RuntimeError):
        deploy.check_directory("https://tag",{"website_hotels_enabled":True})


def test_openai_probe_is_read_only_and_never_prints_key(capsys):
    import io
    with patch.object(deploy.subprocess, "check_output", return_value=b"fixture-secret"), \
            patch.object(deploy, "urlopen", return_value=io.BytesIO(b'{"id":"gpt-6-luna"}')) as probe:
        deploy.verify_openai_access("OPENAI_API_KEY", "1", "gpt-6-luna")
        req = probe.call_args.args[0]
        assert req.get_method() == "GET"
        assert req.full_url == "https://api.openai.com/v1/models/gpt-6-luna"
        assert req.get_header("Authorization") == "Bearer fixture-secret"
        assert "fixture-secret" not in capsys.readouterr().out


def test_openai_reuse_requires_preserve_active(monkeypatch):
    monkeypatch.setenv("ROAMINGIQ_REUSE_OPENAI_SECRET", "1")
    monkeypatch.delenv("ROAMINGIQ_PRESERVE_ACTIVE_PAYPUR", raising=False)
    monkeypatch.delenv("ROAMINGIQ_PAYPUR_VERIFIED_SHA", raising=False)
    with patch.object(deploy, "describe", return_value=snapshot()), patch.object(deploy, "run") as run:
        with pytest.raises(RuntimeError, match="OpenAI secret reuse requires preserve-active mode"):
            deploy.release("0123456789", "/src")
        run.assert_not_called()


def test_openai_secret_binding_preserves_paypur(monkeypatch):
    from copy import deepcopy
    monkeypatch.setenv("ROAMINGIQ_REUSE_OPENAI_SECRET", "1")
    monkeypatch.setenv("ROAMINGIQ_PRESERVE_ACTIVE_PAYPUR", "1")
    monkeypatch.delenv("ROAMINGIQ_PAYPUR_VERIFIED_SHA", raising=False)
    before = snapshot()
    env = before["spec"]["template"]["spec"]["containers"][0]["env"]
    env.extend([{"name": k, "value": "true"} for k in ("PAYPUR_ENABLED", "PAYPUR_WEB_CHECKOUT_VERIFIED")])
    env.extend([{"name": k, "valueFrom": {"secretKeyRef": {"name": k, "key": "1"}}} for k in deploy.PAYPUR_KEYS])
    staged = deepcopy(before)
    new = deploy.SERVICE + "-verify-0123456789-000000"
    staged["status"]["latestReadyRevisionName"] = new
    staged["status"]["traffic"].append({"revisionName":new,"tag":"verify-0123456789-000000","url":"https://tag"})
    staged["spec"]["template"]["spec"]["containers"][0]["env"].append(
        {"name":"OPENAI_API_KEY","valueFrom":{"secretKeyRef":{"name":"OPENAI_API_KEY","key":"2"}}})
    live = deepcopy(staged)
    live["status"]["traffic"] = [{"revisionName":new,"percent":100}]
    with patch.object(deploy, "describe", side_effect=[before, staged, staged, live]), \
            patch.object(deploy, "run") as run, patch.object(deploy, "check"), \
            patch.object(deploy, "verify_source_bucket"), patch.object(deploy.os, "urandom", return_value=bytes(3)), \
            patch.object(deploy.subprocess, "run"), \
            patch.object(deploy, "payment_bindings", return_value={"OPENAI_API_KEY":("OPENAI_API_KEY","2")}), \
            patch.object(deploy, "verify_openai_access") as verify:
        deploy.release("0123456789", "/src")
        verify.assert_called_once_with("OPENAI_API_KEY","2","gpt-6-luna")
        args = run.call_args_list[0].args
        assert "--no-traffic" in args
        assert args[args.index("--update-secrets")+1] == "OPENAI_API_KEY=OPENAI_API_KEY:2"
        assert "--update-env-vars" not in args


def test_health_retry_handles_cold_start_without_weakening_checks():
    import io
    from urllib.error import HTTPError
    response = io.BytesIO(b'{"ready":true}')
    with patch.object(deploy,"urlopen",side_effect=[TimeoutError(),HTTPError("https://tag",503,"",{},None),response]) as request, patch.object(deploy.time,"sleep") as sleep:
        assert deploy.read_health("https://tag") == {"ready":True}
        assert request.call_count == 3
        assert sleep.call_count == 2


def test_health_retry_does_not_hide_authentication_errors():
    from urllib.error import HTTPError
    with patch.object(deploy,"urlopen",side_effect=HTTPError("https://tag",403,"",{},None)) as request:
        with pytest.raises(HTTPError):
            deploy.read_health("https://tag")
        request.assert_called_once()
