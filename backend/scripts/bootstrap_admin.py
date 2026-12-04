"""
RoamingIQ — Explicit One-Time Administrator Bootstrap Utility

SAFETY & SECURITY INVARIANTS:
1. Never runs automatically during application import or startup. Must be invoked explicitly.
2. Reads credentials exclusively from environment variables or Google Cloud Secret Manager.
3. Hashes passwords using the exact backend PBKDF2-HMAC-SHA256 implementation (`backend.app.core.auth.hash_password`).
4. Never hardcodes credentials and never logs or prints passwords, password hashes, or salts.
5. Strictly refuses to overwrite any existing ADMIN/SUPERADMIN account or any existing user email record.
"""

import argparse
import os
import sys
import time
import uuid
from typing import Dict, Any, Optional

from backend.app.core.auth import hash_password, log_security_event
from backend.app.core.db import connect
from backend.app.api.endpoints.auth import validate_email_format


class AdminBootstrapError(RuntimeError):
    """Raised when one-time admin bootstrap validation fails or an admin already exists."""


def _fetch_gcp_secret(project_id: str, secret_id: str, version: str = "latest") -> str:
    """
    Fetches a secret payload from Google Cloud Secret Manager if configured.
    Never logs or prints the secret value.
    """
    if not project_id or not secret_id:
        return ""
    try:
        from google.cloud import secretmanager  # type: ignore
        client = secretmanager.SecretManagerServiceClient()
        resource_name = f"projects/{project_id}/secrets/{secret_id}/versions/{version}"
        response = client.access_secret_version(request={"name": resource_name})
        return response.payload.data.decode("utf-8").strip()
    except Exception as exc:
        raise AdminBootstrapError(
            f"Unable to read secret '{secret_id}' from Google Cloud Secret Manager in project '{project_id}': {type(exc).__name__}"
        ) from exc


def resolve_bootstrap_credentials(
    email: Optional[str] = None,
    password: Optional[str] = None,
    full_name: Optional[str] = None,
    role: Optional[str] = None,
) -> Dict[str, str]:
    """
    Resolves bootstrap administrator credentials from explicit arguments, environment variables,
    or Google Cloud Secret Manager without exposing secret values.
    """
    gcp_project = (
        os.environ.get("GCP_PROJECT_ID")
        or os.environ.get("GOOGLE_CLOUD_PROJECT")
        or os.environ.get("FIREBASE_PROJECT_ID")
        or ""
    ).strip()

    resolved_email = (
        email
        if email is not None
        else (
            os.environ.get("BOOTSTRAP_ADMIN_EMAIL")
            or os.environ.get("INITIAL_ADMIN_EMAIL")
            or ""
        )
    ).strip().lower()

    if not resolved_email:
        email_secret_id = os.environ.get("BOOTSTRAP_ADMIN_EMAIL_SECRET", "").strip()
        if email_secret_id and gcp_project:
            resolved_email = _fetch_gcp_secret(gcp_project, email_secret_id).lower()

    resolved_password = (
        password
        if password is not None
        else (
            os.environ.get("BOOTSTRAP_ADMIN_PASSWORD")
            or os.environ.get("INITIAL_ADMIN_PASSWORD")
            or ""
        )
    ).strip()

    if not resolved_password:
        password_secret_id = os.environ.get("BOOTSTRAP_ADMIN_PASSWORD_SECRET", "").strip()
        if password_secret_id and gcp_project:
            resolved_password = _fetch_gcp_secret(gcp_project, password_secret_id)

    resolved_name = (
        full_name
        if full_name is not None
        else (
            os.environ.get("BOOTSTRAP_ADMIN_NAME")
            or os.environ.get("INITIAL_ADMIN_NAME")
            or "RoamingIQ Platform Administrator"
        )
    ).strip() or "RoamingIQ Platform Administrator"

    resolved_role = (
        role
        if role is not None
        else (
            os.environ.get("BOOTSTRAP_ADMIN_ROLE")
            or os.environ.get("INITIAL_ADMIN_ROLE")
            or "ADMIN"
        )
    ).strip().upper()

    return {
        "email": resolved_email,
        "password": resolved_password,
        "full_name": resolved_name,
        "role": resolved_role,
    }


