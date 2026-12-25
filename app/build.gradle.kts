// Publisher trigger: release completion deploys only this commit's verified APK.
// Release publishing contract: package/version/signing are verified before public APK deployment.
import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties
import java.io.FileInputStream
import java.net.URI
import java.util.Base64

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  // alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

fun sanitizeMapsApiKey(rawValue: String, varName: String): String {
  val trimmed = rawValue.trim()
  if (trimmed.isBlank()) return ""
  val upper = trimmed.uppercase()
  val isPlaceholder = listOf(
    "YOUR_", "PLACEHOLDER", "REPLACE_ME", "CHANGEME", "DEFAULT_VALUE", "DUMMY", "TODO", "MOCK_"
  ).any { upper.contains(it) }
  if (trimmed.startsWith("http://", ignoreCase = true) ||
    trimmed.startsWith("https://", ignoreCase = true) ||
    trimmed.any { it.isWhitespace() || it.isISOControl() } ||
    trimmed.contains("\"") ||
    trimmed.contains("\\") ||
    isPlaceholder
  ) {
    println("WARNING: Ignored invalid $varName value (URL, malformed, or placeholder string).")
    return ""
  }
  return trimmed
}

fun resolveExternalMapsKey(vararg names: String): String {
  for (name in names) {
    val raw = (project.findProperty(name) as? String ?: System.getenv(name) ?: "").trim()
    val sanitized = sanitizeMapsApiKey(raw, name)
    if (sanitized.isNotBlank()) return sanitized
  }
  return ""
}

val debugMapsApiKey = resolveExternalMapsKey("GOOGLE_MAPS_API_KEY_DEBUG", "GOOGLE_MAPS_API_KEY")
val releaseMapsApiKey = resolveExternalMapsKey("GOOGLE_MAPS_API_KEY_RELEASE", "GOOGLE_MAPS_API_KEY")

