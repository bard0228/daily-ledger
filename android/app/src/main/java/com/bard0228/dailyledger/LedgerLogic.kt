package com.bard0228.dailyledger

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object LedgerLogic {
    val TAIPEI_ZONE: ZoneId = ZoneId.of("Asia/Taipei")
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    val EXPENSE_CATEGORIES = listOf(
        "食物", "交通", "治裝", "娛樂",
        "寵物", "生活", "禮物", "繳費",
        "訂閱", "購物", "醫療", "其他"
    )

    val INCOME_CATEGORIES = listOf(
        "薪資", "獎金", "投資", "其他"
    )

    fun todayTaipei(nowMillis: Long = System.currentTimeMillis()): String {
        return Instant.ofEpochMilli(nowMillis).atZone(TAIPEI_ZONE).toLocalDate().format(DATE_FMT)
    }

    fun yesterdayTaipei(nowMillis: Long = System.currentTimeMillis()): String {
        return Instant.ofEpochMilli(nowMillis).atZone(TAIPEI_ZONE).toLocalDate().minusDays(1).format(DATE_FMT)
    }

    fun inferFoodSubCategoryTaipei(nowMillis: Long = System.currentTimeMillis()): String {
        val zdt: ZonedDateTime = Instant.ofEpochMilli(nowMillis).atZone(TAIPEI_ZONE)
        val mins = zdt.hour * 60 + zdt.minute
        return when {
            mins in 300 until 630 -> "早餐"     // 05:00 - 10:29
            mins in 630 until 840 -> "午餐"     // 10:30 - 13:59
            mins in 840 until 1020 -> "點心"    // 14:00 - 16:59
            mins in 1020 until 1260 -> "晚餐"   // 17:00 - 20:59
            else -> "點心"                      // 21:00 - 04:59
        }
    }

    data class ValidationResult(
        val valid: Boolean,
        val errorMessage: String? = null,
        val normalizedDate: String = "",
        val amountValue: Double = 0.0
    )

    fun validateEntry(
        dateText: String,
        category: String,
        itemName: String,
        amountText: String,
        nowMillis: Long = System.currentTimeMillis()
    ): ValidationResult {
        val trimmedDate = dateText.trim()
        val finalDate = if (trimmedDate.isEmpty()) {
            todayTaipei(nowMillis)
        } else {
            if (!DATE_REGEX.matches(trimmedDate)) {
                return ValidationResult(false, "日期格式需為 YYYY-MM-DD")
            }
            try {
                LocalDate.parse(trimmedDate, DATE_FMT)
                trimmedDate
            } catch (_: Exception) {
                return ValidationResult(false, "日期無效，請確認年月日")
            }
        }

        if (category.trim().isEmpty()) {
            return ValidationResult(false, "請選擇大類")
        }
        if (itemName.trim().isEmpty()) {
            return ValidationResult(false, "請輸入品名")
        }
        val parsedAmount = amountText.trim().toDoubleOrNull()
        if (parsedAmount == null || parsedAmount <= 0.0) {
            return ValidationResult(false, "請輸入大於 0 的金額")
        }
        return ValidationResult(true, null, finalDate, parsedAmount)
    }

    fun buildPayloadJson(
        token: String,
        date: String,
        flowType: String,
        category: String,
        subCategory: String,
        itemName: String,
        amount: Double,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val cleanSub = subCategory.trim().ifEmpty {
            if (flowType == "支出" && category.trim() == "食物") {
                inferFoodSubCategoryTaipei(nowMillis)
            } else {
                ""
            }
        }
        val json = JSONObject()
        json.put("token", token.trim())
        json.put("date", date.trim())
        json.put("flowType", flowType.trim().ifEmpty { "支出" })
        json.put("category", category.trim())
        json.put("subCategory", cleanSub)
        json.put("itemName", itemName.trim())
        if (amount % 1.0 == 0.0) {
            json.put("amount", amount.toLong())
        } else {
            json.put("amount", amount)
        }
        return json.toString()
    }

    data class ParsedEntry(
        val date: String,
        val flowType: String,
        val category: String,
        val subCategory: String,
        val itemName: String,
        val amount: Double
    )

    data class RowSnapshot(
        val date: String,
        val flowType: String,
        val category: String,
        val subCategory: String,
        val itemName: String,
        val amount: Double
    ) {
        fun toJsonArray(): org.json.JSONArray {
            val arr = org.json.JSONArray()
            arr.put(date)
            arr.put(flowType)
            arr.put(category)
            arr.put(subCategory)
            arr.put(itemName)
            if (amount % 1.0 == 0.0) {
                arr.put(amount.toLong())
            } else {
                arr.put(amount)
            }
            return arr
        }
    }

    data class LocalLedgerRecord(
        val id: String,
        val createdAtMillis: Long,
        val source: String,
        val snapshot: RowSnapshot
    )

    data class QuickParseResult(
        val ok: Boolean,
        val entries: List<ParsedEntry> = emptyList(),
        val errorMessage: String? = null
    )

    data class AiParseResult(
        val ok: Boolean,
        val entries: List<ParsedEntry> = emptyList(),
        val errorMessage: String? = null
    )

    private val QUICK_SPLIT_REGEX = Regex("[、,，;；\\n]+")
    private val AMOUNT_IN_SEGMENT_REGEX = Regex("(\\d+(?:\\.\\d+)?)\\s*[元塊]?")
    private const val TWENTY_FOUR_HOURS_MS = 24L * 3600L * 1000L

    fun formatAmountText(amount: Double): String {
        return if (amount % 1.0 == 0.0) amount.toLong().toString() else amount.toString()
    }

    fun parseQuickInput(raw: String, nowMillis: Long = System.currentTimeMillis()): QuickParseResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            return QuickParseResult(false, errorMessage = "請輸入快打內容，例如：食物晚餐130元雞腿便當")
        }

        val todayStr = todayTaipei(nowMillis)
        val yesterdayStr = yesterdayTaipei(nowMillis)
        val segments = trimmed.split(QUICK_SPLIT_REGEX).map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.isEmpty()) {
            return QuickParseResult(false, errorMessage = "請輸入有效的快打內容")
        }

        val allCategories = (EXPENSE_CATEGORIES + INCOME_CATEGORIES).distinct()
            .sortedByDescending { it.length }
        val incomeOnlyCategories = setOf("薪資", "獎金", "投資")
        val mealKeywords = listOf("早午餐", "早餐", "午餐", "晚餐", "點心", "宵夜", "飲料")

        val parsedList = mutableListOf<ParsedEntry>()
        for ((idx, segRaw) in segments.withIndex()) {
            var seg = segRaw
            var segDate = todayStr

            when {
                seg.contains("昨天") -> {
                    segDate = yesterdayStr
                    seg = seg.replaceFirst("昨天", " ").trim()
                }
                seg.contains("昨日") -> {
                    segDate = yesterdayStr
                    seg = seg.replaceFirst("昨日", " ").trim()
                }
                seg.contains("今天") -> {
                    segDate = todayStr
                    seg = seg.replaceFirst("今天", " ").trim()
                }
                seg.contains("今日") -> {
                    segDate = todayStr
                    seg = seg.replaceFirst("今日", " ").trim()
                }
            }

            var explicitFlow: String? = null
            when {
                seg.startsWith("支出") -> {
                    explicitFlow = "支出"
                    seg = seg.removePrefix("支出").trim()
                }
                seg.startsWith("收入") -> {
                    explicitFlow = "收入"
                    seg = seg.removePrefix("收入").trim()
                }
            }

            // 1. Extract amount anywhere in segment (prefer explicit 元/塊 if multiple numbers exist)
            val allNums = AMOUNT_IN_SEGMENT_REGEX.findAll(seg).toList()
            if (allNums.isEmpty()) {
                return QuickParseResult(
                    false,
                    errorMessage = "第 ${idx + 1} 筆缺少金額（例：繳費媽媽電話費499）"
                )
            }
            val amtMatch = allNums.firstOrNull {
                val m = it.value
                m.endsWith("元") || m.endsWith("塊")
            } ?: allNums.last()

            val amountVal = amtMatch.groupValues[1].toDoubleOrNull()
            if (amountVal == null || amountVal <= 0.0) {
                return QuickParseResult(false, errorMessage = "第 ${idx + 1} 筆金額需大於 0")
            }

            val beforeAmt = seg.substring(0, amtMatch.range.first).trim()
            val afterAmt = seg.substring(amtMatch.range.last + 1).trim()
            val withoutAmt = (beforeAmt + " " + afterAmt).trim()

            // 2. Find category anywhere (prefer start/end or standalone token)
            var matchedCategory: String? = null
            var categoryInBefore = false
            var categoryInAfter = false

            // Check start or end of withoutAmt first, then anywhere
            matchedCategory = allCategories.firstOrNull { beforeAmt.startsWith(it) }?.also { categoryInBefore = true }
                ?: allCategories.firstOrNull { afterAmt.endsWith(it) }?.also { categoryInAfter = true }
                ?: allCategories.firstOrNull { beforeAmt.contains(it) }?.also { categoryInBefore = true }
                ?: allCategories.firstOrNull { afterAmt.contains(it) }?.also { categoryInAfter = true }

            if (matchedCategory == null) {
                return QuickParseResult(
                    false,
                    errorMessage = "第 ${idx + 1} 筆找不到大類（支援：${allCategories.joinToString("/")}）"
                )
            }

            val cleanBefore = if (categoryInBefore) beforeAmt.replaceFirst(matchedCategory, " ").trim() else beforeAmt
            val cleanAfter = if (categoryInAfter) afterAmt.replaceFirst(matchedCategory, " ").trim() else afterAmt

            var subCategory = ""
            var itemName = ""

            if (cleanBefore.isNotEmpty() && cleanAfter.isNotEmpty()) {
                // Classic pattern: [大類][小類][金額][品名] e.g. 食物晚餐130元雞腿便當
                subCategory = cleanBefore
                itemName = cleanAfter
            } else {
                // Combined remaining text (e.g. 繳費媽媽電話費499, 媽媽電話費499繳費, 499元媽媽電話費繳費)
                var remaining = (cleanBefore + " " + cleanAfter).replace(Regex("\\s+"), " ").trim()
                if (matchedCategory == "食物") {
                    val meal = mealKeywords.firstOrNull { remaining.startsWith(it) || remaining.endsWith(it) }
                    if (meal != null) {
                        val stripped = remaining.replaceFirst(meal, "").trim()
                        if (stripped.isNotEmpty()) {
                            subCategory = meal
                            remaining = stripped
                        }
                    }
                }
                itemName = remaining
            }

            if (itemName.isEmpty()) {
                return QuickParseResult(
                    false,
                    errorMessage = "第 ${idx + 1} 筆缺少品名（例：繳費媽媽電話費499）"
                )
            }

            val flowType = explicitFlow ?: if (matchedCategory in incomeOnlyCategories) "收入" else "支出"
            parsedList.add(
                ParsedEntry(
                    date = segDate,
                    flowType = flowType,
                    category = matchedCategory,
                    subCategory = subCategory,
                    itemName = itemName,
                    amount = amountVal
                )
            )
        }

        return QuickParseResult(true, parsedList)
    }

    fun parseAiReceiptResponse(
        rawText: String,
        defaultDate: String = "",
        nowMillis: Long = System.currentTimeMillis()
    ): AiParseResult {
        val fallbackDate = if (DATE_REGEX.matches(defaultDate.trim())) defaultDate.trim() else todayTaipei(nowMillis)
        val cleaned = rawText
            .replace("```json", "")
            .replace("```JSON", "")
            .replace("```", "")
            .trim()

        val jsonCandidate = extractJsonSubstring(cleaned)
            ?: return AiParseResult(false, errorMessage = "AI 回傳格式無法解析為 JSON")

        return try {
            val entries = mutableListOf<ParsedEntry>()
            if (jsonCandidate.startsWith("[")) {
                val arr = org.json.JSONArray(jsonCandidate)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    normalizeAiObject(obj, fallbackDate, nowMillis)?.let { entries.add(it) }
                }
            } else {
                val root = JSONObject(jsonCandidate)
                val rootDateRaw = root.optString("date", "").trim()
                val rootDate = if (DATE_REGEX.matches(rootDateRaw)) rootDateRaw else fallbackDate
                val itemsArr = root.optJSONArray("items")
                if (itemsArr != null) {
                    for (i in 0 until itemsArr.length()) {
                        val obj = itemsArr.optJSONObject(i) ?: continue
                        normalizeAiObject(obj, rootDate, nowMillis)?.let { entries.add(it) }
                    }
                } else {
                    normalizeAiObject(root, rootDate, nowMillis)?.let { entries.add(it) }
                }
            }

            if (entries.isEmpty()) {
                AiParseResult(false, errorMessage = "AI 未辨識出有效金額與品項")
            } else {
                AiParseResult(true, entries)
            }
        } catch (e: Exception) {
            AiParseResult(false, errorMessage = "AI JSON 解析失敗：${e.message ?: "格式錯誤"}")
        }
    }

    private fun extractJsonSubstring(text: String): String? {
        val objStart = text.indexOf('{')
        val objEnd = text.lastIndexOf('}')
        val arrStart = text.indexOf('[')
        val arrEnd = text.lastIndexOf(']')

        if (arrStart != -1 && arrEnd > arrStart && (objStart == -1 || arrStart < objStart)) {
            return text.substring(arrStart, arrEnd + 1)
        }
        if (objStart != -1 && objEnd > objStart) {
            return text.substring(objStart, objEnd + 1)
        }
        return null
    }

    private fun normalizeAiObject(obj: JSONObject, fallbackDate: String, nowMillis: Long): ParsedEntry? {
        val flowRaw = obj.optString("flowType", "支出").trim()
        val flowType = if (flowRaw == "收入") "收入" else "支出"
        val validCats = if (flowType == "收入") INCOME_CATEGORIES else EXPENSE_CATEGORIES
        val rawCat = obj.optString("category", "其他").trim()
        val category = if (validCats.contains(rawCat)) rawCat else "其他"

        val rawDate = obj.optString("date", "").trim()
        val date = if (DATE_REGEX.matches(rawDate)) rawDate else fallbackDate

        var subCategory = obj.optString("subCategory", "").trim()
        if (subCategory.isEmpty() && flowType == "支出" && category == "食物") {
            subCategory = inferFoodSubCategoryTaipei(nowMillis)
        }

        val itemName = obj.optString("itemName", "").trim()
        val amount = obj.optDouble("amount", Double.NaN)
        if (itemName.isEmpty() || amount.isNaN() || amount <= 0.0) {
            return null
        }

        return ParsedEntry(
            date = date,
            flowType = flowType,
            category = category,
            subCategory = subCategory,
            itemName = itemName,
            amount = amount
        )
    }

    private fun entryToRecordJson(entry: ParsedEntry, nowMillis: Long): JSONObject {
        val cleanSub = entry.subCategory.trim().ifEmpty {
            if (entry.flowType == "支出" && entry.category.trim() == "食物") {
                inferFoodSubCategoryTaipei(nowMillis)
            } else {
                ""
            }
        }
        return JSONObject().apply {
            put("date", entry.date.trim())
            put("flowType", entry.flowType.trim().ifEmpty { "支出" })
            put("category", entry.category.trim())
            put("subCategory", cleanSub)
            put("itemName", entry.itemName.trim())
            if (entry.amount % 1.0 == 0.0) {
                put("amount", entry.amount.toLong())
            } else {
                put("amount", entry.amount)
            }
        }
    }

    fun buildBatchPayloadJson(
        token: String,
        entries: List<ParsedEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val arr = org.json.JSONArray()
        entries.forEach { arr.put(entryToRecordJson(it, nowMillis)) }
        return JSONObject().apply {
            put("token", token.trim())
            put("action", "batch")
            put("records", arr)
        }.toString()
    }

    fun buildUpdatePayloadJson(
        token: String,
        oldSnapshot: RowSnapshot,
        newEntry: ParsedEntry,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        return JSONObject().apply {
            put("token", token.trim())
            put("action", "update")
            put("oldRow", oldSnapshot.toJsonArray())
            put("newRow", entryToRecordJson(newEntry, nowMillis))
        }.toString()
    }

    fun buildDeletePayloadJson(
        token: String,
        targetSnapshot: RowSnapshot
    ): String {
        return JSONObject().apply {
            put("token", token.trim())
            put("action", "delete")
            put("row", targetSnapshot.toJsonArray())
        }.toString()
    }

    fun pruneExpiredRecords(
        records: List<LocalLedgerRecord>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<LocalLedgerRecord> {
        val cutoff = nowMillis - TWENTY_FOUR_HOURS_MS
        return records.filter { it.createdAtMillis >= cutoff }
            .sortedByDescending { it.createdAtMillis }
    }

    data class ApiResult(val ok: Boolean, val message: String)

    fun parseServerResponse(httpCode: Int, body: String): ApiResult {
        if (httpCode !in 200..299) {
            return ApiResult(false, "伺服器回應異常 (HTTP $httpCode)")
        }
        return try {
            val obj = JSONObject(body)
            if (obj.optBoolean("ok", false)) {
                ApiResult(true, "已成功寫入雲端記帳本")
            } else {
                val err = obj.optString("error", "UNKNOWN_ERROR")
                val msg = when (err) {
                    "UNAUTHORIZED" -> "Token 驗證失敗，請檢查設定頁 Token"
                    "INVALID_PAYLOAD" -> "欄位格式不正確"
                    "SHEET_NOT_FOUND" -> "找不到「記帳本」工作表"
                    "RECORD_NOT_FOUND" -> "雲端試算表找不到對應紀錄（可能已被手動修改或刪除）"
                    else -> "寫入失敗：$err"
                }
                ApiResult(false, msg)
            }
        } catch (_: Exception) {
            ApiResult(false, "無法解析伺服器回應，請確認 Web App 部署權限為「所有人」")
        }
    }
}
