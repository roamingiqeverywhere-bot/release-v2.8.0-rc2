package com.example.data.media

/**
 * Provider-independent interface for media storage across RoamingIQ.
 * Implementations (e.g. Cloudinary, Firebase Storage, S3/R2) conform to this contract,
 * ensuring storage providers can be swapped or upgraded without modifying app features.
 */
interface MediaStorageService {

    /**
     * Upload an image to the cloud storage provider with progress tracking.
     */
    suspend fun uploadImage(
        request: MediaUploadRequest,
        onProgress: ((Float) -> Unit)? = null
    ): Result<MediaUploadResult>

    /**
     * Upload a video to the cloud storage provider.
     * Note: Subject to strict free-tier verification rules.
     */
    suspend fun uploadVideo(
        fileBytes: ByteArray,
        fileName: String,
        uploaderUserId: String,
        uploaderRole: String,
        onProgress: ((Float) -> Unit)? = null
    ): Result<MediaUploadResult>

    /**
     * Checks if the media storage provider is currently available and configured.
     */
    suspend fun isAvailable(): Boolean

    /**
     * Transforms an original image URL to request dynamic optimization
     * (e.g. auto format, auto quality, max width/height resizing).
     * If the URL is external or not supported by the CDN, the original URL is preserved.
     */
    fun getTransformedUrl(
        originalUrl: String,
        width: Int? = null,
        height: Int? = null,
        quality: String = "auto"
    ): String
}