android {
  namespace = "com.example"
  compileSdk = 36

  defaultConfig {
    applicationId = "com.roamingiq.app.next"
    val requestedAppId = (project.findProperty("OVERRIDE_APP_ID") as? String
      ?: System.getenv("OVERRIDE_APP_ID")
      ?: "").trim()
    require(requestedAppId.isBlank() || requestedAppId == "com.roamingiq.app.next") {
      "OVERRIDE_APP_ID must be com.roamingiq.app.next for all builds; refusing mismatched package identity."
    }
    minSdk = 24
    targetSdk = 36
    versionCode = 274
    versionName = "2.8.2"

    fun validateBuildTimeBackendUrl(
      varName: String,
      rawValue: String,
      allowLocalhost: Boolean
    ): Pair<String, String> {
      val trimmed = rawValue.trim()
      if (trimmed.isBlank()) return Pair("", "")
      if (trimmed.any { it.isWhitespace() || it.isISOControl() } || trimmed.contains("\"")) {
        val reason = "Rejected invalid $varName: contains whitespace or illegal characters."
        println("WARNING: $reason")
        return Pair("", reason)
      }
      val lower = trimmed.lowercase()
      val rejectedSecretReason = when {
        trimmed.startsWith("AIza", ignoreCase = true) ->
          "Rejected $varName: Google API key (AIza...) detected where an HTTPS backend URL is expected. Set ROAMINGIQ_*_URL to the Worker HTTPS URL only."
        trimmed.startsWith("eyJ") || lower.startsWith("bearer ") ->
          "Rejected $varName: Auth token/JWT detected where an HTTPS backend URL is expected."
        listOf("postgres://", "postgresql://", "mongodb://", "mysql://", "redis://").any { lower.startsWith(it) } ->
          "Rejected $varName: Database connection URI detected where an HTTPS backend URL is expected."
        listOf("sk_", "pk_", "rk_", "rzp_", "whsec_", "cf_", "ghp_").any { lower.startsWith(it) } ->
          "Rejected $varName: API secret/token detected where an HTTPS backend URL is expected."
        else -> null
      }
      if (rejectedSecretReason != null) {
        println("WARNING: $rejectedSecretReason")
        return Pair("", rejectedSecretReason)
      }
      val parsed = try { URI(trimmed) } catch (_: Exception) { null }
      val scheme = parsed?.scheme?.lowercase().orEmpty()
      val host = parsed?.host?.lowercase().orEmpty()
      val isLoopback = host in setOf("127.0.0.1", "localhost", "10.0.2.2")
      val placeholderHosts = listOf(".invalid", ".example", "example.com", "example.org", "example.net", "your-subdomain", "<")
      if (parsed == null || host.isBlank() || !parsed.userInfo.isNullOrBlank()) {
        val reason = "Rejected $varName: malformed URL (valid https:// gateway URL required)."
        println("WARNING: $reason")
        return Pair("", reason)
      }
      if (scheme != "https" && !(allowLocalhost && scheme == "http" && isLoopback)) {
        val reason = "Rejected $varName: URL must use https:// scheme."
        println("WARNING: $reason")
        return Pair("", reason)
      }
      if (!allowLocalhost && (isLoopback || host == "0.0.0.0" || host == "::1" || host.endsWith(".local") || !host.contains("."))) {
        val reason = "Rejected $varName: localhost or single-label host is not permitted for Production."
        println("WARNING: $reason")
        return Pair("", reason)
      }
      if (placeholderHosts.any { host.contains(it) } || host == "workers.dev") {
        val reason = "Rejected $varName: placeholder domain is not permitted."
        println("WARNING: $reason")
        return Pair("", reason)
      }
      var clean = trimmed.trimEnd('/')
      if (clean.endsWith("/api/v1", ignoreCase = true)) {
        clean = clean.dropLast("/api/v1".length).trimEnd('/')
      }
      return Pair(clean, "")
    }

    buildConfigField("String", "RAZORPAY_KEY_ID", "\"\"")
    buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"\"")
    manifestPlaceholders["GOOGLE_MAPS_API_KEY"] = ""

    val rawCldCloudName = (project.findProperty("CLOUDINARY_CLOUD_NAME") as? String
      ?: System.getenv("CLOUDINARY_CLOUD_NAME")
      ?: "").trim()
    val cldCloudName = if (rawCldCloudName.isBlank()) {
      "faiap5dl"
    } else if (Regex("^[a-z0-9][a-z0-9_-]{1,38}[a-z0-9]$").matches(rawCldCloudName)) {
      rawCldCloudName
    } else {
      println("WARNING: Ignored invalid CLOUDINARY_CLOUD_NAME (expected lowercase cloud identifier, not API key/secret); falling back to safe default.")
      "faiap5dl"
    }
    buildConfigField("String", "CLOUDINARY_CLOUD_NAME", "\"$cldCloudName\"")

    val rawCldPreset = (project.findProperty("CLOUDINARY_UPLOAD_PRESET") as? String
      ?: System.getenv("CLOUDINARY_UPLOAD_PRESET")
      ?: "").trim()
    val cldPreset = if (rawCldPreset.any { it.isWhitespace() || it.isISOControl() } || rawCldPreset.startsWith("AIza", ignoreCase = true)) {
      ""
    } else {
      rawCldPreset
    }
    buildConfigField("String", "CLOUDINARY_UPLOAD_PRESET", "\"$cldPreset\"")

    val defaultProductionBackendUrl = "https://roamingiq-backend-824410808428.asia-south1.run.app"
    val rawProdApiBaseUrl = (project.findProperty("ROAMINGIQ_API_BASE_URL") as? String
      ?: System.getenv("ROAMINGIQ_API_BASE_URL")
      ?: "").trim().ifBlank { defaultProductionBackendUrl }
    val (apiBaseUrl, apiBaseUrlStatus) = validateBuildTimeBackendUrl(
      varName = "ROAMINGIQ_API_BASE_URL",
      rawValue = rawProdApiBaseUrl,
      allowLocalhost = false
    )
    buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
    buildConfigField("String", "API_BASE_URL_STATUS", "\"${apiBaseUrlStatus.replace("\"", "'")}\"")
    buildConfigField("String", "DEFAULT_PRODUCTION_URL", "\"$defaultProductionBackendUrl\"")

    // Validate Preview URL strictly and independently from Production URL (no fallback inheritance).
    val rawPreviewApiBaseUrl = (project.findProperty("ROAMINGIQ_PREVIEW_API_BASE_URL") as? String
      ?: System.getenv("ROAMINGIQ_PREVIEW_API_BASE_URL")
      ?: "")
    val (previewApiBaseUrl, previewApiBaseUrlStatus) = validateBuildTimeBackendUrl(
      varName = "ROAMINGIQ_PREVIEW_API_BASE_URL",
      rawValue = rawPreviewApiBaseUrl,
      allowLocalhost = true
    )
    buildConfigField("String", "PREVIEW_API_BASE_URL", "\"$previewApiBaseUrl\"")
    buildConfigField("String", "PREVIEW_API_BASE_URL_STATUS", "\"${previewApiBaseUrlStatus.replace("\"", "'")}\"")

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    val keyProperties = Properties()
    val keyPropertiesFile = file("key.properties")
    if (keyPropertiesFile.exists()) {
        keyProperties.load(FileInputStream(keyPropertiesFile))
        println("DEBUG: Loaded key.properties from ${keyPropertiesFile.absolutePath}")
    } else {
        println("DEBUG: key.properties not found at ${keyPropertiesFile.absolutePath}")
    }

    create("release") {
      val ksPath = (
        System.getenv("RELEASE_STORE_FILE")
          ?: (project.findProperty("RELEASE_STORE_FILE") as? String)
          ?: keyProperties.getProperty("storeFile")
          ?: "${System.getProperty("user.home")}/roamingiq-signing/roamingiq-production-v2.jks"
      ).trim()
      val ksFile = file(ksPath)
      val homeSigningKs = file("${System.getProperty("user.home")}/roamingiq-signing/roamingiq-production-v2.jks")
      val localKs = file("roamingiq-production-v2.jks")
      val rootKs = file("${rootProject.projectDir.absolutePath}/roamingiq-production-v2.jks")
      val envStorePass = (
        System.getenv("RELEASE_STORE_PASSWORD")
          ?: (project.findProperty("RELEASE_STORE_PASSWORD") as? String)
          ?: keyProperties.getProperty("storePassword")
      )?.trim()
      val envKeyPass = (
        System.getenv("RELEASE_KEY_PASSWORD")
          ?: (project.findProperty("RELEASE_KEY_PASSWORD") as? String)
          ?: keyProperties.getProperty("keyPassword")
          ?: envStorePass
      )?.trim()
      val envAlias = (
        System.getenv("RELEASE_KEY_ALIAS")
          ?: (project.findProperty("RELEASE_KEY_ALIAS") as? String)
          ?: keyProperties.getProperty("keyAlias")
          ?: "roamingiq-prod-v2"
      ).trim().ifBlank { "roamingiq-prod-v2" }

      val resolvedKs = when {
        ksFile.exists() && ksFile.isFile -> ksFile
        homeSigningKs.exists() && homeSigningKs.isFile -> homeSigningKs
        localKs.exists() && localKs.isFile -> localKs
        rootKs.exists() && rootKs.isFile -> rootKs
        else -> throw GradleException(
          "Production signing keystore not found. Refusing to sign a release APK with a debug or fallback key."
        )
      }
      if (resolvedKs.name.equals("debug.keystore", ignoreCase = true)) {
        throw GradleException("Debug keystore cannot be used for a release APK.")
      }
      if (envStorePass.isNullOrBlank() || envKeyPass.isNullOrBlank()) {
        throw GradleException(
          "Production signing passwords are missing. Set RELEASE_STORE_PASSWORD and RELEASE_KEY_PASSWORD or app/key.properties."
        )
      }
      storeFile = resolvedKs
      storePassword = envStorePass
      keyAlias = envAlias
      keyPassword = envKeyPass
      enableV1Signing = true
      enableV2Signing = true
    }
    create("debugConfig") {
      val debugKsPath = System.getenv("DEBUG_KEYSTORE_PATH") ?: "/app/applet/debug.keystore"
      storeFile = file(debugKsPath)
      storePassword = System.getenv("DEBUG_STORE_PASSWORD") ?: "android"
      keyAlias = System.getenv("DEBUG_KEY_ALIAS") ?: "androiddebugkey"
      keyPassword = System.getenv("DEBUG_KEY_PASSWORD") ?: "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      isShrinkResources = false
      buildConfigField("String", "APP_ENVIRONMENT", "\"PRODUCTION\"")
      buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"$releaseMapsApiKey\"")
      manifestPlaceholders["GOOGLE_MAPS_API_KEY"] = releaseMapsApiKey
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      val debugEnv = (project.findProperty("APP_ENVIRONMENT") as? String
        ?: System.getenv("APP_ENVIRONMENT")
        ?: "PRODUCTION").trim().uppercase()
      buildConfigField("String", "APP_ENVIRONMENT", "\"$debugEnv\"")
      buildConfigField("String", "GOOGLE_MAPS_API_KEY", "\"$debugMapsApiKey\"")
      manifestPlaceholders["GOOGLE_MAPS_API_KEY"] = debugMapsApiKey
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      all {
        val sdkDir = listOf(
          rootProject.file("gradle/robolectric-sdk"),
          file("${System.getProperty("user.home")}/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7"),
          file("/home/appuser/.m2/repository/org/robolectric/android-all-instrumented/16-robolectric-13921718-i7")
        ).firstOrNull { dir -> dir.exists() }
        if (sdkDir != null) {
          it.systemProperty("robolectric.dependency.dir", sdkDir.absolutePath)
          it.systemProperty("robolectric.offline", "true")
        }
      }
    }
  }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.addAll(listOf(
    "FIREBASE_APPCHECK_DEBUG_TOKEN",
    "GOOGLE_MAPS_API_KEY",
    "GOOGLE_MAPS_API_KEY_DEBUG",
    "GOOGLE_MAPS_API_KEY_RELEASE",
    "RAZORPAY_KEY_ID",
    "RAZORPAY_KEY_SECRET",
    "CLOUDINARY_API_KEY",
    "CLOUDINARY_API_SECRET",
    "CLOUDINARY_CLOUD_NAME",
    "CLOUDINARY_UPLOAD_PRESET",
    "CLOUDINARY_URL",
    "GEMINI_API_KEY",
    "DATABASE_URL",
    "FIREBASE_CREDENTIALS_JSON",
    "BANK_RECONCILIATION_SECRET",
    "JWT_SECRET_KEY",
    "APP_API_KEY",
    "ADMIN_API_KEY",
    "ENVIRONMENT",
    "PORT",
    "FIREBASE_PROJECT_ID",
    "FIRESTORE_DATABASE_ID",
    "FIRESTORE_MIRROR_ENABLED",
    "DIRECT_UPI_VPA",
    "DIRECT_UPI_PAYEE_NAME",
    "ROAMINGIQ_API_BASE_URL",
    "ROAMINGIQ_PREVIEW_API_BASE_URL",
    "PAYPUR_ENABLED",
    "PAYPUR_BASE_URL",
    "PAYPUR_API_KEY",
    "PAYPUR_SIGNING_SECRET",
    "PAYPUR_SUCCESS_URL",
    "PAYPUR_FAILURE_URL",
    "PAYU_ENV",
    "PAYU_MERCHANT_KEY",
    "PAYU_MERCHANT_SALT",
    "PAYU_SUCCESS_URL",
    "PAYU_FAILURE_URL",
    "PAYU_WEBHOOK_SECRET",
    "SMTP_HOST",
    "SMTP_PORT",
    "SMTP_USER",
    "SMTP_PASSWORD",
    "SMTP_FROM",
    "SMTP_USE_TLS",
    "CLOUDFLARE_API_TOKEN",
    "CLOUDFLARE_ACCOUNT_ID",
    "CLOUDFLARE_TUNNEL_TOKEN",
    "CLOUDFLARE_ZONE_ID",
    "RELEASE_STORE_FILE",
    "RELEASE_STORE_PASSWORD",
    "RELEASE_KEY_PASSWORD",
    "RELEASE_KEY_ALIAS",
    "KEYSTORE_ENCRYPTION_KEY",
    "KEY_BACKUP_PASSPHRASE"
  ))
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.messaging)
  // implementation(libs.firebase.storage)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.play.services.maps)
  implementation(libs.maps.compose)
  implementation(libs.play.services.location)
  // Razorpay checkout is backend-gated; do not add client-side gateway secrets or a direct-UPI payment flow.
  // implementation(libs.razorpay.checkout)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

