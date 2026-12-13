package com.bard0228.dailyledger

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZonedDateTime

class LedgerLogicTest {

    @Test
    fun inferFoodSubCategory_usesTaipeiTime() {
        // 08:15 Taipei -> 早餐
        val morning = ZonedDateTime.of(2026, 12, 13, 8, 15, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        assertEquals("早餐", LedgerLogic.inferFoodSubCategoryTaipei(morning))

        // 12:30 Taipei -> 午餐
        val lunch = ZonedDateTime.of(2026, 12, 13, 12, 30, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        assertEquals("午餐", LedgerLogic.inferFoodSubCategoryTaipei(lunch))

        // 15:00 Taipei -> 點心
        val afternoon = ZonedDateTime.of(2026, 12, 13, 15, 0, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        assertEquals("點心", LedgerLogic.inferFoodSubCategoryTaipei(afternoon))

        // 19:20 Taipei -> 晚餐
        val dinner = ZonedDateTime.of(2026, 12, 13, 19, 20, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        assertEquals("晚餐", LedgerLogic.inferFoodSubCategoryTaipei(dinner))

        // 23:10 Taipei -> 點心
        val lateNight = ZonedDateTime.of(2026, 12, 13, 23, 10, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        assertEquals("點心", LedgerLogic.inferFoodSubCategoryTaipei(lateNight))
    }

    @Test
    fun validateEntry_defaultsBlankDateToTodayTaipei() {
        val now = ZonedDateTime.of(2026, 12, 13, 12, 0, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        val res = LedgerLogic.validateEntry("", "食物", "牛肉麵", "180", now)
        assertTrue(res.valid)
        assertEquals("2026-12-13", res.normalizedDate)
        assertEquals(180.0, res.amountValue, 0.001)
    }

    @Test
    fun validateEntry_respectsExplicitDateAndRejectsInvalidAmount() {
        val okRes = LedgerLogic.validateEntry("2026-12-10", "交通", "高鐵", "1400")
        assertTrue(okRes.valid)
        assertEquals("2026-12-10", okRes.normalizedDate)

        val badAmt = LedgerLogic.validateEntry("2026-12-10", "交通", "高鐵", "0")
        assertFalse(badAmt.valid)

        val badDate = LedgerLogic.validateEntry("2026/12/10", "交通", "高鐵", "100")
        assertFalse(badDate.valid)
    }

    @Test
    fun buildPayloadJson_infersFoodSubCategoryWhenBlank() {
        val lunch = ZonedDateTime.of(2026, 12, 13, 12, 30, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        val raw = LedgerLogic.buildPayloadJson(
            token = "tok123",
            date = "2026-12-13",
            flowType = "支出",
            category = "食物",
            subCategory = "",
            itemName = "便當",
            amount = 95.0,
            nowMillis = lunch
        )
        val obj = JSONObject(raw)
        assertEquals("tok123", obj.getString("token"))
        assertEquals("2026-12-13", obj.getString("date"))
        assertEquals("支出", obj.getString("flowType"))
        assertEquals("食物", obj.getString("category"))
        assertEquals("午餐", obj.getString("subCategory"))
        assertEquals("便當", obj.getString("itemName"))
        assertEquals(95, obj.getInt("amount"))
    }

    @Test
    fun expenseCategories_includesOtherAndFitsFourColumnGrid() {
        assertEquals(12, LedgerLogic.EXPENSE_CATEGORIES.size)
        assertTrue(LedgerLogic.EXPENSE_CATEGORIES.contains("其他"))
    }

    @Test
    fun parseServerResponse_handlesOkAndUnauthorized() {
        val ok = LedgerLogic.parseServerResponse(200, """{"ok":true}""")
        assertTrue(ok.ok)

        val unauth = LedgerLogic.parseServerResponse(200, """{"ok":false,"error":"UNAUTHORIZED"}""")
        assertFalse(unauth.ok)
        assertTrue(unauth.message.contains("Token"))
    }
}
