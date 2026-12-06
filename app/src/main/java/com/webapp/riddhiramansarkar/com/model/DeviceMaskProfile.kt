package com.webapp.riddhiramansarkar.com.model

/**
 * Built-in operating system and form-factor profiles available for per-site device masking.
 */
enum class DeviceMaskProfile(
    val storageValue: String,
    val label: String,
    val subtitle: String,
    val isMobileLayout: Boolean,
    val recommendedCpuArch: DeviceCpuArch
) {
    LINUX_MOBILE(
        storageValue = "linux_mobile",
        label = "Linux Mobile (Ubuntu Touch)",
        subtitle = "Ubuntu Touch • Mobile layout",
        isMobileLayout = true,
        recommendedCpuArch = DeviceCpuArch.ARMV7
    ),
    ANDROID_PHONE(
        storageValue = "android_phone",
        label = "Android Phone",
        subtitle = "Android 15 (Pixel 8) • Mobile layout",
        isMobileLayout = true,
        recommendedCpuArch = DeviceCpuArch.ARM64
    ),
    IPHONE(
        storageValue = "iphone",
        label = "iPhone (iOS)",
        subtitle = "iOS 18 • Mobile layout",
        isMobileLayout = true,
        recommendedCpuArch = DeviceCpuArch.ARM64
    ),
    WINDOWS_MOBILE_PREVIEW(
        storageValue = "windows_mobile",
        label = "Windows (Mobile View)",
        subtitle = "Windows NT 10 • Mobile layout",
        isMobileLayout = true,
        recommendedCpuArch = DeviceCpuArch.ARM64
    ),
    ANDROID_TABLET(
        storageValue = "android_tablet",
        label = "Android Tablet",
        subtitle = "Android 15 (Pixel Tablet) • Tablet layout",
        isMobileLayout = false,
        recommendedCpuArch = DeviceCpuArch.ARM64
    ),
    WINDOWS_DESKTOP(
        storageValue = "windows_desktop",
        label = "Windows PC (Desktop)",
        subtitle = "Windows NT 10 • Desktop layout",
        isMobileLayout = false,
        recommendedCpuArch = DeviceCpuArch.X86_64
    ),
    LINUX_DESKTOP(
        storageValue = "linux_desktop",
        label = "Linux PC (Ubuntu)",
        subtitle = "Ubuntu Desktop • Desktop layout",
        isMobileLayout = false,
        recommendedCpuArch = DeviceCpuArch.X86_64
    ),
    MACOS_DESKTOP(
        storageValue = "macos_desktop",
        label = "macOS (Mac)",
        subtitle = "macOS 14 • Desktop layout",
        isMobileLayout = false,
        recommendedCpuArch = DeviceCpuArch.ARM64
    );

    companion object {
        val DEFAULT: DeviceMaskProfile = LINUX_MOBILE

        fun fromStorage(raw: String?): DeviceMaskProfile {
            return entries.firstOrNull { it.storageValue == raw } ?: DEFAULT
        }
    }
}

/**
 * Supported CPU architectures exposed in User-Agent strings, `navigator.platform`/`oscpu`,
 * and User-Agent Client Hints (`Sec-CH-UA-Arch` / `Sec-CH-UA-Bitness`).
 */
enum class DeviceCpuArch(
    val storageValue: String,
    val label: String,
    val chArchitecture: String,
    val bitness: Int
) {
    ARM32(
        storageValue = "arm32",
        label = "ARM32 (32-bit)",
        chArchitecture = "arm",
        bitness = 32
    ),
    ARMV7(
        storageValue = "armv7",
        label = "ARMv7 (32-bit)",
        chArchitecture = "arm",
        bitness = 32
    ),
    ARMV8(
        storageValue = "armv8",
        label = "ARMv8 (64-bit)",
        chArchitecture = "arm",
        bitness = 64
    ),
    ARM64(
        storageValue = "arm64",
        label = "ARM64 (64-bit)",
        chArchitecture = "arm",
        bitness = 64
    ),
    X86_64(
        storageValue = "x86_64",
        label = "x86_64 (64-bit)",
        chArchitecture = "x86",
        bitness = 64
    ),
    X86(
        storageValue = "x86",
        label = "x86 (32-bit)",
        chArchitecture = "x86",
        bitness = 32
    );

    companion object {
        val DEFAULT: DeviceCpuArch = ARMV7

        fun fromStorage(raw: String?): DeviceCpuArch {
            return entries.firstOrNull { it.storageValue == raw } ?: DEFAULT
        }
    }
}