val enableGoogleMapsRelease = (
  (project.findProperty("ENABLE_GOOGLE_MAPS_RELEASE") as? String)
    ?: System.getenv("ENABLE_GOOGLE_MAPS_RELEASE")
    ?: "false"
).trim().equals("true", ignoreCase = true)

// Fail-fast release guard (DIR-03):
// - Deferred by default while Google Maps is scheduled for a future release (ENABLE_GOOGLE_MAPS_RELEASE != true).
// - When explicitly enabled via -PENABLE_GOOGLE_MAPS_RELEASE=true or ENABLE_GOOGLE_MAPS_RELEASE=true,
//   strictly blocks blank or malformed Google Maps API keys from shipping in Release APK/AAB builds.
abstract class VerifyReleaseMapsApiKeyTask : DefaultTask() {
  @get:Input
  abstract val mapsReleaseEnabled: Property<Boolean>

  @get:Input
  abstract val apiKeyValidFormat: Property<Boolean>

  @get:Input
  abstract val apiKeyLength: Property<Int>

  @TaskAction
  fun verify() {
    if (!mapsReleaseEnabled.get()) {
      println(
        "SKIPPED: Google Maps release key validation deferred (ENABLE_GOOGLE_MAPS_RELEASE != true). " +
          "Maps SDK and UI remain preserved for a future release."
      )
      return
    }
    if (!apiKeyValidFormat.get()) {
      throw GradleException(
        "RELEASE BLOCKED: Missing or invalid Google Maps API key for release build while ENABLE_GOOGLE_MAPS_RELEASE=true. " +
          "Blank-key release builds are not permitted when Google Maps release validation is enabled. " +
          "Supply an externally managed Google Maps Android API key restricted to package 'com.roamingiq.app.next' " +
          "and the release signing certificate SHA-1 fingerprint via -PGOOGLE_MAPS_API_KEY_RELEASE=<key> " +
          "(or GOOGLE_MAPS_API_KEY_RELEASE / GOOGLE_MAPS_API_KEY env var). Do NOT commit API keys to source control."
      )
    }
    println("VERIFIED: External release Google Maps API key format present (length=${apiKeyLength.get()}).")
  }
}

