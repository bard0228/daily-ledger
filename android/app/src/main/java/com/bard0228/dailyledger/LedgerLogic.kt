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
                    else -> "寫入失敗：$err"
                }
                ApiResult(false, msg)
            }
        } catch (_: Exception) {
            ApiResult(false, "無法解析伺服器回應，請確認 Web App 部署權限為「所有人」")
        }
    }
}
