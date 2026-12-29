package dev.arcpane.files.data

import kotlinx.serialization.Serializable

@Serializable
enum class DefaultOpenTargetType {
    BUILT_IN_MEDIA,
    BUILT_IN_TEXT,
    BUILT_IN_HEX,
    EXTERNAL_APP,
    EXTERNAL_CATEGORY
}

@Serializable
data class DefaultOpenRule(
    val extension: String,
    val targetType: DefaultOpenTargetType,
    val packageName: String? = null,
    val activityName: String? = null,
    val appLabel: String? = null,
    val mimeCategory: ExternalMimeCategory = ExternalMimeCategory.AUTO
)

/**
 * Pure Kotlin helpers for normalizing, looking up, saving, and clearing default file open rules.
 */
object DefaultOpenRulesLogic {
    fun normalizeExtension(raw: String): String =
        raw.trim().trimStart('.').lowercase()

    fun findRule(
        rules: Map<String, DefaultOpenRule>,
        extension: String
    ): DefaultOpenRule? {
        val key = normalizeExtension(extension)
        if (key.isEmpty()) return null
        return rules[key]
    }

    fun withRule(
        rules: Map<String, DefaultOpenRule>,
        rule: DefaultOpenRule
    ): Map<String, DefaultOpenRule> {
        val key = normalizeExtension(rule.extension)
        if (key.isEmpty()) return rules
        return rules + (key to rule.copy(extension = key))
    }

    fun withoutExtension(
        rules: Map<String, DefaultOpenRule>,
        extension: String
    ): Map<String, DefaultOpenRule> {
        val key = normalizeExtension(extension)
        if (key.isEmpty() || key !in rules) return rules
        return rules - key
    }
}