val verifyReleaseMapsApiKey by tasks.registering(VerifyReleaseMapsApiKeyTask::class) {
  group = "verification"
  description = "Verifies that an externally supplied Google Maps Android API key is provided when ENABLE_GOOGLE_MAPS_RELEASE=true."
  mapsReleaseEnabled.set(enableGoogleMapsRelease)
  apiKeyValidFormat.set(releaseMapsApiKey.startsWith("AIza") && releaseMapsApiKey.length >= 30)
  apiKeyLength.set(releaseMapsApiKey.length)
}

tasks.matching {
  it.name in setOf("processReleaseMainManifest", "generateReleaseBuildConfig", "assembleRelease", "bundleRelease")
}.configureEach {
  dependsOn(verifyReleaseMapsApiKey)
}

// Fail-closed release signing guard (Permanent Production Signing Identity v2):
// Blocks release packaging whenever RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_PASSWORD,
// or RELEASE_KEY_ALIAS is missing/invalid, or if a debug keystore/alias is accidentally supplied.
// Never falls back to debug signing and never prints secret values.
abstract class VerifyReleaseSigningConfigTask : DefaultTask() {
  @get:Input
  abstract val keystorePathPresent: Property<Boolean>

  @get:Input
  abstract val keystoreFileName: Property<String>

