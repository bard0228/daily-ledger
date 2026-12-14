import assert from "node:assert/strict";
import fs from "node:fs";
import vm from "node:vm";

const codeGs = fs.readFileSync("/home/antigravity/bard0228/daily-ledger/Code.gs", "utf8");

const mockRows = [
  ["日期", "收支", "大類", "小類", "品名", "金額"],
  ["2026-12-10", "支出", "交通", "高鐵", "車票", 1400],
  ["2028-01-01", "支出", "訂閱", "訂閱", "Netflix", 390],
];

const mockSheet = {
  getDataRange() {
    return { getValues: () => mockRows.map((r) => [...r]) };
  },
  insertRowBefore(idx) {
    mockRows.splice(idx - 1, 0, ["", "", "", "", "", ""]);
  },
  deleteRow(idx) {
    mockRows.splice(idx - 1, 1);
  },
  getRange(row, col, numRows, numCols) {
    return {
      setValues(vals) {
        mockRows[row - 1] = [...vals[0]];
      },
    };
  },
};

const propsStore = { LEDGER_API_TOKEN: "secret-token-123" };
const sandbox = {
  Logger: { log: () => {} },
  PropertiesService: {
    getScriptProperties: () => ({
      getProperty: (k) => propsStore[k] || null,
      setProperty: (k, v) => { propsStore[k] = v; },
    }),
  },
  SpreadsheetApp: {
    getActiveSpreadsheet: () => ({
      getSheetByName: (name) => (name === "記帳本" ? mockSheet : null),
    }),
  },
  ContentService: {
    MimeType: { JSON: "application/json" },
    createTextOutput: (txt) => ({
      setMimeType: () => txt,
    }),
  },
  Utilities: {
    formatDate: (d, tz, fmt) => {
      const parts = new Intl.DateTimeFormat("en-CA", {
        timeZone: tz,
        year: "numeric",
        month: "2-digit",
        day: "2-digit",
        hour: "2-digit",
        minute: "2-digit",
        hour12: false,
      }).formatToParts(d);
      const map = Object.fromEntries(parts.map((p) => [p.type, p.value]));
      if (fmt === "yyyy-MM-dd") return `${map.year}-${map.month}-${map.day}`;
      if (fmt === "yyyy-MM") return `${map.year}-${map.month}`;
      if (fmt === "H") return String(Number(map.hour));
      if (fmt === "m") return String(Number(map.minute));
      return "";
    },
  },
};

vm.createContext(sandbox);
vm.runInContext(codeGs, sandbox);

// 1. Batch insert
const batchRes = JSON.parse(sandbox.doPost({
  postData: {
    contents: JSON.stringify({
      token: "secret-token-123",
      action: "batch",
      records: [
        { date: "2026-12-14", flowType: "支出", category: "食物", subCategory: "晚餐", itemName: "雞腿便當", amount: 130 },
        { date: "2026-12-14", flowType: "支出", category: "交通", subCategory: "", itemName: "汽車停車費", amount: 60 },
      ],
    }),
  },
}));
assert.equal(batchRes.ok, true);
assert.equal(batchRes.count, 2);
assert.equal(batchRes.rows.length, 2);
assert.equal(mockRows[2][4], "雞腿便當");
assert.equal(mockRows[3][4], "汽車停車費");
assert.equal(mockRows[4][4], "Netflix");

// 2. Update same date
const updSame = JSON.parse(sandbox.doPost({
  postData: {
    contents: JSON.stringify({
      token: "secret-token-123",
      action: "update",
      oldRow: ["2026-12-14", "支出", "食物", "晚餐", "雞腿便當", 130],
      newRow: { date: "2026-12-14", flowType: "支出", category: "食物", subCategory: "晚餐", itemName: "排骨便當", amount: 120 },
    }),
  },
}));
assert.equal(updSame.ok, true);
assert.equal(mockRows[2][4], "排骨便當");
assert.equal(mockRows[2][5], 120);

// 3. Update different date (re-orders chronologically)
const updDiff = JSON.parse(sandbox.doPost({
  postData: {
    contents: JSON.stringify({
      token: "secret-token-123",
      action: "update",
      oldRow: ["2026-12-14", "支出", "食物", "晚餐", "排骨便當", 120],
      newRow: { date: "2026-12-09", flowType: "支出", category: "食物", subCategory: "晚餐", itemName: "排骨便當", amount: 120 },
    }),
  },
}));
assert.equal(updDiff.ok, true);
assert.equal(mockRows[1][0], "2026-12-09");
assert.equal(mockRows[2][0], "2026-12-10");

// 4. Delete
const delRes = JSON.parse(sandbox.doPost({
  postData: {
    contents: JSON.stringify({
      token: "secret-token-123",
      action: "delete",
      row: ["2026-12-14", "支出", "交通", "", "汽車停車費", 60],
    }),
  },
}));
assert.equal(delRes.ok, true);
assert.ok(!mockRows.some((r) => r[4] === "汽車停車費"));

// 5. Delete non-existent returns RECORD_NOT_FOUND
const delMissing = JSON.parse(sandbox.doPost({
  postData: {
    contents: JSON.stringify({
      token: "secret-token-123",
      action: "delete",
      row: ["2026-12-14", "支出", "食物", "晚餐", "不存在", 999],
    }),
  },
}));
assert.equal(delMissing.ok, false);
assert.equal(delMissing.error, "RECORD_NOT_FOUND");

console.log("PASS: Code.gs v2 batch/update/delete contract tests");
