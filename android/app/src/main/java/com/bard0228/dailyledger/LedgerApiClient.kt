package com.bard0228.dailyledger

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object LedgerApiClient {
    fun postEntry(webAppUrl: String, payloadJson: String): LedgerLogic.ApiResult {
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

    private fun readStream(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..299) conn.inputStream else conn.errorStream
        if (stream == null) return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }
}
