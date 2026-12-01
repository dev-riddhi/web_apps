package com.webapp.riddhiramansarkar.com

/**
 * JNI bridge to the `rust-adblock-jni` native network ad-blocking engine.
 */
object AdBlockEngine {
    init {
        System.loadLibrary("rust_adblock_jni")
    }

    @Volatile
    private var enginePtr: Long = 0L

    private val initLock = Any()

    /**
     * Lazily initializes the native `adblock::Engine` once and returns its raw pointer.
     */
    fun ensureInitialized(): Long {
        val existing = enginePtr
        if (existing != 0L) return existing
        synchronized(initLock) {
            val current = enginePtr
            if (current != 0L) return current
            val created = nativeInitEngine()
            enginePtr = created
            return created
        }
    }

    /**
     * Checks whether [url] should be blocked for [sourceUrl] and [requestType].
     */
    fun shouldBlock(url: String, sourceUrl: String, requestType: String): Boolean {
        val ptr = ensureInitialized()
        if (ptr == 0L) return false
        return nativeShouldBlock(ptr, url, sourceUrl, requestType)
    }

    /**
     * Returns CSS rules hiding ad elements matched by cosmetic filters for [url].
     */
    fun getCosmeticCss(url: String): String {
        val ptr = ensureInitialized()
        if (ptr == 0L) return ""
        return nativeGetCosmeticCss(ptr, url)
    }

    private external fun nativeInitEngine(): Long

    private external fun nativeShouldBlock(
        enginePtr: Long,
        url: String,
        sourceUrl: String,
        requestType: String
    ): Boolean

    private external fun nativeGetCosmeticCss(enginePtr: Long, url: String): String

    private external fun nativeDestroyEngine(enginePtr: Long)
}
