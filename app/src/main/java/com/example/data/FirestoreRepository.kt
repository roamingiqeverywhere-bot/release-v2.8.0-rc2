package com.example.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import com.example.data.media.MediaCategory
import com.example.data.media.MediaUploadRequest
import com.example.data.media.MediaServiceFactory
import com.example.data.media.ImageCompressor

object FirestoreRepository {
  private const val TAG = "FirestoreRepository"

  const val DEFAULT_NAMED_DATABASE_ID = "ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40"

  @Volatile
  private var cachedDb: FirebaseFirestore? = null

  @Volatile
  private var boundDatabaseId: String? = null

  private val auth: FirebaseAuth? by lazy {
    try {
      FirebaseAuth.getInstance()
    } catch (e: Exception) {
      null
    }
  }

  val isFirebaseAuthConfigured: Boolean
    get() = (auth != null)

  /**
   * Resolves the authoritative named Firestore database ID from application resources.
   * Never returns "(default)" and never triggers a default-database fallback.
   */
  fun resolveDatabaseId(ctx: android.content.Context?): String? {
    val context = ctx ?: appContext ?: return null
    val resId = context.resources.getIdentifier("firestore_database_id", "string", context.packageName)
    if (resId == 0) return null
    val dbId = context.getString(resId).trim()
    return if (dbId.isNotBlank() && dbId != "(default)") dbId else null
  }

  fun getConfiguredDatabaseId(): String? = boundDatabaseId ?: resolveDatabaseId(appContext)

  fun isContextInitialized(): Boolean = appContext != null

  private val db: FirebaseFirestore?
    get() {
      cachedDb?.let { return it }
      val ctx = appContext ?: return null
      val dbId = resolveDatabaseId(ctx)
      if (dbId == null) {
        Log.e(TAG, "Refusing Firestore initialization: named firestore_database_id resource missing or resolved to (default).")
        return null
      }
      return try {
        synchronized(this) {
          cachedDb?.let { return it }
          Log.i(TAG, "Initializing Firestore with named database: $dbId")
          val instance = FirebaseFirestore.getInstance(dbId)
          cachedDb = instance
          boundDatabaseId = dbId
          instance
        }
      } catch (e: Exception) {
        Log.e(TAG, "Error initializing named Firestore database ($dbId): ${e.message}")
        null
      }
    }

  fun getCurrentUserId(): String? {
    return auth?.currentUser?.uid
  }

  fun getCurrentUserEmail(): String? {
    return auth?.currentUser?.email
  }

  fun isUserAuthenticated(): Boolean {
    return auth?.currentUser != null
  }

  suspend fun registerWithEmail(email: String, pass: String): Boolean {
    val firebaseAuth = auth ?: return false
    return try {
      firebaseAuth.createUserWithEmailAndPassword(email, pass).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Registration notice: ${e.message}")
      false
    }
  }

  suspend fun loginWithEmail(email: String, pass: String): Boolean {
    val firebaseAuth = auth ?: return false
    return try {
      firebaseAuth.signInWithEmailAndPassword(email, pass).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Login notice: ${e.message}")
      false
    }
  }

  @Volatile
  var idTokenOverrideForTesting: String? = null

  fun getCurrentUserDisplayName(): String? {
    return auth?.currentUser?.displayName
  }

  suspend fun getFirebaseIdToken(forceRefresh: Boolean = false): String? {
    idTokenOverrideForTesting?.let { return it }
    val user = auth?.currentUser ?: return null
    return try {
      user.getIdToken(forceRefresh).await()?.token
    } catch (e: Exception) {
      Log.w(TAG, "Failed to retrieve Firebase ID token: ${e.message}")
      null
    }
  }

  suspend fun loginAndGetIdToken(email: String, pass: String): Pair<Boolean, String?> {
    idTokenOverrideForTesting?.let { return Pair(true, it) }
    val firebaseAuth = auth ?: return Pair(false, null)
    return try {
      val authResult = firebaseAuth.signInWithEmailAndPassword(email, pass).await()
      val token = authResult.user?.getIdToken(false)?.await()?.token
      if (token != null) {
        Pair(true, token)
      } else {
        Pair(false, "Firebase did not issue an ID token")
      }
    } catch (e: Exception) {
      Log.w(TAG, "Firebase login notice: ${e.message}")
      Pair(false, e.message ?: "Authentication failed")
    }
  }

  suspend fun registerAndGetIdToken(email: String, pass: String, fullName: String = ""): Pair<Boolean, String?> {
    idTokenOverrideForTesting?.let { return Pair(true, it) }
    val firebaseAuth = auth ?: return Pair(false, null)
    return try {
      val authResult = firebaseAuth.createUserWithEmailAndPassword(email, pass).await()
      val user = authResult.user
      if (user != null && fullName.isNotBlank()) {
        try {
          val profileUpdates = com.google.firebase.auth.UserProfileChangeRequest.Builder()
            .setDisplayName(fullName)
            .build()
          user.updateProfile(profileUpdates).await()
        } catch (_: Exception) {
        }
      }
      val token = user?.getIdToken(false)?.await()?.token
      if (token != null) {
        Pair(true, token)
      } else {
        Pair(false, "Firebase did not issue an ID token")
      }
    } catch (e: Exception) {
      Log.w(TAG, "Firebase registration notice: ${e.message}")
      Pair(false, e.message ?: "Registration failed")
    }
  }

  fun logout() {
    try {
      auth?.signOut()
    } catch (e: Exception) {
      Log.w(TAG, "Logout notice: ${e.message}")
    }
  }

  @Volatile
  var legacyBookingsOverrideForTesting: List<BookingRecord>? = null

  @Volatile
  var activeEnvironmentProvider: () -> AppEnvironment = { AppEnvironment.resolveDefaultEnvironment() }

  fun currentEnvironment(): AppEnvironment = activeEnvironmentProvider()

  fun resolveCollectionName(
    baseCollection: String,
    env: AppEnvironment = currentEnvironment()
  ): String = env.resolveFirestoreCollection(baseCollection)

  fun isWritePermittedForEnvironment(env: AppEnvironment = currentEnvironment()): Boolean {
    return env != AppEnvironment.DEMO
  }

  private fun isLegacyV1HexColor(hex: String?, vararg legacyHexes: String): Boolean {
    val norm = hex?.trim()?.uppercase().orEmpty()
    if (norm.isBlank()) return true
    return legacyHexes.any { it.equals(norm, ignoreCase = true) }
  }

  fun sanitizeLegacyBookingStatus(rawStatus: String?): String {
    val norm = rawStatus?.trim()?.uppercase().orEmpty()
    return when (norm) {
      "CANCELLED", "REJECTED" -> norm
      "PAID", "CONFIRMED", "COMPLETED", "" -> "LEGACY_UNVERIFIED"
      else -> if (norm.startsWith("LEGACY_")) norm else "LEGACY_UNVERIFIED"
    }
  }

  fun addBooking(booking: BookingRecord) {
    // Legacy Firestore booking writes are disabled; backend API is the sole authoritative writer.
  }

  suspend fun saveBookingToFirestore(booking: BookingRecord): Boolean {
    // Strictly read-only for legacy Firestore bookings to preserve existing records untouched.
    Log.i(TAG, "Refusing client write to Firestore bookings (${booking.bookingId}); backend is authoritative.")
    return false
  }

