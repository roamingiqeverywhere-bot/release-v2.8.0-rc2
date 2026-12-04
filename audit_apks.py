import os
import subprocess
import datetime

apks = []
for root, dirs, files in os.walk("/"):
    if ".gradle" in root or "proc" in root or "sys" in root or "dev" in root or "lib" in root:
        continue
    for f in files:
        if f.endswith(".apk"):
            apks.append(os.path.abspath(os.path.join(root, f)))

apks = sorted(list(set(apks)))

print(f"=== ROAMINGIQ APK AUDIT REPORT ===")
print(f"Total APKs found: {len(apks)}\n")

target_sha256 = "7c502fb77196313a061041f3962c7953c6edb9dfbee06f520feeec8c9e296e4c"

for apk in apks:
    try:
        sz = os.path.getsize(apk)
        mtime = datetime.datetime.fromtimestamp(os.path.getmtime(apk)).strftime("%Y-%m-%d %H:%M:%S")
    except:
        continue
    print(f"----------------------------------------")
    print(f"Path: {apk}")
    print(f"Size: {sz} bytes ({sz/(1024*1024):.2f} MB)")
    print(f"Modified: {mtime}")
    
    try:
        aapt_out = subprocess.check_output(["/opt/android/sdk/build-tools/36.0.0/aapt", "dump", "badging", apk], stderr=subprocess.STDOUT).decode("utf-8", errors="replace")
        pkg, vc, vn = "Unknown", "Unknown", "Unknown"
        for line in aapt_out.splitlines():
            if line.startswith("package:"):
                parts = line.split()
                for p in parts:
                    if p.startswith("name="): pkg = p.split("=")[1].strip("'")
                    elif p.startswith("versionCode="): vc = p.split("=")[1].strip("'")
                    elif p.startswith("versionName="): vn = p.split("=")[1].strip("'")
        print(f"  Package ID: {pkg}")
        print(f"  Version: {vn} (Code: {vc})")
    except Exception as e:
        print(f"  AAPT Error: {e}")

    try:
        signer_out = subprocess.check_output(["/opt/android/sdk/build-tools/36.0.0/apksigner", "verify", "--print-certs", apk], stderr=subprocess.STDOUT).decode("utf-8", errors="replace")
        for line in signer_out.splitlines():
            if "SHA-256 digest:" in line:
                digest = line.split(":")[-1].strip().lower()
                print(f"  SHA-256: {digest}")
                if digest == target_sha256.lower():
                    print(f"  *** MATCH FOUND FOR ORIGINAL PRODUCTION CERTIFICATE (7C502FB7) ***")
            if "SHA-1 digest:" in line:
                print(f"  {line.strip()}")
    except Exception as e:
        print(f"  Apksigner Error: {e}")
