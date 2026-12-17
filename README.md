# RainbowTorch
七彩手電筒 V1.0 TEST01。點擊桌面圖示切換閃光燈；首次需授權相機。鎖屏捷徑是否需要解鎖由 Samsung One UI 決定，本程式不繞過安全鎖。Actions 的 Build RainbowTorch TEST01 產出 debug APK。

## TEST02
保留 TEST01 桌面一鍵手電筒。新增「七彩手電筒設定」圖示，需手動啟用無障礙服務與鎖屏圖示開關。請把三星鎖屏左側捷徑設定為原廠手電筒，不是第三方 APP。圖層不接收觸控、不讀取視窗內容、不模擬手勢、不解除安全鎖。三星可能隱藏圖層，PIN 輸入畫面辨識也因版本而異，需實機驗證。可獨立調整內外屏大小、距左側、距底部。若異常立即停用覆蓋功能。

## TEST03
保留 TEST02 已實測的原廠手電筒 + 不接收觸控的覆蓋圖層，套件名稱與設定鍵不變。預設外屏 60/24/32 dp，內屏 68/45/40 dp（內屏為建議值，可微調）。已有設定優先。新增固定簽章流程：將專用 JKS 的 Base64 內容設為 Actions repository secret RAINBOWTORCH_KEYSTORE_B64，JKS 使用標準 debug alias androiddebugkey 和密碼 android。不要提交金鑰。沒有 secret 時僅編譯檢查，不上傳 APK。TEST02 舊版臨時簽章若不同，Android 不允許直接覆蓋；請備份設定數值，確認新 APK 後再決定是否遷移。後續維持相同金鑰與套件名並遞增版本碼。

### TEST03 安裝驗證
設定簽章 secret 後，請確認 Actions 的簽章驗證與 APK 上傳步驟皆成功，才下載 Artifacts。安裝時先嘗試覆蓋，不要預先移除 TEST02。
