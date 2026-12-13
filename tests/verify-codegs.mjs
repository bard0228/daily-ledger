import assert from "node:assert/strict";
import fs from "node:fs";
import vm from "node:vm";

const codeGs = fs.readFileSync("/home/antigravity/bard0228/daily-ledger/Code.gs", "utf8");

// Mock Apps Script globals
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

// 1. Unauthorized token should be rejected
const badRes = JSON.parse(sandbox.doPost({ postData: { contents: JSON.stringify({ token: "wrong", category: "食物", itemName: "麵", amount: 100 }) } }));
assert.equal(badRes.ok, false);
assert.equal(badRes.error, "UNAUTHORIZED");

// 2. Valid entry with explicit date inserts before 2028-01-01
const okRes = JSON.parse(sandbox.doPost({ postData: { contents: JSON.stringify({ token: "secret-token-123", date: "2026-12-12", category: "食物", itemName: "拉麵", amount: 260 }) } }));
assert.equal(okRes.ok, true);
assert.equal(okRes.row[0], "2026-12-12");
assert.equal(okRes.row[1], "支出");
assert.equal(okRes.row[2], "食物");
assert.ok(["早餐", "午餐", "點心", "晚餐"].includes(okRes.row[3]));
assert.equal(okRes.row[4], "拉麵");
assert.equal(okRes.row[5], 260);
assert.equal(mockRows[2][0], "2026-12-12");
assert.equal(mockRows[3][0], "2028-01-01");

// 3. Health check doGet
const getRes = JSON.parse(sandbox.doGet());
assert.equal(getRes.ok, true);

console.log("PASS: Code.gs doPost & doGet contract tests");
