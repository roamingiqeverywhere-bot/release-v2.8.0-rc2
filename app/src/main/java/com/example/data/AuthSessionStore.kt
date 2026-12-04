package com.example.data

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists authenticated backend JWT session across app restarts without exposing secrets in code.
 * Enforces strict environment isolation so switching between DEMO, PREVIEW, and PRODUCTION
 * never leaks or reuses credentials across environments.
 */
data class StoredAuthSession(
    val token: String,
    val userId: String,
    val email: String,
    val fullName: String,
    val role: String,
    val operatorId: String? = null,
    val environmentId: String = AppEnvironment.PREVIEW.id
)

object AuthSessionStore {
    private const val PREFS_PREVIEW = "roamingiq_auth_session_preview_prefs"
    private const val PREFS_PRODUCTION = "roamingiq_auth_session_production_prefs"
    private const val LEGACY_PREFS_NAME = "roamingiq_auth_session_prefs"

    private const val KEY_TOKEN = "jwt_token"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_EMAIL = "email"
    private const val KEY_FULL_NAME = "full_name"
    private const val KEY_ROLE = "role"
    private const val KEY_OPERATOR_ID = "operator_id"
    private const val KEY_ENV_ID = "environment_id"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentEnvironment: AppEnvironment = AppEnvironment.resolveDefaultEnvironment()

    @Volatile
    private var inMemorySession: StoredAuthSession? = null

    fun init(context: Context, environment: AppEnvironment = currentEnvironment) {
        appContext = context.applicationContext
        currentEnvironment = environment
        clearLegacyDemoLeakIfPresent()
        loadSession()
    }

    fun getActiveEnvironment(): AppEnvironment = currentEnvironment

    fun setActiveEnvironment(environment: AppEnvironment) {
        if (currentEnvironment != environment) {
            currentEnvironment = environment
            inMemorySession = null
        }
        loadSession()
    }

    private fun clearLegacyDemoLeakIfPresent() {
        val ctx = appContext ?: return
        try {
            val legacy = ctx.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
            val tok = legacy.getString(KEY_TOKEN, null)
            if (tok == "preview_demo_jwt_999") {
                legacy.edit().clear().apply()
            }
        } catch (_: Exception) {
        }
    }

    private fun prefsFor(env: AppEnvironment): SharedPreferences? {
        val ctx = appContext ?: return null
        return when (env) {
            AppEnvironment.DEMO -> null // Demo sessions are transient and NEVER persisted to disk
            AppEnvironment.PREVIEW -> ctx.getSharedPreferences(PREFS_PREVIEW, Context.MODE_PRIVATE)
            AppEnvironment.PRODUCTION -> ctx.getSharedPreferences(PREFS_PRODUCTION, Context.MODE_PRIVATE)
        }
    }

    private fun prefs(): SharedPreferences? = prefsFor(currentEnvironment)

    fun saveSession(session: StoredAuthSession) {
        if (!currentEnvironment.allowsPersistentAuth || currentEnvironment == AppEnvironment.DEMO) {
            // Never persist transient demo sessions or expose production credentials inside DEMO
            inMemorySession = null
            return
        }
        val scopedSession = session.copy(environmentId = currentEnvironment.id)
        inMemorySession = scopedSession
        prefs()?.edit()?.apply {
            putString(KEY_TOKEN, scopedSession.token)
            putString(KEY_USER_ID, scopedSession.userId)
            putString(KEY_EMAIL, scopedSession.email)
            putString(KEY_FULL_NAME, scopedSession.fullName)
            putString(KEY_ROLE, scopedSession.role)
            putString(KEY_ENV_ID, currentEnvironment.id)
            if (scopedSession.operatorId.isNullOrBlank()) {
                remove(KEY_OPERATOR_ID)
            } else {
                putString(KEY_OPERATOR_ID, scopedSession.operatorId)
            }
            apply()
        }
    }

    fun loadSession(): StoredAuthSession? {
        if (!currentEnvironment.allowsPersistentAuth || currentEnvironment == AppEnvironment.DEMO) {
            inMemorySession = null
            return null
        }
        val p = prefs() ?: return inMemorySession?.takeIf {
            it.environmentId.equals(currentEnvironment.id, ignoreCase = true)
        }
        val storedEnv = p.getString(KEY_ENV_ID, null)?.trim()
        if (!storedEnv.isNullOrBlank() && !storedEnv.equals(currentEnvironment.id, ignoreCase = true)) {
            return null
        }
        val token = p.getString(KEY_TOKEN, null)?.trim()
        val userId = p.getString(KEY_USER_ID, null)?.trim()
        val role = p.getString(KEY_ROLE, null)?.trim()
        if (token.isNullOrBlank() || userId.isNullOrBlank() || role.isNullOrBlank()) {
            return null
        }
        if (token == "preview_demo_jwt_999" || userId == "demo_customer_999") {
            p.edit().clear().apply()
            return null
        }
        val restored = StoredAuthSession(
            token = token,
            userId = userId,
            email = p.getString(KEY_EMAIL, "") ?: "",
            fullName = p.getString(KEY_FULL_NAME, "") ?: "",
            role = role,
            operatorId = p.getString(KEY_OPERATOR_ID, null),
            environmentId = currentEnvironment.id
        )
        inMemorySession = restored
        return restored
    }

    fun getToken(): String? {
        return loadSession()?.token?.takeIf { it.isNotBlank() }
    }

    fun getBearerHeader(): String? {
        val tok = getToken() ?: return null
        return if (tok.startsWith("Bearer ", ignoreCase = true)) tok else "Bearer $tok"
    }

    fun clear() {
        inMemorySession = null
        prefs()?.edit()?.clear()?.apply()
    }

    fun clearEnvironment(env: AppEnvironment) {
        if (currentEnvironment == env) {
            inMemorySession = null
        }
        prefsFor(env)?.edit()?.clear()?.apply()
    }

    fun clearAllEnvironments() {
        inMemorySession = null
        prefsFor(AppEnvironment.PREVIEW)?.edit()?.clear()?.apply()
        prefsFor(AppEnvironment.PRODUCTION)?.edit()?.clear()?.apply()
    }
}
