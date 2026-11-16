******

### 發行歷史

******

# v6.8.1

###### 2026/11/15

* `新增` "需要外掛" 對話方塊, 用於在指令碼因缺少外掛而失敗時 (如未安裝 OpenCV 外掛時呼叫 images 模組的找色方法) 列出缺少的外掛, 點選 "安裝" 開啟外掛安裝精靈並預先勾選這些外掛; 沒有前景介面時 (如在背景執行指令碼) 改為傳送通知, 並在日誌中列印帶 "安裝" 連結的提示
* `新增` 外掛中心與主頁外掛標籤頁的外掛清單支援按分類篩選, 清單上方的標籤列列出 "全部" 及有外掛的分類並顯示外掛數, 可與搜尋, 篩選及排序同時使用 (分類與外掛安裝精靈相同, AutoJs4 Runtime 由 "其他" 改列入 "指令碼執行環境", Bundled Libraries 與 Java Libraries 改列入新增的 "指令碼程式庫"; 每次進入時為 "全部"; "第三方外掛庫" 與 "其他外掛變體" 頁面不顯示標籤列)
* `新增` 外掛中心全域設定頁面增加 "預下載更新包" 開關, 開啟後在不計流量的網路上, 電量與儲存空間都不低時隨每天的更新檢查下載已安裝外掛的新版本, 更新時無須等待下載 (入口: 外掛中心選單 > 全域設定)
* `新增` 外掛中心全域設定頁面增加 "安裝包快取" 選項, 用於查看下載的外掛安裝包佔用的空間並清理 (正在使用或 5 分鐘內用過的安裝包予以保留) (入口: 外掛中心選單 > 全域設定)
* `新增` 指令碼可再次直接使用由官方外掛匯出的 Java 類別, 寫法與 6.8.0 之前相同 (目前為 Pinyin4j 外掛 1.4.0 或以上版本中的 Pinyin4j, 如 net.sourceforge.pinyin4j.PinyinHelper; Java Libraries 外掛 1.0.0 或以上版本中的 Apache Commons Lang3, Commons IO 與 Jackson, 如 org.apache.commons.lang3.StringUtils, org.apache.commons.io.IOUtils, com.fasterxml.jackson.databind.ObjectMapper)
* `新增` 打包應用支援帶入指令碼用到的官方外掛 Java 套件 (目前為 Pinyin4j 與 Java Libraries 外掛匯出的套件), 執行打包應用的裝置無需再安裝這些外掛 (打包時依類別名稱掃描指令碼, 拼接類別名稱等掃描不到的寫法可勾選 Java Libraries 程式庫; 打包裝置須已安裝並啟用對應外掛, 未能帶入時 "打包成功" 對話方塊列出原因與做法)
* `新增` alarms 模組, 用於新增, 修改, 刪除及查詢鬧鐘 (包括使用者在外掛介面建立的鬧鐘), 以及控制正在響鈴的鬧鐘 (需要 3-Chime Alarm 外掛, 各項功能是否可用取決於外掛版本)
* `新增` alarms 模組支援與指令碼連動: alarms.bind 為鬧鐘綁定指令碼, 在響鈴, 貪睡, 關閉等事件發生時自動執行 (事件內容見 engines.myEngine().execArgv.alarm, 裝置首次解鎖前不執行), alarms.on 在執行中的指令碼內監聽鬧鐘與計時器事件 (需要 3-Chime Alarm 外掛)
* `新增` alarms.timers 與 alarms.stopwatch, 用於使用計時器 (可同時執行多個, 時長可寫作 "25m" 或 "1h30m" 等, 支援暫停, 繼續, 加時, 重設與取消, 也可綁定指令碼) 與碼錶 (支援分圈計時) (需要 3-Chime Alarm 1.1.0 以上版本, 外掛版本較舊時會提示更新)
* `新增` alarms.holidays, 用於查詢節假日 (某天是否為節假日或工作日, 列出一年的節假日與補班日, 檢視與更新節假日資料); 鬧鐘可在節假日略過, 只在節假日響, 或在每個工作日響 (含補班日, 即新增或修改鬧鐘時的 holidays 選項); 指令碼可在鬧鐘響鈴前收到 beforeRing 事件, 決定這一次略過還是照常響, 並可只為這一次更換標籤, 鈴聲, 語音播報與震動 (需要 3-Chime Alarm 1.2.0 以上版本, 外掛版本較舊時會提示更新; 補班日是否準確取決於節假日資料)
* `新增` alarms 模組支援關閉挑戰: 新增或修改鬧鐘時可用 dismiss 選項要求先答對算術題, 搖晃手機, 輸入指定文字, 或由指令碼呼叫 alarms.dismiss 才能關閉鬧鐘 (指令碼未能執行時改用備用挑戰); 無人處理時至少 30 分鐘後自動停止響鈴, 也可在 4 秒內連按 5 次音量鍵緊急關閉 (需要 3-Chime Alarm 1.3.0 以上版本, 外掛版本較舊時會提示更新)
* `新增` alarms.system, 用於透過系統時鐘應用程式設定鬧鐘與計時器, 開啟鬧鐘或計時器清單, 關閉或貪睡正在響鈴的鬧鐘, 以及查詢系統中的下一個鬧鐘 (不需要外掛, 實際效果取決於系統時鐘應用程式)
* `新增` camera 模組, 用於列出鏡頭, 在 ui 佈局或懸浮窗中預覽, 逐幀分析 (幀為影像物件, 可直接交給 ocr, barcode 等模組識別, 只在回呼執行期間有效, 需要保留時用 clone 複製), 拍照 (也可開啟外掛的取景頁由使用者拍攝), 以及控制閃光燈, 變焦, 曝光與對焦 (未指定的鏡頭, 分析尺寸與幀率使用外掛設定頁中的預設值) (ui 指令碼中 camera.open 立即傳回並在背景連線, camera.list / capabilities / isAvailable / requestPermission 在 UI 執行緒上傳回 Promise, 也可傳入回呼) (需要 3-Prism Camera 外掛) (參閱 範例程式碼 > 3-Prism Camera)
* `新增` video 與 audio 模組 (也可寫作 $video / $audio), 用於影片與音訊的剪輯, 拼接, 變速, 轉碼, 畫面變換, 擷取或移除音軌, 擷取幀, 產生 GIF, 時間軸合成, 字幕, 混音及音量調整等處理, 支援進度回呼與取消, 各方法均有回傳 Promise 的 Async 版本 (需要 3-Slate Studio 外掛, 各項處理是否可用取決於外掛版本) (參閱 範例程式碼 > 3-Slate Studio)
* `新增` video.record 與 audio.record, 用於錄製螢幕 (可同時錄入麥克風或裝置播放的聲音) 及錄音 (不需要外掛; 錄製螢幕及裝置播放的聲音前需呼叫 images.requestScreenCapture; 錄製聲音時缺少麥克風權限會先彈出系統授權對話方塊, 被拒絕或 AutoJs6 在背景無法彈出時需在系統設定中為 AutoJs6 授予; 停止錄製後才把檔案儲存到目標位置, 取消或出錯時不留下檔案)
* `新增` Node.js 及 Bun 指令碼支援 video 與 audio 模組, 用法與 AutoJs6 指令碼相同 (Bun 指令碼需在 Bun Runtime 外掛設定中開啟 "Bun 影片與音訊", 錄製還需相應的螢幕擷取與螢幕錄製授權)
* `新增` xlsx 模組 (也可寫作 $xlsx), 用於讀取, 寫入, 附加, 轉換, 合併, 分割, 去除重複及加密 xlsx/xlsm/xls/csv/tsv 試算表檔案, 逐列讀寫大型試算表, 按儲存格編輯工作表 (樣式, 合併儲存格, 公式等) 及在檢視器中顯示試算表, 各方法均有回傳 Promise 的 Async 版本 (需要 3-Tally Sheet 外掛) (參閱 範例程式碼 > 3-Tally Sheet)
* `新增` pdf 模組 (也可寫作 $pdf), 用於讀取 PDF 檔案的資訊, 文字與目錄, 搜尋關鍵字, 將頁面渲染為圖片, 匯出其中的圖片, 合併, 分割, 擷取, 刪除, 重新排序與旋轉頁面, 由圖片, 文字或 HTML 產生 PDF, 加密與解密, 以及在外掛的檢視器中開啟檔案, 跳至指定頁並接收翻頁與關閉事件 (沒有文字層的掃描頁可交給 OCR 外掛辨識文字; 各方法均有回傳 Promise 的 Async 版本) (需要 3-Paper PDF 外掛) (參閱 範例程式碼 > 3-Paper PDF)
* `新增` 打包應用支援 xlsx 模組, 執行時需要 3-Tally Sheet 外掛 (打包時自動加入所需權限; Node.js 專案需宣告 files 能力, Bun 專案需在 hostCapabilities 中宣告 xlsx.control)
* `新增` 打包應用支援 pdf 模組, 執行時需要 3-Paper PDF 外掛 (打包時自動加入所需權限; Node.js 專案需宣告 files 能力, Bun 專案需在 hostCapabilities 中宣告 pdf.control)
* `新增` 專案配置頁的選單增加 "改用規範鍵名", 把 project.json 中用別名或其他寫法寫的鍵 (如 package, version_code, AutoX 的 splashText, 段名 launch) 一次改為規範鍵名, 反向別名改名時把值取反 (如 "hideLogs": true 改為 "logsVisible": false), 各項設定不變; 只在有這類鍵時顯示, 平時儲存與打包仍保留原鍵名 (參閱 專案文件 > [改用規範鍵名](https://docs.autojs6.com/#/projectConfig?id=%e6%94%b9%e7%94%a8%e8%a7%84%e8%8c%83%e9%94%ae%e5%90%8d)) _[`issue #598`](http://issues.autojs6.com/598)_
* `新增` 官方外掛可把產生的程式碼在 AutoJs6 編輯器中開啟為未儲存的新指令碼, 由使用者確認後儲存 (直接傳遞的程式碼不超過 512 KB 與 200000 個字元, 經外掛共享的檔案傳遞時不超過 4 MB; 與既有指令碼重名時檔名自動加上序號)
* `新增` "管理 AutoJs6 設定" 頁面的匯出/匯入支援官方外掛的設定: 精靈在應用程式設定分類之後列出已安裝並啟用的官方外掛, 含金鑰或權杖的外掛預設不勾選, 勾選後與憑證一樣加密儲存; 匯入的檔案含本機未安裝或未啟用的外掛時, 可在精靈中透過外掛中心安裝或啟用後繼續匯入; 撤銷上次匯入同樣還原外掛設定, 週期備份也包含外掛設定 (含金鑰或權杖的外掛除外); 外掛未執行且系統不允許直接啟動時 (如 ColorOS) 先喚醒外掛再讀寫設定, AutoJs6 在背景且未授予懸浮窗權限時無法喚醒, 週期備份不含該外掛 (需要外掛支援, 首批為 3-Macaw Speech 1.5.0, MCP Server 1.3.0 及 3-Stove Agent 1.4.0 或以上版本)
* `新增` 開發者選項頁面增加 "清理外掛中心快取" 選項, 用於清理線上索引, 已安裝外掛資訊, 下載的安裝包與圖示快取, 需要時重新取得 (清理前列出各項佔用; 5 分鐘內下載或修改過的安裝包予以保留; 圖示與圖片快取也用於指令碼介面中的圖片) (入口: 設定 > 開發者 > 開發者選項 > 快取與重置)
* `新增` 設定頁面增加 "螢幕捕獲範圍" 選項, 用於讓 Android 14 及以上版本的螢幕捕獲授權視窗可選擇單一應用程式或整個螢幕 (預設為整個螢幕; 僅捕獲單一應用程式時截圖不含其他應用程式的懸浮窗, 但截圖座標可能與螢幕座標不同, 所選應用程式不可見時畫面可能停止更新; 下次申請螢幕捕獲權限時生效) (入口: 設定 > 指令碼執行) _[`issue #591`](http://issues.autojs6.com/591)_
* `新增` "螢幕捕獲器前臺服務" 的通知增加 "停止" 按鈕, 用於結束全部螢幕捕獲工作階段, 部分系統 (如 HyperOS) 沒有停止螢幕捕獲的入口時可用它停止; 截圖中的指令碼會在主控台收到提示, 下次截圖時重新申請螢幕捕獲 (已授予 "投影媒體許可權" 時無需確認)
* `新增` 設定頁面增加 "無回應時自動重啟" 選項, 用於在 AutoJs6 的主執行緒持續無回應 (如指令碼在 UI 執行緒中無限迴圈) 達到所選時長後自動重啟 AutoJs6, 並重新執行由 "AutoJs6 啟動時" 觸發的任務 (可選 30 秒, 60 秒, 120 秒或關閉, 預設 60 秒; 重啟前先寫入無回應報告; 10 分鐘內最多自動重啟 2 次, 之後只寫入報告; 重啟後下次開啟 AutoJs6 時提示一次) (入口: 設定 > 指令碼執行)
* `新增` 開發者選項頁面增加 "無回應報告" 選項, 用於檢視, 複製或分享主執行緒 10 秒以上無回應時寫入的報告 (含全部執行緒的呼叫堆疊, 執行中的指令碼與最近一筆日誌的時間), 以及 AutoJs6 被系統凍結的記錄 (最多保留 5 份報告) (入口: 設定 > 開發者 > 開發者選項 > 診斷報告)
* `新增` 可經 3-Probe Debugger 外掛用 VS Code 等支援除錯配接器協定 (DAP) 的除錯器除錯指令碼: AutoJs6 指令碼 (含 .ts/.tsx, 中斷點按 TypeScript 原始碼的行號) 支援中斷點 (含條件中斷點, 命中次數中斷點與記錄點), 逐步執行, 暫停, 呼叫堆疊, 檢視與修改變數, 求值與自動完成, 例外時暫停, 除錯器可附加到除錯服務開啟後開始執行的指令碼, 並可一同除錯經 engines.execScript/execScriptFile 啟動的子指令碼; Node.js 指令碼 (含 .ts/.mts/.cts 進入點與 Node 專案) 經 Node.js 內建的除錯器除錯, 中斷點與暫停的行號與磁碟上的檔案一致, 其經 engines 啟動的 AutoJs6 子指令碼也可作為子目標除錯; 外掛經除錯配接器契約 (plugin-api/debug-adapter-api) 與 AutoJs6 通訊 (需要 3-Probe Debugger 外掛; 除錯 Node.js 指令碼還需要 Node.js Runtime 外掛 2.2.0 及以上版本)
* `新增` 主頁抽屜增加 "除錯服務" 開關, 用於開啟或關閉 3-Probe Debugger 外掛的除錯服務, 供 VS Code 等除錯器連線並除錯指令碼 (執行時顯示連接埠; 外掛未安裝, 未啟用或版本不相容時給出引導); "客戶端模式" 與 "服務端模式" 對話方塊增加 "隨開發連線自動開啟除錯服務" 選項 (預設開啟; 手動停止除錯服務後不再自動開啟, 直到再次開啟) (需要 3-Probe Debugger 外掛)
* `新增` 檔案管理器的指令碼選單與編輯器的 "除錯" 選單增加 "除錯執行", 用於讓 .js/.ts/.tsx 指令碼先等待除錯器連線再執行 (等待時顯示剩餘時間, 可取消或直接執行; 被除錯的指令碼經 engines.execScript/execScriptFile 啟動的子指令碼可一同除錯) (需要 3-Probe Debugger 外掛)
* `新增` debugging 模組 (也可寫作 $debugging), 用於讓指令碼得知自身是否正被除錯: isAttached 判斷是否有除錯器附加 (編輯器或經 3-Probe Debugger 外掛連線的除錯器), waitForAttach 等待除錯器附加並設好中斷點後再繼續, breakpoint 在已附加時於呼叫處暫停, on/once/off 監聽附加, 分離, 暫停與繼續 (僅限 AutoJs6 指令碼, Node.js 指令碼可使用 inspector 模組; 除錯未開啟或未安裝外掛時 waitForAttach 等到逾時回傳 false, 其他方法不起作用, 打包應用程式中始終視為未附加) (參閱 範例程式碼 > 3-Probe Debugger)
* `新增` speech.prepare/prepareAsync/release 方法, 用於在第一次聽寫或喚醒之前預先載入語音引擎並保留到腳本結束, 省去之後等待模型載入的時間; speech.listen/wake 方法支援 keepLoaded 選項參數, 用於工作階段結束後繼續保留引擎; speech.wake 方法支援 background 選項參數, 用於讓喚醒工作階段與常駐喚醒一起在背景偵測, 其他聽寫開始時自動暫停, 結束後恢復 (paused/resumed 事件); speech.resident 物件, 用於讀寫常駐喚醒的喚醒詞與動作, 開關常駐喚醒及監聽每一次命中 (需要 3-Macaw Speech 1.6.0 以上版本) (參閱 專案文件 > [語音](https://docs.autojs6.com/#/speech))
* `新增` 3-Macaw Speech 外掛的常駐喚醒詞可設為 "執行腳本": 喚醒詞命中時, AutoJs6 在背景或鎖定狀態下也會直接執行指定的腳本, 腳本從 engines.myEngine().execArgv (keyword, matchedText, arguments, timeMillis, source) 讀取喚醒詞等資訊 (需要 3-Macaw Speech 1.6.0 以上版本)
* `新增` 檔案管理器收藏夾, 用於固定常用的目錄與檔案: 在路徑選單中點 "收藏夾" 開啟, 項目顯示與檔案清單相同的按鈕與選單, 長按拖曳排序, 向右滑動置頂, 向左滑動移除 (皆可撤銷), 頁面選單可收藏目前目錄或清空收藏夾 (最多 50 項, 已滿時取代最早加入的未置頂項目; 路徑已不存在的項目以灰色顯示並保留; 收藏隨設定匯出) (入口: 檔案 / 目錄選單 > 加入收藏, 路徑選單 > 收藏夾)
* `新增` 檔案管理器最近存取, 用於列出最近開啟的檔案與進入過的目錄: 在路徑選單中點 "最近存取" 開啟, 排序, 置頂與移除的操作與收藏夾相同 (檔案與目錄各保留 10 項, 置頂的項目不計入; 目錄須開啟 "記錄資料夾", 預設關閉; 主畫面檔案頁與懸浮窗指令碼清單共用記錄, 檔案選擇對話方塊不記錄; 路徑已不存在的項目自動移除; 記錄隨設定匯出) (入口: 設定 > 檔案管理器 > 記錄最近存取 / 記錄資料夾)
* `新增` 檔案管理器收藏夾與最近存取的點選行為選項, 用於設定點選項目時執行預設行為 (進入目錄或開啟檔案), 跳到檔案位置 (開啟所在目錄, 捲動到該項目並醒目標示) 或每次詢問 (預設為每次詢問, 勾選 "不再詢問" 即記住所選) (入口: 設定 > 檔案管理器 > 收藏夾與最近存取的點選行為, 收藏夾 / 最近存取頁的選單 > 點選行為)
* `新增` 檔案管理器欄數選項, 用於分別設定直向與橫向時檔案清單的欄數 (可選自動或 1 至 4 欄, 預設為自動; 清單寬度大於高度時視為橫向, 分割畫面時同樣適用; 欄位較窄時項目上的按鈕收進更多選單, 並依序隱藏圖示, 修改日期與檔案大小, 檔名始終顯示; 只套用於主畫面檔案頁, 檔案選擇對話方塊與懸浮窗指令碼清單仍自動分欄) (入口: 路徑選單 > 欄數, 設定 > 檔案管理器 > 欄數)
* `新增` 檔案管理器 "自訂選單項目" 頁面, 用於調整檔案選單與資料夾選單中各項目的順序, 顯示與群組 (長按拖曳排序; 群組即子選單, 最多三層, 可新增, 重新命名或刪除, "更多" 為預設群組; 外掛的項目顯示來源外掛的名稱與圖示; 兩個選單共用一份版面配置, 可一鍵還原預設; 版面配置隨設定匯出) (入口: 檔案 / 資料夾選單 > 更多 > 自訂選單項目, 設定 > 檔案管理器 > 自訂選單項目)
* `新增` 檔案選單與資料夾選單為每個外掛新增第一層選單, 外掛的動作收在其中 (選單名稱由外掛提供, 未提供時使用外掛名稱; 解除安裝外掛後其選單版面配置仍會保留, 重新安裝後還原; "使用 AutoJs4 執行" 與 "使用 AutoJs4 執行並對照" 收在 "AutoJs4" 選單中, 僅在已安裝 AutoJs4 Runtime 外掛時顯示; 多選工具列中的外掛動作不再佔用按鈕, 統一平鋪在 "更多" 中, 同名的項目附上外掛名稱)
* `新增` 檔案管理器支援透過 3-Tally Sheet 外掛開啟 xlsx/xlsm/xls/csv/tsv 試算表檔案 (壓縮檔案中不超過 256 MB 的試算表以唯讀方式開啟; 未安裝外掛時提示前往外掛中心安裝, 也可用其他應用開啟; 外掛安裝精靈在 "檔案管理器" 分類中列出此外掛)
* `新增` 檔案管理器支援透過 3-Paper PDF 外掛開啟 PDF 檔案 (點按即在外掛的檢視器中開啟, 壓縮檔案中不超過 512 MB 的 PDF 檔案也可直接開啟; 未安裝或未啟用外掛時提示前往外掛中心安裝, 也可用其他應用開啟; 外掛安裝精靈在 "檔案管理器" 分類中列出此外掛)
* `修復` 應用程式圖示的快捷選單中 "外掛" 被 "捷徑備份" 佔位的問題, 恢復外掛中心入口並統一圖示與文字風格
* `修復` RunIntentActivity 使用不帶 file:// 前綴的本機路徑啟動腳本時提示無法處理檔案的問題 _[`issue #587`](http://issues.autojs6.com/587)_
* `修復` app.startActivity / app.intent / app.intentToShell 的 data, action, flags 及 extras 選項為執行時拼接的字串 (如 "mqqwpa://im/chat?uin=" + uin) 時被忽略或報錯, 導致目標應用程式只能開啟而無法跳轉到指定頁面的問題 _[`issue #587`](http://issues.autojs6.com/587)_
* `修復` events 模組的按鍵 / 觸控 / 手勢 / 通知 / Toast 事件監聽器在 UI 執行緒而非指令碼主執行緒執行, 導致其中呼叫 click 時應用程式無回應, 呼叫 findOne 等阻塞方法時報錯的問題 _[`issue #590`](http://issues.autojs6.com/590)_
* `修復` 作為 Java 介面傳入的 JS 函式或物件 (如 view.setOnClickListener(function ...) 的監聽器, 用 new java.lang.Runnable 包裝後交給主執行緒 Handler 的任務) 在 UI 執行緒上拋出異常時 AutoJs6 崩潰, 已開啟的無障礙服務也隨之關閉的問題; 現在只結束建立它的指令碼並在該指令碼的主控台輸出異常, 行程與其他指令碼繼續執行
* `修復` currentPackage / currentActivity / currentComponent 在返回桌面或從最近任務返回應用程式後, 一段時間內仍回傳之前的應用程式或桌面的問題 _[`issue #585`](http://issues.autojs6.com/585)_
* `修復` 監聽器執行耗時超過事件到來的間隔時 (如 shell.spawn 行程持續輸出時較慢的 output 事件監聽器, files.batchRename 的進度回呼), setTimeout / setInterval 定時器一直不執行的問題
* `修復` 多個指令碼或引擎 (包括 engines.execScript 啟動的子指令碼, Node.js 及 Bun 指令碼, 經 web.enableDisplayCapture 啟用 getDisplayMedia 的網頁, 以及 MCP Server / 3-Stove Agent 在無障礙截圖無法使用時的截圖) 同時截圖時相互中斷, 截圖失敗並反覆彈出螢幕捕獲授權視窗的問題 _[`issue #551`](http://issues.autojs6.com/551)_
* `修復` 部分系統 (如 HyperOS) 在螢幕捕獲開始後有其他螢幕鏡像或螢幕錄影 (如 scrcpy) 啟動, 結束或在旋轉螢幕時重建其顯示, captureScreen 每次等待約 10 秒後傳回舊畫面的問題 (現在畫面停止後約 2.5 秒內結束該工作階段, 當次截圖隨即重新申請螢幕捕獲, 已授予 "投影媒體許可權" 時無需確認)
* `修復` 非同步截圖 (requestScreenCapture 的 isAsync 選項) 在停止截圖, 旋轉螢幕或被另一個截圖申請取代時偶發 AutoJs6 崩潰的問題
* `修復` Shizuku 已執行並已授權時, shizuku.state 的 hasService 在執行第一條 shizuku 命令之前可能一直為 false 的問題 (如結束 AutoJs6 後重新開啟, 或 Shizuku 晚於 AutoJs6 啟動); 現在讀取 shizuku.state, hasService 或 isOperational 時即在背景繫結 Shizuku 使用者服務, 使用者服務行程啟動後 (通常約 2 秒) 變為 true
* `修復` Shizuku 尚未與 AutoJs6 連線時 (如 AutoJs6 剛啟動或 Shizuku 未執行) 執行 shizuku 命令報 "缺少 Shizuku 訪問許可權" 的問題 (現在先等待連線最多 3 秒, 仍未連線時提示 "Shizuku 未執行或尚未連線"); 主頁抽屜的 "Shizuku 許可權" 項此時顯示 "未執行或尚未連線"
* `修復` 已授予 "檢視使用情況許可權" 但其 app op 仍為預設狀態時 (如透過 adb 命令 pm grant 授予), 主頁抽屜與許可權申請精靈仍顯示未授予, auto.setFlags 啟用 useUsageStats 時仍報缺少該許可權並開啟設定頁的問題
* `修復` http 模組在系統代理開啟, 關閉或更換後, 請求仍沿用先前建立的連線而繼續直連或經由原來的代理傳送的問題, 以及 client.proxy 設為 null 後不跟隨系統代理而直接連線的問題
* `修復` Rhino 引擎在 async 函式中讀取 Error 物件的呼叫堆疊 (如 new Error().stack) 時可能丟擲 ArrayIndexOutOfBoundsException 例外的問題 (多見於第一個 await 之前)
* `修復` Node.js 專案執行期間在編輯器中儲存的原始檔, 執行結束後被還原為執行開始時內容的問題 (現在執行結束時只寫回指令碼自己改動的檔案, 執行期間在外部修改過的檔案不寫回並在日誌中列出)
* `修復` 外掛中心及其子頁面從外掛圖示開始滑動清單或切換首頁分頁時誤觸發長按操作的問題
* `修復` 外掛中心新安裝的外掛在自動啟用完成前開關顯示為關閉, 若 AutoJs6 此時被結束 (如強制停止或被系統回收), 該外掛之後一直保持關閉的問題
* `修復` 在外掛中心開啟外掛開關後 AutoJs6 隨即被系統結束時, 外掛的啟用狀態未被儲存的問題
* `修復` 外掛簽章暫時無法讀取時 (例如覆蓋安裝期間) 外掛中心將已啟用的外掛永久關閉的問題
* `修復` 外掛中心一時無法連線外掛 (例如系統結束了在背景啟動的外掛處理程序) 後, 指令碼呼叫該外掛持續報 "未在外掛中心啟用", 需重新開啟外掛中心才能恢復的問題 (現在指令碼呼叫時先重新連線外掛, 連上即恢復啟用; 仍無法連線時提示外掛已被外掛中心暫時關閉及處理方法)
* `修復` pinyin, opencc 等模組呼叫已安裝並啟用的外掛時, 外掛無法連線卻報 "缺少外掛" 的問題 (現在提示沒有可用的已啟用外掛, 並附上連線錯誤)
* `修復` 外掛更新詳情未依應用程式語言載入及格式化 Markdown, 發行歷史內容空白或遺漏版本的問題
* `修復` 開啟 MCP 伺服器開關後在啟動完成前關閉, MCP Server 外掛仍繼續執行服務, 此後再次開啟均啟動失敗, 直到 AutoJs6 重新啟動的問題
* `修復` MCP 伺服器開關為開啟狀態時, MCP Server 外掛被系統強制停止 (如 ColorOS 等系統清除最近使用的應用程式或背景應用程式時) 後開關被關閉並顯示 "需要啟用" 的問題; 現在 AutoJs6 自動喚醒並重新連線外掛 (連續被停止時逐次拉長間隔, 最長 30 分鐘; AutoJs6 在背景且未授予懸浮窗權限時, 回到前景後再恢復), 暫時無法恢復時顯示 "已被強制停止, 需要啟用", 點按開關可查看原因與保持執行的設定建議, 並可直接開啟 MCP Server 的應用程式資訊頁; 在 AutoJs6 中手動關閉的開關不會被自動恢復
* `修復` 3-Adapt A11y 等伴生無障礙外掛設為跟隨 AutoJs6 時, 外掛被系統強制停止或處理程序被結束後, 其無障礙服務被關閉或不再執行, 需要開啟外掛或到系統無障礙設定中重新開啟的問題; 現在 AutoJs6 執行期間會使用自身的 Root, "修改安全設定" 或 Shizuku 權限將其重新開啟, 沒有這些權限時先讓外掛使用自己的權限復原, 約 10 秒後仍未復原則發出通知, 點選通知會開啟外掛進行復原 (處理程序被結束後的自動復原需要 Android 13 或以上版本; 在系統設定中手動關閉的外掛服務不會被重新開啟)
* `修復` 3-Stove Agent 在連線完成前斷開, 瀏覽壓縮檔時在載入完成前返回, 或中止打包應用時, 外掛隨後才開啟的工作階段不會關閉, 宿主與該外掛的連線一直不釋放的問題
* `修復` 3-Stove Agent 外掛設定的指令碼目錄不符合要求 (如目錄不存在, 不在共用儲存空間中, 或是工作目錄的上層目錄) 時, 首次連線只提示 15 秒逾時而不說明原因, 只有在已連線狀態下修改目錄才提示目錄未獲接受的問題; 現在收到連線請求時即檢查目錄並把原因回覆給外掛, 全域日誌寫出目錄要求; 把工作目錄本身填作指令碼目錄不再被拒絕 _[`issue #589`](http://issues.autojs6.com/589)_
* `修復` 呼叫外掛的操作恰在外掛完成連線時被取消 (如停止指令碼), 宿主與該外掛的連線此後不會在閒置時斷開的問題
* `修復` 打包應用時 APK Builder 外掛處理程序被系統暫停 (如背景凍結) 後, 打包對話方塊一直停在目前步驟 (如 "正在建立未簽名 APK") 且沒有任何提示, 12 分鐘後才失敗的問題; 現在打包期間外掛處理程序隨打包頁面保持前景優先順序, 某一步驟 90 秒沒有進度時對話方塊顯示目前步驟與已等待的時間, 並提示檢查權限與系統的背景限制
* `修復` 程式碼編輯器使用 Ace 引擎時, 引擎回應緩慢會導致儲存或執行的仍是修改前文字的問題 (現在引擎長時間無回應時提示 "編輯器引擎未回應" 並取消本次儲存或執行)
* `修復` Android 7.x 上程式碼編輯器使用 JsDroidEditor 引擎時點按文字區不彈出軟鍵盤的問題 (包括退出編輯器後再次進入的情況)
* `修復` Android 7.x 上程式碼編輯器儲存腳本時出現 fchmod EPERM, 且無法另存新檔至外部儲存空間的問題
* `修復` 程式碼編輯器中有大段未儲存的修改時, 切換到背景或開啟日誌頁等其他頁面後應用程式崩潰的問題
* `修復` 日誌頁的 "複製" 在日誌較多時 (如數千條長日誌) 介面卡頓, 在部分裝置 (如 Android 9) 上沒有複製任何內容且沒有提示的問題; 現在從最新的日誌往回複製剪貼簿能容納的部分 (約 256 KB), 未能全部複製時提示 "已複製最近 N 條日誌 (共 M 條)", 並可改為 "分享" (以檔案形式分享全部日誌) 或 "匯出為檔案"
* `修復` Android 17 及以上裝置開啟主頁抽屜的服務端模式時, 開關立即自行關閉且沒有任何提示的問題 (缺少 "本機網路" 權限時現在彈出說明, 點選 "授權" 後依系統提示允許即可開啟; 部分系統將該權限列在 "附近的裝置" 下)
* `修復` 服務端模式在區域網發現啟動失敗時隨之無法開啟的問題 (現在僅提示一次, 服務端照常監聽)
* `修復` 服務端模式執行期間裝置切換網路 (如切換到另一個 Wi-Fi) 後, 主頁抽屜中服務端模式一項顯示的地址不隨之更新的問題 (現在切換網路後也重新註冊區域網發現, 服務端模式顯示的地址優先取 Wi-Fi 或乙太網路地址) _[`issue #600`](http://issues.autojs6.com/600)_
* `修復` 透過 VSCode 外掛執行專案時, project.json 未填寫 packageName, versionName 或 versionCode 的專案被判定為無效專案而無法執行的問題
* `修復` 透過 VSCode 外掛執行的指令碼結束後 runtime 無法被回收, 日誌隨後提示 "runtime 未被回收" 的問題 (以不同檔案執行的指令碼各留下一份, 直至 AutoJs6 結束) _[`issue #597`](http://issues.autojs6.com/597)_
* `修復` 多語言介面部分按鈕, 權限, 日誌及除錯文案誤譯, 以及日誌還原, 服務端模式, 無障礙受限制的設定與外掛指引等提示缺少翻譯的問題
* `修復` 呼叫 AI 外掛 (如 3-Stone AI) 的指令碼與 3-Stove Agent 任務, 在外掛程序沒有連上 AutoJs6 時 (如被系統的背景限制攔下) 要等滿整個請求逾時才以 TIMED_OUT 失敗的問題 (3-Stove Agent 任務為 5 分鐘, 並顯示為模型逾時); 現在連線與列出模型目錄兩步各自最多等 20 秒, 超過即失敗, 3-Stove Agent 任務顯示為模型來源無法使用 (原因 PROVIDER_UNREACHABLE) 而不是模型逾時 _[`issue #589`](http://issues.autojs6.com/589)_
* `修復` project.json 的 launchConfig 中用 hideLogs, hideSplash, hideLauncher, hideLogShortcut 或 hideSettingsShortcut 寫的選項, 在打包出的應用中與設定相反, 且每儲存一次專案配置 (如打包或在專案配置頁儲存) project.json 中的值就反轉一次 (如 "hideLogs": true 變成 false) 的問題; 已被反轉的值不會自動改回, 請核對一次, 或改用 logsVisible 等寫法 _[`issue #596`](http://issues.autojs6.com/596)_
* `修復` project.json 存在無法自動修復的格式錯誤時, 用部分鍵名 (如 launchConfig 的 showLogs, 頂層的 version 與 mainScript, build 的 id) 或單引號寫的選項被忽略而按預設值處理, 以及 node, bun 或 agent 中的同名鍵被誤當作專案配置讀取的問題 (參閱 專案文件 > [鍵名與讀取規則](https://docs.autojs6.com/#/projectConfig?id=%e9%94%ae%e5%90%8d%e4%b8%8e%e8%af%bb%e5%8f%96%e8%a7%84%e5%88%99))
* `修復` project.json 存在無法自動修復的格式錯誤時, 字串中的轉義 (如 `\"`) 未被還原, 以及區段名稱寫作 launch 或 buildInfo 等時儲存後被改為 launchConfig 或 build 的問題
* `修復` project.json 的 permissions 未包含前臺服務權限時, 打包應用在設定頁開啟 "前臺服務" 即崩潰的問題; 現在打包時始終保留 FOREGROUND_SERVICE 與 FOREGROUND_SERVICE_SPECIAL_USE 兩項權限 (打包頁中這兩項固定勾選), 應用缺少這兩項權限時不再開啟前臺服務, 改為提示原因 _[`issue #594`](http://issues.autojs6.com/594)_
* `修復` project.json 的 permissions 未包含 FOREGROUND_SERVICE_MEDIA_PROJECTION 時, 打包應用在 Android 14 及以上版本呼叫 images.requestScreenCapture 仍彈出截圖授權, 同意後才因系統拒絕啟動前臺服務而失敗的問題; 現在缺少該權限時不再彈出授權, images.requestScreenCapture 直接拋出寫明所缺權限的異常; 已打包的應用需用 6.8.1 或更高版本的 APK Builder Template 外掛重新打包 _[`issue #594`](http://issues.autojs6.com/594)_
* `修復` 打包應用在 Android 11 及以上看不到其他應用, app.launch / launchPackage / launchApp 對已安裝的應用傳回 false 且不開啟介面, app.isInstalled 與 app.getPackageName 等也按未安裝處理的問題 (打包時未勾選 QUERY_ALL_PACKAGES 權限時出現); 現在打包應用可以看到有桌面圖示的應用, 操作沒有桌面圖示的應用時仍需勾選該權限; 已打包的應用需用 6.8.1 或更高版本的 APK Builder Template 外掛重新打包
* `修復` app.launchApp 在同一名稱對應多個應用且第一個應用沒有啟動入口時 (如 MIUI 英文介面下的 "Settings") 傳回 false, 不啟動有啟動入口的應用的問題; 現在優先啟動有啟動入口的應用, app.getPackageName 仍傳回第一個相符的套件名稱 (參閱 專案文件 > [app.launchApp](https://docs.autojs6.com/#/app?id=app-launchapp-appname))
* `修復` 打包應用的無障礙服務未開啟時, auto() 等開啟無障礙設定頁後提示選擇 AutoJs6, 而需要開啟的是打包應用自己的服務 (在清單中顯示為打包應用的名稱) 的問題; 現在提示使用目前應用的名稱, 已打包的應用需用 6.8.1 或更高版本的 APK Builder Template 外掛重新打包; 簡體中文與繁體中文的 "無障礙服務未啟用" 錯誤訊息同時補上 "指令碼已停止" (參閱 專案文件 > [auto.waitFor](https://docs.autojs6.com/#/automator?id=auto-waitfor))
* `修復` 打包應用不讀取 project.json 的 useFeatures, 應用中的指令碼無法使用 continuation (continuation.enabled 為 false, await 拋出異常) 的問題; 已打包的應用需用 6.8.1 或更高版本的 APK Builder Template 外掛重新打包
* `最佳化` 指令碼使用由官方外掛提供的 Java 類別而該外掛未安裝, 未獲授權, 已停用或版本不支援匯出時, 錯誤訊息之後附帶對應的安裝或啟用指引
* `最佳化` 指令碼使用 6.8.0 起不再內建的 Java 程式庫 (如 JavaMail, OpenCC, ML Kit, Jieba Analysis, ICU4J) 中的類別時, 錯誤訊息之後說明該程式庫已不再內建, 有替代模組時一併列出模組與所需外掛
* `最佳化` runtime.loadDex / loadJar / loadAar 載入檔案後, Java 套件名稱查找不再為每個未找到的名稱列印例外堆疊, 首次存取 Java 套件與類別的耗時明顯降低
* `最佳化` Node.js 及 Bun 指令碼的 recorder 模組在停止錄音後才把檔案儲存到目標位置, 取消或出錯時不再留下不完整的檔案; 出錯時的停止原因統一為 recorder-error
* `最佳化` 螢幕捕獲工作階段在 AutoJs6 程序內共用: 指令碼, 子指令碼, Node.js 及 Bun 指令碼, 網頁與 MCP Server / 3-Stove Agent 的截圖共用一次授權, 參數相容的後續申請直接加入, 最後一個使用者結束後立即釋放; 明確指定了不同方向或尺寸, 或使用 isAsync 的申請者另建工作階段並在主控台說明原因, 原工作階段隨即被系統停止, 其使用者下次截圖時自動重新申請; Node.js 及 Bun 指令碼的 requireExistingPermission 也可加入其他指令碼已有的相容工作階段 (可在設定中關閉, 預設開啟) (入口: 設定 > 指令碼執行 > 螢幕捕獲工作階段共用)
* `最佳化` 多個指令碼共用螢幕捕獲工作階段時同一時間只允許一個螢幕錄製 (video.record 及 Node.js / Bun 指令碼的 screen_recorder.start), 其他指令碼開始錄製時報錯並註明正在錄製的一方 (video.record 的錯誤碼為 LIMIT_EXCEEDED), 不排隊等候; 錄製期間其他指令碼的 captureScreen 傳回錄製中的畫面
* `最佳化` images.getScreenCaptureOptions 的傳回值增加 isShared 與 participants, 分別表示本指令碼是否與其他指令碼或引擎共用螢幕捕獲工作階段, 以及工作階段目前的參與者數 (Node.js 及 Bun 指令碼中為 shared 與 participants 屬性)
* `最佳化` images.captureScreen 的耗時: 螢幕捕獲工作階段保留最新一幀, 畫面靜止時約兩個更新週期內即傳回該幀, 不再每次等待約 0.3 秒, 畫面持續變化時也不再每張多等約 60 毫秒; 部分裝置上每張截圖少複製一次整幅畫面, 約快 10 - 15 毫秒; 取不到新畫面時 (如螢幕關閉) 最多約 2.4 秒 (先前約 10 秒) 即傳回上一張截圖; Node.js 及 Bun 指令碼的截圖同樣適用 (取不到畫面時回報錯誤)
* `最佳化` 多個指令碼同時截圖時不再排隊: 共用螢幕捕獲工作階段的指令碼 (包括 Node.js 及 Bun 指令碼) 直接取用工作階段中最新的一幀並各自同時複製; 畫面持續變化時 2 個指令碼同時連續截圖, 每張耗時約為單個指令碼的 1 - 1.6 倍, 4 個指令碼約為 1 - 2.5 倍 (視裝置而定, 如某平板上單一指令碼每張約 9 - 14 毫秒, 4 個指令碼約 21 - 26 毫秒), 畫面靜止時與單個指令碼大致相同
* `最佳化` ai.agent.status 方法的回傳值增加 reason 屬性, 用於說明 3-Stove Agent 未能連線的原因 (如未安裝, 未信任, 已停用, 版本不相容); 外掛發來的連線請求未能完成時, 全域日誌寫出原因與處理方法
* `最佳化` 專案主指令碼不在專案根目錄時 (如 project.json 的 main 為 /src/main.js), 主指令碼中以相對路徑 require 的模組先在專案根目錄下尋找, 找不到時再到主指令碼所在目錄下尋找, 都找不到時錯誤訊息列出這兩個目錄
* `最佳化` currentPackage / currentActivity 的無障礙模式跟隨系統視窗清單的焦點變化: 焦點切回先前記錄過的視窗 (如返回桌面, 從最近任務返回應用程式, 關閉對話方塊回到頁面) 時隨即恢復該視窗的套件名稱與 Activity, 不再等待其補發視窗事件; 首次出現的視窗先給出套件名稱, Activity 待其視窗事件到達後補齊 (參閱 專案文件 > [前景應用程式的判定](https://docs.autojs6.com/#/automator?id=%e5%89%8d%e5%8f%b0%e5%ba%94%e7%94%a8%e7%9a%84%e5%88%a4%e5%ae%9a-foreground-app)) _[`issue #585`](http://issues.autojs6.com/585)_
* `最佳化` auto.registerEvent 的監聽器中呼叫 currentPackage / currentActivity 時, 結果已包含觸發該監聽器的視窗事件 (先前為上一筆事件的結果) _[`issue #585`](http://issues.autojs6.com/585)_
* `最佳化` app.launch / launchPackage / launchApp 啟動失敗或可能被系統攔截時在主控台輸出警告, 說明原因 (未安裝, 目前應用看不到該應用, 沒有啟動入口, 啟動被系統拒絕, 從背景啟動可能被攔截) 與處理方法, 傳回值不變; 打包頁 QUERY_ALL_PACKAGES 權限的說明補充用途 (需要操作沒有桌面圖示的應用時勾選) (參閱 專案文件 > [啟動失敗或介面未開啟](https://docs.autojs6.com/#/app?id=%e5%90%af%e5%8a%a8%e5%a4%b1%e8%b4%a5%e6%88%96%e7%95%8c%e9%9d%a2%e6%9c%aa%e6%89%93%e5%bc%80-launch-failures))
* `最佳化` http 模組的 client.proxy 除 java.net.Proxy 物件外還接受 "host:port", "socks5://host:port", "direct" 等字串及 { host, port, type } 物件, 設為 null 時恢復跟隨系統代理; 請求選項增加僅對目前請求生效的 proxy, 不改變 client 中儲存的代理; 代理取值有誤時請求不會送出, 錯誤訊息列出可用寫法 (參閱 專案文件 > [HttpRequestBuilderOptions](https://docs.autojs6.com/#/httpRequestBuilderOptionsType?id=p-proxy))
* `最佳化` 外掛中心與外掛安裝精靈取得外掛清單時, 若無法連線 raw.githubusercontent.com 則改從 jsDelivr 鏡像取得; 所有來源都失敗時保留上次取得的外掛清單, 並列出每個來源的錯誤
* `最佳化` 外掛下載中斷時自動重試, 重試及之後再次下載都從中斷處繼續 (續傳), 仍失敗時顯示 HTTP 狀態碼等失敗詳情, 並提供 "複製下載連結", "用瀏覽器下載" 與 "用系統下載管理器下載" (下載完成後自動繼續安裝); 外掛安裝精靈的結果摘要中同樣提供這些選項
* `最佳化` 外掛下載進度對話方塊顯示可選取及複製的完整下載網址, 自動重試及改用系統下載管理員時同樣可檢視
* `最佳化` 外掛安裝前核對安裝包的大小, 套件名稱, 版本號與簽章, 不相符時不再開啟系統安裝介面而直接說明原因 (如下載不完整, 簽章憑證不在外掛索引宣告之列, 與已安裝外掛的簽章不同); 安裝失敗時顯示系統所給失敗原因的白話說明
* `最佳化` 外掛中心與外掛安裝精靈下載的安裝包經驗證後保留, 取消安裝或安裝失敗後再次安裝時重新驗證即可使用, 無需重新下載 (安裝成功, 外掛索引出現更新的版本或 7 天未使用時刪除, 未下載完的部分保留 3 天, 總量超過 2 GB 時先刪除最久未使用的)
* `最佳化` 外掛中心安裝或更新外掛時下載在背景進行, 進度顯示在該外掛的列表項中, 可同時下載多個外掛; 下載中再次點按按鈕可取消, 之後再點按從中斷處繼續; 旋轉螢幕或離開外掛中心不再中斷下載, 下載完成時外掛中心正在顯示則隨即安裝, 否則保留安裝包; "官方外掛庫" 中的外掛省去安裝包資訊對話方塊的確認步驟, 下載並驗證後直接交給 3-Setup Installer 或系統安裝器 ("第三方外掛庫" 中的外掛仍先顯示該對話方塊); 取消安裝或安裝失敗時列表項標為 "已下載" 並顯示原因, 再次點按即安裝, 無需重新下載; 下載失敗的原因同樣顯示在列表項中, 點按按鈕可檢視詳情或重試; 需要解除安裝後改裝較低的搭配版本時, 先下載並驗證安裝包再要求解除安裝, 解除安裝完成後隨即安裝
* `最佳化` 外掛中心列表中未安裝的外掛不再顯示 "解除安裝", "更新", "設定" 與 "詳情" 這一列操作按鈕 (點按外掛仍可檢視詳情), 列表項更緊湊, 一個畫面能顯示更多外掛; 已安裝的外掛只顯示可用的操作按鈕, 不再顯示灰色的 "更新" 或 "設定"
* `最佳化` 外掛中心中本機已安裝但未被外掛索引收錄的舊版 SDK 外掛 (如 Auto.js Pro 時期的外掛), 描述位置顯示 "[ 舊版 SDK 插件 ]", 不再顯示 "[ 未知描述 ]"
* `最佳化` 外掛中心的外掛設定頁在 "啟動" 分組增加 "開啟外掛設定頁" 一項, 用於開啟外掛本身的設定頁 (如 MCP Server 的連接埠, 網路存取, 權杖與工具群組), MCP Server 等沒有啟動頁的外掛不再只顯示 "當前外掛沒有啟動頁"; 第三方外掛可在資訊清單中以 meta-data `org.autojs.plugin.SETTINGS_ACTION` 宣告自己的設定頁 (參閱 專案文件 > [外掛設定頁入口](https://docs.autojs6.com/#/plugins?id=%e6%8f%92%e4%bb%b6%e8%ae%be%e7%bd%ae%e9%a1%b5%e5%85%a5%e5%8f%a3))
* `最佳化` 指令碼呼叫在外掛中心被關閉的外掛時, 錯誤訊息由 "未在外掛中心啟用" 改為 "已在外掛中心關閉", 與外掛中心因無法連線而暫時關閉外掛時的提示區分
* `最佳化` 外掛安裝精靈支援預設開啟並記憶選擇的外掛描述開關, 點擊圖示顯示僅含關閉按鈕的外掛詳情, 長按圖示不執行操作
* `最佳化` 外掛安裝精靈在任何預設設定下均可直接勾選其他可安裝外掛, 手動調整選擇後顯示 "自訂", 已安裝外掛始終保持勾選且不可變更
* `最佳化` 外掛中心選單與外掛安裝精靈增加 "從 6.7 升級至 6.8" 選項, 用於開啟專案文件中的升級說明 (改由外掛提供的功能與對應外掛, 常見錯誤訊息的含義, 外掛安裝失敗的處理方法等)
* `最佳化` settings.categories 及 settings.export 支援官方外掛的設定: categories 列出已安裝並啟用的官方外掛的 `plugin:<packageName>` 分類 (含條目數, 是否含金鑰或權杖及目前是否可用), export 可指定 `plugin:<packageName>` 匯出該外掛的設定, 未指定分類時不含外掛, 含金鑰或權杖及不可用的外掛不寫入並記入傳回值的 skipped (參閱 專案文件 > [設定](https://docs.autojs6.com/#/settings))
* `最佳化` 設定頁面增加 "開發者" 分類, 顯示原先隱藏的 "開發者選項" 入口 (關於頁面長按應用程式圖示仍可開啟); 開發者選項頁面依 "指令碼除錯", "記憶體診斷", "診斷報告", "JAR 編譯", "更新" 與 "快取與重置" 重新分類, 移除 "AI 服務設定" 與 "郵件設定" 入口 (改在 3-Stone AI 與 3-Stamp Mail 外掛自身的介面中設定), "GitHub Token" 移至 外掛中心設定 > 線上外掛來源
* `最佳化` 無障礙受限設定可在開啟應用程式後透過 Shizuku 或 Root 自動解除, 並在確認成功後提示; 無障礙服務管理器僅醒目顯示已確認的受限狀態, 點選會重新檢查權限並嘗試解除, 無法解除時提供簡短說明和手動處理方案; 未受限或無法確認時隱藏該狀態, 解除限制不會自動開啟無障礙服務
* `最佳化` auto(mode) (如 auto("fast")) 與 auto() 一樣確保無障礙服務已啟用: 服務未啟用且無法自動啟用時開啟無障礙設定並在該行停止指令碼, 已啟用時設定模式後繼續執行 (先前只設定模式, 到首次尋找控制元件等需要無障礙服務的操作時才停止) (參閱 專案文件 > [auto](https://docs.autojs6.com/#/automator?id=auto-mode))
* `最佳化` 日誌頁的日誌在應用程式重新啟動或在背景被系統結束後仍可檢視, 被系統結束後切回時清單上方顯示 "已還原 AutoJs6 在背景被系統結束前的日誌" (僅保留最近的日誌, 儲存在應用程式私有快取中, 清除日誌時一併刪除)
* `最佳化` 日誌頁被系統重建後 (如在背景被系統回收後切回) 保留捲動位置, 雙指縮放後的文字大小與輸入框中的指令
* `最佳化` 日誌頁長按日誌條目進入多選, 點按可增減所選條目, 支援 "全選", "複製" 與 "分享" (複製同樣受剪貼簿容量限制), 按返回鍵退出, 多選期間有新日誌時所選條目保持不變; 單條日誌中的文字改為雙擊選取字詞 (先前為長按)
* `最佳化` 日誌中 "runtime 未被回收" 警告註明記憶體診斷頁的位置 (設定 > 開發者 > 開發者選項 > 記憶體診斷), 點按該路徑可直接開啟
* `最佳化` 服務端模式無法開啟時彈出說明對話方塊: 連接埠被佔用時給出連接埠號碼, 常見原因及 "重試" 按鈕, 其他情況顯示錯誤訊息; 伺服端模式管理器的狀態區顯示最近一次失敗的原因
* `最佳化` 透過 VSCode 外掛執行專案時, AutoJs6 解壓縮專案失敗的原因會顯示在 VSCode 的輸出中
* `最佳化` 程式碼編輯器的除錯功能可在子執行緒 (如 threads.start 啟動的執行緒) 與計時器回呼 (如 setTimeout, setInterval) 中的中斷點處停下; UI 執行緒 (如 ui 指令碼及其介面事件回呼) 上的中斷點處自動繼續並給出提示, 以免編輯器卡住 (編輯器本身執行在 UI 執行緒上), 除錯這部分程式碼可使用 3-Probe Debugger 外掛; 同一指令碼正由其他除錯器 (如經 3-Probe Debugger 外掛連線的 VS Code) 除錯時, 在編輯器內開始除錯前先給出提示, 可選擇另外啟動一次執行或取消
* `最佳化` 打包應用前檢查所需權限: 專案或輸出位置在共用儲存空間 (如 /storage/emulated/0) 中而 AutoJs6 未取得 "所有檔案存取權" 時, 不再只提示輸入檢查失敗, 而是跳出說明對話方塊, 點 "授權" 開啟系統授權頁面, 授權前不開始打包
* `最佳化` project.json 的 launchConfig.runOnBoot 為 true 時, 打包始終保留 RECEIVE_BOOT_COMPLETED 權限 (此前自訂的 permissions 未包含該權限時, 打包應用開機不執行且沒有提示); 未宣告該權限的打包應用, 設定頁中的 "開機時" 開關不可用並說明原因
* `最佳化` 範例程式碼中 "布局" 下 3 個專案的 project.json 改用規範鍵名 (如 "hideLogs": true 改為 "logsVisible": false, splashText 改為 slug), 並移除不起作用的 stableMode 與 scripts (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](http://issues.autojs6.com/598)_ _[`pr #599`](http://pr.autojs6.com/599)_
* `最佳化` 專案配置頁移除不起作用的 "穩定模式" 核取方塊 (by [X-SCI-TECH](https://github.com/X-SCI-TECH)) _[`issue #598`](http://issues.autojs6.com/598)_ _[`pr #599`](http://pr.autojs6.com/599)_
* `最佳化` 預設指令碼工作目錄 (如 /storage/emulated/0/Scripts) 在已取得儲存空間權限時自動建立 (啟動時, 授予權限後, 以及檔案管理器發現工作目錄缺失時), 不再顯示 "目錄不存在"; 未取得權限時檔案管理器說明所需權限並提供 "授予權限" 按鈕, 授權返回後自動建立目錄並顯示清單, 不再需要反覆開啟 "目錄存取權限" 對話方塊 (Android 11 及以上為所有檔案存取權, Android 10 及以下為儲存空間權限)
* `最佳化` 檔案管理器的 "目錄存取權限" 對話方塊改為帶圖示的選項清單, 每項附一行用途說明與狀態 (如目前, 已授權, 未授權, 未安裝 Shizuku, Shizuku 未執行, 未偵測到 Root), 目前的存取方式以醒目顯示, 無法使用的選項以灰色顯示且點選時說明原因; 目前目錄的路徑單獨一行, 點選即可複製
* `最佳化` 檔案管理器的路徑選單移除 "儲存空間" 與 "顯示設定" 標題, Android/data, Android/obb 與特權編輯備份收入預設收合的 "更多" (記住展開狀態, 展開時自動捲動到底部); "全部設定" 按鈕改為 "更多" 中的 "檔案管理器設定", 開啟設定頁後直接捲動到 "檔案管理器" 分類
* `最佳化` 檔案管理器的路徑選單按鈕改為兩列並精簡文字: 後退, 前進, 首頁, 上一層, 重新整理 平均分配於第一列, 複製路徑, 設為工作目錄, 收藏夾, 最近存取 分散排列於第二列, 文字最多顯示兩行
* `最佳化` 檔案管理器的路徑選單在開啟對話方塊或設定頁 (如存取方式, 副檔名, 欄數, 設為工作目錄, 特權編輯備份, 檔案管理器設定) 時保持開啟, 之後 "更多" 的展開狀態, 捲動位置與所在頁保持不變
* `最佳化` 檔案管理器頂部路徑列長按任一段即可複製從根目錄到該段的完整路徑
* `最佳化` 檔案管理器在寬螢幕裝置上分多欄顯示檔案清單 (清單寬度達到 600dp 時每 300dp 一欄, 最多 4 欄, 分類標題仍佔整列; 旋轉螢幕或分割畫面後自動調整欄數), 路徑選單寬度限制為 360dp 並顯示在路徑列末端
* `最佳化` 檔案管理器的 "編輯備份" 更名為 "特權編輯備份" 並說明用途 (用 Shizuku / Root 編輯前自動儲存的副本), 未取得 Shizuku 或 Root 授權時路徑選單中的該項以灰色顯示並註明原因; 備份對話方塊頂部顯示用途與目前的保留規則, 原有的 "保留規則", "清理過期備份" 與 "重新整理" 按鈕移到標題列右側的更多選單, 內文的邊距, 字級與行距與其他對話方塊一致
* `最佳化` 檔案管理器的檔案選單與資料夾選單精簡, "版本歷史", "傳送" 與 "用其他應用開啟" 移入末尾的 "更多" 子選單; 移除 "安裝 AutoJs4 Runtime" 選單項目 (可在外掛中心安裝)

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
* `新增` Rhino 引擎支援 class 語法, 包括欄位, 靜態塊, 私有成員及繼承 Error/Array/Map 等內建型別, 並可繼承 Java 類與介面 (參閱 專案文件 > [類語法](https://docs.autojs6.com/#/classSyntax))
* `新增` Rhino 引擎支援 async/await, 包括 async 函式, async 箭頭函式, async 方法, async 產生器及 for await (參閱 專案文件 > [async/await 與 continuation](https://docs.autojs6.com/#/asyncAwait))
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
* `新增` installer 模組, 用於安裝, 更新及解除安裝應用, 支援 Shizuku/Root/Dhizuku 靜默操作 (需要 3-Setup Installer 外掛) (參閱 專案文件 > [安裝器](https://docs.autojs6.com/#/installer))
* `新增` mail 模組, 用於郵件收發, 查詢, 附件下載及新郵件監聽 (需要 3-Stamp Mail 外掛) (參閱 專案文件 > [郵件](https://docs.autojs6.com/#/mail))
* `新增` epub 模組, 用於讀取電子書內容及開啟閱讀器 (需要 3-Folio EPUB 外掛) (參閱 專案文件 > [電子書](https://docs.autojs6.com/#/epub))
* `新增` gallery 模組, 用於選擇, 檢視, 編輯及轉換圖片 (需要 3-Maple Image 外掛) (參閱 專案文件 > [相簿](https://docs.autojs6.com/#/gallery))
* `新增` imgui 全域物件, 用於以 Dear ImGui 構建懸浮窗及全屏介面 (需要 ImGui 外掛)
* `新增` yolo 模組, 用於透過 YOLO 外掛進行目標檢測 (參閱 專案文件 > [YOLO](https://docs.autojs6.com/#/yolo))
* `新增` files.batchRename 方法, 用於按查詢與替換, 正規表示式, 計數器及日期等規則批次重新命名檔案, 支援預覽及撤銷 (需要 Batch Rename 外掛) (參閱 專案文件 > [檔案](https://docs.autojs6.com/#/files))
* `新增` plugins.tools 模組, 用於列出並呼叫外掛提供的工具 (需要提供工具的外掛) (參閱 專案文件 > [外掛](https://docs.autojs6.com/#/plugins))
* `新增` images.quantize/quantizeToFile 方法及 images.save 等方法的量化選項, 用於壓縮 PNG 影像 (需要 Image Quantization 外掛)
* `新增` flow 模組及 waitAsync 全域方法, 用於以鏈式寫法編排等待與操作, 支援分支, 迴圈, 超時, 重試及取消 (參閱 專案文件 > [流程](https://docs.autojs6.com/#/flow))
* `新增` smartClick/scrollUntil/typeInto/launchAndWait 等自動化方法及 waitForIdle/waitForToast 等等待方法, 用於控制元件點選, 滾動查詢, 文字輸入及應用切換 (支援 Flow 鏈式呼叫)
* `新增` select 方法支援字串選擇器語法, 可組合屬性, 正規表示式及布林條件
* `新增` UiObject 及控制元件集合增加 isStale/waitUntilGone/toJSON/first/last/clickEach 等方法, 用於節點狀態等待, 序列化及逐控制元件操作
* `新增` auto.findWindows/explain/dump 方法, 用於按條件獲取視窗, 診斷選擇器及匯出節點樹
* `新增` shell.spawn/shizuku.spawn 方法, 用於以程序執行命令並即時讀取輸出, 支援寫入輸入, 偽終端及結束程序 (adb 選項與 shizuku.spawn 需要 Shizuku, root 選項需要 Root 權限)
* `新增` Shell 構造器支援 { cmd, root, adb, pty, env, cwd } 選項物件, 並增加 $shell.setDefaultOptions/checkAccess 等方法 (相容 Auto.js Pro)
* `新增` settings 模組, 用於讀取, 修改及按分類匯出應用設定 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [設定](https://docs.autojs6.com/#/settings))
* `新增` work_manager 模組, 用於管理定時任務及廣播任務 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [Work Manager](https://docs.autojs6.com/#/workManager))
* `新增` power_manager 模組, 用於查詢及申請忽略電池最佳化 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [Power Manager](https://docs.autojs6.com/#/powerManager))
* `新增` memory 模組, 用於在指令碼中讀取 AutoJs6 的記憶體診斷資料, 如記憶體快照, 未被回收的指令碼執行時及 hprof 堆轉儲 (參閱 專案文件 > [記憶體](https://docs.autojs6.com/#/memory)) _[`issue #452`](http://issues.autojs6.com/452)_
* `新增` tts 模組, 用於文字轉語音 (參閱 專案文件 > [文字轉語音](https://docs.autojs6.com/#/tts))
* `新增` pangu 全域物件, 用於中西文混排的間距處理及檢查 (參閱 專案文件 > [文字間距](https://docs.autojs6.com/#/pangu))
* `新增` colors 模組增加 distance/blend/contrast/harmony 等方法及 colors.theme 物件, 用於顏色計算, 配色生成, OKLab/OKLCH 色彩空間轉換及修改應用主題色 (參閱 範例程式碼 > 影像與顏色)
* `新增` images.countPointsByColor/getMeanColor 方法, 用於統計匹配顏色的畫素數量及獲取平均顏色
* `新增` device.getMarketName 方法及 device.pageSize 屬性 (getter), 用於獲取裝置市場名稱及系統記憶體頁大小 _[`issue #513`](http://issues.autojs6.com/513)_
* `新增` console.setTimeVisible/setTimeFormat/setColorful/setAvoidStatusBar/setInputVisible 方法及對應的 console.build 選項參數
* `新增` runtime.loadAar/loadJarWithR8 方法, 用於動態載入 AAR 檔案及藉助 R8 Compiler 外掛載入 JAR 檔案 (後者為實驗性)
* `新增` UI 佈局支援工程 res 目錄中的字串, 顏色, 樣式及圖片等資源, 並可按夜間模式, 語言及螢幕方向等選擇對應的限定符目錄 (參閱 專案文件 > [使用者介面](https://docs.autojs6.com/#/ui))
* `新增` 原生 Android XML 佈局支援更多控制元件屬性, ConstraintLayout/CoordinatorLayout 佈局及 Material 元件 (參閱 專案文件 > [Android XML 屬性](https://docs.autojs6.com/#/uiAndroidAttributes))
* `新增` ui.useAndroidLayout 方法, 用於啟用 Android 原生布局控制元件支援
* `新增` UI 模式增加 globalconsole 控制元件, 用於顯示全域日誌; console 系列控制元件支援標題, 樣式及輸入欄設定
* `新增` UI 模式的事件監聽器支援掛起協程 (如 dialogs.confirm(...).await()), 需要指令碼專案啟用 continuation 特性 (參閱 專案文件 > [續體](https://docs.autojs6.com/#/continuation))
* `新增` sqlite 模組的資料庫回撥支援 onDowngrade 方法, 用於處理資料庫版本降級 (參閱 專案文件 > [SQLite](https://docs.autojs6.com/#/sqlite))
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
* `新增` 程式碼編輯器支援底部日誌面板, 並支援指令碼啟停及堆疊幀原始碼跳轉 (by [M17764017422](https://github.com/M17764017422)) _[`pr #502`](http://pr.autojs6.com/502)_
* `新增` 程式碼編輯器支援獨立設定頁面, 沉浸式全屏模式及檔案編碼轉換, 並透過資訊欄顯示游標位置及編碼
* `新增` 佈局分析增加搜尋欄及 "複製為選擇器" 功能, 支援節點樹儲存與離線分析, "生成程式碼" 支援更多等待方式, 動作及 Flow 風格
* `新增` 主題色支援自建顏色庫, 可新建, 克隆, 匯入/匯出顏色庫並管理其中的顏色
* `新增` 智慧顏色庫, 可按夜間模式, 時段, 日出日落及電量等狀態自動切換主題色, 內建 "跟隨桌布" 等預設
* `新增` 版本歷史支援版本預覽, 差異比較, 手動快照及版本固定, 回收站支援批次還原及內容預覽, 兩者均可設定保留策略
* `新增` 定時任務支援按月/按年/倒計時任務及重複結束條件 _[`issue #294`](http://issues.autojs6.com/294)_ _[`issue #537`](http://issues.autojs6.com/537)_
* `新增` 專案資料夾支援建立定時任務及廣播任務, 廣播任務增加 "郵件到達時" 型別 (需要 3-Stamp Mail 外掛)
* `新增` 主頁抽屜增加 "螢幕取色" 工具 (需要 3-Color Picker 外掛)
* `新增` 開發者選項增加 "記憶體診斷" 頁面, 用於檢視記憶體佔用及已結束但未被回收的指令碼, 支援匯出 hprof 堆轉儲 (入口: 開發者選項 > 記憶體診斷)
* `新增` 開發者選項支援檢視行程退出記錄 (Android 11+), 並增加 "允許 Node.js 指令碼使用 Inspector" 開關, 用於斷點除錯 Node.js 指令碼
* `新增` 程式碼生成模型管理頁, 支援本地匯入, 按需下載, 多版本管理及官方模型更新 (入口: 設定頁面 > 無障礙服務 > 程式碼生成模型)
* `新增` 打包應用支援 Node.js 專案及指令碼, 執行時需要 Node.js Runtime 外掛
* `新增` 打包應用支援在構建時編譯 TypeScript 專案, 並可加密編譯產物
* `新增` 打包應用配置支援顯示或隱藏日誌及設定啟動器快捷方式 _[`issue #550`](http://issues.autojs6.com/550)_
* `新增` VSCode 外掛連線支援二維碼掃描, 配對確認及區域網發現 (需要 VSCode 外掛 1.1.0+)
* `新增` VSCode 外掛支援遠端檔案管理及裝置指令碼執行 (需要 VSCode 外掛 1.1.0+)
* `新增` 客戶端模式及服務端模式增加連線管理器, 客戶端模式支援意外斷開後自動重連
* `修復` 指令碼結束後或部分頁面關閉後佔用的記憶體未被釋放, 反覆執行時記憶體佔用持續增長的問題 (如使用 threads.start, 定時器, WebSocket, webview 控制元件或 runtime.loadDex 的指令碼) _[`issue #548`](http://issues.autojs6.com/548)_
* `修復` AutoJs6 及打包應用遇到較新版本寫入的資料 (如降級安裝後) 時啟動即崩潰, 或版本歷史及回收站等資料無法開啟的問題
* `修復` Android 14+ 申請螢幕捕獲權限時可能因前臺服務啟動異常導致應用崩潰的問題 _[`issue #516`](http://issues.autojs6.com/516)_
* `修復` Android 14+ 螢幕旋轉或畫面靜止後 images.captureScreen 方法丟擲 SecurityException 異常的問題
* `修復` 多執行緒或跨檔案重複呼叫 OCR 時可能反覆申請螢幕捕獲權限的問題 _[`issue #551`](http://issues.autojs6.com/551)_
* `修復` Paddle OCR 外掛服務斷開後無法恢復或未執行時無法自動喚醒的問題 _[`issue #515`](http://issues.autojs6.com/515)_ _[`issue #525`](http://issues.autojs6.com/525)_ _[`issue #517`](http://issues.autojs6.com/517)_
* `修復` 部分系統 (如 ColorOS) 上外掛未執行時無法連線, 需在外掛中心手動啟用的問題
* `修復` 打包應用依次使用 Paddle OCR 和 Rapid OCR 時可能崩潰, 以及同時勾選多個版本的 Paddle OCR 外掛時 OCR 不可用的問題
* `修復` app.isInstalled/kill 等方法無法正常使用包名參數的問題 _[`issue #495`](http://issues.autojs6.com/495)_
* `修復` dialogs.multiChoice 方法返回的多選結果被錯誤轉換為字串的問題 _[`issue #518`](http://issues.autojs6.com/518)_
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
* `修復` 無障礙服務在連續執行 back 等操作時可能意外中斷的問題 _[`issue #527`](http://issues.autojs6.com/527)_
* `修復` automator 全域操作首次呼叫時可能出現空指標異常, 以及手勢縱座標縮放錯誤的問題
* `修復` 通知觀察器將系統通知誤報為訊息浮動框並遺漏通知事件的問題
* `修復` currentPackage/currentActivity 可能返回已關閉視窗 (如系統介面或桌面) 的包名及 Activity 的問題 (by [DeanTMaxim](https://github.com/DeanTMaxim)) _[`issue #570`](http://issues.autojs6.com/570)_ _[`pr #571`](http://pr.autojs6.com/571)_
* `修復` images 部分方法可能提前回收影像, 洩漏原生記憶體或因錯誤引數導致應用崩潰的問題
* `修復` images.findImage/matchTemplate/matchFeatures 的匹配結果, 座標精度及排序異常, 以及 images.invert/clip 等方法的處理結果錯誤
* `修復` colors.isSimilar/images.detectColor 的 hs 演算法結果錯誤, 以及 colors.rgb/rgba 無法正確處理小數或百分比分量的問題
* `修復` 透過外部 URI, 後臺或 Tasker 執行指令碼時丟失原始路徑, 副檔名或無法執行的問題 _[`issue #545`](http://issues.autojs6.com/545)_ _[`issue #501`](http://issues.autojs6.com/501)_
* `修復` 缺少 /sdcard 連結的裝置 (如 Fire OS) 上透過意圖以 /sdcard 路徑啟動指令碼時找不到檔案的問題 (by [djbclark](https://github.com/djbclark)) _[`pr #558`](http://pr.autojs6.com/558)_
* `修復` auto 檔案透過檔案管理器, 定時任務或外部意圖執行時被當作 JavaScript 指令碼執行的問題
* `修復` 指令碼專案未按 project.json 指定入口執行, 以及帶 BOM 的指令碼未按實際編碼讀取的問題
* `修復` 外部 URI 匯入可能因檔案名處理不當寫入目標目錄之外或覆蓋同名檔案的問題
* `修復` 檔案管理器將讀取失敗顯示為空目錄, 返回頁面時閃動或重置滾動位置, 以及條目持續顯示灰色背景的問題
* `修復` 版本歷史及回收站還原時可能丟失原有內容, 檔案移動後版本歷史未跟隨, 以及多使用者環境下無法存取的問題
* `修復` 程式碼編輯器在頁面重建後可能丟失游標, 選區或未儲存內容, 以及軟鍵盤遮擋內容區域的問題
* `修復` 主頁抽屜在窄屏下控制元件裁切, 以及主頁關閉或多指觸控時可能導致應用崩潰的問題
* `修復` 主頁抽屜 "前臺時保持螢幕常亮" 的已存設定值無效時可能導致主頁崩潰的問題 (by [djbclark](https://github.com/djbclark)) _[`pr #557`](http://pr.autojs6.com/557)_
* `修復` 浮動按鈕選單顯示的最近應用包名及 Activity 資訊異常 _[`issue #529`](http://issues.autojs6.com/529)_
* `修復` 浮動按鈕 "執行指令碼" 對話方塊最小化後可能無法還原的問題 (試修) _[`issue #500`](http://issues.autojs6.com/500)_
* `修復` 外掛中心重新整理時可能丟失已安裝外掛, 顯示空白列表或安裝錯誤變體 (如 x86 裝置誤選 x86_64 安裝包) 的問題
* `修復` 外掛授權或暫時無法連線後無法完成啟用, 以及關閉 Offline Docs 外掛後無法再次啟用的問題
* `修復` AutoJs6 更新後首次使用 Shizuku 相關功能時報告無法使用 Shizuku 服務的問題
* `修復` AutoJs6 被強制停止後, 經 Shizuku 啟動的命令 (如音量鍵監聽) 仍在後臺執行並逐次累積的問題 _[`issue #474`](http://issues.autojs6.com/474)_
* `修復` 僅具備 Shizuku 權限時 RootAutomator 建立失敗, 以及錄製指令碼結束後輸入事件監聽程序未退出的問題
* `修復` 設定頁面 "使用 '音量加' 鍵控制指令碼執行" 開關開啟後需重啟應用才能生效的問題
* `修復` APK 打包取消時誤報構建失敗, 以及簽名證書校驗和 Android 9-11 簽名識別異常的問題
* `修復` 打包應用缺少執行時元件時 shell 原生庫可能缺失導致崩潰, 以及打包的 UI 指令碼啟動時偶發空白頁面後退出的問題
* `修復` 後臺安裝 APK 時無法繼續確認安裝的問題
* `修復` VSCode 外掛儲存專案時已刪除檔案仍殘留在裝置中的問題 _[`vscode-ext issue #29`](http://vscext-project.autojs6.com/issues/29)_
* `修復` VSCode 外掛接收專案歸檔時可能因日誌處理導致記憶體不足的問題 _[`issue #523`](http://issues.autojs6.com/523)_
* `修復` VSCode 外掛的失效連線阻塞日誌傳送, 導致新連線無法接收日誌的問題 _[`issue #385`](http://issues.autojs6.com/385)_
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
* `最佳化` 移除內建的 com.stardust 相容類副本, 以 com.stardust 字首引用的類名改為對映到 AutoJs6 的同名實現 (參閱 專案文件 > [AutoJs4 執行時](https://docs.autojs6.com/#/autojs4Runtime))
* `最佳化` 檔案日誌改用內建實現, 保留已文件化的配置選項及常用 PatternLayout 格式, 其他 Log4j API 不再提供
* `最佳化` ocr 模組預設按 ML Kit/Paddle/Rapid 順序自動選擇已安裝的引擎, Paddle 引擎支援按語種 (profile) 選擇外掛及 useCls 文字方向分類選項引數
* `最佳化` pinyin/pinyin4j/opencc 模組支援自定義讀音詞典, 多種羅馬字方案, 批次轉換及鏈式轉換
* `最佳化` images.matchTemplate/matchFeatures 等方法支援更多引數, 多點找色, 範本匹配及特徵匹配提升執行效率與結果準確性
* `最佳化` images.captureScreen 方法在畫面靜止時及時重新整理取幀, images.requestScreenCapture 方法只申請共享整個螢幕, 避免 Android 14+ 選擇單個應用後截圖與座標不對應
* `最佳化` runtime.loadJar 方法支援藉助 DEX Compiler 外掛載入 JAR 檔案 (實驗性, 預設關閉)
* `最佳化` KeyCode 方法提升引數相容性並支援使用 Shizuku 權限傳送鍵碼指令 _[`issue #492`](http://issues.autojs6.com/492)_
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
* `最佳化` VSCode 外掛連線增加心跳檢測及資料長度校驗 _[`issue #333`](http://issues.autojs6.com/333)_ _[`issue #523`](http://issues.autojs6.com/523)_
* `最佳化` VSCode 外掛儲存檔案時支援按相對目錄結構儲存到工作目錄 _[`vscode-ext issue #37`](http://vscext-project.autojs6.com/issues/37)_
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
* `新增` cvt 模組, 用於資料單位轉換 (參閱 專案文件 > [單位轉換](https://docs.autojs6.com/#/cvt))
* `新增` cvt.bytes 方法, 用於位元組資料單位轉換 (參閱 專案文件 > [單位轉換](https://docs.autojs6.com/#/cvt))
* `新增` fmt 模組, 用於資料格式化 (參閱 專案文件 > [格式化](https://docs.autojs6.com/#/fmt))
* `新增` fmt.bytes 方法, 用於位元組資料格式化 (參閱 專案文件 > [格式化](https://docs.autojs6.com/#/fmt))
* `新增` zip 模組, 用於檔案壓縮與解壓縮操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [Zip](https://docs.autojs6.com/#/zip))
* `新增` mediainfo 模組, 用於檢視媒體檔案的詳細資訊 (參閱 專案文件 > [媒體資訊](https://docs.autojs6.com/#/mediainfo))
* `新增` s13n.bytes 方法, 用於標準化位元組資料 (參閱 專案文件 > [標準化](https://docs.autojs6.com/#/s13n))
* `新增` app.isDualInstalled 方法, 用於檢測雙開應用是否已安裝 (需要 Shizuku 或 Root 權限) _[`issue #450`](http://issues.autojs6.com/450)_
* `新增` device.getSharedDeviceId 方法, 用於跨應用獲取統一共享裝置 ID _[`issue #455`](http://issues.autojs6.com/455)_
* `新增` device.setPointerLocation 等 Toggleable 系列方法, 用於設定或獲取指標位置系統設定項 _[`issue #381`](http://issues.autojs6.com/381)_
* `新增` dialogs.build 方法支援 textAllCaps/(positive/negative/neutral)TextAllCaps 選項參數, 用於控制按鈕文字是否全部大寫
* `新增` images.loadAsync 方法, 用於非同步獲取網路影像資源 _[`issue #327`](http://issues.autojs6.com/327)_
* `新增` ui.getNavigationBarHeight 方法/navigationBarHeight 屬性 (getter), 用於獲取導航欄高度 _[`issue #456`](http://issues.autojs6.com/456)_
* `新增` ui.getVisible(Status/Navigation)BarHeight 方法/visible(Status/Navigation)BarHeight 屬性 (getter), 用於獲取狀態列或導航欄的可見高度 _[`issue #456`](http://issues.autojs6.com/456)_
* `新增` http.put/del(ete)/head 方法, 用於傳送不同型別的 HTTP 請求
* `新增` http.getAsync/postAsync/requestAsync 等方法, 用於非同步傳送網路請求 _[`issue #423`](http://issues.autojs6.com/423)_
* `新增` http 模組請求相關方法獲取的 body 物件增加 stream/saveToFile/close 等方法 _[`issue #452`](http://issues.autojs6.com/452)_
* `新增` http 模組請求相關方法支援快取控制選項參數 (cacheBody/bodyCacheThresholdBytes)
* `新增` http 模組請求相關方法支援不安全選項參數 (isInsecure/insecure), 用於忽略證書相關異常 _[`issue #417`](http://issues.autojs6.com/417)_
* `新增` http 模組請求相關方法支援 options.client 選項, 用於配置 OkHttpClient.Builder (如 followRedirects 等) _[`issue #454`](http://issues.autojs6.com/454)_
* `新增` auto.state 屬性 (getter) 及 shizuku.state 屬性 (getter), 用於獲取無障礙服務狀態及 Shizuku 服務狀態
* `新增` UiObject#isShifted 方法, 用於檢測控制元件位置變化 _[`issue #469`](http://issues.autojs6.com/469)_
* `新增` UiObject#snapshot 方法, 用於捕獲控制元件目前狀態 _[`issue #469`](http://issues.autojs6.com/469)_
* `新增` 等價系列選擇器 (UiSelector#id/text/...) 及包含系列選擇器 (UiSelector#xxxContains) 支援正規表示式參數
* `新增` 選擇器的正規表示式參數支援使用標誌 (i, m, s, u)
* `新增` runtime.(set/is)JavaPrimitiveWrap 方法, 用於設定或獲取 Java 原始型別包裝策略 _[`issue #435`](http://issues.autojs6.com/435)_
* `新增` autojs.restart/exit 方法, 用於重啟或退出 AutoJs6, 並支援重啟後執行指定指令碼 _[`issue #460`](http://issues.autojs6.com/460)_
* `新增` engines.myEngine().getStartTime() 方法, 用於獲取指令碼引擎啟動時間戳 _[`issue #449`](http://issues.autojs6.com/449)_
* `新增` crash 全域方法, 用於測試崩潰報告頁面
* `新增` structuredClone 全域方法, 用於深複製 JavaScript 物件 (參閱 [MDN](https://developer.mozilla.org/zh-CN/docs/Web/API/Window/structuredClone))
* `新增` 正規表示式支援後瞻斷言語法 _[`issue #464`](http://issues.autojs6.com/464)_
* `新增` 檔案管理器增加 "移動到" 及 "複製到" 選單項, 支援操作中止及進度狀態顯示
* `新增` 主頁抽屜增加 "指標位置" 工具
* `新增` 主頁抽屜增加 "所有檔案管理權限" 開關
* `新增` 主頁抽屜增加 "後臺彈出介面" 開關 (針對小米/Vivo 裝置)
* `新增` 設定頁面增加 "Java 原始型別包裝" 設定選項 _[`issue #435`](http://issues.autojs6.com/435)_
* `新增` 設定頁面增加 "定時任務排程引擎" 設定選項, 支援 AlarmManager/WorkManager/JobScheduler _[`issue #457`](http://issues.autojs6.com/457)_ _[`issue #434`](http://issues.autojs6.com/434)_ _[`issue #449`](http://issues.autojs6.com/449)_ _[`issue #388`](http://issues.autojs6.com/388)_ _[`issue #378`](http://issues.autojs6.com/378)_ _[`issue #163`](http://issues.autojs6.com/163)_ _[`issue #53`](http://issues.autojs6.com/53)_ _[`issue #21`](http://issues.autojs6.com/21)_
* `新增` 設定頁面增加 "應用啟動器圖示" 設定選項, 支援自適應圖示/透明背景圖示 _[`issue #405`](http://issues.autojs6.com/405)_
* `新增` 設定頁面增加 "重啟策略" 設定選項, 用於配置主頁抽屜重啟按鈕是否使用快速重啟
* `新增` 設定頁面增加 "螢幕捕獲權限申請延遲" 設定選項, 用於避免權限申請視窗遮擋螢幕
* `新增` 打包應用支援開機自啟動並在配置頁面增加開關配置
* `新增` 打包應用支援應用快捷方式 (日誌頁面/設定頁面)
* `新增` 打包應用配置頁面增加撤銷/重做/儲存按鈕
* `新增` 打包應用配置頁面支援配置的建立/修改/刪除/匯入/匯出 _[`issue #483`](http://issues.autojs6.com/483)_
* `新增` Scrapers 工具 (run-scrapers.mjs), 用於自動更新 Gradle 構建資料及 README 通用資料與模板
* `新增` Gradle Wrapper 切換工具 (gradle-wrapper-switcher), 用於切換本地 Gradle 主版本 (如 Gradle 8.x 與 Gradle 9.x)
* `修復` notice 方法參數數量及型別限制錯誤 _[`issue #462`](http://issues.autojs6.com/462)_
* `修復` ui.R 屬性 (getter) 無法正常使用的問題
* `修復` ui.post 方法回呼參數中產生異常時可能靜默失敗的問題
* `修復` isJavaClass/isJavaPackage 等全域方法無效的問題
* `修復` timers.keepAlive 方法 timeout 參數功能無效的問題
* `修復` floaty.window/rawWindow 方法無法接受字串參數的問題 _[`issue #467`](http://issues.autojs6.com/467)_
* `修復` floaty.rawWindow 因傳入錯誤的上下文導致部分控制元件顯示異常的問題
* `修復` util.isString 方法無效的問題
* `修復` util.class[Name]/getClass[Name] 可能返回錯誤結果的問題
* `修復` util.java.array 無法正常使用 Boolean 等型別參數的問題
* `修復` threads.disposable() 返回的物件在存取資料時可能被意外裝箱的問題 _[`issue #435`](http://issues.autojs6.com/435)_
* `修復` console.build 方法多次呼叫時, 日誌浮動視窗樣式選項未能正常重置的問題
* `修復` console.build 方法的 (title/content)BackgroundColor 選項導致透明度或著色選項被覆蓋的問題 _[`issue #458`](http://issues.autojs6.com/458)_
* `修復` 服務端模式連線時, 旋轉螢幕及切換語言等觸發 Activity 重建的操作導致 VSCode 控制檯無法輸出日誌的問題 _[`issue #385`](http://issues.autojs6.com/385)_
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
* `修復` images.captureScreen 方法獲取的截圖可能存在方向錯誤或黑邊填充的問題 _[`issue #337`](http://issues.autojs6.com/337)_
* `修復` images 部分方法使用區域參數時 1 被誤解析為百分比的問題
* `修復` images 部分相關方法出現異常時 oneShot 標記功能失效的問題 _[`issue #372`](http://issues.autojs6.com/372)_
* `修復` images 部分相關方法可能引發記憶體洩漏的問題 _[`issue #372`](http://issues.autojs6.com/372)_
* `修復` images.save 及 ImageWrapper#saveTo 方法傳入路徑不存在時無法正常寫入檔案的問題
* `修復` ImageWrapper#recycle 方法回收影像資源功能失效的問題
* `修復` ocr 部分多載方法可能無法正常使用的問題
* `修復` ocr.detect 方法獲得的結果可能與 ocr.mode 不匹配的問題 _[`issue #468`](http://issues.autojs6.com/468)_
* `修復` 部分裝置無法正常初始化 ML Kit OCR 的問題 (試修) _[`issue #8`](http://issues.autojs6.com/8#issuecomment-3117061768)_
* `修復` auto.registerEvent 註冊的無障礙服務事件會被其他指令碼誤清理的問題 _[`issue #466`](http://issues.autojs6.com/466)_ _[`issue #343`](http://issues.autojs6.com/343#issuecomment-3263953918)_
* `修復` Android 10 UiObject#child 方法可能出現 ArrayIndexOutOfBoundsException 異常的問題 _[`issue #416`](http://issues.autojs6.com/416)_
* `修復` 內建模組方法呼叫時 Rhino 上下文可能不一致的問題
* `修復` 指令碼建立大量浮動視窗後, 指令碼退出時可能出現視窗殘留的問題
* `修復` 執行專案時 project.json 配置參數可能無法正常解析的問題
* `修復` 專案打包時 project.json 的 excludedDirs 配置參數將導致配置檔案解析失敗的問題 _[`issue #428`](http://issues.autojs6.com/428)_
* `修復` 打包應用無法正常使用 Paddle OCR 與 Rapid OCR 功能的問題
* `修復` 打包應用配置檔案 project.json 中的 key 值可能被意外修改的問題
* `修復` 打包應用配置頁面滑動 "需要的權限" 列表時可能出現核取方塊圖示閃爍的問題
* `修復` Android 7.x 可能無法正常使用打包功能的問題
* `修復` 指令碼專案配置檔案儲存時原始鍵名可能會被修改的問題
* `修復` 指令碼專案配置檔案中構建版本號或構建時間出現較大數字時可能導致應用崩潰的問題
* `修復` 頻繁獲取或重建 ImageReader 時可能因緩衝區暫無可用幀導致應用崩潰的問題
* `修復` 輸入事件觀察器 InputEventObserver 可能導致應用啟動時明顯示卡頓的問題
* `修復` Shizuku 使用者服務行程未能正常結束導致行程堆積的問題 _[`issue #474`](http://issues.autojs6.com/474)_
* `修復` 發行歷史頁面部分系統因字型差別導致統計資料顯示不完整的問題
* `修復` 部分裝置無法正常觸發檔案管理器功能按鈕點選事件的問題 (試修) _[`issue #465`](http://issues.autojs6.com/465)_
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
* `修復` ErrorDialogActivity 可能無法正常啟動或短時間自動消失的問題 _[`issue #479`](http://issues.autojs6.com/479)_ _[`issue #471`](http://issues.autojs6.com/471)_ _[`issue #414`](http://issues.autojs6.com/414)_ _[`issue #340`](http://issues.autojs6.com/340#issuecomment-2973485826)_
* `修復` Canvas 建構函式可接受的參數型別錯誤 _[`issue #402`](http://issues.autojs6.com/402)_
* `修復` 崩潰報告頁面複製詳細資訊功能失效的問題
* `修復` Android 16+ 自定義返回邏輯失效導致返回功能異常的問題
* `修復` 任務面板列表項頻繁變動時可能導致應用崩潰的問題
* `修復` 使用 "三按鈕" 手勢導航時導航欄前景色可能與夜間模式關聯異常的問題
* `修復` APK 檔案型別資訊對話方塊可能無法獲取應用名稱及 SDK 資訊的問題
* `修復` 客戶端模式連線後, 短時間斷開連線並再次連線時, 出現握手超時且難以再次建立連線的問題
* `修復` 客戶端模式連線時, 旋轉螢幕及切換語言等觸發 Activity 重建的操作導致 AutoJs6 總是重建連線的問題
* `修復` 連線 VSCode 外掛時, 多種方式同時連線可能導致日誌列印數量成倍增加的問題
* `修復` 佈局分析頁面生成程式碼時對於集合控制元件可能生成失敗的問題 (試修) _[`issue #328`](http://issues.autojs6.com/328)_
* `修復` 設定頁面 "使用 '音量減' 鍵控制錄製" 開關功能失效的問題 _[`issue #480`](http://issues.autojs6.com/480)_
* `修復` 小米裝置 "顯示在其他應用上層" 開關可能跳轉到錯誤設定頁面的問題
* `修復` 錄製指令碼生成的程式碼檔案可能出現座標數值與螢幕實際畫素值不匹配的問題 _[`issue #480`](http://issues.autojs6.com/480)_
* `修復` 錄製指令碼生成的程式碼檔案首個行為 (如點選或滑動等) 總是被忽略的問題
* `修復` 浮動按鈕 "執行指令碼" 對話方塊後臺操作檔案時可能導致應用崩潰的問題
* `修復` 主頁活動頁面生命週期結束後重新進入主頁時, 浮動按鈕狀態可能被重置的問題
* `修復` 檢查更新中止下載過程後, 網路資料包依然持續後臺獲取的問題 (試修)
* `修復` 構建工具啟用 isCleanup[Paddle/Rapid]Ocr 配置選項時無法正常完成 Rebuild Project 任務的問題
* `最佳化` 外掛化 Paddle OCR (PP-OCRv3) 相關功能 _[`issue #334`](http://issues.autojs6.com/334)_ _[`issue #331`](http://issues.autojs6.com/331)_ _[`issue #325`](http://issues.autojs6.com/325)_
* `最佳化` runtime.loadJar 方法增強相容性 (by [LYS86](https://github.com/LYS86)) _[`pr #475`](http://pr.autojs6.com/475)_
* `最佳化` ui.getStatusBarHeight 方法/statusBarHeight 屬性 (getter) 增強一定程度的相容性
* `最佳化` console.log 等方法列印全域物件 (images, app, ocr 等) 時支援顯示詳細資訊
* `最佳化` 控制檯相關方法列印巨型資料時根據上限適當省略部分內容以降低列印耗時
* `最佳化` 控制檯浮動視窗倒計時起始值由 6 秒增加到 9 秒
* `最佳化` 控制檯浮動視窗內部實現進行無鎖化及佇列化處理以提升其參數設定效率與成功率
* `最佳化` 控制檯浮動視窗背景色彩行為相關 API (透明度/著色/基色) 更符合安卓設計規範 _[`issue #458`](http://issues.autojs6.com/458)_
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
* `最佳化` 打包應用配置頁面預設勾選必要權限 (WAKE_LOCK/INTERNET/WRITE_EXTERNAL_STORAGE/...) _[`issue #397`](http://issues.autojs6.com/397)_
* `最佳化` 打包應用配置頁面支援更多選項的讀取及配置 (啟動時顯示日誌/啟動時顯示啟動頁/啟動頁標語文字/...)
* `最佳化` 打包應用設定頁面增加前臺服務開關 _[`issue #406`](http://issues.autojs6.com/406)_
* `最佳化` 指令碼專案配置檔案儲存時增加鍵名衝突檢測機制防止鍵名歧義
* `最佳化` 崩潰報告頁面支援雙指縮放調整字型大小並新增常用功能按鈕
* `最佳化` 應用啟動器圖示支援自適應圖示特性 _[`issue #405`](http://issues.autojs6.com/405)_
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
* `最佳化` 支援使用 Shizuku 權限錄製指令碼及錄製回放 (回放流暢度受一定影響) _[`issue #320`](http://issues.autojs6.com/320)_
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
* `修復` Android 15 部分頁面狀態列背景著色區域不完整的問題 _[`issue #398`](http://issues.autojs6.com/398)_
* `修復` 程式碼編輯器可能使用置信度不足的編碼寫入檔案導致內容解碼異常的問題 (試修)
* `最佳化` 關於應用與開發者頁面提升佈局適配性並移除不必要的佈局分類
* `最佳化` README.md 專案編譯構建小節增加設定頁面的定位方式 _[`issue #404`](http://issues.autojs6.com/404)_
* `依賴` 附加 AndroidX ConstraintLayout 版本 2.2.1

# v6.6.3

###### 2025/05/27

* `新增` 發行歷史功能, 支援檢視多語言發行記錄及統計資料
* `新增` timers.keepAlive 方法 (已全域化), 用於保持指令碼活躍狀態
* `新增` engines.on('start/stop/error', callback) 等事件監聽方法, 用於監聽指令碼引擎全域事件
* `新增` images.detectMultiColors 方法, 用於多點顏色校驗 _[`issue #374`](http://issues.autojs6.com/374)_
* `新增` images.matchFeatures/detectAndComputeFeatures 方法, 支援全解析度找圖 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) _[`issue #366`](http://issues.autojs6.com/366)_
* `新增` images.compressToBytes 方法, 用於壓縮影像並生成位元組陣列
* `新增` images.downsample 方法, 用於影像降取樣並返回新的 ImageWrapper 物件
* `新增` ui.keepScreenOn 方法, 用於 UI 頁面獲取焦點時保持裝置螢幕常亮
* `新增` ui.root 屬性 (getter), 用於獲取 UI 頁面佈局的 "視窗內容根容器" 節點
* `新增` webview 元素支援基於 JsBridge 的 Web 頁面佈局 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 範例程式碼 > 佈局 > 可互動 HTML/Vue2 + Vant (SFC)) _[`issue #281`](http://issues.autojs6.com/281)_
* `新增` 佈局分析支援控制元件隱藏 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #371`](http://pr.autojs6.com/371)_ _[`issue #355`](http://issues.autojs6.com/355)_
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
* `修復` dialogs 模組無法正常使用 customView 屬性的問題 _[`issue #364`](http://issues.autojs6.com/364)_
* `修復` dialogs.input 方法的表示式參數可能無法獲得執行結果的問題
* `修復` 使用 JavaAdapter 時導致 ClassLoader 呼叫棧溢位的問題 _[`issue #376`](http://issues.autojs6.com/376)_
* `修復` console.setContentTextColor 方法導致日誌字型顏色丟失預設值的問題 _[`issue #346`](http://issues.autojs6.com/346)_
* `修復` console.setContentBackgroundColor 方法無法接受顏色名稱參數的問題 _[`issue #384`](http://issues.autojs6.com/384)_
* `修復` images.compress 方法實現原理由畫素降取樣修正為編碼品質變化
* `修復` images.resize 方法無法正常使用的問題
* `修復` engines.all 方法可能觸發 ConcurrentModificationException 的問題 _[`issue #394`](http://issues.autojs6.com/394)_
* `修復` README.md 中部分語言日期格式不正確的問題
* `修復` Gradle 構建指令碼可能因獲取到無效庫檔案檔案長度而導致構建失敗的問題 _[`issue #389`](http://issues.autojs6.com/389)_
* `最佳化` 佈局分析選單新增漸變分隔線實現一定程度的功能分組
* `最佳化` 指令碼專案配置檔案 project.json 支援 permissions 選項 (by [wirsnow](https://github.com/wirsnow)) _[`pr #391`](http://pr.autojs6.com/391)_ _[`issue #362`](http://issues.autojs6.com/362)_
* `最佳化` 打包單檔案時自動讀取並勾選已安裝應用的宣告權限 _[`issue #362`](http://issues.autojs6.com/362)_
* `最佳化` 主題色擴充適配範圍並支援更多控制元件型別
* `最佳化` 主頁抽屜在橫向螢幕或超寬螢幕的寬度適應性
* `最佳化` 關於應用與開發者頁面增加水平佈局及小屏佈局適配
* `最佳化` 設定頁面對話方塊相關設定支援 "使用預設值" 選單選項
* `最佳化` 檔案管理器浮動按鈕展開後點選其他區域可自動隱藏
* `最佳化` 使用非同步載入方式一定程度提升檔案管理器列表滑動流暢性
* `最佳化` 程式碼編輯器格式化程式碼支援 `??`, `?.`, `??=` 等運算子
* `最佳化` 程式碼編輯器支援 GB18030, UTF-16 (LE/BE) 及 Shift_JIS 等編碼的檔案讀寫
* `最佳化` 程式碼編輯器支援顯示檔案詳細資訊 (路徑/編碼/換行符/位元組及字元總數等) _[`issue #395`](http://issues.autojs6.com/395)_
* `最佳化` 意圖相關操作 (編輯/檢視/安裝/傳送/播放等) 增加操作異常提示
* `最佳化` webview 元素的 url 屬性支援相對路徑
* `最佳化` ImageWrapper#saveTo 方法的路徑參數支援相對路徑
* `最佳化` images.save 方法使用 quality 參數時支援 png 格式的檔案體積壓縮 _[`issue #367`](http://issues.autojs6.com/367)_
* `最佳化` 已忽略更新記錄及客戶端模式連線地址記錄支援清空操作
* `最佳化` 版本更新資訊支援多語言顯示 (與目前顯示語言同步)
* `最佳化` 指令碼異常訊息在控制檯的顯示內容與格式
* `最佳化` 範例程式碼支援將資料夾重置為初始內容
* `最佳化` APK 檔案簽名資訊提升檢測效率
* `最佳化` APK 檔案型別資訊及媒體檔案型別資訊最佳化對話方塊顯示效率及資訊展示邏輯
* `最佳化` Gradle 構建指令碼提升版本自適應能力 _[`discussion #369`](http://discussions.autojs6.com/369)_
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
* `新增` ui.statusBarHeight 屬性 (getter), 用於獲取狀態列高度 _[`issue #357`](http://issues.autojs6.com/357)_
* `新增` images.flip 方法, 用於影像翻轉 _[`issue #349`](http://issues.autojs6.com/349)_
* `新增` 設定頁面增加 "副檔名" 設定選項
* `新增` 主題色設定頁面支援分組, 定位, 搜尋, 歷史記錄及調色盤增強功能
* `修復` Android 15 狀態列背景顏色與主題色不一致的問題
* `修復` plugins.load 方法無法正常載入外掛的問題 _[`issue #290`](http://issues.autojs6.com/290)_
* `修復` dx 庫在 Android 7.x 無法正常使用的問題 _[`issue #293`](http://issues.autojs6.com/293)_
* `修復` ScriptRuntime 使用 require 引用內建模組時可能出現的同步狀態異常 (試修) _[`issue #298`](http://issues.autojs6.com/298)_
* `修復` notice 模組缺失 getBuilder 等擴充方法的問題 _[`issue #301`](http://issues.autojs6.com/301)_
* `修復` shizuku/shell 等方法無法接受字串參數的問題 _[`issue #310`](http://issues.autojs6.com/310)_
* `修復` colors.pixel 方法無法接受單通道影像參數的問題 _[`issue #350`](http://issues.autojs6.com/350)_
* `修復` engines.execScript/execScriptFile 等方法執行指令碼時預設工作路徑異常 _[`issue #358`](http://issues.autojs6.com/358)_ _[`issue #340`](http://issues.autojs6.com/340)_ _[`issue #339`](http://issues.autojs6.com/339)_
* `修復` floaty.window/floaty.rawWindow 無法在子執行緒執行的問題
* `修復` floaty.getClip 可能無法正常獲取剪貼簿內容的問題 _[`issue #341`](http://issues.autojs6.com/341)_
* `修復` ui.inflate 回傳值丟失 attr/on/click 等原型方法的問題
* `修復` 使用 XML 語法將 JavaScript 表示式作為屬性值時, 其作用域上下文繫結錯誤的問題 _[`issue #319`](http://issues.autojs6.com/319)_
* `修復` 部分方法呼叫出現異常時無法被 try/catch 塊捕獲的問題 _[`issue #345`](http://issues.autojs6.com/345)_
* `修復` 佈局分析頁面生成程式碼時可能導致應用崩潰的問題 _[`issue #288`](http://issues.autojs6.com/288)_
* `修復` 打包應用無法正常使用 shizuku 模組的問題 _[`issue #227`](http://issues.autojs6.com/227)_ _[`issue #231`](http://issues.autojs6.com/231)_ _[`issue #284`](http://issues.autojs6.com/284)_ _[`issue #287`](http://issues.autojs6.com/287)_ _[`issue #304`](http://issues.autojs6.com/304)_
* `修復` 程式碼編輯器跳轉到行尾時可能跳轉到下一行起始位置的問題
* `修復` 設定頁面連續快速點選對話方塊型別專案時可能導致應用崩潰的問題
* `最佳化` 精簡打包應用模板 APK 檔案大小
* `最佳化` 應用 (以及打包應用) 支援更多權限 _[`issue #338`](http://issues.autojs6.com/338)_
* `最佳化` 打包應用配置頁面支援 Pinyin 庫選項
* `最佳化` 打包應用主活動頁面最佳化狀態列背景及文字顏色
* `最佳化` 打包應用設定頁面增加訪問所有檔案和傳送通知等特殊權限開關 _[`issue #354`](http://issues.autojs6.com/354)_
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
* `最佳化` 指令碼專案配置檔案 project.json 支援更多打包選項 _[`issue #305`](http://issues.autojs6.com/305)_ _[`issue #306`](http://issues.autojs6.com/306)_
* `最佳化` 指令碼專案配置檔案 project.json 支援選項名稱寬鬆匹配及別名相容
* `最佳化` APK 檔案型別資訊對話方塊增加檔案大小與簽名方案資訊
* `最佳化` APK 檔案型別資訊對話方塊增加點選監聽器支援文字複製與應用詳情跳轉
* `最佳化` 嘗試恢復 com.stardust 字首包以便提升程式碼相容性 _[`issue #290`](http://issues.autojs6.com/290)_
* `最佳化` floaty.window/floaty.rawWindow 同時支援主執行緒和子執行緒執行
* `最佳化` getClip 全域方法適時藉助 floaty.getClip 方法以提升相容性
* `最佳化` files.path 及相關方法傳入空值路徑參數時的相容性
* `最佳化` 同步最新的 Rhino 引擎官方上游程式碼並進行必要的程式碼適配
* `最佳化` README.md 完善專案構建與執行相關內容 _[`issue #344`](http://issues.autojs6.com/344)_
* `依賴` 附加 Eclipse Paho Client Mqtt V3 版本 1.1.0 _[`issue #330`](http://issues.autojs6.com/330)_
* `依賴` 升級 Android SDK 版本 34 -> 35
* `依賴` 升級 Gradle 版本 8.12 -> 8.14-rc-1
* `依賴` 升級 Rhino 版本 1.8.0-SNAPSHOT -> 1.8.1-SNAPSHOT
* `依賴` 升級 AndroidX RecyclerView 版本 1.3.2 -> 1.4.0
* `依賴` 升級 AndroidX Room 版本 2.6.1 -> 2.7.0
* `依賴` 升級 AndroidX WebKit 版本 1.12.1 -> 1.13.0
* `依賴` 升級 Pinyin4j 版本 2.5.0 -> 2.5.1

# v6.6.1

###### 2025/01/01

* `新增` pinyin 模組, 用於漢語拼音轉換 (參閱 專案文件 > [漢語拼音](https://docs.autojs6.com/#/pinyin))
* `新增` pinyin4j 模組, 用於漢語拼音轉換 (參閱 專案文件 > [漢語拼音](https://docs.autojs6.com/#/pinyin4j))
* `新增` UiObject#isSimilar 及 UiObjectCollection#isSimilar 方法, 用於判斷控制元件或控制元件集合是否相似
* `新增` currentComponent 全域方法, 用於獲取目前活動的元件名稱
* `修復` 部分環境因回退版本過低而無法正常編譯專案的問題
* `修復` 呼叫不存在的方法時可能出現的 "非原始型別值" 異常
* `修復` 部分裝置無法正常新增指令碼快捷方式的問題 (試修) _[`issue #221`](http://issues.autojs6.com/221)_
* `修復` automator.click/longClick 方法參數型別限制錯誤 _[`issue #275`](http://issues.autojs6.com/275)_
* `修復` 選擇器不支援 ConsString 型別參數的問題 _[`issue #277`](http://issues.autojs6.com/277)_
* `修復` UiObjectCollection 實例缺失自身方法及屬性的問題
* `最佳化` 打包應用配置頁面支援簽名配置/金鑰庫管理/權限設定 (by [luckyloogn](https://github.com/luckyloogn)) _[`pr #286`](http://pr.autojs6.com/286)_
* `最佳化` 打包單檔案時自動生成的包名字尾支援將簡體中文轉換為拼音 (支援多音字)
* `最佳化` 提升浮動視窗目前包名及目前活動名的識別準確性 (優先順序: Shizuku > Root > A11Y)
* `最佳化` 提升 currentPackage/currentActivity 識別準確性 (優先順序: Shizuku > Root > A11Y)
* `最佳化` 恢復日誌視窗單個條目文字內容的雙擊或長按選擇功能 _[`issue #280`](http://issues.autojs6.com/280)_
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
* `新增` sqlite 模組, 用於 SQLite 資料庫操作 (Ref to [Auto.js Pro](https://g.pro.autojs.org/)) (參閱 專案文件 > [SQLite](https://docs.autojs6.com/#/sqlite))
* `新增` mime 模組, 用於處理和解析 MIME 型別字串 (參閱 專案文件 > [MIME](https://docs.autojs6.com/#/mime))
* `新增` nanoid 模組, 用於生成字串 ID (Ref to [ai/nanoid](https://github.com/ai/nanoid))
* `新增` sysprops 模組, 用於獲取執行時環境配置資料 (參閱 專案文件 > [系統屬性](https://docs.autojs6.com/#/sysprops))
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
* `新增` s13n.point/time 方法, 用於標準化點物件及時長物件 (參閱 專案文件 > [標準化](https://docs.autojs6.com/#/s13n))
* `新增` console 模組 gravity (重力), touchThrough (穿透點選), backgroundTint (背景著色) 等相關方法 (參閱 專案文件 > [控制檯](https://docs.autojs6.com/#/console))
* `新增` Mathx.randomInt/randomFloat 方法, 用於獲取指定範圍內的隨機整數或浮點數
* `新增` app.launchDual/startDualActivity 等方法, 用於處理雙開應用 (需要 Shizuku 或 Root 權限) (實驗性)
* `新增` app.kill 方法, 用於強制停止應用 (需要 Shizuku 或 Root 權限)
* `新增` floaty.getClip 方法, 用於藉助浮動視窗聚焦穫取剪貼簿內容
* `修復` Fragment 子類 (如 [DrawerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/drawer/DrawerFragment.kt#L369) / [ExplorerFragment](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/ui/main/scripts/ExplorerFragment.kt#L48) 等) 中存在的 View Binding 記憶體洩漏
* `修復` [ScreenCapture](https://github.com/SuperMonster003/AutoJs6/blob/17616504ab0bba93b30ab7abc67108ee5253f39a/app/src/main/java/org/autojs/autojs/core/image/capture/ScreenCapturer.java#L70) / [ThemeColorPreference](https://github.com/SuperMonster003/AutoJs6/blob/10960ddbee71f75ef80907ad5b6ab42f3e1bf31e/app/src/main/java/org/autojs/autojs/ui/settings/ThemeColorPreference.kt#L21) 等類中存在的實例記憶體洩漏
* `修復` Android 14 申請截圖權限導致應用崩潰的問題 (by [chenguangming](https://github.com/chenguangming)) _[`pr #242`](http://pr.autojs6.com/242)_
* `修復` Android 14 開啟前臺服務導致應用崩潰的問題
* `修復` Android 14 程式碼編輯器執行按鈕點選後無法正常亮起的問題
* `修復` 程式碼編輯器除錯功能的 FAILED ASSERTION 異常
* `修復` 程式碼編輯器除錯過程中關閉編輯器後無法再次正常除錯的問題
* `修復` 程式碼編輯器跳轉到行尾時可能遺漏末尾字元的問題
* `修復` 專案打包後應用可能因缺少必要庫檔案無法正常執行的問題 _[`issue #202`](http://issues.autojs6.com/202)_ _[`issue #223`](http://issues.autojs6.com/223)_ _[`pr #264`](http://pr.autojs6.com/264)_
* `修復` 打包應用無法正常使用 opencc 模組的問題
* `修復` 編輯專案時可能因指定圖示資源不存在而導致應用崩潰的問題 _[`issue #203`](http://issues.autojs6.com/203)_
* `修復` 截圖權限申請時無法正常使用參數獲取指定螢幕方向的截圖資源
* `修復` 部分裝置無法正常新增指令碼快捷方式的問題 (試修) _[`issue #221`](http://issues.autojs6.com/221)_
* `修復` 呼叫 http 模組與傳送請求相關的方法將出現累積性請求傳送延遲的問題 _[`issue #192`](http://issues.autojs6.com/192)_
* `修復` Shizuku 服務在 AutoJs6 進入主活動頁面之前可能無法正常使用的問題 (試修) _[`issue #255`](http://issues.autojs6.com/255)_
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
* `最佳化` 檔案管理器執行專案時具體化異常訊息提示 _[`issue #268`](http://issues.autojs6.com/268)_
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

* `新增` opencc 模組, 用於中文簡繁及地區用詞轉換 (參閱 專案文件 > [中文轉換](https://docs.autojs6.com/#/opencc)) (Ref to [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-8cff73265af19c059547b76aca8882cbaa3209291406f52df1dafbbc78e80c46R268))
* `新增` UiSelector 增加 [plus](https://docs.autojs6.com/#/uiObjectType?id=m-plus) 及 [append](https://docs.autojs6.com/#/uiObjectType?id=m-append) 方法 _[`issue #115`](http://issues.autojs6.com/115)_
* `新增` 打包應用配置頁面增加 ABI 及庫的篩選支援 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX)) _[`issue #189`](http://issues.autojs6.com/189)_
* `修復` 打包應用檔案體積異常龐大的問題 (Ref to [AutoX](https://github.com/kkevsekk1/AutoX) / [LZX284](https://github.com/SuperMonster003/AutoJs6/pull/187/files#diff-d932ac49867d4610f8eeb21b59306e8e923d016cbca192b254caebd829198856R61)) _[`issue #176`](http://issues.autojs6.com/176)_
* `修復` 打包應用無法顯示並列印部分異常訊息的問題
* `修復` 打包應用配置頁面選擇應用圖示後可能顯示空圖示的問題
* `修復` 打包應用包含 ML Kit OCR 庫時可能出現的上下文未初始化異常
* `修復` ocr.recognizeText/detect 方法無效的問題
* `修復` 部分文字 (如日誌頁面) 顯示語言與應用設定語言可能不相符的問題
* `修復` 部分語言在主頁抽屜開關項可能出現文字溢位的問題
* `修復` 部分裝置無障礙服務開啟後立即自動關閉且無任何提示訊息的問題 _[`issue #181`](http://issues.autojs6.com/181)_
* `修復` 部分裝置無障礙服務開啟後裝置物理按鍵可能導致應用崩潰的問題 (試修) _[`issue #183`](http://issues.autojs6.com/183)_ _[`issue #186`](http://issues.autojs6.com/186#issuecomment-1817307790)_
* `修復` 使用 auto(true) 重啟無障礙服務後 pickup 功能異常的問題 (試修) _[`issue #184`](http://issues.autojs6.com/184)_
* `修復` Android 7.x 無法使用無障礙服務的問題
* `修復` floaty 模組建立浮動視窗拖動時可能導致應用崩潰的問題 (試修)
* `修復` app.startActivity 無法使用簡稱參數的問題 _[`issue #182`](http://issues.autojs6.com/182)_ _[`issue #188`](http://issues.autojs6.com/188)_
* `修復` importClass 匯入的類名與全域變數衝突時程式碼丟擲異常的問題 _[`issue #185`](http://issues.autojs6.com/185)_
* `修復` Android 14 可能無法正常使用 runtime.loadJar/loadDex 方法的問題 (試修)
* `修復` 安卓系統快速設定面板中 "佈局範圍分析" 和 "佈局層次分析" 不可用的問題 _[`issue #193`](http://issues.autojs6.com/193)_
* `修復` 自動檢查更新功能可能導致應用 [ANR](https://developer.android.com/topic/performance/vitals/anr) 的問題 (試修) _[`issue #186`](http://issues.autojs6.com/186)_
* `修復` 檔案管理器範例程式碼資料夾點選 "向上" 按鈕後無法回到工作路徑頁面的問題 _[`issue #129`](http://issues.autojs6.com/129)_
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
* `新增` console.setTouchable 方法, 用於設定控制檯浮動視窗是否可觸控 _[`issue #122`](http://issues.autojs6.com/122)_
* `修復` ocr 模組部分方法無法識別區域參數的問題 _[`issue #162`](http://issues.autojs6.com/162)_ _[`issue #175`](http://issues.autojs6.com/175)_
* `修復` Android 7.x 發現新版本時無法獲取版本詳情的問題
* `修復` Android 14 申請截圖權限時導致應用崩潰的問題
* `修復` 主頁抽屜快速切換 "浮動按鈕" 開關時可能導致應用崩潰的問題
* `修復` 使用選單關閉浮動按鈕時重啟應用後浮動按鈕可能依然顯示的問題
* `修復` Android 13+ 設定頁面選擇並切換 AutoJs6 語言後無法生效的問題
* `修復` 構建工具初次構建時無法自動完成 OpenCV 資源部署的問題
* `最佳化` 原生化 bridges 模組以提升指令碼執行效率 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7c41af6d2b9b36d00440a9c8b7e971d025f98327))
* `最佳化` 重構無障礙服務相關程式碼以增強無障礙服務的功能穩定性 (實驗性) _[`issue #167`](http://issues.autojs6.com/167)_
* `最佳化` UiObject 和 UiObjectCollection 的列印輸出格式
* `最佳化` 構建工具在構建環境 Gradle JDK 版本不滿足要求時作出升級提示
* `依賴` 升級 Gradle 版本 8.4 -> 8.5-rc-1
* `依賴` 降級 Commons IO 版本 2.14.0 -> 2.8.0
* `依賴` 降級 Jackson DataBind 版本 2.14.3 -> 2.13.3

# v6.4.1

###### 2023/11/02

* `修復` 構建工具無法自適應未知平臺的問題 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](http://pr.autojs6.com/158)_
* `修復` 指令碼退出時可能導致應用崩潰的問題 _[`issue #159`](http://issues.autojs6.com/159)_
* `修復` http 模組獲取響應物件的 body.contentType 回傳值型別錯誤 _[`issue #142`](http://issues.autojs6.com/142)_
* `修復` device.width 及 device.height 返回資料不正確的問題 _[`issue #160`](http://issues.autojs6.com/160)_
* `修復` 程式碼編輯器長按刪除時可能導致應用崩潰的問題 (試修) _[`issue #156`](http://issues.autojs6.com/156)_
* `修復` 程式碼編輯器反向選擇文字後進行常規操作可能導致應用崩潰的問題
* `修復` 部分裝置長按 AutoJs6 應用圖示無法顯示快捷方式選單的問題
* `修復` 部分裝置打包專案時點選確認按鈕無響應的問題
* `修復` app.sendBroadcast 及 app.startActivity 無法使用簡稱參數的問題
* `修復` floaty 模組 JsWindow#setPosition 等方法首次呼叫時的功能異常
* `最佳化` 增加 Termux 相關權限以支援 Intent 呼叫 Termux 執行 ADB 命令 _[`issue #136`](http://issues.autojs6.com/136)_
* `最佳化` http 模組獲取的響應物件支援重複呼叫 body.string/bytes 方法
* `最佳化` 增加 GitHub Actions 自動打包支援 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #158`](http://pr.autojs6.com/158)_
* `最佳化` 構建工具自適應 Temurin 平臺
* `依賴` 升級 Gradle 版本 8.4-rc-3 -> 8.4
* `依賴` 升級 Android dx 版本 1.11 -> 1.14

# v6.4.0

###### 2023/10/30

* `新增` ocr 模組支援 Paddle Lite 引擎 (by [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`pr #120`](http://pr.autojs6.com/120)_
* `新增` 打包功能支援內建外掛與外部外掛兩種打包方式 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](http://pr.autojs6.com/151)_
* `新增` WebSocket 模組, 用於 WebSocket 通訊 (參閱 專案文件 > [WebSocket](https://docs.autojs6.com/#/webSocketType))
* `新增` barcode/qrcode 模組, 用於條碼及二維碼識別 (參閱 專案文件 > [條碼](https://docs.autojs6.com/#/barcode) / [二維碼](https://docs.autojs6.com/#/qrcode))
* `新增` shizuku 模組 (參閱 專案文件 > [Shizuku](https://docs.autojs6.com/#/shizuku)) 及主頁抽屜權限開關
* `新增` device.rotation/orientation 等屬性, 用於獲取螢幕方向
* `新增` 內部 Java 類支援 class 靜態屬性訪問
* `新增` 安卓系統設定頁面支援切換應用語言 (Android 13+)
* `新增` 支援設定頁面新增或長按應用圖示啟用 [應用快捷方式](https://developer.android.com/guide/topics/ui/shortcuts?hl=zh-cn), 可啟動文件和設定等頁面
* `修復` 重新合併部分 PR (by [aiselp](https://github.com/aiselp)) 以解決部分指令碼無法正常結束執行的問題 _[`pr #75`](http://pr.autojs6.com/75)_ _[`pr #78`](http://pr.autojs6.com/78)_
* `修復` 打包應用無法使用 AutoJs6 新增 API 的問題 (by [LZX284](https://github.com/LZX284)) _[`pr #151`](http://pr.autojs6.com/151)_ _[`issue #149`](http://issues.autojs6.com/149)_
* `修復` 打包應用在系統夜間模式下的樣式異常
* `修復` VSCode 外掛儲存檔案到本地時副檔名資訊丟失的問題
* `修復` 使用協程特性執行專案產生未捕獲異常致使應用崩潰的問題
* `修復` 重啟或退出應用時浮動按鈕無法記錄其位置狀態資訊的問題
* `修復` 螢幕旋轉至橫向時浮動按鈕可能溢位螢幕的問題 _[`issue #90`](http://issues.autojs6.com/90)_
* `修復` 螢幕多次旋轉時無法恢復浮動按鈕的座標及螢幕側邊方向的問題
* `修復` 裝置螢幕方向改變時無法獲取更新後的裝置配置資訊的問題 _[`issue #153`](http://issues.autojs6.com/153)_
* `修復` 螢幕旋轉至橫向時 Toolbar 標題字型過小的問題
* `修復` 螢幕旋轉至橫向時應用主頁的頁籤排版過於擁擠的問題
* `修復` 部分裝置訊息浮動框可能出現遺漏顯示或重複顯示的問題
* `修復` 訊息浮動框在多個指令碼同時執行時可能存在被遮蔽的問題 _[`issue #67`](http://issues.autojs6.com/67)_
* `修復` 使用廣播分析佈局時點選佈局無法彈出選單且導致應用崩潰的問題
* `修復` 第二次及以後建立的 WebSocket 實例均無法正常觸發監聽器的問題
* `修復` 撤銷 importPackage 的全域重定向方法以避免某些作用域下的包匯入異常 _[`issue #88`](http://issues.autojs6.com/88)_
* `修復` 日誌頁面使用複製或匯出功能時可能導致應用崩潰的問題
* `最佳化` 日誌頁面匯出功能重新命名為傳送功能並重新實現符合實際意義的匯出功能
* `最佳化` 日誌頁面傳送功能支援條目數量過大時自動擷取並作出提示
* `最佳化` ocr 模組同時相容 ML Kit 及 Paddle Lite 引擎 (參閱 專案文件 > [光學字元識別](https://docs.autojs6.com/#/ocr?id=p-mode))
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

* `新增` 程式碼編輯器支援程式碼註釋 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](http://pr.autojs6.com/98)_
* `新增` auto.stateListener 屬性, 用於監聽無障礙服務連線狀態 (by [little-alei](https://github.com/little-alei)) _[`pr #98`](http://pr.autojs6.com/98)_
* `新增` UiObject#nextSibling/lastChild/offset 等方法, 用於控制元件導航 (參閱 專案文件 > [控制元件節點](https://docs.autojs6.com/#/uiObjectType))
* `修復` VSCode 外掛在指令碼字元總長度超過四位十進位制數時無法解析資料的問題 _[`issue #91`](http://issues.autojs6.com/91)_ _[`issue #93`](http://issues.autojs6.com/93)_ _[`issue #100`](http://issues.autojs6.com/100)_ _[`issue #109`](http://issues.autojs6.com/109)_
* `修復` VSCode 外掛無法正常儲存檔案的問題 _[`issue #92`](http://issues.autojs6.com/92)_ _[`issue #94`](http://issues.autojs6.com/94)_
* `修復` 浮動按鈕選單項 "管理無障礙服務" 點選後可能未發生頁面跳轉的問題
* `修復` runtime.requestPermissions 方法丟失的問題 _[`issue #104`](http://issues.autojs6.com/104)_
* `修復` events.emitter 不支援 MainThreadProxy 參數的問題 _[`issue #103`](http://issues.autojs6.com/103)_
* `修復` 在 _[`pr #78`](http://pr.autojs6.com/78)_ 中存在的程式碼編輯器無法格式化程式碼的問題
* `修復` 使用 JavaAdapter 時導致 ClassLoader 呼叫棧溢位的問題 _[`issue #99`](http://issues.autojs6.com/99)_ _[`issue #110`](http://issues.autojs6.com/110)_
* `最佳化` 調整模組作用域 (by [aiselp](https://github.com/aiselp)) _[`pr #75`](http://pr.autojs6.com/75)_ _[`pr #78`](http://pr.autojs6.com/78)_
* `最佳化` 移除發行版本應用啟動時的簽名校驗 (by [LZX284](https://github.com/LZX284)) _[`pr #81`](http://pr.autojs6.com/81)_
* `最佳化` 在 _[`pr #98`](http://pr.autojs6.com/98)_ 基礎上的編輯器程式碼註釋功能的行為, 樣式及游標位置處理
* `最佳化` 在 _[`pr #98`](http://pr.autojs6.com/98)_ 基礎上新增程式碼註釋選單項
* `最佳化` 適配 VSCode 外掛 1.0.6
* `最佳化` UiObject#parent 方法增加級數參數支援 (參閱 專案文件 > [控制元件節點](https://docs.autojs6.com/#/uiObjectType))
* `依賴` 升級 Gradle 版本 8.2 -> 8.3-rc-1

# v6.3.2

###### 2023/07/06

* `新增` crypto 模組, 用於資料加解密 (參閱 專案文件 > [密文](https://docs.autojs6.com/#/crypto)) _[`issue #70`](http://issues.autojs6.com/70)_
* `新增` UI 模式增加 textswitcher/viewswitcher/viewflipper/numberpicker/video/search 等控制元件
* `新增` 日誌頁面增加複製及匯出日誌等功能 _[`issue #76`](http://issues.autojs6.com/76)_
* `新增` 客戶端模式增加 IP 地址歷史記錄功能
* `修復` 客戶端模式自動連線或服務端模式自動開啟後可能無法顯示 IP 地址資訊的問題
* `修復` 客戶端模式及服務端模式連線後在切換語言或夜間模式時連線斷開且無法再次連線的問題
* `修復` 客戶端模式輸入目標地址時無法使用自定義埠的問題
* `修復` 客戶端模式輸入目標地址時某些字元將導致 AutoJs6 崩潰的問題
* `修復` VSCode 外掛遠端命令可能出現解析失敗造成命令無法響應的問題 (試修)
* `修復` Android 7.x 發現新版本時無法獲取版本詳情的問題
* `修復` images.pixel 無法獲取無障礙服務截圖的畫素色值的問題 _[`issue #73`](http://issues.autojs6.com/73)_
* `修復` UI 模式 Android 原生控制元件 (大寫字母開頭) 無法使用預置控制元件屬性的問題
* `修復` runtime.loadDex/loadJar 載入多個檔案時僅第一個檔案生效的問題 _[`issue #88`](http://issues.autojs6.com/88)_
* `修復` 部分裝置安裝應用後啟動器僅顯示文件圖示的問題 (試修) _[`issue #85`](http://issues.autojs6.com/85)_
* `最佳化` 適配 VSCode 外掛 1.0.5
* `最佳化` 客戶端模式連線過程中在主頁抽屜副標題顯示目標 IP 地址
* `最佳化` 客戶端模式輸入目標地址時支援對不合法的輸入進行提示
* `最佳化` 客戶端模式支援使用軟鍵盤回車鍵建立連線
* `最佳化` 服務端模式開啟後保持常開狀態 (除非手動關閉或應用行程結束) _[`issue #64`](http://issues.autojs6.com/64#issuecomment-1596990158)_
* `最佳化` 實現 AutoJs6 與 VSCode 外掛的雙向版本檢測並提示異常檢測結果 _[`issue #89`](http://issues.autojs6.com/89)_
* `最佳化` 支援 cheerio 模組 (Ref to [aiselp](https://github.com/aiselp/AutoX/commit/7176f5ad52d6904383024fb700bf19af75e22903)) _[`issue #65`](http://issues.autojs6.com/65)_
* `最佳化` JsWebSocket 實例支援使用 rebuild 方法重建實例並建立連線 _[`issue #69`](http://issues.autojs6.com/69)_
* `最佳化` base64 模組支援 number 陣列及 Java 位元組陣列作為主要參數的編解碼
* `最佳化` 增加對 JavaMail for Android 的支援 _[`issue #71`](http://issues.autojs6.com/71)_
* `最佳化` 獲取版本更新資訊時使用 Blob 資料型別以增強無代理網路環境適應性
* `最佳化` 增加簡訊資料讀取權限 (android.permission.READ_SMS) (預設關閉)
* `最佳化` findMultiColors 方法內部實現 (by [LYS86](https://github.com/LYS86)) _[`pr #72`](http://pr.autojs6.com/72)_
* `最佳化` runtime.loadDex/loadJar/load 支援按目錄級別載入或同時載入多個檔案
* `依賴` 升級 LeakCanary 版本 2.11 -> 2.12
* `依賴` 升級 Android Analytics 版本 14.2.0 -> 14.3.0
* `依賴` 升級 Gradle 版本 8.2-milestone-1 -> 8.2

# v6.3.1

###### 2023/05/26

* `新增` 釋出通知權限及主頁抽屜開關 _[`issue #55`](http://issues.autojs6.com/55)_
* `新增` UI 模式支援簡單的 Android 佈局解析 (參閱 範例程式碼 > 佈局 > 簡單安卓佈局)
* `新增` UI 模式增加 console/imagebutton/ratingbar/switch/textclock/togglebutton 等控制元件
* `新增` UI 模式控制元件的顏色色值支援 [OmniColor](https://docs.autojs6.com/#/omniTypes?id=omnicolor) 型別 (如 color="orange")
* `新增` UI 模式的控制元件完全支援 attr 方法設定控制元件屬性 (如 ui.text.attr('color', 'blue'))
* `新增` UI 模式控制元件支援布林型別屬性值的預設形式 (如 clickable="true" 可簡寫為 clickable 或 isClickable)
* `新增` button 控制元件支援 isColored 及 isBorderless 布林型別屬性
* `新增` console.resetGlobalLogConfig 方法, 用於重置全域日誌配置
* `新增` web.newWebSocket 方法, 用於建立 WebSocket 實例 (參閱 專案文件 > [全球資訊網](https://docs.autojs6.com/#/web?id=m-newwebsocket))
* `修復` 檔案管理器的資料夾排序異常
* `修復` floaty 模組構建的浮動視窗無法調節樣式及位置的問題 _[`issue #60`](http://issues.autojs6.com/60)_
* `修復` floaty 模組構建的浮動視窗與系統狀態列重疊的問題
* `修復` http.postMultipart 方法功能異常 _[`issue #56`](http://issues.autojs6.com/56)_
* `修復` Android 7.x 無法執行任何指令碼的問題 _[`issue #61`](http://issues.autojs6.com/61)_
* `修復` sign.property 檔案不存在時無法構建專案的問題
* `修復` 高版本系統 AutoJs6 置於後臺時可能因無前臺通知權限而崩潰的問題 (API >= 33)
* `修復` 呼叫 console.show 方法後日志視窗點選 FAB 按鈕無法清空日誌的問題
* `修復` 程式碼編輯器除錯時出現的 prototype 空指標異常
* `修復` 程式碼編輯器執行指令碼時在快取資料夾執行臨時指令碼而非先儲存再在原始位置執行以避免可能的指令碼內容丟失問題
* `修復` 調整佈局層次分析的層級色條寬度避免層級過多時控制元件名稱無法顯示的問題 _[`issue #46`](http://issues.autojs6.com/46)_
* `最佳化` 佈局分析浮動視窗增加退出按鈕以關閉視窗 _[`issue #63`](http://issues.autojs6.com/63)_
* `最佳化` 指令碼絕對路徑使用簡稱形式以縮減文字長度並增加可讀性
* `最佳化` 將 Error 替換為 Exception 避免出現異常時 AutoJs6 應用崩潰
* `最佳化` 檢視 (View) 繫結方式由 ButterKnife 遷移至 View Binding _[`issue #48`](http://issues.autojs6.com/48)_
* `最佳化` 服務端模式非正常關閉時將於 AutoJs6 啟動時自動開啟 _[`issue #64`](http://issues.autojs6.com/64)_
* `最佳化` 客戶端模式非正常關閉時將於 AutoJs6 啟動時按最近一次的歷史地址自動連線
* `依賴` 升級 LeakCanary 版本 2.10 -> 2.11
* `依賴` 升級 Android Material 版本 1.8.0 -> 1.9.0
* `依賴` 升級 AndroidX WebKit 版本 1.6.1 -> 1.7.0
* `依賴` 升級 OkHttp3 版本 3.10.0 -> 5.0.0-alpha.9 -> 5.0.0-alpha.11
* `依賴` 升級 MLKit Text Recognition Chinese 版本 16.0.0-beta6 -> 16.0.0

# v6.3.0

###### 2023/04/29

* `新增` ocr 模組, 用於光學字元識別 (參閱 專案文件 > [光學字元識別](https://docs.autojs6.com/#/ocr)) _[`issue #8`](http://issues.autojs6.com/8)_
* `新增` notice 模組, 用於傳送訊息通知 (參閱 專案文件 > [訊息通知](https://docs.autojs6.com/#/notice))
* `新增` s13n 模組, 用於資料標準化 (參閱 專案文件 > [標準化](https://docs.autojs6.com/#/s13n))
* `新增` Color 類, 用於顏色物件的建立及操作 (參閱 專案文件 > [顏色類](https://docs.autojs6.com/#/colorType))
* `新增` colors.setPaintColor 方法, 用於設定 android.graphics.Paint 畫筆顏色 (參閱 專案文件 > [顏色](https://docs.autojs6.com/#/color?id=m-setpaintcolor))
* `新增` 應用前臺執行時保持螢幕常亮的功能及設定選項
* `新增` 獨立文件啟動器, 用於閱讀應用文件 (支援在設定頁面隱藏或顯示)
* `修復` colors.toString 方法功能異常
* `修復` colors.material 顏色空間的顏色常量賦值錯誤
* `修復` app.openUrl 方法自動新增協議字首功能異常
* `修復` app.viewFile/editFile 在參數對應檔案不存在時的行為異常
* `修復` pickup 方法的回呼函式無法被呼叫的問題
* `修復` bounds/boundsInside/boundsContains 選擇器無法正常篩選狹義空矩形 (如邊界倒置矩形) _[`issue #49`](http://issues.autojs6.com/49)_
* `修復` 無障礙服務較大機率出現服務異常的問題 (試修)
* `修復` 佈局分析顯示的控制元件資訊 bounds 屬性值負數符號被替換為逗號的問題
* `修復` 更換主題或修改語言後點選或長按主頁文件標籤將導致應用崩潰的問題
* `修復` 程式碼編輯器雙指縮放調節字型大小時可能出現抖動的問題
* `修復` 構建指令碼中部分依賴源無法下載的問題 (已全部整合) _[`issue #40`](http://issues.autojs6.com/40)_
* `修復` Tasker 無法新增 AutoJs6 操作外掛 (Action Plugin) 的問題 (試修) _[`issue #41`](http://issues.autojs6.com/41)_
* `修復` 高版本 JDK 編譯專案時 ButterKnife 註解無法解析資源 ID 的問題 _[`issue #48`](http://issues.autojs6.com/48)_
* `修復` images.medianBlur 的 size 參數使用方式與文件不符的問題
* `修復` engines 模組顯示指令碼全稱時檔名與副檔名之間句點符號丟失的問題
* `修復` 加權 RGB 距離檢測演算法內部實現可能存在的計算失誤 (試修)
* `修復` console 模組的浮動視窗相關方法無法在 show 方法之前使用的問題
* `修復` console.setSize 等方法可能無法生效的問題 _[`issue #50`](http://issues.autojs6.com/50)_
* `修復` UI 模式的日期選擇控制元件 minDate 及 maxDate 屬性無法正確解析日期格式的問題
* `修復` 執行指令碼後快速切換到主頁 "任務" 標籤頁面將出現兩個相同執行中任務的問題
* `修復` 檔案管理器從其他頁面返回時頁面狀態可能被重置的問題 _[`issue #52`](http://issues.autojs6.com/52)_
* `修復` 檔案管理器排序狀態與圖示顯示狀態不符的問題
* `最佳化` 檔案管理器增加檔案及資料夾修改時間顯示
* `最佳化` 檔案管理器排序型別支援狀態記憶
* `最佳化` README.md 新增專案編譯構建小節與指令碼開發輔助小節 _[`issue #33`](http://issues.autojs6.com/33)_
* `最佳化` Gradle 構建指令碼支援 JDK 版本主動降級 (fallback)
* `最佳化` Gradle 構建指令碼支援根據平臺型別及版本自動選擇合適的構建工具版本 (程度有限)
* `最佳化` images 模組相關方法的區域 (region) 選項參數支援更多傳入方式 (參閱 專案文件 > [全能型別](https://docs.autojs6.com/#/omniTypes?id=omniregion))
* `最佳化` app.startActivity 頁面簡寫參數增加 pref/homepage/docs/about 等形式的支援
* `最佳化` web 模組的全域方法掛載到模組本身以增強可用性 (參閱 專案文件 > [全球資訊網](https://docs.autojs6.com/#/web))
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
* `新增` UiSelector#idHex 選擇器, 用於按十六進位制控制元件 ID 篩選 (參閱 專案文件 > [選擇器](https://docs.autojs6.com/#/uiSelectorType))
* `新增` UiSelector#action 選擇器, 用於按控制元件支援的動作篩選 (參閱 專案文件 > [選擇器](https://docs.autojs6.com/#/uiSelectorType))
* `新增` UiSelector#xxxMatch 等 Match 系列選擇器, 用於正規表示式匹配 (參閱 專案文件 > [選擇器](https://docs.autojs6.com/#/uiSelectorType))
* `新增` UiSelector#pickup 拾取選擇器, 用於組合條件獲取控制元件 (參閱 專案文件 > [選擇器](https://docs.autojs6.com/#/uiSelectorType)) _[`issue #22`](http://issues.autojs6.com/22)_
* `新增` UiObject#detect 方法, 用於控制元件探測 (參閱 專案文件 > [控制元件節點](https://docs.autojs6.com/#/uiObjectType))
* `新增` UiObject#compass 方法, 用於控制元件導航 (參閱 專案文件 > [控制元件節點](https://docs.autojs6.com/#/uiObjectType)) _[`issue #23`](http://issues.autojs6.com/23)_
* `新增` wait 全域方法, 用於條件等待 (參閱 專案文件 > [全域物件](https://docs.autojs6.com/#/global?id=m-wait))
* `新增` cX/cY/cYx 全域方法, 用於座標縮放 (參閱 專案文件 > [全域物件](https://docs.autojs6.com/#/global?id=m-cx))
* `新增` App 全域型別, 用於應用列舉 (參閱 專案文件 > [應用列舉類](https://docs.autojs6.com/#/appType))
* `新增` i18n 模組, 用於 JavaScript 多語言處理 (基於 banana-i18n) (參閱 專案文件 > 國際化)
* `修復` 軟體語言切換後可能導致的頁面文字閃變及部分頁面按鈕功能異常
* `修復` 工作路徑為一個專案時軟體啟動後不顯示專案工具欄的問題
* `修復` 工作路徑可能跟隨軟體語言切換而自動改變的問題 _[`issue #19`](http://issues.autojs6.com/19)_
* `修復` 定時任務啟動延時顯著 (試修) _[`issue #21`](http://issues.autojs6.com/21)_
* `修復` JavaScript 模組名被覆蓋宣告時導致存在依賴關係的內部模組無法正常使用的問題 _[`issue #29`](http://issues.autojs6.com/29)_
* `修復` 高版本安卓系統點選快速設定面板中相關圖示後面板可能無法自動收起的問題 (試修) _[`issue #7`](http://issues.autojs6.com/7)_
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
* `最佳化` 部分全域物件及內建模組增加覆寫保護 (參閱 專案文件 > 全域物件 > [覆寫保護](https://docs.autojs6.com/#/global?id=%e8%a6%86%e5%86%99%e4%bf%9d%e6%8a%a4))
* `最佳化` importClass 和 importPackage 支援字串參數及不定長參數
* `最佳化` ui.run 支援出現異常時列印棧追蹤資訊
* `最佳化` app 模組中與操作應用相關的方法支援 App 型別參數及應用別名參數
* `最佳化` app.startActivity 等支援 url 選項參數 (參閱 範例程式碼 > 應用 > 意圖)
* `最佳化` dialogs 模組中與非同步回呼相關的方法支援省略預填參數
* `最佳化` device 模組獲取 IMEI 或硬體序列號失敗時返回 null 而非丟擲異常
* `最佳化` 提升 console.show 顯示的日誌浮動視窗文字亮度以增強內容辨識度
* `最佳化` ImageWrapper#saveTo 支援相對路徑儲存影像檔案
* `最佳化` 重新設計 colors 全域物件並增加 HSV/HSL 等色彩模式支援 (參閱 專案文件 > [顏色](https://docs.autojs6.com/#/color))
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
* `修復` 應用在 Android 10 系統無法讀寫外部儲存的問題 _[`issue #17`](http://issues.autojs6.com/17)_
* `修復` 程式碼編輯器長按時可能導致應用崩潰的問題 _[`issue #18`](http://issues.autojs6.com/18)_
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
* `修復` UiObject#parent().indexInParent() 總是返回 -1 的問題 _[`issue #16`](http://issues.autojs6.com/16)_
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
* `修復` 點選快速設定面板中相關圖示後面板未自動收起的問題 (試修) _[`issue #7`](http://issues.autojs6.com/7)_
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
* `修復` Android 7.x 解析 UI 模式 text 元素異常 (Ref to [TonyJiangWJ](https://github.com/TonyJiangWJ)) _[`issue #4`](http://issues.autojs6.com/4)_ _[`issue #9`](http://issues.autojs6.com/9)_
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