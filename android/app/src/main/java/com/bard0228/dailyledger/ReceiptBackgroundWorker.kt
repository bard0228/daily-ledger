package com.bard0228.dailyledger

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors

object ReceiptBackgroundWorker {
    private val workerExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private const val CHANNEL_ID = "daily_ledger_ai_result"

    fun enqueueReceipt(
        context: Context,
        encodedBase64: String,
        splitDetails: Boolean,
        fallbackDate: String
    ) {
        val appContext = context.applicationContext
        val provider = LedgerPrefs.getAiProvider(appContext)
        val apiKey = LedgerPrefs.getActiveAiApiKey(appContext)
        val geminiModel = LedgerPrefs.getGeminiModel(appContext)
        val thinkingLevel = LedgerPrefs.getThinkingLevel(appContext)
        val webAppUrl = LedgerPrefs.getWebAppUrl(appContext)
        val token = LedgerPrefs.getApiToken(appContext)

        workerExecutor.execute {
            try {
                val aiResult = ReceiptAiClient.analyzeReceipt(
                    provider = provider,
                    apiKey = apiKey,
                    geminiModel = geminiModel,
                    thinkingLevel = thinkingLevel,
                    imageBase64 = encodedBase64,
                    mimeType = "image/jpeg",
                    splitDetails = splitDetails,
                    defaultDate = fallbackDate
                )
                if (!aiResult.ok) {
                    notifyResult(appContext, false, aiResult.errorMessage ?: "AI 辨識失敗", postNotif = true)
                    return@execute
                }

                val writeRes = LedgerApiClient.postBatchWithFallback(webAppUrl, token, aiResult.entries)
                if (writeRes.ok) {
                    RecentLedgerStore.addEntries(appContext, "AI單據", aiResult.entries)
                    notifyResult(appContext, true, "AI 已自動入帳 ${aiResult.entries.size} 筆，點擊查看 24 小時紀錄", postNotif = true)
                } else {
                    notifyResult(appContext, false, writeRes.message, postNotif = true)
                }
            } catch (t: Throwable) {
                notifyResult(appContext, false, "背景入帳異常：${t.message ?: "請重試"}", postNotif = true)
            }
        }
    }

    fun enqueueEntries(
        context: Context,
        source: String,
        entries: List<LedgerLogic.ParsedEntry>
    ) {
        if (entries.isEmpty()) return
        val appContext = context.applicationContext
        val webAppUrl = LedgerPrefs.getWebAppUrl(appContext)
        val token = LedgerPrefs.getApiToken(appContext)

        workerExecutor.execute {
            try {
                val writeRes = LedgerApiClient.postBatchWithFallback(webAppUrl, token, entries)
                if (writeRes.ok) {
                    RecentLedgerStore.addEntries(appContext, source, entries)
                    val msg = if (entries.size == 1) {
                        val e = entries[0]
                        "記好了：${e.date}、${e.category}、${e.itemName}、${LedgerLogic.formatAmountText(e.amount)}元"
                    } else {
                        "${source}已入帳 ${entries.size} 筆"
                    }
                    notifyResult(appContext, true, msg, postNotif = false)
                } else {
                    notifyResult(appContext, false, "背景寫入失敗：${writeRes.message}", postNotif = true)
                }
            } catch (t: Throwable) {
                notifyResult(appContext, false, "背景寫入異常：${t.message ?: "請重試"}", postNotif = true)
            }
        }
    }

    private fun notifyResult(appContext: Context, ok: Boolean, message: String, postNotif: Boolean) {
        mainHandler.post {
            Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
        }
        if (!postNotif) return

        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "AI 單據背景入帳結果",
                NotificationManager.IMPORTANCE_DEFAULT
            )
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(appContext, MainActivity::class.java).apply {
            putExtra("scroll_to_recent", true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            appContext,
            202,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_ledger)
            .setContentTitle(if (ok) "AI 入帳完成" else "AI 入帳失敗")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), notif)
    }
}
