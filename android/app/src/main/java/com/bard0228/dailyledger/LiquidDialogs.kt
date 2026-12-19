package com.bard0228.dailyledger

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.time.LocalDate

private fun attachLiquidDialogMotion(dialog: Dialog, card: View, density: Float) {
    dialog.window?.let { w ->
        w.setLayout(
            (dialog.context.resources.displayMetrics.widthPixels - (32 * density).toInt()),
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            val lp = w.attributes
            lp.blurBehindRadius = 52
            w.attributes = lp
        }
    }
    card.alpha = 0f
    card.scaleX = 0.92f
    card.scaleY = 0.92f
    card.translationY = -10f * density
    dialog.setOnShowListener {
        card.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .translationY(0f)
            .setDuration(260L)
            .setInterpolator(OvershootInterpolator(1.25f))
            .start()
    }
}

private fun makeGlassButton(
    context: Context,
    label: String,
    bgColorHex: String,
    textColorHex: String,
    heightDp: Int = 44
): TextView {
    val density = context.resources.displayMetrics.density
    return TextView(context).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        paint.isFakeBoldText = true
        setTextColor(Color.parseColor(textColorHex))
        background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = 15f * density
            setColor(Color.parseColor(bgColorHex))
        }
        layoutParams = LinearLayout.LayoutParams(0, (heightDp * density).toInt(), 1f)
        DropletPressHelper.attach(this)
    }
}

class LiquidReceiptDialog(
    context: Context,
    initialSplitDetails: Boolean,
    private val onModeChanged: (Boolean) -> Unit,
    private val onCamera: () -> Unit,
    private val onGallery: () -> Unit
) : Dialog(context) {

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0.32f)

        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        var splitDetails = initialSplitDetails

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_liquid_glass_card)
            setPadding(dp(20), dp(20), dp(20), dp(18))
            elevation = dp(14).toFloat()
        }

        val tvTitle = TextView(context).apply {
            text = "AI入帳"
            textSize = 18f
            setTextColor(Color.parseColor("#1E293B"))
            paint.isFakeBoldText = true
        }
        card.addView(tvTitle)

        val tvSubtitle = TextView(context).apply {
            text = "紀錄方式"
            textSize = 13f
            setTextColor(Color.parseColor("#475569"))
            paint.isFakeBoldText = true
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(14)
            layoutParams = lp
        }
        card.addView(tvSubtitle)

        val modeRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(8)
            layoutParams = lp
        }

        val chipSplit = TextView(context).apply {
            text = "拆明細"
            textSize = 14f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
            DropletPressHelper.attach(this)
        }
        val chipTotal = TextView(context).apply {
            text = "記總額"
            textSize = 14f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            val lp = LinearLayout.LayoutParams(0, dp(44), 1f)
            lp.marginStart = dp(8)
            layoutParams = lp
            DropletPressHelper.attach(this)
        }

        fun refreshChips() {
            if (splitDetails) {
                chipSplit.setBackgroundResource(R.drawable.bg_liquid_chip_selected)
                chipSplit.setTextColor(Color.WHITE)
                chipTotal.setBackgroundResource(R.drawable.bg_liquid_chip_normal)
                chipTotal.setTextColor(Color.parseColor("#1E293B"))
            } else {
                chipSplit.setBackgroundResource(R.drawable.bg_liquid_chip_normal)
                chipSplit.setTextColor(Color.parseColor("#1E293B"))
                chipTotal.setBackgroundResource(R.drawable.bg_liquid_chip_selected)
                chipTotal.setTextColor(Color.WHITE)
            }
        }
        refreshChips()

        chipSplit.setOnClickListener {
            splitDetails = true
            onModeChanged(true)
            refreshChips()
        }
        chipTotal.setOnClickListener {
            splitDetails = false
            onModeChanged(false)
            refreshChips()
        }

        modeRow.addView(chipSplit)
        modeRow.addView(chipTotal)
        card.addView(modeRow)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(18)
            layoutParams = lp
        }

        // Order: 取消 (swapped with 相機拍照), 從相簿選圖, 相機拍照
        val btnCancel = makeGlassButton(context, "取消", "#E2E8F0", "#475569").apply {
            setOnClickListener { dismiss() }
        }
        val btnGallery = makeGlassButton(context, "從相簿選圖", "#D9E2EC", "#1E293B").apply {
            val lp = layoutParams as LinearLayout.LayoutParams
            lp.marginStart = dp(8)
            lp.weight = 1.25f
            layoutParams = lp
            setOnClickListener {
                dismiss()
                onGallery()
            }
        }
        val btnCamera = makeGlassButton(context, "相機拍照", "#62768C", "#FFFFFF").apply {
            val lp = layoutParams as LinearLayout.LayoutParams
            lp.marginStart = dp(8)
            lp.weight = 1.15f
            layoutParams = lp
            setOnClickListener {
                dismiss()
                onCamera()
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnGallery)
        btnRow.addView(btnCamera)
        card.addView(btnRow)

        setContentView(card)
        attachLiquidDialogMotion(this, card, density)
    }
}

