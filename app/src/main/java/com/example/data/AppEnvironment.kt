package com.example.data

import com.example.BuildConfig

/**
 * Strict three-environment separation for RoamingIQ 2.1:
 * - DEMO: Public exploration, simulated bookings only, zero payments, zero writes, zero customer PII.
 * - PREVIEW: Authorized tester/staging sandbox with isolated `preview_` collections and test auth.
 * - PRODUCTION: Live customer accounts, authoritative payments, and strict server/Firestore rules.
 */
enum class AppEnvironment(
    val id: String,
    val displayName: String,
    val shortBadge: String,
    val bannerSubtitle: String,
    val firestoreCollectionPrefix: String,
    val allowsProductionDatabaseWrites: Boolean,
    val allowsRealPayments: Boolean,
    val allowsStaffPortals: Boolean,
    val allowsPersistentAuth: Boolean,
    val allowsLegacyCustomerReads: Boolean
) {
    DEMO(
        id = "demo",
        displayName = "Demo Mode",
        shortBadge = "DEMO",
        bannerSubtitle = "Public Exploration • Simulated Bookings Only • No Real Payments or DB Writes",
        firestoreCollectionPrefix = "demo_readonly_",
        allowsProductionDatabaseWrites = false,
        allowsRealPayments = false,
        allowsStaffPortals = false,
        allowsPersistentAuth = false,
        allowsLegacyCustomerReads = false
    ),
    PREVIEW(
        id = "preview",
        displayName = "Preview Environment",
        shortBadge = "PREVIEW",
        bannerSubtitle = "Tester Sandbox • Isolated Preview Data • Zero Writes to Production Records",
        firestoreCollectionPrefix = "preview_",
        allowsProductionDatabaseWrites = false,
        allowsRealPayments = false,
        allowsStaffPortals = true,
        allowsPersistentAuth = true,
        allowsLegacyCustomerReads = false
    ),
    PRODUCTION(
        id = "production",
        displayName = "Production",
        shortBadge = "PRODUCTION",
        bannerSubtitle = "Live Customer Environment • Requires Backend Health & Sign-In",
        firestoreCollectionPrefix = "",
        allowsProductionDatabaseWrites = true,
        allowsRealPayments = true,
        allowsStaffPortals = true,
        allowsPersistentAuth = true,
        allowsLegacyCustomerReads = true
    );

    fun resolveFirestoreCollection(baseCollection: String): String {
        val clean = baseCollection.trim()
        if (clean.isBlank()) return firestoreCollectionPrefix + "unknown"
        return when (this) {
            PRODUCTION -> clean
            PREVIEW -> if (clean.startsWith("preview_")) clean else "preview_$clean"
            DEMO -> "demo_readonly_$clean"
        }
    }

    companion object {
        fun fromString(raw: String?): AppEnvironment? {
            return when (raw?.trim()?.uppercase()) {
                "DEMO" -> DEMO
                "PREVIEW", "STAGING", "DEV", "DEVELOPMENT" -> PREVIEW
                "PRODUCTION", "PROD", "LIVE" -> PRODUCTION
                else -> null
            }
        }

        fun resolveDefaultEnvironment(): AppEnvironment {
            if (!BuildConfig.DEBUG) return PRODUCTION
            return fromString(BuildConfig.APP_ENVIRONMENT) ?: PRODUCTION
        }
    }
}

enum class EnvironmentVisualTone {
    PRODUCTION_VERIFIED,
    BACKEND_UNAVAILABLE,
    UNAUTHENTICATED,
    PREVIEW_ONLINE,
    PREVIEW_UNAVAILABLE,
    DEMO_SIMULATED
}

data class EnvironmentDisplayState(
    val environment: AppEnvironment,
    val badgeLabel: String,
    val statusChipText: String,
    val subtitle: String,
    val tone: EnvironmentVisualTone,
    val isProductionVerified: Boolean,
    val isBackendUnavailable: Boolean,
    val isPreview: Boolean,
    val isDemo: Boolean
)

/**
 * Computes honest environment indicator state across DEMO, PREVIEW, and PRODUCTION:
 * - Production NEVER displays as Verified unless both real production backend health AND authentication succeed.
 * - Preview is always explicitly identified as Preview Sandbox.
 * - Unconfigured or unhealthy backends display honestly as Backend Unavailable.
 * - Demo NEVER presents itself as real authentication or real bookings.
 */
