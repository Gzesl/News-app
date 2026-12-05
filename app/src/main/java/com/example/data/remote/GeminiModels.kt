package com.example.data.remote

/** Gemini model catalog used by every AI feature (assistant, daily briefing, summaries). */
object GeminiModels {
    const val API_BASE = "https://generativelanguage.googleapis.com/v1beta"

    /** Value stored in settings meaning "use the default model + automatic fallback". */
    const val AUTO = "auto"

    const val FLASH_LITE_3_5 = "gemini-3.5-flash-lite"
    const val FLASH_3_8 = "gemini-3.8-flash"
    const val FLASH_3_5 = "gemini-3.5-flash"

    const val DEFAULT_MODEL = FLASH_LITE_3_5

    /** Tried in this order when a model is retired (404) or temporarily unavailable. */
    val FALLBACK_CHAIN = listOf(FLASH_LITE_3_5, FLASH_3_8, FLASH_3_5)

    /**
     * Retired generations: never requested, never picked by model discovery, and any saved
     * preference for them is migrated to [AUTO]. Matched by prefix ("gemini-2.5-flash…").
     */
    private val RETIRED_PREFIXES = listOf("gemini-1.", "gemini-2.0", "gemini-2.5")

    fun isRetired(model: String): Boolean = RETIRED_PREFIXES.any { normalize(model).startsWith(it) }

    /** Options offered in Settings (AUTO first). */
    val SELECTABLE = listOf(AUTO) + FALLBACK_CHAIN

    fun label(model: String): String = when (model) {
        AUTO -> "تلقائي (موصى به)"
        FLASH_LITE_3_5 -> "Gemini 3.5 Flash-Lite"
        FLASH_3_8 -> "Gemini 3.8 Flash"
        FLASH_3_5 -> "Gemini 3.5 Flash"
        else -> model
    }

    /** Model IDs are sent without the "models/" prefix the API sometimes returns. */
    fun normalize(model: String): String = model.trim().removePrefix("models/")
}

/** User's model choice; [autoFallback] is on by default. */
data class GeminiModelSettings(
    val preferredModel: String = GeminiModels.AUTO,
    val autoFallback: Boolean = true
) {
    /** Ordered list of models to try for one request. */
    fun candidateModels(lastWorking: String?): List<String> {
        val first = if (preferredModel == GeminiModels.AUTO) {
            lastWorking ?: GeminiModels.DEFAULT_MODEL
        } else {
            GeminiModels.normalize(preferredModel).takeUnless { GeminiModels.isRetired(it) }
                ?: GeminiModels.DEFAULT_MODEL
        }
        if (!autoFallback) return listOf(first)
        return (listOf(first) + GeminiModels.FALLBACK_CHAIN).distinct()
    }
}
