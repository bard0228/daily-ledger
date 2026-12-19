package com.bard0228.dailyledger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThinkingConfigTest {

    @Test
    fun tiers_containsFiveOrderedValues() {
        assertEquals(
            listOf("minimal", "low", "medium", "high", "xhigh"),
            ThinkingConfig.THINKING_TIERS
        )
    }

    @Test
    fun clamp_heliumSupportsMinimal() {
        val res = ThinkingConfig.clampThinkingTier("gemini-helium", "minimal")
        assertTrue(res.isKnownModel)
        assertFalse(res.adjusted)
        assertEquals("minimal", res.desiredTier)
        assertEquals("minimal", res.effectiveTier)
        assertNull(res.message)
    }

    @Test
    fun clamp_flash38UpgradesMinimalToLow() {
        val res = ThinkingConfig.clampThinkingTier("gemini-3.8-flash", "minimal")
        assertTrue(res.isKnownModel)
        assertTrue(res.adjusted)
        assertEquals("minimal", res.desiredTier)
        assertEquals("low", res.effectiveTier)
        assertTrue(res.message!!.contains("gemini-3.8-flash"))
        assertTrue(res.message!!.contains("minimal"))
        assertTrue(res.message!!.contains("low"))
    }

    @Test
    fun clamp_flash38DowngradesXhighToHigh() {
        val res = ThinkingConfig.clampThinkingTier("gemini-3.8-flash", "xhigh")
        assertTrue(res.isKnownModel)
        assertTrue(res.adjusted)
        assertEquals("xhigh", res.desiredTier)
        assertEquals("high", res.effectiveTier)
        assertTrue(res.message!!.contains("gemini-3.8-flash"))
        assertTrue(res.message!!.contains("xhigh"))
        assertTrue(res.message!!.contains("high"))
    }

    @Test
    fun clamp_normalizesWhitespaceCaseAndMatchesPrefix() {
        val res = ThinkingConfig.clampThinkingTier("  GEMINI-3.8-FLASH  ", "  MINIMAL  ")
        assertTrue(res.isKnownModel)
        assertEquals("gemini-3.8-flash", res.normalizedModel)
        assertEquals("gemini-3.8-flash", res.matchedPrefix)
        assertTrue(res.adjusted)
        assertEquals("minimal", res.desiredTier)
        assertEquals("low", res.effectiveTier)

        val prefixed = ThinkingConfig.clampThinkingTier("gemini-4-hydrogen-preview", "XHIGH")
        assertTrue(prefixed.isKnownModel)
        assertEquals("gemini-4-hydrogen", prefixed.matchedPrefix)
        assertEquals("high", prefixed.effectiveTier)
        assertEquals("xhigh", prefixed.desiredTier)
    }

    @Test
    fun clamp_unknownModelKeepsOriginalValueWithWarning() {
        val res = ThinkingConfig.clampThinkingTier("gemini-9.9-custom", "xhigh")
        assertFalse(res.isKnownModel)
        assertFalse(res.adjusted)
        assertEquals("xhigh", res.desiredTier)
        assertEquals("xhigh", res.effectiveTier)
        assertEquals("未收錄此模型檔位表，將以伺服器驗證為準", res.message)
    }

    @Test
    fun clamp_offIsPreservedWithoutAdjustment() {
        val res = ThinkingConfig.clampThinkingTier("gemini-3.8-flash", "OFF")
        assertTrue(res.isKnownModel)
        assertFalse(res.adjusted)
        assertEquals("off", res.effectiveTier)
        assertNull(res.message)
    }

    @Test
    fun buildGeminiRequestBody_usesThinkingLevelNotThinkingBudget() {
        val body = ReceiptAiClient.buildGeminiRequestBody(
            model = "gemini-3.8-flash",
            thinkingLevel = "minimal",
            prompt = "Reply OK",
            imageBase64 = null,
            mimeType = null,
            includeThinking = true
        )
        val genConfig = body.getJSONObject("generationConfig")
        val thinkingConfig = genConfig.getJSONObject("thinkingConfig")
        assertEquals("low", thinkingConfig.getString("thinkingLevel"))
        assertFalse(thinkingConfig.has("thinkingBudget"))
        assertFalse(thinkingConfig.has("thinking_budget"))
    }

    @Test
    fun buildGeminiRequestBody_omitsThinkingConfigWhenOff() {
        val body = ReceiptAiClient.buildGeminiRequestBody(
            model = "gemini-3.8-flash",
            thinkingLevel = "off",
            prompt = "Reply OK",
            imageBase64 = null,
            mimeType = null,
            includeThinking = false
        )
        val genConfig = body.getJSONObject("generationConfig")
        assertFalse(genConfig.has("thinkingConfig"))
    }
}
