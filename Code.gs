/**
 * 日常記帳本 — 固定定期扣款自動入帳系統 (Google Apps Script)
 * 
 * 功能：
 * 1. 每日自動比對「定期扣款設定」工作表。
 * 2. 凡是「啟用狀態」為「是」且今天為扣款日的項目，自動在「記帳本」新增一筆。
 * 3. 內建防重複檢查（同月份同項目絕不重複扣款）。
 * 4. 隨時可將啟用狀態改為「否」以停止扣款。
 */

const CONFIG_SHEET_NAME = "定期扣款設定";
const LEDGER_SHEET_NAME = "記帳本";
const TIMEZONE = "Asia/Taipei";

/**
 * 當試算表開啟時，自動新增專屬功能選單
 */
function onOpen() {
  const ui = SpreadsheetApp.getUi();
  ui.createMenu("🔄 定期扣款")
    .addItem("▶️ 立即檢查並入帳（手動執行）", "checkAndAddRecurringExpenses")
    .addSeparator()
    .addItem("⏰ 建立每日自動排程觸發器", "installDailyTrigger")
    .addSeparator()
    .addItem("🔑 設定快速記帳 API Token", "configureQuickEntryToken")
    .addToUi();
}

/**
 * 核心邏輯：檢查今日是否有到期的定期扣款，若有且尚未記帳則自動寫入
 */
function checkAndAddRecurringExpenses() {
  const ss = SpreadsheetApp.getActiveSpreadsheet();
  const configSheet = ss.getSheetByName(CONFIG_SHEET_NAME);
  const ledgerSheet = ss.getSheetByName(LEDGER_SHEET_NAME);

  if (!configSheet || !ledgerSheet) {
    Logger.log("找不到設定表或記帳本，請確認工作表名稱");
    return;
  }

  const now = new Date();
  const todayStr = Utilities.formatDate(now, TIMEZONE, "yyyy-MM-dd");
  const currentYearMonth = Utilities.formatDate(now, TIMEZONE, "yyyy-MM");
  const currentDay = parseInt(Utilities.formatDate(now, TIMEZONE, "d"), 10);

  const configData = configSheet.getDataRange().getValues();
  if (configData.length <= 1) {
    Logger.log("定期扣款設定表中沒有資料");
    return;
  }

  // 讀取設定表欄位：啟用狀態(0), 項目名稱(1), 每月扣款日(2), 收支(3), 大類(4), 小類(5), 金額(6), 備註(7)
  let addedCount = 0;
  for (let i = 1; i < configData.length; i++) {
    const row = configData[i];
    const isEnabled = String(row[0]).trim() === "是";
    const itemName = String(row[1]).trim();
    const chargeDay = parseInt(row[2], 10);
    const flowType = String(row[3]).trim() || "支出";
    const category = String(row[4]).trim() || "訂閱";
    const subCategory = String(row[5]).trim() || "訂閱";
    const amount = Number(row[6]) || 0;

    // 檢查是否啟用、是否為今日扣款日
    if (!isEnabled || chargeDay !== currentDay) {
      continue;
    }

    // 檢查本月是否已記過該項目（防止重複記帳）
    if (isItemAlreadyRecorded(ledgerSheet, currentYearMonth, itemName)) {
      Logger.log(`[略過] ${itemName} 本月 (${currentYearMonth}) 已記過帳，不重複扣款`);
      continue;
    }

    // 執行寫入「記帳本」
    insertRecordByDate(ledgerSheet, [todayStr, flowType, category, subCategory, itemName, amount]);
    addedCount++;
    Logger.log(`[成功入帳] ${todayStr} ${category}/${subCategory} ${itemName} NT$ ${amount}`);
  }

  return `檢查完成，共自動新增 ${addedCount} 筆固定支出。`;
}

/**
 * 檢查該項目是否已在該月份記帳過
 */
function isItemAlreadyRecorded(sheet, yearMonth, itemName) {
  const data = sheet.getDataRange().getValues();
  for (let i = 1; i < data.length; i++) {
    const rawDate = data[i][0];
    const name = String(data[i][4]).trim();
    let rowYM = "";

    if (rawDate instanceof Date) {
      rowYM = Utilities.formatDate(rawDate, TIMEZONE, "yyyy-MM");
    } else if (rawDate) {
      rowYM = String(rawDate).slice(0, 7);
    }

    if (rowYM === yearMonth && name === itemName) {
      return true;
    }
  }
  return false;
}

/**
 * 依照日期排序在適當位置插入新紀錄
 */
function insertRecordByDate(sheet, newRow) {
  const targetDate = newRow[0];
  const lastRow = typeof sheet.getLastRow === "function" ? sheet.getLastRow() : 0;
  const dateCol = lastRow > 0
    ? sheet.getRange(1, 1, lastRow, 1).getValues()
    : sheet.getDataRange().getValues();
  let insertIndex = dateCol.length + 1;

  for (let i = 1; i < dateCol.length; i++) {
    const rawDate = dateCol[i][0];
    let rowDate = "";
    if (rawDate instanceof Date) {
      rowDate = Utilities.formatDate(rawDate, TIMEZONE, "yyyy-MM-dd");
    } else if (rawDate) {
      rowDate = String(rawDate).slice(0, 10);
    }

    if (rowDate && rowDate > targetDate) {
      insertIndex = i + 1;
      break;
    }
  }

  sheet.insertRowBefore(insertIndex);
  sheet.getRange(insertIndex, 1, 1, 6).setValues([newRow]);
}

