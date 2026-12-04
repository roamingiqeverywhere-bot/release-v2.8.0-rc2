import os
import hashlib
import subprocess

def sha256sum(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        while chunk := f.read(8192):
            h.update(chunk)
    return h.hexdigest()

files = [
    "APK_DOWNLOADS/RoamingIQ-LATEST-PRODUCTION.apk",
    "APK_DOWNLOADS/RoamingIQ-2.2.0-RELEASE.apk",
    "APK_DOWNLOADS/RoamingIQ-2.2.0-DEBUG.apk",
    "APK_DOWNLOADS/RoamingIQ-2.2.0-RELEASE-Bundle.zip"
]

print("=== 1. BINARY FILE LOCATION & SIZE VERIFICATION ===")
hashes = {}
for path in files:
    if os.path.exists(path):
        sz = os.path.getsize(path)
        h = sha256sum(path)
        hashes[path] = h
        print(f"File: {path}")
        print(f"  Non-zero size: {sz > 0} ({sz / (1024*1024):.2f} MB, {sz} bytes)")
        print(f"  SHA-256: {h}")

print("\n=== 2. RELEASE APK IDENTICAL HASH COMPARISON ===")
rel1 = hashes.get("APK_DOWNLOADS/RoamingIQ-LATEST-PRODUCTION.apk")
rel2 = hashes.get("APK_DOWNLOADS/RoamingIQ-2.2.0-RELEASE.apk")
print(f"LATEST-PRODUCTION vs 2.2.0-RELEASE hashes identical: {rel1 == rel2}")
print(f"  Hash: {rel1}")

print("\n=== 3. TOOLING VERIFICATION ===")
apk_prod = "APK_DOWNLOADS/RoamingIQ-LATEST-PRODUCTION.apk"
aapt_cmd = ["/opt/android/sdk/build-tools/36.0.0/aapt", "dump", "badging", apk_prod]
aapt_res = subprocess.check_output(aapt_cmd).decode("utf-8", errors="replace")
for line in aapt_res.splitlines()[:5]:
    print("  " + line)

signer_cmd = ["/opt/android/sdk/build-tools/36.0.0/apksigner", "verify", "--verbose", "--print-certs", apk_prod]
signer_res = subprocess.check_output(signer_cmd).decode("utf-8", errors="replace")
print("\n--- APKSIGNER CERT FINGERPRINT ---")
for line in signer_res.splitlines():
    if "SHA-256 digest" in line or "Verified using" in line or "Signer #1" in line:
        print("  " + line)

align_cmd = ["/opt/android/sdk/build-tools/36.0.0/zipalign", "-c", "-v", "4", apk_prod]
align_res = subprocess.check_output(align_cmd).decode("utf-8", errors="replace")
print("\n--- ZIPALIGN VERIFICATION ---")
print("  " + align_res.splitlines()[-1])

print("\n=== 4. DEX SCREEN COMPONENT VERIFICATION ===")
dexdump_cmd = ["/opt/android/sdk/build-tools/36.0.0/dexdump", apk_prod]
dexdump_res = subprocess.check_output(dexdump_cmd).decode("utf-8", errors="replace")
found_classes = set()
for line in dexdump_res.splitlines():
    if "Class descriptor" in line and any(k in line for k in ["AdminPortal", "OperatorPortal", "HomeFeed", "AdminLogin", "OperatorLogin"]):
        cls_name = line.strip().split()[-1].strip("';")
        found_classes.add(cls_name)

print("Screen components verified in release DEX:")
for c in sorted(found_classes):
    print("  " + c)
