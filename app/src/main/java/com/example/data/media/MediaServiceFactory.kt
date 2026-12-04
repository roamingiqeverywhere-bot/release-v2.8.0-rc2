package com.example.data.media

/**
 * Factory providing decoupled access to the active MediaStorageService implementation.
 * Enables zero-code provider switching (e.g. between Cloudinary, Firebase Storage, and Test mocks).
 */
object MediaServiceFactory {

    @Volatile
    private var instance: MediaStorageService? = null

    /**
     * Retrieves the active MediaStorageService singleton.
     */
    fun getMediaService(): MediaStorageService {
        return instance ?: synchronized(this) {
            instance ?: CloudinaryMediaService().also { instance = it }
        }
    }

    /**
     * Injects a test or alternative storage service implementation.
     */
    fun setMediaServiceForTesting(customService: MediaStorageService?) {
        synchronized(this) {
            instance = customService
        }
    }

    /**
     * Resets the factory to the default implementation.
     */
    fun reset() {
        synchronized(this) {
            instance = null
        }
    }
}