/**
 * 一鍵設定每日定時觸發器（每天上午 8:00 ~ 9:00 自動執行）
 */
function installDailyTrigger() {
  // 先清除舊的觸發器避免重複
  const triggers = ScriptApp.getProjectTriggers();
  triggers.forEach(t => {
    if (t.getHandlerFunction() === "checkAndAddRecurringExpenses") {
      ScriptApp.deleteTrigger(t);
    }
  });

  // 建立每日早上 8:00 ~ 9:00 觸發器
  ScriptApp.newTrigger("checkAndAddRecurringExpenses")
    .timeBased()
    .everyDays(1)
    .atHour(8)
    .inTimezone(TIMEZONE)
    .create();

  SpreadsheetApp.getUi().alert("✅ 每日定時自動扣款觸發器已設定成功！\n每天上午 8 點將自動檢查並入帳。");
}

const API_TOKEN_PROPERTY = "LEDGER_API_TOKEN";

/**
 * 試算表選單：設定或查看快速記帳 API Token
 */
function configureQuickEntryToken() {
  const ui = SpreadsheetApp.getUi();
  const props = PropertiesService.getScriptProperties();
  const current = props.getProperty(API_TOKEN_PROPERTY) || "";
  const hint = current
    ? `目前 Token：${current}\n輸入新 Token 可覆蓋，留空按確定則保留現有 Token：`
    : "請輸入自訂 API Token（或留空自動產生隨機 Token）：";
  const res = ui.prompt("🔑 設定快速記帳 API Token", hint, ui.ButtonSet.OK_CANCEL);
  if (res.getSelectedButton() !== ui.Button.OK) return;

  let nextToken = res.getResponseText().trim();
  if (!nextToken) {
    nextToken = current || Utilities.getUuid().replace(/-/g, "").slice(0, 20);
  }
  props.setProperty(API_TOKEN_PROPERTY, nextToken);
  ui.alert(`✅ API Token 已儲存：\n${nextToken}\n\n請將此 Token 與部署後的 Web App 網址填入 Android App 設定頁。`);
}

/**
 * 依台灣時間推算食物預設小類
 */
function inferFoodSubCategory(now) {
  const hour = parseInt(Utilities.formatDate(now, TIMEZONE, "H"), 10);
  const minute = parseInt(Utilities.formatDate(now, TIMEZONE, "m"), 10);
  const mins = hour * 60 + minute;
  if (mins >= 5 * 60 && mins < 10 * 60 + 30) return "早餐";
  if (mins >= 10 * 60 + 30 && mins < 14 * 60) return "午餐";
  if (mins >= 14 * 60 && mins < 17 * 60) return "點心";
  if (mins >= 17 * 60 && mins < 21 * 60) return "晚餐";
  return "點心";
}

function jsonResponse(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}

/**
 * 健康檢查端點
 */
function doGet() {
  return jsonResponse({ ok: true, service: "daily-ledger-ingest" });
}

function normalizeRecordPayload(rec, now) {
  const dateInput = String(rec.date || "").trim();
  const dateStr = /^\d{4}-\d{2}-\d{2}$/.test(dateInput)
    ? dateInput
    : Utilities.formatDate(now, TIMEZONE, "yyyy-MM-dd");

  const flowRaw = String(rec.flowType || "支出").trim();
  const flowType = (flowRaw === "收入" || flowRaw === "支出") ? flowRaw : "支出";
  const category = String(rec.category || "").trim();
  let subCategory = String(rec.subCategory || "").trim();
  const itemName = String(rec.itemName || "").trim();
  const amount = Number(rec.amount);

  if (!category || !itemName || !Number.isFinite(amount) || amount <= 0) {
    return null;
  }

  if (!subCategory && flowType === "支出" && category === "食物") {
    subCategory = inferFoodSubCategory(now);
  }

  return [dateStr, flowType, category, subCategory, itemName, amount];
}

function formatCellDate(rawDate) {
  if (rawDate instanceof Date) {
    return Utilities.formatDate(rawDate, TIMEZONE, "yyyy-MM-dd");
  }
  if (rawDate) {
    return String(rawDate).trim().slice(0, 10);
  }
  return "";
}