  /**
   * Read-only compatibility fetch for legacy Firestore bookings (such as RIQ506713)
   * stored in the named database `ai-studio-android-remixroa-2ba76e78-01d8-4822-a356-c4f6b7614b40`.
   * Never modifies or deletes Firestore documents and never marks unverified records PAID/CONFIRMED.
   * Blocked in DEMO mode to guarantee zero access to real customer data.
   */
  suspend fun fetchLegacyBookingsReadOnly(): List<BookingRecord> {
    if (currentEnvironment() == AppEnvironment.DEMO) {
      Log.i(TAG, "DEMO mode active: refusing access to real/legacy customer bookings.")
      return emptyList()
    }
    legacyBookingsOverrideForTesting?.let { overrideList ->
      return overrideList.map { rec ->
        rec.copy(status = sanitizeLegacyBookingStatus(rec.status))
      }
    }
    return try {
      val firestore = db ?: return emptyList()
      val targetCollection = resolveCollectionName("bookings")
      val snapshot = withTimeoutOrNull(2500L) {
        firestore.collection(targetCollection).get().await()
      } ?: return emptyList()

      snapshot.documents.mapNotNull { doc ->
        val id = doc.getString("bookingId") ?: doc.id.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val userId = doc.getString("userId") ?: "legacy_firestore_user"
        val title = doc.getString("itemTitle") ?: doc.getString("title") ?: "Legacy RoamingIQ Booking"
        val category = doc.getString("category") ?: "BUS"
        val amount = doc.getLong("amountPaidInr")?.toInt()
          ?: doc.getLong("amount")?.toInt()
          ?: 0
        val rawStatus = doc.getString("status")
        val safeStatus = sanitizeLegacyBookingStatus(rawStatus)
        val date = doc.getString("date") ?: ""
        val ref = doc.getString("referenceNumber") ?: id
        val opId = doc.getString("operatorId") ?: "op_legacy"
        BookingRecord(
          bookingId = id,
          userId = userId,
          itemTitle = title,
          category = category,
          amountPaidInr = amount,
          status = safeStatus,
          date = date,
          referenceNumber = ref,
          operatorId = opId
        )
      }
    } catch (e: Exception) {
      Log.i(TAG, "Firestore legacy bookings read-only query unavailable: ${e.message}")
      emptyList()
    }
  }

  suspend fun fetchBookingsFromFirestore(): List<BookingRecord> {
    return fetchLegacyBookingsReadOnly()
  }

  suspend fun saveCustomRequestToFirestore(request: CustomTripRequest): Boolean {
    if (!isWritePermittedForEnvironment()) {
      Log.i(TAG, "DEMO mode active: refusing Firestore write for custom_requests.")
      return false
    }
    return try {
      val firestore = db ?: return false
      val env = currentEnvironment()
      val data = mapOf(
        "id" to request.id,
        "requestNumber" to request.requestNumber,
        "destination" to request.destination,
        "startDate" to request.startDate,
        "durationDays" to request.durationDays,
        "travellersCount" to request.travellersCount,
        "budgetInr" to request.budgetInr,
        "notes" to request.notes,
        "status" to request.status,
        "userId" to (getCurrentUserId() ?: "anonymous"),
        "environment" to env.id
      )
      firestore.collection(resolveCollectionName("custom_requests", env)).document(request.id).set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Notice: Custom request saved locally (Firestore sync unavailable: ${e.message})")
      false
    }
  }

  @Volatile
  var appContext: android.content.Context? = null

  fun initContext(context: android.content.Context) {
    appContext = context.applicationContext
    // Pre-resolve database ID cleanly once context is available (never touching (default))
    resolveDatabaseId(appContext)?.let { dbId ->
      boundDatabaseId = dbId
    }
  }

  @androidx.annotation.VisibleForTesting
  fun resetForTests() {
    synchronized(this) {
      appContext = null
      cachedDb = null
      boundDatabaseId = null
      legacyBookingsOverrideForTesting = null
    }
  }

  suspend fun uploadImageToStorage(
    propertyId: String,
    operatorId: String,
    imageUriStr: String,
    onProgress: (Float) -> Unit
  ): Result<String> {
    return uploadImageToStorage(appContext, propertyId, operatorId, imageUriStr, onProgress)
  }

