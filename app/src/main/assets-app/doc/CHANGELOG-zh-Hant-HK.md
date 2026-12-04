******

### 發行歷史

******

# v6.8.1

###### 2026/12/05 - 最終版本, 項目已停止維護

* `提示` AutoJs6 已於 2026 年 12 月 2 日宣佈永久停止維護, 6.8.1 是最後一個版本; 源代碼, 文檔與歷史討論保留在 GitHub, 各倉庫於 2026 年 12 月歸檔為唯讀
* `提示` 域名 autojs6.com 在 2027 年 3 月 23 日到期後不再屬於本項目, 舊版本中的在線文檔與短鏈接屆時失效, 請以 GitHub 上的地址為準, 文檔的新地址是 https://supermonster003.github.io/AutoJs6-Documentation/
* `提示` Pinyin4j 插件 1.4.0 與 Java Libraries 插件 1.0.0 需要 AutoJs6 6.8.1, 升級後腳本可再次直接使用其中的 Java 類 (如 net.sourceforge.pinyin4j.PinyinHelper, org.apache.commons.lang3.StringUtils), 寫法與 6.8.0 之前相同, 打包應用也可帶入這些類
* `提示` 打包應用不再包含只供 AutoJs6 使用的功能, camera, gallery, terminal 等需要插件的模塊在打包應用中不可用, 調用時報 PACKAGED_APP_UNAVAILABLE
* `新增` "需要插件" 對話框, 用於在腳本因缺少插件而失敗時列出缺少的插件, 點 "安裝" 即開啟插件安裝精靈並選中這些插件 (後台運行時改為發送通知, 並在日誌中給出安裝連結)
* `新增` 插件中心與主頁插件標籤頁的插件列表支持按分類篩選, 列表上方的標籤行列出各分類及插件數, 可與搜尋, 篩選及排序同時使用 (AutoJs4 Runtime 改列入 "指令碼執行環境", Bundled Libraries 與 Java Libraries 改列入新增的 "指令碼庫")
* `新增` 插件中心, 主頁插件標籤頁與插件安裝精靈的插件列表支持多欄顯示, 插件中心與插件標籤頁還支持分割窗格, 每個窗格有各自的分類, 篩選, 排序與搜索 (預設按列表寬度自動分欄, 也可分別為豎屏與橫屏設置; 欄較窄時按鈕收進 "更多" 菜單, 狀態改由名稱顏色與圖標表示) (入口: 插件中心菜單 > 多欄顯示)
* `新增` 插件中心支持一次更新全部可更新的插件: 列表上方顯示可更新的插件數與合計大小, 點 "全部更新" 打開清單, 確認後依次下載並安裝所勾選的插件 (可中途停止, 已下載的安裝包保留; 已關閉的插件更新後仍保持關閉)
* `新增` 插件中心與主頁插件標籤頁的插件列表支持長按多選, 可對所選插件批量啟用, 禁用, 更新, 安裝, 卸載與隱藏, 以及顯示或隱藏啟動器圖示 (每項操作只作用於適用的插件, 完成後提示處理與跳過的個數)
* `新增` 插件中心全局設置頁面增加 "預下載更新包" 開關與 "安裝包緩存" 選項, 前者在不計流量的網絡上隨每天的更新檢查預先下載插件新版本, 後者用於查看並清理下載的安裝包 (預下載需要開啟 "自動檢查插件更新") (入口: 插件中心菜單 > 全局設置)
* `新增` 插件中心的插件設定頁增加 "開啟插件設定頁", "發行歷史" 與 "關於插件與開發者", 分別用於開啟插件本身的設定頁 (如 MCP Server 的連接埠與權杖), 查看各版本的更新內容, 以及查看開發者信息並開啟項目頁; 第三方插件可在清單中聲明自己的設定頁 (參閲 項目文檔 > [插件設定頁入口](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `新增` 插件詳情對話框菜單增加 "選擇 ABI 下載安裝", 用於手動選擇要下載的插件 ABI 版本 (不適用的項目變灰並說明原因), 所選 ABI 按插件記住, 之後的更新沿用, 也可改回 "自動" (入口: 插件中心 > 插件詳情 > 菜單 > 選擇 ABI 下載安裝)
* `新增` 腳本可再次直接使用由官方插件匯出的 Java 類, 寫法與 6.8.0 之前相同 (目前為 Pinyin4j 插件 1.4.0 或以上版本中的 Pinyin4j, Java Libraries 插件 1.0.0 或以上版本中的 Apache Commons Lang3, Commons IO 與 Jackson); 插件未安裝或未啟用, 或用到 6.8.0 起不再內置的 Java 程式庫時, 錯誤訊息之後給出安裝指引或替代模組
* `新增` 打包應用支持帶入腳本用到的官方插件 Java 套件 (目前為 Pinyin4j 與 Java Libraries 插件), 運行打包應用的設備無需再安裝這些插件 (打包設備須已安裝並啟用對應插件; 未能帶入時打包成功對話框說明原因)
* `新增` alarms 模塊, 用於新建, 修改, 刪除及查詢鬧鐘, 控制正在響鈴的鬧鐘, 使用計時器與秒錶, 並可為鬧鐘綁定腳本或在腳本中監聽鬧鐘事件 (需要 3-Chime Alarm 插件, 計時器與秒錶需要 1.1.0 或以上版本)
* `新增` alarms 模塊支持節假日與關閉挑戰: alarms.holidays 用於查詢節假日與補班日, 鬧鐘可在節假日跳過或只在工作日響; 新建鬧鐘時可要求先答對算術題, 搖晃手機或輸入文字才能關閉 (節假日需要 3-Chime Alarm 1.2.0, 關閉挑戰需要 1.3.0 或以上版本)
* `新增` alarms.system, 用於經系統時鐘應用設置鬧鐘與計時器, 打開鬧鐘或計時器列表, 關閉或貪睡正在響鈴的鬧鐘, 以及查詢系統中的下一個鬧鐘 (不需要插件, 實際效果取決於系統時鐘應用)
* `新增` camera 模塊, 用於列出鏡頭, 在界面或懸浮窗中預覽, 逐幀分析 (幀可直接交給 ocr, barcode 等模塊識別), 拍照, 以及控制閃光燈, 變焦, 曝光與對焦 (需要 3-Prism Camera 插件) (參閲 示例代碼 > 3-Prism Camera)
* `新增` video 與 audio 模塊 (也可寫作 $video / $audio), 用於視頻與音頻的剪輯, 拼接, 變速, 轉碼, 截取幀, 生成 GIF, 字幕與混音等加工, Node.js 及 Bun 腳本也可使用 (需要 3-Slate Studio 插件; Bun 腳本需在 Bun Runtime 插件設置中開啟 "Bun 影片與音訊") (參閲 示例代碼 > 3-Slate Studio)
* `新增` video.record 與 audio.record, 用於錄製屏幕 (可同時錄入麥克風或設備播放的聲音) 及錄音, 停止後才把文件保存到目標位置, 取消或出錯時不留下文件, Node.js 及 Bun 腳本的 recorder 模塊同樣如此 (不需要插件; 錄製屏幕前需調用 images.requestScreenCapture)
* `新增` xlsx 模塊 (也可寫作 $xlsx), 用於讀寫, 轉換, 合併, 拆分及加密 xlsx/xlsm/xls/csv/tsv/ods 表格文件, 按儲存格編輯工作表, 按模板填入數據生成報表, 添加圖表, 把表格渲染為圖片及在查看器中顯示表格 (需要 3-Tally Sheet 插件, 模板, 圖表, 圖片與 ods 需要 1.1.0 或以上版本) (參閲 示例代碼 > 3-Tally Sheet)
* `新增` pdf 模塊 (也可寫作 $pdf), 用於讀取 PDF 的信息, 文字與目錄, 把頁面渲染為圖片, 合併, 拆分與重排頁面, 由圖片, 文字或 HTML 生成 PDF, 加密, 填寫表單, 加水印與頁碼, 壓縮, 修改文檔屬性, 以及把掃描件識別為可搜索的 PDF (需要 3-Paper PDF 插件, 表單, 水印, 壓縮與可搜索 PDF 需要 1.1.0 或以上版本, 可搜索 PDF 還需要任一 OCR 插件) (參閲 示例代碼 > 3-Paper PDF)
* `新增` 打包應用支持 xlsx 與 pdf 模塊, 運行時需要 3-Tally Sheet 或 3-Paper PDF 插件 (打包時自動加入所需權限; Node.js 項目需聲明 files 能力, Bun 項目需在 hostCapabilities 中聲明 xlsx.control 或 pdf.control)
* `新增` "打包應用" 頁面新增 "保留語言" 與 "系統服務" 選項, 可只保留部分界面語言以減小體積, 也可不聲明無障礙服務或通知監聽服務, 打包應用就不會出現在系統的對應列表中 (需要 APK Builder Template 插件 1.3.0 或更高版本)
* `新增` 項目配置頁的菜單增加 "改用規範鍵名", 把 project.json 中的別名鍵 (如 package, version_code, splashText) 一次改為規範鍵名, 各項設置不變 (參閲 項目文檔 > [改用規範鍵名](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_
* `新增` 官方插件可把生成的代碼在 AutoJs6 編輯器中打開為未保存的新腳本, 由用戶確認後保存
* `新增` "管理 AutoJs6 設定" 頁面的導出, 導入與週期備份支持官方插件的設置, 含密鑰或令牌的插件默認不勾選並加密保存, settings.categories 與 settings.export 也可列出與導出插件設置 (需要插件支持, 首批為 3-Macaw Speech 1.5.0, MCP Server 1.3.0 及 3-Stove Agent 1.4.0 或更高版本) (參閲 項目文檔 > [設置](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `新增` 伴生包 (.aj6pack 檔案), 用於把官方插件, 設置, 權限配置與工作目錄中的腳本打包成一個檔案, 在新裝 AutoJs6 的裝置上一次完成插件安裝, 設置匯入, 權限申請與檔案寫入 (憑據加密保存, 應用前先校驗並確認) (入口: 設定 > 管理 AutoJs6 設定 > 匯出伴生包 / 應用伴生包) (參閲 項目文檔 > [伴生包](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack))
* `新增` 伴生包支持從電腦經 adb 部署到一部或多部裝置: 配合電腦端命令行 autojs6-companion (npm 包), 一條命令完成 AutoJs6 與插件的安裝, 權限授予, 設置匯入與檔案寫入, 裝置上通常不需要點按 (需要開啟 USB 偵錯) (參閲 項目文檔 > [伴生包](https://supermonster003.github.io/AutoJs6-Documentation/#/companionPack?id=从电脑部署))
* `新增` 開發者選項頁面增加 "清理插件中心緩存" 選項, 用於清理在線索引, 已安裝插件信息, 下載的安裝包與圖標緩存 (入口: 設置 > 開發者 > 開發者選項 > 緩存與重置)
* `新增` 設置頁面增加 "屏幕捕獲範圍" 選項, 用於在 Android 14 及以上版本的屏幕捕獲授權窗口中選擇單個應用或整個屏幕 (默認為整個屏幕; 只捕獲單個應用時截圖座標可能與屏幕座標不同) (入口: 設置 > 腳本運行) _[`issue #591`](https://github.com/SuperMonster003/AutoJs6/issues/591)_
* `新增` "屏幕捕獲器前台服務" 的通知寫明當前的捕獲者 (腳本文件名, 網頁標題, MCP 客戶端名稱或插件名稱), 並增加 "停止" 按鈕, 用於結束全部屏幕捕獲會話 (適用於 HyperOS 等沒有停止屏幕捕獲入口的系統) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `新增` 設置頁面增加 "無響應時自動重啓" 選項, 用於在 AutoJs6 主線程持續無響應 (如腳本在 UI 線程中死循環) 達到所選時長後自動重啓, 開發者選項增加 "無響應報告" 用於查看寫入的報告 (默認 60 秒; 10 分鐘內最多自動重啓 2 次) (入口: 設置 > 腳本運行)
* `新增` 可經 3-Probe Debugger 插件用 VS Code 等支持調試適配器協議 (DAP) 的調試器調試 AutoJs6 腳本 (含 TypeScript) 與 Node.js 腳本, 支持斷點, 日誌點, 數據斷點, 單步, 調用棧與變量查看, 腳本可用 debugging 模塊得知自身是否正被調試 (數據斷點需要插件 1.1.0 及以上版本; 用 VS Code 調試需要 VSCode 插件 1.3.0 及以上版本; 調試 Node.js 腳本還需要 Node.js Runtime 插件 2.2.0 及以上版本) (參閲 示例代碼 > 3-Probe Debugger) _[`issue #62`](https://github.com/SuperMonster003/AutoJs6/issues/62)_
* `新增` 主頁抽屜增加 "調試服務" 開關, 用於開啓 3-Probe Debugger 插件的調試服務供調試器連線, 文件管理器與編輯器增加 "調試運行", 讓腳本先等待調試器連線再運行 (需要 3-Probe Debugger 插件)
* `新增` 代碼編輯器調試時在底部顯示調試面板, 分為 "變量", "監視", "調用棧", "斷點" 四頁, 支持條件斷點, 日誌點與數據斷點 (值改變時暫停), 斷點與監視表達式隨文件保存, 子線程與定時器回調中的斷點也能停下 (使用 Ace 引擎時長按行號設置斷點需要 Ace Editor 插件 2.51.0 或更高版本)
* `新增` speech 模塊支援預先載入並保留語音引擎 (speech.prepare 與 keepLoaded 選項), 背景喚醒工作階段, 讀寫常駐喚醒 (speech.resident) 並可把常駐喚醒詞設為執行腳本, 識別結果還可帶每個字詞的時間戳, 用於製作字幕 (需要 3-Macaw Speech 1.6.0 或以上版本, 時間戳需要 1.7.0 或以上版本) (參閲 項目文檔 > [語音](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新增` speech.wake 方法支援 autoYield 選項參數, 用於在其他應用 (如錄音機, 輸入法的語音輸入) 錄音時自動讓出麥克風, 對方停止錄音後恢復; 喚醒工作階段的 pause/resume 方法及 speech.resident 對象的 pause/resume 方法與 paused 屬性, 用於暫停喚醒詞偵測並釋放麥克風; speech.resident.set 方法支援 autoYield, 用於設定常駐喚醒在其他應用錄音時是否讓出麥克風; 其他應用正在錄音令插件無法開啟麥克風或收到靜音時, 錯誤碼為 MICROPHONE_BUSY (需要 3-Macaw Speech 1.7.0 或以上版本) (參閲 項目文檔 > [語音](https://supermonster003.github.io/AutoJs6-Documentation/#/speech))
* `新增` 文件管理器增加收藏夾與最近瀏覽, 用於固定常用的目錄與文件及列出最近開啟的文件與目錄, 項目可拖動排序, 置頂與移除, 可設置點按項目時直接開啟還是跳至文件位置 (最近瀏覽的目錄需開啟 "記錄資料夾") (入口: 路徑菜單 > 收藏夾 / 最近瀏覽, 設置 > 文件管理器)
* `新增` 文件管理器的文件列表支持多欄顯示, 主介面文件頁還支持分割窗格, 每個窗格有各自的目錄與前進後退記錄, 可在窗格之間直接複製與移動文件 (預設按列表寬度自動分欄, 也可分別為豎屏與橫屏設置欄數與窗格數) (入口: 路徑菜單 > 多欄顯示, 設置 > 文件管理器 > 多欄顯示)
* `新增` 文件管理器主介面文件頁, 插件中心與主頁插件標籤頁的列表支持雙指縮放: 捏合增加一欄, 張開減少一欄 (分割窗格時增減窗格數), 縮放時底部的浮動條可切換顯示模式並調整數字
* `新增` 文件管理器 "自定義菜單項目" 頁面, 用於調整文件菜單與目錄菜單中各項目的順序, 顯示與分組 (長按拖動排序, 可一鍵恢復默認) (入口: 文件 / 目錄菜單 > 更多 > 自定義菜單項目, 設置 > 文件管理器 > 自定義菜單項目)
* `新增` 文件菜單與目錄菜單為每個插件增加一級菜單, 插件的動作收在其中 (如 "AutoJs4" 菜單, 僅在已安裝 AutoJs4 Runtime 插件時顯示); "版本歷史", "發送" 與 "用其他應用打開" 移入 "更多", 移除 "安裝 AutoJs4 Runtime" 菜單項目 (可在插件中心安裝)
* `新增` 文件管理器支持通過 3-Tally Sheet 插件打開 xlsx/xlsm/xls/csv/tsv/ods 表格文件, 並可對 ods 文件使用表格工具 (未安裝插件時提示前往插件中心安裝; ods 需要 3-Tally Sheet 插件 1.1.0 或更高版本)
* `新增` 文件管理器支持通過 3-Paper PDF 插件打開 PDF 文件, 並可在 PDF 文件的菜單中 "生成可搜索 PDF", 對掃描版 PDF 識別文字後在同一目錄生成可搜索的副本 (未安裝插件時提示前往插件中心安裝; 生成可搜索 PDF 需要 3-Paper PDF 插件 1.1.0 或更高版本以及任一 OCR 插件)
* `修復` 部分對話框中的輸入框顯示錯誤提示時, 底線仍為主題色, 與已變為錯誤色的標籤不一致的問題
* `修復` 應用圖標的快捷菜單中 "插件" 被 "捷徑備份" 佔位的問題, 恢復插件中心入口並統一圖標與文字風格
* `修復` 淺色主題下工具欄菜單中不可用的選項與可用選項顏色相同, 難以分辨的問題
* `修復` 夜間模式設為 "跟隨系統" 時, 在 AutoJs6 未運行期間切換系統深淺主題後再打開, 插件中心等界面的部分圖標與顏色仍按切換前的主題顯示的問題
* `修復` 設置頁等頁面的分類標題在從右到左書寫的佈局中顯示從左到右書寫的文字時靠左顯示, 與設置項的對齊方向相反的問題
* `修復` 使用不帶 file:// 前綴的本機路徑經 Intent 啟動腳本時提示 "無法處理文件", 以及 app.startActivity / app.intent 的選項為運行時拼接的字符串時被忽略, 導致目標應用無法跳轉到指定頁面的問題 _[`issue #587`](https://github.com/SuperMonster003/AutoJs6/issues/587)_
* `修復` events 模塊的按鍵, 觸摸, 通知等事件監聽器在 UI 線程執行, 導致其中調用 click 時應用無響應, 調用 findOne 等方法時報錯的問題 _[`issue #590`](https://github.com/SuperMonster003/AutoJs6/issues/590)_
* `修復` 作為 Java 接口傳入的 JS 函數 (如 view.setOnClickListener 的監聽器) 在 UI 線程上拋出異常時 AutoJs6 崩潰, 無障礙服務也隨之關閉的問題 (現在只結束出錯的腳本)
* `修復` currentPackage / currentActivity / currentComponent 在返回桌面或從最近任務返回應用後一段時間內仍返回之前的應用, 以及 Shizuku 用戶服務意外結束後拋出異常使腳本中斷的問題 (參閲 項目文檔 > [前台應用的判定](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](https://github.com/SuperMonster003/AutoJs6/issues/585)_
* `修復` 監聽器執行較慢時 (如 shell.spawn 進程持續輸出時的 output 事件監聽器), setTimeout / setInterval 定時器一直不執行的問題
* `修復` 多個腳本或引擎同時截屏時相互打斷, 截圖失敗並反覆彈出授權窗口, 其他投屏或錄屏啓動後 captureScreen 長時間等待後返回舊畫面, 以及異步截屏偶發崩潰的問題 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修復` Shizuku 已運行並已授權時 shizuku.state 的 hasService 可能一直為 false, 以及 Shizuku 尚未連接時執行 shizuku 命令誤報 "缺少 Shizuku 訪問權限" 的問題 (現在先等待連接, 仍未連接時提示 "Shizuku 未運行或尚未連接")
* `修復` 透過 adb 命令授予 "查看使用情況權限" 後, 主頁抽屜與權限申請精靈仍顯示未授予, auto.setFlags 啟用 useUsageStats 時仍報缺少該權限的問題
* `修復` http 模塊在系統代理開啟, 關閉或更換後仍沿用原來的連接方式, 以及 client.proxy 設為 null 後不跟隨系統代理的問題
* `修復` Rhino 引擎在 async 函數中讀取 Error 對象的調用棧 (如 new Error().stack) 時可能拋出異常的問題
* `修復` Node.js 項目運行期間在編輯器中保存的源文件, 運行結束後被還原為運行開始時內容的問題
* `修復` 插件中心從插件圖標開始滑動列表或切換主頁標籤頁時誤觸發長按, 主頁浮動按鈕菜單在收起過程中再次展開時選項無法點按, 剛打開主頁即切換到插件標籤頁可能導致崩潰, 以及浮動按鈕菜單中 "插件中心" 圖標偏小, 頁面重建後在其他標籤頁長按浮動按鈕仍打開插件中心的問題
* `修復` 插件列表載入完成後, 插件中心與主頁插件標籤頁的空狀態提示有時仍壓在已顯示的插件列表上的問題
* `修復` 主頁顯示歡迎提示期間界面持續重繪, 增加耗電的問題
* `修復` 插件中心新安裝或剛開啟開關的插件在 AutoJs6 隨即被結束後啟用狀態未被保存, 以及插件簽名暫時無法讀取時 (如覆蓋安裝期間) 已啟用的插件被永久關閉的問題
* `修復` 插件中心一時無法連接插件後, 腳本調用該插件持續報 "未在插件中心啓用" 或誤報 "缺少插件" 的問題 (現在先重新連接插件, 仍無法連接時列表中該插件顯示 "已暫時關閉" 及原因, 與手動關閉區分)
* `修復` 插件中心提示需要更高版本 AutoJs6 才能使用的插件更新, 更新後插件無法啟用的問題 (現在 AutoJs6 版本滿足要求之前不提示這類更新, 安裝前先說明所需版本)
* `修復` 在支援 ARM 轉譯的 x86_64 模擬器 (如 MuMu 模擬器) 上, OpenCV, ImageQuant 與 3-Block Compose 等插件按裝置而不是 AutoJs6 進程的 ABI 選擇原生庫而無法載入的問題 (普通手機不受影響)
* `修復` 插件安裝精靈在某個插件即將裝完時點 "停止安裝", 該插件實際已安裝卻在結果中記為已取消的問題
* `修復` 裝置上另有應用程式登記為 APK 安裝器 (如 MT 管理器) 時, 安裝插件或 APK 前都先彈出應用程式選擇的問題 (現在直接交給系統內建的安裝器)
* `修復` 插件更新詳情未按應用程式語言顯示, 發行歷史內容為空或遺漏版本的問題
* `修復` MCP 伺服器開關在啟動完成前關閉後再次開啟均失敗, 以及 MCP Server 插件被系統強行停止後開關被關閉的問題 (現在自動喚醒並重新連接插件, 暫時無法恢復時顯示原因與設定建議)
* `修復` 從未在插件中心切換過 MCP Server 的開關時, 從主頁抽屜開啟 MCP Server 設定進入的是插件中心的插件設定頁而不是插件本身設定頁的問題 _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修復` 系統攔截 AutoJs6 與官方插件的連接 (如 vivo / ColorOS / Flyme 等系統的關聯啟動與後台限制) 時, MCP 伺服器開關與插件中心只給出籠統或英文的提示, 以及需要點兩次 "激活" 的問題 (現在顯示 "連線被系統攔截" 及需要在系統設定中允許的項目, 並可直接開啟對應的設定頁) _[`MCP Server #3`](https://github.com/SuperMonster003/AutoJs6-Plugin-MCP-Server/issues/3)_
* `修復` 伴生無障礙插件 (如 3-Adapt A11y) 設為跟隨 AutoJs6 時, 插件被系統強行停止後其無障礙服務被關閉, 需要手動重新開啟的問題 (現在 AutoJs6 會用自身的 Root, "修改安全設置" 或 Shizuku 權限將其重新開啟)
* `修復` 3-Stove Agent 在連接完成前斷開, 瀏覽壓縮檔時提前返回, 中止打包或調用插件的操作恰在連接時被取消後, 宿主與插件的連接一直不釋放的問題
* `修復` 3-Stove Agent 插件設定的腳本目錄不符合要求時首次連接只提示超時而不說明原因, 以及調用 AI 插件的腳本與 3-Stove Agent 任務在插件連不上時要等滿整個請求超時才失敗的問題 (現在立即給出原因, ai.agent.status 也說明未能連接的原因) _[`issue #589`](https://github.com/SuperMonster003/AutoJs6/issues/589)_
* `修復` 打包應用時 APK Builder 插件進程被系統暫停後打包對話框一直停住且沒有提示, 以及在簽名步驟取消後按打包失敗處理的問題 (需要 APK Builder Template 插件 1.3.0 或更高版本)
* `修復` 代碼編輯器使用 Ace 引擎時, 引擎響應緩慢導致保存或運行的仍是修改前的文本, 以及運行期間更新 Ace Editor 插件後每次打開文件都加載兩次引擎並閃現白屏的問題
* `修復` Android 7.x 上代碼編輯器使用 JsDroidEditor 引擎時點按文本區不彈出軟鍵盤, 以及保存腳本報 fchmod EPERM 且無法另存為至外部儲存空間的問題
* `修復` 代碼編輯器中有大段未保存的修改時, 切換到後台或開啟日誌頁等其他頁面後應用程式崩潰的問題
* `修復` 代碼編輯器使用 JsDroidEditor 引擎時 "格式化代碼" 總是提示失敗, 以及格式化會拆開數字分隔符, BigInt 字面量與類私有成員導致語法錯誤的問題 (現在格式化失敗時說明原因, 代碼保持原樣)
* `修復` 日誌頁的 "複製" 在日誌較多時界面卡頓, 部分設備上甚麼也沒有複製的問題 (現在複製剪貼板能容納的最近部分並提示條數, 也可改為分享或導出為文件)
* `修復` Android 17 及以上開啟服務端模式時開關立即自行關閉, 局域網發現啟動失敗時服務端模式無法開啟, 以及切換網絡後顯示的地址不更新的問題 (缺少 "本地網絡" 權限時現在彈出說明, 無法開啟時說明原因) _[`issue #600`](https://github.com/SuperMonster003/AutoJs6/issues/600)_
* `修復` 與 VSCode 或 JetBrains 插件之間傳輸較大的數據時誤判對方失去回應而斷開, 通過 VSCode 插件運行時未填寫 packageName 等的項目無法運行, 以及運行結束後 runtime 不能被回收的問題 (解壓項目失敗的原因現在顯示在 VSCode 的輸出中) _[`issue #597`](https://github.com/SuperMonster003/AutoJs6/issues/597)_
* `修復` 多語言界面部分文案誤譯與缺少翻譯的問題
* `修復` 文檔源設為 "在線文檔" 時, 打開首頁以外的文檔頁面顯示 404 的問題
* `修復` Android 7.0 上在線文檔無法加載, 以及腳本訪問 github.io 與 autojs6.com 的 HTTPS 地址時證書校驗失敗的問題
* `修復` project.json 中用 hideLogs, hideSplash 等寫的啓動選項在打包出的應用中與設置相反, 且每保存一次項目配置值就反轉一次的問題; 已被反轉的值不會自動改回, 請核對一次, 或改用 logsVisible 等寫法 _[`issue #596`](https://github.com/SuperMonster003/AutoJs6/issues/596)_
* `修復` project.json 存在無法自動修復的格式錯誤時, 用部分鍵名, 單引號, 轉義, 未加引號的值, 註釋或多餘逗號寫的選項被忽略而按默認值處理, 以及 node, bun 或 agent 中的同名鍵被誤當作項目配置讀取的問題 (參閲 項目文檔 > [鍵名與讀取規則](https://supermonster003.github.io/AutoJs6-Documentation/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `修復` 在項目配置頁保存後, 文件管理器回到項目的上級目錄時, 該項目文件夾顯示為未知類型的文件 (問號圖標, 顯示大小, 沒有運行與編輯按鈕) 的問題
* `修復` 切換界面語言後文件管理器菜單中插件提供的動作仍顯示原來語言的名稱, 以及插件列表刷新期間點按這些動作不執行的問題
* `修復` 文件管理器中用 "複製到" 把目錄複製到它本身或其子目錄中時會不斷嵌套複製的問題 (現在會提示不能這樣複製或移動)
* `修復` 文件管理器與插件中心多選期間, 從底部彈出的提示蓋住多選工具欄而無法點按工具欄按鈕的問題
* `修復` 文件管理器返回先前的目錄, 進入或退出分屏或頁面重建後列表捲動位置偏移, 以及收起的分類重新展開的問題
* `修復` 在文件管理器, 代碼編輯器等處選擇使用 Shizuku 後, 在授權對話框中拒絕時沒有任何說明, 以及拒絕且不再詢問後再次選擇沒有任何反應的問題
* `修復` 文件管理器以 Shizuku 或 Root 讀取 Android/data 等受限目錄失敗時, 頁面只建議改用 Shizuku 或 Root 而不顯示失敗原因的問題
* `修復` 一個輸入框的光標與選取控點按主題色著色後, 之後打開的其他輸入框 (如腳本界面的輸入框) 的光標與選取控點也變為該顏色的問題 (Android 10 及以上)
* `修復` 打包應用的 project.json 未包含前台服務, 屏幕捕獲或開機啓動所需的權限時, 開啓 "前台服務" 即崩潰, 截圖授權同意後才失敗, 或開機不運行且沒有提示的問題 (現在打包時始終保留這些權限, 缺少時直接說明原因; 已打包的應用需用 APK Builder Template 插件 1.3.0 或更高版本重新打包) _[`issue #594`](https://github.com/SuperMonster003/AutoJs6/issues/594)_
* `修復` 打包應用在 Android 11 及以上看不到其他應用, app.launch / launchApp 對已安裝的應用返回 false, 以及 app.launchApp 遇到同名的多個應用時不啓動有啓動入口的那個的問題 (已打包的應用需用 APK Builder Template 插件 1.3.0 或更高版本重新打包) (參閲 項目文檔 > [app.launchApp](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=app-launchapp-appname))
* `修復` 打包應用的無障礙服務未開啓時提示選擇 AutoJs6 而不是打包應用自己, 不讀取 useFeatures 導致無法使用 continuation, 以及開啓 "啟動需要共用儲存空間存取" 時一彈出儲存授權就閃退的問題 (已打包的應用需用 APK Builder Template 插件 1.3.0 或更高版本重新打包) (參閲 項目文檔 > [auto.waitFor](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-waitfor))
* `優化` 運行時載入 dex / jar / aar 後首次存取 Java 套件與類, 以及首次創建 JavaAdapter 等運行時生成的 Java 類對象的耗時明顯降低
* `優化` 屏幕捕獲會話在 AutoJs6 進程內共享: 腳本, 子腳本, Node.js 及 Bun 腳本, 網頁與 MCP Server 等的截屏共用一次授權, 不再相互打斷, images.getScreenCaptureOptions 可得知是否共用及參與者數 (可在設置中關閉) (入口: 設置 > 腳本運行 > 屏幕捕獲會話共享)
* `優化` 多個腳本共用屏幕捕獲會話時同一時刻只允許一個屏幕錄製, 其他腳本開始錄製時報錯並註明正在錄製的一方, 錄製期間其他腳本的 captureScreen 返回錄製中的畫面
* `優化` images.captureScreen 更快: 畫面靜止時幾乎立即返回最新一幀, 多個腳本同時截屏時不再排隊, 取不到新畫面時 (如屏幕關閉) 更快返回上一張截圖; Node.js 及 Bun 腳本的截圖同樣適用
* `優化` images.captureScreen 自動申請屏幕捕獲被拒絕或超時後, 同一次運行中不再反覆彈出授權窗口, 而是拋出寫明原因的異常 (顯式調用 images.requestScreenCapture 可重新申請) _[`issue #601`](https://github.com/SuperMonster003/AutoJs6/issues/601)_
* `優化` 項目主腳本不在項目根目錄時, 主腳本中以相對路徑 require 的模塊先在項目根目錄下查找, 找不到時再到主腳本所在目錄下查找
* `優化` app.launch / launchPackage / launchApp 啓動失敗或可能被系統攔截時在控制台輸出警告, 說明原因與處理辦法 (如缺少 "顯示在其他應用上層" 權限), 返回值不變 (參閲 項目文檔 > [啓動失敗或界面未打開](https://supermonster003.github.io/AutoJs6-Documentation/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `優化` http 模塊的 client.proxy 可寫作 "host:port", "socks5://host:port", "direct" 等字符串, 請求選項增加僅對當前請求生效的 proxy, 取值有誤時報錯列出可用寫法 (參閲 項目文檔 > [HttpRequestBuilderOptions](https://supermonster003.github.io/AutoJs6-Documentation/#/httpRequestBuilderOptionsType?id=p-proxy))
* `優化` gallery.convert 的 targetBytes 與 quality 選項可用於 PNG 輸出, 得到有損壓縮的 PNG (需要 3-Maple Image 3.5.0 或以上版本)
* `優化` 插件下載更可靠: 無法連接 raw.githubusercontent.com 時改從 jsDelivr 鏡像獲取插件列表, 下載中斷時自動重試並斷點續傳, 仍失敗時顯示失敗詳情, 可複製下載連結或改用瀏覽器, 系統下載管理器下載
* `優化` 插件中心安裝與更新改為後台下載, 進度顯示在列表項中, 可同時下載多個插件, 離開插件中心不中斷; 安裝前核對安裝包的大小, 包名, 版本與簽名, 安裝包經校驗後保留, 取消或失敗後再次安裝無需重新下載
* `優化` 插件中心列表項更緊湊: 右側固定顯示主操作 (安裝按鈕或啟用開關) 與 "更多" 兩個按鈕, 插件標題以顏色表示新安裝, 啟用失敗與已停用等狀態, 點按列表項其他位置即可查看詳情
* `優化` 插件中心中本機已安裝但未被插件索引收錄的舊版 SDK 插件 (如 Auto.js Pro 時期的插件), 描述位置顯示 "[ 舊版 SDK 插件 ]", 不再顯示 "[ 未知描述 ]"
* `優化` 插件中心的插件設定頁調整: 沒有啟動器入口的插件不能開啟 "顯示啟動器圖示", "隱藏插件" 改為 "顯示插件" 開關, 分組順序調整, 3-Adapt A11y 的 "進階保護" 僅在 Android 17 及以上顯示
* `優化` 插件使用說明頁面可分別複製內容, Markdown 或所選代碼塊, 發行歷史頁面以插件名稱為副標題, 離線時顯示插件自帶的發行歷史
* `優化` TypeScript Engine 插件拒絕編譯時 (如系統 WebView 版本過低), 控制台首行與 toast 顯示插件給出的原因, 不再一律提示 TypeScript 編譯插件不可用
* `優化` 插件安裝精靈的插件描述開關預設開啟並記住選擇, 任何預設配置下均可勾選其他插件, 手動調整後顯示 "自訂"
* `優化` 插件中心選單與插件安裝精靈增加 "從 6.7 升級至 6.8" 選項, 用於開啟項目文檔中的升級說明 (改由插件提供的功能與對應插件, 常見報錯的含義, 插件安裝失敗的處理方法等)
* `優化` 代碼生成模型與編輯器字體下載中斷時自動重試並斷點續傳, 一個下載網址失敗時改用下一個
* `優化` 對話框中沒有專門指定顏色的按鈕, 複選框, 單選按鈕, 輸入框與連結跟隨主題色 (此前固定為藍色), 並按對話框背景自動調整以確保看得清楚 (腳本以 dialogs 模塊建立的對話框不變)
* `優化` 設置頁面增加 "開發者" 分類, 顯示原先隱藏的 "開發者選項" 入口; 開發者選項重新分類, "AI 服務設置" 與 "郵件設置" 改在 3-Stone AI 與 3-Stamp Mail 插件自身的界面中設置, "GitHub Token" 移至 插件中心設置 > 在線插件來源
* `優化` "關於" 頁面的 "問題反饋" 按鈕改為 "GitHub 項目" (打開項目主頁); "關於應用與開發者" 設置的長按說明去掉 "加入羣組" 按鈕, 該說明與 "文檔源" 設置的長按說明註明 AutoJs6 已停止維護
* `優化` "關於" 頁面的 "許可信息" 列表補全 AutoJs6 實際使用的開源庫及其許可 (原有 21 項, 新增 43 項)
* `優化` 無障礙受限制設定可透過 Shizuku 或 Root 自動解除, 無障礙服務管理器只在確認受限制時突出顯示, 無法解除時給出手動處理方法
* `優化` auto(mode) (如 auto("fast")) 與 auto() 一樣確保無障礙服務已啓用, 未啓用且無法自動啓用時打開無障礙設置並停止腳本 (參閲 項目文檔 > [auto](https://supermonster003.github.io/AutoJs6-Documentation/#/automator?id=auto-mode))
* `優化` 日誌頁的日誌在應用程式重啟或被系統結束後仍可查看, 頁面重建後保留捲動位置與文字大小, 長按日誌條目可多選並複製或分享
* `優化` 日誌中 "runtime 未被回收" 警告註明記憶體診斷頁的位置, 點按即可開啟
* `優化` 客戶端模式與服務端模式識別 AutoJs6 JetBrains 插件 (用於 IntelliJ IDEA, WebStorm 等), 提示與管理器顯示 IDE 名稱與版本, 並向 IDE 報告腳本的開始與結束, 可用 IDE 的停止按鈕停止腳本
* `優化` 打包應用的項目或輸出位置在共用儲存空間中而 AutoJs6 未獲得 "所有檔案存取權" 時, 彈出說明對話框並可直接授權
* `優化` "打包應用" 頁面的簽名方案只選 "V1" 時, 打包失敗對話框說明原因 (只有 V1 簽名的應用在 Android 11 及以上無法安裝) 並提示改選含 V2 的方案
* `優化` 打包應用不再聲明 AutoJs6 自身的頁面與入口 (主頁, 設置, 編輯器, 插件中心, 桌面小工具, Tasker 插件等), app.startActivity 等只能打開打包應用自己的設置頁與日誌頁, 佈局分析不再提供 "生成代碼"
* `優化` 打包應用不再自帶 DEX 編譯器, 項目內的 jar 與 aar 在打包時預先轉換為 DEX; 運行時才得到的 jar 需在 "打包應用" 頁面勾選 "運行時 DEX 編譯" 選項
* `優化` 打包應用不再包含只供 AutoJs6 使用的界面, 伴生包, 文件管理器, 插件中心, 打包與編譯代碼及相關的程式庫, 也不再包含 Python, Lua, QuickJS, AutoJs4, Java 與 Kotlin Runtime 插件的客戶端代碼, 連同不再自帶 DEX 編譯器合計約小 17 MB; 腳本用到這些功能或程式庫時, 報錯說明它們只在 AutoJs6 中可用 (參閲 項目文檔 > [打包應用中沒有的 AutoJs6 頁面與類](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb)) (參閲 項目文檔 > [打包應用不包含的程式庫](https://supermonster003.github.io/AutoJs6-Documentation/#/scriptingJava?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%8d%e5%8c%85%e5%90%ab%e7%9a%84%e5%ba%93))
* `優化` 打包應用中 camera, gallery, terminal, yolo, installer, plugins.tools, 以及 alarms, video, audio, files.batchRename 與 ai.agent 需要插件的部分不可用: 狀態查詢返回不可用, 其餘調用拋出代碼為 PACKAGED_APP_UNAVAILABLE 的錯誤 (alarms.system, video.record 與 audio.record 照常可用) (參閲 項目文檔 > [打包應用中沒有的 AutoJs6 頁面與類](https://supermonster003.github.io/AutoJs6-Documentation/#/qa?id=%e6%89%93%e5%8c%85%e5%ba%94%e7%94%a8%e4%b8%ad%e6%b2%a1%e6%9c%89%e7%9a%84-autojs6-%e9%a1%b5%e9%9d%a2%e4%b8%8e%e7%b1%bb))
* `優化` 項目配置頁去掉不起作用的 "穩定模式" 複選框, 示例代碼中 "布局" 下 3 個項目的 project.json 改用規範鍵名 (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](https://github.com/SuperMonster003/AutoJs6/issues/598)_ _[`pr #599`](https://github.com/SuperMonster003/AutoJs6/pull/599)_
* `優化` 項目配置頁增加更多可直接編輯的項 (項目類型, 運行配置, 啓動頁標語及預設摺疊的 "打包選項"), 菜單增加 "編輯 project.json", 從編輯器返回時頁面重新讀取文件
* `優化` 項目配置頁與打包頁保存 project.json 時保留頁面沒有涉及的鍵及其原有位置, abis 中寫 arm64 時識別為 arm64-v8a
* `優化` 預設腳本工作目錄在已獲得存儲權限時自動建立, 不再顯示 "目錄不存在"; 未獲得權限時文件管理器說明所需權限並提供 "授予權限" 按鈕
* `優化` 文件管理器的 "目錄存取權限" 對話框改為帶圖示的選項列表, 每項附用途說明與狀態, 不可用的選項以灰色顯示並說明原因
* `優化` 文件管理器的路徑菜單重新編排: 按鈕分兩排並精簡文字, Android/data 等收入預設收起的 "更多", 開啟對話框或設置頁時菜單保持開啟, 在寬屏裝置上顯示在路徑欄末端
* `優化` 文件管理器頂部路徑欄長按任何一段即可複製從根目錄到該段的完整路徑
* `優化` 文件管理器的 "編輯備份" 更名為 "特權編輯備份" 並說明用途 (用 Shizuku / Root 編輯前自動儲存的副本), 未獲得授權時該項以灰色顯示並註明原因
* `優化` 文件管理器的行內按鈕調整: 點按安裝包, 圖片與音視頻文件時顯示信息, 查看與播放改用行內按鈕, 圖片行增加 "編輯", 項目文件夾行增加 "運行" 與 "編輯", 文件行不再顯示插件圖標
* `優化` 文件管理器中插件提供的動作或壓縮檔操作失敗時, 提示改用界面語言並說明原因與處理辦法, 不再顯示英文的內部錯誤信息; 壓縮檔中的文件夾無法讀取時可直接重新開啟壓縮檔
* `依賴` 本地化 CircularReveal 版本 2.0.1
* `依賴` 本地化 commonmark-java 版本 0.9.0
* `依賴` 本地化 EasyWindow (for Toaster) 版本 10.3
* `依賴` 本地化 Toaster 版本 12.6
* `依賴` 附加 SLF4J API 版本 1.7.21

# v6.8.0

###### 2026/11/03 - 部分功能插件化, 謹慎升級

* `提示` 部分內置功能改由獨立插件提供 (如 OCR, 條碼識別, OpenCV, OpenCC, 拼音, MediaInfo, 終端及離線項目文檔), 使用前需在插件中心安裝並啓用對應插件
* `提示` Rhino 引擎的 Promise 及部分語法行為改為與 ECMAScript 規範一致 (如 Promise 回調改為微任務執行, 為 const 變量重新賦值時拋出 TypeError), 依賴舊行為的腳本可能需要調整
* `提示` console 控件及控制枱浮動窗口改為顯示當前腳本日誌, 全局日誌可通過 globalconsole 控件或日誌頁面查看
* `提示` 打包應用的目標 SDK 版本由 29 調整為 37, 共享存儲及本地網絡訪問需按系統要求授權
* `提示` 打包應用使用 images 等依賴 OpenCV 的功能時, 需在打包時勾選 OpenCV 插件
* `新增` 設置嚮導, 用於首次使用時依次完成權限申請及插件安裝, 首次啓動後主頁以歡迎提示提供入口 (入口: 設置頁面 > 配置 > 設置嚮導)
* `新增` 插件安裝嚮導, 用於按分類勾選並批量安裝官方插件, 具備 Shizuku/Root/Dhizuku 授權時可通過 3-Setup Installer 插件靜默安裝 (入口: 設置嚮導/主頁插件標籤頁懸浮按鈕菜單/插件中心 "+" 菜單)
* `新增` 權限申請嚮導, 用於勾選所需權限並依次申請, 內置 "標準"/"最小"/"全部" 配置並支持自定義配置 (入口: 設置嚮導/主頁抽屜 "權限" 分組標題按鈕)
* `新增` Rhino 引擎支持 class 語法, 包括字段, 靜態塊, 私有成員及繼承 Error/Array/Map 等內建類型, 並可繼承 Java 類與接口 (參閲 項目文檔 > [類語法](https://supermonster003.github.io/AutoJs6-Documentation/#/classSyntax))
* `新增` Rhino 引擎支持 async/await, 包括 async 函數, async 箭頭函數, async 方法, async 生成器及 for await (參閲 項目文檔 > [async/await 與 continuation](https://supermonster003.github.io/AutoJs6-Documentation/#/asyncAwait))
* `新增` Node.js Runtime 及 Bun Runtime 插件, 用於運行 Node.js 及 Bun 的腳本和項目, 可調用 AutoJs6 的自動化, 圖像, 界面及文件等大部分腳本能力
* `新增` Python Runtime, Lua Runtime 及 QuickJS Runtime 插件, 用於運行 Python, Lua 及 QuickJS (JavaScript) 腳本
* `新增` Java Runtime 及 Kotlin Runtime 插件, 用於編譯並運行 Java/Kotlin 源碼 (Java 需要 Android 7+, Kotlin 需要 Android 8+)
* `新增` TypeScript Engine 插件, 用於編譯並運行 TypeScript 文件及項目, 支持類型檢查及 UI 模式 TSX 佈局, 定時任務, 快捷方式及日誌頁面也可運行 TypeScript
* `新增` ai 模塊, 用於通過 AI 提供方插件 (如 3-Stone AI) 調用本地或在線大模型, 支持流式輸出, 持久會話及結構化 JSON 結果 (參閲 示例代碼 > ai)
* `新增` ai.agent 腳本 API, 用於啓動及控制 3-Stove Agent 智能體任務 (支持計劃模式及後台任務), 腳本也可登記為供智能體調用 (需要 3-Stove Agent 插件) (參閲 示例代碼 > agent)
* `新增` MCP Server 插件, 用於通過 MCP 客户端訪問 AutoJs6 的腳本, 文件及設備操作能力 (入口: 主頁抽屜/插件中心)
* `新增` compose 模塊, 用於以 Jetpack Compose 構建界面, 懸浮窗及對話框, 代碼編輯器可在 3-Block Compose 可視化設計器中打開並編輯界面 (需要 3-Block Compose 插件) (參閲 示例代碼 > 3-Block Compose)
* `新增` speech 模塊, 用於離線語音識別, 喚醒詞檢測, 語音合成, 説話人識別及音頻分析 (需要 3-Macaw Speech 插件) (參閲 示例代碼 > 3-Macaw Speech)
* `新增` 3-Shell Terminal 插件, 用於在應用內使用終端, 腳本可通過 terminal 全局對象管理終端會話 (入口: 主頁抽屜/項目工具欄/文件管理器目錄菜單) (參閲 示例代碼 > 終端)
* `新增` installer 模塊, 用於安裝, 更新及卸載應用, 支持 Shizuku/Root/Dhizuku 靜默操作 (需要 3-Setup Installer 插件) (參閲 項目文檔 > [安裝器](https://supermonster003.github.io/AutoJs6-Documentation/#/installer))
* `新增` mail 模塊, 用於郵件收發, 查詢, 附件下載及新郵件監聽 (需要 3-Stamp Mail 插件) (參閲 項目文檔 > [郵件](https://supermonster003.github.io/AutoJs6-Documentation/#/mail))
* `新增` epub 模塊, 用於讀取電子書內容及打開閲讀器 (需要 3-Folio EPUB 插件) (參閲 項目文檔 > [電子書](https://supermonster003.github.io/AutoJs6-Documentation/#/epub))
* `新增` gallery 模塊, 用於選擇, 查看, 編輯及轉換圖片 (需要 3-Maple Image 插件) (參閲 項目文檔 > [相冊](https://supermonster003.github.io/AutoJs6-Documentation/#/gallery))
* `新增` imgui 全局對象, 用於以 Dear ImGui 構建懸浮窗及全屏界面 (需要 ImGui 插件)
* `新增` yolo 模塊, 用於通過 YOLO 插件進行目標檢測 (參閲 項目文檔 > [YOLO](https://supermonster003.github.io/AutoJs6-Documentation/#/yolo))
* `新增` files.batchRename 方法, 用於按查找與替換, 正則表達式, 計數器及日期等規則批量重命名文件, 支持預覽及撤銷 (需要 Batch Rename 插件) (參閲 項目文檔 > [文件](https://supermonster003.github.io/AutoJs6-Documentation/#/files))
* `新增` plugins.tools 模塊, 用於列出並調用插件提供的工具 (需要提供工具的插件) (參閲 項目文檔 > [插件](https://supermonster003.github.io/AutoJs6-Documentation/#/plugins))
* `新增` images.quantize/quantizeToFile 方法及 images.save 等方法的量化選項, 用於壓縮 PNG 圖像 (需要 Image Quantization 插件)
* `新增` flow 模塊及 waitAsync 全局方法, 用於以鏈式寫法編排等待與操作, 支持分支, 循環, 超時, 重試及取消 (參閲 項目文檔 > [流程](https://supermonster003.github.io/AutoJs6-Documentation/#/flow))
* `新增` smartClick/scrollUntil/typeInto/launchAndWait 等自動化方法及 waitForIdle/waitForToast 等等待方法, 用於控件點擊, 滾動查找, 文本輸入及應用切換 (支持 Flow 鏈式調用)
* `新增` select 方法支持字符串選擇器語法, 可組合屬性, 正則表達式及布爾條件
* `新增` UiObject 及控件集合增加 isStale/waitUntilGone/toJSON/first/last/clickEach 等方法, 用於節點狀態等待, 序列化及逐控件操作
* `新增` auto.findWindows/explain/dump 方法, 用於按條件獲取窗口, 診斷選擇器及導出節點樹
* `新增` shell.spawn/shizuku.spawn 方法, 用於以進程運行命令並實時讀取輸出, 支持寫入輸入, 偽終端及結束進程 (adb 選項與 shizuku.spawn 需要 Shizuku, root 選項需要 Root 權限)
* `新增` Shell 構造器支持 { cmd, root, adb, pty, env, cwd } 選項對象, 並增加 $shell.setDefaultOptions/checkAccess 等方法 (兼容 Auto.js Pro)
* `新增` settings 模塊, 用於讀取, 修改及按分類導出應用設置 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閲 項目文檔 > [設置](https://supermonster003.github.io/AutoJs6-Documentation/#/settings))
* `新增` work_manager 模塊, 用於管理定時任務及廣播任務 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閲 項目文檔 > [Work Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/workManager))
* `新增` power_manager 模塊, 用於查詢及申請忽略電池優化 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閲 項目文檔 > [Power Manager](https://supermonster003.github.io/AutoJs6-Documentation/#/powerManager))
* `新增` memory 模塊, 用於在腳本中讀取 AutoJs6 的內存診斷數據, 如內存快照, 未被回收的腳本運行時及 hprof 堆轉儲 (參閲 項目文檔 > [內存](https://supermonster003.github.io/AutoJs6-Documentation/#/memory)) _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新增` tts 模塊, 用於文本轉語音 (參閲 項目文檔 > [文本轉語音](https://supermonster003.github.io/AutoJs6-Documentation/#/tts))
* `新增` pangu 全局對象, 用於中西文混排的間距處理及檢查 (參閲 項目文檔 > [文本間距](https://supermonster003.github.io/AutoJs6-Documentation/#/pangu))
* `新增` colors 模塊增加 distance/blend/contrast/harmony 等方法及 colors.theme 對象, 用於顏色計算, 配色生成, OKLab/OKLCH 色彩空間轉換及修改應用主題色 (參閲 示例代碼 > 圖像與顏色)
* `新增` images.countPointsByColor/getMeanColor 方法, 用於統計匹配顏色的像素數量及獲取平均顏色
* `新增` device.getMarketName 方法及 device.pageSize 屬性 (getter), 用於獲取設備市場名稱及系統內存頁大小 _[`issue #513`](https://github.com/SuperMonster003/AutoJs6/issues/513)_
* `新增` console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible 方法及對應的 console.build 選項參數
* `新增` runtime.loadAar/loadJarWithR8 方法, 用於動態加載 AAR 文件及藉助 R8 Compiler 插件加載 JAR 文件 (後者為實驗性)
* `新增` UI 佈局支持工程 res 目錄中的字符串, 顏色, 樣式及圖片等資源, 並可按夜間模式, 語言及屏幕方向等選擇對應的限定符目錄 (參閲 項目文檔 > [用户界面](https://supermonster003.github.io/AutoJs6-Documentation/#/ui))
* `新增` 原生 Android XML 佈局支持更多控件屬性, ConstraintLayout/CoordinatorLayout 佈局及 Material 組件 (參閲 項目文檔 > [Android XML 屬性](https://supermonster003.github.io/AutoJs6-Documentation/#/uiAndroidAttributes))
* `新增` ui.useAndroidLayout 方法, 用於啓用 Android 原生布局控件支持
* `新增` UI 模式增加 globalconsole 控件, 用於顯示全局日誌; console 系列控件支持標題, 樣式及輸入欄設置
* `新增` UI 模式的事件監聽器支持掛起協程 (如 dialogs.confirm(...).await()), 需要腳本項目啓用 continuation 特性 (參閲 項目文檔 > [續體](https://supermonster003.github.io/AutoJs6-Documentation/#/continuation))
* `新增` sqlite 模塊的數據庫回調支持 onDowngrade 方法, 用於處理數據庫版本降級 (參閲 項目文檔 > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `新增` "管理 AutoJs6 設置" 頁面, 用於按分類導出/導入應用設置, 恢復默認設置及撤銷上次操作, 支持憑據加密保存及自動備份 (入口: 設置頁面 > 配置 > 管理 AutoJs6 設置)
* `新增` 快捷方式備份功能, 用於自動存檔桌面快捷方式, 支持導出/導入及批量恢復 (入口: 設置頁面 > 配置 > 快捷方式備份)
* `新增` 無障礙服務管理器, 支持服務啓停, 緩存清理, 自檢, 事件監視及診斷信息複製 (入口: 主頁抽屜無障礙服務條目)
* `新增` 文件管理器支持文件多選及批量複製/移動/刪除, 並增加路徑欄, 支持快速跳轉上級目錄, 前進/後退及切換存儲卡
* `新增` 文件管理器支持通過 Shizuku 或 Root 瀏覽受限目錄並編輯其中的文件 (需要對應授權, 可訪問範圍取決於系統)
* `新增` 文件管理器腳本菜單增加 "懸浮運行" 選項, 支持通過浮動工具欄運行/停止腳本, 編輯文件及查看日誌
* `新增` 文件管理器支持通過對應插件瀏覽壓縮檔案, 預覽 Markdown/HTML 文件, 查看圖片, 播放音視頻及打開電子書
* `新增` 文件管理器支持查看 APK/APKS/XAPK/AAB 等安裝包的信息及清單
* `新增` 文件管理器支持通過 Batch Rename 插件批量重命名文件與文件夾, 可預覽新名稱, 撤銷操作及查看重命名歷史 (入口: 多選工具欄/文件夾菜單/重命名對話框 "更多" 菜單)
* `新增` 文件管理器腳本菜單增加 "使用 AutoJs4 運行" 及 "使用 AutoJs4 運行並對照" 選項, 用於以 AutoJs4 引擎運行腳本並比較運行結果 (需要 AutoJs4 Runtime 插件)
* `新增` 代碼編輯器支持通過 Ace Editor 插件使用 Ace 編輯器, 提供代碼補全, 參數提示, 懸浮文檔, 診斷及快捷鍵面板, 可在設置中選擇編輯器引擎
* `新增` 代碼編輯器支持在編輯器內預覽 ui 模式腳本的佈局, 點擊預覽中的控件可跳轉到對應源碼 (入口: 工具欄 "預覽" 開關)
* `新增` 代碼編輯器支持底部日誌面板, 並支持腳本啓停及堆棧幀源碼跳轉 (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](https://github.com/SuperMonster003/AutoJs6/pull/502)_
* `新增` 代碼編輯器支持獨立設置頁面, 沉浸式全屏模式及文件編碼轉換, 並通過信息欄顯示光標位置及編碼
* `新增` 佈局分析增加搜索欄及 "複製為選擇器" 功能, 支持節點樹保存與離線分析, "生成代碼" 支持更多等待方式, 動作及 Flow 風格
* `新增` 主題色支持自建顏色庫, 可新建, 克隆, 導入/導出顏色庫並管理其中的顏色
* `新增` 智能顏色庫, 可按夜間模式, 時段, 日出日落及電量等狀態自動切換主題色, 內置 "跟隨壁紙" 等預設
* `新增` 版本歷史支持版本預覽, 差異比較, 手動快照及版本固定, 回收站支持批量恢復及內容預覽, 兩者均可設置保留策略
* `新增` 定時任務支持按月/按年/倒計時任務及重複結束條件 _[`issue #294`](https://github.com/SuperMonster003/AutoJs6/issues/294)_ _[`issue #537`](https://github.com/SuperMonster003/AutoJs6/issues/537)_
* `新增` 項目文件夾支持創建定時任務及廣播任務, 廣播任務增加 "郵件到達時" 類型 (需要 3-Stamp Mail 插件)
* `新增` 主頁抽屜增加 "屏幕取色" 工具 (需要 3-Color Picker 插件)
* `新增` 開發者選項增加 "內存診斷" 頁面, 用於查看內存佔用及已結束但未被回收的腳本, 支持導出 hprof 堆轉儲 (入口: 開發者選項 > 內存診斷)
* `新增` 開發者選項支持查看進程退出記錄 (Android 11+), 並增加 "允許 Node.js 腳本使用 Inspector" 開關, 用於斷點調試 Node.js 腳本
* `新增` 代碼生成模型管理頁, 支持本地導入, 按需下載, 多版本管理及官方模型更新 (入口: 設置頁面 > 無障礙服務 > 代碼生成模型)
* `新增` 打包應用支持 Node.js 項目及腳本, 運行時需要 Node.js Runtime 插件
* `新增` 打包應用支持在構建時編譯 TypeScript 項目, 並可加密編譯產物
* `新增` 打包應用配置支持顯示或隱藏日誌及設置啓動器快捷方式 _[`issue #550`](https://github.com/SuperMonster003/AutoJs6/issues/550)_
* `新增` VSCode 插件連接支持二維碼掃描, 配對確認及局域網發現 (需要 VSCode 插件 1.1.0+)
* `新增` VSCode 插件支持遠程文件管理及設備腳本運行 (需要 VSCode 插件 1.1.0+)
* `新增` 客户端模式及服務端模式增加連接管理器, 客户端模式支持意外斷開後自動重連
* `修復` 腳本結束後或部分頁面關閉後佔用的內存未被釋放, 反覆運行時內存佔用持續增長的問題 (如使用 threads.start, 定時器, WebSocket, webview 控件或 runtime.loadDex 的腳本) _[`issue #548`](https://github.com/SuperMonster003/AutoJs6/issues/548)_
* `修復` AutoJs6 及打包應用遇到較新版本寫入的數據 (如降級安裝後) 時啓動即崩潰, 或版本歷史及回收站等數據無法打開的問題
* `修復` Android 14+ 申請屏幕捕獲權限時可能因前台服務啓動異常導致應用崩潰的問題 _[`issue #516`](https://github.com/SuperMonster003/AutoJs6/issues/516)_
* `修復` Android 14+ 屏幕旋轉或畫面靜止後 images.captureScreen 方法拋出 SecurityException 異常的問題
* `修復` 多線程或跨文件重複調用 OCR 時可能反覆申請屏幕捕獲權限的問題 _[`issue #551`](https://github.com/SuperMonster003/AutoJs6/issues/551)_
* `修復` Paddle OCR 插件服務斷開後無法恢復或未運行時無法自動喚醒的問題 _[`issue #515`](https://github.com/SuperMonster003/AutoJs6/issues/515)_ _[`issue #525`](https://github.com/SuperMonster003/AutoJs6/issues/525)_ _[`issue #517`](https://github.com/SuperMonster003/AutoJs6/issues/517)_
* `修復` 部分系統 (如 ColorOS) 上插件未運行時無法連接, 需在插件中心手動激活的問題
* `修復` 打包應用依次使用 Paddle OCR 和 Rapid OCR 時可能崩潰, 以及同時勾選多個版本的 Paddle OCR 插件時 OCR 不可用的問題
* `修復` app.isInstalled/kill 等方法無法正常使用包名參數的問題 _[`issue #495`](https://github.com/SuperMonster003/AutoJs6/issues/495)_
* `修復` dialogs.multiChoice 方法返回的多選結果被錯誤轉換為字符串的問題 _[`issue #518`](https://github.com/SuperMonster003/AutoJs6/issues/518)_
* `修復` 循環體中的 const 聲明每輪不重新賦值的問題 (如 for/while 循環體中的 `const item = list[i]` 始終為首輪的值)
* `修復` Rhino 引擎的作用域, 參數轉換及部分內置方法 (如 Object.fromEntries, Object.defineProperty) 行為異常的問題 _[`Rhino #2518`](https://github.com/mozilla/rhino/issues/2518)_
* `修復` 正則表達式在 Android 7.x 上使用 Unicode 屬性轉義時拋出異常的問題
* `修復` runtime.loadJar 方法無法加載較高 Java 版本編譯的 class 文件, 以及 Android 7.x 上 runtime.loadDex/loadJar 可能失敗的問題
* `修復` 協程中的 await 遇到拒絕時不拋出錯誤, 恢復後再次掛起時腳本被結束, 以及 Promise 的 wait 方法在腳本線程上一直阻塞的問題
* `修復` 無 Root 權限設備調用 shell 相關方法時可能出現假死的問題
* `修復` 腳本對話框在線程結束時關閉, 或停止腳本時子線程仍在處理圖像, 可能導致應用崩潰的問題
* `修復` 子線程或定時器結束後腳本偶爾無法自動結束, 以及停止帶有 setInterval 定時器的腳本時偶爾報錯的問題
* `修復` ui.run, threads.disposable, 阻塞式對話框及手勢等方法等待其他線程結果時偶爾提前返回或一直阻塞的問題
* `修復` 控制枱浮動窗口的位置與尺寸設置受調用順序影響, 以及標題欄拖動可能失效的問題
* `修復` console.log 等方法輸出對象或數組時字符串值缺少單引號包裹, 與 Auto.js 4 的格式不一致的問題
* `修復` http 請求的不安全選項可能使後續請求跳過證書校驗, 以及正式版本的 HTTP 請求可能被網絡安全配置意外攔截的問題
* `修復` http.getAsync 等方法返回的 Promise 在 then 回調中讀取響應體時拋出 NetworkOnMainThreadException 的問題
* `修復` UI 模式 WebView 控件的文件選擇器無法正常打開的問題
* `修復` UI 模式 list/grid 控件項目模板中的表達式無法訪問當前項目對象而導致列表項顯示空白的問題
* `修復` UI 佈局中 RelativeLayout 對齊, paddingHorizontal/paddingVertical 及 scrollbars 等屬性無效或導致佈局加載失敗, 以及 UI 腳本進入分屏時可能意外退出的問題
* `修復` 選擇器的正則參數, contains 系列選擇器及結果數量限制異常, 以及全局選擇器方法拋出的異常無法被 try/catch 捕獲的問題
* `修復` UiObject#child/parent 等方法可能無限遞歸, UiObject#clickBounds 方法可能意外結束腳本事件循環, 以及啓用 findOnUiThread 時控件查找可能永久等待的問題
* `修復` 無障礙服務重啓後選擇器查詢返回空結果及事件回調失效, 以及服務的狀態與啓停和主頁抽屜開關不一致的問題
* `修復` 無障礙服務在連續執行 back 等操作時可能意外中斷的問題 _[`issue #527`](https://github.com/SuperMonster003/AutoJs6/issues/527)_
* `修復` automator 全局操作首次調用時可能出現空指針異常, 以及手勢縱座標縮放錯誤的問題
* `修復` 通知觀察器將系統通知誤報為消息浮動框並遺漏通知事件的問題
* `修復` currentPackage/currentActivity 可能返回已關閉窗口 (如系統界面或桌面) 的包名及 Activity 的問題 (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](https://github.com/SuperMonster003/AutoJs6/issues/570)_ _[`pr #571`](https://github.com/SuperMonster003/AutoJs6/pull/571)_
* `修復` images 部分方法可能提前回收圖像, 泄漏原生內存或因錯誤參數導致應用崩潰的問題
* `修復` images.findImage/matchTemplate/matchFeatures 的匹配結果, 座標精度及排序異常, 以及 images.invert/clip 等方法的處理結果錯誤
* `修復` colors.isSimilar/images.detectColor 的 hs 算法結果錯誤, 以及 colors.rgb/rgba 無法正確處理小數或百分比分量的問題
* `修復` 通過外部 URI, 後台或 Tasker 運行腳本時丟失原始路徑, 擴展名或無法運行的問題 _[`issue #545`](https://github.com/SuperMonster003/AutoJs6/issues/545)_ _[`issue #501`](https://github.com/SuperMonster003/AutoJs6/issues/501)_
* `修復` 缺少 /sdcard 鏈接的設備 (如 Fire OS) 上通過意圖以 /sdcard 路徑啓動腳本時找不到文件的問題 (by [djbclark](https://github.com/djbclark)) _[`pr #558`](https://github.com/SuperMonster003/AutoJs6/pull/558)_
* `修復` auto 文件通過文件管理器, 定時任務或外部意圖運行時被當作 JavaScript 腳本執行的問題
* `修復` 腳本項目未按 project.json 指定入口運行, 以及帶 BOM 的腳本未按實際編碼讀取的問題
* `修復` 外部 URI 導入可能因文件名處理不當寫入目標目錄之外或覆蓋同名文件的問題
* `修復` 文件管理器將讀取失敗顯示為空目錄, 返回頁面時閃動或重置滾動位置, 以及條目持續顯示灰色背景的問題
* `修復` 版本歷史及回收站恢復時可能丟失原有內容, 文件移動後版本歷史未跟隨, 以及多用户環境下無法訪問的問題
* `修復` 代碼編輯器在頁面重建後可能丟失光標, 選區或未保存內容, 以及軟鍵盤遮擋內容區域的問題
* `修復` 主頁抽屜在窄屏下控件裁切, 以及主頁關閉或多指觸摸時可能導致應用崩潰的問題
* `修復` 主頁抽屜 "前台時保持屏幕常亮" 的已存設置值無效時可能導致主頁崩潰的問題 (by [djbclark](https://github.com/djbclark)) _[`pr #557`](https://github.com/SuperMonster003/AutoJs6/pull/557)_
* `修復` 浮動按鈕菜單顯示的最近應用包名及 Activity 信息異常 _[`issue #529`](https://github.com/SuperMonster003/AutoJs6/issues/529)_
* `修復` 浮動按鈕 "運行腳本" 對話框最小化後可能無法還原的問題 (試修) _[`issue #500`](https://github.com/SuperMonster003/AutoJs6/issues/500)_
* `修復` 插件中心刷新時可能丟失已安裝插件, 顯示空白列表或安裝錯誤變體 (如 x86 設備誤選 x86_64 安裝包) 的問題
* `修復` 插件授權或暫時無法連接後無法完成啓用, 以及關閉 Offline Docs 插件後無法再次啓用的問題
* `修復` AutoJs6 更新後首次使用 Shizuku 相關功能時報告無法使用 Shizuku 服務的問題
* `修復` AutoJs6 被強制停止後, 經 Shizuku 啓動的命令 (如音量鍵監聽) 仍在後台運行並逐次累積的問題 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修復` 僅具備 Shizuku 權限時 RootAutomator 創建失敗, 以及錄製腳本結束後輸入事件監聽進程未退出的問題
* `修復` 設置頁面 "使用 '音量加' 鍵控制腳本運行" 開關開啓後需重啓應用才能生效的問題
* `修復` APK 打包取消時誤報構建失敗, 以及簽名證書校驗和 Android 9-11 簽名識別異常的問題
* `修復` 打包應用缺少運行時組件時 shell 原生庫可能缺失導致崩潰, 以及打包的 UI 腳本啓動時偶發空白頁面後退出的問題
* `修復` 後台安裝 APK 時無法繼續確認安裝的問題
* `修復` VSCode 插件保存項目時已刪除文件仍殘留在設備中的問題 _[`vscode-ext issue #29`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/29)_
* `修復` VSCode 插件接收項目歸檔時可能因日誌處理導致內存不足的問題 _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `修復` VSCode 插件的失效連接阻塞日誌發送, 導致新連接無法接收日誌的問題 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修復` 檢查更新時未按設備 ABI 優先級選擇安裝包的問題
* `修復` 屏幕座標換算 (cXy/cYx/setScaleBases) 異常, 以及自然方向為橫屏的設備上 device.width/height 寬高互換的問題
* `修復` device.keepAwake/keepScreenOn/keepScreenDim 未指定超時時喚醒鎖在腳本結束後仍未釋放的問題
* `修復` IntelliJ IDEA/Gradle 構建項目時模塊依賴, SDK 及打包模板路徑解析異常的問題
* `優化` 延遲初始化非關鍵組件以提升應用啓動速度
* `優化` 應用啓動時不再自動彈出權限申請對話框, 缺少所有文件管理權限時改為在主頁顯示可直接授權的提醒
* `優化` 應用及打包應用適配 Android 17 及 16 KB 內存頁設備
* `優化` 精簡安裝包內的依賴, 語言資源及圖像資源以縮減文件體積
* `優化` 完善界面, 異常消息及引擎錯誤消息的多語言顯示
* `優化` 檢查更新通過 GitHub REST API 獲取版本與安裝包信息
* `優化` 應用內置簡體中文及英文發行歷史, 其他語言支持在線獲取與緩存
* `優化` 插件化離線項目文檔 (Offline Docs 插件), 支持獨立安裝及更新
* `優化` 插件化打包模板 (APK Builder Template 插件), 打包時校驗模板兼容性
* `優化` 插件化 ML Kit OCR/ML Kit Barcode/Rapid OCR/OpenCV/Image Quantization 相關功能
* `優化` 插件化 OpenCC/Pinyin/Pinyin4j/MediaInfo 相關功能
* `優化` APK 安裝改由 3-Setup Installer 插件提供安裝對話框, 插件不可用時使用系統安裝器, APKS/XAPK 等分包容器需要該插件才能安裝
* `優化` 插件中心完善在線安裝與更新, 變體選擇, 排序, 插件設置及發行歷史顯示, 並提升列表加載及刷新的流暢度
* `優化` 官方插件安裝後默認啓用, 主題色, 夜間模式及語言跟隨 AutoJs6 設置
* `優化` 插件中心臨時置頂新安裝的插件並標出 "新安裝" 或 "啓用失敗"
* `優化` 主頁插件標籤頁浮動按鈕菜單優先顯示安裝嚮導及插件庫, 長按浮動按鈕可進入插件中心
* `優化` Rhino 引擎同步上游, 支持 new.target 及 Uint8Array 的 Base64/Hex 轉換等新特性, 並提升腳本啓動效率及兼容性
* `優化` Rhino 引擎的解構, 展開, 可選鏈, Proxy/Reflect, BigInt 及塊級函數聲明等行為與 ECMAScript 規範一致
* `優化` 全局 Promise 統一為 Rhino 內建實現, 增加 Promise.any/withResolvers/try 方法, 未處理的拒絕在控制枱輸出錯誤
* `優化` 移除內置的 com.stardust 兼容類副本, 以 com.stardust 前綴引用的類名改為映射到 AutoJs6 的同名實現 (參閲 項目文檔 > [AutoJs4 運行時](https://supermonster003.github.io/AutoJs6-Documentation/#/autojs4Runtime))
* `優化` 文件日誌改用內置實現, 保留已文檔化的配置選項及常用 PatternLayout 格式, 其他 Log4j API 不再提供
* `優化` ocr 模塊默認按 ML Kit/Paddle/Rapid 順序自動選擇已安裝的引擎, Paddle 引擎支持按語種 (profile) 選擇插件及 useCls 文字方向分類選項參數
* `優化` pinyin/pinyin4j/opencc 模塊支持自定義讀音詞典, 多種羅馬字方案, 批量轉換及鏈式轉換
* `優化` images.matchTemplate/matchFeatures 等方法支持更多參數, 多點找色, 模板匹配及特徵匹配提升執行效率與結果準確性
* `優化` images.captureScreen 方法在畫面靜止時及時刷新取幀, images.requestScreenCapture 方法只申請共享整個屏幕, 避免 Android 14+ 選擇單個應用後截圖與座標不對應
* `優化` runtime.loadJar 方法支持藉助 DEX Compiler 插件加載 JAR 文件 (實驗性, 默認關閉)
* `優化` KeyCode 方法提升參數兼容性並支持使用 Shizuku 權限發送鍵碼指令 _[`issue #492`](https://github.com/SuperMonster003/AutoJs6/issues/492)_
* `優化` shell 函數支持 adb 選項, 用於經 Shizuku 執行命令 (兼容 Auto.js Pro)
* `優化` 無障礙服務支持使用 Shizuku 自動啓用
* `優化` device.getAndroidId 方法支持 useSystemId 參數, 用於在 Android 8.0+ 上通過 Shizuku/Root 獲取系統值
* `優化` 恢復 console.rawInput/input 方法, 支持通過控制枱輸入欄讀取文本或求值表達式
* `優化` 控制枱浮動窗口增加統一操作菜單, 支持調整大小及配置時間, 着色, 字號與透明度
* `優化` media.playMusic 方法支持前台播放, 音頻焦點及通知欄控制
* `優化` 原生 Android XML 佈局中無法設置的屬性改為跳過並在控制枱警告, 不再導致整個佈局加載失敗
* `優化` 代碼編輯器統一主題配色及菜單佈局, 提升打開文件時的顯示速度, 運行腳本後運行按鈕切換為停止按鈕
* `優化` 文件管理器統一文件預覽及插件操作入口, 列表刷新時保留滾動位置
* `優化` 版本歷史避免重複快照, 回收站恢復到新路徑時同步遷移版本歷史
* `優化` 佈局分析層次視圖支持屬性摘要, 父級高亮及逐級選擇父控件
* `優化` 主頁抽屜的 "連接到計算機" 分組更名為 "遠程連接"
* `優化` 浮動按鈕及相關窗口跟隨應用語言與夜間模式
* `優化` 默認顏色庫的亮色與暗色窗口背景合併為 "背景色" 一項, 可選擇自動跟隨或自動反色, 升級前的選擇保持不變
* `優化` VSCode 插件連接增加心跳檢測及數據長度校驗 _[`issue #333`](https://github.com/SuperMonster003/AutoJs6/issues/333)_ _[`issue #523`](https://github.com/SuperMonster003/AutoJs6/issues/523)_
* `優化` VSCode 插件保存文件時支持按相對目錄結構保存到工作目錄 _[`vscode-ext issue #37`](https://github.com/SuperMonster003/AutoJs6-VSCode-Extension/issues/37)_
* `優化` 示例代碼增加 3-Block Compose, 語音, 自動化流程, 控制枱交互及電子書操作示例
* `優化` Gradle 構建支持動態匹配 Kotlin/KSP/AGP/R8 兼容版本, 平台兼容數據遷移至 AutoJs6-Gradle-Platform-Versions 項目
* `依賴` 模塊化 Android AXML
* `依賴` 模塊化 Android ARSC Editor
* `依賴` 模塊化 APK Signer
* `依賴` 模塊化 APK Verifier
* `依賴` 模塊化 ARSCLib 版本 1.3.8
* `依賴` 模塊化 Image Quantization 版本 2.17.0
* `依賴` 模塊化 OpenCV 版本 4.8.0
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
* `依賴` 移除 APK Parser 本地模塊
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

* `新增` 插件中心功能, 支持插件的安裝/卸載/更新等操作 (入口: 主頁抽屜按鈕/主頁標籤頁)
* `新增` 設置頁面啓動器快捷方式增加 "插件" 選項, 用於通過快捷方式跳轉到插件中心頁面
* `新增` 版本歷史功能, 支持查看/恢復可編輯文件的歷史版本 (入口: 主頁抽屜按鈕/文件管理器菜單/代碼編輯器菜單)
* `新增` 代碼編輯器增加 "多功能鍵盤" > "符號設置" 菜單項, 支持符號編輯及按配置級別創建/導入/導出符號
* `新增` 回收站功能, 支持查看/恢復已刪除的文件/文件夾 (入口: 主頁抽屜按鈕)
* `新增` Paddle OCR (PP-OCRv5) 插件, 用於光學字符識別
* `新增` cvt 模塊, 用於數據單位轉換 (參閲 項目文檔 > [單位轉換](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `新增` cvt.bytes 方法, 用於字節數據單位轉換 (參閲 項目文檔 > [單位轉換](https://supermonster003.github.io/AutoJs6-Documentation/#/cvt))
* `新增` fmt 模塊, 用於數據格式化 (參閲 項目文檔 > [格式化](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `新增` fmt.bytes 方法, 用於字節數據格式化 (參閲 項目文檔 > [格式化](https://supermonster003.github.io/AutoJs6-Documentation/#/fmt))
* `新增` zip 模塊, 用於文件壓縮與解壓縮操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閲 項目文檔 > [Zip](https://supermonster003.github.io/AutoJs6-Documentation/#/zip))
* `新增` mediainfo 模塊, 用於查看媒體文件的詳細信息 (參閲 項目文檔 > [媒體信息](https://supermonster003.github.io/AutoJs6-Documentation/#/mediainfo))
* `新增` s13n.bytes 方法, 用於標準化字節數據 (參閲 項目文檔 > [標準化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` app.isDualInstalled 方法, 用於檢測雙開應用是否已安裝 (需要 Shizuku 或 Root 權限) _[`issue #450`](https://github.com/SuperMonster003/AutoJs6/issues/450)_
* `新增` device.getSharedDeviceId 方法, 用於跨應用獲取統一共享設備 ID _[`issue #455`](https://github.com/SuperMonster003/AutoJs6/issues/455)_
* `新增` device.setPointerLocation 等 Toggleable 系列方法, 用於設置或獲取指針位置系統設置項 _[`issue #381`](https://github.com/SuperMonster003/AutoJs6/issues/381)_
* `新增` dialogs.build 方法支持 textAllCaps/(positive/negative/neutral)TextAllCaps 選項參數, 用於控制按鈕文本是否全部大寫
* `新增` images.loadAsync 方法, 用於異步獲取網絡圖像資源 _[`issue #327`](https://github.com/SuperMonster003/AutoJs6/issues/327)_
* `新增` ui.getNavigationBarHeight 方法/navigationBarHeight 屬性 (getter), 用於獲取導航欄高度 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新增` ui.getVisible(Status/Navigation)BarHeight 方法/visible(Status/Navigation)BarHeight 屬性 (getter), 用於獲取狀態欄或導航欄的可見高度 _[`issue #456`](https://github.com/SuperMonster003/AutoJs6/issues/456)_
* `新增` http.put/del(ete)/head 方法, 用於發送不同類型的 HTTP 請求
* `新增` http.getAsync/postAsync/requestAsync 等方法, 用於異步發送網絡請求 _[`issue #423`](https://github.com/SuperMonster003/AutoJs6/issues/423)_
* `新增` http 模塊請求相關方法獲取的 body 對象增加 stream/saveToFile/close 等方法 _[`issue #452`](https://github.com/SuperMonster003/AutoJs6/issues/452)_
* `新增` http 模塊請求相關方法支持緩存控制選項參數 (cacheBody/bodyCacheThresholdBytes)
* `新增` http 模塊請求相關方法支持不安全選項參數 (isInsecure/insecure), 用於忽略證書相關異常 _[`issue #417`](https://github.com/SuperMonster003/AutoJs6/issues/417)_
* `新增` http 模塊請求相關方法支持 options.client 選項, 用於配置 OkHttpClient.Builder (如 followRedirects 等) _[`issue #454`](https://github.com/SuperMonster003/AutoJs6/issues/454)_
* `新增` auto.state 屬性 (getter) 及 shizuku.state 屬性 (getter), 用於獲取無障礙服務狀態及 Shizuku 服務狀態
* `新增` UiObject#isShifted 方法, 用於檢測控件位置變化 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新增` UiObject#snapshot 方法, 用於捕獲控件當前狀態 _[`issue #469`](https://github.com/SuperMonster003/AutoJs6/issues/469)_
* `新增` 等價系列選擇器 (UiSelector#id/text/...) 及包含系列選擇器 (UiSelector#xxxContains) 支持正則表達式參數
* `新增` 選擇器的正則表達式參數支持使用標誌 (i, m, s, u)
* `新增` runtime.(set/is)JavaPrimitiveWrap 方法, 用於設置或獲取 Java 原始類型包裝策略 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新增` autojs.restart/exit 方法, 用於重啓或退出 AutoJs6, 並支持重啓後運行指定腳本 _[`issue #460`](https://github.com/SuperMonster003/AutoJs6/issues/460)_
* `新增` engines.myEngine().getStartTime() 方法, 用於獲取腳本引擎啓動時間戳 _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_
* `新增` crash 全局方法, 用於測試崩潰報告頁面
* `新增` structuredClone 全局方法, 用於深拷貝 JavaScript 對象 (參閲 [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `新增` 正則表達式支持後瞻斷言語法 _[`issue #464`](https://github.com/SuperMonster003/AutoJs6/issues/464)_
* `新增` 文件管理器增加 "移動到" 及 "複製到" 菜單項, 支持操作中止及進度狀態顯示
* `新增` 主頁抽屜增加 "指針位置" 工具
* `新增` 主頁抽屜增加 "所有文件管理權限" 開關
* `新增` 主頁抽屜增加 "後台彈出界面" 開關 (針對小米/Vivo 設備)
* `新增` 設置頁面增加 "Java 原始類型包裝" 設置選項 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `新增` 設置頁面增加 "定時任務調度引擎" 設置選項, 支持 AlarmManager/WorkManager/JobScheduler _[`issue #457`](https://github.com/SuperMonster003/AutoJs6/issues/457)_ _[`issue #434`](https://github.com/SuperMonster003/AutoJs6/issues/434)_ _[`issue #449`](https://github.com/SuperMonster003/AutoJs6/issues/449)_ _[`issue #388`](https://github.com/SuperMonster003/AutoJs6/issues/388)_ _[`issue #378`](https://github.com/SuperMonster003/AutoJs6/issues/378)_ _[`issue #163`](https://github.com/SuperMonster003/AutoJs6/issues/163)_ _[`issue #53`](https://github.com/SuperMonster003/AutoJs6/issues/53)_ _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `新增` 設置頁面增加 "應用啓動器圖標" 設置選項, 支持自適應圖標/透明背景圖標 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `新增` 設置頁面增加 "重啓策略" 設置選項, 用於配置主頁抽屜重啓按鈕是否使用快速重啓
* `新增` 設置頁面增加 "屏幕捕獲權限申請延遲" 設置選項, 用於避免權限申請窗口遮擋屏幕
* `新增` 打包應用支持開機自啓動並在配置頁面增加開關配置
* `新增` 打包應用支持應用快捷方式 (日誌頁面/設置頁面)
* `新增` 打包應用配置頁面增加撤銷/重做/保存按鈕
* `新增` 打包應用配置頁面支持配置的創建/修改/刪除/導入/導出 _[`issue #483`](https://github.com/SuperMonster003/AutoJs6/issues/483)_
* `新增` Scrapers 工具 (run-scrapers.mjs), 用於自動更新 Gradle 構建數據及 README 通用數據與模板
* `新增` Gradle Wrapper 切換工具 (gradle-wrapper-switcher), 用於切換本地 Gradle 主版本 (如 Gradle 8.x 與 Gradle 9.x)
* `修復` notice 方法參數數量及類型限制錯誤 _[`issue #462`](https://github.com/SuperMonster003/AutoJs6/issues/462)_
* `修復` ui.R 屬性 (getter) 無法正常使用的問題
* `修復` ui.post 方法回調參數中產生異常時可能靜默失敗的問題
* `修復` isJavaClass/isJavaPackage 等全局方法無效的問題
* `修復` timers.keepAlive 方法 timeout 參數功能無效的問題
* `修復` floaty.window/rawWindow 方法無法接受字符串參數的問題 _[`issue #467`](https://github.com/SuperMonster003/AutoJs6/issues/467)_
* `修復` floaty.rawWindow 因傳入錯誤的上下文導致部分控件顯示異常的問題
* `修復` util.isString 方法無效的問題
* `修復` util.class[Name]/getClass[Name] 可能返回錯誤結果的問題
* `修復` util.java.array 無法正常使用 Boolean 等類型參數的問題
* `修復` threads.disposable() 返回的對象在存取數據時可能被意外裝箱的問題 _[`issue #435`](https://github.com/SuperMonster003/AutoJs6/issues/435)_
* `修復` console.build 方法多次調用時, 日誌浮動窗口樣式選項未能正常重置的問題
* `修復` console.build 方法的 (title/content)BackgroundColor 選項導致透明度或着色選項被覆蓋的問題 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `修復` 服務端模式連接時, 旋轉屏幕及切換語言等觸發 Activity 重建的操作導致 VSCode 控制枱無法輸出日誌的問題 _[`issue #385`](https://github.com/SuperMonster003/AutoJs6/issues/385)_
* `修復` console/toast 等方法顯示 Java Double 時可能丟失末尾零的問題
* `修復` 無法使用 console/toast 等方法顯示 BigInt 數據類型的問題
* `修復` toast 方法因持有 Toast 實例強引用而可能導致內存泄漏的問題
* `修復` 部分全局對象可能丟失 JavaScript 原型屬性及方法的問題
* `修復` 使用 XML 語法將 JavaScript 表達式作為屬性值時, this 對象可能出現指向錯誤的問題
* `修復` dialogs.build 方法 linkify 選項參數功能失效的問題
* `修復` dialogs.build 方法可能破壞對象參數原有數據的問題
* `修復` canvas 元素控件 setMaxFps 方法內部幀率計算錯誤
* `修復` images.concat 方法縱向拼接時寬度值計算錯誤
* `修復` images.requestScreenCapture 方法調用時用户取消授權可能導致應用崩潰的問題
* `修復` images.captureScreen 方法獲取的截圖可能存在方向錯誤或黑邊填充的問題 _[`issue #337`](https://github.com/SuperMonster003/AutoJs6/issues/337)_
* `修復` images 部分方法使用區域參數時 1 被誤解析為百分比的問題
* `修復` images 部分相關方法出現異常時 oneShot 標記功能失效的問題 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修復` images 部分相關方法可能引發內存泄漏的問題 _[`issue #372`](https://github.com/SuperMonster003/AutoJs6/issues/372)_
* `修復` images.save 及 ImageWrapper#saveTo 方法傳入路徑不存在時無法正常寫入文件的問題
* `修復` ImageWrapper#recycle 方法回收圖像資源功能失效的問題
* `修復` ocr 部分重載方法可能無法正常使用的問題
* `修復` ocr.detect 方法獲得的結果可能與 ocr.mode 不匹配的問題 _[`issue #468`](https://github.com/SuperMonster003/AutoJs6/issues/468)_
* `修復` 部分設備無法正常初始化 ML Kit OCR 的問題 (試修) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8#issuecomment-3117061768)_
* `修復` auto.registerEvent 註冊的無障礙服務事件會被其他腳本誤清理的問題 _[`issue #466`](https://github.com/SuperMonster003/AutoJs6/issues/466)_ _[`issue #343`](https://github.com/SuperMonster003/AutoJs6/issues/343#issuecomment-3263953918)_
* `修復` Android 10 UiObject#child 方法可能出現 ArrayIndexOutOfBoundsException 異常的問題 _[`issue #416`](https://github.com/SuperMonster003/AutoJs6/issues/416)_
* `修復` 內置模塊方法調用時 Rhino 上下文可能不一致的問題
* `修復` 腳本創建大量浮動窗口後, 腳本退出時可能出現窗口殘留的問題
* `修復` 運行項目時 project.json 配置參數可能無法正常解析的問題
* `修復` 項目打包時 project.json 的 excludedDirs 配置參數將導致配置文件解析失敗的問題 _[`issue #428`](https://github.com/SuperMonster003/AutoJs6/issues/428)_
* `修復` 打包應用無法正常使用 Paddle OCR 與 Rapid OCR 功能的問題
* `修復` 打包應用配置文件 project.json 中的 key 值可能被意外修改的問題
* `修復` 打包應用配置頁面滑動 "需要的權限" 列表時可能出現複選框圖標閃爍的問題
* `修復` Android 7.x 可能無法正常使用打包功能的問題
* `修復` 腳本項目配置文件保存時原始鍵名可能會被修改的問題
* `修復` 腳本項目配置文件中構建版本號或構建時間出現較大數字時可能導致應用崩潰的問題
* `修復` 頻繁獲取或重建 ImageReader 時可能因緩衝區暫無可用幀導致應用崩潰的問題
* `修復` 輸入事件觀察器 InputEventObserver 可能導致應用啓動時明顯卡頓的問題
* `修復` Shizuku 用户服務進程未能正常結束導致進程堆積的問題 _[`issue #474`](https://github.com/SuperMonster003/AutoJs6/issues/474)_
* `修復` 發行歷史頁面部分系統因字體差別導致統計數據顯示不完整的問題
* `修復` 部分設備無法正常觸發文件管理器功能按鈕點擊事件的問題 (試修) _[`issue #465`](https://github.com/SuperMonster003/AutoJs6/issues/465)_
* `修復` 文件管理器搜索結果展示後點擊返回按鈕或切換標籤頁面時可能導致應用崩潰的問題
* `修復` 文件管理器刪除項目文件夾後 UI 未能自動刷新的問題
* `修復` 部分設備代碼編輯器空行顯示方框字符的問題 (試修)
* `修復` 代碼編輯器軟鍵盤可能遮擋文本內容的問題
* `修復` 代碼編輯器在只讀模式下依然可以編輯代碼內容的問題
* `修復` 代碼編輯器在只讀模式下點擊標題區域及部分菜單項導致應用崩潰的問題
* `修復` 代碼編輯器加載大文件可能導致應用崩潰的問題 (試修)
* `修復` 代碼編輯器自動打開新建文件時功能按鈕狀態初始化異常
* `修復` 代碼編輯器編輯文件時置於後台可能導致應用崩潰的問題
* `修復` Android 15+ 代碼編輯器點擊 fx 按鈕無法顯示模塊函數快捷面板的問題 (試修)
* `修復` ErrorDialogActivity 可能無法正常啓動或短時間自動消失的問題 _[`issue #479`](https://github.com/SuperMonster003/AutoJs6/issues/479)_ _[`issue #471`](https://github.com/SuperMonster003/AutoJs6/issues/471)_ _[`issue #414`](https://github.com/SuperMonster003/AutoJs6/issues/414)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340#issuecomment-2973485826)_
* `修復` Canvas 構造函數可接受的參數類型錯誤 _[`issue #402`](https://github.com/SuperMonster003/AutoJs6/issues/402)_
* `修復` 崩潰報告頁面複製詳細信息功能失效的問題
* `修復` Android 16+ 自定義返回邏輯失效導致返回功能異常的問題
* `修復` 任務面板列表項頻繁變動時可能導致應用崩潰的問題
* `修復` 使用 "三按鈕" 手勢導航時導航欄前景色可能與夜間模式關聯異常的問題
* `修復` APK 文件類型信息對話框可能無法獲取應用名稱及 SDK 信息的問題
* `修復` 客户端模式連接後, 短時間斷開連接並再次連接時, 出現握手超時且難以再次建立連接的問題
* `修復` 客户端模式連接時, 旋轉屏幕及切換語言等觸發 Activity 重建的操作導致 AutoJs6 總是重建連接的問題
* `修復` 連接 VSCode 插件時, 多種方式同時連接可能導致日誌打印數量成倍增加的問題
* `修復` 佈局分析頁面生成代碼時對於集合控件可能生成失敗的問題 (試修) _[`issue #328`](https://github.com/SuperMonster003/AutoJs6/issues/328)_
* `修復` 設置頁面 "使用 '音量減' 鍵控制錄製" 開關功能失效的問題 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修復` 小米設備 "顯示在其他應用上層" 開關可能跳轉到錯誤設置頁面的問題
* `修復` 錄製腳本生成的代碼文件可能出現座標數值與屏幕實際像素值不匹配的問題 _[`issue #480`](https://github.com/SuperMonster003/AutoJs6/issues/480)_
* `修復` 錄製腳本生成的代碼文件首個行為 (如點擊或滑動等) 總是被忽略的問題
* `修復` 浮動按鈕 "運行腳本" 對話框後台操作文件時可能導致應用崩潰的問題
* `修復` 主頁活動頁面生命週期結束後重新進入主頁時, 浮動按鈕狀態可能被重置的問題
* `修復` 檢查更新中止下載過程後, 網絡數據包依然持續後台獲取的問題 (試修)
* `修復` 構建工具啓用 isCleanup[Paddle/Rapid]Ocr 配置選項時無法正常完成 Rebuild Project 任務的問題
* `優化` 插件化 Paddle OCR (PP-OCRv3) 相關功能 _[`issue #334`](https://github.com/SuperMonster003/AutoJs6/issues/334)_ _[`issue #331`](https://github.com/SuperMonster003/AutoJs6/issues/331)_ _[`issue #325`](https://github.com/SuperMonster003/AutoJs6/issues/325)_
* `優化` runtime.loadJar 方法增強兼容性 (by [LYS86](https://github.com/LYS86)) _[`pr #475`](https://github.com/SuperMonster003/AutoJs6/pull/475)_
* `優化` ui.getStatusBarHeight 方法/statusBarHeight 屬性 (getter) 增強一定程度的兼容性
* `優化` console.log 等方法打印全局對象 (images, app, ocr 等) 時支持顯示詳細信息
* `優化` 控制枱相關方法打印巨型數據時根據上限適當省略部分內容以降低打印耗時
* `優化` 控制枱浮動窗口倒計時起始值由 6 秒增加到 9 秒
* `優化` 控制枱浮動窗口內部實現進行無鎖化及隊列化處理以提升其參數設置效率與成功率
* `優化` 控制枱浮動窗口背景色彩行為相關 API (透明度/着色/基色) 更符合安卓設計規範 _[`issue #458`](https://github.com/SuperMonster003/AutoJs6/issues/458)_
* `優化` dialogs.build 方法支持使用 MaterialDialog.Builder 原生選項參數
* `優化` dialogs.build 方法 animation/linkify 選項參數支持字符串寬鬆匹配
* `優化` device.rotation/orientation/width/height 屬性獲取屏幕方向及寬高數據的穩定性與一致性
* `優化` app.launchDual/startDualActivity 等方法提升執行效率並增強兼容性
* `優化` android.graphics.Paint#setColor 支持正常解析 ColorInt/ColorHex/ColorName 等顏色參數
* `優化` 內置模塊相關方法實參類型的異常消息增加類型摘要信息
* `優化` 內置模塊 (dayjs/cheerio/i18n) 改用全局懶加載以替代腳本執行模式
* `優化` 文件管理器浮動按鈕展開後點擊菜單項時優化菜單收起時機
* `優化` 文件管理器/任務面板支持顯示文件/任務數量統計信息
* `優化` 代碼編輯器保存文件失敗時自動存為草稿並支持另存為新文件
* `優化` 代碼編輯器加載大文件時提升一定程度的流暢度
* `優化` 代碼編輯器 "查找/替換" 支持狀態持久化及實時顯示搜索計數信息
* `優化` 代碼編輯器提示保存時確保保存成功後再退出編輯器以降低保存失敗率
* `優化` 代碼編輯器保存按鈕的狀態更符合用户主觀邏輯
* `優化` 代碼編輯器支持 "-", "=", "(", "[", "{", "<" 等按鍵長按功能
* `優化` 打包應用打包過程對話框增加 "中止" 按鈕
* `優化` 打包應用打包過程對話框的顯示方式並增加耗時統計
* `優化` 打包應用使用新配置安裝時將覆蓋舊應用的相關配置
* `優化` 打包應用配置頁面默認勾選必要權限 (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](https://github.com/SuperMonster003/AutoJs6/issues/397)_
* `優化` 打包應用配置頁面支持更多選項的讀取及配置 (啓動時顯示日誌/啓動時顯示啓動頁/啓動頁標語文本/...)
* `優化` 打包應用設置頁面增加前台服務開關 _[`issue #406`](https://github.com/SuperMonster003/AutoJs6/issues/406)_
* `優化` 腳本項目配置文件保存時增加鍵名衝突檢測機制防止鍵名歧義
* `優化` 崩潰報告頁面支持雙指縮放調整字體大小並添加常用功能按鈕
* `優化` 應用啓動器圖標支持自適應圖標特性 _[`issue #405`](https://github.com/SuperMonster003/AutoJs6/issues/405)_
* `優化` Rhino 引擎在泛型簽名解析失敗時回退為原始反射類型以增強低版本安卓系統的反射方法可用性
* `優化` 主頁抽屜開關類條目添加分隔線, 支持點擊標題文字區域顯示詳情對話框並按需支持快捷跳轉系統設置
* `優化` 啓動或重啓 AutoJs6 時支持點擊主頁抽屜 "客户端模式" 標題文字區域中止正在嘗試建立的連接
* `優化` 客户端模式連接時支持使用 IPv6 地址及域名地址建立連接
* `優化` 客户端模式連接時支持特殊用途 IPv4 地址 (迴環/廣播/多播/保留/...) 檢測提示
* `優化` 客户端模式連接時支持連接狀態顯示及管理 (修正地址/中止連接)
* `優化` 服務端模式連接時支持顯示已建立連接的客户端數量
* `優化` 讀取通知權限支持自動重連機制 ([requestRebind](https://developer.android.com/reference/android/service/notification/NotificationListenerService#requestRebind(android.content.ComponentName))) 以增強通知監聽相關功能的穩定性
* `優化` 浮動按鈕增強後台啓動 Activity 的安全性以避免應用崩潰
* `優化` 浮動按鈕 "更多" 對話框使用異步加載數據方式提升顯示流暢度
* `優化` 浮動按鈕 "運行腳本" 對話框增加 "主頁" 菜單項
* `優化` 浮動按鈕 "運行腳本" 對話框支持最小化及狀態恢復並盡最大努力保持窗口常駐或自動恢復
* `優化` 支持使用 Shizuku 權限錄製腳本及錄製回放 (回放流暢度受一定影響) _[`issue #320`](https://github.com/SuperMonster003/AutoJs6/issues/320)_
* `優化` 主題色設置頁面定位主題色時使用快速定位方式以提升定位效率
* `優化` 使用 [LiveData](https://developer.android.com/topic/libraries/architecture/livedata) 及 [SharedFlow](https://developer.android.com/kotlin/flow/stateflow-and-sharedflow) 替代已棄用的 [LocalBroadcastManager](https://developer.android.com/jetpack/androidx/releases/localbroadcastmanager)
* `優化` Gradle 構建腳本提升 7z 格式文件的解壓效率
* `優化` Gradle 構建腳本支持獲取詳細的 Android Studio IDE 版本 (如 "2025.1.4.7")
* `優化` Gradle 構建腳本支持自動生成 VersionCodesList 類所需數據以降低腳本啓動延遲
* `優化` 使用 [版本目錄 (Version Catalogs)](https://developer.android.com/build/migrate-to-catalogs) 集中管理 Gradle 依賴和插件版本
* `優化` 模塊化 Gradle 構建腳本, 將共享構建邏輯遷移至 build-logic 並抽象為約定插件
* `優化` 使用 Gradle 約定插件簡化本地 AAR 庫加載邏輯
* `優化` 移除 "android.enableJetifier=true" Gradle 配置選項以適配 Gradle 9
* `優化` 使用 [Toolchain](https://docs.gradle.org/current/userguide/toolchains.html) 替代 sourceCompatibility/targetCompatibility 以降低構建環境差異
* `依賴` 模塊化 Expandable Layout 版本 1.6.0
* `依賴` 模塊化 Expandable RecyclerView 版本 3.0.0-RC1
* `依賴` 模塊化 RecyclerView Flexible Divider 版本 1.4.0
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
* `新增` util.dpToPx/spToPx/pxToDp/pxToSp 方法, 用於像素單位轉換
* `修復` 屏幕旋轉至橫向時子標題可能顯示不完整的問題
* `修復` 屏幕旋轉至橫向時部分頁面內容被側邊導航欄遮擋的問題
* `修復` Android 15 部分頁面狀態欄背景着色區域不完整的問題 _[`issue #398`](https://github.com/SuperMonster003/AutoJs6/issues/398)_
* `修復` 代碼編輯器可能使用置信度不足的編碼寫入文件導致內容解碼異常的問題 (試修)
* `優化` 關於應用與開發者頁面提升佈局適配性並移除不必要的佈局分類
* `優化` README.md 項目編譯構建小節增加設置頁面的定位方式 _[`issue #404`](https://github.com/SuperMonster003/AutoJs6/issues/404)_
* `依賴` 附加 AndroidX ConstraintLayout 版本 2.2.1

# v6.6.3

###### 2025/05/27

* `新增` 發行歷史功能, 支持查看多語言發行記錄及統計數據
* `新增` timers.keepAlive 方法 (已全局化), 用於保持腳本活躍狀態
* `新增` engines.on('start/stop/error', callback) 等事件監聽方法, 用於監聽腳本引擎全局事件
* `新增` images.detectMultiColors 方法, 用於多點顏色校驗 _[`issue #374`](https://github.com/SuperMonster003/AutoJs6/issues/374)_
* `新增` images.matchFeatures/detectAndComputeFeatures 方法, 支持全分辨率找圖 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](https://github.com/SuperMonster003/AutoJs6/issues/366)_
* `新增` images.compressToBytes 方法, 用於壓縮圖像並生成字節數組
* `新增` images.downsample 方法, 用於圖像降採樣並返回新的 ImageWrapper 對象
* `新增` ui.keepScreenOn 方法, 用於 UI 頁面獲取焦點時保持設備屏幕常亮
* `新增` ui.root 屬性 (getter), 用於獲取 UI 頁面佈局的 "窗口內容根容器" 節點
* `新增` webview 元素支持基於 JsBridge 的 Web 頁面佈局 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閲 示例代碼 > 佈局 > 可交互 HTML/Vue2 + Vant (SFC)) _[`issue #281`](https://github.com/SuperMonster003/AutoJs6/issues/281)_
* `新增` 佈局分析支持控件隱藏 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](https://github.com/SuperMonster003/AutoJs6/pull/371)_ _[`issue #355`](https://github.com/SuperMonster003/AutoJs6/issues/355)_
* `修復` 主頁文檔標籤及文檔活動頁面顯示在線文檔時部分內容被系統導航欄遮擋的問題
* `修復` 部分頁面 Toolbar 點擊按鈕時可能導致標題點擊事件誤觸發的問題
* `修復` 部分設備代碼編輯器空行顯示方框字符的問題 (試修)
* `修復` 主題色設置頁面調色盤對話框可能無限疊加的問題
* `修復` Android 15 部分頁面狀態欄背景顏色可能無法動態跟隨主題色的問題
* `修復` 無障礙服務關閉時音量加鍵停止所有腳本功能失效的問題
* `修復` 定時任務頁面編輯自定義廣播內容時出現的輸入法遮擋問題
* `修復` webview 元素中的控件無法正常激活輸入法軟鍵盤的問題
* `修復` APK 文件類型信息對話框可能無法獲取應用名稱及 SDK 信息的問題
* `修復` 文件管理器示例代碼進入項目目錄時可能無法自動加載子目錄文件內容的問題
* `修復` Android 15 UI 模式頂部內容被狀態欄覆蓋的問題
* `修復` dialogs 模塊無法正常使用 customView 屬性的問題 _[`issue #364`](https://github.com/SuperMonster003/AutoJs6/issues/364)_
* `修復` dialogs.input 方法的表達式參數可能無法獲得執行結果的問題
* `修復` 使用 JavaAdapter 時導致 ClassLoader 調用棧溢出的問題 _[`issue #376`](https://github.com/SuperMonster003/AutoJs6/issues/376)_
* `修復` console.setContentTextColor 方法導致日誌字體顏色丟失默認值的問題 _[`issue #346`](https://github.com/SuperMonster003/AutoJs6/issues/346)_
* `修復` console.setContentBackgroundColor 方法無法接受顏色名稱參數的問題 _[`issue #384`](https://github.com/SuperMonster003/AutoJs6/issues/384)_
* `修復` images.compress 方法實現原理由像素降採樣修正為編碼質量變化
* `修復` images.resize 方法無法正常使用的問題
* `修復` engines.all 方法可能觸發 ConcurrentModificationException 的問題 _[`issue #394`](https://github.com/SuperMonster003/AutoJs6/issues/394)_
* `修復` README.md 中部分語言日期格式不正確的問題
* `修復` Gradle 構建腳本可能因獲取到無效庫檔案文件長度而導致構建失敗的問題 _[`issue #389`](https://github.com/SuperMonster003/AutoJs6/issues/389)_
* `優化` 佈局分析菜單添加漸變分隔線實現一定程度的功能分組
* `優化` 腳本項目配置文件 project.json 支持 permissions 選項 (by [wirsnow](https://github.com/wirsnow)) _[`pr #391`](https://github.com/SuperMonster003/AutoJs6/pull/391)_ _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `優化` 打包單文件時自動讀取並勾選已安裝應用的聲明權限 _[`issue #362`](https://github.com/SuperMonster003/AutoJs6/issues/362)_
* `優化` 主題色擴充適配範圍並支持更多控件類型
* `優化` 主頁抽屜在橫向屏幕或超寬屏幕的寬度適應性
* `優化` 關於應用與開發者頁面增加水平佈局及小屏佈局適配
* `優化` 設置頁面對話框相關設置支持 "使用默認值" 菜單選項
* `優化` 文件管理器浮動按鈕展開後點擊其他區域可自動隱藏
* `優化` 使用異步加載方式一定程度提升文件管理器列表滑動流暢性
* `優化` 代碼編輯器格式化代碼支持 `??`, `?.`, `??=` 等運算符
* `優化` 代碼編輯器支持 GB18030, UTF-16 (LE/BE) 及 Shift_JIS 等編碼的文件讀寫
* `優化` 代碼編輯器支持顯示文件詳細信息 (路徑/編碼/換行符/字節及字符總數等) _[`issue #395`](https://github.com/SuperMonster003/AutoJs6/issues/395)_
* `優化` 意圖相關操作 (編輯/查看/安裝/發送/播放等) 增加操作異常提示
* `優化` webview 元素的 url 屬性支持相對路徑
* `優化` ImageWrapper#saveTo 方法的路徑參數支持相對路徑
* `優化` images.save 方法使用 quality 參數時支持 png 格式的文件體積壓縮 _[`issue #367`](https://github.com/SuperMonster003/AutoJs6/issues/367)_
* `優化` 已忽略更新記錄及客户端模式連接地址記錄支持清空操作
* `優化` 版本更新信息支持多語言顯示 (與當前顯示語言同步)
* `優化` 腳本異常消息在控制枱的顯示內容與格式
* `優化` 示例代碼支持將文件夾重置為初始內容
* `優化` APK 文件簽名信息提升檢測效率
* `優化` APK 文件類型信息及媒體文件類型信息優化對話框顯示效率及信息展示邏輯
* `優化` Gradle 構建腳本提升版本自適應能力 _[`discussion #369`](https://github.com/SuperMonster003/AutoJs6/discussions/369)_
* `依賴` 模塊化 Material Dialogs 版本 0.9.6.0
* `依賴` 模塊化 Material Date Time Picker 版本 4.2.3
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

* `新增` ui.statusBarAppearanceLight/statusBarAppearanceLightBy/navigationBarColor 等方法, 用於設置狀態欄及導航欄樣式
* `新增` ui.statusBarHeight 屬性 (getter), 用於獲取狀態欄高度 _[`issue #357`](https://github.com/SuperMonster003/AutoJs6/issues/357)_
* `新增` images.flip 方法, 用於圖像翻轉 _[`issue #349`](https://github.com/SuperMonster003/AutoJs6/issues/349)_
* `新增` 設置頁面增加 "文件擴展名" 設置選項
* `新增` 主題色設置頁面支持分組, 定位, 搜索, 歷史記錄及調色盤增強功能
* `修復` Android 15 狀態欄背景顏色與主題色不一致的問題
* `修復` plugins.load 方法無法正常加載插件的問題 _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `修復` dx 庫在 Android 7.x 無法正常使用的問題 _[`issue #293`](https://github.com/SuperMonster003/AutoJs6/issues/293)_
* `修復` ScriptRuntime 使用 require 引用內置模塊時可能出現的同步狀態異常 (試修) _[`issue #298`](https://github.com/SuperMonster003/AutoJs6/issues/298)_
* `修復` notice 模塊缺失 getBuilder 等擴展方法的問題 _[`issue #301`](https://github.com/SuperMonster003/AutoJs6/issues/301)_
* `修復` shizuku/shell 等方法無法接受字符串參數的問題 _[`issue #310`](https://github.com/SuperMonster003/AutoJs6/issues/310)_
* `修復` colors.pixel 方法無法接受單通道圖像參數的問題 _[`issue #350`](https://github.com/SuperMonster003/AutoJs6/issues/350)_
* `修復` engines.execScript/execScriptFile 等方法執行腳本時默認工作路徑異常 _[`issue #358`](https://github.com/SuperMonster003/AutoJs6/issues/358)_ _[`issue #340`](https://github.com/SuperMonster003/AutoJs6/issues/340)_ _[`issue #339`](https://github.com/SuperMonster003/AutoJs6/issues/339)_
* `修復` floaty.window/floaty.rawWindow 無法在子線程執行的問題
* `修復` floaty.getClip 可能無法正常獲取剪貼板內容的問題 _[`issue #341`](https://github.com/SuperMonster003/AutoJs6/issues/341)_
* `修復` ui.inflate 返回值丟失 attr/on/click 等原型方法的問題
* `修復` 使用 XML 語法將 JavaScript 表達式作為屬性值時, 其作用域上下文綁定錯誤的問題 _[`issue #319`](https://github.com/SuperMonster003/AutoJs6/issues/319)_
* `修復` 部分方法調用出現異常時無法被 try/catch 塊捕獲的問題 _[`issue #345`](https://github.com/SuperMonster003/AutoJs6/issues/345)_
* `修復` 佈局分析頁面生成代碼時可能導致應用崩潰的問題 _[`issue #288`](https://github.com/SuperMonster003/AutoJs6/issues/288)_
* `修復` 打包應用無法正常使用 shizuku 模塊的問題 _[`issue #227`](https://github.com/SuperMonster003/AutoJs6/issues/227)_ _[`issue #231`](https://github.com/SuperMonster003/AutoJs6/issues/231)_ _[`issue #284`](https://github.com/SuperMonster003/AutoJs6/issues/284)_ _[`issue #287`](https://github.com/SuperMonster003/AutoJs6/issues/287)_ _[`issue #304`](https://github.com/SuperMonster003/AutoJs6/issues/304)_
* `修復` 代碼編輯器跳轉到行尾時可能跳轉到下一行起始位置的問題
* `修復` 設置頁面連續快速點擊對話框類型項目時可能導致應用崩潰的問題
* `優化` 精簡打包應用模板 APK 文件大小
* `優化` 應用 (以及打包應用) 支持更多權限 _[`issue #338`](https://github.com/SuperMonster003/AutoJs6/issues/338)_
* `優化` 打包應用配置頁面支持 Pinyin 庫選項
* `優化` 打包應用主活動頁面優化狀態欄背景及文字顏色
* `優化` 打包應用設置頁面增加訪問所有文件和發送通知等特殊權限開關 _[`issue #354`](https://github.com/SuperMonster003/AutoJs6/issues/354)_
* `優化` 控件的文字及圖標根據主題色亮度值自動切換合適的顏色
* `優化` 部分控件主題色與背景色對比度過低時的視覺體驗
* `優化` 調色盤 HEX 輸入控件增強剪貼板粘貼色值時的兼容性
* `優化` 應用內頁面導航欄設置為透明或半透明以增強視覺體驗
* `優化` UI 模式狀態欄及導航欄默認為 `md_grey_50` 色值且設置為亮色模式
* `優化` 主頁抽屜無障礙服務開關支持與腳本代碼同步
* `優化` 主頁文檔頁面搜索時支持雙向查找按鈕
* `優化` 主頁 "文件" 標籤支持通過長按切換浮動按鈕可見狀態
* `優化` 代碼編輯器標題文字支持字體大小自適應
* `優化` 日誌頁面浮動按鈕可見狀態與列表滾動操作聯動
* `優化` 腳本項目配置文件 project.json 支持更多打包選項 _[`issue #305`](https://github.com/SuperMonster003/AutoJs6/issues/305)_ _[`issue #306`](https://github.com/SuperMonster003/AutoJs6/issues/306)_
* `優化` 腳本項目配置文件 project.json 支持選項名稱寬鬆匹配及別名兼容
* `優化` APK 文件類型信息對話框增加文件大小與簽名方案信息
* `優化` APK 文件類型信息對話框增加點擊監聽器支持文本複製與應用詳情跳轉
* `優化` 嘗試恢復 com.stardust 前綴包以便提升代碼兼容性 _[`issue #290`](https://github.com/SuperMonster003/AutoJs6/issues/290)_
* `優化` floaty.window/floaty.rawWindow 同時支持主線程和子線程執行
* `優化` getClip 全局方法適時藉助 floaty.getClip 方法以提升兼容性
* `優化` files.path 及相關方法傳入空值路徑參數時的兼容性
* `優化` 同步最新的 Rhino 引擎官方上游代碼並進行必要的代碼適配
* `優化` README.md 完善項目構建與運行相關內容 _[`issue #344`](https://github.com/SuperMonster003/AutoJs6/issues/344)_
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

* `新增` pinyin 模塊, 用於漢語拼音轉換 (參閲 項目文檔 > [漢語拼音](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin))
* `新增` pinyin4j 模塊, 用於漢語拼音轉換 (參閲 項目文檔 > [漢語拼音](https://supermonster003.github.io/AutoJs6-Documentation/#/pinyin4j))
* `新增` UiObject#isSimilar 及 UiObjectCollection#isSimilar 方法, 用於判斷控件或控件集合是否相似
* `新增` currentComponent 全局方法, 用於獲取當前活動的組件名稱
* `修復` 部分環境因回退版本過低而無法正常編譯項目的問題
* `修復` 調用不存在的方法時可能出現的 "非原始類型值" 異常
* `修復` 部分設備無法正常添加腳本快捷方式的問題 (試修) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `修復` automator.click/longClick 方法參數類型限制錯誤 _[`issue #275`](https://github.com/SuperMonster003/AutoJs6/issues/275)_
* `修復` 選擇器不支持 ConsString 類型參數的問題 _[`issue #277`](https://github.com/SuperMonster003/AutoJs6/issues/277)_
* `修復` UiObjectCollection 實例缺失自身方法及屬性的問題
* `優化` 打包應用配置頁面支持簽名配置/密鑰庫管理/權限設置 (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](https://github.com/SuperMonster003/AutoJs6/pull/286)_
* `優化` 打包單文件時自動生成的包名後綴支持將簡體中文轉換為拼音 (支持多音字)
* `優化` 提升浮動窗口當前包名及當前活動名的識別準確性 (優先級: Shizuku > Root > A11Y)
* `優化` 提升 currentPackage/currentActivity 識別準確性 (優先級: Shizuku > Root > A11Y)
* `優化` 恢復日誌窗口單個條目文本內容的雙擊或長按選擇功能 _[`issue #280`](https://github.com/SuperMonster003/AutoJs6/issues/280)_
* `優化` 腳本項目識別在 project.json 損壞情況下儘可能還原關鍵信息
* `優化` UiSelector#findOnce 及 UiSelector#find 方法支持負數參數
* `優化` UI 元素及 className 相關選擇器支持更多的包名前綴省略形式 (如 RecyclerView, Snackbar 等)
* `優化` app.startActivity/startDualActivity 方法增強適配性
* `優化` 同步最新的 Rhino 引擎官方上游代碼並進行必要的代碼適配
* `依賴` 附加 Pinyin4j 版本 2.5.0
* `依賴` 附加 Jieba Analysis 版本 1.0.3-SNAPSHOT (modified)
* `依賴` 升級 Gradle 版本 8.11.1 -> 8.12

# v6.6.0

###### 2024/12/02 - 內置模塊重寫, 謹慎升級

* `提示` 內置模塊使用 Kotlin 重新編寫以提升腳本運行效率但可能需要多次迭代逐步完善
* `提示` 內置 init.js 文件默認為空但支持開發者自行擴展內置模塊或掛載外部模塊
* `新增` axios/cheerio 模塊, 用於網絡請求及 HTML 解析 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX))
* `新增` sqlite 模塊, 用於 SQLite 數據庫操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閲 項目文檔 > [SQLite](https://supermonster003.github.io/AutoJs6-Documentation/#/sqlite))
* `新增` mime 模塊, 用於處理和解析 MIME 類型字符串 (參閲 項目文檔 > [MIME](https://supermonster003.github.io/AutoJs6-Documentation/#/mime))
* `新增` nanoid 模塊, 用於生成字符串 ID (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `新增` sysprops 模塊, 用於獲取運行時環境配置數據 (參閲 項目文檔 > [系統屬性](https://supermonster003.github.io/AutoJs6-Documentation/#/sysprops))
* `新增` ocr 模塊支持 [Rapid OCR](https://github.com/RapidAI/RapidOCR) 引擎
* `新增` 佈局分析支持切換窗口 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` auto.clearCache 方法, 用於清除控件緩存 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` threads.pool 方法, 用於創建及使用線程池 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.matchTemplate 方法支持 useTransparentMask 選項參數, 用於透明找圖 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.requestScreenCaptureAsync 方法, 用於在 UI 模式下異步申請截圖權限 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.requestScreenCapture 方法支持 isAsync 選項參數, 用於異步獲取屏幕截圖 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.on('screen_capture', callback) 等事件監聽方法, 用於監聽屏幕截圖可用事件 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.stopScreenCapture 方法, 用於主動釋放截圖申請的相關資源 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` images.psnr/mse/ssim/mssim/hist/ncc 及 images.getSimilarity 方法, 用於獲取圖像相似性度量值
* `新增` images.isGrayscale 方法, 用於判斷圖像是否為灰度圖像
* `新增` images.invert 方法, 用於圖像反色
* `新增` s13n.point/time 方法, 用於標準化點對象及時長對象 (參閲 項目文檔 > [標準化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` console 模塊 gravity (重力), touchThrough (穿透點擊), backgroundTint (背景着色) 等相關方法 (參閲 項目文檔 > [控制枱](https://supermonster003.github.io/AutoJs6-Documentation/#/console))
* `新增` Mathx.randomInt/randomFloat 方法, 用於獲取指定範圍內的隨機整數或浮點數
* `新增` app.launchDual/startDualActivity 等方法, 用於處理雙開應用 (需要 Shizuku 或 Root 權限) (實驗性)
* `新增` app.kill 方法, 用於強制停止應用 (需要 Shizuku 或 Root 權限)
* `新增` floaty.getClip 方法, 用於藉助浮動窗口聚焦穫取剪貼板內容
* `修復` Fragment 子類 (如 [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48) 等) 中存在的 View Binding 內存泄漏
* `修復` [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21) 等類中存在的實例內存泄漏
* `修復` Android 14 申請截圖權限導致應用崩潰的問題 (by [chenguangming](https://github.com/chenguangming)) _[`pr #242`](https://github.com/SuperMonster003/AutoJs6/pull/242)_
* `修復` Android 14 開啓前台服務導致應用崩潰的問題
* `修復` Android 14 代碼編輯器運行按鈕點擊後無法正常亮起的問題
* `修復` 代碼編輯器調試功能的 FAILED ASSERTION 異常
* `修復` 代碼編輯器調試過程中關閉編輯器後無法再次正常調試的問題
* `修復` 代碼編輯器跳轉到行尾時可能遺漏末尾字符的問題
* `修復` 項目打包後應用可能因缺少必要庫文件無法正常運行的問題 _[`issue #202`](https://github.com/SuperMonster003/AutoJs6/issues/202)_ _[`issue #223`](https://github.com/SuperMonster003/AutoJs6/issues/223)_ _[`pr #264`](https://github.com/SuperMonster003/AutoJs6/pull/264)_
* `修復` 打包應用無法正常使用 opencc 模塊的問題
* `修復` 編輯項目時可能因指定圖標資源不存在而導致應用崩潰的問題 _[`issue #203`](https://github.com/SuperMonster003/AutoJs6/issues/203)_
* `修復` 截圖權限申請時無法正常使用參數獲取指定屏幕方向的截圖資源
* `修復` 部分設備無法正常添加腳本快捷方式的問題 (試修) _[`issue #221`](https://github.com/SuperMonster003/AutoJs6/issues/221)_
* `修復` 調用 http 模塊與發送請求相關的方法將出現累積性請求發送延遲的問題 _[`issue #192`](https://github.com/SuperMonster003/AutoJs6/issues/192)_
* `修復` Shizuku 服務在 AutoJs6 進入主活動頁面之前可能無法正常使用的問題 (試修) _[`issue #255`](https://github.com/SuperMonster003/AutoJs6/issues/255)_
* `修復` random(min, max) 方法可能出現結果越界的問題
* `修復` pickup 方法結果類型參數無法正常傳入空數組的問題
* `修復` UiObject#bounds() 得到的控件矩形可能被意外修改而破壞其不變性的問題
* `修復` 無障礙服務自動啓動可能出現的服務異常問題 (試修)
* `修復` text/button/input 元素的文本內容包含半角雙引號時無法正常解析的問題
* `修復` text/textswitcher 元素的 autoLink 屬性功能失效的問題
* `修復` 不同腳本可能錯誤地共享同一個 ScriptRuntime 對象的問題
* `修復` 全局變量 HEIGHT 及 WIDTH 丟失 getter 動態屬性的問題
* `修復` 腳本啓動時 RootShell 隨即加載可能導致啓動高延遲的問題
* `修復` 控制枱浮動窗口設置背景顏色導致矩形圓角樣式丟失的問題
* `修復` 主活動頁面啓動日誌頁面時可能出現閃屏的問題
* `修復` 主頁文檔頁面左右滑動 WebView 控件時可能觸發 ViewPager 切換的問題
* `修復` 文件管理器無法識別包含大寫字母文件擴展名的問題
* `修復` 文件管理器首次進入項目目錄時可能無法自動識別項目的問題
* `修復` 文件管理器刪除文件夾後頁面無法自動刷新的問題
* `修復` 文件管理器排序文件及文件夾時可能出現 ASCII 首字母名稱置後的問題
* `優化` 打包應用配置頁面中 "不可用 ABI" 控件的點擊提示體驗
* `優化` 打包單文件時支持自動填入合適的標準化包名並支持無效字符過濾提示
* `優化` 打包單文件時支持根據已安裝同包名應用自動設置圖標並自增版本號及版本名稱
* `優化` 打包項目配置文件支持 abis/libs 選項指定默認包含的 ABI 架構及擴展庫
* `優化` 打包項目配置文件 abis/libs 選項無效或無可用時支持相關消息提示
* `優化` 支持使用 Shizuku 控制 "指針位置" 顯示開關
* `優化` 支持使用 Shizuku 控制 "投影媒體" 及 "修改安全設置" 權限開關
* `優化` automator.gestureAsync/gesturesAsync 支持回調函數參數
* `優化` tasks 模塊使用同步方式進行數據庫操作避免可能的數據訪問不一致問題
* `優化` 腳本執行模式支持管道符號分隔模式參數 (如 `"ui|auto";` 開頭)
* `優化` 腳本執行模式支持單引號及反引號且支持省略分號 (如 `'ui';` 或 `'ui'` 開頭)
* `優化` 腳本執行模式支持 axios, cheerio, dayjs 等模式參數快捷導入內置擴展模塊 (如 `"axios";` 開頭)
* `優化` 腳本執行模式支持 x 或 jsox 模式參數快捷啓用 JavaScript 內置對象擴展模塊 (如 `"x";` 開頭)
* `優化` img 元素 src 及 path 屬性支持本地相對路徑 (如 `<img src="a.png" />`)
* `優化` 代碼編輯器導入 Java 類和包名時支持智能判斷插入位置
* `優化` images 模塊支持直接使用路徑作為圖像參數
* `優化` importPackage 支持字符串參數
* `優化` 客户端模式 IP 地址支持剪貼板導入智能識別且支持空格按鍵智能轉換
* `優化` 文件管理器新建文件時支持默認前綴選擇並自動生成合適的數字後綴
* `優化` 文件管理器運行項目時具體化異常消息提示 _[`issue #268`](https://github.com/SuperMonster003/AutoJs6/issues/268)_
* `優化` 文件管理器支持更多類型並支持顯示對應的圖標符號 (支持 800 多種文件類型)
* `優化` 文件管理器可編輯的文件類型 (jpg/doc/pdf/...) 增加編輯按鈕
* `優化` 文件管理器 APK 文件支持查看基礎信息, Manifest 信息及權限列表
* `優化` 文件管理器音視頻等媒體文件支持查看基礎信息及 MediaInfo 信息
* `優化` 正式發行版本排除 LeakCanary 以縮減安裝包體積
* `優化` 項目源代碼所有英文註釋增加簡體中文翻譯以增強註釋可讀性
* `優化` README 及 CHANGELOG 支持多語言 (由腳本自動生成)
* `優化` Gradle 構建腳本提升版本自適應能力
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

* `新增` opencc 模塊, 用於中文簡繁及地區用詞轉換 (參閲 項目文檔 > [中文轉換](https://supermonster003.github.io/AutoJs6-Documentation/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `新增` UiSelector 增加 [plus](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-plus) 及 [append](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType?id=m-append) 方法 _[`issue #115`](https://github.com/SuperMonster003/AutoJs6/issues/115)_
* `新增` 打包應用配置頁面增加 ABI 及庫的篩選支持 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](https://github.com/SuperMonster003/AutoJs6/issues/189)_
* `修復` 打包應用文件體積異常龐大的問題 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](https://github.com/SuperMonster003/AutoJs6/issues/176)_
* `修復` 打包應用無法顯示並打印部分異常消息的問題
* `修復` 打包應用配置頁面選擇應用圖標後可能顯示空圖標的問題
* `修復` 打包應用包含 ML Kit OCR 庫時可能出現的上下文未初始化異常
* `修復` ocr.recognizeText/detect 方法無效的問題
* `修復` 部分文本 (如日誌頁面) 顯示語言與應用設置語言可能不相符的問題
* `修復` 部分語言在主頁抽屜開關項可能出現文本溢出的問題
* `修復` 部分設備無障礙服務開啓後立即自動關閉且無任何提示消息的問題 _[`issue #181`](https://github.com/SuperMonster003/AutoJs6/issues/181)_
* `修復` 部分設備無障礙服務開啓後設備物理按鍵可能導致應用崩潰的問題 (試修) _[`issue #183`](https://github.com/SuperMonster003/AutoJs6/issues/183)_ _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186#issuecomment-1817307790)_
* `修復` 使用 auto(true) 重啓無障礙服務後 pickup 功能異常的問題 (試修) _[`issue #184`](https://github.com/SuperMonster003/AutoJs6/issues/184)_
* `修復` Android 7.x 無法使用無障礙服務的問題
* `修復` floaty 模塊創建浮動窗口拖動時可能導致應用崩潰的問題 (試修)
* `修復` app.startActivity 無法使用簡稱參數的問題 _[`issue #182`](https://github.com/SuperMonster003/AutoJs6/issues/182)_ _[`issue #188`](https://github.com/SuperMonster003/AutoJs6/issues/188)_
* `修復` importClass 導入的類名與全局變量衝突時代碼拋出異常的問題 _[`issue #185`](https://github.com/SuperMonster003/AutoJs6/issues/185)_
* `修復` Android 14 可能無法正常使用 runtime.loadJar/loadDex 方法的問題 (試修)
* `修復` 安卓系統快速設置面板中 "佈局範圍分析" 和 "佈局層次分析" 不可用的問題 _[`issue #193`](https://github.com/SuperMonster003/AutoJs6/issues/193)_
* `修復` 自動檢查更新功能可能導致應用 [ANR](https://developer.android.com/topic/performance/vitals/anr) 的問題 (試修) _[`issue #186`](https://github.com/SuperMonster003/AutoJs6/issues/186)_
* `修復` 文件管理器示例代碼文件夾點擊 "向上" 按鈕後無法回到工作路徑頁面的問題 _[`issue #129`](https://github.com/SuperMonster003/AutoJs6/issues/129)_
* `修復` 代碼編輯器使用替換功能時替換按鈕無法顯示的問題
* `修復` 代碼編輯器長按刪除時可能導致應用崩潰的問題 (試修)
* `修復` 代碼編輯器點擊 fx 按鈕無法顯示模塊函數快捷面板的問題
* `修復` 代碼編輯器模塊函數快捷面板按鈕函數名稱可能溢出的問題
* `優化` 代碼編輯器模塊函數快捷面板適配夜間模式
* `優化` 打包應用啓動頁面適配夜間模式並調整應用圖標佈局
* `優化` 打包應用配置頁面支持使用軟鍵盤 ENTER 鍵實現光標跳轉
* `優化` 打包應用配置頁面支持點擊 ABI 標題及庫標題切換全選狀態
* `優化` 打包應用配置頁面默認 ABI 智能選擇並增加不可選擇項的引導提示
* `優化` 文件管理器文件夾右鍵菜單增加打包應用選項
* `優化` 文件管理器根據文件及文件夾的類型及特徵調整菜單項的顯示情況
* `優化` 無障礙服務啓用但功能異常時在 AutoJs6 主頁抽屜開關處將體現異常狀態
* `優化` 控制枱打印錯誤消息時附加詳細的堆棧信息
* `依賴` 附加 ARSCLib 版本 1.2.4
* `依賴` 附加 Flexbox 版本 3.0.0
* `依賴` 附加 Android OpenCC 版本 1.2.0
* `依賴` 升級 Gradle 版本 8.5-rc-1 -> 8.5

# v6.4.2

###### 2023/11/15

* `新增` dialogs.build 方法支持 inputSingleLine 選項參數
* `新增` console.setTouchable 方法, 用於設置控制枱浮動窗口是否可觸摸 _[`issue #122`](https://github.com/SuperMonster003/AutoJs6/issues/122)_
* `修復` ocr 模塊部分方法無法識別區域參數的問題 _[`issue #162`](https://github.com/SuperMonster003/AutoJs6/issues/162)_ _[`issue #175`](https://github.com/SuperMonster003/AutoJs6/issues/175)_
* `修復` Android 7.x 發現新版本時無法獲取版本詳情的問題
* `修復` Android 14 申請截圖權限時導致應用崩潰的問題
* `修復` 主頁抽屜快速切換 "浮動按鈕" 開關時可能導致應用崩潰的問題
* `修復` 使用菜單關閉浮動按鈕時重啓應用後浮動按鈕可能依然顯示的問題
* `修復` Android 13+ 設置頁面選擇並切換 AutoJs6 語言後無法生效的問題
* `修復` 構建工具初次構建時無法自動完成 OpenCV 資源部署的問題
* `優化` 原生化 bridges 模塊以提升腳本執行效率 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `優化` 重構無障礙服務相關代碼以增強無障礙服務的功能穩定性 (實驗性) _[`issue #167`](https://github.com/SuperMonster003/AutoJs6/issues/167)_
* `優化` UiObject 和 UiObjectCollection 的打印輸出格式
* `優化` 構建工具在構建環境 Gradle JDK 版本不滿足要求時作出升級提示
* `依賴` 升級 Gradle 版本 8.4 -> 8.5-rc-1
* `依賴` 降級 Commons IO 版本 2.14.0 -> 2.8.0
* `依賴` 降級 Jackson DataBind 版本 2.14.3 -> 2.13.3

# v6.4.1

###### 2023/11/02

* `修復` 構建工具無法自適應未知平台的問題 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `修復` 腳本退出時可能導致應用崩潰的問題 _[`issue #159`](https://github.com/SuperMonster003/AutoJs6/issues/159)_
* `修復` http 模塊獲取響應對象的 body.contentType 返回值類型錯誤 _[`issue #142`](https://github.com/SuperMonster003/AutoJs6/issues/142)_
* `修復` device.width 及 device.height 返回數據不正確的問題 _[`issue #160`](https://github.com/SuperMonster003/AutoJs6/issues/160)_
* `修復` 代碼編輯器長按刪除時可能導致應用崩潰的問題 (試修) _[`issue #156`](https://github.com/SuperMonster003/AutoJs6/issues/156)_
* `修復` 代碼編輯器反向選擇文本後進行常規操作可能導致應用崩潰的問題
* `修復` 部分設備長按 AutoJs6 應用圖標無法顯示快捷方式菜單的問題
* `修復` 部分設備打包項目時點擊確認按鈕無響應的問題
* `修復` app.sendBroadcast 及 app.startActivity 無法使用簡稱參數的問題
* `修復` floaty 模塊 JsWindow#setPosition 等方法首次調用時的功能異常
* `優化` 增加 Termux 相關權限以支持 Intent 調用 Termux 執行 ADB 命令 _[`issue #136`](https://github.com/SuperMonster003/AutoJs6/issues/136)_
* `優化` http 模塊獲取的響應對象支持重複調用 body.string/bytes 方法
* `優化` 增加 GitHub Actions 自動打包支持 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](https://github.com/SuperMonster003/AutoJs6/pull/158)_
* `優化` 構建工具自適應 Temurin 平台
* `依賴` 升級 Gradle 版本 8.4-rc-3 -> 8.4
* `依賴` 升級 Android dx 版本 1.11 -> 1.14

# v6.4.0

###### 2023/10/30

* `新增` ocr 模塊支持 Paddle Lite 引擎 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](https://github.com/SuperMonster003/AutoJs6/pull/120)_
* `新增` 打包功能支持內置插件與外部插件兩種打包方式 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_
* `新增` WebSocket 模塊, 用於 WebSocket 通信 (參閲 項目文檔 > [WebSocket](https://supermonster003.github.io/AutoJs6-Documentation/#/webSocketType))
* `新增` barcode/qrcode 模塊, 用於條碼及二維碼識別 (參閲 項目文檔 > [條碼](https://supermonster003.github.io/AutoJs6-Documentation/#/barcode) / [二維碼](https://supermonster003.github.io/AutoJs6-Documentation/#/qrcode))
* `新增` shizuku 模塊 (參閲 項目文檔 > [Shizuku](https://supermonster003.github.io/AutoJs6-Documentation/#/shizuku)) 及主頁抽屜權限開關
* `新增` device.rotation/orientation 等屬性, 用於獲取屏幕方向
* `新增` 內部 Java 類支持 class 靜態屬性訪問
* `新增` 安卓系統設置頁面支持切換應用語言 (Android 13+)
* `新增` 支持設置頁面添加或長按應用圖標激活 [應用快捷方式](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn), 可啓動文檔和設置等頁面
* `修復` 重新合併部分 PR (by [aiselp](https://github.com/aiselp)) 以解決部分腳本無法正常結束運行的問題 _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `修復` 打包應用無法使用 AutoJs6 新增 API 的問題 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](https://github.com/SuperMonster003/AutoJs6/pull/151)_ _[`issue #149`](https://github.com/SuperMonster003/AutoJs6/issues/149)_
* `修復` 打包應用在系統夜間模式下的樣式異常
* `修復` VSCode 插件保存文件到本地時文件擴展名信息丟失的問題
* `修復` 使用協程特性運行項目產生未捕獲異常致使應用崩潰的問題
* `修復` 重啓或退出應用時浮動按鈕無法記錄其位置狀態信息的問題
* `修復` 屏幕旋轉至橫向時浮動按鈕可能溢出屏幕的問題 _[`issue #90`](https://github.com/SuperMonster003/AutoJs6/issues/90)_
* `修復` 屏幕多次旋轉時無法恢復浮動按鈕的座標及屏幕側邊方向的問題
* `修復` 設備屏幕方向改變時無法獲取更新後的設備配置信息的問題 _[`issue #153`](https://github.com/SuperMonster003/AutoJs6/issues/153)_
* `修復` 屏幕旋轉至橫向時 Toolbar 標題字體過小的問題
* `修復` 屏幕旋轉至橫向時應用主頁的頁籤排版過於擁擠的問題
* `修復` 部分設備消息浮動框可能出現遺漏顯示或重複顯示的問題
* `修復` 消息浮動框在多個腳本同時運行時可能存在被遮蔽的問題 _[`issue #67`](https://github.com/SuperMonster003/AutoJs6/issues/67)_
* `修復` 使用廣播分析佈局時點擊佈局無法彈出菜單且導致應用崩潰的問題
* `修復` 第二次及以後創建的 WebSocket 實例均無法正常觸發監聽器的問題
* `修復` 撤銷 importPackage 的全局重定向方法以避免某些作用域下的包導入異常 _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `修復` 日誌頁面使用複製或導出功能時可能導致應用崩潰的問題
* `優化` 日誌頁面導出功能重命名為發送功能並重新實現符合實際意義的導出功能
* `優化` 日誌頁面發送功能支持條目數量過大時自動截取並作出提示
* `優化` ocr 模塊同時兼容 ML Kit 及 Paddle Lite 引擎 (參閲 項目文檔 > [光學字符識別](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr?id=p-mode))
* `優化` 提升無障礙服務自動啓動的成功概率
* `優化` Kotlin 註解處理由 kapt 遷移至 KSP
* `優化` 構建工具支持 IntelliJ IDEA EAP 版本
* `優化` 構建工具自適應 Java 發行版本以儘量避免 "無效的發行版本" 問題
* `優化` 構建工具優化 IDE 及相關插件的版本退級邏輯並增加版本預測能力
* `優化` 適配 VSCode 插件 1.0.7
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

* `新增` 代碼編輯器支持代碼註釋 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `新增` auto.stateListener 屬性, 用於監聽無障礙服務連接狀態 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_
* `新增` UiObject#nextSibling/lastChild/offset 等方法, 用於控件導航 (參閲 項目文檔 > [控件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `修復` VSCode 插件在腳本字符總長度超過四位十進制數時無法解析數據的問題 _[`issue #91`](https://github.com/SuperMonster003/AutoJs6/issues/91)_ _[`issue #93`](https://github.com/SuperMonster003/AutoJs6/issues/93)_ _[`issue #100`](https://github.com/SuperMonster003/AutoJs6/issues/100)_ _[`issue #109`](https://github.com/SuperMonster003/AutoJs6/issues/109)_
* `修復` VSCode 插件無法正常保存文件的問題 _[`issue #92`](https://github.com/SuperMonster003/AutoJs6/issues/92)_ _[`issue #94`](https://github.com/SuperMonster003/AutoJs6/issues/94)_
* `修復` 浮動按鈕菜單項 "管理無障礙服務" 點擊後可能未發生頁面跳轉的問題
* `修復` runtime.requestPermissions 方法丟失的問題 _[`issue #104`](https://github.com/SuperMonster003/AutoJs6/issues/104)_
* `修復` events.emitter 不支持 MainThreadProxy 參數的問題 _[`issue #103`](https://github.com/SuperMonster003/AutoJs6/issues/103)_
* `修復` 在 _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_ 中存在的代碼編輯器無法格式化代碼的問題
* `修復` 使用 JavaAdapter 時導致 ClassLoader 調用棧溢出的問題 _[`issue #99`](https://github.com/SuperMonster003/AutoJs6/issues/99)_ _[`issue #110`](https://github.com/SuperMonster003/AutoJs6/issues/110)_
* `優化` 調整模塊作用域 (by [aiselp](https://github.com/aiselp)) _[`pr #75`](https://github.com/SuperMonster003/AutoJs6/pull/75)_ _[`pr #78`](https://github.com/SuperMonster003/AutoJs6/pull/78)_
* `優化` 移除發行版本應用啓動時的簽名校驗 (by [LZX284](https://github.com/LZX284)) _[`pr #81`](https://github.com/SuperMonster003/AutoJs6/pull/81)_
* `優化` 在 _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_ 基礎上的編輯器代碼註釋功能的行為, 樣式及光標位置處理
* `優化` 在 _[`pr #98`](https://github.com/SuperMonster003/AutoJs6/pull/98)_ 基礎上添加代碼註釋菜單項
* `優化` 適配 VSCode 插件 1.0.6
* `優化` UiObject#parent 方法增加級數參數支持 (參閲 項目文檔 > [控件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `依賴` 升級 Gradle 版本 8.2 -> 8.3-rc-1

# v6.3.2

###### 2023/07/06

* `新增` crypto 模塊, 用於數據加解密 (參閲 項目文檔 > [密文](https://supermonster003.github.io/AutoJs6-Documentation/#/crypto)) _[`issue #70`](https://github.com/SuperMonster003/AutoJs6/issues/70)_
* `新增` UI 模式增加 textswitcher/viewswitcher/viewflipper/numberpicker/video/search 等控件
* `新增` 日誌頁面增加複製及導出日誌等功能 _[`issue #76`](https://github.com/SuperMonster003/AutoJs6/issues/76)_
* `新增` 客户端模式增加 IP 地址歷史記錄功能
* `修復` 客户端模式自動連接或服務端模式自動開啓後可能無法顯示 IP 地址信息的問題
* `修復` 客户端模式及服務端模式連接後在切換語言或夜間模式時連接斷開且無法再次連接的問題
* `修復` 客户端模式輸入目標地址時無法使用自定義端口的問題
* `修復` 客户端模式輸入目標地址時某些字符將導致 AutoJs6 崩潰的問題
* `修復` VSCode 插件遠程命令可能出現解析失敗造成命令無法響應的問題 (試修)
* `修復` Android 7.x 發現新版本時無法獲取版本詳情的問題
* `修復` images.pixel 無法獲取無障礙服務截圖的像素色值的問題 _[`issue #73`](https://github.com/SuperMonster003/AutoJs6/issues/73)_
* `修復` UI 模式 Android 原生控件 (大寫字母開頭) 無法使用預置控件屬性的問題
* `修復` runtime.loadDex/loadJar 加載多個文件時僅第一個文件生效的問題 _[`issue #88`](https://github.com/SuperMonster003/AutoJs6/issues/88)_
* `修復` 部分設備安裝應用後啓動器僅顯示文檔圖標的問題 (試修) _[`issue #85`](https://github.com/SuperMonster003/AutoJs6/issues/85)_
* `優化` 適配 VSCode 插件 1.0.5
* `優化` 客户端模式連接過程中在主頁抽屜副標題顯示目標 IP 地址
* `優化` 客户端模式輸入目標地址時支持對不合法的輸入進行提示
* `優化` 客户端模式支持使用軟鍵盤回車鍵建立連接
* `優化` 服務端模式開啓後保持常開狀態 (除非手動關閉或應用進程結束) _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64#issuecomment-1596990158)_
* `優化` 實現 AutoJs6 與 VSCode 插件的雙向版本檢測並提示異常檢測結果 _[`issue #89`](https://github.com/SuperMonster003/AutoJs6/issues/89)_
* `優化` 支持 cheerio 模塊 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](https://github.com/SuperMonster003/AutoJs6/issues/65)_
* `優化` JsWebSocket 實例支持使用 rebuild 方法重建實例並建立連接 _[`issue #69`](https://github.com/SuperMonster003/AutoJs6/issues/69)_
* `優化` base64 模塊支持 number 數組及 Java 字節數組作為主要參數的編解碼
* `優化` 增加對 JavaMail for Android 的支持 _[`issue #71`](https://github.com/SuperMonster003/AutoJs6/issues/71)_
* `優化` 獲取版本更新信息時使用 Blob 數據類型以增強無代理網絡環境適應性
* `優化` 增加短信數據讀取權限 (android.permission.READ_SMS) (默認關閉)
* `優化` findMultiColors 方法內部實現 (by [LYS86](https://github.com/LYS86)) _[`pr #72`](https://github.com/SuperMonster003/AutoJs6/pull/72)_
* `優化` runtime.loadDex/loadJar/load 支持按目錄級別加載或同時加載多個文件
* `依賴` 升級 LeakCanary 版本 2.11 -> 2.12
* `依賴` 升級 Android Analytics 版本 14.2.0 -> 14.3.0
* `依賴` 升級 Gradle 版本 8.2-milestone-1 -> 8.2

# v6.3.1

###### 2023/05/26

* `新增` 發佈通知權限及主頁抽屜開關 _[`issue #55`](https://github.com/SuperMonster003/AutoJs6/issues/55)_
* `新增` UI 模式支持簡單的 Android 佈局解析 (參閲 示例代碼 > 佈局 > 簡單安卓佈局)
* `新增` UI 模式增加 console/imagebutton/ratingbar/switch/textclock/togglebutton 等控件
* `新增` UI 模式控件的顏色色值支持 [OmniColor](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omnicolor) 類型 (如 color="orange")
* `新增` UI 模式的控件完全支持 attr 方法設置控件屬性 (如 ui.text.attr('color', 'blue'))
* `新增` UI 模式控件支持布爾類型屬性值的缺省形式 (如 clickable="true" 可簡寫為 clickable 或 isClickable)
* `新增` button 控件支持 isColored 及 isBorderless 布爾類型屬性
* `新增` console.resetGlobalLogConfig 方法, 用於重置全局日誌配置
* `新增` web.newWebSocket 方法, 用於創建 WebSocket 實例 (參閲 項目文檔 > [萬維網](https://supermonster003.github.io/AutoJs6-Documentation/#/web?id=m-newwebsocket))
* `修復` 文件管理器的文件夾排序異常
* `修復` floaty 模塊構建的浮動窗口無法調節樣式及位置的問題 _[`issue #60`](https://github.com/SuperMonster003/AutoJs6/issues/60)_
* `修復` floaty 模塊構建的浮動窗口與系統狀態欄重疊的問題
* `修復` http.postMultipart 方法功能異常 _[`issue #56`](https://github.com/SuperMonster003/AutoJs6/issues/56)_
* `修復` Android 7.x 無法運行任何腳本的問題 _[`issue #61`](https://github.com/SuperMonster003/AutoJs6/issues/61)_
* `修復` sign.property 文件不存在時無法構建項目的問題
* `修復` 高版本系統 AutoJs6 置於後台時可能因無前台通知權限而崩潰的問題 (API >= 33)
* `修復` 調用 console.show 方法後日志窗口點擊 FAB 按鈕無法清空日誌的問題
* `修復` 代碼編輯器調試時出現的 prototype 空指針異常
* `修復` 代碼編輯器運行腳本時在緩存文件夾運行臨時腳本而非先保存再在原始位置運行以避免可能的腳本內容丟失問題
* `修復` 調整佈局層次分析的層級色條寬度避免層級過多時控件名稱無法顯示的問題 _[`issue #46`](https://github.com/SuperMonster003/AutoJs6/issues/46)_
* `優化` 佈局分析浮動窗口增加退出按鈕以關閉窗口 _[`issue #63`](https://github.com/SuperMonster003/AutoJs6/issues/63)_
* `優化` 腳本絕對路徑使用簡稱形式以縮減文本長度並增加可讀性
* `優化` 將 Error 替換為 Exception 避免出現異常時 AutoJs6 應用崩潰
* `優化` 視圖 (View) 綁定方式由 ButterKnife 遷移至 View Binding _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `優化` 服務端模式非正常關閉時將於 AutoJs6 啓動時自動開啓 _[`issue #64`](https://github.com/SuperMonster003/AutoJs6/issues/64)_
* `優化` 客户端模式非正常關閉時將於 AutoJs6 啓動時按最近一次的歷史地址自動連接
* `依賴` 升級 LeakCanary 版本 2.10 -> 2.11
* `依賴` 升級 Android Material 版本 1.8.0 -> 1.9.0
* `依賴` 升級 AndroidX WebKit 版本 1.6.1 -> 1.7.0
* `依賴` 升級 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11
* `依賴` 升級 MLKit Text Recognition Chinese 版本 16.0.0-beta6 -> 16.0.0

# v6.3.0

###### 2023/04/29

* `新增` ocr 模塊, 用於光學字符識別 (參閲 項目文檔 > [光學字符識別](https://supermonster003.github.io/AutoJs6-Documentation/#/ocr)) _[`issue #8`](https://github.com/SuperMonster003/AutoJs6/issues/8)_
* `新增` notice 模塊, 用於發送消息通知 (參閲 項目文檔 > [消息通知](https://supermonster003.github.io/AutoJs6-Documentation/#/notice))
* `新增` s13n 模塊, 用於數據標準化 (參閲 項目文檔 > [標準化](https://supermonster003.github.io/AutoJs6-Documentation/#/s13n))
* `新增` Color 類, 用於顏色對象的創建及操作 (參閲 項目文檔 > [顏色類](https://supermonster003.github.io/AutoJs6-Documentation/#/colorType))
* `新增` colors.setPaintColor 方法, 用於設置 android.graphics.Paint 畫筆顏色 (參閲 項目文檔 > [顏色](https://supermonster003.github.io/AutoJs6-Documentation/#/color?id=m-setpaintcolor))
* `新增` 應用前台運行時保持屏幕常亮的功能及設置選項
* `新增` 獨立文檔啓動器, 用於閲讀應用文檔 (支持在設置頁面隱藏或顯示)
* `修復` colors.toString 方法功能異常
* `修復` colors.material 顏色空間的顏色常量賦值錯誤
* `修復` app.openUrl 方法自動添加協議前綴功能異常
* `修復` app.viewFile/editFile 在參數對應文件不存在時的行為異常
* `修復` pickup 方法的回調函數無法被調用的問題
* `修復` bounds/boundsInside/boundsContains 選擇器無法正常篩選狹義空矩形 (如邊界倒置矩形) _[`issue #49`](https://github.com/SuperMonster003/AutoJs6/issues/49)_
* `修復` 無障礙服務較大概率出現服務異常的問題 (試修)
* `修復` 佈局分析顯示的控件信息 bounds 屬性值負數符號被替換為逗號的問題
* `修復` 更換主題或修改語言後點擊或長按主頁文檔標籤將導致應用崩潰的問題
* `修復` 代碼編輯器雙指縮放調節字體大小時可能出現抖動的問題
* `修復` 構建腳本中部分依賴源無法下載的問題 (已全部整合) _[`issue #40`](https://github.com/SuperMonster003/AutoJs6/issues/40)_
* `修復` Tasker 無法添加 AutoJs6 操作插件 (Action Plugin) 的問題 (試修) _[`issue #41`](https://github.com/SuperMonster003/AutoJs6/issues/41)_
* `修復` 高版本 JDK 編譯項目時 ButterKnife 註解無法解析資源 ID 的問題 _[`issue #48`](https://github.com/SuperMonster003/AutoJs6/issues/48)_
* `修復` images.medianBlur 的 size 參數使用方式與文檔不符的問題
* `修復` engines 模塊顯示腳本全稱時文件名與擴展名之間句點符號丟失的問題
* `修復` 加權 RGB 距離檢測算法內部實現可能存在的計算失誤 (試修)
* `修復` console 模塊的浮動窗口相關方法無法在 show 方法之前使用的問題
* `修復` console.setSize 等方法可能無法生效的問題 _[`issue #50`](https://github.com/SuperMonster003/AutoJs6/issues/50)_
* `修復` UI 模式的日期選擇控件 minDate 及 maxDate 屬性無法正確解析日期格式的問題
* `修復` 運行腳本後快速切換到主頁 "任務" 標籤頁面將出現兩個相同運行中任務的問題
* `修復` 文件管理器從其他頁面返回時頁面狀態可能被重置的問題 _[`issue #52`](https://github.com/SuperMonster003/AutoJs6/issues/52)_
* `修復` 文件管理器排序狀態與圖標顯示狀態不符的問題
* `優化` 文件管理器增加文件及文件夾修改時間顯示
* `優化` 文件管理器排序類型支持狀態記憶
* `優化` README.md 添加項目編譯構建小節與腳本開發輔助小節 _[`issue #33`](https://github.com/SuperMonster003/AutoJs6/issues/33)_
* `優化` Gradle 構建腳本支持 JDK 版本主動降級 (fallback)
* `優化` Gradle 構建腳本支持根據平台類型及版本自動選擇合適的構建工具版本 (程度有限)
* `優化` images 模塊相關方法的區域 (region) 選項參數支持更多傳入方式 (參閲 項目文檔 > [全能類型](https://supermonster003.github.io/AutoJs6-Documentation/#/omniTypes?id=omniregion))
* `優化` app.startActivity 頁面簡寫參數增加 pref/homepage/docs/about 等形式的支持
* `優化` web 模塊的全局方法掛載到模塊本身以增強可用性 (參閲 項目文檔 > [萬維網](https://supermonster003.github.io/AutoJs6-Documentation/#/web))
* `優化` web.newInjectableWebView 方法內部默認實現部分常用的 WebView 設置選項
* `優化` colors 模塊添加多種轉換方法及工具方法並添加更多靜態常量以及可直接作為參數的顏色名稱
* `優化` console 模塊添加多種控制枱浮動窗口的樣式配置方法並支持 build 構建器統一配置窗口樣式
* `優化` 控制枱浮動窗口支持拖動標題區域移動窗口位置
* `優化` 控制枱浮動窗口支持腳本結束後自動延遲關閉
* `優化` 控制枱浮動窗口及其 Activity 活動窗口支持雙指縮放調整字體大小
* `優化` http 模塊相關方法支持超時選項參數 (timeout)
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

* `新增` 重新設計及編寫項目文檔 (部分完成)
* `新增` 西班牙語/法語/俄語/阿拉伯語/日語/韓語/英語/繁體中文等多語言適配
* `新增` 工作路徑設置選項增加路徑選擇/歷史記錄/默認值智能提示等功能
* `新增` 文件管理器支持逐級跳轉至上級目錄 (直至 "內部存儲" 目錄)
* `新增` 文件管理器支持將任意目錄快捷設置為工作路徑
* `新增` 版本更新支持忽略及已忽略記錄管理
* `新增` 代碼編輯器支持雙指縮放調節字體大小
* `新增` UiSelector#idHex 選擇器, 用於按十六進制控件 ID 篩選 (參閲 項目文檔 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#action 選擇器, 用於按控件支持的動作篩選 (參閲 項目文檔 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#xxxMatch 等 Match 系列選擇器, 用於正則表達式匹配 (參閲 項目文檔 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType))
* `新增` UiSelector#pickup 拾取選擇器, 用於組合條件獲取控件 (參閲 項目文檔 > [選擇器](https://supermonster003.github.io/AutoJs6-Documentation/#/uiSelectorType)) _[`issue #22`](https://github.com/SuperMonster003/AutoJs6/issues/22)_
* `新增` UiObject#detect 方法, 用於控件探測 (參閲 項目文檔 > [控件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType))
* `新增` UiObject#compass 方法, 用於控件導航 (參閲 項目文檔 > [控件節點](https://supermonster003.github.io/AutoJs6-Documentation/#/uiObjectType)) _[`issue #23`](https://github.com/SuperMonster003/AutoJs6/issues/23)_
* `新增` wait 全局方法, 用於條件等待 (參閲 項目文檔 > [全局對象](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-wait))
* `新增` cX/cY/cYx 全局方法, 用於座標縮放 (參閲 項目文檔 > [全局對象](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=m-cx))
* `新增` App 全局類型, 用於應用枚舉 (參閲 項目文檔 > [應用枚舉類](https://supermonster003.github.io/AutoJs6-Documentation/#/appType))
* `新增` i18n 模塊, 用於 JavaScript 多語言處理 (基於 banana-i18n) (參閲 項目文檔 > 國際化)
* `修復` 軟件語言切換後可能導致的頁面文字閃變及部分頁面按鈕功能異常
* `修復` 工作路徑為一個項目時軟件啓動後不顯示項目工具欄的問題
* `修復` 工作路徑可能跟隨軟件語言切換而自動改變的問題 _[`issue #19`](https://github.com/SuperMonster003/AutoJs6/issues/19)_
* `修復` 定時任務啓動延時顯著 (試修) _[`issue #21`](https://github.com/SuperMonster003/AutoJs6/issues/21)_
* `修復` JavaScript 模塊名被覆蓋聲明時導致存在依賴關係的內部模塊無法正常使用的問題 _[`issue #29`](https://github.com/SuperMonster003/AutoJs6/issues/29)_
* `修復` 高版本安卓系統點擊快速設置面板中相關圖標後面板可能無法自動收起的問題 (試修) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `修復` 高版本安卓系統可能出現部分頁面與通知欄區域重疊的問題
* `修復` Android 10+ 無法正常運行有關設置畫筆顏色的示例代碼的問題
* `修復` 示例代碼 "音樂管理器" 更正文件名為 "文件管理器" 並恢復正常功能
* `修復` 文件管理器下拉刷新時可能出現定位漂移的問題
* `修復` ui 模塊作用域綁定錯誤導致部分基於 UI 的腳本無法訪問組件屬性的問題
* `修復` 錄製腳本後的輸入文件名對話框可能因外部區域點擊導致已錄製內容丟失的問題
* `修復` 文檔中部分章節標題超出屏幕寬度時無法自動換行造成內容丟失的問題
* `修復` 文檔中的示例代碼區域無法正常左右滑動的問題
* `修復` 文檔頁面下拉刷新時表現異常且無法撤銷刷新操作的問題 (試修)
* `修復` 應用初始安裝後主頁抽屜夜間模式開關聯動失效的問題
* `修復` 系統夜間模式開啓時應用啓動後強制開啓夜間模式的問題
* `修復` 夜間模式開啓後已設置的主題色可能無法生效的問題
* `修復` 夜間模式下部分設置選項文字與背景色相同而無法辨識的問題
* `修復` Android 7.x 系統在夜間模式關閉時導航欄按鈕難以辨識的問題
* `修復` 關於頁面功能按鈕文本長度過大導致文本顯示不完全的問題
* `修復` 主頁抽屜設置項標題長度過大導致文本與按鈕重疊的問題
* `修復` 主頁抽屜權限開關在提示消息對話框消失後可能出現狀態未同步的問題
* `修復` Root 權限修改主頁抽屜權限開關失敗時未繼續彈出 ADB 工具對話框的問題
* `修復` Root 權限顯示指針位置在初次使用時提示無權限的問題
* `修復` 圖標選擇頁面的圖標元素排版異常
* `修復` 代碼編輯器啓動時可能因夜間模式設置導致閃屏的問題 (試修)
* `修復` 代碼編輯器設置字體大小時可用最大值受限的問題
* `修復` 部分安卓系統腳本運行結束時日誌中無法統計運行時長的問題
* `修復` 使用浮動按鈕菜單關閉按鈕後重啓應用時浮動按鈕依然顯示的問題
* `修復` 佈局層次分析時長按列表項可能導致彈出菜單溢出下方屏幕的問題
* `修復` http.post 等方法可能出現的請求未關閉異常
* `修復` colors.toString 方法在 Alpha 通道為 0 時其通道信息在結果中丟失的問題
* `優化` 重定向 Auto.js 4.x 版本的公有類以實現儘可能的向下兼容 (程度有限)
* `優化` 合併全部項目模塊避免可能的循環引用等問題 (臨時移除 inrt 模塊)
* `優化` Gradle 構建配置從 Groovy 遷移到 KTS
* `優化` Rhino 異常消息增加多語言支持
* `優化` 主頁抽屜權限開關僅在開啓時彈出提示消息
* `優化` 主頁抽屜佈局緊貼於狀態欄下方避免頂部顏色條的低兼容性
* `優化` 客户端及服務端建立連接後在主頁抽屜顯示對應設備的 IP 地址
* `優化` 檢查更新/下載更新/更新提示功能兼容 Android 7.x 系統
* `優化` 重新設計設置頁面 (遷移至 AndroidX)
* `優化` 設置頁面支持長按設置選項獲取詳細信息
* `優化` 夜間模式增加 "跟隨系統" 設置選項 (Android 9+)
* `優化` 應用啓動畫面適配夜間模式
* `優化` 主題色增加更多 Material Design Color (材料設計顏色) 選項
* `優化` 主頁搜索框的提示文本顏色適配夜間模式
* `優化` 對話框/文本/FAB/AppBar/列表項等部件適配夜間模式
* `優化` 應用圖標增加數字標識以提升多個開源版本共存用户的使用體驗
* `優化` 文件管理器/任務面板等列表項圖標適當輕量化並適配主題色
* `優化` 文檔/設置/關於/主題色/佈局分析等頁面及浮動按鈕菜單適配夜間模式
* `優化` 點擊浮動按鈕佈局分析按鈕直接進行佈局範圍分析
* `優化` 佈局分析主題自適應 (浮動窗口跟隨應用主題, 快速設置面板跟隨系統主題)
* `優化` 頁面佈局儘可能兼容 RTL (Right-To-Left) 佈局
* `優化` 關於頁面增加圖標動畫效果
* `優化` 關於頁面版權聲明文本自動更新年份信息
* `優化` 應用初始安裝後自動決定並設置合適的工作目錄
* `優化` 禁用文檔頁面雙指縮放功能避免文檔內容顯示異常
* `優化` 任務面板列表項按相對路徑簡化顯示任務的名稱及路徑
* `優化` 代碼編輯器按鈕文本適當縮寫避免文本內容溢出
* `優化` 代碼編輯器設置字體大小支持恢復默認值
* `優化` 提升浮動按鈕點擊響應速度
* `優化` 佈局控件信息列表按可能的使用頻率重新排序
* `優化` 佈局控件信息點擊複製時根據選擇器類型自動優化輸出格式
* `優化` ui.R 及 auto.R 可便捷獲取 AutoJs6 的資源 ID
* `優化` 使用浮動窗口選擇文件時按返回鍵可返回至上級目錄而非直接關閉窗口
* `優化` 客户端模式連接電腦輸入地址時支持數字有效性檢測及點分符號自動轉換
* `優化` 部分全局對象及內置模塊增加覆寫保護 (參閲 項目文檔 > 全局對象 > [覆寫保護](https://supermonster003.github.io/AutoJs6-Documentation/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `優化` importClass 和 importPackage 支持字符串參數及不定長參數
* `優化` ui.run 支持出現異常時打印棧追蹤信息
* `優化` app 模塊中與操作應用相關的方法支持 App 類型參數及應用別名參數
* `優化` app.startActivity 等支持 url 選項參數 (參閲 示例代碼 > 應用 > 意圖)
* `優化` dialogs 模塊中與異步回調相關的方法支持省略預填參數
* `優化` device 模塊獲取 IMEI 或硬件序列號失敗時返回 null 而非拋出異常
* `優化` 提升 console.show 顯示的日誌浮動窗口文字亮度以增強內容辨識度
* `優化` ImageWrapper#saveTo 支持相對路徑保存圖像文件
* `優化` 重新設計 colors 全局對象並增加 HSV/HSL 等色彩模式支持 (參閲 項目文檔 > [顏色](https://supermonster003.github.io/AutoJs6-Documentation/#/color))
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
* `依賴` 升級 Kotlin Gradle 插件版本 1.6.10 -> 1.8.0-RC2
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

* `新增` 檢查更新/下載更新/更新提示功能 (參閲 設置頁面) (暫不支持 Android 7.x 系統)
* `修復` 應用在 Android 10 系統無法讀寫外部存儲的問題 _[`issue #17`](https://github.com/SuperMonster003/AutoJs6/issues/17)_
* `修復` 代碼編輯器長按時可能導致應用崩潰的問題 _[`issue #18`](https://github.com/SuperMonster003/AutoJs6/issues/18)_
* `修復` 代碼編輯器長按菜單 "刪除行" 和 "複製行" 功能無效的問題
* `修復` 代碼編輯器選項菜單中 "粘貼" 功能缺失的問題
* `優化` 部分異常消息字符串資源化 (en/zh)
* `優化` 調整內容未保存對話框的按鈕佈局並增加顏色區分
* `依賴` 附加 GitHub API 版本 1.306
* `依賴` 替換 retrofit2-rxjava2-adapter 版本 1.0.0 為 adapter-rxjava2 版本 2.9.0

# v6.1.0

###### 2022/05/26 - 包名變更, 謹慎升級

* `提示` 修改應用包名為 org.autojs.autojs6 避免與開源 Auto.js 應用包名衝突
* `新增` 主頁抽屜增加 "投影媒體權限" 開關 (Root/ADB 方式) (開關狀態檢測為實驗性)
* `新增` 文件管理器支持顯示隱藏文件和文件夾 (參閲 設置頁面)
* `新增` 強制 Root 檢查功能 (參閲 設置頁面及示例代碼)
* `新增` autojs 模塊, 用於獲取及操作 AutoJs6 相關信息 (參閲 示例代碼 > AutoJs6)
* `新增` tasks 模塊, 用於管理定時任務 (參閲 示例代碼 > 任務)
* `新增` console.launch 方法, 用於打開日誌頁面
* `新增` util.morseCode 工具, 用於摩斯電碼處理 (參閲 示例代碼 > 工具 > 摩斯電碼)
* `新增` util.versionCodes 工具, 用於查詢安卓版本信息 (參閲 示例代碼 > 工具 > 安卓版本信息查詢)
* `新增` util.getClass 等方法, 用於獲取 Java 類及類名 (參閲 示例代碼 > 工具 > 獲取類與類名)
* `新增` timers.setIntervalExt 方法, 用於條件週期執行 (參閲 示例代碼 > 定時器 > 條件週期執行)
* `新增` colors.toInt/rgba 等方法, 用於顏色轉換 (參閲 示例代碼 > 圖像與顏色 > 基本顏色轉換)
* `新增` automator.isServiceRunning/ensureService 方法, 用於檢查及確保無障礙服務可用
* `新增` automator.lockScreen 等方法, 用於 Android 9 新增的無障礙操作 (參閲 示例代碼 > 無障礙服務 > Android 9 新增)
* `新增` automator.headsethook 等方法, 用於 Android 11 新增的無障礙操作 (參閲 示例代碼 > 無障礙服務 > Android 11 新增)
* `新增` automator.captureScreen 方法, 用於獲取無障礙服務屏幕截圖 (參閲 示例代碼 > 無障礙服務 > 獲取屏幕截圖)
* `新增` dialogs.build 方法支持 animation, linkify 等選項參數 (參閲 示例代碼 > 對話框 > 個性化對話框)
* `修復` dialogs.build 方法 inputHint, itemsSelectedIndex 等選項參數功能異常
* `修復` JsDialog#on('multi_choice') 回調參數功能異常
* `修復` UiObject#parent().indexInParent() 總是返回 -1 的問題 _[`issue #16`](https://github.com/SuperMonster003/AutoJs6/issues/16)_
* `修復` Promise.resolve() 返回的 Thenable 在臨近腳本結束時可能不被調用的問題
* `修復` 包名或類名中可能的拼寫失誤 (boardcast -> broadcast/auojs -> autojs)
* `修復` images.requestScreenCapture 方法在高版本安卓系統可能導致應用崩潰的問題 (API >= 31)
* `修復` 多個腳本實例同時調用 images.requestScreenCapture 方法時可能導致應用崩潰的問題
* `修復` 調用 new RootAutomator() 可能出現的假死問題
* `優化` RootAutomator 在無 Root 權限時將無法實例化
* `優化` 重新設計 "關於應用與開發者" 頁面
* `優化` 重構全部內置 JavaScript 模塊
* `優化` 重構全部 Gradle 構建腳本並增加公共配置腳本 (config.gradle)
* `優化` Gradle 構建工具支持版本號自動管理及構建文件自動命名
* `優化` Gradle 構建工具增加 task 支持附加 CRC32 摘要到構建文件 (appendDigestToReleasedFiles)
* `優化` shell 方法將調用異常寫入返回結果, 不再直接拋出異常 (無需 try/catch)
* `優化` 使用 Rhino 內置的 JSON 替代原 json2 模塊
* `優化` auto.waitFor 方法支持超時參數
* `優化` threads.start 方法支持箭頭函數參數
* `優化` console.trace 方法支持日誌等級參數 (參閲 示例代碼 > 控制枱 > 打印調用棧)
* `優化` 控制枱字體採用 Material Color 增強普通及夜間主題下的字體可讀性
* `優化` device.vibrate 方法支持模式振動及摩斯電碼振動 (參閲 示例代碼 > 設備 > 模式振動/摩斯電碼振動)
* `優化` 外部存儲讀寫權限適配高版本安卓系統 (API >= 30)
* `優化` 保存 ImageWrapper 所有實例弱引用並在腳本結束時自動回收 (實驗性)
* `依賴` 附加 CircleImageView 版本 3.1.0
* `依賴` 升級 Android Analytics 版本 13.1.0 -> 13.3.0
* `依賴` 升級 Gradle 構建工具版本 7.3.0-alpha06 -> 7.4.0-alpha02
* `依賴` 升級 Android Job 版本 1.4.2 -> 1.4.3
* `依賴` 升級 Android Material 版本 1.5.0 -> 1.6.0
* `依賴` 升級 CrashReport 版本 2.6.6 -> 4.0.4
* `依賴` 升級 Glide 版本 4.13.1 -> 4.13.2
* `依賴` 升級 Joda Time 版本 2.10.13 -> 2.10.14
* `依賴` 升級 Kotlin Gradle 插件版本 1.6.10 -> 1.6.21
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
* `新增` recorder 模塊, 用於計時 (參閲 示例代碼 > 計時器)
* `新增` 無障礙服務支持使用 "修改安全設置權限" 自動啓用, 並提供對應設置開關
* `修復` 點擊快速設置面板中相關圖標後面板未自動收起的問題 (試修) _[`issue #7`](https://github.com/SuperMonster003/AutoJs6/issues/7)_
* `修復` toast 使用強制顯示參數時可能導致 AutoJs6 崩潰的問題
* `修復` Socket 傳輸數據頭部信息不完整時可能導致 AutoJs6 崩潰的問題
* `優化` 啓動或重啓 AutoJs6 時根據選項設置自動開啓無障礙服務
* `優化` 開啓浮動按鈕開關時嘗試自動開啓無障礙服務
* `優化` 所有資源文件補全元素對應的英文翻譯
* `優化` 調整主頁抽屜佈局並減小條目間距
* `優化` 主頁抽屜增加前台服務狀態開關的同步
* `優化` 主頁抽屜展開時立即按需同步開關狀態
* `優化` 顯示指針位置增加狀態檢測及結果提示
* `優化` 支持 64 位操作系統 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `優化` 浮動按鈕初始化時同時應用透明度設置 (無需點擊後再應用透明度)
* `優化` 重置文件內容時增加是否為示例代碼文件的檢測並增加結果提示
* `優化` 轉移打包插件下載地址 GitHub -> JsDelivr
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

* `新增` images.bilateralFilter 方法, 用於圖像雙邊濾波
* `修復` 多次調用 toast 只生效最後一次調用的問題
* `修復` toast.dismiss 方法可能無效的問題
* `修復` 客户端模式及服務端模式開關可能無法正常工作的問題
* `修復` 客户端模式及服務端模式開關狀態不能正常刷新的問題
* `修復` Android 7.x 解析 UI 模式 text 元素異常 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](https://github.com/SuperMonster003/AutoJs6/issues/4)_ _[`issue #9`](https://github.com/SuperMonster003/AutoJs6/issues/9)_
* `優化` 忽略 sleep 方法拋出的 ScriptInterruptedException 異常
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

* `新增` 連接 VSCode 插件支持客户端 (LAN) 及服務端 (LAN/ADB) 方式 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` base64 模塊, 用於 Base64 編解碼 (Ref to [Auto.js Pro](https://g.pro.autojs.org/))
* `新增` isInteger/isNullish/isObject/isPrimitive/isReference 全局方法, 用於類型判斷
* `新增` Object.getOwnPropertyDescriptors 兼容實現 (polyfill)
* `新增` Array.prototype.flat 兼容實現 (polyfill)
* `優化` global.sleep 方法支持隨機範圍及負數參數
* `優化` global.toast 方法支持時長設置, 強制覆蓋及 dismiss 操作
* `優化` 包名對象全局化 (okhttp3/androidx/de)
* `依賴` 升級 Android Material 版本 1.5.0-beta01 -> 1.6.0-alpha01
* `依賴` 升級 Gradle 構建工具版本 7.2.0-alpha04 -> 7.2.0-alpha06
* `依賴` 升級 Kotlinx Coroutines 版本 1.5.2-native-mt -> 1.6.0-native-mt
* `依賴` 升級 Kotlin Gradle 插件版本 1.6.0 -> 1.6.10
* `依賴` 升級 Gradle 版本 7.3 -> 7.3.3

# v6.0.0

###### 2021/12/01

* `新增` 主頁抽屜底部增加重啓應用按鈕
* `新增` 主頁抽屜增加 "忽略電池優化"/"顯示在其他應用上層" 等開關
* `修復` 應用初始安裝後部分區域主題顏色渲染異常的問題
* `修復` sign.property 文件不存在時無法構建項目的問題
* `修復` 定時任務面板一次性任務的月份存取錯誤
* `修復` 應用設置頁面開關顏色不隨主題變更的問題
* `修復` 無法識別打包插件及打包插件下載地址無效的問題
* `修復` 主頁抽屜 "查看使用情況權限" 開關狀態可能不同步的問題
* `修復` TemplateMatching.fastTemplateMatching 潛在的 Mat 內存泄漏問題
* `優化` ViewUtil.getStatusBarHeight 提升兼容性
* `優化` 主頁抽屜移除用户登錄相關模塊並移除佈局佔位
* `優化` 主頁移除社區及市場標籤頁面並優化佈局對齊方式
* `優化` 修改一些設置選項的默認開關狀態
* `優化` 關於頁面增加 SinceDate 並優化 Copyright 顯示
* `優化` 升級 JSON 模塊至 2017-06-12 版本並整合 cycle.js
* `優化` 移除 Activity 前置時的自動檢查更新功能並移除檢查更新相關按鈕
* `優化` AppOpsKt#isOpPermissionGranted 內部代碼邏輯
* `優化` ResourceMonitor 使用 ReentrantLock 增強安全性 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ))
* `優化` 使用 Maven Central 等倉庫替換 JCenter 倉庫
* `優化` 抽離並移除重複的本地庫文件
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
* `依賴` 升級 ButterKnife Gradle 插件版本 9.0.0-rc2 -> 10.2.1 -> 10.2.3
* `依賴` 升級 ColorPicker 版本 2.1.5 -> 2.1.7
* `依賴` 升級 Espresso Core 版本 3.1.1-alpha01 -> 3.5.0-alpha03
* `依賴` 升級 EventBus 版本 3.0.0 -> 3.2.0
* `依賴` 升級 Glide Compiler 版本 4.8.0 -> 4.12.0
* `依賴` 升級 Gradle Build Tool 版本 29.0.2 -> 30.0.2
* `依賴` 升級 Gradle 版本 4.10.2 -> 6.5 -> 7.0.2 -> 7.3
* `依賴` 升級 Groovy-Json 插件版本 3.0.7 -> 3.0.8
* `依賴` 升級 Gson 版本 2.8.2 -> 2.8.9
* `依賴` 升級 Java 版本 8 -> 11 -> 16
* `依賴` 升級 Joda Time 版本 2.9.9 -> 2.10.13
* `依賴` 升級 JUnit 版本 4.12 -> 4.13.2
* `依賴` 升級 Kotlin Gradle 插件版本 1.3.10 -> 1.4.10 -> 1.6.0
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