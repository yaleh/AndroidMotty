package com.example.androidmotty.data.api

data class FlashConfigDto(
    val flashSize: String? = null,
    val flashMode: String? = null,
    val flashFreq: String? = null
)

data class FlashExecutionConfig(
    val flashSize: String? = null,
    val flashMode: String? = null,
    val flashFreq: String? = null
)

internal fun inferFlashFamily(chip: String): String? {
    return when (chip.lowercase()) {
        "bl616", "bl618" -> "bouffalo"
        "esp32", "esp8266", "esp32s3" -> "espressif"
        else -> null
    }
}

internal fun isSupportedFlashTarget(
    family: String?,
    chip: String
): Boolean {
    val normalizedFamily = family ?: inferFlashFamily(chip) ?: return false
    return when (normalizedFamily) {
        "bouffalo" -> chip == "bl616" || chip == "bl618"
        "espressif" -> chip == "esp32" || chip == "esp8266" || chip == "esp32s3"
        else -> false
    }
}
