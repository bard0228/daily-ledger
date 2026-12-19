package com.bard0228.dailyledger

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.view.animation.OvershootInterpolator
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

class LiquidDatePickerDialog(
    context: Context,
    initialDate: LocalDate,
    private val onDateSelected: (LocalDate) -> Unit
) : Dialog(context) {

    private var currentMonth: YearMonth = YearMonth.from(initialDate)
    private var selectedDate: LocalDate = initialDate

    private lateinit var tvMonthTitle: TextView
    private lateinit var gridDays: GridLayout

    init {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        window?.setDimAmount(0.32f)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            window?.let { w ->
                w.addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                val lp = w.attributes
                lp.blurBehindRadius = 52
                w.attributes = lp
            }
        }

        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_liquid_glass_card)
            setPadding(dp(18), dp(18), dp(18), dp(16))
            elevation = dp(12).toFloat()
        }

        // Header row: <   2026年12月   >
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val btnPrev = createNavButton("<", dp(36)) {
            currentMonth = currentMonth.minusMonths(1)
            renderCalendar()
        }
        val btnNext = createNavButton(">", dp(36)) {
            currentMonth = currentMonth.plusMonths(1)
            renderCalendar()
        }
        tvMonthTitle = TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            gravity = Gravity.CENTER
            textSize = 16f
            setTextColor(Color.parseColor("#1E293B"))
            paint.isFakeBoldText = true
            fontFeatureSettings = "tnum"
        }

        header.addView(btnPrev)
        header.addView(tvMonthTitle)
        header.addView(btnNext)
        root.addView(header)

        // Weekday row
        val weekRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(6))
        }
        listOf("日", "一", "二", "三", "四", "五", "六").forEach { w ->
            val tv = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                gravity = Gravity.CENTER
                text = w
                textSize = 12f
                setTextColor(Color.parseColor("#64748B"))
            }
            weekRow.addView(tv)
        }
        root.addView(weekRow)

        // Calendar grid (7 columns)
        gridDays = GridLayout(context).apply {
            columnCount = 7
            rowCount = 6
        }
        root.addView(gridDays, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        // Footer quick actions
        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            setPadding(0, dp(12), 0, 0)
        }
        val btnCancel = TextView(context).apply {
            text = "取消"
            textSize = 14f
            setTextColor(Color.parseColor("#64748B"))
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener { dismiss() }
            DropletPressHelper.attach(this)
        }
        val btnToday = TextView(context).apply {
            text = "今天"
            textSize = 14f
            setTextColor(Color.parseColor("#62768C"))
            paint.isFakeBoldText = true
            setPadding(dp(14), dp(8), dp(14), dp(8))
            setOnClickListener {
                val today = LocalDate.now(LedgerLogic.TAIPEI_ZONE)
                onDateSelected(today)
                dismiss()
            }
            DropletPressHelper.attach(this)
        }
        footer.addView(btnCancel)
        footer.addView(btnToday)
        root.addView(footer)

        setContentView(root)
        window?.setLayout(dp(336), ViewGroup.LayoutParams.WRAP_CONTENT)

        renderCalendar()

        root.scaleX = 0.92f
        root.scaleY = 0.92f
        root.alpha = 0f
        root.animate()
            .scaleX(1f)
            .scaleY(1f)
            .alpha(1f)
            .setDuration(240L)
            .setInterpolator(OvershootInterpolator(1.4f))
            .start()
    }

    private fun createNavButton(label: String, sizePx: Int, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx)
            gravity = Gravity.CENTER
            text = label
            textSize = 16f
            setTextColor(Color.parseColor("#475569"))
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#99FFFFFF"))
            }
            setOnClickListener { onClick() }
            DropletPressHelper.attach(this)
        }
    }

    private fun renderCalendar() {
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        tvMonthTitle.text = currentMonth.format(DateTimeFormatter.ofPattern("yyyy 年 MM 月"))
        gridDays.removeAllViews()

        val firstDay = currentMonth.atDay(1)
        val startOffset = firstDay.dayOfWeek.value % 7 // Sunday = 0
        val daysInMonth = currentMonth.lengthOfMonth()
        val today = LocalDate.now(LedgerLogic.TAIPEI_ZONE)

        for (cell in 0 until 42) {
            val dayNum = cell - startOffset + 1
            val params = GridLayout.LayoutParams().apply {
                width = 0
                height = dp(38)
                columnSpec = GridLayout.spec(cell % 7, 1f)
                rowSpec = GridLayout.spec(cell / 7)
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }

            if (dayNum !in 1..daysInMonth) {
                val spacer = TextView(context)
                gridDays.addView(spacer, params)
                continue
            }

            val date = currentMonth.atDay(dayNum)
            val isSelected = date == selectedDate
            val isToday = date == today

            val tv = TextView(context).apply {
                gravity = Gravity.CENTER
                text = dayNum.toString()
                textSize = 13f
                fontFeatureSettings = "tnum"
                if (isSelected) {
                    setTextColor(Color.WHITE)
                    paint.isFakeBoldText = true
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(Color.parseColor("#62768C"))
                    }
                } else {
                    setTextColor(
                        if (isToday) Color.parseColor("#5B8270") else Color.parseColor("#1E293B")
                    )
                    paint.isFakeBoldText = isToday
                    background = if (isToday) {
                        GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setStroke(dp(1), Color.parseColor("#5B8270"))
                            setColor(Color.parseColor("#145B8270"))
                        }
                    } else null
                }
                setOnClickListener {
                    onDateSelected(date)
                    dismiss()
                }
                DropletPressHelper.attach(this)
            }
            gridDays.addView(tv, params)
        }
    }
}
