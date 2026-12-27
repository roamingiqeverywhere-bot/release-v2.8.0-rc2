import asyncio
import hashlib
import os
import re
import time
import uuid
import json
import logging
import urllib.parse
import urllib.request
from pathlib import Path
from typing import Dict, Any, Optional, Tuple
from ..core.config import settings

ALLOWED_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".gif", ".mp4", ".mov"}
MAX_FILE_SIZE_BYTES = 25 * 1024 * 1024  # 25 MB


class CloudinaryNotConfiguredError(RuntimeError):
    """Raised when persistent Cloudinary storage credentials are missing."""
    pass


class CloudStorageService:
    """
    Unified Cloud & Local Storage Service supporting authenticated server-side
    Cloudinary uploads, local persistent fallback when unconfigured, and isolated
    test directory overrides.
    """

    def __init__(self):
        self.test_storage_dir: Optional[Path] = None

    def set_test_directory(self, test_dir: Path):
        """Sets an isolated temporary directory for automated unit tests."""
        self.test_storage_dir = test_dir
        self.test_storage_dir.mkdir(parents=True, exist_ok=True)

    def get_cloudinary_credentials(self) -> Optional[Tuple[str, str, str]]:
        """
        Parses and validates Cloudinary credentials as (cloud_name, api_key, api_secret)
        from CLOUDINARY_URL or individual CLOUDINARY_* settings.
        """
        raw_url = (settings.CLOUDINARY_URL or "").strip()
        if raw_url:
            parsed = urllib.parse.urlparse(raw_url)
            cloud_name = (parsed.hostname or "").strip()
            api_key = urllib.parse.unquote(parsed.username or "").strip()
            api_secret = urllib.parse.unquote(parsed.password or "").strip()
            if parsed.scheme == "cloudinary" and cloud_name and api_key and api_secret:
                return cloud_name, api_key, api_secret

        cloud_name = (settings.CLOUDINARY_CLOUD_NAME or "").strip()
        api_key = (settings.CLOUDINARY_API_KEY or "").strip()
        api_secret = (settings.CLOUDINARY_API_SECRET or "").strip()
        if cloud_name and api_key and api_secret:
            return cloud_name, api_key, api_secret

        return None

    @staticmethod
    def sanitize_folder(folder: str) -> str:
        clean = (folder or "community").strip().strip("/\\")
        if not clean or ".." in clean or "\\" in clean:
            raise ValueError("Invalid upload folder")
        clean = re.sub(r"[^a-zA-Z0-9_/-]", "_", clean)
        return clean or "community"

    @staticmethod
    def generate_cloudinary_signature(params: Dict[str, str], api_secret: str) -> str:
        """
        Computes Cloudinary API SHA-1 signature over sorted non-empty parameters.
        """
        signable = "&".join(
            f"{k}={params[k]}"
            for k in sorted(params.keys())
            if params[k] is not None and str(params[k]) != ""
        )
        return hashlib.sha1(f"{signable}{api_secret}".encode("utf-8")).hexdigest()

    @staticmethod
    def _build_multipart_body(
        fields: Dict[str, str],
        file_field: str,
        filename: str,
        file_bytes: bytes,
        content_type: str,
    ) -> Tuple[bytes, str]:
        boundary = f"----RoamingIQBoundary{uuid.uuid4().hex}"
        chunks = []

        for key, value in fields.items():
            chunks.append(f"--{boundary}\r\n".encode("utf-8"))
            chunks.append(
                f'Content-Disposition: form-data; name="{key}"\r\n\r\n{value}\r\n'.encode("utf-8")
            )

        safe_filename = os.path.basename(filename).replace('"', "_") or "upload.bin"
        chunks.append(f"--{boundary}\r\n".encode("utf-8"))
        chunks.append(
            (
                f'Content-Disposition: form-data; name="{file_field}"; filename="{safe_filename}"\r\n'
                f"Content-Type: {content_type}\r\n\r\n"
            ).encode("utf-8")
        )
        chunks.append(file_bytes)
        chunks.append(b"\r\n")
        chunks.append(f"--{boundary}--\r\n".encode("utf-8"))

        return b"".join(chunks), f"multipart/form-data; boundary={boundary}"

    def validate_file(self, filename: str, file_bytes: bytes) -> str:
        """Validates extension and file size."""
        if not filename:
            filename = "upload.jpg"
        ext = os.path.splitext(filename)[1].lower()

        if ext not in ALLOWED_EXTENSIONS:
            raise ValueError(f"Unsupported file format '{ext}'. Allowed: {', '.join(sorted(ALLOWED_EXTENSIONS))}")

        if len(file_bytes) > MAX_FILE_SIZE_BYTES:
            raise ValueError(f"File size ({len(file_bytes)} bytes) exceeds the maximum allowed 25 MB limit.")

        return ext

    async def save_media(self, filename: str, file_bytes: bytes, folder: str = "community") -> Dict[str, Any]:
        """Keep synchronous Cloudinary and disk I/O off the API event loop."""
        return await asyncio.to_thread(self._save_media_sync, filename, file_bytes, folder)

    def _save_media_sync(self, filename: str, file_bytes: bytes, folder: str) -> Dict[str, Any]:
        """
        Saves media file to authenticated Cloudinary storage, local persistent uploads
        (when unconfigured outside tests), or isolated test directory.
        """
        safe_folder = self.sanitize_folder(folder)
        ext = self.validate_file(filename, file_bytes)
        unique_stem = f"{int(time.time())}_{uuid.uuid4().hex[:8]}"
        unique_name = f"{unique_stem}{ext}"
        content_type = self._guess_content_type(ext)
        resource_type = self._guess_resource_type(ext)

        # 1. Test Mode Override
        if self.test_storage_dir:
            target_folder = self.test_storage_dir / safe_folder
            target_folder.mkdir(parents=True, exist_ok=True)
            file_path = target_folder / unique_name
            with open(file_path, "wb") as f:
                f.write(file_bytes)
            local_url = f"/media/file/{safe_folder}/{unique_name}"
            return {
                "status": "SUCCESS",
                "storage_provider": "TEST_ISOLATED",
                "url": local_url,
                "secure_url": local_url,
                "public_id": f"{safe_folder}/{unique_stem}",
                "resource_type": resource_type,
                "filename": unique_name,
                "folder": safe_folder,
                "size_bytes": len(file_bytes),
                "content_type": content_type
            }

        # 2. Authenticated Server-Side Cloudinary Upload (if configured)
        creds = self.get_cloudinary_credentials()
        if creds:
            cloud_name, api_key, api_secret = creds
            cloudinary_folder = f"roamingiq/{safe_folder}"
            timestamp = str(int(time.time()))
            signed_params = {
                "folder": cloudinary_folder,
                "public_id": unique_stem,
                "timestamp": timestamp,
            }
            signature = self.generate_cloudinary_signature(signed_params, api_secret)

            fields = {
                **signed_params,
                "api_key": api_key,
                "signature": signature,
            }
            body, multipart_header = self._build_multipart_body(
                fields=fields,
                file_field="file",
                filename=unique_name,
                file_bytes=file_bytes,
                content_type=content_type,
            )
            upload_url = f"https://api.cloudinary.com/v1_1/{cloud_name}/auto/upload"
            req = urllib.request.Request(
                upload_url,
                data=body,
                headers={"Content-Type": multipart_header},
                method="POST",
            )
            try:
                with urllib.request.urlopen(req, timeout=30) as resp:
                    res = json.loads(resp.read().decode("utf-8"))
                    secure_url = res.get("secure_url")
                    public_id = res.get("public_id")
                    returned_resource_type = res.get("resource_type") or resource_type
                    if not secure_url:
                        raise RuntimeError("Cloudinary response missing secure_url")
                    return {
                        "status": "SUCCESS",
                        "storage_provider": "CLOUDINARY",
                        "url": secure_url,
                        "secure_url": secure_url,
                        "public_id": public_id,
                        "resource_type": returned_resource_type,
                        "filename": unique_name,
                        "folder": safe_folder,
                        "size_bytes": len(file_bytes),
                        "content_type": content_type
                    }
            except Exception as e:
                logging.error(f"Authenticated Cloudinary upload failed: {e}")
                raise RuntimeError(f"Cloudinary upload failed: {e}") from e

        # Fail closed when Cloudinary credentials are not configured (never fall back to ephemeral container disk)
        raise CloudinaryNotConfiguredError(
            "Cloudinary persistent storage is not configured on backend. Configure CLOUDINARY_URL or CLOUDINARY_CLOUD_NAME/API_KEY/API_SECRET."
        )

    async def delete_media(
        self,
        public_id: str,
        resource_type: str = "image",
        filename: Optional[str] = None,
        folder: Optional[str] = None,
    ) -> Dict[str, Any]:
        """
        Deletes a media asset from Cloudinary (using signed destroy API) or local/test storage.
        Fails closed when Cloudinary is configured and deletion fails.
        """
        clean_type = resource_type if resource_type in ("image", "video", "raw") else "image"

        # 1. Test Mode Override
        if self.test_storage_dir:
            removed = False
            if folder and filename:
                candidate = self.test_storage_dir / self.sanitize_folder(folder) / os.path.basename(filename)
                if candidate.exists() and candidate.is_file():
                    candidate.unlink()
                    removed = True
            return {
                "status": "SUCCESS",
                "storage_provider": "TEST_ISOLATED",
                "public_id": public_id,
                "result": "ok" if removed else "not_found",
            }

        # 2. Authenticated Server-Side Cloudinary Deletion (if configured)
        creds = self.get_cloudinary_credentials()
        if creds:
            cloud_name, api_key, api_secret = creds
            timestamp = str(int(time.time()))
            signed_params = {
                "public_id": public_id,
                "timestamp": timestamp,
            }
            signature = self.generate_cloudinary_signature(signed_params, api_secret)
            encoded_fields = urllib.parse.urlencode({
                **signed_params,
                "api_key": api_key,
                "signature": signature,
            }).encode("utf-8")
            destroy_url = f"https://api.cloudinary.com/v1_1/{cloud_name}/{clean_type}/destroy"
            req = urllib.request.Request(
                destroy_url,
                data=encoded_fields,
                headers={"Content-Type": "application/x-www-form-urlencoded"},
                method="POST",
            )
            try:
                with urllib.request.urlopen(req, timeout=30) as resp:
                    res = json.loads(resp.read().decode("utf-8"))
                    result = res.get("result", "")
                    if result not in ("ok", "not found"):
                        raise RuntimeError(f"Unexpected Cloudinary destroy result: {res}")
                    return {
                        "status": "SUCCESS",
                        "storage_provider": "CLOUDINARY",
                        "public_id": public_id,
                        "resource_type": clean_type,
                        "result": result,
                    }
            except Exception as e:
                logging.error(f"Authenticated Cloudinary delete failed: {e}")
                raise RuntimeError(f"Cloudinary deletion failed: {e}") from e

        # Fail closed when Cloudinary credentials are not configured
        raise CloudinaryNotConfiguredError(
            "Cloudinary persistent storage is not configured on backend."
        )

    def _guess_resource_type(self, ext: str) -> str:
        if ext.lower() in (".mp4", ".mov"):
            return "video"
        return "image"

    def _guess_content_type(self, ext: str) -> str:
        content_types = {
            ".jpg": "image/jpeg",
            ".jpeg": "image/jpeg",
            ".png": "image/png",
            ".webp": "image/webp",
            ".gif": "image/gif",
            ".mp4": "video/mp4",
            ".mov": "video/quicktime"
        }
        return content_types.get(ext.lower(), "application/octet-stream")


storage_service = CloudStorageService()
