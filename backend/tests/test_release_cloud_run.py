from unittest.mock import patch
import pytest
from backend.scripts import release_cloud_run as deploy


def snapshot(revision="old", candidate=False):
    traffic = [{"revisionName": revision, "percent": 100}]
    new = deploy.SERVICE + "-verify-0123456789-000000"
    if candidate:
        traffic.append({"revisionName": new, "tag": "verify-0123456789-000000", "url": "https://tag"})
    env = [{"name": k, "value": "false"} for k in ("SEED_ON_STARTUP", "AUTO_MIGRATE_ON_STARTUP")]
    env.append({"name": "DATABASE_URL", "valueFrom": {}})
    return {"metadata": {"generation": 1},
            "spec": {"template": {"spec": {"containers": [{"env": env}]}}},
            "status": {"url": "https://service", "traffic": traffic, "latestReadyRevisionName": new}}


@pytest.mark.parametrize("failure", ["candidate", "live", None])
def test_release_traffic(failure):
    new = snapshot()["status"]["latestReadyRevisionName"]
    states = [snapshot(), snapshot(candidate=True), snapshot(candidate=True),
              snapshot(new), snapshot(new), snapshot()]
    with patch.object(deploy, "describe", side_effect=states), patch.object(deploy, "run") as run, \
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
