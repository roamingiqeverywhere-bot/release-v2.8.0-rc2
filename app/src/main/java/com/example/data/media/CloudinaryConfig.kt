package com.example.data.media

/**
 * Configuration and security policy definitions for Cloudinary Free Tier integration.
 * CRITICAL SECURITY GUARANTEE: Never includes master API secrets or private keys in the mobile APK.
 * All uploads utilize restricted unsigned upload presets scoped to specific folders and size limits.
 */
object CloudinaryConfig {

    /**
     * The Cloudinary cloud name for the RoamingIQ project.
     * Injected securely from build configuration / environment. Can be overridden at runtime or during testing.
     */
    var cloudName: String = try {
        com.example.BuildConfig.CLOUDINARY_CLOUD_NAME
    } catch (_: Throwable) {
        "faiap5dl"
    }

    /**
     * Base REST API upload endpoint URL.
     */
    fun getUploadUrl(customCloudName: String = cloudName): String {
        return "https://api.cloudinary.com/v1_1/$customCloudName/image/upload"
    }

    /**
     * Optional preset override if configured in build configuration / environment.
     * Allows using a single preset like "roamingiq_unsigned" if desired.
     */
    var defaultPresetOverride: String? = try {
        val preset = com.example.BuildConfig.CLOUDINARY_UPLOAD_PRESET
        if (preset.isNotBlank()) preset else null
    } catch (_: Throwable) {
        null
    }

    /**
     * Mapping of MediaCategory to strictly configured unsigned upload presets.
     * In Cloudinary, each preset enforces:
     * - Mode: Unsigned (no secret required)
     * - Folder restriction (e.g. roamingiq/cms, roamingiq/properties)
     * - Allowed formats: jpg, png, webp
     * - Maximum file size
     * - Auto-format (f_auto) and auto-quality (q_auto) incoming delivery
     */
    fun getUploadPreset(category: MediaCategory): String {
        return defaultPresetOverride ?: when (category) {
            MediaCategory.USER_AVATAR -> "roamingiq_avatars"
            MediaCategory.CMS_BRANDING -> "roamingiq_cms"
            MediaCategory.OPERATOR_PROPERTY -> "roamingiq_properties"
            MediaCategory.DESTINATION_GALLERY -> "roamingiq_destinations"
            MediaCategory.COMMUNITY_POST -> "roamingiq_community"
            MediaCategory.SUPPORT_ATTACHMENT -> "roamingiq_support"
        }
    }

    /**
     * Base REST API video upload endpoint URL.
     */
    fun getVideoUploadUrl(customCloudName: String = cloudName): String {
        return "https://api.cloudinary.com/v1_1/$customCloudName/video/upload"
    }

    /**
     * Allowed mime types for image uploads.
     */
    val ALLOWED_IMAGE_MIME_TYPES = setOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    )

    /**
     * Allowed file extensions for image uploads.
     */
    val ALLOWED_IMAGE_EXTENSIONS = setOf(
        "jpg",
        "jpeg",
        "png",
        "webp"
    )

    /**
     * Allowed file extensions for video uploads.
     */
    val ALLOWED_VIDEO_EXTENSIONS = setOf(
        "mp4",
        "mov",
        "webm",
        "3gp"
    )

    /**
     * Validates whether a file extension is permitted.
     */
    fun isExtensionAllowed(extension: String): Boolean {
        val clean = extension.lowercase().trim().removePrefix(".")
        return ALLOWED_IMAGE_EXTENSIONS.contains(clean) || ALLOWED_VIDEO_EXTENSIONS.contains(clean)
    }
}
