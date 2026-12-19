package com.bard0228.dailyledger

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var mainScroll: ScrollView
    private lateinit var etWebAppUrl: EditText
    private lateinit var etApiToken: EditText
    private lateinit var swPersistentNotif: MaterialSwitch

    private lateinit var chipProviderGemini: TextView
    private lateinit var chipProviderOpenRouter: TextView
    private lateinit var layoutGeminiConfig: View
    private lateinit var layoutOpenRouterConfig: View
    private lateinit var etGeminiApiKey: EditText
    private lateinit var etGeminiModel: EditText
    private lateinit var etOpenRouterApiKey: EditText
    private lateinit var layoutThinkingClampNotice: View
    private lateinit var tvThinkingClampNotice: TextView
    private lateinit var btnRestoreDesiredTier: TextView

    private lateinit var chipThinkOff: TextView
    private lateinit var chipThinkMinimal: TextView
    private lateinit var chipThinkLow: TextView
    private lateinit var chipThinkMedium: TextView
    private lateinit var chipThinkHigh: TextView
    private lateinit var chipThinkXhigh: TextView
    private lateinit var etThinkingLevel: EditText

    private lateinit var btnTestAiConnection: MaterialButton
    private lateinit var tvAiTestStatus: TextView

    private lateinit var cardRecentRecords: View
    private lateinit var tvRecentCount: TextView
    private lateinit var tvRecentEmpty: TextView
    private lateinit var recentRecordsContainer: LinearLayout

    private var selectedProvider = LedgerPrefs.PROVIDER_GEMINI
    private var desiredThinking = ThinkingConfig.DEFAULT_TIER
    private var effectiveThinking = ThinkingConfig.DEFAULT_TIER

    private val requestNotifPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            swPersistentNotif.isChecked = false
            Toast.makeText(this, "未授權通知權限，無法顯示常駐通知入口", Toast.LENGTH_SHORT).show()
        } else {
            saveAndSync()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_main)

        mainScroll = findViewById(R.id.mainScroll)
        val density = resources.displayMetrics.density
        val padH = (20 * density).toInt()
        val padV = (20 * density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(mainScroll) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(padH, sysBars.top + padV, padH, maxOf(sysBars.bottom, ime.bottom) + padV)
            insets
        }

        etWebAppUrl = findViewById(R.id.etWebAppUrl)
        etApiToken = findViewById(R.id.etApiToken)
        swPersistentNotif = findViewById(R.id.swPersistentNotif)

        chipProviderGemini = findViewById(R.id.chipProviderGemini)
        chipProviderOpenRouter = findViewById(R.id.chipProviderOpenRouter)
        layoutGeminiConfig = findViewById(R.id.layoutGeminiConfig)
        layoutOpenRouterConfig = findViewById(R.id.layoutOpenRouterConfig)
        etGeminiApiKey = findViewById(R.id.etGeminiApiKey)
        etGeminiModel = findViewById(R.id.etGeminiModel)
        etOpenRouterApiKey = findViewById(R.id.etOpenRouterApiKey)
        layoutThinkingClampNotice = findViewById(R.id.layoutThinkingClampNotice)
        tvThinkingClampNotice = findViewById(R.id.tvThinkingClampNotice)
        btnRestoreDesiredTier = findViewById(R.id.btnRestoreDesiredTier)

        chipThinkOff = findViewById(R.id.chipThinkOff)
        chipThinkMinimal = findViewById(R.id.chipThinkMinimal)
        chipThinkLow = findViewById(R.id.chipThinkLow)
        chipThinkMedium = findViewById(R.id.chipThinkMedium)
        chipThinkHigh = findViewById(R.id.chipThinkHigh)
        chipThinkXhigh = findViewById(R.id.chipThinkXhigh)
        etThinkingLevel = findViewById(R.id.etThinkingLevel)

        btnTestAiConnection = findViewById(R.id.btnTestAiConnection)
        tvAiTestStatus = findViewById(R.id.tvAiTestStatus)

        cardRecentRecords = findViewById(R.id.cardRecentRecords)
        tvRecentCount = findViewById(R.id.tvRecentCount)
        tvRecentEmpty = findViewById(R.id.tvRecentEmpty)
        recentRecordsContainer = findViewById(R.id.recentRecordsContainer)

        etWebAppUrl.setText(LedgerPrefs.getWebAppUrl(this))
        etApiToken.setText(LedgerPrefs.getApiToken(this))
        swPersistentNotif.isChecked = LedgerPrefs.isPersistentNotificationEnabled(this)

        selectedProvider = LedgerPrefs.getAiProvider(this)
        etGeminiApiKey.setText(LedgerPrefs.getGeminiApiKey(this))
        etGeminiModel.setText(LedgerPrefs.getGeminiModel(this))
        etOpenRouterApiKey.setText(LedgerPrefs.getOpenRouterApiKey(this))
        desiredThinking = LedgerPrefs.getDesiredThinkingLevel(this)
        effectiveThinking = LedgerPrefs.getThinkingLevel(this)

        updateProviderUi()
        applyThinkingClamp()

        chipProviderGemini.setOnClickListener {
            selectedProvider = LedgerPrefs.PROVIDER_GEMINI
            updateProviderUi()
            applyThinkingClamp()
        }
        chipProviderOpenRouter.setOnClickListener {
            selectedProvider = LedgerPrefs.PROVIDER_OPENROUTER
            updateProviderUi()
            applyThinkingClamp()
        }

        etGeminiModel.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                applyThinkingClamp()
            }
        }
        etGeminiModel.setOnEditorActionListener { _, actionId, event ->
            val isEnter = actionId == EditorInfo.IME_ACTION_DONE ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isEnter) {
                applyThinkingClamp()
                etGeminiModel.clearFocus()
                true
            } else {
                false
            }
        }

        btnRestoreDesiredTier.setOnClickListener {
            effectiveThinking = desiredThinking
            etThinkingLevel.setText(desiredThinking)
            updateThinkingUi()
            layoutThinkingClampNotice.visibility = View.VISIBLE
            tvThinkingClampNotice.text = "已恢復期望檔位：$desiredThinking（送出前仍會依模型檢核）"
            btnRestoreDesiredTier.visibility = View.GONE
        }

        listOf(
            chipThinkOff to ThinkingConfig.TIER_OFF,
            chipThinkMinimal to "minimal",
            chipThinkLow to "low",
            chipThinkMedium to "medium",
            chipThinkHigh to "high",
            chipThinkXhigh to "xhigh"
        ).forEach { (chip, level) ->
            chip.setOnClickListener {
                desiredThinking = ThinkingConfig.normalizeTier(level)
                applyThinkingClamp()
            }
            DropletPressHelper.attach(chip)
        }

        etThinkingLevel.setOnFocusChangeListener { _, hasFocus ->
            if (!hasFocus) {
                desiredThinking = ThinkingConfig.normalizeTier(etThinkingLevel.text.toString())
                applyThinkingClamp()
            }
        }
        etThinkingLevel.setOnEditorActionListener { _, actionId, event ->
            val isEnter = actionId == EditorInfo.IME_ACTION_DONE ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            if (isEnter) {
                desiredThinking = ThinkingConfig.normalizeTier(etThinkingLevel.text.toString())
                applyThinkingClamp()
                etThinkingLevel.clearFocus()
                true
            } else {
                false
            }
        }

        val btnSave = findViewById<MaterialButton>(R.id.btnSave)
        val btnOpenQuickEntry = findViewById<MaterialButton>(R.id.btnOpenQuickEntry)
        val btnOpenWeb = findViewById<MaterialButton>(R.id.btnOpenWeb)

        DropletPressHelper.attach(chipProviderGemini)
        DropletPressHelper.attach(chipProviderOpenRouter)
        DropletPressHelper.attach(btnRestoreDesiredTier)
        DropletPressHelper.attach(btnTestAiConnection)
        DropletPressHelper.attach(btnSave)
        DropletPressHelper.attach(btnOpenQuickEntry)
        DropletPressHelper.attach(btnOpenWeb)

        btnTestAiConnection.setOnClickListener { testAiConnection() }

        btnSave.setOnClickListener {
            if (swPersistentNotif.isChecked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    requestNotifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return@setOnClickListener
                }
            }
            saveAndSync()
        }

        btnOpenQuickEntry.setOnClickListener {
            startActivity(Intent(this, QuickEntryActivity::class.java))
        }

        btnOpenWeb.setOnClickListener {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://bard0228.github.io/daily-ledger/"))
            startActivity(intent)
        }

        refreshRecentRecords()
        if (intent.getBooleanExtra("scroll_to_recent", false)) {
            mainScroll.post { mainScroll.smoothScrollTo(0, cardRecentRecords.top) }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshRecentRecords()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        refreshRecentRecords()
        if (intent.getBooleanExtra("scroll_to_recent", false)) {
            mainScroll.post { mainScroll.smoothScrollTo(0, cardRecentRecords.top) }
        }
    }

    private fun updateProviderUi() {
        val isGemini = selectedProvider == LedgerPrefs.PROVIDER_GEMINI
        layoutGeminiConfig.visibility = if (isGemini) View.VISIBLE else View.GONE
        layoutOpenRouterConfig.visibility = if (isGemini) View.GONE else View.VISIBLE

        styleChip(chipProviderGemini, isGemini)
        styleChip(chipProviderOpenRouter, !isGemini)
    }

    private fun applyThinkingClamp() {
        if (selectedProvider == LedgerPrefs.PROVIDER_OPENROUTER) {
            effectiveThinking = ThinkingConfig.normalizeTier(desiredThinking)
            layoutThinkingClampNotice.visibility = View.GONE
            btnRestoreDesiredTier.visibility = View.GONE
            updateThinkingUi()
            return
        }

        val model = etGeminiModel.text.toString().trim().ifEmpty { LedgerPrefs.DEFAULT_GEMINI_MODEL }
        val result = ThinkingConfig.clampThinkingTier(model, desiredThinking)
        desiredThinking = result.desiredTier
        effectiveThinking = result.effectiveTier
        updateThinkingUi()

        if (result.message != null) {
            layoutThinkingClampNotice.visibility = View.VISIBLE
            tvThinkingClampNotice.text = result.message
            tvThinkingClampNotice.setTextColor(
                Color.parseColor(if (result.adjusted) "#B45309" else "#64748B")
            )
            btnRestoreDesiredTier.visibility = if (result.adjusted) View.VISIBLE else View.GONE
        } else {
            layoutThinkingClampNotice.visibility = View.GONE
            btnRestoreDesiredTier.visibility = View.GONE
        }
    }

    private fun updateThinkingUi() {
        styleChip(chipThinkOff, effectiveThinking == ThinkingConfig.TIER_OFF)
        styleChip(chipThinkMinimal, effectiveThinking == "minimal")
        styleChip(chipThinkLow, effectiveThinking == "low")
        styleChip(chipThinkMedium, effectiveThinking == "medium")
        styleChip(chipThinkHigh, effectiveThinking == "high")
        styleChip(chipThinkXhigh, effectiveThinking == "xhigh")

        if (etThinkingLevel.text.toString() != effectiveThinking) {
            etThinkingLevel.setText(effectiveThinking)
            etThinkingLevel.setSelection(effectiveThinking.length)
        }
    }

    private fun styleChip(tv: TextView, selected: Boolean) {
        if (selected) {
            tv.setBackgroundResource(R.drawable.bg_liquid_chip_selected)
            tv.setTextColor(Color.WHITE)
        } else {
            tv.setBackgroundResource(R.drawable.bg_liquid_chip_normal)
            tv.setTextColor(Color.parseColor("#1E293B"))
        }
    }

    private fun testAiConnection() {
        if (etThinkingLevel.hasFocus()) {
            desiredThinking = ThinkingConfig.normalizeTier(etThinkingLevel.text.toString())
        }
        applyThinkingClamp()

        val apiKey = if (selectedProvider == LedgerPrefs.PROVIDER_OPENROUTER) {
            etOpenRouterApiKey.text.toString().trim()
        } else {
            etGeminiApiKey.text.toString().trim()
        }
        val geminiModel = etGeminiModel.text.toString().trim().ifEmpty { LedgerPrefs.DEFAULT_GEMINI_MODEL }

        btnTestAiConnection.isEnabled = false
        tvAiTestStatus.text = "測試連線中…"
        tvAiTestStatus.setTextColor(Color.parseColor("#475569"))

        executor.execute {
            val res = ReceiptAiClient.testConnection(
                provider = selectedProvider,
                apiKey = apiKey,
                geminiModel = geminiModel,
                thinkingLevel = effectiveThinking
            )
            runOnUiThread {
                btnTestAiConnection.isEnabled = true
                tvAiTestStatus.text = res.message
                tvAiTestStatus.setTextColor(
                    Color.parseColor(if (res.ok) "#5B8270" else "#A86C72")
                )
            }
        }
    }

    private fun saveAndSync() {
        if (etThinkingLevel.hasFocus()) {
            desiredThinking = ThinkingConfig.normalizeTier(etThinkingLevel.text.toString())
        }
        applyThinkingClamp()

        val url = etWebAppUrl.text.toString().trim()
        val token = etApiToken.text.toString().trim()
        if (url.isNotEmpty() && !url.startsWith("https://")) {
            Toast.makeText(this, "Web App 網址需以 https:// 開頭", Toast.LENGTH_SHORT).show()
            return
        }
        val geminiKey = etGeminiApiKey.text.toString().trim()
        val geminiModel = etGeminiModel.text.toString().trim().ifEmpty { LedgerPrefs.DEFAULT_GEMINI_MODEL }
        val openRouterKey = etOpenRouterApiKey.text.toString().trim()

        LedgerPrefs.saveConfig(
            context = this,
            webAppUrl = url,
            apiToken = token,
            persistentNotif = swPersistentNotif.isChecked,
            aiProvider = selectedProvider,
            geminiApiKey = geminiKey,
            geminiModel = geminiModel,
            openRouterApiKey = openRouterKey,
            thinkingLevel = effectiveThinking,
            desiredThinkingLevel = desiredThinking
        )
        PersistentNotificationHelper.sync(this)
        Toast.makeText(this, "設定已儲存", Toast.LENGTH_SHORT).show()
    }

    private fun refreshRecentRecords() {
        val records = RecentLedgerStore.getRecords(this)
        tvRecentCount.text = "${records.size} 筆"
        recentRecordsContainer.removeAllViews()
        tvRecentEmpty.visibility = if (records.isEmpty()) View.VISIBLE else View.GONE

        val density = resources.displayMetrics.density
        records.forEach { rec ->
            val snap = rec.snapshot
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_liquid_input)
                val pad = (12 * density).toInt()
                setPadding(pad, pad, pad, pad)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.bottomMargin = (8 * density).toInt()
                layoutParams = lp
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tvMeta = TextView(this).apply {
                val sub = if (snap.subCategory.isNotEmpty()) "/${snap.subCategory}" else ""
                text = "${snap.date} · [${rec.source}] ${snap.category}$sub"
                textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvAmount = TextView(this).apply {
                val prefix = if (snap.flowType == "收入") "+" else "-"
                text = "$prefix$${LedgerLogic.formatAmountText(snap.amount)}"
                textSize = 15f
                paint.isFakeBoldText = true
                fontFeatureSettings = "tnum"
                setTextColor(Color.parseColor(if (snap.flowType == "收入") "#5B8270" else "#A86C72"))
            }

            topRow.addView(tvMeta)
            topRow.addView(tvAmount)
            card.addView(topRow)

            val bottomRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = (6 * density).toInt()
                layoutParams = lp
            }

            val tvItem = TextView(this).apply {
                text = snap.itemName
                textSize = 14f
                paint.isFakeBoldText = true
                setTextColor(Color.parseColor("#1E293B"))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnEdit = TextView(this).apply {
                text = "編輯"
                textSize = 12f
                paint.isFakeBoldText = true
                setTextColor(Color.parseColor("#62768C"))
                setBackgroundResource(R.drawable.bg_liquid_chip_normal)
                gravity = Gravity.CENTER
                val ph = (12 * density).toInt()
                val pv = (6 * density).toInt()
                setPadding(ph, pv, ph, pv)
                setOnClickListener { openEditDialog(rec) }
                DropletPressHelper.attach(this)
            }

            val btnDelete = TextView(this).apply {
                text = "刪除"
                textSize = 12f
                paint.isFakeBoldText = true
                setTextColor(Color.parseColor("#A86C72"))
                setBackgroundResource(R.drawable.bg_liquid_chip_normal)
                gravity = Gravity.CENTER
                val ph = (12 * density).toInt()
                val pv = (6 * density).toInt()
                setPadding(ph, pv, ph, pv)
                val lp = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
                lp.marginStart = (6 * density).toInt()
                layoutParams = lp
                setOnClickListener { confirmDeleteRecord(rec) }
                DropletPressHelper.attach(this)
            }

            bottomRow.addView(tvItem)
            bottomRow.addView(btnEdit)
            bottomRow.addView(btnDelete)
            card.addView(bottomRow)
            recentRecordsContainer.addView(card)
        }
    }

    private fun openEditDialog(rec: LedgerLogic.LocalLedgerRecord) {
        LiquidEditRecordDialog(this, rec) { newEntry ->
            if (!LedgerPrefs.isConfigured(this)) {
                Toast.makeText(this, "請先設定 Web App 網址與 API Token", Toast.LENGTH_SHORT).show()
                return@LiquidEditRecordDialog
            }
            val payload = LedgerLogic.buildUpdatePayloadJson(
                token = LedgerPrefs.getApiToken(this),
                oldSnapshot = rec.snapshot,
                newEntry = newEntry
            )
            val webAppUrl = LedgerPrefs.getWebAppUrl(this)
            executor.execute {
                val res = LedgerApiClient.postEntry(webAppUrl, payload)
                runOnUiThread {
                    if (res.ok) {
                        RecentLedgerStore.updateRecord(this, rec.id, newEntry)
                        refreshRecentRecords()
                        Toast.makeText(this, "已同步更新雲端試算表", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }.show()
    }

    private fun confirmDeleteRecord(rec: LedgerLogic.LocalLedgerRecord) {
        LiquidDeleteRecordDialog(
            context = this,
            record = rec,
            onDeleteLocalOnly = {
                RecentLedgerStore.removeRecord(this, rec.id)
                refreshRecentRecords()
                Toast.makeText(this, "已從本機 24 小時紀錄移除", Toast.LENGTH_SHORT).show()
            },
            onDeleteCloudAndLocal = {
                if (!LedgerPrefs.isConfigured(this)) {
                    Toast.makeText(this, "請先設定 Web App 網址與 API Token", Toast.LENGTH_SHORT).show()
                    return@LiquidDeleteRecordDialog
                }
                val payload = LedgerLogic.buildDeletePayloadJson(
                    token = LedgerPrefs.getApiToken(this),
                    targetSnapshot = rec.snapshot
                )
                val webAppUrl = LedgerPrefs.getWebAppUrl(this)
                executor.execute {
                    val res = LedgerApiClient.postEntry(webAppUrl, payload)
                    runOnUiThread {
                        if (res.ok) {
                            RecentLedgerStore.removeRecord(this, rec.id)
                            refreshRecentRecords()
                            Toast.makeText(this, "已同步刪除雲端紀錄", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, res.message, Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        ).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }
}
