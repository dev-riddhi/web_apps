package com.webapp.riddhiramansarkar.com

import androidx.annotation.Keep

/**
 * JNI bridge to the `rust-adblock-jni` native network ad-blocking engine.
 */
@Keep
object AdBlockEngine {
    @Volatile
    private var isNativeLoaded = false

    init {
        isNativeLoaded = try {
            System.loadLibrary("rust_adblock_jni")
            true
        } catch (_: Throwable) {
            false
        }
    }

    @Volatile
    private var enginePtr: Long = 0L

    private val initLock = Any()

    /**
     * Lazily initializes the native `adblock::Engine` once and returns its raw pointer.
     */
    fun ensureInitialized(): Long {
        if (!isNativeLoaded) return 0L
        val existing = enginePtr
        if (existing != 0L) return existing
        synchronized(initLock) {
            val current = enginePtr
            if (current != 0L) return current
            val created = try {
                nativeInitEngine()
            } catch (_: Throwable) {
                0L
            }
            enginePtr = created
            return created
        }
    }

    /**
     * Checks whether [url] should be blocked for [sourceUrl] and [requestType].
     */
    fun shouldBlock(url: String, sourceUrl: String, requestType: String): Boolean {
        if (!isNativeLoaded) return false
        val ptr = ensureInitialized()
        if (ptr == 0L) return false
        return try {
            nativeShouldBlock(ptr, url, sourceUrl, requestType)
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Returns CSS rules hiding ad elements matched by cosmetic filters for [url].
     */
    fun getCosmeticCss(url: String): String {
        if (!isNativeLoaded) return ""
        val ptr = ensureInitialized()
        if (ptr == 0L) return ""
        return try {
            nativeGetCosmeticCss(ptr, url)
        } catch (_: Throwable) {
            ""
        }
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
