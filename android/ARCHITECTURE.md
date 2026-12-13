# Daily Ledger Quick — Android & Apps Script 架構說明

## 1. 系統定位
本模組為「日常記帳本」的 Android 原生極速記帳外殼，透過 Android Quick Settings Tile（快速設定方塊）與可選常駐通知列，彈出 Liquid Glass 風格的懸浮記帳視窗，將單筆收支直接寫入 Google 試算表。

## 2. 關鍵檔案職責
| 檔案 | 職責 |
| :--- | :--- |
| `Code.gs` | Google Apps Script 後端：`doPost(e)` 驗證 `LEDGER_API_TOKEN`，補齊台灣時間預設日期與食物餐別後，呼叫 `insertRecordByDate()` 按日期排序插入「記帳本」工作表。 |
| `LedgerTileService.kt` | Quick Settings Tile 服務：點擊收起通知面板並開啟 `QuickEntryActivity`（未設定網址/Token 時導向 `MainActivity`）。 |
| `MainActivity.kt` | 設定頁：儲存 Web App URL、API Token 與常駐通知列開關（`LedgerPrefs`），處理 Android 15 Edge-to-Edge SafeArea。 |
| `QuickEntryActivity.kt` | 懸浮記帳視窗：全螢幕透明 + Android 12+ 背景模糊、IME 鍵盤避讓、支出/收入滑動開關、4×3 等寬大類網格、點擊欄位才彈出鍵盤。 |
| `LiquidDatePickerDialog.kt` | 全圓角 Liquid Glass 月曆彈窗。 |
| `DropletPressHelper.kt` | 水滴膨脹＋果凍彈簧物理按壓效果。 |
| `LedgerLogic.kt` | 純業務邏輯（無 Android UI 依賴，可由 `LedgerLogicTest.kt` 直接單元測試）：台灣時區計算、餐別推算、欄位驗證、JSON 組裝與回應解析。 |
| `LedgerApiClient.kt` | `HttpURLConnection` POST 客戶端，自動處理 Google Apps Script Web App 回傳之 302 Redirect。 |
| `PersistentNotificationHelper.kt` & `BootReceiver.kt` | 可選的常駐通知列入口與開機恢復。 |

## 3. 編譯與簽章
- 共用除錯金鑰：`android_debug.keystore`（存放於 `~/.android/debug.keystore`，密碼 `android`，alias `androiddebugkey`）。
- 編譯與測試指令：`gradle testDebugUnitTest assembleDebug`（`app/build.gradle.kts` 已設定 Google Maven Central 鏡像避免 429）。
