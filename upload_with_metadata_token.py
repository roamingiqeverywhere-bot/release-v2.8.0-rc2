#!/usr/bin/env python3
import sys
import os
import json
import urllib.request
import hashlib

ARCHIVE_PATH = "/app/applet/RoamingIQ_2.7_FINAL_SOURCE.zip"
EXPECTED_SIZE = 59903517
EXPECTED_SHA = "cc1a9c57d724606ec2176171188b463d5eab85df3044d84203d95df7b6926638"

def get_metadata_token():
    req = urllib.request.Request(
        "http://metadata.google.internal/computeMetadata/v1/instance/service-accounts/default/token",
        headers={"Metadata-Flavor": "Google"}
    )
    with urllib.request.urlopen(req) as resp:
        data = json.loads(resp.read().decode())
        return data["access_token"]

def main():
    if len(sys.argv) < 2:
        print("Usage: upload_with_metadata_token.py <BUCKET_NAME>")
        sys.exit(1)

    bucket = sys.argv[1].replace("gs://", "").rstrip("/")
    object_name = "RoamingIQ_2.7_FINAL_SOURCE.zip"

    # 1. Verify local archive
    if not os.path.exists(ARCHIVE_PATH):
        print(f"ERROR: Local archive not found at {ARCHIVE_PATH}")
        sys.exit(1)

    actual_size = os.path.getsize(ARCHIVE_PATH)
    if actual_size != EXPECTED_SIZE:
        print(f"ERROR: Size mismatch! Expected {EXPECTED_SIZE}, got {actual_size}")
        sys.exit(1)

    sha = hashlib.sha256()
    with open(ARCHIVE_PATH, "rb") as f:
        while chunk := f.read(1024 * 1024):
            sha.update(chunk)
    actual_sha = sha.hexdigest()
    if actual_sha != EXPECTED_SHA:
        print(f"ERROR: SHA mismatch! Expected {EXPECTED_SHA}, got {actual_sha}")
        sys.exit(1)

    print(f"Local archive verified OK (Size: {actual_size} bytes, SHA-256: {actual_sha})")

    # 2. Get auth token from Google Cloud metadata
    token = get_metadata_token()
    print("Obtained authenticated Google Cloud service account token.")

    # 3. Upload to GCS
    upload_url = f"https://storage.googleapis.com/upload/storage/v1/b/{bucket}/o?uploadType=media&name={object_name}"
    print(f"Uploading {actual_size} bytes to gs://{bucket}/{object_name}...")

    with open(ARCHIVE_PATH, "rb") as f:
        data = f.read()

    req = urllib.request.Request(
        upload_url,
        data=data,
        headers={
            "Authorization": f"Bearer {token}",
            "Content-Type": "application/zip",
            "Content-Length": str(len(data))
        },
        method="POST"
    )

    try:
        with urllib.request.urlopen(req) as resp:
            resp_data = json.loads(resp.read().decode())
            print(f"UPLOAD HTTP STATUS: {resp.status}")
            print(f"REMOTE OBJECT NAME: {resp_data.get('name')}")
            print(f"REMOTE SIZE:        {resp_data.get('size')} bytes")
            print(f"REMOTE MD5:         {resp_data.get('md5Hash')}")
            print(f"REMOTE CRC32C:      {resp_data.get('crc32c')}")
            print("UPLOAD COMPLETED AND CONFIRMED 100% OK!")
    except urllib.error.HTTPError as e:
        print(f"UPLOAD FAILED: HTTP {e.code} - {e.read().decode()}")
        sys.exit(1)
    except Exception as e:
        print(f"UPLOAD ERROR: {e}")
        sys.exit(1)

if __name__ == "__main__":
    main()
