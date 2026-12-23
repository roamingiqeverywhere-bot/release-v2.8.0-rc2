import os
from functools import lru_cache

def intval(name: str, default: int) -> int:
    try:
        return int(os.getenv(name, str(default)))
    except ValueError:
        return default

VALID_ENVIRONMENTS = ("demo", "preview", "development", "production")

def normalize_environment(raw: str | None) -> str:
    val = (raw or "development").strip().lower()
    if val == "demo":
        return "demo"
    if val in ("preview", "staging", "dev", "development"):
        return "preview"
    if val in ("production", "prod", "live"):
        return "production"
    return "preview"

class Settings:
    def __init__(self):
        self.HOST: str = os.getenv("HOST", "0.0.0.0")
        self.PORT: int = intval("PORT", 8000)
        self.ENVIRONMENT: str = os.getenv("ENVIRONMENT", os.getenv("APP_ENV", "development")).strip().lower()
        self.APP_ENV: str = self.ENVIRONMENT
        self.app_env: str = self.ENVIRONMENT

        self.APP_API_KEY: str = os.getenv("APP_API_KEY", "")
        self.app_api_key: str = self.APP_API_KEY
        self.ADMIN_API_KEY: str = os.getenv("ADMIN_API_KEY", "")
        self.admin_api_key: str = self.ADMIN_API_KEY

        self.DATABASE_URL: str = os.getenv("DATABASE_URL", "")
        self.database_url: str = self.DATABASE_URL
        self.CLOUD_SQL_CONNECTION_NAME: str = os.getenv("CLOUD_SQL_CONNECTION_NAME", "")
        self.DB_USER: str = os.getenv("DB_USER", "")
        self.DB_PASSWORD: str = os.getenv("DB_PASSWORD", "")
        self.DB_NAME: str = os.getenv("DB_NAME", "roamingiq_production")

        self.DATABASE_PATH: str = os.getenv("DATABASE_PATH", "./data/roamingiq_production_1.0.0.db")
        self.database_path: str = self.DATABASE_PATH

        self.OPENAI_API_KEY: str = os.getenv("OPENAI_API_KEY", "").strip()
        self.OPENAI_MODEL: str = os.getenv("OPENAI_MODEL", "gpt-4.1-mini").strip()

        self.GEMINI_API_KEY: str = os.getenv("GEMINI_API_KEY", "")
        self.gemini_api_key: str = self.GEMINI_API_KEY
        self.GEMINI_MODEL: str = os.getenv("GEMINI_MODEL", "gemini-1.5-flash")
        self.gemini_model: str = self.GEMINI_MODEL
        self.GEMINI_TIMEOUT_SECONDS: int = intval("GEMINI_TIMEOUT_SECONDS", 30)
        self.gemini_timeout_seconds: int = self.GEMINI_TIMEOUT_SECONDS

        self.RESEARCH_CACHE_TTL_SECONDS: int = intval("RESEARCH_CACHE_TTL_SECONDS", 1800)
        self.research_cache_ttl_seconds: int = self.RESEARCH_CACHE_TTL_SECONDS
        self.CACHE_TTL_SECONDS: int = intval("CACHE_TTL_SECONDS", 3600)

        self.MAX_REQUESTS_PER_MINUTE: int = intval("MAX_REQUESTS_PER_MINUTE", intval("RATE_LIMIT_PER_MINUTE", 60))
        self.max_requests_per_minute: int = self.MAX_REQUESTS_PER_MINUTE
        self.RATE_LIMIT_PER_MINUTE: int = self.MAX_REQUESTS_PER_MINUTE
        self.CHAT_RATE_LIMIT_PER_MINUTE: int = intval("CHAT_RATE_LIMIT_PER_MINUTE", 20)
        self.GEMINI_USER_HOURLY_LIMIT: int = intval("GEMINI_USER_HOURLY_LIMIT", 60)
        self.AI_DAILY_LIMIT_PER_USER: int = intval("AI_DAILY_LIMIT_PER_USER", 20)
        self.WEBHOOK_PROCESSING_TIMEOUT_SECONDS: int = intval("WEBHOOK_PROCESSING_TIMEOUT_SECONDS", 120)
        self.RATE_LIMIT_CLEANUP_INTERVAL_SECONDS: int = intval("RATE_LIMIT_CLEANUP_INTERVAL_SECONDS", 300)

        self.MAX_QUERY_CHARS: int = intval("MAX_QUERY_CHARS", 5000)
        self.max_query_chars: int = self.MAX_QUERY_CHARS
        self.MAX_HISTORY_MESSAGES: int = intval("MAX_HISTORY_MESSAGES", 12)
        self.max_history_messages: int = self.MAX_HISTORY_MESSAGES

        self.ROAMINGIQ_INVENTORY_API_URL: str = os.getenv("ROAMINGIQ_INVENTORY_API_URL", "")
        self.inventory_api_url: str = self.ROAMINGIQ_INVENTORY_API_URL
        self.ROAMINGIQ_INVENTORY_API_KEY: str = os.getenv("ROAMINGIQ_INVENTORY_API_KEY", "")
        self.inventory_api_key: str = self.ROAMINGIQ_INVENTORY_API_KEY
        self.INVENTORY_TIMEOUT_SECONDS: int = intval("INVENTORY_TIMEOUT_SECONDS", 10)
        self.inventory_timeout_seconds: int = self.INVENTORY_TIMEOUT_SECONDS

        self.MAP_PROVIDER: str = os.getenv("MAP_PROVIDER", "openstreetmap")
        self.PROMPT_VERSION: str = "v2.7-travel-domain"

        default_origins = (
            "https://roamingiq.in,https://admin.roamingiq.in"
            if self.ENVIRONMENT in ("production", "prod", "live")
            else "https://roamingiq.in,https://admin.roamingiq.in,http://localhost:3000,http://127.0.0.1:3000"
        )
        raw_origins = os.getenv("ALLOWED_ORIGINS", default_origins)
        self.ALLOWED_ORIGINS: list[str] = [
            x.strip() for x in raw_origins.split(",")
            if x.strip() and x.strip() != "*"
        ]
        if not self.ALLOWED_ORIGINS:
            self.ALLOWED_ORIGINS = ["https://roamingiq.in", "https://admin.roamingiq.in"]
        self.allowed_origins: list[str] = self.ALLOWED_ORIGINS

        self.JWT_SECRET_KEY: str = os.getenv("JWT_SECRET_KEY", "")
        self.JWT_ALGORITHM: str = os.getenv("JWT_ALGORITHM", "HS256")

        self.RAZORPAY_KEY_ID: str = os.getenv("RAZORPAY_KEY_ID", "")
        self.razorpay_key_id: str = self.RAZORPAY_KEY_ID
        self.RAZORPAY_KEY_SECRET: str = os.getenv("RAZORPAY_KEY_SECRET", "")
        self.razorpay_key_secret: str = self.RAZORPAY_KEY_SECRET
        self.RAZORPAY_WEBHOOK_SECRET: str = os.getenv("RAZORPAY_WEBHOOK_SECRET", "")
        self.razorpay_webhook_secret: str = self.RAZORPAY_WEBHOOK_SECRET
        self.RAZORPAY_CHECKOUT_ENABLED: bool = os.getenv("RAZORPAY_CHECKOUT_ENABLED", "false").strip().lower() in ("1", "true", "yes")

        # PayU Primary Gateway Configuration
        self.PAYU_ENV: str = os.getenv("PAYU_ENV", "test").strip().lower()
        self.payu_env: str = self.PAYU_ENV
        self.PAYU_MERCHANT_KEY: str = os.getenv("PAYU_MERCHANT_KEY", "").strip()
        self.payu_merchant_key: str = self.PAYU_MERCHANT_KEY
        self.PAYU_MERCHANT_SALT: str = os.getenv("PAYU_MERCHANT_SALT", "").strip()
        self.payu_merchant_salt: str = self.PAYU_MERCHANT_SALT
        self.PAYU_SUCCESS_URL: str = os.getenv("PAYU_SUCCESS_URL", "").strip()
        self.payu_success_url: str = self.PAYU_SUCCESS_URL
        self.PAYU_FAILURE_URL: str = os.getenv("PAYU_FAILURE_URL", "").strip()
        self.payu_failure_url: str = self.PAYU_FAILURE_URL
        self.PAYU_WEBHOOK_SECRET: str = os.getenv("PAYU_WEBHOOK_SECRET", "").strip()
        self.payu_webhook_secret: str = self.PAYU_WEBHOOK_SECRET

        # PayPur UPI Gateway Configuration
        self.PAYPUR_ENABLED: bool = os.getenv("PAYPUR_ENABLED", "false").strip().lower() in ("1", "true", "yes")
        self.paypur_enabled: bool = self.PAYPUR_ENABLED
        self.PAYPUR_BASE_URL: str = os.getenv("PAYPUR_BASE_URL", "https://upi.paypur.in").strip().rstrip("/")
        self.paypur_base_url: str = self.PAYPUR_BASE_URL
        self.PAYPUR_API_KEY: str = os.getenv("PAYPUR_API_KEY", "").strip()
        self.paypur_api_key: str = self.PAYPUR_API_KEY
        self.PAYPUR_SIGNING_SECRET: str = os.getenv("PAYPUR_SIGNING_SECRET", "").strip()
        self.paypur_signing_secret: str = self.PAYPUR_SIGNING_SECRET
        self.PAYPUR_SUCCESS_URL: str = os.getenv("PAYPUR_SUCCESS_URL", "").strip()
        self.paypur_success_url: str = self.PAYPUR_SUCCESS_URL
        self.PAYPUR_FAILURE_URL: str = os.getenv("PAYPUR_FAILURE_URL", "").strip()
        self.paypur_failure_url: str = self.PAYPUR_FAILURE_URL

        # Direct UPI Bank Reconciliation Secret (Authoritative webhook verification)
        self.BANK_RECONCILIATION_SECRET: str = os.getenv("BANK_RECONCILIATION_SECRET", "").strip()
        self.DIRECT_UPI_VPA: str = os.getenv("DIRECT_UPI_VPA", "roamingiq@ptyes").strip()
        self.DIRECT_UPI_PAYEE_NAME: str = os.getenv("DIRECT_UPI_PAYEE_NAME", "RoamingIQ").strip()
        self.DIRECT_UPI_MERCHANT_CODE: str = os.getenv("DIRECT_UPI_MERCHANT_CODE", "").strip()

        # Cloud Media Storage Configuration
        self.CLOUDINARY_URL: str = os.getenv("CLOUDINARY_URL", "")
        self.CLOUDINARY_CLOUD_NAME: str = os.getenv("CLOUDINARY_CLOUD_NAME", "")
        self.CLOUDINARY_API_KEY: str = os.getenv("CLOUDINARY_API_KEY", "")
        self.CLOUDINARY_API_SECRET: str = os.getenv("CLOUDINARY_API_SECRET", "")

        self.AWS_S3_BUCKET: str = os.getenv("AWS_S3_BUCKET", "")
        self.AWS_ACCESS_KEY_ID: str = os.getenv("AWS_ACCESS_KEY_ID", "")
        self.AWS_SECRET_ACCESS_KEY: str = os.getenv("AWS_SECRET_ACCESS_KEY", "")
        self.AWS_REGION: str = os.getenv("AWS_REGION", "ap-south-1")

        # Firebase Push Notifications, Private Storage & Opt-In Firestore Mirror Configuration
        self.FIREBASE_PROJECT_ID: str = os.getenv("FIREBASE_PROJECT_ID", "gen-lang-client-0216358619").strip()
        self.FIREBASE_STORAGE_BUCKET: str = os.getenv(
            "FIREBASE_STORAGE_BUCKET",
            "gen-lang-client-0216358619.firebasestorage.app"
        ).strip()
        self.FIREBASE_SIGNED_URL_TTL_SECONDS: int = max(60, min(900, intval("FIREBASE_SIGNED_URL_TTL_SECONDS", 300)))
        self.FCM_TEST_RATE_LIMIT_PER_MINUTE: int = max(1, intval("FCM_TEST_RATE_LIMIT_PER_MINUTE", 10))
        self.FIREBASE_CREDENTIALS_JSON: str = os.getenv("FIREBASE_CREDENTIALS_JSON", "")
        self.FIREBASE_CREDENTIALS_PATH: str = os.getenv("FIREBASE_CREDENTIALS_PATH", "").strip()
        self.FIRESTORE_DATABASE_ID: str = os.getenv(
            "FIRESTORE_DATABASE_ID",
            "ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40"
        ).strip()
        self.FIRESTORE_MIRROR_ENABLED: bool = os.getenv("FIRESTORE_MIRROR_ENABLED", "false").strip().lower() in ("1", "true", "yes")

        # Controlled Direct APK Release Artifact Paths (gated by verified release signing manifest)
        self.VERIFIED_RELEASE_APK_PATH: str = os.getenv(
            "VERIFIED_RELEASE_APK_PATH",
            "release_dist/verified_apk/RoamingIQ-2.8.1-release.apk"
        ).strip()
        self.VERIFIED_RELEASE_APK_MANIFEST: str = os.getenv(
            "VERIFIED_RELEASE_APK_MANIFEST",
            "release_dist/verified_apk/RoamingIQ-2.8.1-release-manifest.json"
        ).strip()

        self.GOOGLE_MAPS_API_KEY: str = os.getenv("GOOGLE_MAPS_API_KEY", "")
        self.google_maps_api_key: str = self.GOOGLE_MAPS_API_KEY

        # Optional SMTP Email Delivery Configuration (for password reset emails)
        self.SMTP_HOST: str = os.getenv("SMTP_HOST", "").strip()
        self.SMTP_PORT: int = intval("SMTP_PORT", 587)
        self.SMTP_USER: str = os.getenv("SMTP_USER", "").strip()
        self.SMTP_PASSWORD: str = os.getenv("SMTP_PASSWORD", "")
        self.SMTP_FROM: str = os.getenv("SMTP_FROM", "").strip()
        self.SMTP_USE_TLS: bool = os.getenv("SMTP_USE_TLS", "true").strip().lower() in ("1", "true", "yes")

        # Production Database Safety Flags (Task 3 Audit):
        # In production (ENVIRONMENT=production), automatic schema DDL (CREATE/ALTER TABLE)
        # and demo/catalog data seeding are strictly disabled by default on startup/import.
        self.AUTO_MIGRATE_ON_STARTUP: bool = os.getenv("AUTO_MIGRATE_ON_STARTUP", "false").strip().lower() in ("1", "true", "yes")
        self.SEED_ON_STARTUP: bool = os.getenv("SEED_ON_STARTUP", "false").strip().lower() in ("1", "true", "yes")

    @property
    def canonical_environment(self) -> str:
        return normalize_environment(self.ENVIRONMENT)

    def is_demo_environment(self) -> bool:
        return self.canonical_environment == "demo"

    def is_preview_environment(self) -> bool:
        return self.canonical_environment == "preview"

    def is_production_environment(self) -> bool:
        return self.canonical_environment == "production"

    def should_auto_migrate_on_startup(self) -> bool:
        raw = os.getenv("AUTO_MIGRATE_ON_STARTUP")
        if raw is not None and raw.strip() != "":
            return raw.strip().lower() in ("1", "true", "yes")
        if self.is_production_environment() or os.getenv("ENVIRONMENT", "").strip().lower() in ("production", "prod", "live"):
            return bool(self.AUTO_MIGRATE_ON_STARTUP)
        return True

    def should_seed_on_startup(self) -> bool:
        raw = os.getenv("SEED_ON_STARTUP")
        if raw is not None and raw.strip() != "":
            return raw.strip().lower() in ("1", "true", "yes")
        if self.is_production_environment() or os.getenv("ENVIRONMENT", "").strip().lower() in ("production", "prod", "live"):
            return bool(self.SEED_ON_STARTUP)
        return True

settings = Settings()

@lru_cache
def get_settings():
    return settings

