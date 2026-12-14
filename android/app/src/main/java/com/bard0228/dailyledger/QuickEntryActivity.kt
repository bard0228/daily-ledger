package com.bard0228.dailyledger

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Base64
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.concurrent.Executors

class QuickEntryActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private var flowType = "支出"
    private var selectedCategory = "食物"
    private var selectedDate = ""
    private var isSubmitting = false
    private var isClosing = false
    private var sessionSavedCount = 0
    private var receiptSplitDetails = true
    private var pendingCameraUri: Uri? = null

    private lateinit var rootOverlay: FrameLayout
    private lateinit var scrollContainer: ScrollView
    private lateinit var glassCard: View
    private lateinit var btnScanReceipt: TextView
    private lateinit var btnRecentRecords: ImageView
    private lateinit var flowSwitchTrack: FrameLayout
    private lateinit var flowSwitchThumb: View
    private lateinit var tvFlowExpense: TextView
    private lateinit var tvFlowIncome: TextView
    private lateinit var tvDate: TextView
    private lateinit var etQuickInput: EditText
    private lateinit var btnQuickParse: TextView
    private lateinit var gridCategories: GridLayout
    private lateinit var etItemName: EditText
    private lateinit var etAmount: EditText
    private lateinit var etSubCategory: EditText
    private lateinit var tvError: TextView
    private lateinit var btnSaveAndNew: MaterialButton
    private lateinit var btnSubmit: MaterialButton

    private val categoryViews = mutableListOf<Pair<String, TextView>>()

    private val takePictureLauncher = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            processReceiptUri(uri)
        } else {
            Toast.makeText(this, "未取得拍照影像", Toast.LENGTH_SHORT).show()
        }
    }

    private val pickImageLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            processReceiptUri(uri)
        } else {
            Toast.makeText(this, "未選擇圖片", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_quick_entry)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val lp = window.attributes
            lp.blurBehindRadius = 52
            window.attributes = lp
        }

        rootOverlay = findViewById(R.id.rootOverlay)
        scrollContainer = findViewById(R.id.scrollContainer)
        glassCard = findViewById(R.id.glassCard)
        btnScanReceipt = findViewById(R.id.btnScanReceipt)
        btnRecentRecords = findViewById(R.id.btnRecentRecords)
        flowSwitchTrack = findViewById(R.id.flowSwitchTrack)
        flowSwitchThumb = findViewById(R.id.flowSwitchThumb)
        tvFlowExpense = findViewById(R.id.tvFlowExpense)
        tvFlowIncome = findViewById(R.id.tvFlowIncome)
        tvDate = findViewById(R.id.tvDate)
        etQuickInput = findViewById(R.id.etQuickInput)
        btnQuickParse = findViewById(R.id.btnQuickParse)
        gridCategories = findViewById(R.id.gridCategories)
        etItemName = findViewById(R.id.etItemName)
        etAmount = findViewById(R.id.etAmount)
        etSubCategory = findViewById(R.id.etSubCategory)
        tvError = findViewById(R.id.tvError)
        btnSaveAndNew = findViewById(R.id.btnSaveAndNew)
        btnSubmit = findViewById(R.id.btnSubmit)

        rootOverlay.requestFocus()

        val density = resources.displayMetrics.density
        val padH = (16 * density).toInt()
        val padV = (12 * density).toInt()

        ViewCompat.setOnApplyWindowInsetsListener(rootOverlay) { v, insets ->
            val sysBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val bottomInset = maxOf(sysBars.bottom, ime.bottom)
            v.setPadding(padH, sysBars.top + padV, padH, bottomInset + padV)

            val lp = scrollContainer.layoutParams as FrameLayout.LayoutParams
            lp.gravity = if (ime.bottom > 0) Gravity.BOTTOM else Gravity.CENTER
            scrollContainer.layoutParams = lp

            if (ime.bottom > 0) {
                scrollContainer.post {
                    val focused = currentFocus
                    if (focused != null) {
                        scrollContainer.smoothScrollTo(0, focused.bottom)
                    }
                }
            }
            insets
        }

        selectedDate = LedgerLogic.todayTaipei()
        tvDate.text = selectedDate

        rootOverlay.setOnClickListener {
            if (!isSubmitting) animateOutAndFinish()
        }
        val btnClose = findViewById<TextView>(R.id.btnClose)
        btnClose.setOnClickListener {
            if (!isSubmitting) animateOutAndFinish()
        }

        val btnToday = findViewById<TextView>(R.id.btnToday)
        val btnYesterday = findViewById<TextView>(R.id.btnYesterday)

        btnToday.setOnClickListener {
            selectedDate = LedgerLogic.todayTaipei()
            tvDate.text = selectedDate
        }
        btnYesterday.setOnClickListener {
            selectedDate = LedgerLogic.yesterdayTaipei()
            tvDate.text = selectedDate
        }
        tvDate.setOnClickListener { openLiquidDatePicker() }

        flowSwitchTrack.setOnClickListener {
            flowType = if (flowType == "支出") "收入" else "支出"
            updateFlowSwitchUi(animate = true)
            rebuildCategoryGrid()
        }

        btnScanReceipt.setOnClickListener {
            if (!isSubmitting) openReceiptSourceDialog()
        }

        btnRecentRecords.setOnClickListener {
            if (!isSubmitting) {
                val intent = Intent(this, MainActivity::class.java).apply {
                    putExtra("scroll_to_recent", true)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                startActivity(intent)
                animateOutAndFinish()
            }
        }

        btnQuickParse.setOnClickListener { handleQuickParse() }
        etQuickInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND || actionId == EditorInfo.IME_ACTION_DONE) {
                handleQuickParse()
                true
            } else {
                false
            }
        }

        DropletPressHelper.attach(btnScanReceipt)
        DropletPressHelper.attach(btnRecentRecords)
        DropletPressHelper.attach(flowSwitchTrack)
        DropletPressHelper.attach(btnClose)
        DropletPressHelper.attach(tvDate)
        DropletPressHelper.attach(btnToday)
        DropletPressHelper.attach(btnYesterday)
        DropletPressHelper.attach(btnQuickParse)
        DropletPressHelper.attach(btnSaveAndNew)
        DropletPressHelper.attach(btnSubmit)

        updateFlowSwitchUi(animate = false)
        rebuildCategoryGrid()

        btnSaveAndNew.setOnClickListener { submitEntry(keepOpen = true) }
        btnSubmit.setOnClickListener { submitEntry(keepOpen = false) }

        glassCard.alpha = 0f
        glassCard.scaleX = 0.90f
        glassCard.scaleY = 0.90f
        glassCard.translationY = -18f * density
        rootOverlay.alpha = 0f
        rootOverlay.postDelayed({
            if (!isFinishing && !isDestroyed) {
                rootOverlay.animate().alpha(1f).setDuration(180L).start()
                glassCard.animate()
                    .alpha(1f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .translationY(0f)
                    .setDuration(300L)
                    .setInterpolator(OvershootInterpolator(1.35f))
                    .start()
            }
        }, 180L)
    }

    private fun openReceiptSourceDialog() {
        if (!LedgerPrefs.isConfigured(this)) {
            showError("請先至「日常記帳本」App 設定 Web App 網址與 API Token")
            return
        }
        if (!LedgerPrefs.isAiConfigured(this)) {
            showError("請先至設定頁填寫 Gemini 或 OpenRouter API Key")
            return
        }

        LiquidReceiptDialog(
            context = this,
            initialSplitDetails = receiptSplitDetails,
            onModeChanged = { receiptSplitDetails = it },
            onCamera = { launchCamera() },
            onGallery = { pickImageLauncher.launch("image/*") }
        ).show()
    }

    private fun launchCamera() {
        val photoFile = File(cacheDir, "receipt_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", photoFile)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    private fun processReceiptUri(uri: Uri) {
        if (isSubmitting) return
        setBusyState(true, "讀取圖片中…")

        val splitDetails = receiptSplitDetails
        val fallbackDate = selectedDate

        executor.execute {
            try {
                val encoded = encodeResizedJpegBase64(uri)
                runOnUiThread {
                    setBusyState(false)
                    if (encoded == null) {
                        showError("無法讀取所選圖片")
                        return@runOnUiThread
                    }
                    ReceiptBackgroundWorker.enqueueReceipt(
                        context = this,
                        encodedBase64 = encoded,
                        splitDetails = splitDetails,
                        fallbackDate = fallbackDate
                    )
                    Toast.makeText(
                        this,
                        "已送出 AI 背景分析並入帳，完成後將通知您",
                        Toast.LENGTH_SHORT
                    ).show()
                    animateOutAndFinish()
                }
            } catch (t: Throwable) {
                runOnUiThread {
                    setBusyState(false)
                    showError("圖片讀取異常：${t.message ?: "請重試"}")
                }
            }
        }
    }

    private fun encodeResizedJpegBase64(uri: Uri): String? {
        return try {
            val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val w = info.size.width
                    val h = info.size.height
                    val maxSide = 1280
                    if (w > maxSide || h > maxSide) {
                        val scale = maxSide.toFloat() / maxOf(w, h).toFloat()
                        decoder.setTargetSize(
                            (w * scale).toInt().coerceAtLeast(1),
                            (h * scale).toInt().coerceAtLeast(1)
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                val maxSide = 1280
                var sampleSize = 1
                val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                while (maxDim / sampleSize > maxSide) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                } ?: return null
            }

            val baos = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            bitmap.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        } catch (_: Throwable) {
            null
        }
    }

    private fun handleQuickParse() {
        if (isSubmitting) return
        val raw = etQuickInput.text.toString()
        val parsed = LedgerLogic.parseQuickInput(raw)
        if (!parsed.ok) {
            showError(parsed.errorMessage)
            return
        }
        showError(null)

        if (parsed.entries.size == 1) {
            val entry = parsed.entries[0]
            selectedDate = entry.date
            tvDate.text = selectedDate
            if (flowType != entry.flowType) {
                flowType = entry.flowType
                updateFlowSwitchUi(animate = true)
            }
            selectedCategory = entry.category
            rebuildCategoryGrid()
            etItemName.setText(entry.itemName)
            etAmount.setText(LedgerLogic.formatAmountText(entry.amount))
            etSubCategory.setText(entry.subCategory)
            Toast.makeText(this, "已解析填入表單，可確認寫入", Toast.LENGTH_SHORT).show()
            return
        }

        // Multiple entries: direct batch write
        if (!LedgerPrefs.isConfigured(this)) {
            showError("請先至「日常記帳本」App 設定 Web App 網址與 API Token")
            return
        }

        setBusyState(true, "快打批次入帳中…")
        val webAppUrl = LedgerPrefs.getWebAppUrl(this)
        val token = LedgerPrefs.getApiToken(this)

        executor.execute {
            val res = LedgerApiClient.postBatchWithFallback(webAppUrl, token, parsed.entries)
            runOnUiThread {
                setBusyState(false)
                if (res.ok) {
                    RecentLedgerStore.addEntries(this, "快打", parsed.entries)
                    etQuickInput.setText("")
                    Toast.makeText(
                        this,
                        "快打已入帳 ${parsed.entries.size} 筆",
                        Toast.LENGTH_SHORT
                    ).show()
                    animateOutAndFinish()
                } else {
                    showError(res.message)
                }
            }
        }
    }

    private fun animateOutAndFinish() {
        if (isClosing) return
        isClosing = true
        glassCard.animate()
            .alpha(0f)
            .scaleX(0.92f)
            .scaleY(0.92f)
            .setDuration(160L)
            .setInterpolator(AccelerateInterpolator())
            .start()
        rootOverlay.animate()
            .alpha(0f)
            .setDuration(160L)
            .withEndAction {
                finish()
                @Suppress("DEPRECATION")
                overridePendingTransition(0, 0)
            }
            .start()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!isSubmitting) animateOutAndFinish()
    }

    private fun updateFlowSwitchUi(animate: Boolean) {
        val density = resources.displayMetrics.density
        val targetX = if (flowType == "支出") 0f else 47f * density
        val thumbColor = if (flowType == "支出") Color.parseColor("#A86C72") else Color.parseColor("#5B8270")

        flowSwitchThumb.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 13f * density
            setColor(thumbColor)
        }

        if (animate) {
            flowSwitchThumb.animate()
                .translationX(targetX)
                .setDuration(240L)
                .setInterpolator(OvershootInterpolator(1.3f))
                .start()
        } else {
            flowSwitchThumb.translationX = targetX
        }

        if (flowType == "支出") {
            tvFlowExpense.setTextColor(Color.WHITE)
            tvFlowIncome.setTextColor(Color.parseColor("#475569"))
        } else {
            tvFlowExpense.setTextColor(Color.parseColor("#475569"))
            tvFlowIncome.setTextColor(Color.WHITE)
        }
    }

    private fun rebuildCategoryGrid() {
        val list = if (flowType == "支出") LedgerLogic.EXPENSE_CATEGORIES else LedgerLogic.INCOME_CATEGORIES
        if (!list.contains(selectedCategory)) {
            selectedCategory = list.first()
        }
        gridCategories.removeAllViews()
        categoryViews.clear()

        val density = resources.displayMetrics.density
        val gap = (4 * density).toInt()
        val heightPx = (36 * density).toInt()

        list.forEachIndexed { index, cat ->
            val tv = TextView(this).apply {
                text = cat
                textSize = 13f
                gravity = Gravity.CENTER
                setOnClickListener {
                    selectedCategory = cat
                    refreshCategorySelection()
                    updateSubCategoryHint()
                }
                DropletPressHelper.attach(this)
            }
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = heightPx
                columnSpec = GridLayout.spec(index % 4, 1f)
                rowSpec = GridLayout.spec(index / 4)
                setMargins(
                    if (index % 4 == 0) 0 else gap,
                    gap,
                    if (index % 4 == 3) 0 else gap,
                    gap
                )
            }
            gridCategories.addView(tv, params)
            categoryViews.add(cat to tv)
        }
        refreshCategorySelection()
        updateSubCategoryHint()
    }

    private fun refreshCategorySelection() {
        categoryViews.forEach { (cat, tv) ->
            if (cat == selectedCategory) {
                tv.setBackgroundResource(R.drawable.bg_liquid_chip_selected)
                tv.setTextColor(Color.WHITE)
                tv.paint.isFakeBoldText = true
            } else {
                tv.setBackgroundResource(R.drawable.bg_liquid_chip_normal)
                tv.setTextColor(Color.parseColor("#1E293B"))
                tv.paint.isFakeBoldText = false
            }
        }
    }

    private fun updateSubCategoryHint() {
        etSubCategory.hint = if (flowType == "支出" && selectedCategory == "食物") {
            "小類（選填；留空自動填早/午/晚/點心）"
        } else {
            "小類（選填）"
        }
    }

    private fun openLiquidDatePicker() {
        val current = runCatching { LocalDate.parse(selectedDate) }
            .getOrElse { LocalDate.now(LedgerLogic.TAIPEI_ZONE) }
        LiquidDatePickerDialog(this, current) { chosen ->
            selectedDate = chosen.toString()
            tvDate.text = selectedDate
        }.show()
    }

    private fun showError(msg: String?) {
        if (msg.isNullOrBlank()) {
            tvError.visibility = View.GONE
            tvError.text = ""
        } else {
            tvError.visibility = View.VISIBLE
            tvError.setTextColor(Color.parseColor("#A86C72"))
            tvError.text = msg
        }
    }

    private fun setBusyState(busy: Boolean, statusText: String? = null) {
        isSubmitting = busy
        btnSubmit.isEnabled = !busy
        btnSaveAndNew.isEnabled = !busy
        btnScanReceipt.isEnabled = !busy
        btnQuickParse.isEnabled = !busy
        if (busy && !statusText.isNullOrBlank()) {
            tvError.visibility = View.VISIBLE
            tvError.setTextColor(Color.parseColor("#475569"))
            tvError.text = statusText
        } else if (!busy) {
            btnSubmit.text = "寫入帳本"
            btnSaveAndNew.text = "再建一筆"
            if (tvError.currentTextColor == Color.parseColor("#475569")) {
                showError(null)
            }
        }
    }

    private fun submitEntry(keepOpen: Boolean) {
        if (isSubmitting) return
        if (!LedgerPrefs.isConfigured(this)) {
            showError("請先至「日常記帳本」App 設定 Web App 網址與 API Token")
            return
        }

        val itemName = etItemName.text.toString()
        val amountText = etAmount.text.toString()
        val subCat = etSubCategory.text.toString()

        val validation = LedgerLogic.validateEntry(
            dateText = selectedDate,
            category = selectedCategory,
            itemName = itemName,
            amountText = amountText
        )
        if (!validation.valid) {
            showError(validation.errorMessage)
            return
        }

        showError(null)
        setBusyState(true)
        if (keepOpen) {
            btnSaveAndNew.text = "寫入中…"
        } else {
            btnSubmit.text = "寫入中…"
        }

        val webAppUrl = LedgerPrefs.getWebAppUrl(this)
        val cleanItem = itemName.trim()
        val cleanSub = subCat.trim()
        val sourceLabel = if (etQuickInput.text.toString().isNotBlank()) "快打" else "手key"
        val entry = LedgerLogic.ParsedEntry(
            date = validation.normalizedDate,
            flowType = flowType,
            category = selectedCategory,
            subCategory = cleanSub,
            itemName = cleanItem,
            amount = validation.amountValue
        )
        val payload = LedgerLogic.buildPayloadJson(
            token = LedgerPrefs.getApiToken(this),
            date = entry.date,
            flowType = entry.flowType,
            category = entry.category,
            subCategory = entry.subCategory,
            itemName = entry.itemName,
            amount = entry.amount
        )

        executor.execute {
            val result = LedgerApiClient.postEntry(webAppUrl, payload)
            runOnUiThread {
                setBusyState(false)
                if (result.ok) {
                    RecentLedgerStore.addEntries(this, sourceLabel, listOf(entry))
                    sessionSavedCount++
                    if (keepOpen) {
                        etItemName.setText("")
                        etAmount.setText("")
                        etSubCategory.setText("")
                        etQuickInput.setText("")
                        etItemName.requestFocus()
                        Toast.makeText(
                            this,
                            "已記第 $sessionSavedCount 筆：${entry.category}、$cleanItem、${LedgerLogic.formatAmountText(entry.amount)}元",
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            this,
                            "記好了：${entry.date}、${entry.category}、$cleanItem、${LedgerLogic.formatAmountText(entry.amount)}元",
                            Toast.LENGTH_SHORT
                        ).show()
                        animateOutAndFinish()
                    }
                } else {
                    showError(result.message)
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }
}
