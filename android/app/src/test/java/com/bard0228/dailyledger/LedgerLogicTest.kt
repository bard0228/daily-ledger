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

    @Test
    fun parseQuickInput_parsesSingleAndMultipleEntries() {
        val now = ZonedDateTime.of(2026, 12, 14, 19, 0, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()

        val single = LedgerLogic.parseQuickInput("食物晚餐130元雞腿便當", now)
        assertTrue(single.ok)
        assertEquals(1, single.entries.size)
        assertEquals("支出", single.entries[0].flowType)
        assertEquals("食物", single.entries[0].category)
        assertEquals("晚餐", single.entries[0].subCategory)
        assertEquals(130.0, single.entries[0].amount, 0.001)
        assertEquals("雞腿便當", single.entries[0].itemName)

        val multi = LedgerLogic.parseQuickInput("食物晚餐130元雞腿便當、交通60元汽車停車費", now)
        assertTrue(multi.ok)
        assertEquals(2, multi.entries.size)
        assertEquals("食物", multi.entries[0].category)
        assertEquals("晚餐", multi.entries[0].subCategory)
        assertEquals(130.0, multi.entries[0].amount, 0.001)
        assertEquals("雞腿便當", multi.entries[0].itemName)

        assertEquals("交通", multi.entries[1].category)
        assertEquals("", multi.entries[1].subCategory)
        assertEquals(60.0, multi.entries[1].amount, 0.001)
        assertEquals("汽車停車費", multi.entries[1].itemName)

        val yesterdayIncome = LedgerLogic.parseQuickInput("昨天 薪資 45000元 本月薪水", now)
        assertTrue(yesterdayIncome.ok)
        assertEquals("2026-12-13", yesterdayIncome.entries[0].date)
        assertEquals("收入", yesterdayIncome.entries[0].flowType)
        assertEquals("薪資", yesterdayIncome.entries[0].category)
        assertEquals(45000.0, yesterdayIncome.entries[0].amount, 0.001)
        assertEquals("本月薪水", yesterdayIncome.entries[0].itemName)
    }

    @Test
    fun parseAiReceiptResponse_handlesMarkdownFenceAndNormalizesCategories() {
        val now = ZonedDateTime.of(2026, 12, 14, 12, 30, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        val raw = """
            ```json
            {
              "date": "2026-12-14",
              "items": [
                {"flowType": "支出", "category": "食物", "subCategory": "", "itemName": "茶葉蛋", "amount": 13},
                {"flowType": "支出", "category": "生鮮雜貨", "subCategory": "日用", "itemName": "衛生紙", "amount": 199}
              ]
            }
            ```
        """.trimIndent()

        val parsed = LedgerLogic.parseAiReceiptResponse(raw, "2026-12-14", now)
        assertTrue(parsed.ok)
        assertEquals(2, parsed.entries.size)
        assertEquals("食物", parsed.entries[0].category)
        assertEquals("午餐", parsed.entries[0].subCategory)
        assertEquals(13.0, parsed.entries[0].amount, 0.001)
        assertEquals("其他", parsed.entries[1].category)
        assertEquals("衛生紙", parsed.entries[1].itemName)
    }

    @Test
    fun buildBatchUpdateDeletePayloads_formatCorrectly() {
        val now = ZonedDateTime.of(2026, 12, 14, 19, 0, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()
        val e1 = LedgerLogic.ParsedEntry("2026-12-14", "支出", "食物", "晚餐", "雞腿便當", 130.0)
        val e2 = LedgerLogic.ParsedEntry("2026-12-14", "支出", "交通", "", "停車費", 60.0)

        val batch = JSONObject(LedgerLogic.buildBatchPayloadJson("tok", listOf(e1, e2), now))
        assertEquals("batch", batch.getString("action"))
        assertEquals(2, batch.getJSONArray("records").length())

        val oldSnap = LedgerLogic.RowSnapshot("2026-12-14", "支出", "食物", "晚餐", "雞腿便當", 130.0)
        val upd = JSONObject(LedgerLogic.buildUpdatePayloadJson("tok", oldSnap, e1.copy(amount = 140.0), now))
        assertEquals("update", upd.getString("action"))
        assertEquals(130, upd.getJSONArray("oldRow").getInt(5))
        assertEquals(140, upd.getJSONObject("newRow").getInt("amount"))

        val del = JSONObject(LedgerLogic.buildDeletePayloadJson("tok", oldSnap))
        assertEquals("delete", del.getString("action"))
        assertEquals("雞腿便當", del.getJSONArray("row").getString(4))
    }

    @Test
    fun pruneExpiredRecords_keepsOnlyWithin24Hours() {
        val now = 1_700_000_000_000L
        val valid = LedgerLogic.LocalLedgerRecord(
            id = "1",
            createdAtMillis = now - 23 * 3600 * 1000L,
            source = "AI單據",
            snapshot = LedgerLogic.RowSnapshot("2026-12-14", "支出", "食物", "午餐", "麵", 100.0)
        )
        val expired = valid.copy(id = "2", createdAtMillis = now - 25 * 3600 * 1000L)
        val kept = LedgerLogic.pruneExpiredRecords(listOf(valid, expired), now)
        assertEquals(1, kept.size)
        assertEquals("1", kept[0].id)
    }

    @Test
    fun parseQuickInput_supportsAnyOrderOfCategoryItemAmount() {
        val now = ZonedDateTime.of(2026, 12, 14, 19, 0, 0, 0, LedgerLogic.TAIPEI_ZONE).toInstant().toEpochMilli()

        // 大類 + 品名 + 金額
        val r1 = LedgerLogic.parseQuickInput("繳費媽媽電話費499", now)
        assertTrue(r1.ok)
        assertEquals("繳費", r1.entries[0].category)
        assertEquals("媽媽電話費", r1.entries[0].itemName)
        assertEquals(499.0, r1.entries[0].amount, 0.001)

        // 品名 + 金額 + 大類
        val r2 = LedgerLogic.parseQuickInput("媽媽電話費499繳費", now)
        assertTrue(r2.ok)
        assertEquals("繳費", r2.entries[0].category)
        assertEquals("媽媽電話費", r2.entries[0].itemName)
        assertEquals(499.0, r2.entries[0].amount, 0.001)

        // 金額 + 品名 + 大類
        val r3 = LedgerLogic.parseQuickInput("499元媽媽電話費繳費", now)
        assertTrue(r3.ok)
        assertEquals("繳費", r3.entries[0].category)
        assertEquals("媽媽電話費", r3.entries[0].itemName)
        assertEquals(499.0, r3.entries[0].amount, 0.001)

        // 品名 + 金額 + 大類 (空白分隔)
        val r4 = LedgerLogic.parseQuickInput("雞腿便當 130 食物", now)
        assertTrue(r4.ok)
        assertEquals("食物", r4.entries[0].category)
        assertEquals("雞腿便當", r4.entries[0].itemName)
        assertEquals(130.0, r4.entries[0].amount, 0.001)

        // 混合多筆不同順序
        val r5 = LedgerLogic.parseQuickInput("食物晚餐130元雞腿便當、繳費媽媽電話費499", now)
        assertTrue(r5.ok)
        assertEquals(2, r5.entries.size)
        assertEquals("晚餐", r5.entries[0].subCategory)
        assertEquals("雞腿便當", r5.entries[0].itemName)
        assertEquals("繳費", r5.entries[1].category)
        assertEquals("媽媽電話費", r5.entries[1].itemName)
        assertEquals(499.0, r5.entries[1].amount, 0.001)
    }

    @Test
    fun pruneExpiredRecords_keepsMultipleSameBatchRecords() {
        val now = 1_700_000_000_000L
        val r0 = LedgerLogic.LocalLedgerRecord(
            id = "0",
            createdAtMillis = now + 0,
            source = "快打",
            snapshot = LedgerLogic.RowSnapshot("2026-12-14", "支出", "交通", "", "加油", 600.0)
        )
        val r1 = LedgerLogic.LocalLedgerRecord(
            id = "1",
            createdAtMillis = now + 1,
            source = "快打",
            snapshot = LedgerLogic.RowSnapshot("2026-12-14", "支出", "食物", "晚餐", "便當", 60.0)
        )
        val kept = LedgerLogic.pruneExpiredRecords(listOf(r0, r1), now)
        assertEquals(2, kept.size)
    }
}