fun resolveEnvironmentDisplayState(
    environment: AppEnvironment,
    isEndpointConfigured: Boolean,
    healthResult: BackendHealthCheckResult?,
    isAuthenticated: Boolean
): EnvironmentDisplayState {
    val backendHealthy = isEndpointConfigured && healthResult?.reachable == true
    return when (environment) {
        AppEnvironment.DEMO -> EnvironmentDisplayState(
            environment = environment,
            badgeLabel = "DEMO",
            statusChipText = "SIMULATED • NOT REAL AUTH",
            subtitle = "Simulated App Demo • No real authentication, real bookings, or real payments.",
            tone = EnvironmentVisualTone.DEMO_SIMULATED,
            isProductionVerified = false,
            isBackendUnavailable = false,
            isPreview = false,
            isDemo = true
        )
        AppEnvironment.PREVIEW -> {
            if (!isEndpointConfigured) {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PREVIEW",
                    statusChipText = "BACKEND UNAVAILABLE",
                    subtitle = "Preview Environment • Backend unavailable (Gateway URL not configured; isolated from Production).",
                    tone = EnvironmentVisualTone.PREVIEW_UNAVAILABLE,
                    isProductionVerified = false,
                    isBackendUnavailable = true,
                    isPreview = true,
                    isDemo = false
                )
            } else if (!backendHealthy) {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PREVIEW",
                    statusChipText = "BACKEND UNAVAILABLE",
                    subtitle = if (healthResult == null) {
                        "Preview Environment • Backend unavailable (/api/v1/health not verified)."
                    } else {
                        "Preview Environment • Backend unavailable (health check failed)."
                    },
                    tone = EnvironmentVisualTone.PREVIEW_UNAVAILABLE,
                    isProductionVerified = false,
                    isBackendUnavailable = true,
                    isPreview = true,
                    isDemo = false
                )
            } else if (!isAuthenticated) {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PREVIEW",
                    statusChipText = "PREVIEW • SIGN IN",
                    subtitle = "Preview Sandbox • Staging backend reachable; sign in for preview testing.",
                    tone = EnvironmentVisualTone.PREVIEW_ONLINE,
                    isProductionVerified = false,
                    isBackendUnavailable = false,
                    isPreview = true,
                    isDemo = false
                )
            } else {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PREVIEW",
                    statusChipText = "PREVIEW SANDBOX",
                    subtitle = "Preview Sandbox • Authenticated preview session (isolated from Production).",
                    tone = EnvironmentVisualTone.PREVIEW_ONLINE,
                    isProductionVerified = false,
                    isBackendUnavailable = false,
                    isPreview = true,
                    isDemo = false
                )
            }
        }
        AppEnvironment.PRODUCTION -> {
            if (!isEndpointConfigured) {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PRODUCTION",
                    statusChipText = "BACKEND UNAVAILABLE",
                    subtitle = "Backend Unavailable • Production HTTPS Worker URL is not configured.",
                    tone = EnvironmentVisualTone.BACKEND_UNAVAILABLE,
                    isProductionVerified = false,
                    isBackendUnavailable = true,
                    isPreview = false,
                    isDemo = false
                )
            } else if (!backendHealthy) {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PRODUCTION",
                    statusChipText = "BACKEND UNAVAILABLE",
                    subtitle = if (healthResult == null) {
                        "Backend Unavailable • Production /api/v1/health has not succeeded."
                    } else {
                        "Backend Unavailable • Production backend health check failed."
                    },
                    tone = EnvironmentVisualTone.BACKEND_UNAVAILABLE,
                    isProductionVerified = false,
                    isBackendUnavailable = true,
                    isPreview = false,
                    isDemo = false
                )
            } else if (!isAuthenticated) {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PRODUCTION",
                    statusChipText = "SIGN IN REQUIRED",
                    subtitle = "Production Gateway Online • Email/Password sign-in required to verify session.",
                    tone = EnvironmentVisualTone.UNAUTHENTICATED,
                    isProductionVerified = false,
                    isBackendUnavailable = false,
                    isPreview = false,
                    isDemo = false
                )
            } else {
                EnvironmentDisplayState(
                    environment = environment,
                    badgeLabel = "PRODUCTION",
                    statusChipText = "VERIFIED",
                    subtitle = "Production Verified • Live backend health and authentication succeeded.",
                    tone = EnvironmentVisualTone.PRODUCTION_VERIFIED,
                    isProductionVerified = true,
                    isBackendUnavailable = false,
                    isPreview = false,
                    isDemo = false
                )
            }
        }
    }
}

