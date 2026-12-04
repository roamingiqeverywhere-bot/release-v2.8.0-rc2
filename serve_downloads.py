#!/usr/bin/env python3
import http.server
import socketserver
import os
import sys
import json

PORT = 3000
DIRECTORY = "/app/applet/public"
DOWNLOAD_COUNT = 128

class APKDownloadHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=DIRECTORY, **kwargs)

    def _send_json(self, payload, status=200):
        body = json.dumps(payload).encode("utf-8")
        self.send_response(status)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
        self.send_header("Access-Control-Allow-Origin", "*")
        self.end_headers()
        self.wfile.write(body)

    def do_POST(self):
        global DOWNLOAD_COUNT
        clean_path = self.path.split("?")[0]
        if clean_path in ("/api/v1/app/download-count", "/api/v1/app/apk-metadata"):
            DOWNLOAD_COUNT += 1
            self._send_json({"download_count": DOWNLOAD_COUNT})
            return
        self.send_error(404, "Endpoint not found")

    def do_GET(self):
        global DOWNLOAD_COUNT
        clean_path = self.path.split("?")[0]
        if clean_path == "/api/v1/app/download-count":
            self._send_json({"download_count": DOWNLOAD_COUNT})
            return
        if clean_path == "/api/v1/app/apk-metadata":
            from datetime import datetime, timezone
            rel_apk = os.path.join(DIRECTORY, "apk_downloads", "RoamingIQ-2.7.1-release-unsigned.apk")
            dbg_apk = os.path.join(DIRECTORY, "apk_downloads", "RoamingIQ-PHASE2-DEBUG.apk")
            apk_file = rel_apk if os.path.isfile(rel_apk) else dbg_apk
            if os.path.isfile(apk_file):
                mtime = os.path.getmtime(apk_file)
                last_updated = datetime.fromtimestamp(mtime, tz=timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
            else:
                last_updated = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
            self._send_json({
                "package_name": "com.roamingiq.app.next",
                "version_name": "2.7.1",
                "version_code": 271,
                "release_ready": False,
                "signing_status": "PENDING_RELEASE_SIGNING",
                "build_type": "RELEASE_UNSIGNED_READY_FOR_CLOUDSHELL_SIGNING",
                "found": os.path.isfile(apk_file),
                "download_count": DOWNLOAD_COUNT,
                "last_updated": last_updated,
                "updated_at": last_updated,
                "unsigned_release_download_url": "/apk_downloads/RoamingIQ-2.7.1-release-unsigned.apk",
                "cloudshell_signer_url": "/apk_downloads/cloudshell_sign_update.sh",
                "debug_download_url": "/apk_downloads/RoamingIQ-PHASE2-DEBUG.apk",
                "expected_signer_alias": "roamingiq_prod_v2",
                "expected_signer_sha256": "7896963cc2095b4cbd5dfc4e10d9a6289927e6afee0913f662ddbd301d9a882e"
            })
            return
        if clean_path in ("/", "/index.html"):
            self.path = "/index.html"
        elif clean_path.startswith("/public/apk_downloads/"):
            self.path = clean_path[len("/public"):]
        elif clean_path in ("/RoamingIQ-2.1-FINAL.apk", "/RoamingIQ-NEXT-DEBUG.apk", "/download-apk"):
            target = "RoamingIQ-2.1-FINAL.apk" if "FINAL" in clean_path or clean_path == "/download-apk" else "RoamingIQ-NEXT-DEBUG.apk"
            self.path = f"/apk_downloads/{target}"
        if self.path.split("?")[0].endswith(".apk"):
            DOWNLOAD_COUNT += 1
        super().do_GET()

    def end_headers(self):
        clean_path = self.path.split("?")[0]
        if clean_path.endswith(".apk"):
            filename = os.path.basename(clean_path) or "RoamingIQ-2.1-FINAL.apk"
            self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            self.send_header("Content-Type", "application/vnd.android.package-archive")
            self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
            self.send_header("Access-Control-Allow-Origin", "*")
        elif clean_path.endswith(".zip"):
            filename = os.path.basename(clean_path)
            self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            self.send_header("Content-Type", "application/zip")
            self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
            self.send_header("Access-Control-Allow-Origin", "*")
        elif clean_path.endswith(".tar.gz") or clean_path.endswith(".tgz"):
            filename = os.path.basename(clean_path)
            self.send_header("Content-Disposition", f'attachment; filename="{filename}"')
            self.send_header("Content-Type", "application/gzip")
            self.send_header("Cache-Control", "no-cache, no-store, must-revalidate")
            self.send_header("Access-Control-Allow-Origin", "*")
        super().end_headers()

def run():
    socketserver.TCPServer.allow_reuse_address = True
    with socketserver.TCPServer(("", PORT), APKDownloadHandler) as httpd:
        print(f"Serving RoamingIQ APK download portal from {DIRECTORY} on port {PORT}...")
        httpd.serve_forever()

if __name__ == "__main__":
    run()
