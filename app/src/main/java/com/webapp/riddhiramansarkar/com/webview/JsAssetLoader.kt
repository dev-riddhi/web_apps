package com.webapp.riddhiramansarkar.com.webview

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Loads and caches bundled JavaScript assets from `app/src/main/assets/`.
 */
object JsAssetLoader {
    private val cache = ConcurrentHashMap<String, String>()

    fun load(context: Context, assetPath: String): String {
        return cache.getOrPut(assetPath) {
            context.applicationContext.assets.open(assetPath).bufferedReader().use { it.readText() }
        }
    }

    fun loadWithArgs(
        context: Context,
        assetPath: String,
        replacements: Map<String, String>
    ): String {
        var script = load(context, assetPath)
        for ((placeholder, value) in replacements) {
            script = script.replace(placeholder, value)
        }
        return script
    }
}
