import os
import sys
import json
import subprocess
import hashlib

EXPECTED_PKG = "com.roamingiq.app.next"
EXPECTED_VERSION_NAME = "2.8.1"
EXPECTED_VERSION_CODE = "273"
KEYSTORE_PATH = os.environ.get(
    "RELEASE_STORE_FILE",
    os.path.expanduser("~/roamingiq-signing/roamingiq-production-v2.jks"),
)
KEY_ALIAS = os.environ.get("RELEASE_KEY_ALIAS", "roamingiq-prod-v2")
STORE_PASS = os.environ.get("RELEASE_STORE_PASSWORD", "")
EXPECTED_SHA256 = os.environ.get(
    "EXPECTED_RELEASE_CERT_SHA256",
    "7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e",
).lower().replace(":", "").strip()
DEBUG_SHA256_BLOCKLIST = {
    "61ecdb150b2786e0239d26d60d84c49e2e52494727637156298afe6533752ffa",
    "61ecdb153c1817e72be7d75fee05139457c184881f683ea4faad29b895cd478a",
}
ABANDONED_OLD_SHA256 = "f7d967ca2b1f3b91fd9f889652c2532f45964cfc0bd1996dcfd81097c36e3747"


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def main() -> int:
    print("=" * 68)
    print("ROAMINGIQ 2.8.1 — PERMANENT SIGNING IDENTITY (next) VERIFICATION AUDIT")
    print("=" * 68)

    # 1. Gradle Identity Configuration Check
    print("\n[1] Android Application Identity Configuration Check:")
    with open("app/build.gradle.kts", "r", encoding="utf-8") as f:
        gradle_content = f.read()

    has_pkg = f'applicationId = "{EXPECTED_PKG}"' in gradle_content
    has_vcode = f"versionCode = {EXPECTED_VERSION_CODE}" in gradle_content
    has_vname = f'versionName = "{EXPECTED_VERSION_NAME}"' in gradle_content
    has_v2_alias = '"roamingiq-prod-v2"' in gradle_content or '"roamingiq_prod_v2"' in gradle_content
    has_fail_closed = "VerifyReleaseSigningConfigTask" in gradle_content

    print(f"  - Application ID ({EXPECTED_PKG}):       {'PASS' if has_pkg else 'FAIL'}")
    print(f"  - Version Name ({EXPECTED_VERSION_NAME}):                 {'PASS' if has_vname else 'FAIL'}")
    print(f"  - Version Code ({EXPECTED_VERSION_CODE}):                   {'PASS' if has_vcode else 'FAIL'}")
    print(f"  - Default Alias (roamingiq-prod-v2):  {'PASS' if has_v2_alias else 'FAIL'}")
    print(f"  - Fail-Closed Release Guard:          {'PASS' if has_fail_closed else 'FAIL'}")

    if not all([has_pkg, has_vcode, has_vname, has_v2_alias, has_fail_closed]):
        print("CONFIGURATION ERROR: app/build.gradle.kts failed RoamingIQ 2.8.1 production package/signing checks.")
        return 1

    # 2. Keystore File & Certificate Fingerprint Verification (never prints passwords)
    print("\n[2] Keystore File & Certificate Check:")
    print(f"  - Target keystore path: {KEYSTORE_PATH}")
    print(f"  - Target alias:         {KEY_ALIAS}")
    candidate_paths = [
        KEYSTORE_PATH,
        os.path.expanduser("~/roamingiq-signing/roamingiq-production-v2.jks"),
        "roamingiq-production-v2.jks",
        "/app/applet/roamingiq-production-v2.jks",
    ]
    actual_path = next((p for p in candidate_paths if p and os.path.isfile(p)), "")
    if not actual_path:
        print("  - STATUS: NOT FOUND IN WORKSPACE")
        print("  - ACTION: Provide ~/roamingiq-signing/roamingiq-production-v2.jks (or set RELEASE_STORE_FILE) and set RELEASE_STORE_PASSWORD / RELEASE_KEY_PASSWORD / RELEASE_KEY_ALIAS=roamingiq-prod-v2.")
        return 1

    if os.path.basename(actual_path).lower() == "debug.keystore":
        print("  - STATUS: REJECTED — debug.keystore is forbidden for release builds.")
        return 1

    if not STORE_PASS:
        print("  - STATUS: BLOCKED — RELEASE_STORE_PASSWORD is unset.")
        return 1

    output = ""
    env = os.environ.copy()
    env["KEYTOOL_STOREPASS"] = STORE_PASS
    for candidate_alias in dict.fromkeys([KEY_ALIAS, "roamingiq-prod-v2", "roamingiq_prod_v2"]):
        try:
            cmd = [
                "keytool", "-list", "-v",
                "-keystore", actual_path,
                "-storepass:env", "KEYTOOL_STOREPASS",
                "-alias", candidate_alias,
            ]
            output = subprocess.check_output(cmd, stderr=subprocess.STDOUT, env=env).decode("utf-8", errors="replace")
            break
        except subprocess.CalledProcessError:
            continue
    if not output:
        print("  - STATUS: FAILED — keytool could not open keystore or alias (credentials redacted).")
        return 1

    actual_sha256_colon = ""
    sig_alg = ""
    for line in output.splitlines():
        s = line.strip()
        if s.startswith("SHA256:") or s.startswith("SHA-256:"):
            actual_sha256_colon = s.split(":", 1)[1].strip().upper()
        elif s.startswith("Signature algorithm name:"):
            sig_alg = s.split(":", 1)[1].strip()

    actual_sha256_hex = actual_sha256_colon.replace(":", "").lower()
    if not actual_sha256_hex:
        print("  - STATUS: FAILED — could not parse SHA-256 certificate fingerprint.")
        return 1

    print(f"  - Keystore Certificate SHA-256: {actual_sha256_colon}")
    if sig_alg:
        print(f"  - Signature Algorithm:          {sig_alg}")

    if actual_sha256_hex in DEBUG_SHA256_BLOCKLIST:
        print("  - STATUS: REJECTED — Keystore matches a blocked Android Debug certificate.")
        return 1
    if actual_sha256_hex == ABANDONED_OLD_SHA256:
        print("  - STATUS: WARNING — Keystore matches abandoned old F7:D9 identity, not v2.")
        return 1
    if EXPECTED_SHA256 and actual_sha256_hex != EXPECTED_SHA256:
        print("  - STATUS: FAILED — Keystore SHA-256 does not match EXPECTED_RELEASE_CERT_SHA256.")
        return 1

    # 3. Optional Release APK Verification (when path passed as argv[1])
    if len(sys.argv) > 1:
        apk_path = sys.argv[1]
        print(f"\n[3] Release APK Verification: {apk_path}")
        if not os.path.isfile(apk_path) or os.path.getsize(apk_path) == 0:
            print("  - STATUS: FAILED — APK missing or empty.")
            return 1

        sdk_root = os.environ.get("ANDROID_SDK_ROOT") or os.environ.get("ANDROID_HOME") or "/opt/android/sdk"
        build_tools_root = os.path.join(sdk_root, "build-tools")
        bt_versions = sorted(os.listdir(build_tools_root)) if os.path.isdir(build_tools_root) else []
        bt_dir = os.path.join(build_tools_root, bt_versions[-1]) if bt_versions else ""
        apksigner = os.path.join(bt_dir, "apksigner") if bt_dir else "apksigner"
        aapt = os.path.join(bt_dir, "aapt") if bt_dir else "aapt"

        signer_out = subprocess.check_output(
            [apksigner, "verify", "--verbose", "--print-certs", apk_path],
            stderr=subprocess.STDOUT,
        ).decode("utf-8", errors="replace")

        apk_signer_hex = ""
        # apksigner output differs across Android Build Tools versions:
        # older versions print "Signer #1 certificate SHA-256 digest:",
        # newer versions print e.g. "V3.0 Signer: certificate SHA-256 digest:".
        fingerprint_marker = "certificate SHA-256 digest:"
        for line in signer_out.splitlines():
            if fingerprint_marker in line:
                apk_signer_hex = line.split(fingerprint_marker, 1)[1].strip().replace(":", "").lower()
                break

        if apk_signer_hex != actual_sha256_hex:
            print(f"  - STATUS: FAILED — APK signer ({apk_signer_hex}) != keystore cert ({actual_sha256_hex}).")
            return 1

        badging = subprocess.check_output([aapt, "dump", "badging", apk_path], stderr=subprocess.STDOUT).decode("utf-8", errors="replace")
        is_debuggable = "application-debuggable" in badging
        pkg_ok = f"package: name='{EXPECTED_PKG}' versionCode='{EXPECTED_VERSION_CODE}' versionName='{EXPECTED_VERSION_NAME}'" in badging
        if is_debuggable:
            print("  - STATUS: FAILED — application-debuggable flag is present.")
            return 1
        if not pkg_ok:
            print("  - STATUS: FAILED — Package/version mismatch in APK badging.")
            return 1

        apk_sha = sha256_file(apk_path)
        apk_size = os.path.getsize(apk_path)
        print(f"  - APK Size:      {apk_size:,} bytes")
        print(f"  - APK SHA-256:   {apk_sha}")
        print(f"  - Debuggable:    false")
        print(f"  - Signer Match:  VERIFIED ({actual_sha256_colon})")

        # Emit verification manifest JSON snippet for backend release gate
        manifest = {
            "package_name": EXPECTED_PKG,
            "version_name": EXPECTED_VERSION_NAME,
            "version_code": int(EXPECTED_VERSION_CODE),
            "build_type": "RELEASE",
            "signing_status": "RELEASE_SIGNED_VERIFIED",
            "signer_sha256": actual_sha256_colon,
            "debuggable": False,
            "sha256": apk_sha,
            "size_bytes": apk_size,
        }
        print("\nVerified Release Manifest JSON:")
        print(json.dumps(manifest, indent=2))

    print("\nVERIFICATION COMPLETE.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
