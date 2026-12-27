"""Release to the existing service only. No credential values are logged."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
from urllib.request import urlopen

PROJECT = "gen-lang-client-0216358619"
SERVICE = "roamingiq-backend"
REGION = "asia-south1"
ROOT = Path(__file__).resolve().parents[2]


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def output(*args):
    return subprocess.check_output(args, cwd=ROOT, text=True).strip()


def run(*args):
    return output("gcloud", "run", *args, "--region", REGION, "--project", PROJECT, "--quiet")


def describe():
    return json.loads(run("services", "describe", SERVICE, "--format=json"))


def serving(service):
    live = [r for r in service["status"]["traffic"] if r.get("percent")]
    require(len(live) == 1 and live[0]["percent"] == 100, "Unexpected split traffic")
    return live[0]["revisionName"]


def check(url, revision):
    def get(path):
        with urlopen(url + path, timeout=15) as response:
            return json.load(response)

    health = get("/health")
    db = health["database"]
    require(health.get("revision") == revision and health["ready"] is True
            and health["environment"] == "production" and db["active_engine"] == "postgresql"
            and db["connected"] is True, "Wrong revision or database unavailable")
    status = get("/api/v1/payments/credentials-status")
    require(status["gateway"] == "RAZORPAY" and status["checkout_enabled"] is False,
            "Expected paused Razorpay checkout")
    packages = get("/api/v1/packages?limit=1")["packages"]
    require(packages and packages[0].get("prorated_windows") is True, "Missing flexible dates")


def verify_source_bucket(service):
    annotations = service["metadata"].get("annotations", {})
    location = annotations.get("run.googleapis.com/build-source-location",
                               annotations.get("run.googleapis.com/source-location", ""))
    bucket = f"run-sources-{PROJECT}-{REGION}"
    if location:
        require(location.startswith("gs://") and "/" in location[5:], "Unknown staging location")
        bucket = location[5:].split("/", 1)[0]
    existing = output("gcloud", "storage", "buckets", "list", "--project", PROJECT,
                      "--format=value(name)").splitlines()
    require(bucket in existing, "Existing Cloud Run source bucket required. No bucket created.")


def release(sha, source):
    before = describe()
    previous = serving(before)
    require(before["status"]["latestReadyRevisionName"] == previous and
            before["status"].get("latestCreatedRevisionName", previous) == previous,
            "A different revision exists. Review traffic and service settings first.")
    require(not any(t.get("tag") for t in before["status"]["traffic"] if t.get("percent")),
            "Tagged traffic requires manual rollout")
    template = before["spec"]["template"]["spec"]
    require(len(template["containers"]) == 1, "Unexpected container configuration")
    env = {v["name"]: v for v in template["containers"][0].get("env", [])}
    for key in ("SEED_ON_STARTUP", "AUTO_MIGRATE_ON_STARTUP"):
        require(env.get(key, {}).get("value", "").lower() == "false", "Check " + key)
    require(env.get("ENVIRONMENT", {}).get("value", "").lower() in ("production", "prod"),
            "Expected production environment")
    require("DATABASE_URL" in env, "Missing database binding")
    for key in ("RAZORPAY_KEY_ID", "RAZORPAY_KEY_SECRET", "RAZORPAY_WEBHOOK_SECRET"):
        print(key, "secret reference" if "valueFrom" in env.get(key, {}) else
              "present" if key in env else "absent")
    verify_source_bucket(before)
    tag = "verify-" + sha[:10] + "-" + os.urandom(3).hex()
    revision = SERVICE + "-" + tag
    print("Staging", revision, "previous", previous, flush=True)
    run("deploy", SERVICE, "--source", source, "--no-traffic", "--tag", tag,
        "--revision-suffix", tag, "--format=none")
    try:
        staged = describe()
        require(serving(staged) == previous and staged["status"]["latestReadyRevisionName"] == revision,
                "Unexpected revision or traffic change")
        new = staged["spec"]["template"]["spec"]
        require(new["containers"][0].get("env") == template["containers"][0].get("env")
                and new.get("serviceAccountName") == template.get("serviceAccountName")
                and new.get("volumes") == template.get("volumes")
                and new["containers"][0].get("resources") == template["containers"][0].get("resources")
                and new["containers"][0].get("volumeMounts") == template["containers"][0].get("volumeMounts"), "Service configuration changed")
        url = next(t["url"] for t in staged["status"]["traffic"]
                   if t.get("tag") == tag and t["revisionName"] == revision)
        check(url, revision)
        subprocess.run(["python3", ROOT / "backend/scripts/smoke_test.py", "--base-url", url],
                       check=True)
        require(describe()["metadata"]["generation"] == staged["metadata"]["generation"],
                "Concurrent service change")
    except Exception:
        run("services", "update-traffic", SERVICE, "--remove-tags", tag)
        raise
    try:
        run("services", "update-traffic", SERVICE, "--to-revisions", revision + "=100",
            "--remove-tags", tag)
        live = describe()
        require(serving(live) == revision, "Traffic promotion failed")
        check(live["status"]["url"], revision)
    except Exception:
        if serving(describe()) == revision:
            run("services", "update-traffic", SERVICE, "--to-revisions", previous + "=100")
            require(serving(describe()) == previous, "Rollback failed")
        raise
    print("Verified", revision, "at 100% traffic", sha)


def main():
    sha = output("git", "rev-parse", "HEAD")
    require(output("git", "ls-remote", "origin", "refs/heads/main").split()[0] == sha,
            "Check out latest main first")
    require(not output("git", "status", "--porcelain", "--", "backend"), "Dirty backend")
    # Check prerequisites without provisioning services.
    os.environ["CLOUDSDK_CORE_DISABLE_PROMPTS"] = "1"
    os.environ["CLOUDSDK_CORE_DISABLE_USAGE_REPORTING"] = "1"
    billing = output("gcloud", "billing", "projects", "describe", PROJECT,
                     "--format=value(billingEnabled)")
    require(billing.lower() == "true", "Existing billing unavailable. No changes made.")
    enabled = output("gcloud", "services", "list", "--enabled", "--project", PROJECT,
                     "--format=value(config.name)").splitlines()
    for api in ("run", "cloudbuild", "artifactregistry", "storage"):
        require(api + ".googleapis.com" in enabled, "Missing API: " + api)
    output("gcloud", "artifacts", "repositories", "describe", "cloud-run-source-deploy",
           "--project", PROJECT, "--location", REGION, "--format=none")
    with tempfile.TemporaryDirectory() as source:
        archive = subprocess.check_output(["git", "archive", sha + ":backend"], cwd=ROOT)
        subprocess.run(["tar", "-xf", "-", "-C", source], input=archive, check=True)
        release(sha, source)


if __name__ == "__main__":
    main()
