package com.bard0228.dailyledger

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

object RecentLedgerStore {
    private const val PREF_NAME = "daily_ledger_recent_24h"
    private const val KEY_RECORDS = "records_json"

    fun getRecords(context: Context, nowMillis: Long = System.currentTimeMillis()): List<LedgerLogic.LocalLedgerRecord> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, "[]") ?: "[]"
        val parsed = mutableListOf<LedgerLogic.LocalLedgerRecord>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val snapObj = obj.optJSONObject("snapshot") ?: continue
                parsed.add(
                    LedgerLogic.LocalLedgerRecord(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L),
                        source = obj.optString("source", "手key"),
                        snapshot = LedgerLogic.RowSnapshot(
                            date = snapObj.optString("date", ""),
                            flowType = snapObj.optString("flowType", "支出"),
                            category = snapObj.optString("category", "其他"),
                            subCategory = snapObj.optString("subCategory", ""),
                            itemName = snapObj.optString("itemName", ""),
                            amount = snapObj.optDouble("amount", 0.0)
                        )
                    )
                )
            }
        } catch (_: Exception) {
            return emptyList()
        }
        val pruned = LedgerLogic.pruneExpiredRecords(parsed, nowMillis)
        if (pruned.size != parsed.size) {
            saveRecords(context, pruned)
        }
        return pruned
    }

    fun addEntries(
        context: Context,
        source: String,
        entries: List<LedgerLogic.ParsedEntry>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (entries.isEmpty()) return
        val existing = getRecords(context, nowMillis).toMutableList()
        entries.forEachIndexed { idx, e ->
            val resolvedSub = e.subCategory.trim().ifEmpty {
                if (e.flowType == "支出" && e.category == "食物") {
                    LedgerLogic.inferFoodSubCategoryTaipei(nowMillis)
                } else {
                    ""
                }
            }
            existing.add(
                0,
                LedgerLogic.LocalLedgerRecord(
                    id = UUID.randomUUID().toString(),
                    createdAtMillis = nowMillis - idx,
                    source = source,
                    snapshot = LedgerLogic.RowSnapshot(
                        date = e.date,
                        flowType = e.flowType,
                        category = e.category,
                        subCategory = resolvedSub,
                        itemName = e.itemName,
                        amount = e.amount
                    )
                )
            )
        }
        saveRecords(context, LedgerLogic.pruneExpiredRecords(existing, nowMillis))
    }

    fun updateRecord(
        context: Context,
        id: String,
        updatedEntry: LedgerLogic.ParsedEntry,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        val current = getRecords(context, nowMillis).map { rec ->
            if (rec.id == id) {
                val resolvedSub = updatedEntry.subCategory.trim().ifEmpty {
                    if (updatedEntry.flowType == "支出" && updatedEntry.category == "食物") {
                        LedgerLogic.inferFoodSubCategoryTaipei(nowMillis)
                    } else {
                        ""
                    }
                }
                rec.copy(
                    snapshot = LedgerLogic.RowSnapshot(
                        date = updatedEntry.date,
                        flowType = updatedEntry.flowType,
                        category = updatedEntry.category,
                        subCategory = resolvedSub,
                        itemName = updatedEntry.itemName,
                        amount = updatedEntry.amount
                    )
                )
            } else {
                rec
            }
        }
        saveRecords(context, current)
    }

    fun removeRecord(context: Context, id: String, nowMillis: Long = System.currentTimeMillis()) {
        val current = getRecords(context, nowMillis).filterNot { it.id == id }
        saveRecords(context, current)
    }

    private fun saveRecords(context: Context, records: List<LedgerLogic.LocalLedgerRecord>) {
        val arr = JSONArray()
        records.forEach { rec ->
            val snapObj = JSONObject().apply {
                put("date", rec.snapshot.date)
                put("flowType", rec.snapshot.flowType)
                put("category", rec.snapshot.category)
                put("subCategory", rec.snapshot.subCategory)
                put("itemName", rec.snapshot.itemName)
                put("amount", rec.snapshot.amount)
            }
            arr.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("createdAtMillis", rec.createdAtMillis)
                    put("source", rec.source)
                    put("snapshot", snapObj)
                }
            )
        }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, arr.toString())
            .apply()
    }
}
