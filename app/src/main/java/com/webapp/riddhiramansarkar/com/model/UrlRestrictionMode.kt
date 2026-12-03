package com.webapp.riddhiramansarkar.com.model

enum class UrlRestrictionMode(
    val storageValue: String,
    val label: String,
    val subtitle: String
) {
    OFF(
        storageValue = "off",
        label = "Off",
        subtitle = "Allow adding any website URL"
    ),
    LOCKED_SITES(
        storageValue = "locked_sites",
        label = "Restrict to Locked Sites",
        subtitle = "Block adding another URL of a locked site"
    ),
    HIDDEN_SITES(
        storageValue = "hidden_sites",
        label = "Restrict to Hidden Sites",
        subtitle = "Block adding another URL of a hidden site"
    ),
    ALL_SITES(
        storageValue = "all_sites",
        label = "Restrict to All Sites",
        subtitle = "Block adding another URL of any saved site"
    );

    companion object {
        val DEFAULT: UrlRestrictionMode = OFF

        fun fromStorage(raw: String?): UrlRestrictionMode {
            return entries.firstOrNull { it.storageValue == raw } ?: DEFAULT
        }
    }
}
