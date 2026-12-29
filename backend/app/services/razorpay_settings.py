"""Write-only encrypted Razorpay settings; never expose credential material in API responses."""
import base64
import hashlib
import json
import os
import time
from cryptography.fernet import Fernet
from ..core.config import settings
from ..core.db import connect, connect_write_tx, lock_row_clause

SETTING = "razorpay_credentials_encrypted"

def _cipher():
    secret = os.getenv("ROAMINGIQ_PAYMENT_ENCRYPTION_KEY") or settings.JWT_SECRET_KEY
    if len(secret or "") < 32:
        raise ValueError("A stable server encryption secret is required.")
    return Fernet(base64.urlsafe_b64encode(hashlib.sha256(
        b"roamingiq/razorpay/credentials/v1\x00" + secret.encode("utf-8")).digest()))

def _environment():
    return {"key_id":settings.RAZORPAY_KEY_ID, "key_secret":settings.RAZORPAY_KEY_SECRET,
            "webhook_secret":settings.RAZORPAY_WEBHOOK_SECRET}

def _read(c):
    row = c.execute("SELECT value_json FROM platform_settings WHERE key=?", (SETTING,)).fetchone()
    if not row:
        return _environment(), False
    value = json.loads(row["value_json"])
    data = json.loads(_cipher().decrypt(value["ciphertext"].encode()).decode())
    if not all(isinstance(data.get(k),str) and data[k] for k in ("key_id","key_secret","webhook_secret")):
        raise ValueError("Incomplete encrypted credential record.")
    return data, True

def credentials():
    try:
        with connect() as c:
            return _read(c)[0]
    except Exception:
        return {"key_id":"","key_secret":"","webhook_secret":""}

def managed():
    try:
        with connect() as c:
            return _read(c)[1]
    except Exception:
        return False

def save_credentials(values, actor):
    from fastapi import HTTPException
    from urllib.request import Request, urlopen
    from urllib.error import HTTPError
    try:
        cipher = _cipher()
    except ValueError:
        raise HTTPException(409, "Server encryption is not configured.")
    key, secret, webhook = (values[k].strip() for k in ("key_id","key_secret","webhook_secret"))
    prefix = "rzp_live_" if settings.is_production_environment() else "rzp_test_"
    if not key.startswith(prefix) or not (12<=len(key)<=128 and 8<=len(secret)<=512 and 12<=len(webhook)<=512):
        raise HTTPException(422, "Enter a valid key ID, key secret and webhook secret for this environment.")
    try:
        authorization = base64.b64encode((key+":"+secret).encode()).decode()
        req = Request("https://api.razorpay.com/v1/orders?count=1",headers={"Authorization":"Basic "+authorization,"Accept":"application/json"})
        with urlopen(req,timeout=12) as response:
            if response.status!=200:
                raise ValueError("Unexpected gateway response")
    except HTTPError as exc:
        raise HTTPException(422 if exc.code in (400,401,403) else 502,"Razorpay credentials could not be authenticated.")
    except Exception:
        raise HTTPException(502,"Razorpay credential check unavailable.")
    new={"key_id":key,"key_secret":secret,"webhook_secret":webhook}
    encrypted=cipher.encrypt(json.dumps(new).encode()).decode()
    with connect_write_tx() as c:
        c.execute("INSERT INTO platform_settings(key,value_json,updated_at) VALUES ('razorpay_checkout','false',?) ON CONFLICT(key) DO NOTHING",(time.time(),))
        switch=c.execute("SELECT value_json FROM platform_settings WHERE key='razorpay_checkout'"+lock_row_clause(c)).fetchone()
        try:
            old, existing=_read(c)
        except Exception:
            raise HTTPException(409,"Stored credentials cannot be decrypted; restore the encryption key.")
        if old!=new and any(old.values()):
            if switch and switch["value_json"]=="true":
                raise HTTPException(409,"Pause checkout before rotating credentials.")
            pending=c.execute("SELECT COUNT(*) AS n FROM payment_orders WHERE gateway='RAZORPAY' AND status IN ('CREATED','PENDING','AUTHORIZED')").fetchone()
            if pending and pending["n"]:
                raise HTTPException(409,"Reconcile pending Razorpay orders before rotating credentials.")
        now=time.time()
        c.execute("""INSERT INTO platform_settings(key,value_json,updated_at) VALUES (?,?,?)
                  ON CONFLICT(key) DO UPDATE SET value_json=excluded.value_json,updated_at=excluded.updated_at""",
                  (SETTING,json.dumps({"ciphertext":encrypted,"version":1}),now))
        c.execute("UPDATE platform_settings SET value_json='true',updated_at=? WHERE key='razorpay_checkout'",(now,))
        c.execute("""INSERT INTO security_audit_logs(timestamp,event_type,user_id,actor_role,target_resource_id,status,details)
                     VALUES (?,?,?,?,?,?,?)""",(now,"RAZORPAY_SETTINGS_UPDATED",actor.get("user_id") or actor.get("sub"),
                     actor.get("role"),"razorpay_credentials","SUCCESS","Encrypted credentials saved; activation requested."))
    return {"configured":True,"activation_requested":True}
