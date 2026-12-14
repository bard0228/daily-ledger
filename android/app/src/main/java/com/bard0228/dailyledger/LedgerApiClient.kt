package com.bard0228.dailyledger

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object LedgerApiClient {
    fun postEntry(webAppUrl: String, payloadJson: String): LedgerLogic.ApiResult {
        var lastResult = LedgerLogic.ApiResult(false, "連線失敗")
        for (attempt in 1..3) {
            lastResult = postEntryOnce(webAppUrl, payloadJson)
            if (lastResult.ok) return lastResult
            val transient = lastResult.message.contains("無法正常運作") ||
                lastResult.message.contains("Service Spreadsheets failed", ignoreCase = true) ||
                lastResult.message.contains("HTTP 5") ||
                lastResult.message.contains("連線失敗")
            if (!transient || attempt == 3) {
                return lastResult
            }
            try {
                Thread.sleep(700L * attempt)
            } catch (_: InterruptedException) {
                return lastResult
            }
        }
        return lastResult
    }

    private fun postEntryOnce(webAppUrl: String, payloadJson: String): LedgerLogic.ApiResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(webAppUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                instanceFollowRedirects = false
                connectTimeout = 10000
                readTimeout = 15000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payloadJson)
                writer.flush()
            }

            val code = conn.responseCode
            // Google Apps Script Web App returns 302 redirect to script.googleusercontent.com
            if (code in 301..303 || code == 307 || code == 308) {
                val redirectUrl = conn.getHeaderField("Location")
                conn.disconnect()
                if (redirectUrl.isNullOrBlank()) {
                    return LedgerLogic.ApiResult(false, "轉址失敗 (HTTP $code)")
                }
                val followConn = (URL(redirectUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 15000
                }
                val followCode = followConn.responseCode
                val body = readStream(followConn)
                followConn.disconnect()
                return LedgerLogic.parseServerResponse(followCode, body)
            }

            val body = readStream(conn)
            LedgerLogic.parseServerResponse(code, body)
        } catch (e: Exception) {
            LedgerLogic.ApiResult(false, "連線失敗：${e.message ?: "請檢查網路或網址"}")
        } finally {
            conn?.disconnect()
        }
    }

    fun postBatchWithFallback(
        webAppUrl: String,
        token: String,
        entries: List<LedgerLogic.ParsedEntry>
    ): LedgerLogic.ApiResult {
        if (entries.isEmpty()) {
            return LedgerLogic.ApiResult(false, "沒有可寫入的項目")
        }
        if (entries.size == 1) {
            val e = entries[0]
            val singlePayload = LedgerLogic.buildPayloadJson(
                token = token,
                date = e.date,
                flowType = e.flowType,
                category = e.category,
                subCategory = e.subCategory,
                itemName = e.itemName,
                amount = e.amount
            )
            return postEntry(webAppUrl, singlePayload)
        }

        val batchPayload = LedgerLogic.buildBatchPayloadJson(token, entries)
        val batchRes = postEntry(webAppUrl, batchPayload)
        if (batchRes.ok || batchRes.message.contains("Token")) {
            return batchRes
        }

        // Fallback if Apps Script hasn't been redeployed with batch support yet
        for (e in entries) {
            val singlePayload = LedgerLogic.buildPayloadJson(
                token = token,
                date = e.date,
                flowType = e.flowType,
                category = e.category,
                subCategory = e.subCategory,
                itemName = e.itemName,
                amount = e.amount
            )
            val res = postEntry(webAppUrl, singlePayload)
            if (!res.ok) return res
        }
        return LedgerLogic.ApiResult(true, "已成功寫入 ${entries.size} 筆至雲端記帳本")
    }

    private fun readStream(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }
}
