package com.bard0228.dailyledger

import android.app.DatePickerDialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import java.time.LocalDate
import java.util.concurrent.Executors

class QuickEntryActivity : AppCompatActivity() {

    private val executor = Executors.newSingleThreadExecutor()
    private var flowType = "支出"
    private var selectedCategory = "食物"
    private var selectedDate = ""
    private var isSubmitting = false

    private lateinit var btnFlowToggle: MaterialButton
    private lateinit var tvDate: TextView
    private lateinit var chipGroupCategory: ChipGroup
    private lateinit var etItemName: EditText
    private lateinit var etAmount: EditText
    private lateinit var etSubCategory: EditText
    private lateinit var tvError: TextView
    private lateinit var btnSubmit: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quick_entry)

        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )

        btnFlowToggle = findViewById(R.id.btnFlowToggle)
        tvDate = findViewById(R.id.tvDate)
        chipGroupCategory = findViewById(R.id.chipGroupCategory)
        etItemName = findViewById(R.id.etItemName)
        etAmount = findViewById(R.id.etAmount)
        etSubCategory = findViewById(R.id.etSubCategory)
        tvError = findViewById(R.id.tvError)
        btnSubmit = findViewById(R.id.btnSubmit)

        selectedDate = LedgerLogic.todayTaipei()
        tvDate.text = selectedDate

        findViewById<View>(R.id.rootOverlay).setOnClickListener {
            if (!isSubmitting) finish()
        }
        findViewById<ImageButton>(R.id.btnClose).setOnClickListener {
            if (!isSubmitting) finish()
        }

        findViewById<MaterialButton>(R.id.btnToday).setOnClickListener {
            selectedDate = LedgerLogic.todayTaipei()
            tvDate.text = selectedDate
        }
        findViewById<MaterialButton>(R.id.btnYesterday).setOnClickListener {
            selectedDate = LedgerLogic.yesterdayTaipei()
            tvDate.text = selectedDate
        }
        tvDate.setOnClickListener { openDatePicker() }

        btnFlowToggle.setOnClickListener {
            flowType = if (flowType == "支出") "收入" else "支出"
            updateFlowButtonUi()
            rebuildCategoryChips()
        }

        updateFlowButtonUi()
        rebuildCategoryChips()

        btnSubmit.setOnClickListener { submitEntry() }
        etItemName.requestFocus()
    }

    private fun updateFlowButtonUi() {
        btnFlowToggle.text = flowType
        if (flowType == "支出") {
            btnFlowToggle.setTextColor(Color.parseColor("#B91C1C"))
            btnFlowToggle.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1FB91C1C"))
        } else {
            btnFlowToggle.setTextColor(Color.parseColor("#15803D"))
            btnFlowToggle.backgroundTintList = ColorStateList.valueOf(Color.parseColor("#1F15803D"))
        }
    }

    private fun rebuildCategoryChips() {
        val list = if (flowType == "支出") LedgerLogic.EXPENSE_CATEGORIES else LedgerLogic.INCOME_CATEGORIES
        if (!list.contains(selectedCategory)) {
            selectedCategory = list.first()
        }
        chipGroupCategory.removeAllViews()
        list.forEach { cat ->
            val chip = Chip(this).apply {
                text = cat
                isCheckable = true
                isChecked = (cat == selectedCategory)
                textSize = 13f
                chipCornerRadius = 18f
                chipStrokeWidth = 1.5f
                chipStrokeColor = ColorStateList.valueOf(Color.parseColor("#CBD5E1"))
                chipBackgroundColor = ColorStateList(
                    arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                    intArrayOf(Color.parseColor("#2563EB"), Color.parseColor("#CCFFFFFF"))
                )
                setTextColor(
                    ColorStateList(
                        arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                        intArrayOf(Color.WHITE, Color.parseColor("#0B1220"))
                    )
                )
                setOnClickListener {
                    selectedCategory = cat
                    updateSubCategoryHint()
                }
            }
            chipGroupCategory.addView(chip)
        }
        updateSubCategoryHint()
    }

    private fun updateSubCategoryHint() {
        etSubCategory.hint = if (flowType == "支出" && selectedCategory == "食物") {
            "小類（選填；留空自動依時段填早/午/晚/點心）"
        } else {
            "小類（選填）"
        }
    }

    private fun openDatePicker() {
        val current = runCatching { LocalDate.parse(selectedDate) }
            .getOrElse { LocalDate.now(LedgerLogic.TAIPEI_ZONE) }
        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                selectedDate = String.format("%04d-%02d-%02d", year, month + 1, dayOfMonth)
                tvDate.text = selectedDate
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth
        ).show()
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
                    finish()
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
