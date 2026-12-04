package com.example.data.media

/**
 * Category of media uploaded within the RoamingIQ ecosystem.
 * Each category defines security boundaries, target destination folders, and size constraints.
 */
enum class MediaCategory(
    val folder: String,
    val maxFileSizeBytes: Long,
    val targetMaxWidth: Int,
    val targetMaxHeight: Int,
    val requiresAdminRole: Boolean = false,
    val requiresOperatorRole: Boolean = false
) {
    USER_AVATAR(
        folder = "roamingiq/avatars",
        maxFileSizeBytes = 500 * 1024L, // 500 KB limit
        targetMaxWidth = 400,
        targetMaxHeight = 400
    ),
    CMS_BRANDING(
        folder = "roamingiq/cms",
        maxFileSizeBytes = 2 * 1024 * 1024L, // 2 MB limit
        targetMaxWidth = 1280,
        targetMaxHeight = 720,
        requiresAdminRole = true
    ),
    OPERATOR_PROPERTY(
        folder = "roamingiq/properties",
        maxFileSizeBytes = 2500 * 1024L, // 2.5 MB limit
        targetMaxWidth = 1280,
        targetMaxHeight = 850,
        requiresOperatorRole = true
    ),
    DESTINATION_GALLERY(
        folder = "roamingiq/destinations",
        maxFileSizeBytes = 2500 * 1024L, // 2.5 MB limit
        targetMaxWidth = 1280,
        targetMaxHeight = 850,
        requiresAdminRole = true
    ),
    COMMUNITY_POST(
        folder = "roamingiq/community",
        maxFileSizeBytes = 2 * 1024 * 1024L, // 2 MB limit
        targetMaxWidth = 1080,
        targetMaxHeight = 1080
    ),
    SUPPORT_ATTACHMENT(
        folder = "roamingiq/support",
        maxFileSizeBytes = 1500 * 1024L, // 1.5 MB limit
        targetMaxWidth = 1080,
        targetMaxHeight = 1920
    )
}

/**
 * Request payload for a media upload.
 */
data class MediaUploadRequest(
    val fileBytes: ByteArray,
    val originalFileName: String,
    val mimeType: String = "image/webp",
    val category: MediaCategory,
    val uploaderUserId: String,
    val uploaderRole: String = "CUSTOMER", // CUSTOMER, OPERATOR, ADMIN
    val entityId: String? = null, // e.g. propertyId, destinationId, postNumber
    val customMetadata: Map<String, String> = emptyMap()
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false
        other as MediaUploadRequest
        return fileBytes.contentEquals(other.fileBytes) &&
                originalFileName == other.originalFileName &&
                category == other.category &&
                uploaderUserId == other.uploaderUserId &&
                uploaderRole == other.uploaderRole
    }

    override fun hashCode(): Int {
        var result = fileBytes.contentHashCode()
        result = 31 * result + originalFileName.hashCode()
        result = 31 * result + category.hashCode()
        result = 31 * result + uploaderUserId.hashCode()
        result = 31 * result + uploaderRole.hashCode()
        return result
    }
}

/**
 * Result returned after successful media upload.
 */
data class MediaUploadResult(
    val publicId: String,
    val secureUrl: String,
    val format: String,
    val bytes: Long,
    val width: Int,
    val height: Int,
    val category: MediaCategory,
    val sha256Hash: String,
    val uploadedAtTimestamp: Long = System.currentTimeMillis()
)

/**
 * Exception hierarchy for media storage operations.
 * Extends java.io.IOException for backward-compatible catching.
 */
sealed class MediaStorageException(message: String, cause: Throwable? = null) : java.io.IOException(message, cause) {
    class QuotaExceeded(message: String, val details: String? = null) : MediaStorageException(message)
    class ConfigurationError(message: String, val details: String? = null) : MediaStorageException(message)
    class NetworkInterruption(message: String, cause: Throwable? = null) : MediaStorageException(message, cause)
    class PayloadTooLarge(message: String, val details: String? = null) : MediaStorageException(message)
    class ServerError(message: String, val details: String? = null) : MediaStorageException(message)
}