class LiquidDeleteRecordDialog(
    context: Context,
    record: LedgerLogic.LocalLedgerRecord,
    private val onDeleteLocalOnly: () -> Unit,
    private val onDeleteCloudAndLocal: () -> Unit
) : Dialog(context) {

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0.32f)

        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        val snap = record.snapshot

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_liquid_glass_card)
            setPadding(dp(20), dp(20), dp(20), dp(18))
            elevation = dp(14).toFloat()
        }

        card.addView(TextView(context).apply {
            text = "刪除記帳紀錄"
            textSize = 18f
            setTextColor(Color.parseColor("#1E293B"))
            paint.isFakeBoldText = true
        })

        val summaryBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_liquid_input)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(12)
            layoutParams = lp
        }
        val subText = if (snap.subCategory.isNotEmpty()) "/${snap.subCategory}" else ""
        summaryBox.addView(TextView(context).apply {
            text = "${snap.date} · ${snap.category}$subText"
            textSize = 12f
            setTextColor(Color.parseColor("#64748B"))
        })
        summaryBox.addView(TextView(context).apply {
            text = "${snap.itemName}  ${LedgerLogic.formatAmountText(snap.amount)}元"
            textSize = 15f
            setTextColor(Color.parseColor("#1E293B"))
            paint.isFakeBoldText = true
            fontFeatureSettings = "tnum"
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(4)
            layoutParams = lp
        })
        card.addView(summaryBox)

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(16)
            layoutParams = lp
        }

        val btnCancel = makeGlassButton(context, "取消", "#E2E8F0", "#475569").apply {
            setOnClickListener { dismiss() }
        }
        val btnLocal = makeGlassButton(context, "本機刪除", "#D9E2EC", "#1E293B").apply {
            val lp = layoutParams as LinearLayout.LayoutParams
            lp.marginStart = dp(8)
            lp.weight = 1.15f
            layoutParams = lp
            setOnClickListener {
                dismiss()
                onDeleteLocalOnly()
            }
        }
        val btnCloud = makeGlassButton(context, "同步刪除", "#A86C72", "#FFFFFF").apply {
            val lp = layoutParams as LinearLayout.LayoutParams
            lp.marginStart = dp(8)
            lp.weight = 1.15f
            layoutParams = lp
            setOnClickListener {
                dismiss()
                onDeleteCloudAndLocal()
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnLocal)
        btnRow.addView(btnCloud)
        card.addView(btnRow)

        setContentView(card)
        attachLiquidDialogMotion(this, card, density)
    }
}