  suspend fun uploadImageToStorage(
    context: android.content.Context?,
    propertyId: String,
    operatorId: String,
    imageUriStr: String,
    onProgress: (Float) -> Unit
  ): Result<String> = withContext(Dispatchers.IO) {
    return@withContext try {
      // 1. Preserve existing verified HTTP(S) URLs untouched; reject raw data: URIs
      if (imageUriStr.startsWith("data:image/")) {
        return@withContext Result.failure(IllegalArgumentException("Base64 data URIs are not persistent media URLs. Upload original image to Cloudinary."))
      }
      if (imageUriStr.startsWith("http://") || imageUriStr.startsWith("https://")) {
        return@withContext Result.success(imageUriStr)
      }

      val uri = android.net.Uri.parse(imageUriStr)
      val ctx = context ?: appContext
      val rawBytes: ByteArray? = ctx?.contentResolver?.openInputStream(uri)?.use { it.readBytes() }

      if (rawBytes == null || rawBytes.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException("Unable to read image bytes from $imageUriStr"))
      }

      // 2. Client-side aspect-ratio compression & downscaling (reduces 5MB to ~150KB)
      val compressed = ImageCompressor.compressForCategory(rawBytes, MediaCategory.OPERATOR_PROPERTY)

      // 3. Upload via provider-independent MediaStorageService (Cloudinary Free)
      val uploadRequest = MediaUploadRequest(
        fileBytes = compressed.compressedBytes,
        originalFileName = "property_${propertyId}_${System.currentTimeMillis()}.${if (compressed.mimeType.contains("webp")) "webp" else "jpg"}",
        mimeType = compressed.mimeType,
        category = MediaCategory.OPERATOR_PROPERTY,
        uploaderUserId = operatorId,
        uploaderRole = "OPERATOR",
        entityId = propertyId
      )

      val mediaResult = MediaServiceFactory.getMediaService().uploadImage(uploadRequest, onProgress)
      if (mediaResult.isFailure) {
        val err = mediaResult.exceptionOrNull() ?: IllegalStateException("Cloudinary media upload failed")
        Log.e(TAG, "Property media upload failed closed: ${err.message}")
        return@withContext Result.failure(err)
      }
      val uploadResult = mediaResult.getOrThrow()
      val secureUrl = uploadResult.secureUrl
      if (!secureUrl.startsWith("https://")) {
        return@withContext Result.failure(IllegalStateException("Invalid non-HTTPS URL returned by media provider"))
      }

      // 4. Store metadata and verified HTTPS URL + Cloudinary public_id in Firestore document
      val firestore = if (isWritePermittedForEnvironment()) db else null
      if (firestore != null) {
        val imageId = "img_" + System.currentTimeMillis() + "_" + (1000..9999).random()
        val metadata = mapOf(
          "imageId" to imageId,
          "propertyId" to propertyId,
          "operatorId" to operatorId,
          "downloadUrl" to secureUrl,
          "publicId" to uploadResult.publicId,
          "bytes" to compressed.compressedBytes.size.toLong(),
          "format" to compressed.mimeType,
          "sha256" to uploadResult.sha256Hash,
          "environment" to currentEnvironment().id,
          "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )
        try {
          firestore.collection(resolveCollectionName("properties")).document(propertyId).collection("images").document(imageId).set(metadata).await()
        } catch (_: Throwable) {}
      }

      Result.success(secureUrl)
    } catch (e: Exception) {
      Log.e(TAG, "Property media upload failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun uploadBrandingImageToStorage(
    context: android.content.Context,
    brandingKey: String,
    imageUri: android.net.Uri
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val uriStr = imageUri.toString()
      // Preserve existing external HTTP(S) URLs untouched; reject Base64 data URIs
      if (uriStr.startsWith("data:image/")) {
        return@withContext Result.failure(IllegalArgumentException("Base64 data URIs cannot be saved as CMS branding assets."))
      }
      if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
        return@withContext Result.success(uriStr)
      }

      val contentResolver = context.contentResolver
      val rawBytes = contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(java.io.IOException("Unable to read image data from the selected file."))

      if (rawBytes.isEmpty()) {
        return@withContext Result.failure(IllegalArgumentException("Selected image file is empty."))
      }

      // 1. Client-side compression & aspect downscaling
      val compressed = ImageCompressor.compressForCategory(rawBytes, MediaCategory.CMS_BRANDING)

      // 2. Upload via provider-independent MediaStorageService (Cloudinary Free)
      val uploadRequest = MediaUploadRequest(
        fileBytes = compressed.compressedBytes,
        originalFileName = "${brandingKey}_${System.currentTimeMillis()}.${if (compressed.mimeType.contains("webp")) "webp" else "jpg"}",
        mimeType = compressed.mimeType,
        category = MediaCategory.CMS_BRANDING,
        uploaderUserId = getCurrentUserId() ?: "admin_user",
        uploaderRole = "ADMIN",
        entityId = brandingKey
      )

      val mediaResult = MediaServiceFactory.getMediaService().uploadImage(uploadRequest)
      if (mediaResult.isSuccess) {
        val uploadResult = mediaResult.getOrThrow()
        if (!uploadResult.secureUrl.startsWith("https://")) {
          return@withContext Result.failure(IllegalStateException("Invalid non-HTTPS URL returned by media provider"))
        }
        Result.success(uploadResult.secureUrl)
      } else {
        val err = mediaResult.exceptionOrNull() ?: IllegalStateException("Branding image upload failed")
        Log.e(TAG, "Branding image upload failed closed: ${err.message}")
        Result.failure(err)
      }
    } catch (e: Exception) {
      Log.e(TAG, "Branding image upload failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun uploadBrandingImageToStorage(
    brandingKey: String,
    imageUri: android.net.Uri
  ): Result<String> = withContext(Dispatchers.IO) {
    val uriStr = imageUri.toString()
    if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
      return@withContext Result.success(uriStr)
    }
    val ctx = appContext
    if (ctx != null) {
      return@withContext uploadBrandingImageToStorage(ctx, brandingKey, imageUri)
    }
    Result.failure(IllegalStateException("Application context unavailable for URI resolution. Please initialize context."))
  }

  suspend fun uploadUserAvatar(
    context: android.content.Context,
    userId: String,
    imageUri: android.net.Uri,
    onProgress: ((Float) -> Unit)? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val uriStr = imageUri.toString()
      if (uriStr.startsWith("data:")) {
        return@withContext Result.failure(IllegalArgumentException("Base64 data URIs are not permitted for user avatars."))
      }
      val rawBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(java.io.IOException("Unable to read image bytes."))

      val compressed = ImageCompressor.compressForCategory(rawBytes, MediaCategory.USER_AVATAR)

      val uploadRequest = MediaUploadRequest(
        fileBytes = compressed.compressedBytes,
        originalFileName = "avatar_${userId}.webp",
        mimeType = compressed.mimeType,
        category = MediaCategory.USER_AVATAR,
        uploaderUserId = userId,
        uploaderRole = "CUSTOMER",
        entityId = userId
      )

      val uploadResult = MediaServiceFactory.getMediaService().uploadImage(uploadRequest, onProgress).getOrThrow()
      if (!uploadResult.secureUrl.startsWith("https://") || uploadResult.publicId.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Invalid non-HTTPS URL or blank publicId returned by media provider"))
      }

      // Update Firestore user document with new avatarUrl (never in DEMO)
      val firestore = if (isWritePermittedForEnvironment()) db else null
      if (firestore != null) {
        firestore.collection(resolveCollectionName("users")).document(userId).update("avatarUrl", uploadResult.secureUrl).await()
      }

      Result.success(uploadResult.secureUrl)
    } catch (e: Exception) {
      Log.e(TAG, "Avatar upload failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun uploadCommunityImage(
    context: android.content.Context,
    userId: String,
    uploaderRole: String,
    imageUri: android.net.Uri,
    postTag: String,
    onProgress: ((Float) -> Unit)? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val uriStr = imageUri.toString()
      if (uriStr.startsWith("data:")) {
        return@withContext Result.failure(IllegalArgumentException("Base64 data URIs are not permitted for community images."))
      }
      val rawBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(java.io.IOException("Unable to read image bytes."))

      val compressed = ImageCompressor.compressForCategory(rawBytes, MediaCategory.COMMUNITY_POST)

      val uploadRequest = MediaUploadRequest(
        fileBytes = compressed.compressedBytes,
        originalFileName = "post_${userId}_${System.currentTimeMillis()}.webp",
        mimeType = compressed.mimeType,
        category = MediaCategory.COMMUNITY_POST,
        uploaderUserId = userId,
        uploaderRole = uploaderRole,
        entityId = postTag
      )

      val uploadResult = MediaServiceFactory.getMediaService().uploadImage(uploadRequest, onProgress).getOrThrow()
      if (!uploadResult.secureUrl.startsWith("https://") || uploadResult.publicId.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Invalid non-HTTPS URL or blank publicId returned by media provider"))
      }

      val firestore = if (isWritePermittedForEnvironment()) db else null
      if (firestore != null && postTag.isNotBlank()) {
        val mediaId = "comm_img_" + System.currentTimeMillis()
        val metadata = mapOf(
          "mediaId" to mediaId,
          "userId" to userId,
          "postTag" to postTag,
          "downloadUrl" to uploadResult.secureUrl,
          "publicId" to uploadResult.publicId,
          "bytes" to uploadResult.bytes,
          "format" to uploadResult.format,
          "sha256" to uploadResult.sha256Hash,
          "environment" to currentEnvironment().id,
          "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )
        firestore.collection(resolveCollectionName("community_media")).document(mediaId).set(metadata).await()
      }

      Result.success(uploadResult.secureUrl)
    } catch (e: Exception) {
      Log.e(TAG, "Community image upload failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun uploadCommunityVideo(
    context: android.content.Context,
    userId: String,
    uploaderRole: String,
    videoUri: android.net.Uri,
    postTag: String,
    onProgress: ((Float) -> Unit)? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val uriStr = videoUri.toString()
      if (uriStr.startsWith("data:")) {
        return@withContext Result.failure(IllegalArgumentException("Base64 data URIs are not permitted for community videos."))
      }
      val rawBytes = context.contentResolver.openInputStream(videoUri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(java.io.IOException("Unable to read video bytes."))

      val uploadResult = MediaServiceFactory.getMediaService().uploadVideo(
        fileBytes = rawBytes,
        fileName = "post_video_${userId}_${System.currentTimeMillis()}.mp4",
        uploaderUserId = userId,
        uploaderRole = uploaderRole,
        onProgress = onProgress
      ).getOrThrow()
      if (!uploadResult.secureUrl.startsWith("https://") || uploadResult.publicId.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Invalid non-HTTPS URL or blank publicId returned by media provider"))
      }

      val firestore = if (isWritePermittedForEnvironment()) db else null
      if (firestore != null && postTag.isNotBlank()) {
        val mediaId = "comm_vid_" + System.currentTimeMillis()
        val metadata = mapOf(
          "mediaId" to mediaId,
          "userId" to userId,
          "postTag" to postTag,
          "downloadUrl" to uploadResult.secureUrl,
          "publicId" to uploadResult.publicId,
          "bytes" to uploadResult.bytes,
          "format" to uploadResult.format,
          "sha256" to uploadResult.sha256Hash,
          "isVideo" to true,
          "environment" to currentEnvironment().id,
          "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )
        firestore.collection(resolveCollectionName("community_media")).document(mediaId).set(metadata).await()
      }

      Result.success(uploadResult.secureUrl)
    } catch (e: Exception) {
      Log.e(TAG, "Community video upload failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun uploadDestinationImage(
    context: android.content.Context,
    destId: String,
    adminId: String,
    imageUri: android.net.Uri,
    onProgress: ((Float) -> Unit)? = null
  ): Result<String> = withContext(Dispatchers.IO) {
    try {
      val uriStr = imageUri.toString()
      if (uriStr.startsWith("data:")) {
        return@withContext Result.failure(IllegalArgumentException("Base64 data URIs are not permitted for destination images."))
      }
      val rawBytes = context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
        ?: return@withContext Result.failure(java.io.IOException("Unable to read image bytes."))

      val compressed = ImageCompressor.compressForCategory(rawBytes, MediaCategory.DESTINATION_GALLERY)

      val uploadRequest = MediaUploadRequest(
        fileBytes = compressed.compressedBytes,
        originalFileName = "dest_${destId}_${System.currentTimeMillis()}.webp",
        mimeType = compressed.mimeType,
        category = MediaCategory.DESTINATION_GALLERY,
        uploaderUserId = adminId,
        uploaderRole = "ADMIN",
        entityId = destId
      )

      val uploadResult = MediaServiceFactory.getMediaService().uploadImage(uploadRequest, onProgress).getOrThrow()
      if (!uploadResult.secureUrl.startsWith("https://") || uploadResult.publicId.isBlank()) {
        return@withContext Result.failure(IllegalStateException("Invalid non-HTTPS URL or blank publicId returned by media provider"))
      }

      val firestore = if (isWritePermittedForEnvironment()) db else null
      if (firestore != null) {
        val imageId = "dest_img_" + System.currentTimeMillis()
        val metadata = mapOf(
          "imageId" to imageId,
          "destinationId" to destId,
          "adminId" to adminId,
          "downloadUrl" to uploadResult.secureUrl,
          "publicId" to uploadResult.publicId,
          "bytes" to uploadResult.bytes,
          "format" to uploadResult.format,
          "sha256" to uploadResult.sha256Hash,
          "environment" to currentEnvironment().id,
          "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
        )
        firestore.collection(resolveCollectionName("destinations")).document(destId).collection("gallery").document(imageId).set(metadata).await()
      }

      Result.success(uploadResult.secureUrl)
    } catch (e: Exception) {
      Log.e(TAG, "Destination image upload failed: ${e.message}")
      Result.failure(e)
    }
  }

  suspend fun saveBrandingDraftToFirestore(branding: AppBranding): Boolean {
    if (!isWritePermittedForEnvironment()) return false
    return try {
      val firestore = db ?: return false
      val data = mapOf(
        "id" to "branding_draft",
        "brandName" to branding.brandName,
        "tagline" to branding.tagline,
        "supportingTagline" to branding.supportingTagline,
        "mainLogoUrl" to branding.mainLogoUrl,
        "splashLogoUrl" to branding.splashLogoUrl,
        "splashBackgroundUrl" to branding.splashBackgroundUrl,
        "loginLogoUrl" to branding.loginLogoUrl,
        "loginBackgroundUrl" to branding.loginBackgroundUrl,
        "published" to false,
        "brandingVersion" to branding.brandingVersion,
        "updatedAt" to branding.updatedAt,
        "environment" to currentEnvironment().id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("settings")).document("branding_draft").set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Notice: Branding draft saved locally: ${e.message}")
      false
    }
  }

  suspend fun saveBrandingToFirestore(branding: AppBranding): Boolean {
    if (!isWritePermittedForEnvironment()) return false
    return try {
      val firestore = db ?: return false
      val data = mapOf(
        "id" to "active_branding",
        "brandName" to branding.brandName,
        "tagline" to branding.tagline,
        "supportingTagline" to branding.supportingTagline,
        "mainLogoUrl" to branding.mainLogoUrl,
        "splashLogoUrl" to branding.splashLogoUrl,
        "splashBackgroundUrl" to branding.splashBackgroundUrl,
        "loginLogoUrl" to branding.loginLogoUrl,
        "loginBackgroundUrl" to branding.loginBackgroundUrl,
        "contactEmail" to branding.contactEmail,
        "contactPhone" to branding.contactPhone,
        "supportHours" to branding.supportHours,
        "primaryColorHex" to branding.primaryColorHex,
        "secondaryColorHex" to branding.secondaryColorHex,
        "backgroundColorHex" to branding.backgroundColorHex,
        "cardColorHex" to branding.cardColorHex,
        "headingText" to branding.headingText,
        "welcomeMessage" to branding.welcomeMessage,
        "loginButtonText" to branding.loginButtonText,
        "showSignup" to branding.showSignup,
        "published" to branding.published,
        "brandingVersion" to branding.brandingVersion,
        "updatedAt" to branding.updatedAt,
        "updatedBy" to branding.updatedBy,
        "environment" to currentEnvironment().id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("settings")).document("branding").set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Notice: Branding saved locally (Firestore offline: ${e.message})")
      false
    }
  }

  /**
   * Normalizes remote or cached AppBranding so legacy v1 theme docs in Firestore cannot
   * silently downgrade Preview back to pre-redesign (#FF6B18 / #0A2540 / #112A45) colors.
   */
  fun normalizeBrandingForLatestTheme(candidate: AppBranding): AppBranding {
    val defaults = AppBranding()
    val isLegacyVersion = candidate.brandingVersion < defaults.brandingVersion
    val primaryHex = if (isLegacyVersion && isLegacyV1HexColor(candidate.primaryColorHex, "#FF6B18", "#FF6B00")) {
      defaults.primaryColorHex
    } else candidate.primaryColorHex.ifBlank { defaults.primaryColorHex }

    val secondaryHex = if (isLegacyVersion && isLegacyV1HexColor(candidate.secondaryColorHex, "#20D6C7", "#00897B")) {
      defaults.secondaryColorHex
    } else candidate.secondaryColorHex.ifBlank { defaults.secondaryColorHex }

    val bgHex = if (isLegacyVersion && isLegacyV1HexColor(candidate.backgroundColorHex, "#0A2540", "#0A0F1D")) {
      defaults.backgroundColorHex
    } else candidate.backgroundColorHex.ifBlank { defaults.backgroundColorHex }

    val cardHex = if (isLegacyVersion && isLegacyV1HexColor(candidate.cardColorHex, "#112A45", "#111928")) {
      defaults.cardColorHex
    } else candidate.cardColorHex.ifBlank { defaults.cardColorHex }

    val tagline = if (isLegacyVersion && candidate.tagline.equals("Your Trip. Your Budget. Our Plan.", ignoreCase = true)) {
      defaults.tagline
    } else candidate.tagline.ifBlank { defaults.tagline }

    val heading = if (isLegacyVersion && candidate.headingText.equals("Welcome to RoamingIQ", ignoreCase = true)) {
      defaults.headingText
    } else candidate.headingText.ifBlank { defaults.headingText }

    return candidate.copy(
      brandName = candidate.brandName.ifBlank { defaults.brandName },
      tagline = tagline,
      supportingTagline = candidate.supportingTagline.ifBlank { defaults.supportingTagline },
      primaryColorHex = primaryHex,
      secondaryColorHex = secondaryHex,
      backgroundColorHex = bgHex,
      cardColorHex = cardHex,
      headingText = heading,
      welcomeMessage = candidate.welcomeMessage.ifBlank { defaults.welcomeMessage },
      brandingVersion = maxOf(candidate.brandingVersion, defaults.brandingVersion)
    )
  }

  suspend fun fetchBrandingFromFirestore(): AppBranding? {
    if (currentEnvironment() == AppEnvironment.DEMO) return AppBranding()
    return withContext(Dispatchers.IO) {
      try {
        val firestore = db ?: return@withContext null
        val doc = withTimeoutOrNull(2000L) {
          firestore.collection(resolveCollectionName("settings")).document("branding").get().await()
        } ?: return@withContext null

        if (!doc.exists()) return@withContext null
        val defaults = AppBranding()
        val rawLoginBg = doc.getString("loginBackgroundUrl") ?: ""
        val loginBg = if (rawLoginBg.contains("diveagar") || rawLoginBg.contains("github") || rawLoginBg.contains("unsplash")) "" else rawLoginBg

        val rawSplashBg = doc.getString("splashBackgroundUrl") ?: ""
        val splashBg = if (rawSplashBg.contains("diveagar") || rawSplashBg.contains("github") || rawSplashBg.contains("unsplash")) "" else rawSplashBg

        val rawLogo = doc.getString("mainLogoUrl") ?: ""
        val logo = if (rawLogo.contains("diveagar") || rawLogo.contains("github") || rawLogo.contains("unsplash")) "" else rawLogo

        val raw = AppBranding(
          id = doc.getString("id") ?: "active_branding",
          brandName = doc.getString("brandName") ?: defaults.brandName,
          tagline = doc.getString("tagline") ?: defaults.tagline,
          supportingTagline = doc.getString("supportingTagline") ?: defaults.supportingTagline,
          mainLogoUrl = logo,
          splashLogoUrl = doc.getString("splashLogoUrl") ?: "",
          splashBackgroundUrl = splashBg,
          loginLogoUrl = doc.getString("loginLogoUrl") ?: "",
          loginBackgroundUrl = loginBg,
          contactEmail = doc.getString("contactEmail") ?: defaults.contactEmail,
          contactPhone = doc.getString("contactPhone") ?: defaults.contactPhone,
          supportHours = doc.getString("supportHours") ?: defaults.supportHours,
          primaryColorHex = doc.getString("primaryColorHex") ?: defaults.primaryColorHex,
          secondaryColorHex = doc.getString("secondaryColorHex") ?: defaults.secondaryColorHex,
          backgroundColorHex = doc.getString("backgroundColorHex") ?: defaults.backgroundColorHex,
          cardColorHex = doc.getString("cardColorHex") ?: defaults.cardColorHex,
          headingText = doc.getString("headingText") ?: defaults.headingText,
          welcomeMessage = doc.getString("welcomeMessage") ?: defaults.welcomeMessage,
          loginButtonText = doc.getString("loginButtonText") ?: defaults.loginButtonText,
          showSignup = doc.getBoolean("showSignup") ?: true,
          published = doc.getBoolean("published") ?: true,
          brandingVersion = doc.getLong("brandingVersion")?.toInt() ?: defaults.brandingVersion,
          updatedAt = doc.getString("updatedAt") ?: defaults.updatedAt,
          updatedBy = doc.getString("updatedBy") ?: "admin"
        )
        normalizeBrandingForLatestTheme(raw)
      } catch (e: Exception) {
        val msg = e.message ?: ""
        if (msg.contains("offline", ignoreCase = true) || msg.contains("unavailable", ignoreCase = true)) {
          Log.i(TAG, "Device is offline or remote branding unavailable; using bundled default branding.")
        } else {
          Log.w(TAG, "Notice: Could not load branding from Firestore ($msg). Using bundled defaults.")
        }
        null
      }
    }
  }
  suspend fun saveHomeContentToFirestore(homeContent: HomeContentConfig): Boolean {
    if (!isWritePermittedForEnvironment()) return false
    return try {
      val firestore = db ?: return false
      val data = mapOf(
        "heroTitle" to homeContent.heroTitle,
        "heroSubtitle" to homeContent.heroSubtitle,
        "heroBannerUrl" to homeContent.heroBannerUrl,
        "ctaText" to homeContent.ctaText,
        "seasonalOfferTitle" to homeContent.seasonalOfferTitle,
        "seasonalOfferSubtitle" to homeContent.seasonalOfferSubtitle,
        "environment" to currentEnvironment().id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("settings")).document("home_content").set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Notice: Home content saved locally (Firestore offline: ${e.message})")
      false
    }
  }

  suspend fun fetchHomeContentFromFirestore(): HomeContentConfig? {
    if (currentEnvironment() == AppEnvironment.DEMO) return HomeContentConfig()
    return withContext(Dispatchers.IO) {
      try {
        val firestore = db ?: return@withContext null
        val doc = withTimeoutOrNull(2000L) {
          firestore.collection(resolveCollectionName("settings")).document("home_content").get().await()
        } ?: return@withContext null

        if (!doc.exists()) return@withContext null
        val defaults = HomeContentConfig()
        val remoteHeroUrl = doc.getString("heroBannerUrl")?.trim().orEmpty()
        HomeContentConfig(
          heroTitle = doc.getString("heroTitle")?.takeIf { it.isNotBlank() } ?: defaults.heroTitle,
          heroSubtitle = doc.getString("heroSubtitle")?.takeIf { it.isNotBlank() } ?: defaults.heroSubtitle,
          heroBannerUrl = remoteHeroUrl.ifBlank { defaults.heroBannerUrl },
          ctaText = doc.getString("ctaText")?.takeIf { it.isNotBlank() } ?: defaults.ctaText,
          seasonalOfferTitle = doc.getString("seasonalOfferTitle")?.takeIf { it.isNotBlank() } ?: defaults.seasonalOfferTitle,
          seasonalOfferSubtitle = doc.getString("seasonalOfferSubtitle")?.takeIf { it.isNotBlank() } ?: defaults.seasonalOfferSubtitle
        )
      } catch (e: Exception) {
        null
      }
    }
  }

  suspend fun saveUserBookmarksToFirestore(userId: String, destinationIds: Set<String>, placeIds: Set<String>): Boolean {
    if (!isWritePermittedForEnvironment()) return false
    return try {
      val firestore = db ?: return false
      val data = mapOf(
        "userId" to userId,
        "savedDestinationIds" to destinationIds.toList(),
        "savedPlaceIds" to placeIds.toList(),
        "environment" to currentEnvironment().id,
        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("users")).document(userId).collection("meta").document("bookmarks").set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Bookmarks save notice: ${e.message}")
      false
    }
  }

  suspend fun fetchUserBookmarksFromFirestore(userId: String): Pair<Set<String>, Set<String>>? {
    if (currentEnvironment() == AppEnvironment.DEMO) return null
    return withContext(Dispatchers.IO) {
      try {
        val firestore = db ?: return@withContext null
        val doc = withTimeoutOrNull(2000L) {
          firestore.collection(resolveCollectionName("users")).document(userId).collection("meta").document("bookmarks").get().await()
        } ?: return@withContext null
        if (!doc.exists()) return@withContext null
        val dests = (doc.get("savedDestinationIds") as? List<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()
        val places = (doc.get("savedPlaceIds") as? List<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()
        Pair(dests, places)
      } catch (e: Exception) {
        null
      }
    }
  }

  suspend fun saveSupportConversationToFirestore(conv: SupportConversation): Boolean {
    if (!isWritePermittedForEnvironment()) return false
    return try {
      val firestore = db ?: return false
      val messagesList = conv.messages.map { msg ->
        mapOf(
          "messageId" to msg.messageId,
          "senderName" to msg.senderName,
          "text" to msg.text,
          "timestamp" to msg.timestamp,
          "isAdmin" to msg.isAdmin,
          "isPrivateNote" to msg.isPrivateNote,
          "senderRole" to msg.senderRole
        )
      }
      val data = mapOf(
        "conversationId" to conv.conversationId,
        "bookingId" to conv.bookingId,
        "userId" to conv.userId,
        "packageId" to conv.packageId,
        "subject" to conv.subject,
        "status" to conv.status,
        "unreadCountCustomer" to conv.unreadCountCustomer,
        "unreadCountAdmin" to conv.unreadCountAdmin,
        "internalAdminNote" to conv.internalAdminNote,
        "messages" to messagesList,
        "environment" to currentEnvironment().id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("support_tickets")).document(conv.conversationId).set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Support chat save notice: ${e.message}")
      false
    }
  }

  suspend fun fetchSupportConversationsFromFirestore(): List<SupportConversation> {
    if (currentEnvironment() == AppEnvironment.DEMO) return emptyList()
    return withContext(Dispatchers.IO) {
      try {
        val firestore = db ?: return@withContext emptyList()
        val snapshot = withTimeoutOrNull(2500L) {
          firestore.collection(resolveCollectionName("support_tickets")).get().await()
        } ?: return@withContext emptyList()
        snapshot.documents.mapNotNull { doc ->
          val convId = doc.getString("conversationId") ?: doc.id
          val bookingId = doc.getString("bookingId") ?: ""
          val userId = doc.getString("userId") ?: ""
          val packageId = doc.getString("packageId") ?: ""
          val subject = doc.getString("subject") ?: "General Inquiry"
          val status = doc.getString("status") ?: "OPEN"
          val unreadCustomer = doc.getLong("unreadCountCustomer")?.toInt() ?: 0
          val unreadAdmin = doc.getLong("unreadCountAdmin")?.toInt() ?: 0
          val adminNote = doc.getString("internalAdminNote") ?: ""
          val rawMsgs = doc.get("messages") as? List<*> ?: emptyList<Any>()
          val messages = rawMsgs.filterIsInstance<Map<String, Any>>().map { m ->
            SupportMessage(
              messageId = m["messageId"] as? String ?: "m_${System.currentTimeMillis()}",
              senderName = m["senderName"] as? String ?: "User",
              text = m["text"] as? String ?: "",
              timestamp = m["timestamp"] as? String ?: "Just now",
              isAdmin = m["isAdmin"] as? Boolean ?: false,
              isPrivateNote = m["isPrivateNote"] as? Boolean ?: false,
              senderRole = m["senderRole"] as? String ?: (if (m["isAdmin"] == true) "ADMIN" else "CUSTOMER")
            )
          }.toMutableList()
          SupportConversation(
            conversationId = convId,
            userId = userId,
            packageId = packageId,
            bookingId = bookingId,
            subject = subject,
            status = status,
            unreadCountCustomer = unreadCustomer,
            unreadCountAdmin = unreadAdmin,
            internalAdminNote = adminNote,
            messages = messages
          )
        }
      } catch (e: Exception) {
        emptyList()
      }
    }
  }

  suspend fun saveUpiTransactionToFirestore(txn: DirectUpiTransaction): Boolean {
    if (!isWritePermittedForEnvironment()) return false
    return try {
      val firestore = db ?: return false
      val safeStatus = if (txn.status.equals("PAID", true) || txn.status.equals("VERIFIED", true)) {
        "AWAITING_VERIFICATION"
      } else txn.status
      val data = mapOf(
        "transactionId" to txn.transactionId,
        "bookingId" to txn.bookingId,
        "customerId" to txn.customerId,
        "customerName" to txn.customerName,
        "upiAccountId" to txn.upiAccountId,
        "upiIdUsed" to txn.upiIdUsed,
        "payeeName" to txn.payeeName,
        "amountInr" to txn.amountInr,
        "referenceNumber" to txn.referenceNumber,
        "userSubmittedUtr" to txn.userSubmittedUtr,
        "status" to safeStatus,
        "createdAt" to txn.createdAt,
        "verifiedAt" to txn.verifiedAt,
        "verifiedBy" to txn.verifiedBy,
        "rejectionReason" to txn.rejectionReason,
        "matchedBankTransactionId" to txn.matchedBankTransactionId,
        "adminNotes" to txn.adminNotes,
        "environment" to currentEnvironment().id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("upi_transactions")).document(txn.transactionId).set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "UPI transaction save notice: ${e.message}")
      false
    }
  }

  suspend fun fetchUpiTransactionsFromFirestore(): List<DirectUpiTransaction> {
    if (currentEnvironment() == AppEnvironment.DEMO) return emptyList()
    return withContext(Dispatchers.IO) {
      try {
        val firestore = db ?: return@withContext emptyList()
        val snapshot = withTimeoutOrNull(2500L) {
          firestore.collection(resolveCollectionName("upi_transactions")).get().await()
        } ?: return@withContext emptyList()
        snapshot.documents.mapNotNull { doc ->
          val txId = doc.getString("transactionId") ?: doc.id
          DirectUpiTransaction(
            transactionId = txId,
            bookingId = doc.getString("bookingId") ?: "",
            customerId = doc.getString("customerId") ?: "user_01",
            customerName = doc.getString("customerName") ?: "Traveler",
            upiAccountId = doc.getString("upiAccountId") ?: "upi_acc_01",
            upiIdUsed = doc.getString("upiIdUsed") ?: "",
            payeeName = doc.getString("payeeName") ?: "",
            amountInr = doc.getLong("amountInr")?.toInt() ?: 0,
            referenceNumber = doc.getString("referenceNumber") ?: "",
            userSubmittedUtr = doc.getString("userSubmittedUtr") ?: "",
            status = doc.getString("status") ?: "AWAITING_VERIFICATION",
            createdAt = doc.getString("createdAt") ?: "",
            verifiedAt = doc.getString("verifiedAt"),
            verifiedBy = doc.getString("verifiedBy"),
            rejectionReason = doc.getString("rejectionReason"),
            matchedBankTransactionId = doc.getString("matchedBankTransactionId"),
            adminNotes = doc.getString("adminNotes")
          )
        }
      } catch (e: Exception) {
        emptyList()
      }
    }
  }

  // =========================================================================
  // USER PROFILES
  // =========================================================================
  suspend fun saveUserProfileToFirestore(
    userId: String,
    displayName: String,
    username: String,
    bio: String,
    avatarUrl: String,
    email: String
  ): Boolean = withContext(Dispatchers.IO) {
    if (!isWritePermittedForEnvironment()) return@withContext false
    try {
      val firestore = db ?: return@withContext false
      val env = currentEnvironment()
      val docRef = firestore.collection(resolveCollectionName("users", env)).document(userId)
      val existing = try { docRef.get().await() } catch (_: Exception) { null }
      val role = existing?.getString("role") ?: "CUSTOMER"
      val isAdmin = existing?.getBoolean("isAdmin") ?: false
      val data = mutableMapOf<String, Any>(
        "userId" to userId,
        "displayName" to displayName,
        "username" to username,
        "bio" to bio,
        "avatarUrl" to avatarUrl,
        "email" to email,
        "role" to role,
        "isAdmin" to isAdmin,
        "environment" to env.id,
        "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      if (existing == null || !existing.exists()) {
        data["createdAt"] = com.google.firebase.firestore.FieldValue.serverTimestamp()
      }
      docRef.set(data, com.google.firebase.firestore.SetOptions.merge()).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Notice: User profile saved locally (Firestore: ${e.message})")
      false
    }
  }

  suspend fun fetchUserProfileFromFirestore(userId: String): RoamingRepository.UserProfileData? = withContext(Dispatchers.IO) {
    if (currentEnvironment() == AppEnvironment.DEMO) return@withContext null
    try {
      val firestore = db ?: return@withContext null
      val doc = withTimeoutOrNull(2500L) {
        firestore.collection(resolveCollectionName("users")).document(userId).get().await()
      } ?: return@withContext null
      if (!doc.exists()) return@withContext null
      RoamingRepository.UserProfileData(
        userId = userId,
        displayName = doc.getString("displayName") ?: "Traveler",
        username = doc.getString("username") ?: "@traveler",
        bio = doc.getString("bio") ?: "",
        photoUrl = doc.getString("avatarUrl") ?: "https://images.unsplash.com/photo-1535713875002-d1d0cf377fde?w=200",
        email = doc.getString("email") ?: ""
      )
    } catch (e: Exception) {
      null
    }
  }

  // =========================================================================
  // BOOKINGS (ZERO-TRUST: Client can never self-approve or mark PAID)
  // =========================================================================
  suspend fun submitBookingRequestToFirestore(booking: BookingRecord): Result<BookingRecord> = withContext(Dispatchers.IO) {
    if (booking.bookingId.equals("RIQ506713", ignoreCase = true) || booking.referenceNumber.equals("RIQ506713", ignoreCase = true)) {
      return@withContext Result.failure(IllegalStateException("Legacy booking RIQ506713 is read-only and preserved permanently."))
    }
    if (!isWritePermittedForEnvironment()) {
      return@withContext Result.failure(IllegalStateException("DEMO_MODE_ISOLATED: Simulated demo bookings never write to Firestore or production storage."))
    }
    try {
      val env = currentEnvironment()
      val firestore = db ?: return@withContext Result.failure(IllegalStateException("Firestore database connection unavailable."))
      val safeStatus = if (booking.status.uppercase() in listOf("PAID", "CONFIRMED", "COMPLETED")) {
        "AWAITING_UPI_VERIFICATION"
      } else {
        booking.status.ifBlank { "REQUESTED" }
      }
      val sanitized = booking.copy(
        status = safeStatus,
        paymentMode = if (booking.paymentMode.isBlank() || booking.paymentMode == "PAID") "DIRECT_UPI_PENDING" else booking.paymentMode
      )
      val data = mapOf(
        "bookingId" to sanitized.bookingId,
        "userId" to sanitized.userId,
        "operatorId" to sanitized.operatorId,
        "itemId" to sanitized.itemId,
        "itemTitle" to sanitized.itemTitle,
        "category" to sanitized.category,
        "amountPaidInr" to sanitized.amountPaidInr,
        "status" to sanitized.status,
        "date" to sanitized.date,
        "referenceNumber" to sanitized.referenceNumber,
        "guestName" to sanitized.guestName,
        "quantity" to sanitized.quantity,
        "paymentMode" to sanitized.paymentMode,
        "datesSubtitle" to sanitized.datesSubtitle,
        "adminNotes" to sanitized.adminNotes,
        "environment" to env.id,
        "isSimulated" to false,
        "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("bookings", env)).document(sanitized.bookingId).set(data).await()
      Result.success(sanitized)
    } catch (e: Exception) {
      Log.w(TAG, "Booking saved locally (Firestore offline: ${e.message})")
      Result.success(booking)
    }
  }

  // =========================================================================
  // COMMUNITY POSTS, LIKES & COMMENTS
  // =========================================================================
  suspend fun saveCommunityPostToFirestore(post: SocialPost): Boolean = withContext(Dispatchers.IO) {
    if (!isWritePermittedForEnvironment()) return@withContext false
    try {
      val firestore = db ?: return@withContext false
      val env = currentEnvironment()
      val data = mapOf(
        "id" to post.id,
        "authorId" to post.authorId.ifBlank { getCurrentUserId() ?: "anon_author" },
        "authorName" to post.authorName,
        "authorHandle" to post.authorHandle,
        "authorAvatar" to post.authorAvatar,
        "caption" to post.caption,
        "destinationTag" to post.destinationTag,
        "imageUrl" to post.imageUrl,
        "mediaUrls" to post.mediaUrls,
        "likesCount" to post.likesCount,
        "commentsCount" to post.commentsCount,
        "postType" to post.postType,
        "packageTagId" to post.packageTagId,
        "packageTagTitle" to post.packageTagTitle,
        "environment" to env.id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      firestore.collection(resolveCollectionName("community_posts", env)).document(post.id).set(data).await()
      true
    } catch (e: Exception) {
      Log.w(TAG, "Community post save notice: ${e.message}")
      false
    }
  }

  suspend fun fetchCommunityPostsFromFirestore(): List<SocialPost> = withContext(Dispatchers.IO) {
    if (currentEnvironment() == AppEnvironment.DEMO) return@withContext emptyList()
    try {
      val firestore = db ?: return@withContext emptyList()
      val snapshot = withTimeoutOrNull(3000L) {
        firestore.collection(resolveCollectionName("community_posts")).get().await()
      } ?: return@withContext emptyList()
      snapshot.documents.mapNotNull { doc ->
        val id = doc.getString("id") ?: doc.id
        SocialPost(
          id = id,
          authorName = doc.getString("authorName") ?: "Traveler",
          authorHandle = doc.getString("authorHandle") ?: "@traveler",
          authorAvatar = doc.getString("authorAvatar") ?: "",
          destinationTag = doc.getString("destinationTag") ?: "Incredible India",
          caption = doc.getString("caption") ?: "",
          imageUrl = doc.getString("imageUrl") ?: "",
          likesCount = doc.getLong("likesCount")?.toInt() ?: 0,
          commentsCount = doc.getLong("commentsCount")?.toInt() ?: 0,
          timestamp = "Recent",
          postType = doc.getString("postType") ?: "PHOTO",
          packageTagTitle = doc.getString("packageTagTitle") ?: "",
          authorId = doc.getString("authorId") ?: ""
        )
      }
    } catch (e: Exception) {
      emptyList()
    }
  }

  suspend fun togglePostLikeInFirestore(postId: String, userId: String, isLiked: Boolean): Boolean = withContext(Dispatchers.IO) {
    if (!isWritePermittedForEnvironment()) return@withContext false
    try {
      val firestore = db ?: return@withContext false
      val postRef = firestore.collection(resolveCollectionName("community_posts")).document(postId)
      val likeRef = postRef.collection("likes").document(userId)
      if (isLiked) {
        likeRef.set(mapOf("userId" to userId, "likedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp())).await()
        postRef.update("likesCount", com.google.firebase.firestore.FieldValue.increment(1)).await()
      } else {
        likeRef.delete().await()
        postRef.update("likesCount", com.google.firebase.firestore.FieldValue.increment(-1)).await()
      }
      true
    } catch (e: Exception) {
      false
    }
  }

  suspend fun addCommunityCommentInFirestore(postId: String, comment: PostCommentItem): Boolean = withContext(Dispatchers.IO) {
    if (!isWritePermittedForEnvironment()) return@withContext false
    try {
      val firestore = db ?: return@withContext false
      val postRef = firestore.collection(resolveCollectionName("community_posts")).document(postId)
      val commentData = mapOf(
        "id" to comment.id,
        "authorName" to comment.authorName,
        "authorAvatar" to comment.authorAvatar,
        "commentText" to comment.commentText,
        "isVerifiedTraveller" to comment.isVerifiedTraveller,
        "environment" to currentEnvironment().id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      postRef.collection("comments").document(comment.id).set(commentData).await()
      postRef.update("commentsCount", com.google.firebase.firestore.FieldValue.increment(1)).await()
      true
    } catch (e: Exception) {
      false
    }
  }

  suspend fun fetchCommunityCommentsFromFirestore(postId: String): List<PostCommentItem> = withContext(Dispatchers.IO) {
    if (currentEnvironment() == AppEnvironment.DEMO) return@withContext emptyList()
    try {
      val firestore = db ?: return@withContext emptyList()
      val snapshot = withTimeoutOrNull(2500L) {
        firestore.collection(resolveCollectionName("community_posts")).document(postId).collection("comments").get().await()
      } ?: return@withContext emptyList()
      snapshot.documents.mapNotNull { doc ->
        PostCommentItem(
          id = doc.getString("id") ?: doc.id,
          authorName = doc.getString("authorName") ?: "Traveler",
          authorAvatar = doc.getString("authorAvatar") ?: "",
          commentText = doc.getString("commentText") ?: "",
          timestamp = "Recent",
          isVerifiedTraveller = doc.getBoolean("isVerifiedTraveller") ?: false
        )
      }
    } catch (e: Exception) {
      emptyList()
    }
  }

  // =========================================================================
  // DIRECT CHAT & GROUP TRIPS
  // =========================================================================
  suspend fun sendChatMessageToFirestore(conversationId: String, msg: DirectChatMessage): Boolean = withContext(Dispatchers.IO) {
    if (!isWritePermittedForEnvironment()) return@withContext false
    try {
      val firestore = db ?: return@withContext false
      val env = currentEnvironment()
      val convRef = firestore.collection(resolveCollectionName("conversations", env)).document(conversationId)
      val msgData = mapOf(
        "id" to msg.id,
        "senderId" to msg.senderId,
        "senderName" to msg.senderName,
        "receiverId" to msg.receiverId,
        "messageText" to msg.messageText,
        "mediaUrl" to msg.mediaUrl,
        "environment" to env.id,
        "timestamp" to com.google.firebase.firestore.FieldValue.serverTimestamp()
      )
      convRef.collection("messages").document(msg.id).set(msgData).await()
      convRef.set(
        mapOf(
          "id" to conversationId,
          "participantIds" to listOf(msg.senderId, msg.receiverId),
          "lastMessage" to msg.messageText,
          "lastMessageTimestamp" to System.currentTimeMillis(),
          "environment" to env.id
        ),
        com.google.firebase.firestore.SetOptions.merge()
      ).await()
      true
    } catch (e: Exception) {
      false
    }
  }

  suspend fun fetchChatMessagesFromFirestore(conversationId: String): List<DirectChatMessage> = withContext(Dispatchers.IO) {
    if (currentEnvironment() == AppEnvironment.DEMO) return@withContext emptyList()
    try {
      val firestore = db ?: return@withContext emptyList()
      val snapshot = withTimeoutOrNull(2500L) {
        firestore.collection(resolveCollectionName("conversations")).document(conversationId).collection("messages").get().await()
      } ?: return@withContext emptyList()
      val myUid = getCurrentUserId() ?: ""
      snapshot.documents.mapNotNull { doc ->
        val senderId = doc.getString("senderId") ?: ""
        DirectChatMessage(
          id = doc.getString("id") ?: doc.id,
          senderId = senderId,
          senderName = doc.getString("senderName") ?: "Traveler",
          receiverId = doc.getString("receiverId") ?: "",
          messageText = doc.getString("messageText") ?: "",
          mediaUrl = doc.getString("mediaUrl") ?: "",
          timestamp = "Recent",
          isOutgoing = senderId == myUid
        )
      }
    } catch (e: Exception) {
      emptyList()
    }
  }

  /**
   * Automated audit logging service that records administrative actions performed
   * in the admin overview screen and stores these records in Firestore for audit trails.
   */
  suspend fun logAdminAction(actionType: String, actionDetails: String): Boolean = withContext(Dispatchers.IO) {
    try {
      val firestore = db ?: return@withContext false
      val adminEmail = RoamingRepository.currentSessionUser?.email?.takeIf { it.isNotBlank() } ?: "admin@roamingiq.in"
      val adminRole = RoamingRepository.currentSessionRole.ifBlank { "ADMIN" }
      val logRecord = hashMapOf(
        "logId" to java.util.UUID.randomUUID().toString(),
        "adminEmail" to adminEmail,
        "adminRole" to adminRole,
        "actionType" to actionType,
        "actionDetails" to actionDetails,
        "timestamp" to System.currentTimeMillis()
      )
      firestore.collection(resolveCollectionName("admin_audit_logs")).document().set(logRecord).await()
      Log.i(TAG, "Admin audit log recorded: $actionType - $actionDetails")
      true
    } catch (e: Exception) {
      Log.w(TAG, "Failed to record admin audit log in Firestore: ${e.message}")
      false
    }
  }

  suspend fun savePackageReviewToFirestore(review: PackageReview): Boolean = withContext(Dispatchers.IO) {
    try {
      val firestore = db ?: return@withContext false
      val revId = review.reviewId.ifBlank { java.util.UUID.randomUUID().toString() }
      val docMap = hashMapOf(
        "reviewId" to revId,
        "packageId" to review.packageId,
        "userId" to review.userId,
        "userName" to review.userName,
        "rating" to review.rating,
        "comment" to review.comment,
        "timestamp" to review.timestamp
      )
      firestore.collection(resolveCollectionName("package_reviews")).document(revId).set(docMap).await()
      Log.i(TAG, "Saved package review ${review.packageId} by ${review.userName}")
      true
    } catch (e: Exception) {
      Log.w(TAG, "Failed to save package review to Firestore: ${e.message}")
      false
    }
  }

  suspend fun fetchPackageReviewsFromFirestore(packageId: String): List<PackageReview> = withContext(Dispatchers.IO) {
    try {
      val firestore = db ?: return@withContext emptyList()
      val snapshot = withTimeoutOrNull(3000L) {
        firestore.collection(resolveCollectionName("package_reviews"))
          .whereEqualTo("packageId", packageId)
          .get()
          .await()
      } ?: return@withContext emptyList()
      snapshot.documents.mapNotNull { doc ->
        PackageReview(
          reviewId = doc.getString("reviewId") ?: doc.id,
          packageId = doc.getString("packageId") ?: packageId,
          userId = doc.getString("userId") ?: "",
          userName = doc.getString("userName") ?: "Traveler",
          rating = doc.getDouble("rating")?.toFloat() ?: 5.0f,
          comment = doc.getString("comment") ?: "",
          timestamp = doc.getLong("timestamp") ?: System.currentTimeMillis()
        )
      }.sortedByDescending { it.timestamp }
    } catch (e: Exception) {
      Log.w(TAG, "Failed to fetch package reviews from Firestore: ${e.message}")
      emptyList()
    }
  }
}