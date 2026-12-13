package com.bard0228.dailyledger

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.AccelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.google.android.material.button.MaterialButton
import java.time.LocalDate
import java.util.concurrent.Executors

class QuickEntryActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private var flowType = "支出"
    private var selectedCategory = "食物"
    private var selectedDate = ""
    private var isSubmitting = false
    private var isClosing = false

    private lateinit var rootOverlay: FrameLayout
    private lateinit var scrollContainer: ScrollView
    private lateinit var glassCard: View
    private lateinit var flowSwitchTrack: FrameLayout
    private lateinit var flowSwitchThumb: View
    private lateinit var tvFlowExpense: TextView
    private lateinit var tvFlowIncome: TextView
    private lateinit var tvDate: TextView
    private lateinit var gridCategories: GridLayout
    private lateinit var etItemName: EditText
    private lateinit var etAmount: EditText
    private lateinit var etSubCategory: EditText
    private lateinit var tvError: TextView
    private lateinit var btnSubmit: MaterialButton

    private val categoryViews = mutableListOf<Pair<String, TextView>>()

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
        flowSwitchTrack = findViewById(R.id.flowSwitchTrack)
        flowSwitchThumb = findViewById(R.id.flowSwitchThumb)
        tvFlowExpense = findViewById(R.id.tvFlowExpense)
        tvFlowIncome = findViewById(R.id.tvFlowIncome)
        tvDate = findViewById(R.id.tvDate)
        gridCategories = findViewById(R.id.gridCategories)
        etItemName = findViewById(R.id.etItemName)
        etAmount = findViewById(R.id.etAmount)
        etSubCategory = findViewById(R.id.etSubCategory)
        tvError = findViewById(R.id.tvError)
        btnSubmit = findViewById(R.id.btnSubmit)

        // Ensure no EditText auto-focuses on launch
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

            // Scroll visually without stealing focus from user's tapped EditText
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

        DropletPressHelper.attach(flowSwitchTrack)
        DropletPressHelper.attach(btnClose)
        DropletPressHelper.attach(tvDate)
        DropletPressHelper.attach(btnToday)
        DropletPressHelper.attach(btnYesterday)
        DropletPressHelper.attach(btnSubmit)

        updateFlowSwitchUi(animate = false)
        rebuildCategoryGrid()

        btnSubmit.setOnClickListener { submitEntry() }

        // Delay entrance slightly so Quick Settings shade finishes collapsing first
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
        val targetX = if (flowType == "支出") 0f else 53f * density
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
        val heightPx = (38 * density).toInt()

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
            tvError.text = msg
        }
    }

    private fun submitEntry() {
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
        isSubmitting = true
        btnSubmit.isEnabled = false
        btnSubmit.text = "寫入中…"

        val webAppUrl = LedgerPrefs.getWebAppUrl(this)
        val payload = LedgerLogic.buildPayloadJson(
            token = LedgerPrefs.getApiToken(this),
            date = validation.normalizedDate,
            flowType = flowType,
            category = selectedCategory,
            subCategory = subCat,
            itemName = itemName,
            amount = validation.amountValue
        )

        executor.execute {
            val result = LedgerApiClient.postEntry(webAppUrl, payload)
            runOnUiThread {
                isSubmitting = false
                btnSubmit.isEnabled = true
                btnSubmit.text = "寫入雲端帳本"
                if (result.ok) {
                    Toast.makeText(
                        this,
                        "記好了：${validation.normalizedDate}、$selectedCategory、${itemName.trim()}、${amountText.trim()}元",
                        Toast.LENGTH_SHORT
                    ).show()
                    animateOutAndFinish()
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