  @get:Input
  abstract val keystoreIsDebugFile: Property<Boolean>

  @get:Input
  abstract val storePasswordPresent: Property<Boolean>

  @get:Input
  abstract val keyPasswordPresent: Property<Boolean>

  @get:Input
  abstract val keyAliasValue: Property<String>

  @TaskAction
  fun verify() {
    val problems = mutableListOf<String>()
    if (!keystorePathPresent.get()) {
      problems += "Release keystore file not found (set RELEASE_STORE_FILE to the absolute path of roamingiq-production-v2.jks)."
    }
    if (keystoreIsDebugFile.get()) {
      problems += "Refusing to sign a release build with a debug keystore (${keystoreFileName.get()})."
    }
    if (!storePasswordPresent.get()) {
      problems += "RELEASE_STORE_PASSWORD is missing or empty."
    }
    if (!keyPasswordPresent.get()) {
      problems += "RELEASE_KEY_PASSWORD is missing or empty."
    }
    val alias = keyAliasValue.get().trim()
    if (alias.isBlank() || alias.equals("androiddebugkey", ignoreCase = true)) {
      problems += "RELEASE_KEY_ALIAS is missing or set to debug alias (expected 'roamingiq-prod-v2')."
    }
    if (problems.isNotEmpty()) {
      throw GradleException(
        "RELEASE SIGNING BLOCKED (FAIL-CLOSED): Cannot package a production release APK without valid " +
          "permanent release signing credentials for 'roamingiq-prod-v2'. " +
          "Release builds never fall back to debug signing.\n - " + problems.joinToString("\n - ")
      )
    }
    println(
      "VERIFIED: Release signing configuration present (keystore=${keystoreFileName.get()}, alias=$alias, credentials redacted)."
    )
  }
}

