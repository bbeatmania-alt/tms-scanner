# TMS 條碼掃描 APK(Android 平板)

App 內有兩個畫面:
- **掃描**:用平板相機掃 Code128/Code39,依序填入 Item、PO、D/C、QTY(黃框為下一欄)。解碼元件 ZXing 已內建,不需網路、不需伺服器。
- **TMS**:App 內建瀏覽畫面,開你們的 TMS 網址(登入一次後會保留)。在掃描畫面按「填入 TMS」,App 會切到 TMS 並自動填好欄位。

日常流程:打開 TMS 的彈窗 → 切到「掃描」掃條碼 → 按「填入 TMS」→ 檢查欄位後按 SAVE CHANGES。
(填入前,TMS 的彈窗要先開著,App 才找得到 Item / PO / D/C / QTY 欄位。)

首次使用:按底部「設定 TMS 網址」,貼上 TMS 網址;第一次開相機請允許權限。

## 如何產生 APK

### 方法 A:GitHub Actions(不用裝任何東西)
1. 在 GitHub 建立一個私有 repo,把這個資料夾的全部內容(含隱藏的 `.github`)上傳。
2. 到 repo 的 Actions 頁籤,執行「Build APK」(推送後會自動執行)。
3. 完成後在該次執行頁面下方 Artifacts 下載 `TMS-scanner-apk`,解壓縮得到 `app-debug.apk`。

### 方法 B:Android Studio
1. 安裝 Android Studio,選 Open 開啟這個資料夾,等 Gradle 同步完成。
2. 選單 Build → Build Bundle(s) / APK(s) → Build APK(s)。
3. APK 在 `app/build/outputs/apk/debug/app-debug.apk`。

## 安裝到平板
把 `app-debug.apk` 傳到平板(USB、雲端或 LAN 分享),點開安裝,出現提示時允許「安裝未知應用程式」。
此 APK 使用 debug 簽章,供內部使用。要更新時直接覆蓋安裝即可。

## 調整
- 條碼若帶前綴(如 1P+料號、K+PO、9D+D/C、Q+數量):掃描畫面右上「設定」勾選前綴自動分欄,並修改規則。
- 填入邏輯在 `app/src/main/assets/filler_inject.js`,是依欄位標籤文字(Item、PO、D/C、QTY)找輸入框;TMS 改版時改這裡。