def provision_initial_admin(
    email: Optional[str] = None,
    password: Optional[str] = None,
    full_name: Optional[str] = None,
    role: Optional[str] = None,
) -> Dict[str, Any]:
    """
    One-time, explicitly invoked bootstrap function to provision the initial ADMIN/SUPERADMIN account.
    - Refuses to overwrite any existing ADMIN/SUPERADMIN account.
    - Refuses to overwrite or mutate any existing user account with the same email.
    - Hashes password with backend PBKDF2-HMAC-SHA256 (`hash_password`).
    - Never prints or returns password, hash, or salt.
    """
    creds = resolve_bootstrap_credentials(
        email=email,
        password=password,
        full_name=full_name,
        role=role,
    )
    clean_email = creds["email"]
    raw_password = creds["password"]
    clean_name = creds["full_name"]
    normalized_role = creds["role"]

    if not clean_email or not validate_email_format(clean_email):
        raise AdminBootstrapError(
            "Valid BOOTSTRAP_ADMIN_EMAIL (or Secret Manager BOOTSTRAP_ADMIN_EMAIL_SECRET) is required."
        )

    if not raw_password or len(raw_password) < 8:
        raise AdminBootstrapError(
            "BOOTSTRAP_ADMIN_PASSWORD (or Secret Manager BOOTSTRAP_ADMIN_PASSWORD_SECRET) must be at least 8 characters."
        )

    if normalized_role not in ("ADMIN", "SUPERADMIN"):
        raise AdminBootstrapError("BOOTSTRAP_ADMIN_ROLE must be 'ADMIN' or 'SUPERADMIN'.")

    with connect() as c:
        existing_admin = c.execute(
            "SELECT id, email, role, status FROM users WHERE UPPER(role) IN ('ADMIN', 'SUPERADMIN') LIMIT 1"
        ).fetchone()
        if existing_admin:
            log_security_event(
                "ADMIN_BOOTSTRAP_REFUSED",
                existing_admin["id"],
                str(existing_admin["role"] or "ADMIN").upper(),
                "CONFLICT",
                f"Refused one-time admin bootstrap: existing {existing_admin['role']} account ({existing_admin['id']}) already provisioned",
            )
            raise AdminBootstrapError(
                f"Refusing to overwrite existing administrator account (id={existing_admin['id']}, role={existing_admin['role']})."
            )

        existing_user = c.execute(
            "SELECT id, email, role, status FROM users WHERE LOWER(email)=?",
            (clean_email,),
        ).fetchone()
        if existing_user:
            log_security_event(
                "ADMIN_BOOTSTRAP_REFUSED",
                existing_user["id"],
                str(existing_user["role"] or "CUSTOMER").upper(),
                "CONFLICT",
                f"Refused one-time admin bootstrap: user record already exists for {clean_email}",
            )
            raise AdminBootstrapError(
                f"Refusing to overwrite existing account for '{clean_email}' (id={existing_user['id']}, role={existing_user['role']})."
            )

        p_hash, salt = hash_password(raw_password)
        admin_id = f"user_admin_{uuid.uuid4().hex[:10]}"
        now = time.time()

        c.execute(
            """
            INSERT INTO users (id, email, password_hash, salt, full_name, phone, role, status, created_at)
            VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
            """,
            (admin_id, clean_email, p_hash, salt, clean_name, "", normalized_role, now),
        )

    log_security_event(
        "ADMIN_BOOTSTRAP_PROVISIONED",
        admin_id,
        normalized_role,
        "SUCCESS",
        f"One-time initial {normalized_role} account provisioned for {clean_email}",
    )

    return {
        "status": "PROVISIONED",
        "user_id": admin_id,
        "email": clean_email,
        "full_name": clean_name,
        "role": normalized_role,
        "account_status": "ACTIVE",
    }


def main(argv: Optional[list[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description="Explicit one-time RoamingIQ administrator bootstrap tool (reads from env or Secret Manager)."
    )
    parser.add_argument(
        "--role",
        default=None,
        choices=["ADMIN", "SUPERADMIN"],
        help="Role to assign to the initial administrator (default: env BOOTSTRAP_ADMIN_ROLE or ADMIN).",
    )
    parser.add_argument(
        "--full-name",
        default=None,
        help="Display name for the initial administrator.",
    )
    args = parser.parse_args(argv)

    try:
        result = provision_initial_admin(
            full_name=args.full_name,
            role=args.role,
        )
        print(
            f"[OK] Provisioned initial {result['role']} account: "
            f"user_id={result['user_id']} email={result['email']} status={result['account_status']}"
        )
        return 0
    except AdminBootstrapError as exc:
        print(f"[ABORTED] {exc}", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
