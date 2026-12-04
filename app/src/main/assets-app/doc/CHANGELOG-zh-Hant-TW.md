******

### 發行歷史

******

# v6.8.1

###### 2026/12/23 - 最終版本, 專案已停止維護

* `提示` AutoJs6 已於 2026 年 12 月 2 日宣布永久停止維護, 6.8.1 是最後一個版本; 原始碼, 文件與歷史討論保留在 GitHub, 各倉庫於 2026 年 12 月封存為唯讀
* `提示` 網域 autojs6.com 在 2027 年 3 月 23 日到期後不再屬於本專案, 舊版本中的線上文件與短網址屆時失效, 請以 GitHub 上的網址為準, 文件的新網址是 https://supermonster003.github.io/AutoJs6-Documentation/
* `提示` Pinyin4j 外掛 1.4.0 與 Java Libraries 外掛 1.0.0 需要 AutoJs6 6.8.1, 升級後指令碼可再次直接使用其中的 Java 類別 (如 net.sourceforge.pinyin4j.PinyinHelper, org.apache.commons.lang3.StringUtils), 寫法與 6.8.0 之前相同, 打包應用也可帶入這些類別
* `提示` 打包應用不再包含只供 AutoJs6 使用的功能, camera, gallery, terminal 等需要外掛的模組在打包應用中無法使用, 呼叫時報 PACKAGED_APP_UNAVAILABLE 錯誤
* `新增` "需要外掛" 對話方塊, 用於在指令碼因缺少外掛而失敗時列出缺少的外掛, 點 "安裝" 即開啟外掛安裝精靈並選取它們 (背景執行時改為傳送通知, 並在日誌中提供安裝連結)
* `新增` 外掛中心與主頁外掛標籤頁的外掛清單支援按分類篩選, 清單上方的標籤列列出各分類及外掛數, 可與搜尋, 篩選及排序同時使用 (AutoJs4 Runtime 改列入 "指令碼執行環境", Bundled Libraries 與 Java Libraries 改列入新增的 "指令碼程式庫")
* `新增` 外掛中心, 主頁外掛標籤頁與外掛安裝精靈的外掛清單支援多欄顯示, 外掛中心與外掛標籤頁還支援分割窗格, 每個窗格有各自的分類, 篩選, 排序與搜尋 (預設依清單寬度自動分欄, 也可分別為直向與橫向設定; 欄較窄時按鈕收進 "更多" 選單, 狀態改由名稱顏色與圖示表示) (入口: 外掛中心選單 > 多欄顯示)
* `新增` 外掛中心支援一次更新全部可更新的外掛: 清單上方顯示可更新的外掛數與合計大小, 點 "全部更新" 開啟清單, 確認後依序下載並安裝所勾選的外掛 (可中途停止, 已下載的安裝包保留; 已關閉的外掛更新後仍保持關閉)
* `新增` 外掛中心與主頁外掛標籤頁的外掛清單支援長按多選, 可對所選外掛批次啟用, 停用, 更新, 安裝, 解除安裝與隱藏, 以及顯示或隱藏啟動器圖示 (每項操作只作用於適用的外掛, 完成後提示處理與略過的個數)
* `新增` 外掛中心全域設定頁面增加 "預下載更新包" 開關與 "安裝包快取" 選項, 前者在不計流量的網路上隨每天的更新檢查預先下載外掛新版本, 後者用於檢視並清理下載的安裝包 (預下載需要開啟 "自動檢查外掛更新") (入口: 外掛中心選單 > 全域設定)
* `新增` 外掛中心的外掛設定頁增加 "開啟外掛設定頁", "發行歷史" 與 "關於外掛與開發者", 分別用於開啟外掛本身的設定頁 (如 MCP Server 的連接埠與權杖), 檢視各版本的更新內容, 以及檢視開發者資訊並開啟專案頁面; 第三方外掛可在資訊清單中宣告自己的設定頁 (參閱 專案文件 > [外掛設定頁入口](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `新增` 外掛詳情對話方塊選單增加 "選擇 ABI 下載安裝", 用於手動選擇要下載的外掛 ABI 版本 (不適用的項目會變灰並說明原因), 所選 ABI 依外掛記住, 之後的更新沿用, 也可改回 "自動" (入口: 外掛中心 > 外掛詳情 > 選單 > 選擇 ABI 下載安裝)
* `新增` 指令碼可再次直接使用官方外掛匯出的 Java 類別, 寫法與 6.8.0 之前相同 (目前為 Pinyin4j 外掛 1.4.0 或以上版本中的 Pinyin4j, Java Libraries 外掛 1.0.0 或以上版本中的 Apache Commons Lang3, Commons IO 與 Jackson); 外掛未安裝或未啟用, 或用到 6.8.0 起不再內建的 Java 程式庫時, 錯誤訊息之後提供安裝指引或替代模組
* `新增` 打包應用支援帶入指令碼用到的官方外掛 Java 套件 (目前為 Pinyin4j 與 Java Libraries 外掛), 執行打包應用的裝置無需再安裝這些外掛 (打包裝置須已安裝並啟用對應外掛; 未能帶入時打包成功對話方塊說明原因)
* `新增` alarms 模組, 用於新增, 修改, 刪除及查詢鬧鐘, 控制正在響鈴的鬧鐘, 使用計時器與碼錶, 並可為鬧鐘綁定指令碼或在指令碼中監聽鬧鐘事件 (需要 3-Chime Alarm 外掛, 計時器與碼錶需要 1.1.0 或以上版本)
* `新增` alarms 模組支援節假日與關閉挑戰: alarms.holidays 用於查詢節假日與補班日, 鬧鐘可在節假日略過或只在工作日響; 新增鬧鐘時可要求先答對算術題, 搖晃手機或輸入文字才能關閉 (節假日需要 3-Chime Alarm 1.2.0, 關閉挑戰需要 1.3.0 或以上版本)
* `新增` alarms.system, 用於透過系統時鐘應用程式設定鬧鐘與計時器, 開啟鬧鐘或計時器清單, 關閉或貪睡正在響鈴的鬧鐘, 以及查詢系統中的下一個鬧鐘 (不需要外掛, 實際效果取決於系統時鐘應用程式)
* `新增` camera 模組, 用於列出鏡頭, 在介面或懸浮窗中預覽, 逐幀分析 (幀可直接交給 ocr, barcode 等模組識別), 拍照, 以及控制閃光燈, 變焦, 曝光與對焦 (需要 3-Prism Camera 外掛) (參閱 範例程式碼 > 3-Prism Camera)
* `新增` video 與 audio 模組 (也可寫作 $video / $audio), 用於影片與音訊的剪輯, 拼接, 變速, 轉碼, 擷取幀, 產生 GIF, 字幕與混音等處理, Node.js 及 Bun 指令碼也可使用 (需要 3-Slate Studio 外掛; Bun 指令碼需在 Bun Runtime 外掛設定中開啟 "Bun 影片與音訊") (參閱 範例程式碼 > 3-Slate Studio)
* `新增` video.record 與 audio.record, 用於錄製螢幕 (可同時錄入麥克風或裝置播放的聲音) 及錄音, 停止後才把檔案儲存到目標位置, 取消或出錯時不留下檔案, Node.js 及 Bun 指令碼的 recorder 模組同樣如此 (不需要外掛; 錄製螢幕前需呼叫 images.requestScreenCapture)
* `新增` xlsx 模組 (也可寫作 $xlsx), 用於讀寫, 轉換, 合併, 分割及加密 xlsx/xlsm/xls/csv/tsv/ods 試算表檔案, 按儲存格編輯工作表, 依範本填入資料產生報表, 新增圖表, 將試算表渲染為圖片及在檢視器中顯示試算表 (需要 3-Tally Sheet 外掛, 範本, 圖表, 圖片與 ods 需要 1.1.0 或以上版本) (參閱 範例程式碼 > 3-Tally Sheet)
* `新增` pdf 模組 (也可寫作 $pdf), 用於讀取 PDF 的資訊, 文字與目錄, 將頁面渲染為圖片, 合併, 分割與重新排序頁面, 由圖片, 文字或 HTML 產生 PDF, 加密, 填寫表單, 加入浮水印與頁碼, 壓縮, 修改文件屬性, 以及將掃描檔辨識為可搜尋的 PDF (需要 3-Paper PDF 外掛, 表單, 浮水印, 壓縮與可搜尋 PDF 需要 1.1.0 或以上版本, 可搜尋 PDF 還需要任一 OCR 外掛) (參閱 範例程式碼 > 3-Paper PDF)
* `新增` 打包應用支援 xlsx 與 pdf 模組, 執行時需要 3-Tally Sheet 或 3-Paper PDF 外掛 (打包時自動加入所需權限; Node.js 專案需宣告 files 能力, Bun 專案需在 hostCapabilities 中宣告 xlsx.control 或 pdf.control)
* `新增` "打包應用" 頁面新增 "保留語言" 與 "系統服務" 選項, 可只保留部分介面語言以縮小體積, 也可不宣告無障礙服務或通知監聽服務, 打包應用就不會出現在系統的對應清單中 (需要 APK Builder Template 外掛 1.3.0 或更高版本)
* `新增` 專案配置頁的選單增加 "改用規範鍵名", 把 project.json 中的別名鍵 (如 package, version_code, splashText) 一次改為規範鍵名, 各項設定不變 (參閱 專案文件 > [改用規範鍵名](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `新增` 官方外掛可把產生的程式碼在 AutoJs6 編輯器中開啟為未儲存的新指令碼, 由使用者確認後儲存
* `新增` "管理 AutoJs6 設定" 頁面的匯出, 匯入與週期備份支援官方外掛的設定, 含金鑰或權杖的外掛預設不勾選並加密儲存, settings.categories 與 settings.export 也可列出與匯出外掛設定 (需要外掛支援, 首批為 3-Macaw Speech 1.5.0, MCP Server 1.3.0 及 3-Stove Agent 1.4.0 或更高版本) (參閱 專案文件 > [設定](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `新增` 伴生包 (.aj6pack 檔案), 用於把官方外掛, 設定, 權限設定與工作目錄中的指令碼打包成一個檔案, 在新裝 AutoJs6 的裝置上一次完成外掛安裝, 設定匯入, 權限申請與檔案寫入 (憑證加密儲存, 套用前先驗證並確認) (入口: 設定 > 管理 AutoJs6 設定 > 匯出伴生包 / 套用伴生包) (參閱 專案文件 > [伴生包](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `新增` 伴生包支援從電腦經 adb 部署到一台或多台裝置: 搭配電腦端命令列 autojs6-companion (npm 套件), 一個指令完成 AutoJs6 與外掛的安裝, 權限授予, 設定匯入與檔案寫入, 裝置上通常不需要點按 (需要開啟 USB 偵錯) (參閱 專案文件 > [伴生包](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `新增` 開發者選項頁面增加 "清理外掛中心快取" 選項, 用於清理線上索引, 已安裝外掛資訊, 下載的安裝包與圖示快取 (入口: 設定 > 開發者 > 開發者選項 > 快取與重置)
* `新增` 設定頁面增加 "螢幕捕獲範圍" 選項, 用於在 Android 14 或以上版本的螢幕捕獲授權視窗中選擇單一應用程式或整個螢幕 (預設為整個螢幕; 只捕獲單一應用程式時截圖座標可能與螢幕座標不同) (入口: 設定 > 指令碼執行) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `新增` "螢幕捕獲器前臺服務" 的通知寫明目前的捕獲者 (指令碼檔名, 網頁標題, MCP 用戶端名稱或外掛名稱), 並增加 "停止" 按鈕, 用於結束全部螢幕捕獲工作階段 (適用於 HyperOS 等沒有停止螢幕捕獲入口的系統) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `新增` 設定頁面增加 "無回應時自動重啟" 選項, 用於在 AutoJs6 主執行緒持續無回應 (如指令碼在 UI 執行緒中無限迴圈) 達到所選時長後自動重啟, 開發者選項增加 "無回應報告" 用於檢視寫入的報告 (預設 60 秒; 10 分鐘內最多自動重啟 2 次) (入口: 設定 > 指令碼執行)
* `新增` 可經 3-Probe Debugger 外掛用 VS Code 等支援除錯配接器協定 (DAP) 的除錯器除錯 AutoJs6 指令碼 (含 TypeScript) 與 Node.js 指令碼, 支援中斷點, 記錄點, 資料中斷點, 逐步執行, 呼叫堆疊與變數檢視, 指令碼可用 debugging 模組得知自身是否正被除錯 (資料中斷點需要外掛 1.1.0 或以上版本; 用 VS Code 除錯需要 VSCode 外掛 1.3.0 或以上版本; 除錯 Node.js 指令碼還需要 Node.js Runtime 外掛 2.2.0 或以上版本) (參閱 範例程式碼 > 3-Probe Debugger) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `新增` 主頁抽屜增加 "除錯服務" 開關, 用於開啟 3-Probe Debugger 外掛的除錯服務供除錯器連線, 檔案管理器與編輯器增加 "除錯執行", 讓指令碼先等待除錯器連線再執行 (需要 3-Probe Debugger 外掛)
* `新增` 程式碼編輯器除錯時在底部顯示除錯面板, 分為 "變數", "監視", "呼叫堆疊", "中斷點" 四頁, 支援條件中斷點, 記錄點與資料中斷點 (值變更時暫停), 中斷點與監視表示式隨檔案儲存, 子執行緒與計時器回呼中的中斷點也能停下 (使用 Ace 引擎時長按行號設定中斷點需要 Ace Editor 外掛 2.51.0 或更高版本)
* `新增` speech 模組支援預先載入並保留語音引擎 (speech.prepare 與 keepLoaded 選項), 背景喚醒工作階段, 讀寫常駐喚醒 (speech.resident) 並可把常駐喚醒詞設為執行指令碼, 辨識結果還可帶每個字詞的時間戳記, 用於製作字幕 (需要 3-Macaw Speech 1.6.0 或以上版本, 時間戳記需要 1.7.0 或以上版本) (參閱 專案文件 > [語音](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新增` speech.wake 方法支援 autoYield 選項參數, 用於在其他應用程式 (如錄音機, 輸入法的語音輸入) 錄音時自動讓出麥克風, 對方停止錄音後恢復; 喚醒工作階段的 pause/resume 方法及 speech.resident 物件的 pause/resume 方法與 paused 屬性, 用於暫停喚醒詞偵測並釋放麥克風; speech.resident.set 方法支援 autoYield, 用於設定常駐喚醒在其他應用程式錄音時是否讓出麥克風; 其他應用程式正在錄音導致外掛無法開啟麥克風或收到靜音時, 錯誤碼為 MICROPHONE_BUSY (需要 3-Macaw Speech 1.7.0 以上版本) (參閱 專案文件 > [語音](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新增` 檔案管理器增加收藏夾與最近存取, 用於固定常用的目錄與檔案及列出最近開啟的檔案與目錄, 項目可拖曳排序, 置頂與移除, 可設定點按項目時直接開啟還是跳到檔案位置 (最近存取的目錄須開啟 "記錄資料夾") (入口: 路徑選單 > 收藏夾 / 最近存取, 設定 > 檔案管理器)
* `新增` 檔案管理器的檔案清單支援多欄顯示, 主畫面檔案頁還支援分割窗格, 每個窗格有各自的目錄與前進後退記錄, 可在窗格之間直接複製與移動檔案 (預設依清單寬度自動分欄, 也可分別為直向與橫向設定欄數與窗格數) (入口: 路徑選單 > 多欄顯示, 設定 > 檔案管理器 > 多欄顯示)
* `新增` 檔案管理器主畫面檔案頁, 外掛中心與主頁外掛標籤頁的清單支援雙指縮放: 捏合增加一欄, 張開減少一欄 (分割窗格時增減窗格數), 縮放時底部的浮動列可切換顯示模式並調整數字
* `新增` 檔案管理器 "自訂選單項目" 頁面, 用於調整檔案選單與資料夾選單中各項目的順序, 顯示與群組 (長按拖曳排序, 可一鍵還原預設) (入口: 檔案 / 資料夾選單 > 更多 > 自訂選單項目, 設定 > 檔案管理器 > 自訂選單項目)
* `新增` 檔案選單與資料夾選單為每個外掛新增一層選單, 外掛的動作收在其中 (如 "AutoJs4" 選單, 僅在安裝了 AutoJs4 Runtime 外掛時顯示); "版本歷史", "傳送" 與 "用其他應用開啟" 移入 "更多", 移除 "安裝 AutoJs4 Runtime" 選單項目 (可在外掛中心安裝)
* `新增` 檔案管理器支援透過 3-Tally Sheet 外掛開啟 xlsx/xlsm/xls/csv/tsv/ods 試算表檔案, 並可對 ods 檔案使用試算表工具 (未安裝外掛時提示前往外掛中心安裝; ods 需要 3-Tally Sheet 外掛 1.1.0 或更高版本)
* `新增` 檔案管理器支援透過 3-Paper PDF 外掛開啟 PDF 檔案, 並可在 PDF 檔案的選單中 "產生可搜尋 PDF", 對掃描版 PDF 辨識文字後在同一資料夾產生可搜尋的副本 (未安裝外掛時提示前往外掛中心安裝; 產生可搜尋 PDF 需要 3-Paper PDF 外掛 1.1.0 或更高版本以及任一 OCR 外掛)
* `修復` 部分對話方塊中的輸入框顯示錯誤提示時, 底線仍為主題色, 與已變為錯誤色的標籤不一致的問題
* `修復` 應用程式圖示的快捷選單中 "外掛" 被 "捷徑備份" 佔位的問題, 恢復外掛中心入口並統一圖示與文字風格
* `修復` 淺色主題下工具列選單中無法使用的選項與可用選項顏色相同, 難以分辨的問題
* `修復` 夜間模式設為 "跟隨系統" 時, AutoJs6 未執行期間切換系統深淺主題後再開啟, 外掛中心等畫面的部分圖示與顏色仍依切換前的主題顯示的問題
* `修復` 設定頁等頁面的分類標題在從右到左書寫的佈局中顯示從左到右書寫的文字時靠左顯示, 與設定項的對齊方向相反的問題
* `修復` 使用不帶 file:// 前綴的本機路徑經 Intent 啟動指令碼時提示 "無法處理檔案", 以及 app.startActivity / app.intent 的選項為執行時拼接的字串時被忽略, 導致目標應用程式無法跳轉到指定頁面的問題 _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `修復` events 模組的按鍵, 觸控, 通知等事件監聽器在 UI 執行緒執行, 導致其中呼叫 click 時應用程式無回應, 呼叫 findOne 等方法時報錯的問題 _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `修復` 作為 Java 介面傳入的 JS 函式 (如 view.setOnClickListener 的監聽器) 在 UI 執行緒上拋出異常時 AutoJs6 崩潰, 無障礙服務也隨之關閉的問題 (現在只結束出錯的指令碼)
* `修復` currentPackage / currentActivity / currentComponent 在返回桌面或從最近任務返回應用程式後一段時間內仍傳回之前的應用程式, 以及 Shizuku 使用者服務意外結束後拋出異常使指令碼中斷的問題 (參閱 專案文件 > [前景應用程式的判定](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `修復` 監聽器執行較慢時 (如 shell.spawn 處理程序持續輸出時的 output 事件監聽器), setTimeout / setInterval 計時器一直不執行的問題
* `修復` 多個指令碼或引擎同時截圖時相互中斷, 截圖失敗並反覆彈出授權視窗, 其他螢幕鏡像或螢幕錄影啟動後 captureScreen 長時間等待後傳回舊畫面, 以及非同步截圖偶發崩潰的問題 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修復` Shizuku 已執行並已授權時 shizuku.state 的 hasService 可能一直為 false, 以及 Shizuku 尚未連線時執行 shizuku 命令誤報 "缺少 Shizuku 訪問許可權" 的問題 (現在先等待連線, 仍未連線時提示 "Shizuku 未執行或尚未連線")
* `修復` 透過 adb 命令授予 "檢視使用情況許可權" 後, 主頁抽屜與許可權申請精靈仍顯示未授予, auto.setFlags 啟用 useUsageStats 時仍報缺少該許可權的問題
* `修復` http 模組在系統代理開啟, 關閉或更換後仍沿用原來的連線方式, 以及 client.proxy 設為 null 後不跟隨系統代理的問題
* `修復` Rhino 引擎在 async 函式中讀取 Error 物件的呼叫堆疊 (如 new Error().stack) 時可能拋出異常的問題
* `修復` Node.js 專案執行期間在編輯器中儲存的原始檔, 執行結束後被還原為執行開始時內容的問題
* `修復` 外掛中心從外掛圖示開始滑動清單或切換主頁標籤頁時誤觸發長按, 主頁浮動按鈕選單在收起過程中再次展開時選項無法點按, 剛開啟主頁即切換到外掛標籤頁可能導致崩潰, 以及浮動按鈕選單中 "外掛中心" 圖示偏小, 頁面重建後在其他標籤頁長按浮動按鈕仍開啟外掛中心的問題
* `修復` 外掛清單載入完成後, 外掛中心與主頁外掛標籤頁的空狀態提示有時仍疊在已顯示的外掛清單上的問題
* `修復` 主頁顯示歡迎提示期間介面持續重繪, 增加耗電的問題
* `修復` 外掛中心新安裝或剛開啟開關的外掛在 AutoJs6 隨即被結束後啟用狀態未儲存, 以及外掛簽章暫時無法讀取時 (如覆蓋安裝期間) 已啟用的外掛被永久關閉的問題
* `修復` 外掛中心一時無法連線外掛後, 指令碼呼叫該外掛持續報 "未在外掛中心啟用" 或誤報 "缺少外掛" 的問題 (現在先重新連線外掛, 仍無法連線時清單中該外掛顯示 "已暫時關閉" 及原因, 與手動關閉區分)
* `修復` 外掛中心提示需要更高版本 AutoJs6 才能使用的外掛更新, 更新後外掛無法啟用的問題 (現在 AutoJs6 版本符合要求之前不提示這類更新, 安裝前先說明所需版本)
* `修復` 在支援 ARM 轉譯的 x86_64 模擬器 (如 MuMu 模擬器) 上, OpenCV, ImageQuant 與 3-Block Compose 等外掛依裝置而不是 AutoJs6 處理程序的 ABI 選擇原生庫而無法載入的問題 (一般手機不受影響)
* `修復` 外掛安裝精靈在某個外掛即將裝完時點 "停止安裝", 該外掛實際已安裝卻在結果中記為已取消的問題
* `修復` 裝置上另有應用程式登記為 APK 安裝器 (如 MT 管理器) 時, 安裝外掛或 APK 前都先彈出應用程式選擇的問題 (現在直接交給系統內建的安裝器)
* `修復` 外掛更新詳情未依應用程式語言顯示, 發行歷史內容空白或遺漏版本的問題
* `修復` MCP 伺服器開關在啟動完成前關閉後再次開啟均失敗, 以及 MCP Server 外掛被系統強制停止後開關被關閉的問題 (現在自動喚醒並重新連線外掛, 暫時無法恢復時顯示原因與設定建議)
* `修復` 從未在外掛中心切換過 MCP Server 的開關時, 從主頁抽屜開啟 MCP Server 設定進入的是外掛中心的外掛設定頁而不是外掛本身設定頁的問題 _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修復` 系統攔截 AutoJs6 與官方外掛的連線 (如 vivo / ColorOS / Flyme 等系統的關聯啟動與背景限制) 時, MCP 伺服器開關與外掛中心只給出籠統或英文的提示, 以及需要點兩次 "啟用" 的問題 (現在顯示 "連線遭系統攔截" 及需要在系統設定中允許的項目, 並可直接開啟對應的設定頁) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修復` 伴生無障礙外掛 (如 3-Adapt A11y) 設為跟隨 AutoJs6 時, 外掛被系統強制停止後其無障礙服務被關閉, 需要手動重新開啟的問題 (現在 AutoJs6 會使用自身的 Root, "修改安全設定" 或 Shizuku 權限將其重新開啟)
* `修復` 3-Stove Agent 在連線完成前斷開, 瀏覽壓縮檔時提前返回, 中止打包或呼叫外掛的操作恰在連線時被取消後, 宿主與外掛的連線一直不釋放的問題
* `修復` 3-Stove Agent 外掛設定的指令碼目錄不符合要求時首次連線只提示逾時而不說明原因, 以及呼叫 AI 外掛的指令碼與 3-Stove Agent 任務在外掛連不上時要等滿整個請求逾時才失敗的問題 (現在立即給出原因, ai.agent.status 也說明未能連線的原因) _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `修復` 打包應用時 APK Builder 外掛處理程序被系統暫停後打包對話方塊一直停住且沒有提示, 以及在簽名步驟取消後按打包失敗處理的問題 (需要 APK Builder Template 外掛 1.3.0 或更高版本)
* `修復` 程式碼編輯器使用 Ace 引擎時, 引擎回應緩慢導致儲存或執行的仍是修改前的文字, 以及執行期間更新 Ace Editor 外掛後每次開啟檔案都載入兩次引擎並閃現白色畫面的問題
* `修復` Android 7.x 上程式碼編輯器使用 JsDroidEditor 引擎時點按文字區不彈出軟鍵盤, 以及儲存指令碼報 fchmod EPERM 且無法另存新檔至外部儲存空間的問題
* `修復` 程式碼編輯器中有大段未儲存的修改時, 切換到背景或開啟日誌頁等其他頁面後應用程式崩潰的問題
* `修復` 程式碼編輯器使用 JsDroidEditor 引擎時 "格式化程式碼" 總是提示失敗, 以及格式化會拆開數字分隔符號, BigInt 字面值與類別私有成員導致語法錯誤的問題 (現在格式化失敗時說明原因, 程式碼保持原樣)
* `修復` 日誌頁的 "複製" 在日誌較多時介面卡頓, 部分裝置上沒有複製任何內容的問題 (現在複製剪貼簿能容納的最近部分並提示條數, 也可改為分享或匯出為檔案)
* `修復` Android 17 或以上版本開啟服務端模式時開關立即自行關閉, 區域網路探索啟動失敗時服務端模式無法開啟, 以及切換網路後顯示的位址不更新的問題 (缺少 "本機網路" 權限時現在彈出說明, 無法開啟時說明原因) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `修復` 與 VSCode 或 JetBrains 外掛之間傳輸較大的資料時誤判對方失去回應而中斷連線, 透過 VSCode 外掛執行時未填寫 packageName 等的專案無法執行, 以及執行結束後 runtime 無法被回收的問題 (解壓縮專案失敗的原因現在顯示在 VSCode 的輸出中) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `修復` 多語言介面部分文案誤譯與缺少翻譯的問題
* `修復` 文件源設為 "線上文件" 時, 開啟首頁以外的文件頁面顯示 404 的問題
* `修復` Android 7.0 上線上文件無法載入, 以及指令碼存取 github.io 與 autojs6.com 的 HTTPS 網址時證書校驗失敗的問題
* `修復` project.json 中用 hideLogs, hideSplash 等寫的啟動選項在打包出的應用中與設定相反, 且每儲存一次專案配置值就反轉一次的問題; 已被反轉的值不會自動改回, 請核對一次, 或改用 logsVisible 等寫法 _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `修復` project.json 存在無法自動修復的格式錯誤時, 用部分鍵名, 單引號, 轉義, 未加引號的值, 註解或多餘逗號寫的選項被忽略而按預設值處理, 以及 node, bun 或 agent 中的同名鍵被誤當作專案配置讀取的問題 (參閱 專案文件 > [鍵名與讀取規則](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `修復` 在專案配置頁儲存後, 檔案管理器回到專案的上層目錄時, 該專案資料夾顯示為未知類型的檔案 (問號圖示, 顯示大小, 沒有執行與編輯按鈕) 的問題
* `修復` 切換介面語言後檔案管理器選單中外掛提供的動作仍顯示原來語言的名稱, 以及外掛清單重新整理期間點按這些動作不執行的問題
* `修復` 檔案管理器中用 "複製到" 將目錄複製到其本身或其子目錄中時會不斷巢狀複製的問題 (現在會提示無法這樣複製或移動)
* `修復` 檔案管理器與外掛中心多選期間, 從底部彈出的提示蓋住多選工具列而無法點按工具列按鈕的問題
* `修復` 檔案管理器返回先前的目錄, 進入或退出分割畫面或頁面重建後清單捲動位置偏移, 以及收合的分類重新展開的問題
* `修復` 在檔案管理器, 程式碼編輯器等處選擇使用 Shizuku 後, 在授權對話方塊中拒絕時沒有任何說明, 以及拒絕且不再詢問後再次選擇沒有任何反應的問題
* `修復` 檔案管理器以 Shizuku 或 Root 讀取 Android/data 等受限目錄失敗時, 頁面只建議改用 Shizuku 或 Root 而不顯示失敗原因的問題
* `修復` 一個輸入框的游標與選取控點依主題色著色後, 之後開啟的其他輸入框 (如指令碼介面的輸入框) 的游標與選取控點也變為該顏色的問題 (Android 10 及以上)
* `修復` 打包應用的 project.json 未包含前臺服務, 螢幕捕獲或開機啟動所需的權限時, 開啟 "前臺服務" 即崩潰, 截圖授權同意後才失敗, 或開機不執行且沒有提示的問題 (現在打包時始終保留這些權限, 缺少時直接說明原因; 已打包的應用需用 APK Builder Template 外掛 1.3.0 或更高版本重新打包) _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `修復` 打包應用在 Android 11 或以上版本看不到其他應用程式, app.launch / launchApp 對已安裝的應用程式傳回 false, 以及 app.launchApp 遇到同名的多個應用程式時不啟動有啟動入口的那個的問題 (已打包的應用需用 APK Builder Template 外掛 1.3.0 或更高版本重新打包) (參閱 專案文件 > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `修復` 打包應用的無障礙服務未開啟時提示選擇 AutoJs6 而不是打包應用自己, 不讀取 useFeatures 導致無法使用 continuation, 以及開啟 "啟動需要共用儲存空間存取" 時一彈出儲存授權就閃退的問題 (已打包的應用需用 APK Builder Template 外掛 1.3.0 或更高版本重新打包) (參閱 專案文件 > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `最佳化` 執行時載入 dex / jar / aar 後首次存取 Java 套件與類別, 以及首次建立 JavaAdapter 等執行時產生的 Java 類別物件的耗時明顯降低
* `最佳化` 螢幕捕獲工作階段在 AutoJs6 處理程序內共用: 指令碼, 子指令碼, Node.js 及 Bun 指令碼, 網頁與 MCP Server 等的截圖共用一次授權, 不再相互中斷, images.getScreenCaptureOptions 可得知是否共用及參與者數 (可在設定中關閉) (入口: 設定 > 指令碼執行 > 螢幕捕獲工作階段共用)
* `最佳化` 多個指令碼共用螢幕捕獲工作階段時同一時間只允許一個螢幕錄製, 其他指令碼開始錄製時報錯並註明正在錄製的一方, 錄製期間其他指令碼的 captureScreen 傳回錄製中的畫面
* `最佳化` images.captureScreen 更快: 畫面靜止時幾乎立即傳回最新一幀, 多個指令碼同時截圖時不再排隊, 取不到新畫面時 (如螢幕關閉) 更快傳回上一張截圖; Node.js 及 Bun 指令碼的截圖同樣適用
* `最佳化` images.captureScreen 自動申請螢幕捕獲被拒絕或逾時後, 同一次執行中不再反覆彈出授權視窗, 而是拋出寫明原因的異常 (明確呼叫 images.requestScreenCapture 可重新申請) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `最佳化` 專案主指令碼不在專案根目錄時, 主指令碼中以相對路徑 require 的模組先在專案根目錄下尋找, 找不到時再到主指令碼所在目錄下尋找
* `最佳化` app.launch / launchPackage / launchApp 啟動失敗或可能被系統攔截時在主控台輸出警告, 說明原因與處理方法 (如缺少 "顯示在其他應用上層" 權限), 傳回值不變 (參閱 專案文件 > [啟動失敗或介面未開啟](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `最佳化` http 模組的 client.proxy 可寫作 "host:port", "socks5://host:port", "direct" 等字串, 請求選項增加僅對目前請求生效的 proxy, 取值有誤時錯誤訊息列出可用寫法 (參閱 專案文件 > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `最佳化` gallery.convert 的 targetBytes 與 quality 選項可用於 PNG 輸出, 得到有損壓縮的 PNG (需要 3-Maple Image 3.5.0 或以上版本)
* `最佳化` 外掛下載更可靠: 無法連線 raw.githubusercontent.com 時改從 jsDelivr 鏡像取得外掛清單, 下載中斷時自動重試並從中斷處續傳, 仍失敗時顯示失敗詳情, 可複製下載連結或改用瀏覽器, 系統下載管理器下載
* `最佳化` 外掛中心的安裝與更新改為在背景下載, 進度顯示在列表項中, 可同時下載多個外掛, 離開外掛中心不中斷; 安裝前核對安裝包的大小, 套件名稱, 版本與簽章, 安裝包經驗證後保留, 取消或失敗後再次安裝無需重新下載
* `最佳化` 外掛中心列表項更緊湊: 右側固定顯示主操作 (安裝按鈕或啟用開關) 與 "更多" 兩個按鈕, 外掛標題以顏色表示新安裝, 啟用失敗與已停用等狀態, 點按列表項其他位置即可檢視詳情
* `最佳化` 外掛中心中本機已安裝但未被外掛索引收錄的舊版 SDK 外掛 (如 Auto.js Pro 時期的外掛), 描述位置顯示 "[ 舊版 SDK 插件 ]", 不再顯示 "[ 未知描述 ]"
* `最佳化` 外掛中心的外掛設定頁調整: 沒有啟動器入口的外掛無法開啟 "顯示啟動器圖示", "隱藏外掛" 改為 "顯示外掛" 開關, 分組順序調整, 3-Adapt A11y 的 "進階保護" 僅在 Android 17 或以上版本顯示
* `最佳化` 外掛使用說明頁面可分別複製內容, Markdown 或所選程式碼區塊, 發行歷史頁面以外掛名稱為副標題, 離線時顯示外掛內建的發行歷史
* `最佳化` TypeScript Engine 外掛拒絕編譯時 (如系統 WebView 版本過低), 主控台首行與 toast 顯示外掛給出的原因, 不再一律提示 TypeScript 編譯外掛不可用
* `最佳化` 外掛安裝精靈的外掛描述開關預設開啟並記住選擇, 在任何預設設定下均可勾選其他外掛, 手動調整後顯示 "自訂"
* `最佳化` 外掛中心選單與外掛安裝精靈增加 "從 6.7 升級至 6.8" 選項, 用於開啟專案文件中的升級說明 (改由外掛提供的功能與對應外掛, 常見錯誤訊息的含義, 外掛安裝失敗的處理方法等)
* `最佳化` 程式碼生成模型與編輯器字型下載中斷時自動重試並從中斷處續傳, 一個下載網址失敗時改用下一個
* `最佳化` 對話方塊中沒有專門指定顏色的按鈕, 核取方塊, 選項按鈕, 輸入框與連結跟隨主題色 (此前固定為藍色), 並依對話方塊背景自動調整以確保看得清楚 (指令碼以 dialogs 模組建立的對話方塊不變)
* `最佳化` 設定頁面增加 "開發者" 分類, 顯示原先隱藏的 "開發者選項" 入口; 開發者選項重新分類, "AI 服務設定" 與 "郵件設定" 改在 3-Stone AI 與 3-Stamp Mail 外掛自身的介面中設定, "GitHub Token" 移至 外掛中心設定 > 線上外掛來源
* `最佳化` "關於" 頁面的 "問題反饋" 按鈕改為 "GitHub 專案" (開啟專案首頁); "關於應用與開發者" 設定的長按說明移除 "加入群組" 按鈕, 該說明與 "文件源" 設定的長按說明註明 AutoJs6 已停止維護
* `最佳化` "關於" 頁面的 "許可資訊" 清單補全 AutoJs6 實際使用的開源程式庫及其授權 (原有 21 項, 新增 43 項)
* `最佳化` 無障礙受限設定可透過 Shizuku 或 Root 自動解除, 無障礙服務管理器只在確認受限時醒目顯示, 無法解除時提供手動處理方法
* `最佳化` auto(mode) (如 auto("fast")) 與 auto() 一樣確保無障礙服務已啟用, 未啟用且無法自動啟用時開啟無障礙設定並停止指令碼 (參閱 專案文件 > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `最佳化` 日誌頁的日誌在應用程式重新啟動或被系統結束後仍可檢視, 頁面重建後保留捲動位置與文字大小, 長按日誌條目可多選並複製或分享
* `最佳化` 日誌中 "runtime 未被回收" 警告註明記憶體診斷頁的位置, 點按即可開啟
* `最佳化` 客戶端模式與服務端模式識別 AutoJs6 JetBrains 外掛 (用於 IntelliJ IDEA, WebStorm 等), 提示與管理器顯示 IDE 名稱與版本, 並向 IDE 回報指令碼的開始與結束, 可用 IDE 的停止按鈕停止指令碼
* `最佳化` 打包應用的專案或輸出位置在共用儲存空間中而 AutoJs6 未取得 "所有檔案存取權" 時, 彈出說明對話方塊並可直接授權
* `最佳化` "打包應用" 頁面的簽名方案只選 "V1" 時, 打包失敗對話方塊說明原因 (只有 V1 簽名的應用程式無法在 Android 11 或以上版本安裝) 並提示改選包含 V2 的方案
* `最佳化` 打包應用不再宣告 AutoJs6 自身的頁面與入口 (主頁, 設定, 編輯器, 外掛中心, 桌面小工具, Tasker 外掛等), app.startActivity 等只能開啟打包應用自己的設定頁與日誌頁, 佈局分析不再提供 "生成程式碼"
* `最佳化` 打包應用不再內建 DEX 編譯器, 專案內的 jar 與 aar 在打包時預先轉換為 DEX; 執行時才取得的 jar 需在 "打包應用" 頁面勾選 "執行時 DEX 編譯" 選項
* `最佳化` 打包應用不再包含只供 AutoJs6 使用的介面, 伴生包, 檔案管理器, 外掛中心, 打包與編譯程式碼及相關的程式庫, 也不再包含 Python, Lua, QuickJS, AutoJs4, Java 與 Kotlin Runtime 外掛的用戶端程式碼, 連同不再內建 DEX 編譯器合計約小 17 MB; 指令碼用到這些功能或程式庫時, 錯誤訊息說明它們只能在 AutoJs6 中使用 (參閱 專案文件 > [打包應用中沒有的 AutoJs6 頁面與類別](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb)) (參閱 專案文件 > [打包應用不包含的程式庫](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `最佳化` 打包應用中 camera, gallery, terminal, yolo, installer, plugins.tools, 以及 alarms, video, audio, files.batchRename 與 ai.agent 需要外掛的部分無法使用: 狀態查詢傳回無法使用, 其餘呼叫拋出代碼為 PACKAGED_APP_UNAVAILABLE 的錯誤 (alarms.system, video.record 與 audio.record 照常可用) (參閱 專案文件 > [打包應用中沒有的 AutoJs6 頁面與類別](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `最佳化` 專案配置頁移除不起作用的 "穩定模式" 核取方塊, 範例程式碼中 "布局" 下 3 個專案的 project.json 改用規範鍵名 (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `最佳化` 專案配置頁增加更多可直接編輯的項目 (專案類型, 執行配置, 啟動頁標語及預設收合的 "打包選項"), 選單增加 "編輯 project.json", 從編輯器返回時頁面重新讀取檔案
* `最佳化` 專案配置頁與打包頁儲存 project.json 時保留頁面未涉及的鍵及其原有位置, abis 中寫 arm64 時識別為 arm64-v8a
* `最佳化` 預設指令碼工作目錄在已取得儲存空間權限時自動建立, 不再顯示 "目錄不存在"; 未取得權限時檔案管理器說明所需權限並提供 "授予權限" 按鈕
* `最佳化` 檔案管理器的 "目錄存取權限" 對話方塊改為帶圖示的選項清單, 每項附用途說明與狀態, 無法使用的選項以灰色顯示並說明原因
* `最佳化` 檔案管理器的路徑選單重新排列: 按鈕分兩列並精簡文字, Android/data 等收入預設收合的 "更多", 開啟對話方塊或設定頁時選單保持開啟, 在寬螢幕裝置上顯示在路徑列末端
* `最佳化` 檔案管理器頂部路徑列長按任一段即可複製從根目錄到該段的完整路徑
* `最佳化` 檔案管理器的 "編輯備份" 更名為 "特權編輯備份" 並說明用途 (用 Shizuku / Root 編輯前自動儲存的副本), 未取得授權時該項以灰色顯示並註明原因
* `最佳化` 檔案管理器的項目按鈕調整: 點按安裝包, 圖片與影音檔案時顯示資訊, 檢視與播放改用項目上的按鈕, 圖片項目增加 "編輯", 專案資料夾項目增加 "執行" 與 "編輯", 檔案項目不再顯示外掛圖示
* `最佳化` 檔案管理器中外掛提供的動作或壓縮檔操作失敗時, 提示改用介面語言並說明原因與處理方法, 不再顯示英文的內部錯誤訊息; 壓縮檔中的資料夾無法讀取時可直接重新開啟壓縮檔
* `依賴` 本地化 CircularReveal 版本 2.0.1
* `依賴` 本地化 commonmark-java 版本 0.9.0
* `依賴` 本地化 EasyWindow (for Toaster) 版本 10.3
* `依賴` 本地化 Toaster 版本 12.6
* `依賴` 附加 SLF4J API 版本 1.7.21

# v6.8.0

###### 2026/11/03 - 部分功能外掛化, 謹慎升級

* `提示` 部分內建功能改由獨立外掛提供 (如 OCR, 條碼識別, OpenCV, OpenCC, 拼音, MediaInfo, 終端及離線專案文件), 使用前需在外掛中心安裝並啟用對應外掛
* `提示` Rhino 引擎的 Promise 及部分語法行為改為與 ECMAScript 規範一致 (如 Promise 回撥改為微任務執行, 為 const 變數重新賦值時丟擲 TypeError), 依賴舊行為的指令碼可能需要調整
* `提示` console 控制元件及控制檯浮動視窗改為顯示目前指令碼日誌, 全域日誌可透過 globalconsole 控制元件或日誌頁面檢視
* `提示` 打包應用的目標 SDK 版本由 29 調整為 37, 共享儲存及本地網路訪問需按系統要求授權
* `提示` 打包應用使用 images 等依賴 OpenCV 的功能時, 需在打包時勾選 OpenCV 外掛
* `新增` 設定精靈, 用於首次使用時依次完成權限申請及外掛安裝, 首次啟動後主頁以歡迎提示提供入口 (入口: 設定頁面 > 配置 > 設定精靈)
* `新增` 外掛安裝精靈, 用於按分類勾選並批次安裝官方外掛, 具備 Shizuku/Root/Dhizuku 授權時可透過 3-Setup Installer 外掛靜默安裝 (入口: 設定精靈/主頁外掛標籤頁懸浮按鈕選單/外掛中心 "+" 選單)
* `新增` 權限申請精靈, 用於勾選所需權限並依次申請, 內建 "標準"/"最小"/"全部" 配置並支援自定義配置 (入口: 設定精靈/主頁抽屜 "權限" 分組標題按鈕)
* `新增` Rhino 引擎支援 class 語法, 包括欄位, 靜態塊, 私有成員及繼承 Error/Array/Map 等內建型別, 並可繼承 Java 類與介面 (參閱 專案文件 > [類語法](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `新增` Rhino 引擎支援 async/await, 包括 async 函式, async 箭頭函式, async 方法, async 產生器及 for await (參閱 專案文件 > [async/await 與 continuation](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `新增` Node.js Runtime 及 Bun Runtime 外掛, 用於執行 Node.js 及 Bun 的指令碼和專案, 可呼叫 AutoJs6 的自動化, 影像, 介面及檔案等大部分指令碼能力
* `新增` Python Runtime, Lua Runtime 及 QuickJS Runtime 外掛, 用於執行 Python, Lua 及 QuickJS (JavaScript) 指令碼
* `新增` Java Runtime 及 Kotlin Runtime 外掛, 用於編譯並執行 Java/Kotlin 原始碼 (Java 需要 Android 7+, Kotlin 需要 Android 8+)
* `新增` TypeScript Engine 外掛, 用於編譯並執行 TypeScript 檔案及專案, 支援型別檢查及 UI 模式 TSX 佈局, 定時任務, 快捷方式及日誌頁面也可執行 TypeScript
* `新增` ai 模組, 用於透過 AI 提供方外掛 (如 3-Stone AI) 呼叫本地或線上大模型, 支援流式輸出, 持久工作階段及結構化 JSON 結果 (參閱 範例程式碼 > ai)
* `新增` ai.agent 指令碼 API, 用於啟動及控制 3-Stove Agent 智慧體任務 (支援計劃模式及後臺任務), 指令碼也可登記為供智慧體呼叫 (需要 3-Stove Agent 外掛) (參閱 範例程式碼 > agent)
* `新增` MCP Server 外掛, 用於透過 MCP 客戶端訪問 AutoJs6 的指令碼, 檔案及裝置操作能力 (入口: 主頁抽屜/外掛中心)
* `新增` compose 模組, 用於以 Jetpack Compose 構建介面, 懸浮窗及對話方塊, 程式碼編輯器可在 3-Block Compose 視覺化設計器中開啟並編輯介面 (需要 3-Block Compose 外掛) (參閱 範例程式碼 > 3-Block Compose)
* `新增` speech 模組, 用於離線語音識別, 喚醒詞檢測, 語音合成, 說話人識別及音訊分析 (需要 3-Macaw Speech 外掛) (參閱 範例程式碼 > 3-Macaw Speech)
* `新增` 3-Shell Terminal 外掛, 用於在應用內使用終端, 指令碼可透過 terminal 全域物件管理終端工作階段 (入口: 主頁抽屜/專案工具欄/檔案管理器目錄選單) (參閱 範例程式碼 > 終端)
* `新增` installer 模組, 用於安裝, 更新及解除安裝應用, 支援 Shizuku/Root/Dhizuku 靜默操作 (需要 3-Setup Installer 外掛) (參閱 專案文件 > [安裝器](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `新增` mail 模組, 用於郵件收發, 查詢, 附件下載及新郵件監聽 (需要 3-Stamp Mail 外掛) (參閱 專案文件 > [郵件](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `新增` epub 模組, 用於讀取電子書內容及開啟閱讀器 (需要 3-Folio EPUB 外掛) (參閱 專案文件 > [電子書](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `新增` gallery 模組, 用於選擇, 檢視, 編輯及轉換圖片 (需要 3-Maple Image 外掛) (參閱 專案文件 > [相簿](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `新增` imgui 全域物件, 用於以 Dear ImGui 構建懸浮窗及全屏介面 (需要 ImGui 外掛)
* `新增` yolo 模組, 用於透過 YOLO 外掛進行目標檢測 (參閱 專案文件 > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `新增` files.batchRename 方法, 用於按查詢與替換, 正規表示式, 計數器及日期等規則批次重新命名檔案, 支援預覽及撤銷 (需要 Batch Rename 外掛) (參閱 專案文件 > [檔案](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `新增` plugins.tools 模組, 用於列出並呼叫外掛提供的工具 (需要提供工具的外掛) (參閱 專案文件 > [外掛](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `新增` images.quantize/quantizeToFile 方法及 images.save 等方法的量化選項, 用於壓縮 PNG 影像 (需要 Image Quantization 外掛)
* `新增` flow 模組及 waitAsync 全域方法, 用於以鏈式寫法編排等待與操作, 支援分支, 迴圈, 超時, 重試及取消 (參閱 專案文件 > [流程](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `新增` smartClick/scrollUntil/typeInto/launchAndWait 等自動化方法及 waitForIdle/waitForToast 等等待方法, 用於控制元件點選, 滾動查詢, 文字輸入及應用切換 (支援 Flow 鏈式呼叫)
* `新增` select 方法支援字串選擇器語法, 可組合屬性, 正規表示式及布林條件
* `新增` UiObject 及控制元件集合增加 isStale/waitUntilGone/toJSON/first/last/clickEach 等方法, 用於節點狀態等待, 序列化及逐控制元件操作
* `新增` auto.findWindows/explain/dump 方法, 用於按條件獲取視窗, 診斷選擇器及匯出節點樹
* `新增` shell.spawn/shizuku.spawn 方法, 用於以程序執行命令並即時讀取輸出, 支援寫入輸入, 偽終端及結束程序 (adb 選項與 shizuku.spawn 需要 Shizuku, root 選項需要 Root 權限)
* `新增` Shell 構造器支援 { cmd, root, adb, pty, env, cwd } 選項物件, 並增加 $shell.setDefaultOptions/checkAccess 等方法 (相容 Auto.js Pro)
* `新增` settings 模組, 用於讀取, 修改及按分類匯出應用設定 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [設定](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `新增` work_manager 模組, 用於管理定時任務及廣播任務 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `新增` power_manager 模組, 用於查詢及申請忽略電池最佳化 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `新增` memory 模組, 用於在指令碼中讀取 AutoJs6 的記憶體診斷資料, 如記憶體快照, 未被回收的指令碼執行時及 hprof 堆轉儲 (參閱 專案文件 > [記憶體](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新增` tts 模組, 用於文字轉語音 (參閱 專案文件 > [文字轉語音](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `新增` pangu 全域物件, 用於中西文混排的間距處理及檢查 (參閱 專案文件 > [文字間距](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `新增` colors 模組增加 distance/blend/contrast/harmony 等方法及 colors.theme 物件, 用於顏色計算, 配色生成, OKLab/OKLCH 色彩空間轉換及修改應用主題色 (參閱 範例程式碼 > 影像與顏色)
* `新增` images.countPointsByColor/getMeanColor 方法, 用於統計匹配顏色的畫素數量及獲取平均顏色
* `新增` device.getMarketName 方法及 device.pageSize 屬性 (getter), 用於獲取裝置市場名稱及系統記憶體頁大小 _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `新增` console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible 方法及對應的 console.build 選項參數
* `新增` runtime.loadAar/loadJarWithR8 方法, 用於動態載入 AAR 檔案及藉助 R8 Compiler 外掛載入 JAR 檔案 (後者為實驗性)
* `新增` UI 佈局支援工程 res 目錄中的字串, 顏色, 樣式及圖片等資源, 並可按夜間模式, 語言及螢幕方向等選擇對應的限定符目錄 (參閱 專案文件 > [使用者介面](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `新增` 原生 Android XML 佈局支援更多控制元件屬性, ConstraintLayout/CoordinatorLayout 佈局及 Material 元件 (參閱 專案文件 > [Android XML 屬性](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `新增` ui.useAndroidLayout 方法, 用於啟用 Android 原生布局控制元件支援
* `新增` UI 模式增加 globalconsole 控制元件, 用於顯示全域日誌; console 系列控制元件支援標題, 樣式及輸入欄設定
* `新增` UI 模式的事件監聽器支援掛起協程 (如 dialogs.confirm(...).await()), 需要指令碼專案啟用 continuation 特性 (參閱 專案文件 > [續體](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `新增` sqlite 模組的資料庫回撥支援 onDowngrade 方法, 用於處理資料庫版本降級 (參閱 專案文件 > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `新增` "管理 AutoJs6 設定" 頁面, 用於按分類匯出/匯入應用設定, 還原預設設定及撤銷上次操作, 支援憑據加密儲存及自動備份 (入口: 設定頁面 > 配置 > 管理 AutoJs6 設定)
* `新增` 快捷方式備份功能, 用於自動存檔桌面快捷方式, 支援匯出/匯入及批次還原 (入口: 設定頁面 > 配置 > 快捷方式備份)
* `新增` 無障礙服務管理器, 支援服務啟停, 快取清理, 自檢, 事件監視及診斷資訊複製 (入口: 主頁抽屜無障礙服務條目)
* `新增` 檔案管理器支援檔案多選及批次複製/移動/刪除, 並增加路徑欄, 支援快速跳轉上級目錄, 前進/後退及切換儲存卡
* `新增` 檔案管理器支援透過 Shizuku 或 Root 瀏覽受限目錄並編輯其中的檔案 (需要對應授權, 可存取範圍取決於系統)
* `新增` 檔案管理器指令碼選單增加 "懸浮執行" 選項, 支援透過浮動工具欄執行/停止指令碼, 編輯檔案及檢視日誌
* `新增` 檔案管理器支援透過對應外掛瀏覽壓縮檔案, 預覽 Markdown/HTML 檔案, 檢視圖片, 播放音訊與影片及開啟電子書
* `新增` 檔案管理器支援檢視 APK/APKS/XAPK/AAB 等安裝包的資訊及清單
* `新增` 檔案管理器支援透過 Batch Rename 外掛批次重新命名檔案與資料夾, 可預覽新名稱, 撤銷操作及檢視重新命名歷史 (入口: 多選工具欄/資料夾選單/重新命名對話方塊 "更多" 選單)
* `新增` 檔案管理器指令碼選單增加 "使用 AutoJs4 執行" 及 "使用 AutoJs4 執行並對照" 選項, 用於以 AutoJs4 引擎執行指令碼並比較執行結果 (需要 AutoJs4 Runtime 外掛)
* `新增` 程式碼編輯器支援透過 Ace Editor 外掛使用 Ace 編輯器, 提供程式碼補全, 引數提示, 懸浮文件, 診斷及快捷鍵面板, 可在設定中選擇編輯器引擎
* `新增` 程式碼編輯器支援在編輯器內預覽 ui 模式指令碼的佈局, 點選預覽中的控制元件可跳轉到對應原始碼 (入口: 工具欄 "預覽" 開關)
* `新增` 程式碼編輯器支援底部日誌面板, 並支援指令碼啟停及堆疊幀原始碼跳轉 (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `新增` 程式碼編輯器支援獨立設定頁面, 沉浸式全屏模式及檔案編碼轉換, 並透過資訊欄顯示游標位置及編碼
* `新增` 佈局分析增加搜尋欄及 "複製為選擇器" 功能, 支援節點樹儲存與離線分析, "生成程式碼" 支援更多等待方式, 動作及 Flow 風格
* `新增` 主題色支援自建顏色庫, 可新建, 克隆, 匯入/匯出顏色庫並管理其中的顏色
* `新增` 智慧顏色庫, 可按夜間模式, 時段, 日出日落及電量等狀態自動切換主題色, 內建 "跟隨桌布" 等預設
* `新增` 版本歷史支援版本預覽, 差異比較, 手動快照及版本固定, 回收站支援批次還原及內容預覽, 兩者均可設定保留策略
* `新增` 定時任務支援按月/按年/倒計時任務及重複結束條件 _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `新增` 專案資料夾支援建立定時任務及廣播任務, 廣播任務增加 "郵件到達時" 型別 (需要 3-Stamp Mail 外掛)
* `新增` 主頁抽屜增加 "螢幕取色" 工具 (需要 3-Color Picker 外掛)
* `新增` 開發者選項增加 "記憶體診斷" 頁面, 用於檢視記憶體佔用及已結束但未被回收的指令碼, 支援匯出 hprof 堆轉儲 (入口: 開發者選項 > 記憶體診斷)
* `新增` 開發者選項支援檢視行程退出記錄 (Android 11+), 並增加 "允許 Node.js 指令碼使用 Inspector" 開關, 用於斷點除錯 Node.js 指令碼
* `新增` 程式碼生成模型管理頁, 支援本地匯入, 按需下載, 多版本管理及官方模型更新 (入口: 設定頁面 > 無障礙服務 > 程式碼生成模型)
* `新增` 打包應用支援 Node.js 專案及指令碼, 執行時需要 Node.js Runtime 外掛
* `新增` 打包應用支援在構建時編譯 TypeScript 專案, 並可加密編譯產物
* `新增` 打包應用配置支援顯示或隱藏日誌及設定啟動器快捷方式 _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `新增` VSCode 外掛連線支援二維碼掃描, 配對確認及區域網發現 (需要 VSCode 外掛 1.1.0+)
* `新增` VSCode 外掛支援遠端檔案管理及裝置指令碼執行 (需要 VSCode 外掛 1.1.0+)
* `新增` 客戶端模式及服務端模式增加連線管理器, 客戶端模式支援意外斷開後自動重連
* `修復` 指令碼結束後或部分頁面關閉後佔用的記憶體未被釋放, 反覆執行時記憶體佔用持續增長的問題 (如使用 threads.start, 定時器, WebSocket, webview 控制元件或 runtime.loadDex 的指令碼) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `修復` AutoJs6 及打包應用遇到較新版本寫入的資料 (如降級安裝後) 時啟動即崩潰, 或版本歷史及回收站等資料無法開啟的問題
* `修復` Android 14+ 申請螢幕捕獲權限時可能因前臺服務啟動異常導致應用崩潰的問題 _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `修復` Android 14+ 螢幕旋轉或畫面靜止後 images.captureScreen 方法丟擲 SecurityException 異常的問題
* `修復` 多執行緒或跨檔案重複呼叫 OCR 時可能反覆申請螢幕捕獲權限的問題 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修復` Paddle OCR 外掛服務斷開後無法恢復或未執行時無法自動喚醒的問題 _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `修復` 部分系統 (如 ColorOS) 上外掛未執行時無法連線, 需在外掛中心手動啟用的問題
* `修復` 打包應用依次使用 Paddle OCR 和 Rapid OCR 時可能崩潰, 以及同時勾選多個版本的 Paddle OCR 外掛時 OCR 不可用的問題
* `修復` app.isInstalled/kill 等方法無法正常使用包名參數的問題 _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `修復` dialogs.multiChoice 方法返回的多選結果被錯誤轉換為字串的問題 _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `修復` 迴圈體中的 const 宣告每輪不重新賦值的問題 (如 for/while 迴圈體中的 `const item = list[i]` 始終為首輪的值)
* `修復` Rhino 引擎的作用域, 引數轉換及部分內建方法 (如 Object.fromEntries, Object.defineProperty) 行為異常的問題 _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `修復` 正規表示式在 Android 7.x 上使用 Unicode 屬性轉義時丟擲異常的問題
* `修復` runtime.loadJar 方法無法載入較高 Java 版本編譯的 class 檔案, 以及 Android 7.x 上 runtime.loadDex/loadJar 可能失敗的問題
* `修復` 協程中的 await 遇到拒絕時不丟擲錯誤, 恢復後再次掛起時指令碼被結束, 以及 Promise 的 wait 方法在指令碼執行緒上一直阻塞的問題
* `修復` 無 Root 權限裝置呼叫 shell 相關方法時可能出現假死的問題
* `修復` 指令碼對話方塊在執行緒結束時關閉, 或停止指令碼時子執行緒仍在處理影像, 可能導致應用崩潰的問題
* `修復` 子執行緒或定時器結束後指令碼偶爾無法自動結束, 以及停止帶有 setInterval 定時器的指令碼時偶爾報錯的問題
* `修復` ui.run, threads.disposable, 阻塞式對話方塊及手勢等方法等待其他執行緒結果時偶爾提前返回或一直阻塞的問題
* `修復` 控制檯浮動視窗的位置與尺寸設定受呼叫順序影響, 以及標題欄拖動可能失效的問題
* `修復` console.log 等方法輸出物件或陣列時字串值缺少單引號包裹, 與 Auto.js 4 的格式不一致的問題
* `修復` http 請求的不安全選項可能使後續請求跳過證書校驗, 以及正式版本的 HTTP 請求可能被網路安全配置意外攔截的問題
* `修復` http.getAsync 等方法返回的 Promise 在 then 回撥中讀取回應內容時丟擲 NetworkOnMainThreadException 的問題
* `修復` UI 模式 WebView 控制元件的檔案選擇器無法正常開啟的問題
* `修復` UI 模式 list/grid 控制元件項目範本中的運算式無法存取目前項目物件而導致列表項顯示空白的問題
* `修復` UI 佈局中 RelativeLayout 對齊, paddingHorizontal/paddingVertical 及 scrollbars 等屬性無效或導致佈局載入失敗, 以及 UI 指令碼進入分屏時可能意外退出的問題
* `修復` 選擇器的正則引數, contains 系列選擇器及結果數量限制異常, 以及全域選擇器方法丟擲的異常無法被 try/catch 捕獲的問題
* `修復` UiObject#child/parent 等方法可能無限遞迴, UiObject#clickBounds 方法可能意外結束指令碼事件迴圈, 以及啟用 findOnUiThread 時控制元件查詢可能永久等待的問題
* `修復` 無障礙服務重啟後選擇器查詢返回空結果及事件回撥失效, 以及服務的狀態與啟停和主頁抽屜開關不一致的問題
* `修復` 無障礙服務在連續執行 back 等操作時可能意外中斷的問題 _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `修復` automator 全域操作首次呼叫時可能出現空指標異常, 以及手勢縱座標縮放錯誤的問題
* `修復` 通知觀察器將系統通知誤報為訊息浮動框並遺漏通知事件的問題
* `修復` currentPackage/currentActivity 可能返回已關閉視窗 (如系統介面或桌面) 的包名及 Activity 的問題 (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `修復` images 部分方法可能提前回收影像, 洩漏原生記憶體或因錯誤引數導致應用崩潰的問題
* `修復` images.findImage/matchTemplate/matchFeatures 的匹配結果, 座標精度及排序異常, 以及 images.invert/clip 等方法的處理結果錯誤
* `修復` colors.isSimilar/images.detectColor 的 hs 演算法結果錯誤, 以及 colors.rgb/rgba 無法正確處理小數或百分比分量的問題
* `修復` 透過外部 URI, 後臺或 Tasker 執行指令碼時丟失原始路徑, 副檔名或無法執行的問題 _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `修復` 缺少 /sdcard 連結的裝置 (如 Fire OS) 上透過意圖以 /sdcard 路徑啟動指令碼時找不到檔案的問題 (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `修復` auto 檔案透過檔案管理器, 定時任務或外部意圖執行時被當作 JavaScript 指令碼執行的問題
* `修復` 指令碼專案未按 project.json 指定入口執行, 以及帶 BOM 的指令碼未按實際編碼讀取的問題
* `修復` 外部 URI 匯入可能因檔案名處理不當寫入目標目錄之外或覆蓋同名檔案的問題
* `修復` 檔案管理器將讀取失敗顯示為空目錄, 返回頁面時閃動或重置滾動位置, 以及條目持續顯示灰色背景的問題
* `修復` 版本歷史及回收站還原時可能丟失原有內容, 檔案移動後版本歷史未跟隨, 以及多使用者環境下無法存取的問題
* `修復` 程式碼編輯器在頁面重建後可能丟失游標, 選區或未儲存內容, 以及軟鍵盤遮擋內容區域的問題
* `修復` 主頁抽屜在窄屏下控制元件裁切, 以及主頁關閉或多指觸控時可能導致應用崩潰的問題
* `修復` 主頁抽屜 "前臺時保持螢幕常亮" 的已存設定值無效時可能導致主頁崩潰的問題 (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `修復` 浮動按鈕選單顯示的最近應用包名及 Activity 資訊異常 _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `修復` 浮動按鈕 "執行指令碼" 對話方塊最小化後可能無法還原的問題 (試修) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `修復` 外掛中心重新整理時可能丟失已安裝外掛, 顯示空白列表或安裝錯誤變體 (如 x86 裝置誤選 x86_64 安裝包) 的問題
* `修復` 外掛授權或暫時無法連線後無法完成啟用, 以及關閉 Offline Docs 外掛後無法再次啟用的問題
* `修復` AutoJs6 更新後首次使用 Shizuku 相關功能時報告無法使用 Shizuku 服務的問題
* `修復` AutoJs6 被強制停止後, 經 Shizuku 啟動的命令 (如音量鍵監聽) 仍在後臺執行並逐次累積的問題 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修復` 僅具備 Shizuku 權限時 RootAutomator 建立失敗, 以及錄製指令碼結束後輸入事件監聽程序未退出的問題
* `修復` 設定頁面 "使用 '音量加' 鍵控制指令碼執行" 開關開啟後需重啟應用才能生效的問題
* `修復` APK 打包取消時誤報構建失敗, 以及簽名證書校驗和 Android 9-11 簽名識別異常的問題
* `修復` 打包應用缺少執行時元件時 shell 原生庫可能缺失導致崩潰, 以及打包的 UI 指令碼啟動時偶發空白頁面後退出的問題
* `修復` 後臺安裝 APK 時無法繼續確認安裝的問題
* `修復` VSCode 外掛儲存專案時已刪除檔案仍殘留在裝置中的問題 _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `修復` VSCode 外掛接收專案歸檔時可能因日誌處理導致記憶體不足的問題 _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `修復` VSCode 外掛的失效連線阻塞日誌傳送, 導致新連線無法接收日誌的問題 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修復` 檢查更新時未按裝置 ABI 優先順序選擇安裝包的問題
* `修復` 螢幕座標換算 (cXy/cYx/setScaleBases) 異常, 以及自然方向為橫屏的裝置上 device.width/height 寬高互換的問題
* `修復` device.keepAwake/keepScreenOn/keepScreenDim 未指定超時時喚醒鎖在指令碼結束後仍未釋放的問題
* `修復` IntelliJ IDEA/Gradle 構建專案時模組依賴, SDK 及打包範本路徑解析異常的問題
* `最佳化` 延遲初始化非關鍵元件以提升應用啟動速度
* `最佳化` 應用啟動時不再自動彈出權限申請對話方塊, 缺少所有檔案管理權限時改為在主頁顯示可直接授權的提醒
* `最佳化` 應用及打包應用適配 Android 17 及 16 KB 記憶體頁裝置
* `最佳化` 精簡安裝包內的依賴, 語言資源及影像資源以縮減檔案體積
* `最佳化` 完善介面, 異常訊息及引擎錯誤訊息的多語言顯示
* `最佳化` 檢查更新透過 GitHub REST API 獲取版本與安裝包資訊
* `最佳化` 應用內建簡體中文及英文發行歷史, 其他語言支援線上獲取與快取
* `最佳化` 外掛化離線專案文件 (Offline Docs 外掛), 支援獨立安裝及更新
* `最佳化` 外掛化打包範本 (APK Builder Template 外掛), 打包時校驗範本相容性
* `最佳化` 外掛化 ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization 相關功能
* `最佳化` 外掛化 OpenCC/Pinyin/Pinyin4j/MediaInfo 相關功能
* `最佳化` APK 安裝改由 3-Setup Installer 外掛提供安裝對話方塊, 外掛不可用時使用系統安裝器, APKS/XAPK 等分包容器需要該外掛才能安裝
* `最佳化` 外掛中心完善線上安裝與更新, 變體選擇, 排序, 外掛設定及發行歷史顯示, 並提升列表載入及重新整理的流暢度
* `最佳化` 官方外掛安裝後預設啟用, 主題色, 夜間模式及語言跟隨 AutoJs6 設定
* `最佳化` 外掛中心臨時置頂新安裝的外掛並標出 "新安裝" 或 "啟用失敗"
* `最佳化` 主頁外掛標籤頁浮動按鈕選單優先顯示安裝精靈及外掛庫, 長按浮動按鈕可進入外掛中心
* `最佳化` Rhino 引擎同步上游, 支援 new.target 及 Uint8Array 的 Base64/Hex 轉換等新特性, 並提升指令碼啟動效率及相容性
* `最佳化` Rhino 引擎的解構, 展開, 可選鏈, Proxy/Reflect, BigInt 及塊級函式宣告等行為與 ECMAScript 規範一致
* `最佳化` 全域 Promise 統一為 Rhino 內建實現, 增加 Promise.any/withResolvers/try 方法, 未處理的拒絕在控制檯輸出錯誤
* `最佳化` 移除內建的 com.stardust 相容類副本, 以 com.stardust 字首引用的類名改為對映到 AutoJs6 的同名實現 (參閱 專案文件 > [AutoJs4 執行時](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `最佳化` 檔案日誌改用內建實現, 保留已文件化的配置選項及常用 PatternLayout 格式, 其他 Log4j API 不再提供
* `最佳化` ocr 模組預設按 ML Kit/Paddle/Rapid 順序自動選擇已安裝的引擎, Paddle 引擎支援按語種 (profile) 選擇外掛及 useCls 文字方向分類選項引數
* `最佳化` pinyin/pinyin4j/opencc 模組支援自定義讀音詞典, 多種羅馬字方案, 批次轉換及鏈式轉換
* `最佳化` images.matchTemplate/matchFeatures 等方法支援更多引數, 多點找色, 範本匹配及特徵匹配提升執行效率與結果準確性
* `最佳化` images.captureScreen 方法在畫面靜止時及時重新整理取幀, images.requestScreenCapture 方法只申請共享整個螢幕, 避免 Android 14+ 選擇單個應用後截圖與座標不對應
* `最佳化` runtime.loadJar 方法支援藉助 DEX Compiler 外掛載入 JAR 檔案 (實驗性, 預設關閉)
* `最佳化` KeyCode 方法提升引數相容性並支援使用 Shizuku 權限傳送鍵碼指令 _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `最佳化` shell 函式支援 adb 選項, 用於經 Shizuku 執行命令 (相容 Auto.js Pro)
* `最佳化` 無障礙服務支援使用 Shizuku 自動啟用
* `最佳化` device.getAndroidId 方法支援 useSystemId 引數, 用於在 Android 8.0+ 上透過 Shizuku/Root 獲取系統值
* `最佳化` 恢復 console.rawInput/input 方法, 支援透過控制檯輸入欄讀取文字或求值表示式
* `最佳化` 控制檯浮動視窗增加統一操作選單, 支援調整大小及配置時間, 著色, 字號與透明度
* `最佳化` media.playMusic 方法支援前臺播放, 音訊焦點及通知欄控制
* `最佳化` 原生 Android XML 佈局中無法設定的屬性改為跳過並在控制檯警告, 不再導致整個佈局載入失敗
* `最佳化` 程式碼編輯器統一主題配色及選單佈局, 提升開啟檔案時的顯示速度, 執行指令碼後執行按鈕切換為停止按鈕
* `最佳化` 檔案管理器統一檔案預覽及外掛操作入口, 列表重新整理時保留滾動位置
* `最佳化` 版本歷史避免重複快照, 回收站還原到新路徑時同步遷移版本歷史
* `最佳化` 佈局分析層次視圖支援屬性摘要, 父級高亮及逐級選擇父控制元件
* `最佳化` 主頁抽屜的 "連線到電腦" 分組更名為 "遠端連線"
* `最佳化` 浮動按鈕及相關視窗跟隨應用語言與夜間模式
* `最佳化` 預設顏色庫的亮色與暗色視窗背景合併為 "背景色" 一項, 可選擇自動跟隨或自動反色, 升級前的選擇保持不變
* `最佳化` VSCode 外掛連線增加心跳檢測及資料長度校驗 _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `最佳化` VSCode 外掛儲存檔案時支援按相對目錄結構儲存到工作目錄 _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `最佳化` 範例程式碼增加 3-Block Compose, 語音, 自動化流程, 控制檯互動及電子書操作範例
* `最佳化` Gradle 構建支援動態匹配 Kotlin/KSP/AGP/R8 相容版本, 平台相容資料遷移至 AutoJs6-Gradle-Platform-Versions 專案
* `依賴` 模組化 Android AXML
* `依賴` 模組化 Android ARSC Editor
* `依賴` 模組化 APK Signer
* `依賴` 模組化 APK Verifier
* `依賴` 模組化 ARSCLib 版本 1.3.8
* `依賴` 模組化 Image Quantization 版本 2.17.0
* `依賴` 模組化 OpenCV 版本 4.8.0
* `依賴` 附加 juniversalchardet 版本 2.0.4
* `依賴` 附加 AndroidX AsyncLayoutInflater 版本 1.1.0
* `依賴` 附加 AndroidX Test Ext JUnit 版本 1.3.0
* `依賴` 附加 ZXing Android Embedded 版本 4.3.0
* `依賴` 附加 Android Hidden API Bypass 版本 6.1
* `依賴` 附加 NDK 版本 28.2.13676358 與 CMake 版本 3.22.1
* `依賴` 替換 Desugar JDK Libs 版本 2.1.5 為 Desugar JDK Libs NIO 版本 2.1.5
* `依賴` 升級 Android SDK 版本 36 -> 37
* `依賴` 升級 Gradle 9 版本 9.4.0 -> 9.7.1
* `依賴` 升級 AndroidX Lifecycle 版本 2.6.2 -> 2.9.4
* `依賴` 升級 AndroidX SavedState 版本 1.2.1 -> 1.3.2
* `依賴` 升級 AndroidX Emoji2 版本 1.3.0 -> 1.4.0
* `依賴` 升級 AndroidX Window 版本 1.0.0 -> 1.5.0
* `依賴` 升級 Rhino 版本 2.0.0-SNAPSHOT (上游快照 2025/12/22 -> 2026/10/31)
* `依賴` 移除 Android Annotations 版本 4.8.0
* `依賴` 移除 Android dx 版本 1.14
* `依賴` 移除 AndroidX AppCompat (Legacy) 版本 1.0.2
* `依賴` 移除 AndroidX MultiDex 版本 2.0.1
* `依賴` 移除 Apache Commons Lang3 版本 3.18.0
* `依賴` 移除 APK Parser 本地模組
* `依賴` 移除 Commons IO 版本 2.8.0
* `依賴` 移除 Flexmark Java HTML to Markdown 版本 0.64.8
* `依賴` 移除 GitHub API 版本 1.306
* `依賴` 移除 Glide KSP 版本 5.0.5
* `依賴` 移除 ICU4J 版本 77.1
* `依賴` 移除 Jackson DataBind 版本 2.13.4.2
* `依賴` 移除 Jaredrummler Android Device Names 版本 2.1.1
* `依賴` 移除 JavaMail for Android 本地庫
* `依賴` 移除 JCIP Annotations 版本 1.0
* `依賴` 移除 Jieba Analysis 版本 1.0.3-SNAPSHOT (modified)
* `依賴` 移除 JUnit Jupiter 版本 5.13.4
* `依賴` 移除 Log4j 版本 1.2.17
* `依賴` 移除 Android Logging Log4j 版本 1.0.3
* `依賴` 移除 MLKit Barcode Scanning 版本 17.3.0
* `依賴` 移除 MLKit Text Recognition Chinese 版本 16.0.1
* `依賴` 移除 OpenCC 版本 1.2.2
* `依賴` 移除 Pinyin4j 版本 2.5.1
* `依賴` 移除 Rapid OCR 本地庫
* `依賴` 移除 Retrofit2 Converter Gson 版本 3.0.0
* `依賴` 移除 Retrofit2 Kotlin Coroutines Adapter 版本 0.9.2
* `依賴` 移除 Spongy Castle Prov 版本 1.58.0.0
* `依賴` 移除 Tiny Sign 版本 0.9

# v6.7.0

###### 2026/03/14

* `新增` 外掛中心功能, 支援外掛的安裝/解除安裝/更新等操作 (入口: 主頁抽屜按鈕/主頁標籤頁)
* `新增` 設定頁面啟動器快捷方式增加 "外掛" 選項, 用於透過快捷方式跳轉到外掛中心頁面
* `新增` 版本歷史功能, 支援檢視/恢復可編輯檔案的歷史版本 (入口: 主頁抽屜按鈕/檔案管理器選單/程式碼編輯器選單)
* `新增` 程式碼編輯器增加 "多功能鍵盤" > "符號設定" 選單項, 支援符號編輯及按配置級別建立/匯入/匯出符號
* `新增` 回收站功能, 支援檢視/恢復已刪除的檔案/資料夾 (入口: 主頁抽屜按鈕)
* `新增` Paddle OCR (PP-OCRv5) 外掛, 用於光學字元識別
* `新增` cvt 模組, 用於資料單位轉換 (參閱 專案文件 > [單位轉換](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `新增` cvt.bytes 方法, 用於位元組資料單位轉換 (參閱 專案文件 > [單位轉換](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `新增` fmt 模組, 用於資料格式化 (參閱 專案文件 > [格式化](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `新增` fmt.bytes 方法, 用於位元組資料格式化 (參閱 專案文件 > [格式化](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `新增` zip 模組, 用於檔案壓縮與解壓縮操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip))
* `新增` mediainfo 模組, 用於檢視媒體檔案的詳細資訊 (參閱 專案文件 > [媒體資訊](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo))
* `新增` s13n.bytes 方法, 用於標準化位元組資料 (參閱 專案文件 > [標準化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` app.isDualInstalled 方法, 用於檢測雙開應用是否已安裝 (需要 Shizuku 或 Root 權限) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `新增` device.getSharedDeviceId 方法, 用於跨應用獲取統一共享裝置 ID _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `新增` device.setPointerLocation 等 Toggleable 系列方法, 用於設定或獲取指標位置系統設定項 _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `新增` dialogs.build 方法支援 textAllCaps/(positive/negative/neutral)TextAllCaps 選項參數, 用於控制按鈕文字是否全部大寫
* `新增` images.loadAsync 方法, 用於非同步獲取網路影像資源 _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `新增` ui.getNavigationBarHeight 方法/navigationBarHeight 屬性 (getter), 用於獲取導航欄高度 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新增` ui.getVisible(Status/Navigation)BarHeight 方法/visible(Status/Navigation)BarHeight 屬性 (getter), 用於獲取狀態列或導航欄的可見高度 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新增` http.put/del(ete)/head 方法, 用於傳送不同型別的 HTTP 請求
* `新增` http.getAsync/postAsync/requestAsync 等方法, 用於非同步傳送網路請求 _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `新增` http 模組請求相關方法獲取的 body 物件增加 stream/saveToFile/close 等方法 _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新增` http 模組請求相關方法支援快取控制選項參數 (cacheBody/bodyCacheThresholdBytes)
* `新增` http 模組請求相關方法支援不安全選項參數 (isInsecure/insecure), 用於忽略證書相關異常 _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `新增` http 模組請求相關方法支援 options.client 選項, 用於配置 OkHttpClient.Builder (如 followRedirects 等) _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `新增` auto.state 屬性 (getter) 及 shizuku.state 屬性 (getter), 用於獲取無障礙服務狀態及 Shizuku 服務狀態
* `新增` UiObject#isShifted 方法, 用於檢測控制元件位置變化 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新增` UiObject#snapshot 方法, 用於捕獲控制元件目前狀態 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新增` 等價系列選擇器 (UiSelector#id/text/...) 及包含系列選擇器 (UiSelector#xxxContains) 支援正規表示式參數
* `新增` 選擇器的正規表示式參數支援使用標誌 (i, m, s, u)
* `新增` runtime.(set/is)JavaPrimitiveWrap 方法, 用於設定或獲取 Java 原始型別包裝策略 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新增` autojs.restart/exit 方法, 用於重啟或退出 AutoJs6, 並支援重啟後執行指定指令碼 _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `新增` engines.myEngine().getStartTime() 方法, 用於獲取指令碼引擎啟動時間戳 _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `新增` crash 全域方法, 用於測試崩潰報告頁面
* `新增` structuredClone 全域方法, 用於深複製 JavaScript 物件 (參閱 [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `新增` 正規表示式支援後瞻斷言語法 _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `新增` 檔案管理器增加 "移動到" 及 "複製到" 選單項, 支援操作中止及進度狀態顯示
* `新增` 主頁抽屜增加 "指標位置" 工具
* `新增` 主頁抽屜增加 "所有檔案管理權限" 開關
* `新增` 主頁抽屜增加 "後臺彈出介面" 開關 (針對小米/Vivo 裝置)
* `新增` 設定頁面增加 "Java 原始型別包裝" 設定選項 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新增` 設定頁面增加 "定時任務排程引擎" 設定選項, 支援 AlarmManager/WorkManager/JobScheduler _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `新增` 設定頁面增加 "應用啟動器圖示" 設定選項, 支援自適應圖示/透明背景圖示 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `新增` 設定頁面增加 "重啟策略" 設定選項, 用於配置主頁抽屜重啟按鈕是否使用快速重啟
* `新增` 設定頁面增加 "螢幕捕獲權限申請延遲" 設定選項, 用於避免權限申請視窗遮擋螢幕
* `新增` 打包應用支援開機自啟動並在配置頁面增加開關配置
* `新增` 打包應用支援應用快捷方式 (日誌頁面/設定頁面)
* `新增` 打包應用配置頁面增加撤銷/重做/儲存按鈕
* `新增` 打包應用配置頁面支援配置的建立/修改/刪除/匯入/匯出 _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `新增` Scrapers 工具 (run-scrapers.mjs), 用於自動更新 Gradle 構建資料及 README 通用資料與模板
* `新增` Gradle Wrapper 切換工具 (gradle-wrapper-switcher), 用於切換本地 Gradle 主版本 (如 Gradle 8.x 與 Gradle 9.x)
* `修復` notice 方法參數數量及型別限制錯誤 _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `修復` ui.R 屬性 (getter) 無法正常使用的問題
* `修復` ui.post 方法回呼參數中產生異常時可能靜默失敗的問題
* `修復` isJavaClass/isJavaPackage 等全域方法無效的問題
* `修復` timers.keepAlive 方法 timeout 參數功能無效的問題
* `修復` floaty.window/rawWindow 方法無法接受字串參數的問題 _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `修復` floaty.rawWindow 因傳入錯誤的上下文導致部分控制元件顯示異常的問題
* `修復` util.isString 方法無效的問題
* `修復` util.class[Name]/getClass[Name] 可能返回錯誤結果的問題
* `修復` util.java.array 無法正常使用 Boolean 等型別參數的問題
* `修復` threads.disposable() 返回的物件在存取資料時可能被意外裝箱的問題 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `修復` console.build 方法多次呼叫時, 日誌浮動視窗樣式選項未能正常重置的問題
* `修復` console.build 方法的 (title/content)BackgroundColor 選項導致透明度或著色選項被覆蓋的問題 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `修復` 服務端模式連線時, 旋轉螢幕及切換語言等觸發 Activity 重建的操作導致 VSCode 控制檯無法輸出日誌的問題 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修復` console/toast 等方法顯示 Java Double 時可能丟失末尾零的問題
* `修復` 無法使用 console/toast 等方法顯示 BigInt 資料型別的問題
* `修復` toast 方法因持有 Toast 實例強引用而可能導致記憶體洩漏的問題
* `修復` 部分全域物件可能丟失 JavaScript 原型屬性及方法的問題
* `修復` 使用 XML 語法將 JavaScript 表示式作為屬性值時, this 物件可能出現指向錯誤的問題
* `修復` dialogs.build 方法 linkify 選項參數功能失效的問題
* `修復` dialogs.build 方法可能破壞物件參數原有資料的問題
* `修復` canvas 元素控制元件 setMaxFps 方法內部幀率計算錯誤
* `修復` images.concat 方法縱向拼接時寬度值計算錯誤
* `修復` images.requestScreenCapture 方法呼叫時使用者取消授權可能導致應用崩潰的問題
* `修復` images.captureScreen 方法獲取的截圖可能存在方向錯誤或黑邊填充的問題 _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `修復` images 部分方法使用區域參數時 1 被誤解析為百分比的問題
* `修復` images 部分相關方法出現異常時 oneShot 標記功能失效的問題 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修復` images 部分相關方法可能引發記憶體洩漏的問題 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修復` images.save 及 ImageWrapper#saveTo 方法傳入路徑不存在時無法正常寫入檔案的問題
* `修復` ImageWrapper#recycle 方法回收影像資源功能失效的問題
* `修復` ocr 部分多載方法可能無法正常使用的問題
* `修復` ocr.detect 方法獲得的結果可能與 ocr.mode 不匹配的問題 _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `修復` 部分裝置無法正常初始化 ML Kit OCR 的問題 (試修) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `修復` auto.registerEvent 註冊的無障礙服務事件會被其他指令碼誤清理的問題 _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `修復` Android 10 UiObject#child 方法可能出現 ArrayIndexOutOfBoundsException 異常的問題 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `修復` 內建模組方法呼叫時 Rhino 上下文可能不一致的問題
* `修復` 指令碼建立大量浮動視窗後, 指令碼退出時可能出現視窗殘留的問題
* `修復` 執行專案時 project.json 配置參數可能無法正常解析的問題
* `修復` 專案打包時 project.json 的 excludedDirs 配置參數將導致配置檔案解析失敗的問題 _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `修復` 打包應用無法正常使用 Paddle OCR 與 Rapid OCR 功能的問題
* `修復` 打包應用配置檔案 project.json 中的 key 值可能被意外修改的問題
* `修復` 打包應用配置頁面滑動 "需要的權限" 列表時可能出現核取方塊圖示閃爍的問題
* `修復` Android 7.x 可能無法正常使用打包功能的問題
* `修復` 指令碼專案配置檔案儲存時原始鍵名可能會被修改的問題
* `修復` 指令碼專案配置檔案中構建版本號或構建時間出現較大數字時可能導致應用崩潰的問題
* `修復` 頻繁獲取或重建 ImageReader 時可能因緩衝區暫無可用幀導致應用崩潰的問題
* `修復` 輸入事件觀察器 InputEventObserver 可能導致應用啟動時明顯示卡頓的問題
* `修復` Shizuku 使用者服務行程未能正常結束導致行程堆積的問題 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修復` 發行歷史頁面部分系統因字型差別導致統計資料顯示不完整的問題
* `修復` 部分裝置無法正常觸發檔案管理器功能按鈕點選事件的問題 (試修) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `修復` 檔案管理器搜尋結果展示後點選返回按鈕或切換標籤頁面時可能導致應用崩潰的問題
* `修復` 檔案管理器刪除專案資料夾後 UI 未能自動重新整理的問題
* `修復` 部分裝置程式碼編輯器空行顯示方框字元的問題 (試修)
* `修復` 程式碼編輯器軟鍵盤可能遮擋文字內容的問題
* `修復` 程式碼編輯器在只讀模式下依然可以編輯程式碼內容的問題
* `修復` 程式碼編輯器在只讀模式下點選標題區域及部分選單項導致應用崩潰的問題
* `修復` 程式碼編輯器載入大檔案可能導致應用崩潰的問題 (試修)
* `修復` 程式碼編輯器自動開啟新建檔案時功能按鈕狀態初始化異常
* `修復` 程式碼編輯器編輯檔案時置於後臺可能導致應用崩潰的問題
* `修復` Android 15+ 程式碼編輯器點選 fx 按鈕無法顯示模組函式快捷面板的問題 (試修)
* `修復` ErrorDialogActivity 可能無法正常啟動或短時間自動消失的問題 _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `修復` Canvas 建構函式可接受的參數型別錯誤 _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `修復` 崩潰報告頁面複製詳細資訊功能失效的問題
* `修復` Android 16+ 自定義返回邏輯失效導致返回功能異常的問題
* `修復` 任務面板列表項頻繁變動時可能導致應用崩潰的問題
* `修復` 使用 "三按鈕" 手勢導航時導航欄前景色可能與夜間模式關聯異常的問題
* `修復` APK 檔案型別資訊對話方塊可能無法獲取應用名稱及 SDK 資訊的問題
* `修復` 客戶端模式連線後, 短時間斷開連線並再次連線時, 出現握手超時且難以再次建立連線的問題
* `修復` 客戶端模式連線時, 旋轉螢幕及切換語言等觸發 Activity 重建的操作導致 AutoJs6 總是重建連線的問題
* `修復` 連線 VSCode 外掛時, 多種方式同時連線可能導致日誌列印數量成倍增加的問題
* `修復` 佈局分析頁面生成程式碼時對於集合控制元件可能生成失敗的問題 (試修) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `修復` 設定頁面 "使用 '音量減' 鍵控制錄製" 開關功能失效的問題 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修復` 小米裝置 "顯示在其他應用上層" 開關可能跳轉到錯誤設定頁面的問題
* `修復` 錄製指令碼生成的程式碼檔案可能出現座標數值與螢幕實際畫素值不匹配的問題 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修復` 錄製指令碼生成的程式碼檔案首個行為 (如點選或滑動等) 總是被忽略的問題
* `修復` 浮動按鈕 "執行指令碼" 對話方塊後臺操作檔案時可能導致應用崩潰的問題
* `修復` 主頁活動頁面生命週期結束後重新進入主頁時, 浮動按鈕狀態可能被重置的問題
* `修復` 檢查更新中止下載過程後, 網路資料包依然持續後臺獲取的問題 (試修)
* `修復` 構建工具啟用 isCleanup[Paddle/Rapid]Ocr 配置選項時無法正常完成 Rebuild Project 任務的問題
* `最佳化` 外掛化 Paddle OCR (PP-OCRv3) 相關功能 _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `最佳化` runtime.loadJar 方法增強相容性 (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `最佳化` ui.getStatusBarHeight 方法/statusBarHeight 屬性 (getter) 增強一定程度的相容性
* `最佳化` console.log 等方法列印全域物件 (images, app, ocr 等) 時支援顯示詳細資訊
* `最佳化` 控制檯相關方法列印巨型資料時根據上限適當省略部分內容以降低列印耗時
* `最佳化` 控制檯浮動視窗倒計時起始值由 6 秒增加到 9 秒
* `最佳化` 控制檯浮動視窗內部實現進行無鎖化及佇列化處理以提升其參數設定效率與成功率
* `最佳化` 控制檯浮動視窗背景色彩行為相關 API (透明度/著色/基色) 更符合安卓設計規範 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `最佳化` dialogs.build 方法支援使用 MaterialDialog.Builder 原生選項參數
* `最佳化` dialogs.build 方法 animation/linkify 選項參數支援字串寬鬆匹配
* `最佳化` device.rotation/orientation/width/height 屬性獲取螢幕方向及寬高資料的穩定性與一致性
* `最佳化` app.launchDual/startDualActivity 等方法提升執行效率並增強相容性
* `最佳化` android.graphics.Paint#setColor 支援正常解析 ColorInt/ColorHex/ColorName 等顏色參數
* `最佳化` 內建模組相關方法引數型別的異常訊息增加型別摘要資訊
* `最佳化` 內建模組 (dayjs/cheerio/i18n) 改用全域懶載入以替代指令碼執行模式
* `最佳化` 檔案管理器浮動按鈕展開後點選選單項時最佳化選單收起時機
* `最佳化` 檔案管理器/任務面板支援顯示檔案/任務數量統計資訊
* `最佳化` 程式碼編輯器儲存檔案失敗時自動存為草稿並支援另存為新檔案
* `最佳化` 程式碼編輯器載入大檔案時提升一定程度的流暢度
* `最佳化` 程式碼編輯器 "查詢/替換" 支援狀態持久化及實時顯示搜尋計數資訊
* `最佳化` 程式碼編輯器提示儲存時確保儲存成功後再退出編輯器以降低儲存失敗率
* `最佳化` 程式碼編輯器儲存按鈕的狀態更符合使用者主觀邏輯
* `最佳化` 程式碼編輯器支援 "-", "=", "(", "[", "{", "<" 等按鍵長按功能
* `最佳化` 打包應用打包過程對話方塊增加 "中止" 按鈕
* `最佳化` 打包應用打包過程對話方塊的顯示方式並增加耗時統計
* `最佳化` 打包應用使用新配置安裝時將覆蓋舊應用的相關配置
* `最佳化` 打包應用配置頁面預設勾選必要權限 (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `最佳化` 打包應用配置頁面支援更多選項的讀取及配置 (啟動時顯示日誌/啟動時顯示啟動頁/啟動頁標語文字/...)
* `最佳化` 打包應用設定頁面增加前臺服務開關 _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `最佳化` 指令碼專案配置檔案儲存時增加鍵名衝突檢測機制防止鍵名歧義
* `最佳化` 崩潰報告頁面支援雙指縮放調整字型大小並新增常用功能按鈕
* `最佳化` 應用啟動器圖示支援自適應圖示特性 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `最佳化` Rhino 引擎在泛型簽名解析失敗時回退為原始反射型別以增強低版本安卓系統的反射方法可用性
* `最佳化` 主頁抽屜開關類條目新增分隔線, 支援點選標題文字區域顯示詳情對話方塊並按需支援快捷跳轉系統設定
* `最佳化` 啟動或重啟 AutoJs6 時支援點選主頁抽屜 "客戶端模式" 標題文字區域中止正在嘗試建立的連線
* `最佳化` 客戶端模式連線時支援使用 IPv6 地址及域名地址建立連線
* `最佳化` 客戶端模式連線時支援特殊用途 IPv4 地址 (迴環/廣播/多播/保留/...) 檢測提示
* `最佳化` 客戶端模式連線時支援連線狀態顯示及管理 (修正地址/中止連線)
* `最佳化` 服務端模式連線時支援顯示已建立連線的客戶端數量
* `最佳化` 讀取通知權限支援自動重連機制 ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) 以增強通知監聽相關功能的穩定性
* `最佳化` 浮動按鈕增強後臺啟動 Activity 的安全性以避免應用崩潰
* `最佳化` 浮動按鈕 "更多" 對話方塊使用非同步載入資料方式提升顯示流暢度
* `最佳化` 浮動按鈕 "執行指令碼" 對話方塊增加 "主頁" 選單項
* `最佳化` 浮動按鈕 "執行指令碼" 對話方塊支援最小化及狀態恢復並盡最大努力保持視窗常駐或自動恢復
* `最佳化` 支援使用 Shizuku 權限錄製指令碼及錄製回放 (回放流暢度受一定影響) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `最佳化` 主題色設定頁面定位主題色時使用快速定位方式以提升定位效率
* `最佳化` 使用 [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) 及 [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow) 替代已棄用的 [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager)
* `最佳化` Gradle 構建指令碼提升 7z 格式檔案的解壓效率
* `最佳化` Gradle 構建指令碼支援獲取詳細的 Android Studio IDE 版本 (如 "2025.1.4.7")
* `最佳化` Gradle 構建指令碼支援自動生成 VersionCodesList 類所需資料以降低指令碼啟動延遲
* `最佳化` 使用 [版本目錄 (Version Catalogs)](https://developer.android.com/build/migrate-to-catalogs) 集中管理 Gradle 依賴和外掛版本
* `最佳化` 模組化 Gradle 構建指令碼, 將共享構建邏輯遷移至 build-logic 並抽象為約定外掛
* `最佳化` 使用 Gradle 約定外掛簡化本地 AAR 庫載入邏輯
* `最佳化` 移除 "android.enableJetifier=true" Gradle 配置選項以適配 Gradle 9
* `最佳化` 使用 [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) 替代 sourceCompatibility/targetCompatibility 以降低構建環境差異
* `依賴` 模組化 Expandable Layout 版本 1.6.0
* `依賴` 模組化 Expandable RecyclerView 版本 3.0.0-RC1
* `依賴` 模組化 RecyclerView Flexible Divider 版本 1.4.0
* `依賴` 本地化 Root Shell 版本 1.6
* `依賴` 附加 AndroidX Activity (KTX) 版本 1.12.2
* `依賴` 附加 AndroidX Core (KTX) 版本 1.15.0
* `依賴` 附加 AndroidX Work Runtime 版本 2.11.0
* `依賴` 附加 AndroidX Interpolator 版本 1.0.0
* `依賴` 附加 Room RxJava2 版本 2.8.1
* `依賴` 升級 Android SDK 版本 35 -> 36
* `依賴` 升級 Gradle 8 版本 8.14 -> 8.14.4
* `依賴` 升級 Gradle 9 版本 8.14 -> 9.4.0
* `依賴` 升級 Rhino 版本 1.8.1-SNAPSHOT -> 2.0.0-SNAPSHOT
* `依賴` 升級 Desugar JDK Libs 版本 2.0.4 -> 2.1.5
* `依賴` 升級 Android Material 版本 1.12.0 -> 1.13.0
* `依賴` 升級 AndroidX AppCompat 版本 1.7.0 -> 1.7.1
* `依賴` 升級 AndroidX Room 版本 2.7.1 -> 2.7.2
* `依賴` 升級 AndroidX WebKit 版本 1.13.0 -> 1.14.0
* `依賴` 升級 Material Progressbar 版本 1.4.2 -> 1.6.1
* `依賴` 升級 Apache Commons Lang3 版本 3.16.0 -> 3.18.0
* `依賴` 升級 Retrofit2 Retrofit 版本 2.11.0 -> 2.12.0
* `依賴` 升級 Retrofit2 Converter Gson 版本 2.11.0 -> 2.12.0
* `依賴` 升級 Retrofit2 RxJava2 版本 2.11.0 -> 2.12.0
* `依賴` 升級 Joda Time 版本 2.12.7 -> 2.14.0
* `依賴` 升級 Gson 版本 2.11.0 -> 2.13.1
* `依賴` 升級 ARSCLib 版本 1.3.1 -> 1.3.5
* `依賴` 升級 Jsoup 版本 1.19.1 -> 1.20.1
* `依賴` 升級 JUnit Jupiter 版本 5.10.3 -> 5.13.0
* `依賴` 升級 OpenCC 版本 1.2.0 -> 1.2.2
* `依賴` 移除 Android Support Annotation v7 版本 28.0.0
* `依賴` 移除 Android Support AppCompat v7 版本 28.0.0
* `依賴` 移除 Android Support RecyclerView v7 版本 28.0.0

# v6.6.4

###### 2025/05/31

* `提示` API 變更: ui.(status/navigation)BarAppearanceLight[By] -> ui.(status/navigation)BarIconLight[By]
* `新增` util.dpToPx/spToPx/pxToDp/pxToSp 方法, 用於畫素單位轉換
* `修復` 螢幕旋轉至橫向時子標題可能顯示不完整的問題
* `修復` 螢幕旋轉至橫向時部分頁面內容被側邊導航欄遮擋的問題
* `修復` Android 15 部分頁面狀態列背景著色區域不完整的問題 _[`issue #398`](https://github.com/SuperMonster003/AutoJs6/issues/398)_
* `修復` 程式碼編輯器可能使用置信度不足的編碼寫入檔案導致內容解碼異常的問題 (試修)
* `最佳化` 關於應用與開發者頁面提升佈局適配性並移除不必要的佈局分類
* `最佳化` README.md 專案編譯構建小節增加設定頁面的定位方式 _[`issue #404`](https://github.com/SuperMonster003/AutoJs6/issues/404)_
* `依賴` 附加 AndroidX ConstraintLayout 版本 2.2.1

# v6.6.3

###### 2025/05/27

* `新增` 發行歷史功能, 支援檢視多語言發行記錄及統計資料
* `新增` timers.keepAlive 方法 (已全域化), 用於保持指令碼活躍狀態
* `新增` engines.on('start/stop/error', callback) 等事件監聽方法, 用於監聽指令碼引擎全域事件
* `新增` images.detectMultiColors 方法, 用於多點顏色校驗 _[`issue #374`](https://github.com/SuperMonster003/AutoJs6/issues/374)_
* `新增` images.matchFeatures/detectAndComputeFeatures 方法, 支援全解析度找圖 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](https://github.com/SuperMonster003/AutoJs6/issues/366)_
* `新增` images.compressToBytes 方法, 用於壓縮影像並生成位元組陣列
* `新增` images.downsample 方法, 用於影像降取樣並返回新的 ImageWrapper 物件
* `新增` ui.keepScreenOn 方法, 用於 UI 頁面獲取焦點時保持裝置螢幕常亮
* `新增` ui.root 屬性 (getter), 用於獲取 UI 頁面佈局的 "視窗內容根容器" 節點
* `新增` webview 元素支援基於 JsBridge 的 Web 頁面佈局 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 範例程式碼 > 佈局 > 可互動 HTML/Vue2 + Vant (SFC)) _[`issue #281`](https://github.com/SuperMonster003/AutoJs6/issues/281)_
* `新增` 佈局分析支援控制元件隱藏 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](https://github.com/SuperMonster003/AutoJs6/pull/371)_ _[`issue #355`](https://github.com/SuperMonster003/AutoJs6/issues/355)_
* `修復` 主頁文件標籤及文件活動頁面顯示線上文件時部分內容被系統導航欄遮擋的問題
* `修復` 部分頁面 Toolbar 點選按鈕時可能導致標題點選事件誤觸發的問題
* `修復` 部分裝置程式碼編輯器空行顯示方框字元的問題 (試修)
* `修復` 主題色設定頁面調色盤對話方塊可能無限疊加的問題
* `修復` Android 15 部分頁面狀態列背景顏色可能無法動態跟隨主題色的問題
* `修復` 無障礙服務關閉時音量加鍵停止所有指令碼功能失效的問題
* `修復` 定時任務頁面編輯自定義廣播內容時出現的輸入法遮擋問題
* `修復` webview 元素中的控制元件無法正常啟用輸入法軟鍵盤的問題
* `修復` APK 檔案型別資訊對話方塊可能無法獲取應用名稱及 SDK 資訊的問題
* `修復` 檔案管理器範例程式碼進入專案目錄時可能無法自動載入子目錄檔案內容的問題
* `修復` Android 15 UI 模式頂部內容被狀態列覆蓋的問題
* `修復` dialogs 模組無法正常使用 customView 屬性的問題 _[`issue #364`](https://github.com/SuperMonster003/AutoJs6/issues/364)_
* `修復` dialogs.input 方法的表示式參數可能無法獲得執行結果的問題
* `修復` 使用 JavaAdapter 時導致 ClassLoader 呼叫棧溢位的問題 _[`issue #376`](https://github.com/SuperMonster003/AutoJs6/issues/376)_
* `修復` console.setContentTextColor 方法導致日誌字型顏色丟失預設值的問題 _[`issue #346`](https://github.com/SuperMonster003/AutoJs6/issues/346)_
* `修復` console.setContentBackgroundColor 方法無法接受顏色名稱參數的問題 _[`issue #384`](https://github.com/SuperMonster003/AutoJs6/issues/384)_
* `修復` images.compress 方法實現原理由畫素降取樣修正為編碼品質變化
* `修復` images.resize 方法無法正常使用的問題
* `修復` engines.all 方法可能觸發 ConcurrentModificationException 的問題 _[`issue #394`](https://github.com/SuperMonster003/AutoJs6/issues/394)_
* `修復` README.md 中部分語言日期格式不正確的問題
* `修復` Gradle 構建指令碼可能因獲取到無效庫檔案檔案長度而導致構建失敗的問題 _[`issue #389`](https://github.com/SuperMonster003/AutoJs6/issues/389)_
* `最佳化` 佈局分析選單新增漸變分隔線實現一定程度的功能分組
* `最佳化` 指令碼專案配置檔案 project.json 支援 permissions 選項 (by [wirsnow](https://github.com/wirsnow)) _[`pr #391`](https://github.com/SuperMonster003/AutoJs6/pull/391)_ _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `最佳化` 打包單檔案時自動讀取並勾選已安裝應用的宣告權限 _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `最佳化` 主題色擴充適配範圍並支援更多控制元件型別
* `最佳化` 主頁抽屜在橫向螢幕或超寬螢幕的寬度適應性
* `最佳化` 關於應用與開發者頁面增加水平佈局及小屏佈局適配
* `最佳化` 設定頁面對話方塊相關設定支援 "使用預設值" 選單選項
* `最佳化` 檔案管理器浮動按鈕展開後點選其他區域可自動隱藏
* `最佳化` 使用非同步載入方式一定程度提升檔案管理器列表滑動流暢性
* `最佳化` 程式碼編輯器格式化程式碼支援 `??`, `?.`, `??=` 等運算子
* `最佳化` 程式碼編輯器支援 GB18030, UTF-16 (LE/BE) 及 Shift_JIS 等編碼的檔案讀寫
* `最佳化` 程式碼編輯器支援顯示檔案詳細資訊 (路徑/編碼/換行符/位元組及字元總數等) _[`issue #395`](https://github.com/SuperMonster003/AutoJs6/issues/395)_
* `最佳化` 意圖相關操作 (編輯/檢視/安裝/傳送/播放等) 增加操作異常提示
* `最佳化` webview 元素的 url 屬性支援相對路徑
* `最佳化` ImageWrapper#saveTo 方法的路徑參數支援相對路徑
* `最佳化` images.save 方法使用 quality 參數時支援 png 格式的檔案體積壓縮 _[`issue #367`](https://github.com/SuperMonster003/AutoJs6/issues/367)_
* `最佳化` 已忽略更新記錄及客戶端模式連線地址記錄支援清空操作
* `最佳化` 版本更新資訊支援多語言顯示 (與目前顯示語言同步)
* `最佳化` 指令碼異常訊息在控制檯的顯示內容與格式
* `最佳化` 範例程式碼支援將資料夾重置為初始內容
* `最佳化` APK 檔案簽名資訊提升檢測效率
* `最佳化` APK 檔案型別資訊及媒體檔案型別資訊最佳化對話方塊顯示效率及資訊展示邏輯
* `最佳化` Gradle 構建指令碼提升版本自適應能力 _[`discussion #369`](https://github.com/SuperMonster003/AutoJs6/discussions/369)_
* `依賴` 模組化 Material Dialogs 版本 0.9.6.0
* `依賴` 模組化 Material Date Time Picker 版本 4.2.3
* `依賴` 本地化 libimagequant 版本 2.17.0
* `依賴` 本地化 libpng 版本 1.6.49
* `依賴` 附加 ICU4J 版本 77.1
* `依賴` 附加 Jsoup 版本 1.19.1
* `依賴` 附加 Material Progressbar 版本 1.4.2
* `依賴` 附加 Flexmark Java HTML to Markdown 版本 0.64.8
* `依賴` 升級 Gradle 版本 8.14-rc-1 -> 8.14
* `依賴` 升級 AndroidX Room 版本 2.7.0 -> 2.7.1

# v6.6.2

###### 2025/04/16

* `新增` ui.statusBarAppearanceLight/statusBarAppearanceLightBy/navigationBarColor 等方法, 用於設定狀態列及導航欄樣式
* `新增` ui.statusBarHeight 屬性 (getter), 用於獲取狀態列高度 _[`issue #357`](https://github.com/SuperMonster003/AutoJs6/issues/357)_
* `新增` images.flip 方法, 用於影像翻轉 _[`issue #349`](https://github.com/SuperMonster003/AutoJs6/issues/349)_
* `新增` 設定頁面增加 "副檔名" 設定選項
* `新增` 主題色設定頁面支援分組, 定位, 搜尋, 歷史記錄及調色盤增強功能
* `修復` Android 15 狀態列背景顏色與主題色不一致的問題
* `修復` plugins.load 方法無法正常載入外掛的問題 _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `修復` dx 庫在 Android 7.x 無法正常使用的問題 _[`issue #293`](https://github.com/SuperMonster003/AutoJs6/issues/293)_
* `修復` ScriptRuntime 使用 require 引用內建模組時可能出現的同步狀態異常 (試修) _[`issue #298`](https://github.com/SuperMonster003/AutoJs6/issues/298)_
* `修復` notice 模組缺失 getBuilder 等擴充方法的問題 _[`issue #301`](https://github.com/SuperMonster003/AutoJs6/issues/301)_
* `修復` shizuku/shell 等方法無法接受字串參數的問題 _[`issue #310`](https://github.com/SuperMonster003/AutoJs6/issues/310)_
* `修復` colors.pixel 方法無法接受單通道影像參數的問題 _[`issue #350`](https://github.com/SuperMonster003/AutoJs6/issues/350)_
* `修復` engines.execScript/execScriptFile 等方法執行指令碼時預設工作路徑異常 _[`issue #358`](https://github.com/SuperMonster003/AutoJs6/issues/358)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340)_ _[`issue #339`](https://github.com/SuperMonster003/AutoJs6/issues/339)_
* `修復` floaty.window/floaty.rawWindow 無法在子執行緒執行的問題
* `修復` floaty.getClip 可能無法正常獲取剪貼簿內容的問題 _[`issue #341`](https://github.com/SuperMonster003/AutoJs6/issues/341)_
* `修復` ui.inflate 回傳值丟失 attr/on/click 等原型方法的問題
* `修復` 使用 XML 語法將 JavaScript 表示式作為屬性值時, 其作用域上下文繫結錯誤的問題 _[`issue #319`](https://github.com/SuperMonster003/AutoJs6/issues/319)_
* `修復` 部分方法呼叫出現異常時無法被 try/catch 塊捕獲的問題 _[`issue #345`](https://github.com/SuperMonster003/AutoJs6/issues/345)_
* `修復` 佈局分析頁面生成程式碼時可能導致應用崩潰的問題 _[`issue #288`](https://github.com/SuperMonster003/AutoJs6/issues/288)_
* `修復` 打包應用無法正常使用 shizuku 模組的問題 _[`issue #227`](https://github.com/SuperMonster003/AutoJs6/issues/227)_ _[`issue #231`](https://github.com/SuperMonster003/AutoJs6/issues/231)_ _[`issue #284`](https://github.com/SuperMonster003/AutoJs6/issues/284)_ _[`issue #287`](https://github.com/SuperMonster003/AutoJs6/issues/287)_ _[`issue #304`](https://github.com/SuperMonster003/AutoJs6/issues/304)_
* `修復` 程式碼編輯器跳轉到行尾時可能跳轉到下一行起始位置的問題
* `修復` 設定頁面連續快速點選對話方塊型別專案時可能導致應用崩潰的問題
* `最佳化` 精簡打包應用模板 APK 檔案大小
* `最佳化` 應用 (以及打包應用) 支援更多權限 _[`issue #338`](https://github.com/SuperMonster003/AutoJs6/issues/338)_
* `最佳化` 打包應用配置頁面支援 Pinyin 庫選項
* `最佳化` 打包應用主活動頁面最佳化狀態列背景及文字顏色
* `最佳化` 打包應用設定頁面增加訪問所有檔案和傳送通知等特殊權限開關 _[`issue #354`](https://github.com/SuperMonster003/AutoJs6/issues/354)_
* `最佳化` 控制元件的文字及圖示根據主題色亮度值自動切換合適的顏色
* `最佳化` 部分控制元件主題色與背景色對比度過低時的視覺體驗
* `最佳化` 調色盤 HEX 輸入控制元件增強剪貼簿貼上色值時的相容性
* `最佳化` 應用內頁面導航欄設定為透明或半透明以增強視覺體驗
* `最佳化` UI 模式狀態列及導航欄預設為 `md_grey_50` 色值且設定為亮色模式
* `最佳化` 主頁抽屜無障礙服務開關支援與指令碼程式碼同步
* `最佳化` 主頁文件頁面搜尋時支援雙向查詢按鈕
* `最佳化` 主頁 "檔案" 標籤支援透過長按切換浮動按鈕可見狀態
* `最佳化` 程式碼編輯器標題文字支援字型大小自適應
* `最佳化` 日誌頁面浮動按鈕可見狀態與列表滾動操作聯動
* `最佳化` 指令碼專案配置檔案 project.json 支援更多打包選項 _[`issue #305`](https://github.com/SuperMonster003/AutoJs6/issues/305)_ _[`issue #306`](https://github.com/SuperMonster003/AutoJs6/issues/306)_
* `最佳化` 指令碼專案配置檔案 project.json 支援選項名稱寬鬆匹配及別名相容
* `最佳化` APK 檔案型別資訊對話方塊增加檔案大小與簽名方案資訊
* `最佳化` APK 檔案型別資訊對話方塊增加點選監聽器支援文字複製與應用詳情跳轉
* `最佳化` 嘗試恢復 com.stardust 字首包以便提升程式碼相容性 _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `最佳化` floaty.window/floaty.rawWindow 同時支援主執行緒和子執行緒執行
* `最佳化` getClip 全域方法適時藉助 floaty.getClip 方法以提升相容性
* `最佳化` files.path 及相關方法傳入空值路徑參數時的相容性
* `最佳化` 同步最新的 Rhino 引擎官方上游程式碼並進行必要的程式碼適配
* `最佳化` README.md 完善專案構建與執行相關內容 _[`issue #344`](https://github.com/SuperMonster003/AutoJs6/issues/344)_
* `依賴` 附加 Eclipse Paho Client Mqtt V3 版本 1.1.0 _[`issue #330`](https://github.com/SuperMonster003/AutoJs6/issues/330)_
* `依賴` 升級 Android SDK 版本 34 -> 35
* `依賴` 升級 Gradle 版本 8.12 -> 8.14-rc-1
* `依賴` 升級 Rhino 版本 1.8.0-SNAPSHOT -> 1.8.1-SNAPSHOT
* `依賴` 升級 AndroidX RecyclerView 版本 1.3.2 -> 1.4.0
* `依賴` 升級 AndroidX Room 版本 2.6.1 -> 2.7.0
* `依賴` 升級 AndroidX WebKit 版本 1.12.1 -> 1.13.0
* `依賴` 升級 Pinyin4j 版本 2.5.0 -> 2.5.1

# v6.6.1

###### 2025/01/01

* `新增` pinyin 模組, 用於漢語拼音轉換 (參閱 專案文件 > [漢語拼音](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin))
* `新增` pinyin4j 模組, 用於漢語拼音轉換 (參閱 專案文件 > [漢語拼音](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin4j))
* `新增` UiObject#isSimilar 及 UiObjectCollection#isSimilar 方法, 用於判斷控制元件或控制元件集合是否相似
* `新增` currentComponent 全域方法, 用於獲取目前活動的元件名稱
* `修復` 部分環境因回退版本過低而無法正常編譯專案的問題
* `修復` 呼叫不存在的方法時可能出現的 "非原始型別值" 異常
* `修復` 部分裝置無法正常新增指令碼快捷方式的問題 (試修) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `修復` automator.click/longClick 方法參數型別限制錯誤 _[`issue #275`](https://github.com/SuperMonster003/AutoJs6/issues/275)_
* `修復` 選擇器不支援 ConsString 型別參數的問題 _[`issue #277`](https://github.com/SuperMonster003/AutoJs6/issues/277)_
* `修復` UiObjectCollection 實例缺失自身方法及屬性的問題
* `最佳化` 打包應用配置頁面支援簽名配置/金鑰庫管理/權限設定 (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](https://github.com/SuperMonster003/AutoJs6/pull/286)_
* `最佳化` 打包單檔案時自動生成的包名字尾支援將簡體中文轉換為拼音 (支援多音字)
* `最佳化` 提升浮動視窗目前包名及目前活動名的識別準確性 (優先順序: Shizuku > Root > A11Y)
* `最佳化` 提升 currentPackage/currentActivity 識別準確性 (優先順序: Shizuku > Root > A11Y)
* `最佳化` 恢復日誌視窗單個條目文字內容的雙擊或長按選擇功能 _[`issue #280`](https://github.com/SuperMonster003/AutoJs6/issues/280)_
* `最佳化` 指令碼專案識別在 project.json 損壞情況下儘可能還原關鍵資訊
* `最佳化` UiSelector#findOnce 及 UiSelector#find 方法支援負數參數
* `最佳化` UI 元素及 className 相關選擇器支援更多的包名字首省略形式 (如 RecyclerView, Snackbar 等)
* `最佳化` app.startActivity/startDualActivity 方法增強適配性
* `最佳化` 同步最新的 Rhino 引擎官方上游程式碼並進行必要的程式碼適配
* `依賴` 附加 Pinyin4j 版本 2.5.0
* `依賴` 附加 Jieba Analysis 版本 1.0.3-SNAPSHOT (modified)
* `依賴` 升級 Gradle 版本 8.11.1 -> 8.12

# v6.6.0

###### 2024/12/02 - 內建模組重寫, 謹慎升級

* `提示` 內建模組使用 Kotlin 重新編寫以提升指令碼執行效率但可能需要多次迭代逐步完善
* `提示` 內建 init.js 檔案預設為空但支援開發者自行擴充內建模組或掛載外部模組
* `新增` axios/cheerio 模組, 用於網路請求及 HTML 解析 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX))
* `新增` sqlite 模組, 用於 SQLite 資料庫操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `新增` mime 模組, 用於處理和解析 MIME 型別字串 (參閱 專案文件 > [MIME](https://supermonster003.github.io/AutoJs6-Documentation/#/mime))
* `新增` nanoid 模組, 用於生成字串 ID (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `新增` sysprops 模組, 用於獲取執行時環境配置資料 (參閱 專案文件 > [系統屬性](https://supermonster003.github.io/AutoJs6-Documentation/#/sysprops))
* `新增` ocr 模組支援 [Rapid OCR](https://github.com/RapidAI/RapidOCR) 引擎
* `新增` 佈局分析支援切換視窗 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` auto.clearCache 方法, 用於清除控制元件快取 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` threads.pool 方法, 用於建立及使用執行緒池 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.matchTemplate 方法支援 useTransparentMask 選項參數, 用於透明找圖 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.requestScreenCaptureAsync 方法, 用於在 UI 模式下非同步申請截圖權限 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.requestScreenCapture 方法支援 isAsync 選項參數, 用於非同步獲取螢幕截圖 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.on('screen_capture', callback) 等事件監聽方法, 用於監聽螢幕截圖可用事件 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.stopScreenCapture 方法, 用於主動釋放截圖申請的相關資源 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.psnr/mse/ssim/mssim/hist/ncc 及 images.getSimilarity 方法, 用於獲取影像相似性度量值
* `新增` images.isGrayscale 方法, 用於判斷影像是否為灰度影像
* `新增` images.invert 方法, 用於影像反色
* `新增` s13n.point/time 方法, 用於標準化點物件及時長物件 (參閱 專案文件 > [標準化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` console 模組 gravity (重力), touchThrough (穿透點選), backgroundTint (背景著色) 等相關方法 (參閱 專案文件 > [控制檯](https://supermonster003.github.io/AutoJs6-Documentation/#/console))
* `新增` Mathx.randomInt/randomFloat 方法, 用於獲取指定範圍內的隨機整數或浮點數
* `新增` app.launchDual/startDualActivity 等方法, 用於處理雙開應用 (需要 Shizuku 或 Root 權限) (實驗性)
* `新增` app.kill 方法, 用於強制停止應用 (需要 Shizuku 或 Root 權限)
* `新增` floaty.getClip 方法, 用於藉助浮動視窗聚焦穫取剪貼簿內容
* `修復` Fragment 子類 (如 [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48) 等) 中存在的 View Binding 記憶體洩漏
* `修復` [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21) 等類中存在的實例記憶體洩漏
* `修復` Android 14 申請截圖權限導致應用崩潰的問題 (by [chenguangming](https://github.com/chenguangming)) _[`pr #242`](https://github.com/SuperMonster003/AutoJs6/pull/242)_
* `修復` Android 14 開啟前臺服務導致應用崩潰的問題
* `修復` Android 14 程式碼編輯器執行按鈕點選後無法正常亮起的問題
* `修復` 程式碼編輯器除錯功能的 FAILED ASSERTION 異常
* `修復` 程式碼編輯器除錯過程中關閉編輯器後無法再次正常除錯的問題
* `修復` 程式碼編輯器跳轉到行尾時可能遺漏末尾字元的問題
* `修復` 專案打包後應用可能因缺少必要庫檔案無法正常執行的問題 _[`issue #202`](https://github.com/SuperMonster003/AutoJs6/issues/202)_ _[`issue #223`](https://github.com/SuperMonster003/AutoJs6/issues/223)_ _[`pr #264`](https://github.com/SuperMonster003/AutoJs6/pull/264)_
* `修復` 打包應用無法正常使用 opencc 模組的問題
* `修復` 編輯專案時可能因指定圖示資源不存在而導致應用崩潰的問題 _[`issue #203`](https://github.com/SuperMonster003/AutoJs6/issues/203)_
* `修復` 截圖權限申請時無法正常使用參數獲取指定螢幕方向的截圖資源
* `修復` 部分裝置無法正常新增指令碼快捷方式的問題 (試修) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `修復` 呼叫 http 模組與傳送請求相關的方法將出現累積性請求傳送延遲的問題 _[`issue #192`](https://github.com/SuperMonster003/AutoJs6/issues/192)_
* `修復` Shizuku 服務在 AutoJs6 進入主活動頁面之前可能無法正常使用的問題 (試修) _[`issue #255`](https://github.com/SuperMonster003/AutoJs6/issues/255)_
* `修復` random(min, max) 方法可能出現結果越界的問題
* `修復` pickup 方法結果型別參數無法正常傳入空陣列的問題
* `修復` UiObject#bounds() 得到的控制元件矩形可能被意外修改而破壞其不變性的問題
* `修復` 無障礙服務自動啟動可能出現的服務異常問題 (試修)
* `修復` text/button/input 元素的文字內容包含半形雙引號時無法正常解析的問題
* `修復` text/textswitcher 元素的 autoLink 屬性功能失效的問題
* `修復` 不同指令碼可能錯誤地共享同一個 ScriptRuntime 物件的問題
* `修復` 全域變數 HEIGHT 及 WIDTH 丟失 getter 動態屬性的問題
* `修復` 指令碼啟動時 RootShell 隨即載入可能導致啟動高延遲的問題
* `修復` 控制檯浮動視窗設定背景顏色導致矩形圓角樣式丟失的問題
* `修復` 主活動頁面啟動日誌頁面時可能出現閃屏的問題
* `修復` 主頁文件頁面左右滑動 WebView 控制元件時可能觸發 ViewPager 切換的問題
* `修復` 檔案管理器無法識別包含大寫字母副檔名的問題
* `修復` 檔案管理器首次進入專案目錄時可能無法自動識別專案的問題
* `修復` 檔案管理器刪除資料夾後頁面無法自動重新整理的問題
* `修復` 檔案管理器排序檔案及資料夾時可能出現 ASCII 首字母名稱置後的問題
* `最佳化` 打包應用配置頁面中 "不可用 ABI" 控制元件的點選提示體驗
* `最佳化` 打包單檔案時支援自動填入合適的標準化包名並支援無效字元過濾提示
* `最佳化` 打包單檔案時支援根據已安裝同包名應用自動設定圖示並自增版本號及版本名稱
* `最佳化` 打包專案配置檔案支援 abis/libs 選項指定預設包含的 ABI 架構及擴充程式庫
* `最佳化` 打包專案配置檔案 abis/libs 選項無效或無可用時支援相關訊息提示
* `最佳化` 支援使用 Shizuku 控制 "指標位置" 顯示開關
* `最佳化` 支援使用 Shizuku 控制 "投影媒體" 及 "修改安全設定" 權限開關
* `最佳化` automator.gestureAsync/gesturesAsync 支援回呼函式參數
* `最佳化` tasks 模組使用同步方式進行資料庫操作避免可能的資料訪問不一致問題
* `最佳化` 指令碼執行模式支援管道符號分隔模式參數 (如 `"ui|auto";` 開頭)
* `最佳化` 指令碼執行模式支援單引號及反引號且支援省略分號 (如 `'ui';` 或 `'ui'` 開頭)
* `最佳化` 指令碼執行模式支援 axios, cheerio, dayjs 等模式參數快捷匯入內建擴充模組 (如 `"axios";` 開頭)
* `最佳化` 指令碼執行模式支援 x 或 jsox 模式參數快捷啟用 JavaScript 內建物件擴充模組 (如 `"x";` 開頭)
* `最佳化` img 元素 src 及 path 屬性支援本地相對路徑 (如 `<img src="a.png" />`)
* `最佳化` 程式碼編輯器匯入 Java 類和包名時支援智慧判斷插入位置
* `最佳化` images 模組支援直接使用路徑作為影像參數
* `最佳化` importPackage 支援字串參數
* `最佳化` 客戶端模式 IP 地址支援剪貼簿匯入智慧識別且支援空格按鍵智慧轉換
* `最佳化` 檔案管理器新建檔案時支援預設字首選擇並自動生成合適的數字字尾
* `最佳化` 檔案管理器執行專案時具體化異常訊息提示 _[`issue #268`](https://github.com/SuperMonster003/AutoJs6/issues/268)_
* `最佳化` 檔案管理器支援更多型別並支援顯示對應的圖示符號 (支援 800 多種檔案型別)
* `最佳化` 檔案管理器可編輯的檔案型別 (jpg/doc/pdf/...) 增加編輯按鈕
* `最佳化` 檔案管理器 APK 檔案支援檢視基礎資訊, Manifest 資訊及權限列表
* `最佳化` 檔案管理器音訊及影片等媒體檔案支援檢視基礎資訊及 MediaInfo 資訊
* `最佳化` 正式發行版本排除 LeakCanary 以縮減安裝包體積
* `最佳化` 專案原始碼所有英文註釋增加簡體中文翻譯以增強註釋可讀性
* `最佳化` README 及 CHANGELOG 支援多語言 (由指令碼自動生成)
* `最佳化` Gradle 構建指令碼提升版本自適應能力
* `依賴` 附加 MIME Util 版本 2.3.1
* `依賴` 附加 Toaster 版本 12.6
* `依賴` 附加 EasyWindow (for Toaster) 版本 10.3
* `依賴` 升級 Gradle 版本 8.5 -> 8.11.1
* `依賴` 升級 Rhino 版本 1.7.15-SNAPSHOT -> 1.8.0-SNAPSHOT
* `依賴` 升級 Android Material 版本 1.10.0 -> 1.12.0
* `依賴` 升級 AndroidX Annotation 版本 1.7.0 -> 1.9.1
* `依賴` 升級 AndroidX AppCompat 版本 1.6.1 -> 1.7.0
* `依賴` 升級 AndroidX WebKit 版本 1.8.0 -> 1.12.1
* `依賴` 升級 Apache Commons Lang3 版本 3.13.0 -> 3.16.0
* `依賴` 升級 ARSCLib 版本 1.2.4 -> 1.3.1
* `依賴` 升級 Gson 版本 2.10.1 -> 2.11.0
* `依賴` 升級 Jackson DataBind 版本 2.13.3 -> 2.13.4.2
* `依賴` 升級 Joda Time 版本 2.12.5 -> 2.12.7
* `依賴` 升級 LeakCanary 版本 2.12 -> 2.14
* `依賴` 升級 MLKit Barcode Scanning 版本 17.2.0 -> 17.3.0
* `依賴` 升級 MLKit Text Recognition Chinese 版本 16.0.0 -> 16.0.1
* `依賴` 升級 Retrofit2 Converter Gson 版本 2.9.0 -> 2.11.0
* `依賴` 升級 Retrofit2 Retrofit 版本 2.9.0 -> 2.11.0
* `依賴` 升級 Desugar JDK Libs 版本 2.0.3 -> 2.0.4
* `依賴` 升級 Test Runner 版本 1.5.2 -> 1.6.2
* `依賴` 升級 JUnit Jupiter 版本 5.10.0 -> 5.10.3
* `依賴` 降級 OkHttp3 版本 5.0.0-alpha.11 -> 4.12.0

# v6.5.0

###### 2023/12/02

* `新增` opencc 模組, 用於中文簡繁及地區用詞轉換 (參閱 專案文件 > [中文轉換](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `新增` UiSelector 增加 [plus](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-plus) 及 [append](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-append) 方法 _[`issue #115`](https://github.com/SuperMonster003/AutoJs6/issues/115)_
* `新增` 打包應用配置頁面增加 ABI 及庫的篩選支援 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](https://github.com/SuperMonster003/AutoJs6/issues/189)_
* `修復` 打包應用檔案體積異常龐大的問題 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](https://github.com/SuperMonster003/AutoJs6/issues/176)_
* `修復` 打包應用無法顯示並列印部分異常訊息的問題
* `修復` 打包應用配置頁面選擇應用圖示後可能顯示空圖示的問題
* `修復` 打包應用包含 ML Kit OCR 庫時可能出現的上下文未初始化異常
* `修復` ocr.recognizeText/detect 方法無效的問題
* `修復` 部分文字 (如日誌頁面) 顯示語言與應用設定語言可能不相符的問題
* `修復` 部分語言在主頁抽屜開關項可能出現文字溢位的問題
* `修復` 部分裝置無障礙服務開啟後立即自動關閉且無任何提示訊息的問題 _[`issue #181`](https://github.com/SuperMonster003/AutoJs6/issues/181)_
* `修復` 部分裝置無障礙服務開啟後裝置物理按鍵可能導致應用崩潰的問題 (試修) _[`issue #183`](https://github.com/SuperMonster003/AutoJs6/issues/183)_ _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186#issuecomment-1817307790)_
* `修復` 使用 auto(true) 重啟無障礙服務後 pickup 功能異常的問題 (試修) _[`issue #184`](https://github.com/SuperMonster003/AutoJs6/issues/184)_
* `修復` Android 7.x 無法使用無障礙服務的問題
* `修復` floaty 模組建立浮動視窗拖動時可能導致應用崩潰的問題 (試修)
* `修復` app.startActivity 無法使用簡稱參數的問題 _[`issue #182`](https://github.com/SuperMonster003/AutoJs6/issues/182)_ _[`issue #188`](https://github.com/SuperMonster003/AutoJs6/issues/188)_
* `修復` importClass 匯入的類名與全域變數衝突時程式碼丟擲異常的問題 _[`issue #185`](https://github.com/SuperMonster003/AutoJs6/issues/185)_
* `修復` Android 14 可能無法正常使用 runtime.loadJar/loadDex 方法的問題 (試修)
* `修復` 安卓系統快速設定面板中 "佈局範圍分析" 和 "佈局層次分析" 不可用的問題 _[`issue #193`](https://github.com/SuperMonster003/AutoJs6/issues/193)_
* `修復` 自動檢查更新功能可能導致應用 [ANR](https://developer.android.com/topic/performance/vitals/anr) 的問題 (試修) _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186)_
* `修復` 檔案管理器範例程式碼資料夾點選 "向上" 按鈕後無法回到工作路徑頁面的問題 _[`issue #129`](https://github.com/SuperMonster003/AutoJs6/issues/129)_
* `修復` 程式碼編輯器使用替換功能時替換按鈕無法顯示的問題
* `修復` 程式碼編輯器長按刪除時可能導致應用崩潰的問題 (試修)
* `修復` 程式碼編輯器點選 fx 按鈕無法顯示模組函式快捷面板的問題
* `修復` 程式碼編輯器模組函式快捷面板按鈕函式名稱可能溢位的問題
* `最佳化` 程式碼編輯器模組函式快捷面板適配夜間模式
* `最佳化` 打包應用啟動頁面適配夜間模式並調整應用圖示佈局
* `最佳化` 打包應用配置頁面支援使用軟鍵盤 ENTER 鍵實現游標跳轉
* `最佳化` 打包應用配置頁面支援點選 ABI 標題及庫標題切換全選狀態
* `最佳化` 打包應用配置頁面預設 ABI 智慧選擇並增加不可選擇項的引導提示
* `最佳化` 檔案管理器資料夾右鍵選單增加打包應用選項
* `最佳化` 檔案管理器根據檔案及資料夾的型別及特徵調整選單項的顯示情況
* `最佳化` 無障礙服務啟用但功能異常時在 AutoJs6 主頁抽屜開關處將體現異常狀態
* `最佳化` 控制檯列印錯誤訊息時附加詳細的堆疊資訊
* `依賴` 附加 ARSCLib 版本 1.2.4
* `依賴` 附加 Flexbox 版本 3.0.0
* `依賴` 附加 Android OpenCC 版本 1.2.0
* `依賴` 升級 Gradle 版本 8.5-rc-1 -> 8.5

# v6.4.2

###### 2023/11/15

* `新增` dialogs.build 方法支援 inputSingleLine 選項參數
* `新增` console.setTouchable 方法, 用於設定控制檯浮動視窗是否可觸控 _[`issue #122`](https://github.com/SuperMonster003/AutoJs6/issues/122)_
* `修復` ocr 模組部分方法無法識別區域參數的問題 _[`issue #162`](https://github.com/SuperMonster003/AutoJs6/issues/162)_ _[`issue #175`](https://github.com/SuperMonster003/AutoJs6/issues/175)_
* `修復` Android 7.x 發現新版本時無法獲取版本詳情的問題
* `修復` Android 14 申請截圖權限時導致應用崩潰的問題
* `修復` 主頁抽屜快速切換 "浮動按鈕" 開關時可能導致應用崩潰的問題
* `修復` 使用選單關閉浮動按鈕時重啟應用後浮動按鈕可能依然顯示的問題
* `修復` Android 13+ 設定頁面選擇並切換 AutoJs6 語言後無法生效的問題
* `修復` 構建工具初次構建時無法自動完成 OpenCV 資源部署的問題
* `最佳化` 原生化 bridges 模組以提升指令碼執行效率 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `最佳化` 重構無障礙服務相關程式碼以增強無障礙服務的功能穩定性 (實驗性) _[`issue #167`](https://github.com/SuperMonster003/AutoJs6/issues/167)_
* `最佳化` UiObject 和 UiObjectCollection 的列印輸出格式
* `最佳化` 構建工具在構建環境 Gradle JDK 版本不滿足要求時作出升級提示
* `依賴` 升級 Gradle 版本 8.4 -> 8.5-rc-1
* `依賴` 降級 Commons IO 版本 2.14.0 -> 2.8.0
* `依賴` 降級 Jackson DataBind 版本 2.14.3 -> 2.13.3

# v6.4.1

###### 2023/11/02

* `修復` 構建工具無法自適應未知平臺的問題 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `修復` 指令碼退出時可能導致應用崩潰的問題 _[`issue #159`](https://github.com/SuperMonster003/AutoJs6/issues/159)_
* `修復` http 模組獲取響應物件的 body.contentType 回傳值型別錯誤 _[`issue #142`](https://github.com/SuperMonster003/AutoJs6/issues/142)_
* `修復` device.width 及 device.height 返回資料不正確的問題 _[`issue #160`](https://github.com/SuperMonster003/AutoJs6/issues/160)_
* `修復` 程式碼編輯器長按刪除時可能導致應用崩潰的問題 (試修) _[`issue #156`](https://github.com/SuperMonster003/AutoJs6/issues/156)_
* `修復` 程式碼編輯器反向選擇文字後進行常規操作可能導致應用崩潰的問題
* `修復` 部分裝置長按 AutoJs6 應用圖示無法顯示快捷方式選單的問題
* `修復` 部分裝置打包專案時點選確認按鈕無響應的問題
* `修復` app.sendBroadcast 及 app.startActivity 無法使用簡稱參數的問題
* `修復` floaty 模組 JsWindow#setPosition 等方法首次呼叫時的功能異常
* `最佳化` 增加 Termux 相關權限以支援 Intent 呼叫 Termux 執行 ADB 命令 _[`issue #136`](https://github.com/SuperMonster003/AutoJs6/issues/136)_
* `最佳化` http 模組獲取的響應物件支援重複呼叫 body.string/bytes 方法
* `最佳化` 增加 GitHub Actions 自動打包支援 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `最佳化` 構建工具自適應 Temurin 平臺
* `依賴` 升級 Gradle 版本 8.4-rc-3 -> 8.4
* `依賴` 升級 Android dx 版本 1.11 -> 1.14

# v6.4.0

###### 2023/10/30

* `新增` ocr 模組支援 Paddle Lite 引擎 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](https://github.com/SuperMonster003/AutoJs6/pull/120)_
* `新增` 打包功能支援內建外掛與外部外掛兩種打包方式 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_
* `新增` WebSocket 模組, 用於 WebSocket 通訊 (參閱 專案文件 > [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType))
* `新增` barcode/qrcode 模組, 用於條碼及二維碼識別 (參閱 專案文件 > [條碼](https://supermonster003.github.io/AutoJs6-Documentation/#/barcode) / [二維碼](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode))
* `新增` shizuku 模組 (參閱 專案文件 > [Shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku)) 及主頁抽屜權限開關
* `新增` device.rotation/orientation 等屬性, 用於獲取螢幕方向
* `新增` 內部 Java 類支援 class 靜態屬性訪問
* `新增` 安卓系統設定頁面支援切換應用語言 (Android 13+)
* `新增` 支援設定頁面新增或長按應用圖示啟用 [應用快捷方式](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn), 可啟動文件和設定等頁面
* `修復` 重新合併部分 PR (by [aiselp](https://github.com/aiselp)) 以解決部分指令碼無法正常結束執行的問題 _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `修復` 打包應用無法使用 AutoJs6 新增 API 的問題 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_ _[`issue #149`](https://github.com/SuperMonster003/AutoJs6/issues/149)_
* `修復` 打包應用在系統夜間模式下的樣式異常
* `修復` VSCode 外掛儲存檔案到本地時副檔名資訊丟失的問題
* `修復` 使用協程特性執行專案產生未捕獲異常致使應用崩潰的問題
* `修復` 重啟或退出應用時浮動按鈕無法記錄其位置狀態資訊的問題
* `修復` 螢幕旋轉至橫向時浮動按鈕可能溢位螢幕的問題 _[`issue #90`](https://github.com/SuperMonster003/AutoJs6/issues/90)_
* `修復` 螢幕多次旋轉時無法恢復浮動按鈕的座標及螢幕側邊方向的問題
* `修復` 裝置螢幕方向改變時無法獲取更新後的裝置配置資訊的問題 _[`issue #153`](https://github.com/SuperMonster003/AutoJs6/issues/153)_
* `修復` 螢幕旋轉至橫向時 Toolbar 標題字型過小的問題
* `修復` 螢幕旋轉至橫向時應用主頁的頁籤排版過於擁擠的問題
* `修復` 部分裝置訊息浮動框可能出現遺漏顯示或重複顯示的問題
* `修復` 訊息浮動框在多個指令碼同時執行時可能存在被遮蔽的問題 _[`issue #67`](https://github.com/SuperMonster003/AutoJs6/issues/67)_
* `修復` 使用廣播分析佈局時點選佈局無法彈出選單且導致應用崩潰的問題
* `修復` 第二次及以後建立的 WebSocket 實例均無法正常觸發監聽器的問題
* `修復` 撤銷 importPackage 的全域重定向方法以避免某些作用域下的包匯入異常 _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `修復` 日誌頁面使用複製或匯出功能時可能導致應用崩潰的問題
* `最佳化` 日誌頁面匯出功能重新命名為傳送功能並重新實現符合實際意義的匯出功能
* `最佳化` 日誌頁面傳送功能支援條目數量過大時自動擷取並作出提示
* `最佳化` ocr 模組同時相容 ML Kit 及 Paddle Lite 引擎 (參閱 專案文件 > [光學字元識別](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr?id=p-mode))
* `最佳化` 提升無障礙服務自動啟動的成功機率
* `最佳化` Kotlin 註解處理由 kapt 遷移至 KSP
* `最佳化` 構建工具支援 IntelliJ IDEA EAP 版本
* `最佳化` 構建工具自適應 Java 發行版本以儘量避免 "無效的發行版本" 問題
* `最佳化` 構建工具最佳化 IDE 及相關外掛的版本退級邏輯並增加版本預測能力
* `最佳化` 適配 VSCode 外掛 1.0.7
* `依賴` 附加 Rikka Shizuku 版本 13.1.5
* `依賴` 附加 MLKit Barcode Scanning 版本 17.2.0
* `依賴` 升級 Android SDK 版本 33 -> 34
* `依賴` 升級 OpenCV 版本 4.5.5 -> 4.8.0 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `依賴` 升級 Gradle 版本 8.3-rc-1 -> 8.4-rc-3
* `依賴` 升級 Apache Commons Lang3 版本 3.12.0 -> 3.13.0
* `依賴` 升級 Glide 版本 4.15.1 -> 4.16.0
* `依賴` 升級 Android Analytics 版本 14.3.0 -> 14.4.0
* `依賴` 升級 AndroidX WebKit 版本 1.7.0 -> 1.8.0
* `依賴` 升級 AndroidX Preference 版本 1.2.0 -> 1.2.1
* `依賴` 升級 AndroidX Annotation 版本 1.6.0 -> 1.7.0
* `依賴` 升級 AndroidX RecyclerView 版本 1.3.0 -> 1.3.2
* `依賴` 升級 Android Material 版本 1.9.0 -> 1.10.0
* `依賴` 升級 AndroidX AppCompat 版本 1.4.2 -> 1.6.1
* `依賴` 升級 Commons IO 版本 2.8.0 -> 2.14.0
* `依賴` 升級 Jackson DataBind 版本 2.13.3 -> 2.14.3
* `依賴` 移除 Zeugma Solutions LocaleHelper 版本 1.5.1

# v6.3.3

###### 2023/07/21

* `新增` 程式碼編輯器支援程式碼註釋 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `新增` auto.stateListener 屬性, 用於監聽無障礙服務連線狀態 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `新增` UiObject#nextSibling/lastChild/offset 等方法, 用於控制元件導航 (參閱 專案文件 > [控制元件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `修復` VSCode 外掛在指令碼字元總長度超過四位十進位制數時無法解析資料的問題 _[`issue #91`](https://github.com/SuperMonster003/AutoJs6/issues/91)_ _[`issue #93`](https://github.com/SuperMonster003/AutoJs6/issues/93)_ _[`issue #100`](https://github.com/SuperMonster003/AutoJs6/issues/100)_ _[`issue #109`](https://github.com/SuperMonster003/AutoJs6/issues/109)_
* `修復` VSCode 外掛無法正常儲存檔案的問題 _[`issue #92`](https://github.com/SuperMonster003/AutoJs6/issues/92)_ _[`issue #94`](https://github.com/SuperMonster003/AutoJs6/issues/94)_
* `修復` 浮動按鈕選單項 "管理無障礙服務" 點選後可能未發生頁面跳轉的問題
* `修復` runtime.requestPermissions 方法丟失的問題 _[`issue #104`](https://github.com/SuperMonster003/AutoJs6/issues/104)_
* `修復` events.emitter 不支援 MainThreadProxy 參數的問題 _[`issue #103`](https://github.com/SuperMonster003/AutoJs6/issues/103)_
* `修復` 在 _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_ 中存在的程式碼編輯器無法格式化程式碼的問題
* `修復` 使用 JavaAdapter 時導致 ClassLoader 呼叫棧溢位的問題 _[`issue #99`](https://github.com/SuperMonster003/AutoJs6/issues/99)_ _[`issue #110`](https://github.com/SuperMonster003/AutoJs6/issues/110)_
* `最佳化` 調整模組作用域 (by [aiselp](https://github.com/aiselp)) _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `最佳化` 移除發行版本應用啟動時的簽名校驗 (by [LZX284](https://github.com/LZX284)) _[`pr #81`](https://github.com/SuperMonster003/AutoJs6/pull/81)_
* `最佳化` 在 _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_ 基礎上的編輯器程式碼註釋功能的行為, 樣式及游標位置處理
* `最佳化` 在 _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_ 基礎上新增程式碼註釋選單項
* `最佳化` 適配 VSCode 外掛 1.0.6
* `最佳化` UiObject#parent 方法增加級數參數支援 (參閱 專案文件 > [控制元件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `依賴` 升級 Gradle 版本 8.2 -> 8.3-rc-1

# v6.3.2

###### 2023/07/06

* `新增` crypto 模組, 用於資料加解密 (參閱 專案文件 > [密文](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto)) _[`issue #70`](https://github.com/SuperMonster003/AutoJs6/issues/70)_
* `新增` UI 模式增加 textswitcher/viewswitcher/viewflipper/numberpicker/video/search 等控制元件
* `新增` 日誌頁面增加複製及匯出日誌等功能 _[`issue #76`](https://github.com/SuperMonster003/AutoJs6/issues/76)_
* `新增` 客戶端模式增加 IP 地址歷史記錄功能
* `修復` 客戶端模式自動連線或服務端模式自動開啟後可能無法顯示 IP 地址資訊的問題
* `修復` 客戶端模式及服務端模式連線後在切換語言或夜間模式時連線斷開且無法再次連線的問題
* `修復` 客戶端模式輸入目標地址時無法使用自定義埠的問題
* `修復` 客戶端模式輸入目標地址時某些字元將導致 AutoJs6 崩潰的問題
* `修復` VSCode 外掛遠端命令可能出現解析失敗造成命令無法響應的問題 (試修)
* `修復` Android 7.x 發現新版本時無法獲取版本詳情的問題
* `修復` images.pixel 無法獲取無障礙服務截圖的畫素色值的問題 _[`issue #73`](https://github.com/SuperMonster003/AutoJs6/issues/73)_
* `修復` UI 模式 Android 原生控制元件 (大寫字母開頭) 無法使用預置控制元件屬性的問題
* `修復` runtime.loadDex/loadJar 載入多個檔案時僅第一個檔案生效的問題 _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `修復` 部分裝置安裝應用後啟動器僅顯示文件圖示的問題 (試修) _[`issue #85`](https://github.com/SuperMonster003/AutoJs6/issues/85)_
* `最佳化` 適配 VSCode 外掛 1.0.5
* `最佳化` 客戶端模式連線過程中在主頁抽屜副標題顯示目標 IP 地址
* `最佳化` 客戶端模式輸入目標地址時支援對不合法的輸入進行提示
* `最佳化` 客戶端模式支援使用軟鍵盤回車鍵建立連線
* `最佳化` 服務端模式開啟後保持常開狀態 (除非手動關閉或應用行程結束) _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64#issuecomment-1596990158)_
* `最佳化` 實現 AutoJs6 與 VSCode 外掛的雙向版本檢測並提示異常檢測結果 _[`issue #89`](https://github.com/SuperMonster003/AutoJs6/issues/89)_
* `最佳化` 支援 cheerio 模組 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](https://github.com/SuperMonster003/AutoJs6/issues/65)_
* `最佳化` JsWebSocket 實例支援使用 rebuild 方法重建實例並建立連線 _[`issue #69`](https://github.com/SuperMonster003/AutoJs6/issues/69)_
* `最佳化` base64 模組支援 number 陣列及 Java 位元組陣列作為主要參數的編解碼
* `最佳化` 增加對 JavaMail for Android 的支援 _[`issue #71`](https://github.com/SuperMonster003/AutoJs6/issues/71)_
* `最佳化` 獲取版本更新資訊時使用 Blob 資料型別以增強無代理網路環境適應性
* `最佳化` 增加簡訊資料讀取權限 (android.permission.READ_SMS) (預設關閉)
* `最佳化` findMultiColors 方法內部實現 (by [LYS86](https://github.com/LYS86)) _[`pr #72`](https://github.com/SuperMonster003/AutoJs6/pull/72)_
* `最佳化` runtime.loadDex/loadJar/load 支援按目錄級別載入或同時載入多個檔案
* `依賴` 升級 LeakCanary 版本 2.11 -> 2.12
* `依賴` 升級 Android Analytics 版本 14.2.0 -> 14.3.0
* `依賴` 升級 Gradle 版本 8.2-milestone-1 -> 8.2

# v6.3.1

###### 2023/05/26

* `新增` 釋出通知權限及主頁抽屜開關 _[`issue #55`](https://github.com/SuperMonster003/AutoJs6/issues/55)_
* `新增` UI 模式支援簡單的 Android 佈局解析 (參閱 範例程式碼 > 佈局 > 簡單安卓佈局)
* `新增` UI 模式增加 console/imagebutton/ratingbar/switch/textclock/togglebutton 等控制元件
* `新增` UI 模式控制元件的顏色色值支援 [OmniColor](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omnicolor) 型別 (如 color="orange")
* `新增` UI 模式的控制元件完全支援 attr 方法設定控制元件屬性 (如 ui.text.attr('color', 'blue'))
* `新增` UI 模式控制元件支援布林型別屬性值的預設形式 (如 clickable="true" 可簡寫為 clickable 或 isClickable)
* `新增` button 控制元件支援 isColored 及 isBorderless 布林型別屬性
* `新增` console.resetGlobalLogConfig 方法, 用於重置全域日誌配置
* `新增` web.newWebSocket 方法, 用於建立 WebSocket 實例 (參閱 專案文件 > [全球資訊網](https://supermonster003.github.io/AutoJs6-Documentation/#/web?id=m-newwebsocket))
* `修復` 檔案管理器的資料夾排序異常
* `修復` floaty 模組構建的浮動視窗無法調節樣式及位置的問題 _[`issue #60`](https://github.com/SuperMonster003/AutoJs6/issues/60)_
* `修復` floaty 模組構建的浮動視窗與系統狀態列重疊的問題
* `修復` http.postMultipart 方法功能異常 _[`issue #56`](https://github.com/SuperMonster003/AutoJs6/issues/56)_
* `修復` Android 7.x 無法執行任何指令碼的問題 _[`issue #61`](https://github.com/SuperMonster003/AutoJs6/issues/61)_
* `修復` sign.property 檔案不存在時無法構建專案的問題
* `修復` 高版本系統 AutoJs6 置於後臺時可能因無前臺通知權限而崩潰的問題 (API >= 33)
* `修復` 呼叫 console.show 方法後日志視窗點選 FAB 按鈕無法清空日誌的問題
* `修復` 程式碼編輯器除錯時出現的 prototype 空指標異常
* `修復` 程式碼編輯器執行指令碼時在快取資料夾執行臨時指令碼而非先儲存再在原始位置執行以避免可能的指令碼內容丟失問題
* `修復` 調整佈局層次分析的層級色條寬度避免層級過多時控制元件名稱無法顯示的問題 _[`issue #46`](https://github.com/SuperMonster003/AutoJs6/issues/46)_
* `最佳化` 佈局分析浮動視窗增加退出按鈕以關閉視窗 _[`issue #63`](https://github.com/SuperMonster003/AutoJs6/issues/63)_
* `最佳化` 指令碼絕對路徑使用簡稱形式以縮減文字長度並增加可讀性
* `最佳化` 將 Error 替換為 Exception 避免出現異常時 AutoJs6 應用崩潰
* `最佳化` 檢視 (View) 繫結方式由 ButterKnife 遷移至 View Binding _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `最佳化` 服務端模式非正常關閉時將於 AutoJs6 啟動時自動開啟 _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64)_
* `最佳化` 客戶端模式非正常關閉時將於 AutoJs6 啟動時按最近一次的歷史地址自動連線
* `依賴` 升級 LeakCanary 版本 2.10 -> 2.11
* `依賴` 升級 Android Material 版本 1.8.0 -> 1.9.0
* `依賴` 升級 AndroidX WebKit 版本 1.6.1 -> 1.7.0
* `依賴` 升級 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11
* `依賴` 升級 MLKit Text Recognition Chinese 版本 16.0.0-beta6 -> 16.0.0

# v6.3.0

###### 2023/04/29

* `新增` ocr 模組, 用於光學字元識別 (參閱 專案文件 > [光學字元識別](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr)) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8)_
* `新增` notice 模組, 用於傳送訊息通知 (參閱 專案文件 > [訊息通知](https://supermonster003.github.io/AutoJs6-Documentation/#/notice))
* `新增` s13n 模組, 用於資料標準化 (參閱 專案文件 > [標準化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` Color 類, 用於顏色物件的建立及操作 (參閱 專案文件 > [顏色類](https://supermonster003.github.io/AutoJs6-Documentation/#/colorType))
* `新增` colors.setPaintColor 方法, 用於設定 android.graphics.Paint 畫筆顏色 (參閱 專案文件 > [顏色](https://supermonster003.github.io/AutoJs6-Documentation/#/color?id=m-setpaintcolor))
* `新增` 應用前臺執行時保持螢幕常亮的功能及設定選項
* `新增` 獨立文件啟動器, 用於閱讀應用文件 (支援在設定頁面隱藏或顯示)
* `修復` colors.toString 方法功能異常
* `修復` colors.material 顏色空間的顏色常量賦值錯誤
* `修復` app.openUrl 方法自動新增協議字首功能異常
* `修復` app.viewFile/editFile 在參數對應檔案不存在時的行為異常
* `修復` pickup 方法的回呼函式無法被呼叫的問題
* `修復` bounds/boundsInside/boundsContains 選擇器無法正常篩選狹義空矩形 (如邊界倒置矩形) _[`issue #49`](https://github.com/SuperMonster003/AutoJs6/issues/49)_
* `修復` 無障礙服務較大機率出現服務異常的問題 (試修)
* `修復` 佈局分析顯示的控制元件資訊 bounds 屬性值負數符號被替換為逗號的問題
* `修復` 更換主題或修改語言後點選或長按主頁文件標籤將導致應用崩潰的問題
* `修復` 程式碼編輯器雙指縮放調節字型大小時可能出現抖動的問題
* `修復` 構建指令碼中部分依賴源無法下載的問題 (已全部整合) _[`issue #40`](https://github.com/SuperMonster003/AutoJs6/issues/40)_
* `修復` Tasker 無法新增 AutoJs6 操作外掛 (Action Plugin) 的問題 (試修) _[`issue #41`](https://github.com/SuperMonster003/AutoJs6/issues/41)_
* `修復` 高版本 JDK 編譯專案時 ButterKnife 註解無法解析資源 ID 的問題 _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `修復` images.medianBlur 的 size 參數使用方式與文件不符的問題
* `修復` engines 模組顯示指令碼全稱時檔名與副檔名之間句點符號丟失的問題
* `修復` 加權 RGB 距離檢測演算法內部實現可能存在的計算失誤 (試修)
* `修復` console 模組的浮動視窗相關方法無法在 show 方法之前使用的問題
* `修復` console.setSize 等方法可能無法生效的問題 _[`issue #50`](https://github.com/SuperMonster003/AutoJs6/issues/50)_
* `修復` UI 模式的日期選擇控制元件 minDate 及 maxDate 屬性無法正確解析日期格式的問題
* `修復` 執行指令碼後快速切換到主頁 "任務" 標籤頁面將出現兩個相同執行中任務的問題
* `修復` 檔案管理器從其他頁面返回時頁面狀態可能被重置的問題 _[`issue #52`](https://github.com/SuperMonster003/AutoJs6/issues/52)_
* `修復` 檔案管理器排序狀態與圖示顯示狀態不符的問題
* `最佳化` 檔案管理器增加檔案及資料夾修改時間顯示
* `最佳化` 檔案管理器排序型別支援狀態記憶
* `最佳化` README.md 新增專案編譯構建小節與指令碼開發輔助小節 _[`issue #33`](https://github.com/SuperMonster003/AutoJs6/issues/33)_
* `最佳化` Gradle 構建指令碼支援 JDK 版本主動降級 (fallback)
* `最佳化` Gradle 構建指令碼支援根據平臺型別及版本自動選擇合適的構建工具版本 (程度有限)
* `最佳化` images 模組相關方法的區域 (region) 選項參數支援更多傳入方式 (參閱 專案文件 > [全能型別](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omniregion))
* `最佳化` app.startActivity 頁面簡寫參數增加 pref/homepage/docs/about 等形式的支援
* `最佳化` web 模組的全域方法掛載到模組本身以增強可用性 (參閱 專案文件 > [全球資訊網](https://supermonster003.github.io/AutoJs6-Documentation/#/web))
* `最佳化` web.newInjectableWebView 方法內部預設實現部分常用的 WebView 設定選項
* `最佳化` colors 模組新增多種轉換方法及工具方法並新增更多靜態常量以及可直接作為參數的顏色名稱
* `最佳化` console 模組新增多種控制檯浮動視窗的樣式配置方法並支援 build 構建器統一配置視窗樣式
* `最佳化` 控制檯浮動視窗支援拖動標題區域移動視窗位置
* `最佳化` 控制檯浮動視窗支援指令碼結束後自動延遲關閉
* `最佳化` 控制檯浮動視窗及其 Activity 活動視窗支援雙指縮放調整字型大小
* `最佳化` http 模組相關方法支援超時選項參數 (timeout)
* `依賴` 本地化 Auto.js APK Builder 版本 1.0.3
* `依賴` 本地化 MultiLevelListView 版本 1.1
* `依賴` 本地化 Settings Compat 版本 1.1.5
* `依賴` 本地化 Enhanced Floaty 版本 0.31
* `依賴` 附加 MLKit Text Recognition Chinese 版本 16.0.0-beta6
* `依賴` 升級 Gradle 版本 8.0-rc-1 -> 8.2-milestone-1
* `依賴` 升級 Android Material 版本 1.7.0 -> 1.8.0
* `依賴` 升級 Glide 版本 4.14.2 -> 4.15.1
* `依賴` 升級 Joda Time 版本 2.12.2 -> 2.12.5
* `依賴` 升級 Android Analytics 版本 14.0.0 -> 14.2.0
* `依賴` 升級 AndroidX WebKit 版本 1.5.0 -> 1.6.1
* `依賴` 升級 AndroidX RecyclerView 版本 1.2.1 -> 1.3.0
* `依賴` 升級 Zip4j 版本 2.11.2 -> 2.11.5
* `依賴` 升級 JUnit Jupiter 版本 5.9.2 -> 5.9.3
* `依賴` 升級 AndroidX Annotation 版本 1.5.0 -> 1.6.0
* `依賴` 升級 Jackson DataBind 版本 2.14.1 -> 2.14.2
* `依賴` 升級 Desugar JDK Libs 版本 2.0.0 -> 2.0.3

# v6.2.0

###### 2023/01/21

* `新增` 重新設計及編寫專案文件 (部分完成)
* `新增` 西班牙語/法語/俄語/阿拉伯語/日語/韓語/英語/繁體中文等多語言適配
* `新增` 工作路徑設定選項增加路徑選擇/歷史記錄/預設值智慧提示等功能
* `新增` 檔案管理器支援逐級跳轉至上級目錄 (直至 "內部儲存" 目錄)
* `新增` 檔案管理器支援將任意目錄快捷設定為工作路徑
* `新增` 版本更新支援忽略及已忽略記錄管理
* `新增` 程式碼編輯器支援雙指縮放調節字型大小
* `新增` UiSelector#idHex 選擇器, 用於按十六進位制控制元件 ID 篩選 (參閱 專案文件 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#action 選擇器, 用於按控制元件支援的動作篩選 (參閱 專案文件 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#xxxMatch 等 Match 系列選擇器, 用於正規表示式匹配 (參閱 專案文件 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#pickup 拾取選擇器, 用於組合條件獲取控制元件 (參閱 專案文件 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType)) _[`issue #22`](https://github.com/SuperMonster003/AutoJs6/issues/22)_
* `新增` UiObject#detect 方法, 用於控制元件探測 (參閱 專案文件 > [控制元件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `新增` UiObject#compass 方法, 用於控制元件導航 (參閱 專案文件 > [控制元件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType)) _[`issue #23`](https://github.com/SuperMonster003/AutoJs6/issues/23)_
* `新增` wait 全域方法, 用於條件等待 (參閱 專案文件 > [全域物件](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-wait))
* `新增` cX/cY/cYx 全域方法, 用於座標縮放 (參閱 專案文件 > [全域物件](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-cx))
* `新增` App 全域型別, 用於應用列舉 (參閱 專案文件 > [應用列舉類](https://supermonster003.github.io/AutoJs6-Documentation/#/appType))
* `新增` i18n 模組, 用於 JavaScript 多語言處理 (基於 banana-i18n) (參閱 專案文件 > 國際化)
* `修復` 軟體語言切換後可能導致的頁面文字閃變及部分頁面按鈕功能異常
* `修復` 工作路徑為一個專案時軟體啟動後不顯示專案工具欄的問題
* `修復` 工作路徑可能跟隨軟體語言切換而自動改變的問題 _[`issue #19`](https://github.com/SuperMonster003/AutoJs6/issues/19)_
* `修復` 定時任務啟動延時顯著 (試修) _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `修復` JavaScript 模組名被覆蓋宣告時導致存在依賴關係的內部模組無法正常使用的問題 _[`issue #29`](https://github.com/SuperMonster003/AutoJs6/issues/29)_
* `修復` 高版本安卓系統點選快速設定面板中相關圖示後面板可能無法自動收起的問題 (試修) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `修復` 高版本安卓系統可能出現部分頁面與通知欄區域重疊的問題
* `修復` Android 10+ 無法正常執行有關設定畫筆顏色的範例程式碼的問題
* `修復` 範例程式碼 "音樂管理器" 更正檔名為 "檔案管理器" 並恢復正常功能
* `修復` 檔案管理器下拉重新整理時可能出現定位漂移的問題
* `修復` ui 模組作用域繫結錯誤導致部分基於 UI 的指令碼無法訪問元件屬性的問題
* `修復` 錄製指令碼後的輸入檔名對話方塊可能因外部區域點選導致已錄製內容丟失的問題
* `修復` 文件中部分章節標題超出螢幕寬度時無法自動換行造成內容丟失的問題
* `修復` 文件中的範例程式碼區域無法正常左右滑動的問題
* `修復` 文件頁面下拉重新整理時表現異常且無法撤銷重新整理操作的問題 (試修)
* `修復` 應用初始安裝後主頁抽屜夜間模式開關聯動失效的問題
* `修復` 系統夜間模式開啟時應用啟動後強制開啟夜間模式的問題
* `修復` 夜間模式開啟後已設定的主題色可能無法生效的問題
* `修復` 夜間模式下部分設定選項文字與背景色相同而無法辨識的問題
* `修復` Android 7.x 系統在夜間模式關閉時導航欄按鈕難以辨識的問題
* `修復` 關於頁面功能按鈕文字長度過大導致文字顯示不完全的問題
* `修復` 主頁抽屜設定項標題長度過大導致文字與按鈕重疊的問題
* `修復` 主頁抽屜權限開關在提示訊息對話方塊消失後可能出現狀態未同步的問題
* `修復` Root 權限修改主頁抽屜權限開關失敗時未繼續彈出 ADB 工具對話方塊的問題
* `修復` Root 權限顯示指標位置在初次使用時提示無權限的問題
* `修復` 圖示選擇頁面的圖示元素排版異常
* `修復` 程式碼編輯器啟動時可能因夜間模式設定導致閃屏的問題 (試修)
* `修復` 程式碼編輯器設定字型大小時可用最大值受限的問題
* `修復` 部分安卓系統指令碼執行結束時日誌中無法統計執行時長的問題
* `修復` 使用浮動按鈕選單關閉按鈕後重啟應用時浮動按鈕依然顯示的問題
* `修復` 佈局層次分析時長按列表項可能導致彈出選單溢位下方螢幕的問題
* `修復` http.post 等方法可能出現的請求未關閉異常
* `修復` colors.toString 方法在 Alpha 通道為 0 時其通道資訊在結果中丟失的問題
* `最佳化` 重定向 Auto.js 4.x 版本的公有類以實現儘可能的向下相容 (程度有限)
* `最佳化` 合併全部專案模組避免可能的迴圈引用等問題 (臨時移除 inrt 模組)
* `最佳化` Gradle 構建配置從 Groovy 遷移到 KTS
* `最佳化` Rhino 異常訊息增加多語言支援
* `最佳化` 主頁抽屜權限開關僅在開啟時彈出提示訊息
* `最佳化` 主頁抽屜佈局緊貼於狀態列下方避免頂部顏色條的低相容性
* `最佳化` 客戶端及服務端建立連線後在主頁抽屜顯示對應裝置的 IP 地址
* `最佳化` 檢查更新/下載更新/更新提示功能相容 Android 7.x 系統
* `最佳化` 重新設計設定頁面 (遷移至 AndroidX)
* `最佳化` 設定頁面支援長按設定選項獲取詳細資訊
* `最佳化` 夜間模式增加 "跟隨系統" 設定選項 (Android 9+)
* `最佳化` 應用啟動畫面適配夜間模式
* `最佳化` 主題色增加更多 Material Design Color (材料設計顏色) 選項
* `最佳化` 主頁搜尋框的提示文字顏色適配夜間模式
* `最佳化` 對話方塊/文字/FAB/AppBar/列表項等部件適配夜間模式
* `最佳化` 應用圖示增加數字標識以提升多個開源版本共存使用者的使用體驗
* `最佳化` 檔案管理器/任務面板等列表項圖示適當輕量化並適配主題色
* `最佳化` 文件/設定/關於/主題色/佈局分析等頁面及浮動按鈕選單適配夜間模式
* `最佳化` 點選浮動按鈕佈局分析按鈕直接進行佈局範圍分析
* `最佳化` 佈局分析主題自適應 (浮動視窗跟隨應用主題, 快速設定面板跟隨系統主題)
* `最佳化` 頁面佈局儘可能相容 RTL (Right-To-Left) 佈局
* `最佳化` 關於頁面增加圖示動畫效果
* `最佳化` 關於頁面版權宣告文字自動更新年份資訊
* `最佳化` 應用初始安裝後自動決定並設定合適的工作目錄
* `最佳化` 禁用文件頁面雙指縮放功能避免文件內容顯示異常
* `最佳化` 任務面板列表項按相對路徑簡化顯示任務的名稱及路徑
* `最佳化` 程式碼編輯器按鈕文字適當縮寫避免文字內容溢位
* `最佳化` 程式碼編輯器設定字型大小支援恢復預設值
* `最佳化` 提升浮動按鈕點選響應速度
* `最佳化` 佈局控制元件資訊列表按可能的使用頻率重新排序
* `最佳化` 佈局控制元件資訊點選複製時根據選擇器型別自動最佳化輸出格式
* `最佳化` ui.R 及 auto.R 可便捷獲取 AutoJs6 的資源 ID
* `最佳化` 使用浮動視窗選擇檔案時按返回鍵可返回至上級目錄而非直接關閉視窗
* `最佳化` 客戶端模式連線電腦輸入地址時支援數字有效性檢測及點分符號自動轉換
* `最佳化` 部分全域物件及內建模組增加覆寫保護 (參閱 專案文件 > 全域物件 > [覆寫保護](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `最佳化` importClass 和 importPackage 支援字串參數及不定長參數
* `最佳化` ui.run 支援出現異常時列印棧追蹤資訊
* `最佳化` app 模組中與操作應用相關的方法支援 App 型別參數及應用別名參數
* `最佳化` app.startActivity 等支援 url 選項參數 (參閱 範例程式碼 > 應用 > 意圖)
* `最佳化` dialogs 模組中與非同步回呼相關的方法支援省略預填參數
* `最佳化` device 模組獲取 IMEI 或硬體序列號失敗時返回 null 而非丟擲異常
* `最佳化` 提升 console.show 顯示的日誌浮動視窗文字亮度以增強內容辨識度
* `最佳化` ImageWrapper#saveTo 支援相對路徑儲存影像檔案
* `最佳化` 重新設計 colors 全域物件並增加 HSV/HSL 等色彩模式支援 (參閱 專案文件 > [顏色](https://supermonster003.github.io/AutoJs6-Documentation/#/color))
* `依賴` 本地化 Android Job 版本 1.4.3
* `依賴` 本地化 Android Plugin Client SDK For Locale 版本 9.0.0
* `依賴` 本地化 GitHub API 版本 1.306
* `依賴` 附加 JCIP Annotations 版本 1.0
* `依賴` 附加 AndroidX WebKit 版本 1.5.0
* `依賴` 附加 Commons IO 版本 2.8.0
* `依賴` 附加 Desugar JDK Libs 版本 2.0.0
* `依賴` 附加 Jackson DataBind 版本 2.13.3
* `依賴` 附加 Jaredrummler Android Device Names 版本 2.1.0
* `依賴` 附加 Jaredrummler Animated SVG View 版本 1.0.6
* `依賴` 替換 Jrummyapps ColorPicker 版本 2.1.7 為 Jaredrummler ColorPicker 版本 1.1.0
* `依賴` 升級 Android SDK 版本 32 -> 33
* `依賴` 升級 Gradle 版本 7.5-rc-1 -> 8.0-rc-1
* `依賴` 升級 Gradle 構建工具版本 7.4.0-alpha02 -> 8.0.0-alpha09
* `依賴` 升級 Kotlin Gradle 外掛版本 1.6.10 -> 1.8.0-RC2
* `依賴` 升級 Android Material 版本 1.6.0 -> 1.7.0
* `依賴` 升級 AndroidX Annotation 版本 1.3.0 -> 1.5.0
* `依賴` 升級 AndroidX AppCompat 版本 1.4.1 -> 1.4.2
* `依賴` 升級 Android Analytics 版本 13.3.0 -> 14.0.0
* `依賴` 升級 Gson 版本 2.9.0 -> 2.10
* `依賴` 升級 Joda Time 版本 2.10.14 -> 2.12.1
* `依賴` 升級 Kotlinx Coroutines 版本 1.6.1-native-mt -> 1.6.1
* `依賴` 升級 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.7 -> 5.0.0-alpha.9
* `依賴` 升級 Zip4j 版本 2.10.0 -> 2.11.2
* `依賴` 升級 Glide 版本 4.13.2 -> 4.14.2
* `依賴` 升級 JUnit Jupiter 版本 5.9.0 -> 5.9.1

# v6.1.1

###### 2022/05/31

* `新增` 檢查更新/下載更新/更新提示功能 (參閱 設定頁面) (暫不支援 Android 7.x 系統)
* `修復` 應用在 Android 10 系統無法讀寫外部儲存的問題 _[`issue #17`](https://github.com/SuperMonster003/AutoJs6/issues/17)_
* `修復` 程式碼編輯器長按時可能導致應用崩潰的問題 _[`issue #18`](https://github.com/SuperMonster003/AutoJs6/issues/18)_
* `修復` 程式碼編輯器長按選單 "刪除行" 和 "複製行" 功能無效的問題
* `修復` 程式碼編輯器選項選單中 "貼上" 功能缺失的問題
* `最佳化` 部分異常訊息字串資源化 (en/zh)
* `最佳化` 調整內容未儲存對話方塊的按鈕佈局並增加顏色區分
* `依賴` 附加 GitHub API 版本 1.306
* `依賴` 替換 retrofit2-rxjava2-adapter 版本 1.0.0 為 adapter-rxjava2 版本 2.9.0

# v6.1.0

###### 2022/05/26 - 包名變更, 謹慎升級

* `提示` 修改應用包名為 org.autojs.autojs6 避免與開源 Auto.js 應用包名衝突
* `新增` 主頁抽屜增加 "投影媒體權限" 開關 (Root/ADB 方式) (開關狀態檢測為實驗性)
* `新增` 檔案管理器支援顯示隱藏檔案和資料夾 (參閱 設定頁面)
* `新增` 強制 Root 檢查功能 (參閱 設定頁面及範例程式碼)
* `新增` autojs 模組, 用於獲取及操作 AutoJs6 相關資訊 (參閱 範例程式碼 > AutoJs6)
* `新增` tasks 模組, 用於管理定時任務 (參閱 範例程式碼 > 任務)
* `新增` console.launch 方法, 用於開啟日誌頁面
* `新增` util.morseCode 工具, 用於摩斯電碼處理 (參閱 範例程式碼 > 工具 > 摩斯電碼)
* `新增` util.versionCodes 工具, 用於查詢安卓版本資訊 (參閱 範例程式碼 > 工具 > 安卓版本資訊查詢)
* `新增` util.getClass 等方法, 用於獲取 Java 類及類名 (參閱 範例程式碼 > 工具 > 獲取類與類名)
* `新增` timers.setIntervalExt 方法, 用於條件週期執行 (參閱 範例程式碼 > 定時器 > 條件週期執行)
* `新增` colors.toInt/rgba 等方法, 用於顏色轉換 (參閱 範例程式碼 > 影像與顏色 > 基本顏色轉換)
* `新增` automator.isServiceRunning/ensureService 方法, 用於檢查及確保無障礙服務可用
* `新增` automator.lockScreen 等方法, 用於 Android 9 新增的無障礙操作 (參閱 範例程式碼 > 無障礙服務 > Android 9 新增)
* `新增` automator.headsethook 等方法, 用於 Android 11 新增的無障礙操作 (參閱 範例程式碼 > 無障礙服務 > Android 11 新增)
* `新增` automator.captureScreen 方法, 用於獲取無障礙服務螢幕截圖 (參閱 範例程式碼 > 無障礙服務 > 獲取螢幕截圖)
* `新增` dialogs.build 方法支援 animation, linkify 等選項參數 (參閱 範例程式碼 > 對話方塊 > 個性化對話方塊)
* `修復` dialogs.build 方法 inputHint, itemsSelectedIndex 等選項參數功能異常
* `修復` JsDialog#on('multi_choice') 回呼參數功能異常
* `修復` UiObject#parent().indexInParent() 總是返回 -1 的問題 _[`issue #16`](https://github.com/SuperMonster003/AutoJs6/issues/16)_
* `修復` Promise.resolve() 返回的 Thenable 在臨近指令碼結束時可能不被呼叫的問題
* `修復` 包名或類名中可能的拼寫失誤 (boardcast -> broadcast/auojs -> autojs)
* `修復` images.requestScreenCapture 方法在高版本安卓系統可能導致應用崩潰的問題 (API >= 31)
* `修復` 多個指令碼實例同時呼叫 images.requestScreenCapture 方法時可能導致應用崩潰的問題
* `修復` 呼叫 new RootAutomator() 可能出現的假死問題
* `最佳化` RootAutomator 在無 Root 權限時將無法實例化
* `最佳化` 重新設計 "關於應用與開發者" 頁面
* `最佳化` 重構全部內建 JavaScript 模組
* `最佳化` 重構全部 Gradle 構建指令碼並增加公共配置指令碼 (config.gradle)
* `最佳化` Gradle 構建工具支援版本號自動管理及構建檔案自動命名
* `最佳化` Gradle 構建工具增加 task 支援附加 CRC32 摘要到構建檔案 (appendDigestToReleasedFiles)
* `最佳化` shell 方法將呼叫異常寫入返回結果, 不再直接丟擲異常 (無需 try/catch)
* `最佳化` 使用 Rhino 內建的 JSON 替代原 json2 模組
* `最佳化` auto.waitFor 方法支援超時參數
* `最佳化` threads.start 方法支援箭頭函式參數
* `最佳化` console.trace 方法支援日誌等級參數 (參閱 範例程式碼 > 控制檯 > 列印呼叫棧)
* `最佳化` 控制檯字型採用 Material Color 增強普通及夜間主題下的字型可讀性
* `最佳化` device.vibrate 方法支援模式振動及摩斯電碼振動 (參閱 範例程式碼 > 裝置 > 模式振動/摩斯電碼振動)
* `最佳化` 外部儲存讀寫權限適配高版本安卓系統 (API >= 30)
* `最佳化` 儲存 ImageWrapper 所有實例弱引用並在指令碼結束時自動回收 (實驗性)
* `依賴` 附加 CircleImageView 版本 3.1.0
* `依賴` 升級 Android Analytics 版本 13.1.0 -> 13.3.0
* `依賴` 升級 Gradle 構建工具版本 7.3.0-alpha06 -> 7.4.0-alpha02
* `依賴` 升級 Android Job 版本 1.4.2 -> 1.4.3
* `依賴` 升級 Android Material 版本 1.5.0 -> 1.6.0
* `依賴` 升級 CrashReport 版本 2.6.6 -> 4.0.4
* `依賴` 升級 Glide 版本 4.13.1 -> 4.13.2
* `依賴` 升級 Joda Time 版本 2.10.13 -> 2.10.14
* `依賴` 升級 Kotlin Gradle 外掛版本 1.6.10 -> 1.6.21
* `依賴` 升級 Kotlinx Coroutines 版本 1.6.0 -> 1.6.1-native-mt
* `依賴` 升級 LeakCanary 版本 2.8.1 -> 2.9.1
* `依賴` 升級 OkHttp3 版本 5.0.0-alpha.6 -> 5.0.0-alpha.7
* `依賴` 升級 Rhino 引擎版本 1.7.14 -> 1.7.15-SNAPSHOT
* `依賴` 升級 Zip4j 版本 2.9.1 -> 2.10.0
* `依賴` 移除 Groovy JSON 版本 3.0.8
* `依賴` 移除 Kotlin Stdlib JDK7 版本 1.6.21

# v6.0.3

###### 2022/03/19

* `新增` 多語言切換功能 (尚不完善)
* `新增` recorder 模組, 用於計時 (參閱 範例程式碼 > 計時器)
* `新增` 無障礙服務支援使用 "修改安全設定權限" 自動啟用, 並提供對應設定開關
* `修復` 點選快速設定面板中相關圖示後面板未自動收起的問題 (試修) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `修復` toast 使用強制顯示參數時可能導致 AutoJs6 崩潰的問題
* `修復` Socket 傳輸資料頭部資訊不完整時可能導致 AutoJs6 崩潰的問題
* `最佳化` 啟動或重啟 AutoJs6 時根據選項設定自動開啟無障礙服務
* `最佳化` 開啟浮動按鈕開關時嘗試自動開啟無障礙服務
* `最佳化` 所有資原始檔補全元素對應的英文翻譯
* `最佳化` 調整主頁抽屜佈局並減小條目間距
* `最佳化` 主頁抽屜增加前臺服務狀態開關的同步
* `最佳化` 主頁抽屜展開時立即按需同步開關狀態
* `最佳化` 顯示指標位置增加狀態檢測及結果提示
* `最佳化` 支援 64 位作業系統 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `最佳化` 浮動按鈕初始化時同時應用透明度設定 (無需點選後再應用透明度)
* `最佳化` 重置檔案內容時增加是否為範例程式碼檔案的檢測並增加結果提示
* `最佳化` 轉移打包外掛下載地址 GitHub -> JsDelivr
* `依賴` 附加 Zeugma Solutions LocaleHelper 版本 1.5.1
* `依賴` 升級 Android SDK 版本 31 -> 32
* `依賴` 升級 Kotlinx Coroutines 版本 1.6.0-native-mt -> 1.6.0
* `依賴` 升級 OpenCV 版本 3.4.3 -> 4.5.4 -> 4.5.5 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `依賴` 升級 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.4 -> 5.0.0-alpha.6
* `依賴` 升級 Gradle 構建工具版本 7.2.0-beta01 -> 7.3.0-alpha06
* `依賴` 升級 Auto.js-ApkBuilder 版本 1.0.1 -> 1.0.3
* `依賴` 升級 Glide Compiler 版本 4.12.0 -> 4.13.1
* `依賴` 升級 Gradle 版本 7.4-rc-2 -> 7.4.1
* `依賴` 升級 Gson 版本 2.8.9 -> 2.9.0
* `依賴` 降級 Android Material 版本 1.6.0-alpha02 -> 1.5.0

# v6.0.2

###### 2022/02/05

* `新增` images.bilateralFilter 方法, 用於影像雙邊濾波
* `修復` 多次呼叫 toast 只生效最後一次呼叫的問題
* `修復` toast.dismiss 方法可能無效的問題
* `修復` 客戶端模式及服務端模式開關可能無法正常工作的問題
* `修復` 客戶端模式及服務端模式開關狀態不能正常重新整理的問題
* `修復` Android 7.x 解析 UI 模式 text 元素異常 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](https://github.com/SuperMonster003/AutoJs6/issues/4)_ _[`issue #9`](https://github.com/SuperMonster003/AutoJs6/issues/9)_
* `最佳化` 忽略 sleep 方法丟擲的 ScriptInterruptedException 異常
* `依賴` 附加 AndroidX AppCompat (Legacy) 版本 1.0.2
* `依賴` 升級 AndroidX AppCompat 版本 1.4.0 -> 1.4.1
* `依賴` 升級 AndroidX Preference 版本 1.1.1 -> 1.2.0
* `依賴` 升級 Rhino 引擎版本 1.7.14-SNAPSHOT -> 1.7.14
* `依賴` 升級 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.3 -> 5.0.0-alpha.4
* `依賴` 升級 Android Material 版本 1.6.0-alpha01 -> 1.6.0-alpha02
* `依賴` 升級 Gradle 構建工具版本 7.2.0-alpha06 -> 7.2.0-beta01
* `依賴` 升級 Gradle 版本 7.3.3 -> 7.4-rc-2

# v6.0.1

###### 2022/01/01

* `新增` 連線 VSCode 外掛支援客戶端 (LAN) 及服務端 (LAN/ADB) 方式 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` base64 模組, 用於 Base64 編解碼 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` isInteger/isNullish/isObject/isPrimitive/isReference 全域方法, 用於型別判斷
* `新增` Object.getOwnPropertyDescriptors 相容實現 (polyfill)
* `新增` Array.prototype.flat 相容實現 (polyfill)
* `最佳化` global.sleep 方法支援隨機範圍及負數參數
* `最佳化` global.toast 方法支援時長設定, 強制覆蓋及 dismiss 操作
* `最佳化` 包名物件全域化 (okhttp3/androidx/de)
* `依賴` 升級 Android Material 版本 1.5.0-beta01 -> 1.6.0-alpha01
* `依賴` 升級 Gradle 構建工具版本 7.2.0-alpha04 -> 7.2.0-alpha06
* `依賴` 升級 Kotlinx Coroutines 版本 1.5.2-native-mt -> 1.6.0-native-mt
* `依賴` 升級 Kotlin Gradle 外掛版本 1.6.0 -> 1.6.10
* `依賴` 升級 Gradle 版本 7.3 -> 7.3.3

# v6.0.0

###### 2021/12/01

* `新增` 主頁抽屜底部增加重啟應用按鈕
* `新增` 主頁抽屜增加 "忽略電池最佳化"/"顯示在其他應用上層" 等開關
* `修復` 應用初始安裝後部分割槽域主題顏色渲染異常的問題
* `修復` sign.property 檔案不存在時無法構建專案的問題
* `修復` 定時任務面板一次性任務的月份存取錯誤
* `修復` 應用設定頁面開關顏色不隨主題變更的問題
* `修復` 無法識別打包外掛及打包外掛下載地址無效的問題
* `修復` 主頁抽屜 "檢視使用情況權限" 開關狀態可能不同步的問題
* `修復` TemplateMatching.fastTemplateMatching 潛在的 Mat 記憶體洩漏問題
* `最佳化` ViewUtil.getStatusBarHeight 提升相容性
* `最佳化` 主頁抽屜移除使用者登入相關模組並移除佈局佔位
* `最佳化` 主頁移除社群及市場標籤頁面並最佳化佈局對齊方式
* `最佳化` 修改一些設定選項的預設開關狀態
* `最佳化` 關於頁面增加 SinceDate 並最佳化 Copyright 顯示
* `最佳化` 升級 JSON 模組至 2017-06-12 版本並整合 cycle.js
* `最佳化` 移除 Activity 前置時的自動檢查更新功能並移除檢查更新相關按鈕
* `最佳化` AppOpsKt#isOpPermissionGranted 內部程式碼邏輯
* `最佳化` ResourceMonitor 使用 ReentrantLock 增強安全性 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `最佳化` 使用 Maven Central 等倉庫替換 JCenter 倉庫
* `最佳化` 抽離並移除重複的本地庫檔案
* `依賴` 本地化 CrashReport 版本 2.6.6
* `依賴` 本地化 MutableTheme 版本 1.0.0
* `依賴` 附加 AndroidX Preference 版本 1.1.1
* `依賴` 附加 AndroidX SwipeRefreshLayout 版本 1.1.0
* `依賴` 升級 Android SDK 版本 28 -> 30 -> 31
* `依賴` 升級 Android Analytics 版本 7.0.0 -> 13.1.0
* `依賴` 升級 Android Annotations 版本 4.5.2 -> 4.8.0
* `依賴` 升級 Gradle 構建工具版本 3.2.1 -> 4.1.0 -> 7.0.3 -> 7.2.0-alpha04
* `依賴` 升級 Android Job 版本 1.2.6 -> 1.4.2
* `依賴` 升級 Android Material 版本 1.1.0-alpha01 -> 1.5.0-beta01
* `依賴` 升級 AndroidX MultiDex 版本 2.0.0 -> 2.0.1
* `依賴` 升級 Apache Commons Lang3 版本 3.6 -> 3.12.0
* `依賴` 升級 AndroidX AppCompat 版本 1.0.2 -> 1.4.0
* `依賴` 升級 ButterKnife Gradle 外掛版本 9.0.0-rc2 -> 10.2.1 -> 10.2.3
* `依賴` 升級 ColorPicker 版本 2.1.5 -> 2.1.7
* `依賴` 升級 Espresso Core 版本 3.1.1-alpha01 -> 3.5.0-alpha03
* `依賴` 升級 EventBus 版本 3.0.0 -> 3.2.0
* `依賴` 升級 Glide Compiler 版本 4.8.0 -> 4.12.0
* `依賴` 升級 Gradle Build Tool 版本 29.0.2 -> 30.0.2
* `依賴` 升級 Gradle 版本 4.10.2 -> 6.5 -> 7.0.2 -> 7.3
* `依賴` 升級 Groovy-Json 外掛版本 3.0.7 -> 3.0.8
* `依賴` 升級 Gson 版本 2.8.2 -> 2.8.9
* `依賴` 升級 Java 版本 8 -> 11 -> 16
* `依賴` 升級 Joda Time 版本 2.9.9 -> 2.10.13
* `依賴` 升級 JUnit 版本 4.12 -> 4.13.2
* `依賴` 升級 Kotlin Gradle 外掛版本 1.3.10 -> 1.4.10 -> 1.6.0
* `依賴` 升級 Kotlinx Coroutines 版本 1.0.1 -> 1.5.2-native-mt
* `依賴` 升級 LeakCanary 版本 1.6.1 -> 2.7
* `依賴` 升級 LicensesDialog 版本 1.8.1 -> 2.2.0
* `依賴` 升級 Material Dialogs 版本 0.9.2.3 -> 0.9.6.0
* `依賴` 升級 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.2 -> 5.0.0-alpha.3
* `依賴` 升級 ReactiveX RxJava2 RxAndroid 版本 2.0.1 -> 2.1.1
* `依賴` 升級 ReactiveX RxJava2 版本 2.1.2 -> 2.2.21
* `依賴` 升級 Retrofit2 Converter Gson 版本 2.3.0 -> 2.9.0
* `依賴` 升級 Retrofit2 Retrofit 版本 2.3.0 -> 2.9.0
* `依賴` 升級 Zip4j 版本 1.3.2 -> 2.9.1
* `依賴` 升級 Rhino 引擎版本 1.7.7.2 -> 1.7.13 -> 1.7.14-SNAPSHOT
* `依賴` 升級 OpenCV 版本 3.4.3 -> 4.5.4