function findMatchingRowIndex(sheet, targetRow) {
  if (!Array.isArray(targetRow) || targetRow.length < 6) return -1;
  const tDate = String(targetRow[0] || "").trim().slice(0, 10);
  const tFlow = String(targetRow[1] || "").trim();
  const tCat = String(targetRow[2] || "").trim();
  const tSub = String(targetRow[3] || "").trim();
  const tName = String(targetRow[4] || "").trim();
  const tAmt = Number(targetRow[5]);

  const data = sheet.getDataRange().getValues();
  for (let i = data.length - 1; i >= 1; i--) {
    const r = data[i];
    const rDate = formatCellDate(r[0]);
    const rFlow = String(r[1] || "").trim();
    const rCat = String(r[2] || "").trim();
    const rSub = String(r[3] || "").trim();
    const rName = String(r[4] || "").trim();
    const rAmt = Number(r[5]);

    if (
      rDate === tDate &&
      rFlow === tFlow &&
      rCat === tCat &&
      rSub === tSub &&
      rName === tName &&
      Math.abs(rAmt - tAmt) < 0.001
    ) {
      return i + 1;
    }
  }
  return -1;
}

/**
 * 快速記帳 Web App 寫入端點
 * 支援單筆預設、action: "batch"、"update"、"delete"
 */
function doPost(e) {
  const lock = (typeof LockService !== "undefined" && LockService.getScriptLock)
    ? LockService.getScriptLock()
    : null;
  let lockAcquired = false;
  try {
    if (lock) {
      lock.waitLock(15000);
      lockAcquired = true;
    }
    const raw = (e && e.postData && e.postData.contents) ? e.postData.contents : "{}";
    const payload = JSON.parse(raw);

    const expectedToken = PropertiesService.getScriptProperties().getProperty(API_TOKEN_PROPERTY) || "";
    const providedToken = String(payload.token || "").trim();
    if (!expectedToken || providedToken !== expectedToken) {
      return jsonResponse({ ok: false, error: "UNAUTHORIZED" });
    }

    const ss = SpreadsheetApp.getActiveSpreadsheet();
    const ledgerSheet = ss.getSheetByName(LEDGER_SHEET_NAME);
    if (!ledgerSheet) {
      return jsonResponse({ ok: false, error: "SHEET_NOT_FOUND" });
    }

    const now = new Date();
    const action = String(payload.action || "insert").trim();

    if (action === "batch") {
      const records = Array.isArray(payload.records) ? payload.records : [];
      if (records.length === 0) {
        return jsonResponse({ ok: false, error: "INVALID_PAYLOAD" });
      }
      const normalizedRows = [];
      for (let i = 0; i < records.length; i++) {
        const row = normalizeRecordPayload(records[i] || {}, now);
        if (!row) {
          return jsonResponse({ ok: false, error: "INVALID_PAYLOAD" });
        }
        normalizedRows.push(row);
      }
      for (let i = 0; i < normalizedRows.length; i++) {
        insertRecordByDate(ledgerSheet, normalizedRows[i]);
      }
      if (typeof SpreadsheetApp.flush === "function") SpreadsheetApp.flush();
      return jsonResponse({ ok: true, count: normalizedRows.length, rows: normalizedRows });
    }

    if (action === "update") {
      const oldRow = payload.oldRow;
      const newRec = payload.newRow || {};
      const normalizedNew = normalizeRecordPayload(newRec, now);
      if (!Array.isArray(oldRow) || oldRow.length < 6 || !normalizedNew) {
        return jsonResponse({ ok: false, error: "INVALID_PAYLOAD" });
      }
      const sheetRow = findMatchingRowIndex(ledgerSheet, oldRow);
      if (sheetRow < 2) {
        return jsonResponse({ ok: false, error: "RECORD_NOT_FOUND" });
      }
      const oldDate = String(oldRow[0] || "").trim().slice(0, 10);
      if (normalizedNew[0] === oldDate) {
        ledgerSheet.getRange(sheetRow, 1, 1, 6).setValues([normalizedNew]);
      } else {
        ledgerSheet.deleteRow(sheetRow);
        insertRecordByDate(ledgerSheet, normalizedNew);
      }
      if (typeof SpreadsheetApp.flush === "function") SpreadsheetApp.flush();
      return jsonResponse({ ok: true, row: normalizedNew });
    }

    if (action === "delete") {
      const targetRow = payload.row;
      if (!Array.isArray(targetRow) || targetRow.length < 6) {
        return jsonResponse({ ok: false, error: "INVALID_PAYLOAD" });
      }
      const sheetRow = findMatchingRowIndex(ledgerSheet, targetRow);
      if (sheetRow < 2) {
        return jsonResponse({ ok: false, error: "RECORD_NOT_FOUND" });
      }
      ledgerSheet.deleteRow(sheetRow);
      if (typeof SpreadsheetApp.flush === "function") SpreadsheetApp.flush();
      return jsonResponse({ ok: true });
    }

    const newRow = normalizeRecordPayload(payload, now);
    if (!newRow) {
      return jsonResponse({ ok: false, error: "INVALID_PAYLOAD" });
    }

    insertRecordByDate(ledgerSheet, newRow);
    if (typeof SpreadsheetApp.flush === "function") SpreadsheetApp.flush();
    return jsonResponse({ ok: true, row: newRow });
  } catch (err) {
    return jsonResponse({ ok: false, error: String(err && err.message ? err.message : err) });
  } finally {
    if (lockAcquired && lock) {
      try { lock.releaseLock(); } catch (_) {}
    }
  }
}
