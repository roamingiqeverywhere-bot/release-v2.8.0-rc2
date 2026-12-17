package com.example.data

import com.example.BuildConfig

/**
 * Single source of truth for app version strings across Profile, About,
 * Diagnostics, and Share payloads. Reads directly from BuildConfig generated
 * from app/build.gradle.kts (versionName / versionCode).
 */
object AppVersionInfo {
    val versionName: String
        get() = BuildConfig.VERSION_NAME

    val versionCode: Int
        get() = BuildConfig.VERSION_CODE

    /** Example: "v2.8.1" */
    val shortVersion: String
        get() = "v$versionName"

    /** Example: "RoamingIQ v2.8.1 (Build 273)" */
    val displayVersion: String
        get() = "RoamingIQ v$versionName (Build $versionCode)"

    /** Example: "v2.8.1 (Build 273)" */
    val compactVersion: String
        get() = "v$versionName (Build $versionCode)"
}