val verifyReleaseSigningConfig by tasks.registering(VerifyReleaseSigningConfigTask::class) {
  group = "verification"
  description = "Fails closed if production release signing keystore or credentials are missing or point to debug signing."
  val rel = android.signingConfigs.getByName("release")
  val sf = rel.storeFile
  keystorePathPresent.set(sf != null && sf.exists() && sf.isFile && sf.length() > 0L)
  keystoreFileName.set(sf?.name ?: "(unset)")
  keystoreIsDebugFile.set(
    sf != null && (sf.name.equals("debug.keystore", ignoreCase = true) || sf.absolutePath.contains("debug.keystore", ignoreCase = true))
  )
  storePasswordPresent.set(!rel.storePassword.isNullOrBlank())
  keyPasswordPresent.set(!rel.keyPassword.isNullOrBlank())
  keyAliasValue.set(rel.keyAlias ?: "")
}

tasks.matching {
  it.name in setOf("packageRelease", "assembleRelease", "bundleRelease", "validateSigningRelease")
}.configureEach {
  dependsOn(verifyReleaseSigningConfig)
}

abstract class SyncApkDeliverablesTask : DefaultTask() {
  @get:Internal
  abstract val rootDirPath: Property<String>

  @TaskAction
  fun syncApks() {
    val root = File(rootDirPath.get())
    val releaseSigned = File(root, "app/build/outputs/apk/release/app-release.apk")
    val releaseUnsigned = File(root, "app/build/outputs/apk/release/app-release-unsigned.apk")
    val builtDebug = File(root, "app/build/outputs/apk/debug/app-debug.apk")

    if (releaseSigned.exists() && releaseSigned.length() > 0L) {
      listOf(
        File(root, "RoamingIQ-latest.apk"),
        File(root, "apk_downloads/RoamingIQ-latest.apk"),
        File(root, "apk_downloads/RoamingIQ-2.8.0-release.apk"),
        File(root, "public/apk_downloads/RoamingIQ-latest.apk")
      ).forEach { dst ->
        dst.parentFile?.mkdirs()
        releaseSigned.copyTo(dst, overwrite = true)
      }
    }

    if (releaseUnsigned.exists() && releaseUnsigned.length() > 0L) {
      listOf(
        File(root, "apk_downloads/RoamingIQ-2.7.1-release-unsigned.apk"),
        File(root, "public/apk_downloads/RoamingIQ-2.7.1-release-unsigned.apk")
      ).forEach { dst ->
        dst.parentFile?.mkdirs()
        releaseUnsigned.copyTo(dst, overwrite = true)
      }
    }

    if (builtDebug.exists() && builtDebug.length() > 0L) {
      val cleanInstallDebug = File(root, "apk_downloads/RoamingIQ-2.8.0-next-clean-install.apk")
      cleanInstallDebug.parentFile?.mkdirs()
      builtDebug.copyTo(cleanInstallDebug, overwrite = true)
    }
  }
}

val syncApkDeliverables by tasks.registering(SyncApkDeliverablesTask::class) {
  rootDirPath.set(rootProject.projectDir.absolutePath)
}

tasks.matching { it.name in setOf("assembleDebug", "assembleRelease") }.configureEach {
  finalizedBy(syncApkDeliverables)
}

