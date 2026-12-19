package com.bard0228.dailyledger

import kotlin.math.abs

object ThinkingConfig {
    const val TIER_OFF = "off"
    const val DEFAULT_TIER = "low"

    val THINKING_TIERS: List<String> = listOf(
        "minimal",
        "low",
        "medium",
        "high",
        "xhigh"
    )

    // Ordered model prefix -> supported tiers (matched longest-prefix first)
    val MODEL_SUPPORTED_TIERS: Map<String, List<String>> = linkedMapOf(
        "gemini-helium" to listOf("minimal", "low", "medium", "high", "xhigh"),
        "gemini-3.8-flash" to listOf("low", "medium", "high"),
        "gemini-4-hydrogen" to listOf("low", "medium", "high")
    )

    data class ClampResult(
        val normalizedModel: String,
        val matchedPrefix: String?,
        val desiredTier: String,
        val effectiveTier: String,
        val isKnownModel: Boolean,
        val adjusted: Boolean,
        val message: String?
    )

    fun normalizeModel(rawModel: String?): String {
        return rawModel?.trim()?.lowercase() ?: ""
    }

    fun normalizeTier(rawTier: String?): String {
        val v = rawTier?.trim()?.lowercase() ?: ""
        return if (v.isEmpty()) DEFAULT_TIER else v
    }

    fun findSupportedTiers(model: String?): Pair<String, List<String>>? {
        val normalized = normalizeModel(model)
        if (normalized.isEmpty()) return null
        return MODEL_SUPPORTED_TIERS.entries
            .sortedByDescending { it.key.length }
            .firstOrNull { normalized.startsWith(it.key) }
            ?.let { it.key to it.value }
    }

    /**
     * Resolve effective thinking tier for a given model while preserving caller's desiredTier.
     * - Unknown model: keep desiredTier as-is and show a server-validation notice.
     * - Known model + unsupported known tier: clamp to nearest index in THINKING_TIERS;
     *   ties prefer lower tier (downgrade) for conservative cost control.
     */
    fun clampThinkingTier(model: String?, desiredTier: String?): ClampResult {
        val normalizedModel = normalizeModel(model)
        val normalizedDesired = normalizeTier(desiredTier)

        val match = findSupportedTiers(normalizedModel)
        if (match == null) {
            return ClampResult(
                normalizedModel = normalizedModel,
                matchedPrefix = null,
                desiredTier = normalizedDesired,
                effectiveTier = normalizedDesired,
                isKnownModel = false,
                adjusted = false,
                message = "未收錄此模型檔位表，將以伺服器驗證為準"
            )
        }

        val (prefix, supported) = match
        if (normalizedDesired == TIER_OFF) {
            return ClampResult(
                normalizedModel = normalizedModel,
                matchedPrefix = prefix,
                desiredTier = normalizedDesired,
                effectiveTier = TIER_OFF,
                isKnownModel = true,
                adjusted = false,
                message = null
            )
        }

        if (normalizedDesired in supported) {
            return ClampResult(
                normalizedModel = normalizedModel,
                matchedPrefix = prefix,
                desiredTier = normalizedDesired,
                effectiveTier = normalizedDesired,
                isKnownModel = true,
                adjusted = false,
                message = null
            )
        }

        val desiredIdx = THINKING_TIERS.indexOf(normalizedDesired)
        if (desiredIdx < 0) {
            return ClampResult(
                normalizedModel = normalizedModel,
                matchedPrefix = prefix,
                desiredTier = normalizedDesired,
                effectiveTier = normalizedDesired,
                isKnownModel = true,
                adjusted = false,
                message = "未知思考檔位「$normalizedDesired」，將以伺服器驗證為準"
            )
        }

        val bestTier = supported
            .mapNotNull { tier ->
                val idx = THINKING_TIERS.indexOf(tier)
                if (idx >= 0) Triple(tier, abs(idx - desiredIdx), idx) else null
            }
            // Min distance; tie-break by smaller idx (prefer downgrade)
            .minWithOrNull(compareBy({ it.second }, { it.third }))
            ?.first
            ?: normalizedDesired

        val adjusted = bestTier != normalizedDesired
        val msg = if (adjusted) {
            "$normalizedModel 不支援 $normalizedDesired，已自動調整為 $bestTier"
        } else {
            null
        }
        return ClampResult(
            normalizedModel = normalizedModel,
            matchedPrefix = prefix,
            desiredTier = normalizedDesired,
            effectiveTier = bestTier,
            isKnownModel = true,
            adjusted = adjusted,
            message = msg
        )
    }

    fun isThinkingEnabled(tier: String?): Boolean {
        val normalized = normalizeTier(tier)
        return normalized != TIER_OFF && normalized.isNotEmpty()
    }
}