class LiquidEditRecordDialog(
    context: Context,
    record: LedgerLogic.LocalLedgerRecord,
    private val onConfirm: (LedgerLogic.ParsedEntry) -> Unit
) : Dialog(context) {

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0.32f)

        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()
        val snap = record.snapshot

        var flowType = snap.flowType
        var selectedCategory = snap.category
        var selectedDate = snap.date

        val scroll = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
        }

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_liquid_glass_card)
            setPadding(dp(18), dp(18), dp(18), dp(16))
            elevation = dp(14).toFloat()
        }

        // Header: Title + Segmented Switch (支出 / 收入)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        header.addView(TextView(context).apply {
            text = "編輯並同步雲端"
            textSize = 17f
            setTextColor(Color.parseColor("#1E293B"))
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })

        val switchTrack = FrameLayout(context).apply {
            setBackgroundResource(R.drawable.bg_liquid_input)
            setPadding(dp(3), dp(3), dp(3), dp(3))
            layoutParams = LinearLayout.LayoutParams(dp(106), dp(36))
            DropletPressHelper.attach(this)
        }
        val switchThumb = View(context).apply {
            layoutParams = FrameLayout.LayoutParams(dp(50), ViewGroup.LayoutParams.MATCH_PARENT)
        }
        val tvExpense = TextView(context).apply {
            text = "支出"
            textSize = 12f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val tvIncome = TextView(context).apply {
            text = "收入"
            textSize = 12f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }
        val switchLabels = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            addView(tvExpense)
            addView(tvIncome)
        }
        switchTrack.addView(switchThumb)
        switchTrack.addView(switchLabels)
        header.addView(switchTrack)
        card.addView(header)

        // Date Picker Row
        val tvDate = TextView(context).apply {
            text = selectedDate
            textSize = 14f
            paint.isFakeBoldText = true
            fontFeatureSettings = "tnum"
            gravity = Gravity.CENTER_VERTICAL
            setTextColor(Color.parseColor("#1E293B"))
            setBackgroundResource(R.drawable.bg_liquid_input)
            setPadding(dp(14), 0, dp(14), 0)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))
            lp.topMargin = dp(12)
            layoutParams = lp
            DropletPressHelper.attach(this)
            setOnClickListener {
                val initDate = runCatching { LocalDate.parse(selectedDate) }
                    .getOrElse { LocalDate.now(LedgerLogic.TAIPEI_ZONE) }
                LiquidDatePickerDialog(context, initDate) { chosen ->
                    selectedDate = chosen.toString()
                    text = selectedDate
                }.show()
            }
        }
        card.addView(tvDate)

        // 1. 大類
        card.addView(TextView(context).apply {
            text = "大類"
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
            paint.isFakeBoldText = true
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(10)
            layoutParams = lp
        })

        val gridCats = GridLayout(context).apply {
            columnCount = 4
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(6)
            layoutParams = lp
        }
        card.addView(gridCats)

        val catViews = mutableListOf<Pair<String, TextView>>()
        fun refreshCatStyles() {
            catViews.forEach { (cat, tv) ->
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

        fun rebuildCats() {
            val list = if (flowType == "收入") LedgerLogic.INCOME_CATEGORIES else LedgerLogic.EXPENSE_CATEGORIES
            if (!list.contains(selectedCategory)) {
                selectedCategory = list.first()
            }
            gridCats.removeAllViews()
            catViews.clear()
            val gap = dp(4)
            list.forEachIndexed { index, cat ->
                val tv = TextView(context).apply {
                    text = cat
                    textSize = 13f
                    gravity = Gravity.CENTER
                    setOnClickListener {
                        selectedCategory = cat
                        refreshCatStyles()
                    }
                    DropletPressHelper.attach(this)
                }
                val params = GridLayout.LayoutParams().apply {
                    width = 0
                    height = dp(36)
                    columnSpec = GridLayout.spec(index % 4, 1f)
                    rowSpec = GridLayout.spec(index / 4)
                    setMargins(
                        if (index % 4 == 0) 0 else gap,
                        gap,
                        if (index % 4 == 3) 0 else gap,
                        gap
                    )
                }
                gridCats.addView(tv, params)
                catViews.add(cat to tv)
            }
            refreshCatStyles()
        }

        fun updateSwitchUi(animate: Boolean) {
            val targetX = if (flowType == "支出") 0f else dp(50).toFloat()
            val thumbColor = if (flowType == "支出") Color.parseColor("#A86C72") else Color.parseColor("#5B8270")
            switchThumb.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 13f * density
                setColor(thumbColor)
            }
            if (animate) {
                switchThumb.animate().translationX(targetX).setDuration(220L)
                    .setInterpolator(OvershootInterpolator(1.25f)).start()
            } else {
                switchThumb.translationX = targetX
            }
            if (flowType == "支出") {
                tvExpense.setTextColor(Color.WHITE)
                tvIncome.setTextColor(Color.parseColor("#475569"))
            } else {
                tvExpense.setTextColor(Color.parseColor("#475569"))
                tvIncome.setTextColor(Color.WHITE)
            }
        }

        switchTrack.setOnClickListener {
            flowType = if (flowType == "支出") "收入" else "支出"
            updateSwitchUi(true)
            rebuildCats()
        }
        updateSwitchUi(false)
        rebuildCats()

        // 2. 品名
        val etName = EditText(context).apply {
            hint = "品名"
            setText(snap.itemName)
            textSize = 15f
            setTextColor(Color.parseColor("#1E293B"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            setBackgroundResource(R.drawable.bg_liquid_input)
            setPadding(dp(14), 0, dp(14), 0)
            maxLines = 1
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
            lp.topMargin = dp(10)
            layoutParams = lp
        }
        card.addView(etName)

        // 3. 金額
        val etAmount = EditText(context).apply {
            hint = "金額"
            setText(LedgerLogic.formatAmountText(snap.amount))
            textSize = 15f
            fontFeatureSettings = "tnum"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setTextColor(Color.parseColor("#1E293B"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            setBackgroundResource(R.drawable.bg_liquid_input)
            setPadding(dp(14), 0, dp(14), 0)
            maxLines = 1
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(44))
            lp.topMargin = dp(8)
            layoutParams = lp
        }
        card.addView(etAmount)

        // 4. 小類
        val etSub = EditText(context).apply {
            hint = "小類（選填）"
            setText(snap.subCategory)
            textSize = 13f
            setTextColor(Color.parseColor("#1E293B"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            setBackgroundResource(R.drawable.bg_liquid_input)
            setPadding(dp(14), 0, dp(14), 0)
            maxLines = 1
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(40))
            lp.topMargin = dp(8)
            layoutParams = lp
        }
        card.addView(etSub)

        // Footer: 取消 + 同步更新雲端
        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = dp(16)
            layoutParams = lp
        }

        val btnCancel = makeGlassButton(context, "取消", "#E2E8F0", "#475569", 46).apply {
            setOnClickListener { dismiss() }
        }
        val btnSave = makeGlassButton(context, "同步更新雲端", "#62768C", "#FFFFFF", 46).apply {
            val lp = layoutParams as LinearLayout.LayoutParams
            lp.marginStart = dp(8)
            lp.weight = 1.4f
            layoutParams = lp
            setOnClickListener {
                val nameVal = etName.text.toString().trim()
                val amtText = etAmount.text.toString().trim()
                val subVal = etSub.text.toString().trim()
                val validation = LedgerLogic.validateEntry(selectedDate, selectedCategory, nameVal, amtText)
                if (!validation.valid) {
                    Toast.makeText(context, validation.errorMessage, Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                dismiss()
                onConfirm(
                    LedgerLogic.ParsedEntry(
                        date = validation.normalizedDate,
                        flowType = flowType,
                        category = selectedCategory,
                        subCategory = subVal,
                        itemName = nameVal,
                        amount = validation.amountValue
                    )
                )
            }
        }

        btnRow.addView(btnCancel)
        btnRow.addView(btnSave)
        card.addView(btnRow)

        scroll.addView(card)
        setContentView(scroll)
        attachLiquidDialogMotion(this, card, density)
    }
}
