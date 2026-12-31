"""Release to the existing service only. No credential values are logged."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
from urllib.request import urlopen
from urllib.error import HTTPError, URLError
import time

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


def check_directory(url, branding):
    require(not branding.get("website_hotels_enabled") and not branding.get("website_stays_enabled"),
            "Standalone hotel booking must stay disabled")
    try:
        with urlopen(url + "/api/v1/hotel-discovery?q=Pune&limit=2", timeout=15):
            raise RuntimeError("Hotel inventory must require authenticated pass access")
    except HTTPError as exc:
        require(exc.code in (401, 403), "Unexpected unauthenticated hotel discovery state")


def read_health(url):
    """Retry only transient transport failures; never accept an unhealthy response."""
    for attempt in range(3):
        try:
            with urlopen(url.rstrip("/") + "/health", timeout=30) as response:
                return json.load(response)
        except HTTPError as exc:
            if exc.code not in (502, 503, 504) or attempt == 2:
                raise
        except (TimeoutError, URLError, ConnectionError):
            if attempt == 2:
                raise
        print("Health request temporarily unavailable; retrying", flush=True)
        time.sleep(2 * (attempt + 1))


def check(url, revision, bind=False, bind_paypur=False, active=False, free_hotels=False):
    def get(path):
        with urlopen(url + path, timeout=15) as response:
            return json.load(response)

    health = read_health(url)
    db = health["database"]
    require(health.get("revision") == revision and health["ready"] is True
            and health["environment"] == "production" and db["active_engine"] == "postgresql"
            and db["connected"] is True, "Wrong revision or database unavailable")
    branding = get("/api/v1/admin/branding/public")["branding"]
    check_directory(url, branding)
    if free_hotels:
        if branding.get("website_hotel_discovery_enabled") is True:
            directory = get("/api/v1/hotel-discovery/public?q=Pune&limit=2")
            require(isinstance(directory.get("results"), list), "Free hotel directory unavailable")
        else:
            try:
                get("/api/v1/hotel-discovery/public?q=Pune&limit=2")
            except HTTPError as exc:
                require(exc.code == 503, "Unexpected disabled free directory state")
            else:
                raise RuntimeError("Disabled free directory must not expose results")
    status = get("/api/v1/payments/credentials-status")
    require(status["gateway"] == "RAZORPAY" and status["checkout_enabled"] is False,
            "Expected paused Razorpay checkout")
    if bind:
        require(status.get("merchant_configured") is True, "Missing Razorpay configuration")
    paypur = get("/api/v1/payments/paypur/readiness")
    require(paypur.get("gateway") == "PAYPUR" and paypur.get("checkout_enabled") is active,
            "Unexpected PayPur checkout state")
    if active:
        require(paypur.get("mode") == "ACTIVE" and paypur.get("merchant_configured") is True,
                "PayPur activation failed")
        try:
            get("/api/v1/payments/paypur/status/release-check")
        except HTTPError as exc:
            require(exc.code in (401, 403), "Unexpected PayPur order status response")
        else:
            raise RuntimeError("PayPur order status must require authentication")
    if bind_paypur:
        require(paypur.get("merchant_configured") is True, "Missing PayPur configuration")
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


PAYMENT_KEYS = ("RAZORPAY_KEY_ID", "RAZORPAY_KEY_SECRET", "RAZORPAY_WEBHOOK_SECRET")


PAYPUR_KEYS = ("PAYPUR_API_KEY", "PAYPUR_SIGNING_SECRET")


def payment_bindings(env, keys=PAYMENT_KEYS):
    """Resolve existing references or unique matching names, without changing IAM."""
    import re
    refs = {}
    names = None
    for key in keys:
        current = env.get(key, {})
        require("value" not in current, f"{key}: review existing literal binding in Cloud Run")
        ref = current.get("valueFrom", {}).get("secretKeyRef", {})
        name = ref.get("name")
        if not name:
            if names is None:
                names = output("gcloud", "secrets", "list", "--project", PROJECT,
                               "--format=value(name)").splitlines()
            matches = [n.split("/")[-1] for n in names
                       if n.split("/")[-1].upper().replace("-", "_") == key]
            require(len(matches) == 1, f"{key}: no unique matching Secret Manager entry")
            name = matches[0]
        require(bool(re.fullmatch(r"[A-Za-z0-9_-]+", name)), "Review cross-project secret")
        version = ref.get("key", "latest")
        info = json.loads(output("gcloud", "secrets", "versions", "describe", version,
                                 "--secret", name, "--project", PROJECT, "--format=json"))
        number = info["name"].split("/")[-1]
        require(info["state"] == "ENABLED" and number.isdecimal(), f"{key}: version unavailable")
        refs[key] = (name, number)
        print(key, "bound" if ref else "found, pending binding", "version", number)
    require(len({v[0] for v in refs.values()}) == len(keys), "Separate payment secrets required")
    return refs


def verify_gateway(refs):
    """Check API authentication. Only test credentials may create an unpaid test order."""
    import base64
    import http.client
    def read(key):
        name, number = refs[key]
        return base64.urlsafe_b64decode(subprocess.check_output(["gcloud", "secrets", "versions", "access", number,
                                        "--secret", name, "--project", PROJECT, "--format=get(payload.data)"]).strip())
    key = read(PAYMENT_KEYS[0])
    require(key.startswith((b"rzp_test_", b"rzp_live_")), "Unknown Razorpay key mode")
    test = key.startswith(b"rzp_test_")
    print("Razorpay mode:", "TEST" if test else "LIVE")
    secret = read(PAYMENT_KEYS[1])
    require(key == key.strip() and secret and secret == secret.strip(), "Check key formatting")
    auth = base64.b64encode(key + b":" + secret).decode("ascii")
    connection = http.client.HTTPSConnection("api.razorpay.com", timeout=15)
    try:
        connection.request("POST" if test else "GET", "/v1/orders" if test else "/v1/orders?count=1",
                           body=json.dumps({"amount":9900,"currency":"INR"}) if test else None,
                           headers={"Authorization":"Basic " + auth,"Content-Type":"application/json"})
        response = connection.getresponse()
        require(response.status == 200, f"Razorpay API returned HTTP {response.status}")
        if test:
            order = json.load(response)
            require(order["amount"] == 9900 and order["currency"] == "INR"
                    and order["status"] == "created", "Unexpected test order")
            print("Unpaid test order verified. No payment submitted.")
        else:
            print("Live API authentication verified by read-only request.")
    finally:
        connection.close()
    return not test


def verify_openai_access(name, version, model):
    """Read existing secret in memory; model lookup does not generate tokens."""
    from urllib.request import Request
    from urllib.parse import quote
    require(model and len(model) <= 120, "Invalid OpenAI model")
    key = subprocess.check_output(["gcloud", "secrets", "versions", "access", version,
                                   "--secret", name, "--project", PROJECT]).decode().strip()
    require(bool(key), "OpenAI secret is empty")
    request = Request("https://api.openai.com/v1/models/" + quote(model, safe=""),
                      headers={"Authorization": "Bearer " + key})
    try:
        with urlopen(request, timeout=15) as response:
            data = json.load(response)
            require(data.get("id") == model, "Unexpected OpenAI model response")
    except HTTPError as exc:
        raise RuntimeError(f"OpenAI model lookup returned HTTP {exc.code}; review existing project access") from None
    print("OpenAI model access verified:", model, "(no generated tokens)")


def release(sha, source, bind=False, bind_paypur=False):
    # Operator attests merchant and settlement verification for this exact release.
    # Never combine activation with discovery or rotation of credentials.
    approval = os.getenv("ROAMINGIQ_PAYPUR_VERIFIED_SHA", "")
    preserve_active = os.getenv("ROAMINGIQ_PRESERVE_ACTIVE_PAYPUR") == "1"
    require(not preserve_active or (not approval and not bind and not bind_paypur),
            "Preserving active checkout cannot be combined with activation or secret binding")
    active = bool(approval) or preserve_active
    require(not approval or (approval == sha and not bind and not bind_paypur),
            "Activation requires the verified commit and a separate credential rollout")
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
    require(not (bind and bind_paypur), "Select only one gateway to bind per release")
    verified = env.get("PAYPUR_WEB_CHECKOUT_VERIFIED", {"value":"false"}).get("value", "")
    if preserve_active:
        require(verified == "true" and env.get("PAYPUR_ENABLED", {}).get("value", "").lower() == "true",
                "Preserve mode requires existing active PayPur flags")
        check(before["status"]["url"], previous, active=True)
    else:
        require(verified.lower() in ("false","0","no"),
                "PayPur activation must be off during guarded release")
    options = []
    expected = dict(env)
    if active:
        for key in PAYPUR_KEYS:
            ref = env.get(key, {}).get("valueFrom", {}).get("secretKeyRef", {})
            require(ref.get("name") and str(ref.get("key", "")).isdecimal(),
                    f"{key}: require an existing pinned secret version")
        require(env[PAYPUR_KEYS[0]]["valueFrom"]["secretKeyRef"]["name"] !=
                env[PAYPUR_KEYS[1]]["valueFrom"]["secretKeyRef"]["name"],
                "Separate PayPur secrets required")
        if not preserve_active:
            flags = ("PAYPUR_ENABLED", "PAYPUR_WEB_CHECKOUT_VERIFIED")
            for key in flags:
                require("valueFrom" not in env.get(key, {}), "Unexpected secret flag")
                expected[key] = {"name": key, "value": "true"}
            options = ["--update-env-vars", ",".join(k + "=true" for k in flags)]
    if bind:
        for flag in ("RAZORPAY_LIFECYCLE_VERIFIED", "RAZORPAY_CHECKOUT_ENABLED"):
            require(env.get(flag, {"value":"false"}).get("value", "").lower() in ("false","0","no"),
                    "Checkout interlocks must be off before binding")
        refs = payment_bindings(env)
        require(verify_gateway(refs), "Test credentials cannot be bound to production")
        options = ["--update-secrets", ",".join(f"{k}={n}:{v}" for k,(n,v) in refs.items())]
        for k,(name,version) in refs.items():
            expected[k] = {"name":k,"valueFrom":{"secretKeyRef":{"name":name,"key":version}}}
    if bind_paypur:
        refs = payment_bindings(env, PAYPUR_KEYS)
        # Bind only existing, enabled, nonempty secrets. Presence is not
        # merchant verification: payment activation remains disabled.
        for key, (name, version) in refs.items():
            value = subprocess.check_output(["gcloud", "secrets", "versions", "access", version,
                                             "--secret", name, "--project", PROJECT])
            require(bool(value.strip()), f"{key}: empty secret")
        options = ["--update-secrets", ",".join(f"{k}={n}:{v}" for k,(n,v) in refs.items())]
        for k,(name,version) in refs.items():
            expected[k] = {"name":k,"valueFrom":{"secretKeyRef":{"name":name,"key":version}}}
    if os.getenv("ROAMINGIQ_REUSE_OPENAI_SECRET") == "1":
        require(preserve_active and not bind and not bind_paypur and not approval,
                "OpenAI secret reuse requires preserve-active mode")
        refs = payment_bindings(env, ("OPENAI_API_KEY",))
        name, version = refs["OPENAI_API_KEY"]
        model_env = env.get("OPENAI_MODEL", {})
        require("valueFrom" not in model_env, "Review secret-backed OpenAI model setting")
        model = model_env.get("value") or "gpt-6-luna"
        verify_openai_access(name, version, model)
        options = ["--update-secrets", f"OPENAI_API_KEY={name}:{version}"]
        expected["OPENAI_API_KEY"] = {"name":"OPENAI_API_KEY",
                                     "valueFrom":{"secretKeyRef":{"name":name,"key":version}}}
    verify_source_bucket(before)
    tag = "verify-" + sha[:10] + "-" + os.urandom(3).hex()
    revision = SERVICE + "-" + tag
    print("Staging", revision, "previous", previous, flush=True)
    run("deploy", SERVICE, "--source", source, "--no-traffic", "--tag", tag,
        "--revision-suffix", tag, "--format=none", *options)
    try:
        staged = describe()
        require(serving(staged) == previous and staged["status"]["latestReadyRevisionName"] == revision,
                "Unexpected revision or traffic change")
        new = staged["spec"]["template"]["spec"]
        require({v["name"]:v for v in new["containers"][0].get("env", [])} == expected
                and new.get("serviceAccountName") == template.get("serviceAccountName")
                and new.get("volumes") == template.get("volumes")
                and new["containers"][0].get("resources") == template["containers"][0].get("resources")
                and new["containers"][0].get("volumeMounts") == template["containers"][0].get("volumeMounts"), "Service configuration changed")
        url = next(t["url"] for t in staged["status"]["traffic"]
                   if t.get("tag") == tag and t["revisionName"] == revision)
        check(url, revision, bind, bind_paypur, active, free_hotels=True)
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
        check(live["status"]["url"], revision, bind, bind_paypur, active, free_hotels=True)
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
        release(sha, source, bind=os.getenv("ROAMINGIQ_BIND_RAZORPAY") == "1",
                bind_paypur=os.getenv("ROAMINGIQ_BIND_PAYPUR") == "1")


if __name__ == "__main__":
    main()
