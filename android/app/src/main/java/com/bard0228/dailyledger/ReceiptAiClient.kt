package com.bard0228.dailyledger

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object ReceiptAiClient {

    data class ConnectionTestResult(val ok: Boolean, val message: String)

    fun testConnection(
        provider: String,
        apiKey: String,
        geminiModel: String,
        thinkingLevel: String
    ): ConnectionTestResult {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return ConnectionTestResult(false, "請先輸入 API Key")
        }
        val start = System.currentTimeMillis()
        return if (provider == LedgerPrefs.PROVIDER_OPENROUTER) {
            val res = callOpenRouter(
                apiKey = key,
                thinkingLevel = thinkingLevel,
                prompt = "Reply with OK only.",
                imageBase64 = null,
                mimeType = null,
                maxTokens = 16
            )
            val elapsed = System.currentTimeMillis() - start
            if (res.first) {
                ConnectionTestResult(true, "連線成功 (${LedgerPrefs.OPENROUTER_FREE_MODEL}, ${elapsed}ms)")
            } else {
                ConnectionTestResult(false, res.second)
            }
        } else {
            val model = geminiModel.trim().ifEmpty { LedgerPrefs.DEFAULT_GEMINI_MODEL }
            val res = callGemini(
                apiKey = key,
                model = model,
                thinkingLevel = thinkingLevel,
                prompt = "Reply with OK only.",
                imageBase64 = null,
                mimeType = null
            )
            val elapsed = System.currentTimeMillis() - start
            if (res.first) {
                ConnectionTestResult(true, "連線成功 ($model, ${elapsed}ms)")
            } else {
                ConnectionTestResult(false, res.second)
            }
        }
    }

    fun analyzeReceipt(
        provider: String,
        apiKey: String,
        geminiModel: String,
        thinkingLevel: String,
        imageBase64: String,
        mimeType: String,
        splitDetails: Boolean,
        defaultDate: String,
        nowMillis: Long = System.currentTimeMillis()
    ): LedgerLogic.AiParseResult {
        val key = apiKey.trim()
        if (key.isEmpty()) {
            return LedgerLogic.AiParseResult(false, errorMessage = "請先於設定頁填寫 AI API Key")
        }

        val prompt = buildReceiptPrompt(splitDetails, defaultDate)
        val rawResult = if (provider == LedgerPrefs.PROVIDER_OPENROUTER) {
            callOpenRouter(
                apiKey = key,
                thinkingLevel = thinkingLevel,
                prompt = prompt,
                imageBase64 = imageBase64,
                mimeType = mimeType,
                maxTokens = 2048
            )
        } else {
            val model = geminiModel.trim().ifEmpty { LedgerPrefs.DEFAULT_GEMINI_MODEL }
            callGemini(
                apiKey = key,
                model = model,
                thinkingLevel = thinkingLevel,
                prompt = prompt,
                imageBase64 = imageBase64,
                mimeType = mimeType
            )
        }

        if (!rawResult.first) {
            return LedgerLogic.AiParseResult(false, errorMessage = rawResult.second)
        }
        return LedgerLogic.parseAiReceiptResponse(rawResult.second, defaultDate, nowMillis)
    }

    private fun buildReceiptPrompt(splitDetails: Boolean, defaultDate: String): String {
        val modeInstruction = if (splitDetails) {
            "請將發票或收據上的每個消費品項「逐項拆分成獨立項目」放在 items 陣列中；若有折扣或折讓請合理攤提或扣除，確保加總接近實付總額。"
        } else {
            "請將整張發票或收據「合併為單一筆總金額」放在 items 陣列中（僅 1 個元素，品名請寫商店名稱＋代表性消費內容）。"
        }

        return """
你是一個台灣繁體中文記帳單據辨識助手。請辨識圖片中的發票、收據或明細。
$modeInstruction

請只輸出純 JSON（不要任何 markdown 標記或額外說明），格式如下：
{
  "date": "YYYY-MM-DD（若圖片無清楚日期則用 $defaultDate）",
  "items": [
    {
      "flowType": "支出",
      "category": "食物",
      "subCategory": "",
      "itemName": "品名",
      "amount": 100
    }
  ]
}

分類規則：
- flowType 只能是 "支出" 或 "收入"（發票收據通常為 "支出"）。
- 支出 category 只能從這 12 個選一：${LedgerLogic.EXPENSE_CATEGORIES.joinToString(", ")}。
- 收入 category 只能從這 4 個選一：${LedgerLogic.INCOME_CATEGORIES.joinToString(", ")}。
- subCategory 為選填簡短小類（例如食物可填 早餐/午餐/晚餐/點心/飲料，或留空 ""）。
- amount 必須是正數。
        """.trimIndent()
    }

    internal fun buildGeminiRequestBody(
        model: String,
        thinkingLevel: String,
        prompt: String,
        imageBase64: String?,
        mimeType: String?,
        includeThinking: Boolean
    ): JSONObject {
        val parts = JSONArray().apply {
            put(JSONObject().put("text", prompt))
            if (!imageBase64.isNullOrBlank() && !mimeType.isNullOrBlank()) {
                put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", mimeType)
                            .put("data", imageBase64)
                    )
                )
            }
        }
        return JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().put("parts", parts)))
            val genConfig = JSONObject().put("temperature", 0.1)
            if (includeThinking) {
                val clamped = ThinkingConfig.clampThinkingTier(model, thinkingLevel)
                if (ThinkingConfig.isThinkingEnabled(clamped.effectiveTier)) {
                    genConfig.put("thinkingConfig", JSONObject().put("thinkingLevel", clamped.effectiveTier))
                }
            }
            put("generationConfig", genConfig)
        }
    }

    private fun callGemini(
        apiKey: String,
        model: String,
        thinkingLevel: String,
        prompt: String,
        imageBase64: String?,
        mimeType: String?
    ): Pair<Boolean, String> {
        val clamped = ThinkingConfig.clampThinkingTier(model, thinkingLevel)
        val effectiveModel = clamped.normalizedModel.ifEmpty { LedgerPrefs.DEFAULT_GEMINI_MODEL }
        val encodedModel = URLEncoder.encode(effectiveModel, "UTF-8")
        val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$encodedModel:generateContent?key=${URLEncoder.encode(apiKey, "UTF-8")}"
        val thinkingEnabled = ThinkingConfig.isThinkingEnabled(clamped.effectiveTier)

        val firstAttempt = sendGeminiRequest(
            endpoint = endpoint,
            model = effectiveModel,
            thinkingLevel = clamped.effectiveTier,
            prompt = prompt,
            imageBase64 = imageBase64,
            mimeType = mimeType,
            includeThinking = thinkingEnabled
        )
        if (!firstAttempt.first && thinkingEnabled && firstAttempt.second.contains("thinking", ignoreCase = true)) {
            return sendGeminiRequest(
                endpoint = endpoint,
                model = effectiveModel,
                thinkingLevel = ThinkingConfig.TIER_OFF,
                prompt = prompt,
                imageBase64 = imageBase64,
                mimeType = mimeType,
                includeThinking = false
            )
        }
        return firstAttempt
    }

    private fun sendGeminiRequest(
        endpoint: String,
        model: String,
        thinkingLevel: String,
        prompt: String,
        imageBase64: String?,
        mimeType: String?,
        includeThinking: Boolean
    ): Pair<Boolean, String> {
        var conn: HttpURLConnection? = null
        return try {
            val body = buildGeminiRequestBody(
                model = model,
                thinkingLevel = thinkingLevel,
                prompt = prompt,
                imageBase64 = imageBase64,
                mimeType = mimeType,
                includeThinking = includeThinking
            )

            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(body.toString())
                it.flush()
            }
            val code = conn.responseCode
            val respText = readStream(conn)
            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(respText).optJSONObject("error")?.optString("message")
                }.getOrNull()
                return false to "Gemini 錯誤 (HTTP $code)：${errMsg ?: respText.take(180)}"
            }

            val root = JSONObject(respText)
            val candidates = root.optJSONArray("candidates")
            val firstCand = candidates?.optJSONObject(0)
            val contentParts = firstCand?.optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (contentParts != null) {
                for (i in 0 until contentParts.length()) {
                    val p = contentParts.optJSONObject(i) ?: continue
                    if (!p.optBoolean("thought", false)) {
                        sb.append(p.optString("text", ""))
                    }
                }
            }
            val text = sb.toString().trim()
            if (text.isEmpty()) {
                false to "Gemini 未回傳任何文字內容"
            } else {
                true to text
            }
        } catch (e: Exception) {
            false to "Gemini 連線失敗：${e.message ?: "請檢查網路或模型名稱"}"
        } finally {
            conn?.disconnect()
        }
    }

    private fun callOpenRouter(
        apiKey: String,
        thinkingLevel: String,
        prompt: String,
        imageBase64: String?,
        mimeType: String?,
        maxTokens: Int
    ): Pair<Boolean, String> {
        val normalized = ThinkingConfig.normalizeTier(thinkingLevel)
        val enabled = ThinkingConfig.isThinkingEnabled(normalized)
        val first = sendOpenRouterRequest(apiKey, normalized, prompt, imageBase64, mimeType, maxTokens, includeReasoning = enabled)
        if (!first.first && enabled && first.second.contains("reason", ignoreCase = true)) {
            return sendOpenRouterRequest(apiKey, ThinkingConfig.TIER_OFF, prompt, imageBase64, mimeType, maxTokens, includeReasoning = false)
        }
        return first
    }

    private fun sendOpenRouterRequest(
        apiKey: String,
        thinkingLevel: String,
        prompt: String,
        imageBase64: String?,
        mimeType: String?,
        maxTokens: Int,
        includeReasoning: Boolean
    ): Pair<Boolean, String> {
        var conn: HttpURLConnection? = null
        return try {
            val contentArr = JSONArray().apply {
                put(JSONObject().put("type", "text").put("text", prompt))
                if (!imageBase64.isNullOrBlank() && !mimeType.isNullOrBlank()) {
                    put(
                        JSONObject()
                            .put("type", "image_url")
                            .put(
                                "image_url",
                                JSONObject().put("url", "data:$mimeType;base64,$imageBase64")
                            )
                    )
                }
            }
            val body = JSONObject().apply {
                put("model", LedgerPrefs.OPENROUTER_FREE_MODEL)
                put("max_tokens", maxTokens)
                put("temperature", 0.1)
                put(
                    "messages",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", if (imageBase64 == null) prompt else contentArr)
                    )
                )
                val normalized = ThinkingConfig.normalizeTier(thinkingLevel)
                if (includeReasoning && normalized in ThinkingConfig.THINKING_TIERS) {
                    put("reasoning", JSONObject().put("effort", normalized))
                }
            }

            conn = (URL("https://openrouter.ai/api/v1/chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 45000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("HTTP-Referer", "https://bard0228.github.io/daily-ledger/")
                setRequestProperty("X-Title", "Daily Ledger Android")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use {
                it.write(body.toString())
                it.flush()
            }
            val code = conn.responseCode
            val respText = readStream(conn)
            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(respText).optJSONObject("error")?.optString("message")
                }.getOrNull()
                return false to "OpenRouter 錯誤 (HTTP $code)：${errMsg ?: respText.take(180)}"
            }

            val root = JSONObject(respText)
            val text = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                ?.trim()
                ?: ""
            if (text.isEmpty()) {
                false to "OpenRouter 未回傳任何文字內容"
            } else {
                true to text
            }
        } catch (e: Exception) {
            false to "OpenRouter 連線失敗：${e.message ?: "請檢查網路或 API Key"}"
        } finally {
            conn?.disconnect()
        }
    }

    private fun readStream(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }
}
