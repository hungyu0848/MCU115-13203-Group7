# 《今天去哪？》開發進度

## 2026-12-27 地圖路線沿道路彎折

- 地圖先畫直線，抓到道路路線後換成沿道路彎折的線。路線來自 OSRM 公開伺服器（`router.project-osrm.org`，FOSSGIS 營運，免金鑰、免費），程式在 `RoadRoute.kt`。沒網路、逾時、伺服器拒絕，或景點離道路超過 3 公里時保留直線。
- 只改畫線。騎乘時間、距離、排程和費用的算法沒有動，回程和以前一樣不畫。路線是汽車路線，機車實際走法可能不同。
- 使用規定（2026-12-27 查閱）：非商業、每秒最多 1 次、全部使用者平均每分鐘最多 10 次、可辨識的 User-Agent、標示來源。出發地與景點座標會傳到該伺服器，已寫在「關於今天去哪？」。公開服務不保證隨時可用。
- 檢查通過：`testDebugUnitTest` 107 個全過、`lintDebug` 0 errors／105 warnings。`WhereToGo_Demo` 唯讀模式、獨立 QA 套件的畫面測試 19 項，依登入狀態分次跑完，全過。
- 檢查通過（同一台模擬器實際操作）：1/2（六）13:00 桃園市出發、半天、NT$500，仍是桃園忠烈祠、虎頭山環保公園、林本源園邸，約 16:26 回到出發地。斷網後移除一站會退回直線，沒有閃退。
- 環境：外接硬碟代號由 `D:` 變成 `E:`，JDK 現在是 `E:\program files\Android Studio\jbr`；`local.properties` 的 SDK 改指向 C 槽。
- 騎車時間：平均時速由 45 改為 30 公里。使用者用 Google 地圖查虎頭山環保公園到林家花園，機車 20 公里、41 分鐘；App 原本估 26 分，現在 39 分。只對照過這一段。「短程不建議休息」的門檻跟著由 20 改成 30 分鐘，涵蓋的距離不變。
- 影響：桃園市 13:00 半日行程改排桃園忠烈祠、林本源園邸兩站，16:16 回來；再加虎頭山環保公園是 16:59。單元測試 107 個、畫面測試 19 個（QA 套件，登入與未登入分開跑）全過。`WhereToGo_Demo` 已用 `install -r` 換成這一版，資料保留。簡報第 3、5、6、7、11 頁已同步。
- 展示模擬器：13:07 裝完太早關機，存檔狀態壞掉（磁碟寫入卡住、冷開機找不到 App）。已改成冷開機、等系統穩定後正常關機重新存檔，App 與資料都在；之後裝完要等一兩分鐘再關。以新存檔從頭走過展示流程：注音輸入桃園市、1 月 2 日 13:00、半天、500 元，自動排兩站 16:16，加虎頭山環保公園 16:59，未登入按儲存會請使用者登入，無閃退。
- 尚未驗證：上課現場的網路。

## 2026-12-23 App 最後確認

- 照片：首頁和登入頁換成使用者在花蓮拍的燈塔，已調色、裁切並去掉拍照資訊，不再使用日本照片。
- 景點核對：使用者請我們核對原本的 112 個推薦景點。拿掉封園的三貂角燈塔，以及無耳茶壺山步道、翡翠茶園，剩 109 個。外木山湖海灣的位置從海上移到岸邊，名稱有「暫不開放」的景點會濾掉。
- 一律連網（使用者決定）：拿掉 250 個內建景點，手機只留最後一次成功的下載當備用，細節見 `docs/PLANNING_DATA_SOURCES.md`。
- 票價：拿掉「票價未確認」。補上查到的票價，不知道的不顯示，門票小計下寫「部分景點可能另收門票」。來源與可信度見 `docs/RECOMMENDATION.md`。
- 規劃：要買票的景點與展館要在 17:00 前逛得完；名稱是山或嶺的地方當成步道，傍晚不推薦；大霸尖山排除。
- 畫面：改名與停留時間視窗的輸入框不再超出標題邊界。
- 檢查通過（2026-12-23）：`:app:testDebugUnitTest` 100 個全過，`:app:lintDebug` 0 errors／105 warnings，Debug 與獨立 QA 套件建構成功。
- 檢查通過（2026-12-23，`WhereToGo_Demo` 唯讀模式、獨立 QA 套件）：畫面測試 19 項在最終版都通過。登入狀態會讓部分項目略過，所以分登入前、登入後兩次跑完。測試時要關閉系統動畫，否則「收藏復原」等要點畫面的項目會失敗。`onlineChineseDepartureSearchFindsAnOrdinaryPlace` 改搜「桃園火車站」，因為 Nominatim 搜「淡水老街」只回「中正路」；App 裡搜得到淡水老街，是靠官方景點清單。
- 檢查通過（同一台模擬器實際操作）：訪客規劃、詳情、天氣、註冊、儲存、改名、編輯、改順序、未儲存提醒、重開、收藏、天氣查詢、使用紀錄、意見回饋、登出、打錯密碼、重新登入、刪除行程、150% 字級，沒有閃退。斷網時分別看過有備用資料和沒有備用資料的畫面。
- 檢查通過（官方即時資料，`LiveCatalogueTest`）：北部 2,068 筆，下載約 6 到 8 秒，109 個推薦景點與另外查的票價都對得到名稱。12/26（六）13:00 從桃園市出發、半天、NT$500，仍排出桃園忠烈祠、虎頭山環保公園、林本源園邸，約 16:26 回到出發地。
- `WhereToGo_Demo` 已換成最終版並連網開過一次，手機裡有 2026-12-23 15:52 下載的備用資料；斷網重開後仍搜得到景點。沒有帳號，等使用者註冊。斷網時搜「桃園市」只會列出名稱或地址符合的景點，選不到桃園市本身。
- 已知限制：72 個「免費」依景點性質判斷；部分票價只有新聞或旅遊網站的資料。150% 字級時，地圖的版權文字會蓋到一部分地圖。
- 不做：實體手機測試（使用者決定，課程不需要）。
- 展示模擬器：13:07 裝完太早關機，存檔狀態壞掉（磁碟寫入卡住、冷開機找不到 App）。已改成冷開機、等系統穩定後正常關機重新存檔，App 與資料都在；之後裝完要等一兩分鐘再關。以新存檔從頭走過展示流程：注音輸入桃園市、1 月 2 日 13:00、半天、500 元，自動排兩站 16:16，加虎頭山環保公園 16:59，未登入按儲存會請使用者登入，無閃退。
- 尚未驗證：上課現場的網路。
- 下一步：使用者在 `WhereToGo_Demo` 註冊展示帳號並彩排一次；使用者決定何時推上 GitHub。

## 2026-12-23 依團隊討論改善下午出門的流程

- 狀態：出發地搜尋會顯示「搜尋中」與「連不上」；線上景點下載中或失敗時，一鍵按鈕下方顯示一句話；線上景點保留 6 小時，重新下載失敗時沿用舊資料；選景點頁顯示出發日期時間。
- 規劃：步道和水邊沒有官方營業時間時，只推薦 06:00–17:00 抵達；使用者自己勾選的不受限制。跨縣市行程一律以縣市命名。
- 地圖：起點標「起」，太近的號碼會錯開並連回原位；行程安排頁各站之間有連接線。
- 其他：票價用詞統一；查看行程詳情與開始規劃連按兩下不會誤觸；儲存後沒有變動時維持「已儲存」；出發地搜尋「台」「臺」相通；登入頁狀態列圖示改白色；登入、註冊、出發地與搜尋框的提示字加深。
- 檢查通過（2026-12-23）：`testDebugUnitTest` 96 個全過、`lintDebug` 0 errors／109 warnings，Debug 與獨立 QA 套件都建構成功。
- 檢查通過（2026-12-23，`WhereToGo_Demo` 唯讀模式、獨立 QA 套件）：最終版畫面測試 14 項全過，沒有本 App 的閃退。
- 檢查通過（2026-12-23，同一台模擬器實際操作）：12/26（六）13:00 從桃園市出發、半天、NT$500，排出桃園忠烈祠、虎頭山環保公園、林本源園邸，約 16:26 回到出發地；移除第一站後約 15:45。連按兩下、訪客儲存後註冊、返回再進來仍是「已儲存」、斷網搜尋與規劃也都看過。操作的是加深登入提示字之前的版本，之後只改了提示字顏色與測試。
- 測試時機：前幾輪各有一次失敗，重跑都通過。出發地搜尋是線上結果回來時清單重排、點擊落空，測試已改寫並連跑 10 次通過；收藏「復原」與各站選單兩項沒有改，仍可能偶爾失敗。
- 展示注意：按搜尋後，等「搜尋中」消失再點「桃園市」，網路慢時可能要十幾秒。
- 尚未驗證：實體手機、150% 字級、上課現場的網路。
- 下一步：期末簡報已縮成 15 頁並換成下午的例子，配色還在和使用者討論；四位組員確認 `FeaturedSpots.kt` 名單。

## 2026-12-23 展示用模擬器 WhereToGo_Demo

- 使用者要求在 Android Studio 新增一台非 16 KB 的模擬器給展示用。系統是 Android 15（API 35）Google Play x86_64，1080×2400、420 dpi，記憶體 3 GB，繁體中文與台北時間。原本的 Pixel 8 沒有啟動也沒有更改。
- 檢查通過（2026-12-23）：`getconf PAGE_SIZE` 是 4096。`app-debug.apk`（`57ccd44`）以 adb 走完兩遍展示流程：注音輸入桃園市、半天、NT$500、一鍵自動規劃、移除一站、行程詳情與天氣、註冊、儲存、重開 App。第二遍在冷開機之後，花 150 秒。兩遍都沒有 App 或系統閃退；系統程式沒有回應（ANR）共三次，兩次在第一次開機設定時，一次是第一遍後的 Google Play 服務，冷開機後沒有再出現。
- 檢查通過：冷開機後帳號與行程都還在。測試帳號與行程已清除，App 是全新狀態。
- 打中文：電腦鍵盤打注音，或用滑鼠點螢幕上的注音鍵，再點候選字「桃園市」，兩種都可以。
- 開機時間：平常啟動到可以操作約 78 秒，展示前要先開好。
- 已知問題：這台中文版 Windows 的時區名稱模擬器認不得，冷開機後手機會變成 GMT，狀態列的時鐘慢 8 小時。App 一律用台北時間計算，不受影響。平常啟動會接續上次的狀態，時區正確。
- 筆電記憶體：Windows「設定」視窗曾突然吃掉十幾 GB，之後自己恢復。展示前重新開機，只開 Android Studio 和簡報。
- 尚未驗證：由使用者自己從 Android Studio 啟動並操作一遍、上課現場的網路、實體手機、150% 字級。
- 下一步：使用者在 WhereToGo_Demo 註冊展示用帳號並彩排一次。

## 2026-12-23 依老師視角的評語修改

- 推薦：拿掉「有票價」「有營業時間」與「要門票」的加分，新增 112 個「值得去」景點（`FeaturedSpots.kt`，草稿，待四位組員確認），附停留時間與 21 筆另外查到的票價。觀光工廠依官方分類 14 辨識，不再標成自然風景。算法、票價來源與查詢日期見 `docs/RECOMMENDATION.md`。
- 規劃：停留時間依類型估並標「約」；一天行程在中午或傍晚留 60 分鐘吃飯；沒有官方營業時間時，夜市 17:00 後才推薦、博物館類只在白天推薦；凌晨打開 App 預設當天 09:00 出發；降雨機率 60% 以上時室內景點往前；休息點改從整份目錄的公園、遊客中心、服務區、驛站挑選，停 15 分鐘。
- 營業時間：官方以 01:00–12:59 表示沒有固定時間，現在當作未知，不再顯示中午打烊。
- 畫面：「一鍵自動規劃」移到推薦清單最上方；沒選出發地就按下一步會說明原因；儲存後按鈕變「已儲存」，下方出現「查看我的行程」；沒填交通與餐飲費時標題改「每人門票」；個人中心新增「使用紀錄」。
- 帳號：註冊完直接登入。`Pbkdf2.kt` 取代平台的 `SecretKeyFactory`，演算法、130 萬次與儲存格式都不變，結果以 RFC 6070 測試向量及平台輸出比對一致，舊帳號可用。
- 回饋寄信的按鈕已寫好，`feedback_email_address` 留空所以不顯示。使用者決定維持現狀，回饋存在手機就好，因為 App 不上架（2026-12-23）。
- 首頁照片是日本，使用者還在考慮，未更動。
- 檢查通過（2026-12-23）：`testDebugUnitTest` 92 個全過、`lintDebug` 0 errors／106 warnings。用內建的全國資料模擬 60 個北部出發地、240 趟（09:00 出發）：532 站中 408 站在名單內，觀光工廠 18 站都是大溪老茶廠，夜市 0 站，60 趟一天行程都有用餐時間，預算 1000 元的一天行程平均門票 NT$376。
- 檢查通過（2026-12-23，使用者開著的 16 KB 模擬器、獨立 QA 套件，測完已移除）：畫面測試 14 項在最終版都通過。登入註冊 3 項與 `SprintFlowTest` 一次跑完；`PlanningFlowTest`、`RouteFlowTest` 整批跑時兩次中斷，改成一項一項跑才全部通過。兩次中斷的堆疊都沒有本 App：一次是 `libart.so` 的 SIGSEGV（52 秒前 Google 的 Digital Wellbeing 也同樣當掉），一次是 `ReferenceQueueDaemon` 的 NullPointerException。一次密碼雜湊約 1.0–1.2 秒，註冊到登入完成約 6 秒。
- 截圖看過：沒選出發地的提示、雨天推薦、一鍵規劃、行程詳情、已儲存、使用紀錄、意見回饋。
- 尚未驗證：實體手機、150% 字級。非 16 KB 模擬器已在上一節驗證。
- 下一步：四位組員確認 `FeaturedSpots.kt` 名單；使用者決定首頁照片；用實體手機彩排。

## 2026-12-22 推薦與預算、行程詳情、下一步閃退

- 閃退：使用者模擬器 22:33 的紀錄是 Android 系統在回收記憶體時的原生 SIGSEGV（`HeapTaskDaemon`、`MarkCompact::ScanObject`），同一次開機裡 `zygote64` 也在同一處當掉，`system_server` 也當過一次，紀錄裡沒有本 App 的 Java 例外。映像檔是 `android-35 google_apis_playstore_ps16k`。App 能做的是少製造暫存物件：`SpotCatalogue` 用雜湊合併並重用（原本每次重新整理約 34 MB，之後為 0）、營業時間不再建立 Calendar、景點卡片分批產生。這只會降低機率，不能修好模擬器系統。
- 推薦：`reachKm` 依時間放大範圍（2 小時 10 km、半天 22 km、一天 40 km，超過 1.5 倍不進前 40 名），前 40 名依縣市、鄉鎮、類型扣分，避免集中。`RoutePlanner.automatic` 最多 3／4／6 站，一天的第一個目標落在 20–40 km 且優先選別的縣市，其餘挑順路的，總時間留 5% 餘裕，再按一次會換一組。
- 預算：`TicketPrice` 讀官方票價文字與獨立票價檔，看不出來的維持「未確認」，不猜價格；預算 800／400／150 以上時，推薦裡約 40%／30%／20% 是要門票的景點。
- 行程詳情：時間與費用摘要、天氣橫向小卡（降雨機率 60% 以上變黃並提醒帶雨具）、各站時間軸。天氣改成一次請求查所有站。跨縣市的行程以縣市命名，例如「新北、基隆一日遊」。
- 其他：同名同縣市的重複景點合併、名稱寫明暫停開放的不列入、地址不重複縣市、選完出發地會收起鍵盤。
- 檢查通過（2026-12-22）：`testDebugUnitTest` 75 個全過、`lintDebug` 0 errors／106 warnings。最後三處小修改後，單元測試已重跑，lint 沒有重跑。畫面測試 13 項都有通過紀錄，但不是一次跑完，見下一點。
- 模擬器不穩：在使用者開著的 `android-35 …ps16k` 模擬器上跑畫面測試，兩次停在 `ReferenceQueueDaemon` 的 `ReferenceQueue.enqueuePending` NullPointerException，堆疊沒有本 App；第二次 0.1 秒後 `system_server` 也當掉，模擬器自己重開。APK 不含原生函式庫。Google 把 16 KB 映像檔標為實驗性。建議改用一般（非 16 KB）的 Android 映像檔或實體手機展示，尚未試過。
- 尚未驗證：實體手機、非 16 KB 模擬器、150% 字級下的新詳情頁。

## 2026-12-22 配色：每個顏色只負責一件事

- 取自首頁照片：湖水藍 `travel_primary` #0E6FA8 用在已選取、步驟、連結、地圖路線；橋紅 `travel_accent` #C2412D 只給每頁的主要按鈕與已收藏的愛心；銀杏黃只給提醒。輸入錯誤用深琥珀 `travel_error` #A35200，紅色不當警告。
- 主要按鈕的紅色集中在 `Widget.WhereToGo.Button`（未指定 style 的實心按鈕），一頁只放一顆；刪除行程改灰色文字按鈕。已選景點卡片內文改深藍，未收藏的愛心為灰色空心。
- 檢查通過（2026-12-22）：單元測試 68 個全過、Lint 0 errors／103 warnings、唯讀 Pixel 8 畫面測試 13/13、0 次閃退；首頁、條件、景點、行程、詳情、登入、個人中心、超時提醒與刪除按鈕以截圖看過。白字在橋紅上的對比 5.1。
- 尚未驗證：實體手機；App 圖示維持藍色。

## 2026-12-22 收藏景點與四項改善

- 收藏景點：景點卡片加愛心，選擇景點頁可切換「推薦景點｜我的收藏」，取消收藏可復原。每個帳號分開存於獨立的 `favorite_spots.db`（不動 `accounts.db`，不需遷移；已排除備份），整筆景點一起存，線上景點離線也能選。
- 回程時間：可用時間、推薦、自動安排都算進最後一站騎回出發地的時間，行程頁與詳情顯示「約 10:25 回到出發地」，分享文字也有。更早期估算已含返程的舊行程不重複加。
- 查看照片：景點詳情與行程各站選單開啟 Google 地圖的地點頁，App 不下載也不顯示照片。
- 標明「約」：景點卡片的距離原本就有，到站時間補上「約」。道路路線尚未做，時間仍以直線距離 × 1.5、45 km/h 粗估。
- 先逛再登入：企畫書列有註冊、登入、登出，沒有要求必須先登入。訪客可看首頁、規劃、查天氣；儲存、收藏、我的行程、個人中心才要求登入，登入後保留草稿並接著完成。登出後回到訪客首頁。
- 驗證結果：檢查通過（2026-12-22）：`testDebugUnitTest` 68 個全過，`lintDebug` 0 errors／103 warnings，`assembleQa` 成功。唯讀 Pixel 8 儀器測試 13/13 通過、0 次閃退，含「訪客規劃 → 按儲存 → 註冊登入 → 自動存好」；之後只再改了 `AuthViewModel` 清除登入狀態的條件，重建後以人工操作複查登出、訪客進個人中心、收藏時註冊登入、查看照片，沒有整套重跑。`typedChineseDepartureSearchReachesRecommendations` 在前一版失敗過 1 次，新版連跑 5 次都過，原因未確認
- 尚未驗證：實體手機。

## 2026-12-22 以使用者角度試用後的改善

- 修閃退：規劃頁重建（旋轉、深色模式、字級）時，`configurePlaceSearch` 的 `handler` 誤取輸入框自己的 `getHandler()`（尚未附加時為 null）而閃退，改用 Activity 的 handler。
- 營業時間：`OpeningHours` 判讀官方文字的常見每週格式，看不懂（季節、整修、預約等）一律維持未知。推薦排除可用時段內都沒開的景點，排順序時先去已開門的，行程頁提醒「幾點才開門／就打烊／沒有開放」。官方資料多數景點沒有填營業時間，那些不會有提醒。
- 天氣查詢（企畫書示意圖 B）：`WeatherActivity` 可搜尋地點，看今天到後天 09–21 時每 3 小時的預報，任一時段降雨機率 60% 以上提醒帶雨衣；有儲存行程時預設帶入最近一筆的第一站。
- 其他：景點卡片標示類型、拿掉詳情裡的系統說明；線上資料標示免費的景點顯示 NT$ 0；時間改「2 小時 14 分」；行程自動命名（如「淡水半日遊」）；過期的行程按編輯會改成新的出發時間；首頁只放最近一筆行程；App 圖示換成路線圖案（Android 8 以上）。
- 檢查通過：`testDebugUnitTest` 64 個全過、`lintDebug` 0 errors／104 warnings、`assembleDebugAndroidTest` 與 `assembleQa` 成功。模擬器人工操作：天氣查詢、未營業提醒、橫向、150% 字級、切換深色模式、儲存、過期行程再編輯、個人中心，過程沒有閃退。
- 儀器測試：`PlanningFlowTest`、`RouteFlowTest`、`SprintFlowTest` 改用打字搜尋選出發地（共用 `DepartureSearch.kt`），並配合改版後的行程頁／詳情頁。唯讀 Pixel 8 上以 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 的 APK 執行，10/10 通過、沒有略過：先在登出狀態跑 `SprintFlowTest`（它會註冊 `qa_` 帳號並保持登入），再跑另外兩組。`onlineChineseDepartureSearchFindsAnOrdinaryPlace` 會真的上網搜尋「淡水老街」，服務連不上時略過。
- 模擬器剛開機時負載很高，密碼雜湊會讓註冊超過 90 秒而逾時；等 load average 降到 5 以下再跑，註冊與登入各約 25–40 秒。
- 尚未驗證：實體手機的中文鍵盤操作。App 固定使用淺色配色，沒有深色版。
- GitHub repo 是公開的，企畫書 PDF 有組員姓名與學號，因此不納入版本控制，只留在本機 `docs/`。

## 2026-12-22 出發地只用打字搜尋＋使用體驗檢查

- `b74e52b`：點出發地欄直接開啟搜尋並聚焦，移除常用出發地下拉；拿掉偏好空白提示與休息點免責句。模擬器人工操作通過（Taoyuan → 桃園市）。
- 平均速度 25→45 km/h（`TripRoute.kt`、`V2RouteTest.kt`、說明字串與兩份文件）已一併提交；`PlanningCatalogTest` 的時間上限測試改用臺南的假景點驗證「2 小時到不了就排除」，因為 45 km/h 下富貴角已在 2 小時內。`testDebugUnitTest` 58 個全過（2026-12-22）。
- 使用體驗七項改善（使用者回覆「都全做吧」）：推薦改以 40 km 內的距離加權讓近的排前面；出發時間移到可用時間下方，今天來不及在 21:00 前結束時預設隔天 09:00；選景點頁只留一個搜尋框（本機＋線上一起比對）；行程詳情每站顯示「09:06–09:41」，天氣按鈕改「重新整理」並放標題列，天氣時間只顯示時分；營業時間依週一～週日分行；行程安排頁三個連結改成有圖示的按鈕；我的行程空白時顯示「開始規劃行程」；首頁「我的行程」下方顯示最近儲存的行程卡片。
- 驗證（2026-12-22）：`testDebugUnitTest` 當時 58 個中 57 過（45 km/h 舊測試，已於下一個 commit 修正）；`lintDebug` 0 errors／102 warnings；`assembleQa` BUILD SUCCESSFUL。模擬器人工操作通過：桃園市一天推薦依 2.6／6.6／7.7 km 排序、出發 2026-12-23 09:00、儲存後首頁出現卡片並可開啟詳情。
- 尚未驗證：中文搜尋輸入、深色模式、150% 字級、儀器測試執行。

## 2026-12-21 北部線上景點、Nominatim 出發地搜尋、拿掉畫面註釋

- 詳見 `docs/CHANGES_2026-12-21.md` 第七節。線上景點改用觀光署全國資料並篩北部七縣市；出發地改用 Nominatim 搜尋；說明文字移除，出處集中到「關於」；修正搜尋欄按 Enter 閃退。
- 檢查通過：`:app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest` 成功，57 項單元測試通過，Lint 0 錯誤 101 警告。模擬器人工操作通過：英文關鍵字出發地搜尋、北部景點推薦、行程頁與詳情頁。
- 尚未驗證：模擬器內以中文關鍵字搜尋（adb 無法輸入中文；服務端已確認可查中文）、instrumentation 測試、深色模式、150% 字體。
- 下一步：使用者以中文實際搜尋出發地；在模擬器重跑 instrumentation 測試。

## 2026-12-21 照示意圖逐頁重排＋聯網為主

- 完整更改與驗證見 `docs/CHANGES_2026-12-21.md`。commit：A `a887194`、授權照片 `fe18973`、B `be63db3`、C～F `1a90382`、G/H `5a50117`、聯網與修正 `356da87`。
- 檢查通過：`:app:testDebugUnitTest :app:lintDebug :app:assembleDebugAndroidTest` 成功，56 項單元測試通過，Lint 0 錯誤 89 警告。模擬器（唯讀 Pixel_8、QA 套件）人工走完註冊到個人中心，天氣自動查詢與線上景點納入推薦均確認。
- 尚未驗證：instrumentation 測試（`RouteFlowTest`、`SprintFlowTest` 需配合新的行程詳情頁重跑）、深色模式、150% 字體。
- 下一步：在模擬器重跑 instrumentation 測試並依結果調整；依展示順序彩排。

## 2026-12-21 依 A～H 示意圖改版 UI

- 改版前先將工作區既有修改提交為 `f9f880a`（91 檔，未含 HW.zip、.vscode），資源檔另備份。之後每個畫面各一筆 commit：配色字級 `d49d854`、A 登入 `1830a1e`、B 首頁 `0f29529`、C/D 規劃步驟 `f1741ee`、E/F 地圖移至行程頁最上方 `678ecad`、G 行程卡片 `2acddf0`、H 個人中心 `485e751`。
- 內容：米白底 #F8F8F5、海洋藍 #0E6FA8、深藍文字 #1B3448；登入與首頁使用由使用者示意圖 B 裁切的風景照 `drawable-nodpi/travel_hero.jpg`；步驟標示改為「步驟 N / 3・名稱」；可用時間改三格並排；預算、偏好改圓角方塊；個人中心改大字帳號＋頭像。不新增功能，元件 id 與行為不變。示意稿中的出遊靈感、天氣查詢捷徑、景點照片因屬新功能或無資料而未實作。
- 檢查通過：JBR／Wrapper `--offline --no-daemon --max-workers=1` 執行 `:app:testDebugUnitTest --rerun :app:lintDebug :app:assembleDebugAndroidTest` 成功；56 項單元測試通過；Lint 0 錯誤、71 警告（新增多為改版後未使用的舊字串與尺寸）；`app-debug.apk` 已產生。
- 裝置人工操作通過（2026-12-21）：Pixel_8 以 `-read-only -no-snapshot-save` 啟動，安裝 `-PisolatedQa=true :app:assembleQa` 的 `com.example.wheretogo.qa`，未動正式版資料。註冊、登入、設定條件、選 2 個景點、安排順序（OSM 底圖載入）、儲存行程、我的行程、行程詳情、個人中心皆正常顯示。首頁大圖負邊距在實機未滿版，改為圓角卡片（`55adf28`）。出發地線上搜尋在模擬器顯示「暫時無法取得」，內建清單可用。
- 尚未驗證：instrumentation 測試、深色模式、150% 字體。

## 2026-12-20 課堂展示範圍

- 期末成果以 Android 模擬器進行課堂展示。真機驗收與 App 發行已自結案待辦移除；下方紀錄保留各次驗證的原始範圍。
- 12/09 已在 Pixel 8（API 35）通過核心端到端測試。剩餘工作是在展示用模擬器上依現場順序彩排一遍，確認展示會用到的畫面和操作。若展示包含定位、即時天氣或 Google Maps 跳轉，在同一環境確認即可。

## 2026-12-09 首頁 TalkBack 焦點修正

- 首頁依序呈現「今天去哪？」、「開始規劃」、「登出」的無障礙焦點。修改 `activity_session.xml` 的巡覽順序，並由 `MainActivity.kt` 在首次顯示首頁且視窗取得焦點後，對已開啟觸控探索的使用者聚焦標題。原有登出圖示、無障礙標籤及點擊操作仍可使用。
- 使用 JBR／Wrapper 執行 `:app:assembleDebug :app:testDebugUnitTest --rerun :app:assembleQa` 成功，56 項單元測試通過。在唯讀 Pixel 8（API 35／TalkBack 15）連續三次冷啟動，逐次右滑並以畫面焦點框確認三項順序。這次驗證範圍是模擬器上的可見焦點與手勢。

## 2026-12-09 端到端與 TalkBack 追驗

- 上一輪 `SprintFlowTest` 的 25 秒通用等待比模擬器上的註冊與登入實測短。追驗中一輪記錄註冊 59.6 秒、登入 36.6 秒。註冊與登入等待上限改為 90 秒，畫面若回報錯誤就立即讓測試失敗；其餘步驟沿用 25 秒。登入流程、驗證方式與 Room 皆沿用原實作。
- 跑過登入後發現案例固定期待三芝遊客中心，但休息建議會依條件改變。案例改用既有站點選單的「在此休息」，加入已選景點並驗證相同休息點於畫面重建後仍存在。保留刪除取消、確認刪除及回饋成功的驗證。
- 沿用 JBR／Gradle Wrapper，以 `--offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process -PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 建置成功。唯讀 Pixel 8（API 35）上以單一 `SprintFlowTest` 從登出狀態執行，通過 1/1（161.8 秒，註冊 79.3 秒、登入 58.5 秒），涵蓋資料庫儲存、重新開啟、重建後保留休息點、取消與確認刪除、回饋完成。
- 實體手機目前無法連線。唯讀 Pixel 8 啟用 TalkBack 後，確認首頁登出圖示及規劃頁返回按鈕有可見的無障礙焦點，並開啟規劃與出發地下拉選單。另以 Android 無障礙節點檢查確認首頁、我的行程、個人中心的導覽標籤與選取狀態、兩個登出按鈕，以及規劃頁的出發地與選擇景點控制項。實體手機上的 TalkBack 手勢、中文朗讀與實際定位、天氣、Google Maps 交接待驗收。
- 模擬器採無音訊模式。首頁啟動後兩次觀察到首個可見焦點在登出圖示，鍵盤方式未確認可將焦點移到「開始規劃」。真機驗收時需檢查起始焦點、完整手勢順序與中文朗讀。

## 2026-12-09 UI 稽核與全域樣式重構

- 以 `3f59f07` 及最新未提交工作區為基準。統一全域 Material 3 主題、配色、間距、文字層級、按鈕、欄位、卡片和底部導覽。移除首頁及登入／註冊標語，精簡規劃步驟文字。有已儲存行程時顯示最近行程。首頁登出入口沿用原操作並以圖示呈現，帳號繼續顯示於個人中心。
- 以 AGENTS.md 的 JBR／Wrapper 加 `--offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process` 執行 `:app:assembleDebug :app:testDebugUnitTest --rerun :app:lintDebug` 成功（1 分 33 秒）。56 項單元測試通過，Lint 0 錯誤、62 警告。Debug APK 為 `com.example.wheretogo`，版本 2.1／3，9,460,914 bytes，簽章與內建景點資產比對通過。另以 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 建置成功（48 秒），確認 instrumentation 指向 `com.example.wheretogo.qa`。
- 唯讀 Pixel 8 API 35 執行獨立 QA。表單、Room／行程遷移、目錄與套件檢查 7 項於重跑通過，規劃與路線 7 項通過。`SprintFlowTest` 兩次等待註冊成功逾時。直接操作約 35 秒確認註冊成功、約 37 秒登入，另確認產生、儲存並從「我的行程」重開。檢視首頁、規劃及已儲存行程畫面，首頁另驗證約 305 dp、150% 字體與系統深色設定。測試結束已關閉本次唯讀工作階段。
- 53 份資源 XML 可解析。開始前的原始檔逐檔比對後套用，32 份非本次呈現層範圍的 Kotlin 檔案雜湊一致。原工作區保留此次 UI 和既有未提交的整合修改，暫存區保持原狀。
- 下一步集中跑完 `SprintFlowTest` 的端到端案例，再驗收實體手機、全流程 TalkBack、定位、即時天氣與 Google Maps 交接。

## 2026-12-07 首頁導覽與行程安排調整

- Git 起點為 `43e3bcc`，暫存區無變更。V2.0／V2.1 整合涵蓋會員、Room、Provider、規劃與地圖、主題、Gradle／QA 和測試。先前介面草稿位於未追蹤的 `PlanningActivity.kt`、`activity_session.xml`、`panel_route.xml` 與圖示／字串。規劃及首頁的草稿與整合內容沒有獨立 Git 基準，`RouteFlowTest` 也依賴未追蹤的 QA 與規劃程式，因此保留整合檔於工作樹。
- 行程查詢具名參數與主機測試可獨立驗證。`py -V:Astral/CPython3.14.6 docs/Verify-SavedTripSql.py` 通過 4 項 SQLite 測試（涵蓋隔離查詢、外鍵和交易回滾），已提交 `3f59f07`，範圍為 SQL 與測試腳本。Room 接線與裝置驗證留在整合階段。
- 首頁、我的行程、個人中心共用有圖示、標籤與選取狀態的底部導覽。首頁用同一張主卡呈現規劃入口，近期行程在下一區。行程安排先顯示摘要、提醒、導航入口與站點卡，再顯示地圖、天氣及管理操作。每站選單涵蓋重新排序、停留時間、休息、移除與 Google Maps。共用導航選單涵蓋下一站、完整行程或分段，以及單一景點。沿用既有估算、儲存及外部地圖確認。
- 更新 `RouteFlowTest` 的站點列、旋轉、地圖失敗重試與選單斷言，加入從選單重排、插入休息點形成兩個路段、個別景點和路段開啟前的確認。整合測試另查三個主頁的選取狀態。初次 Debug 檢查已產出 APK 且 56 項 JVM 測試通過，Lint 發現兩處樣式間距屬性僅支援 API 26 以上，已改用 API 24 可用的各邊間距。
- 以 AGENTS.md 的 JBR／Wrapper 加 `--offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process`，確認其他 Daemon 閒置後依序驗證。修正後 `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug` 成功（1 分鐘），單元測試沿用本輪 56 項全數通過的結果，Lint 0 錯誤、59 警告。Debug APK 為 `com.example.wheretogo`，9,459,424 bytes。加 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 成功（1 分 8 秒）。QA APK 為 `com.example.wheretogo.qa`，9,446,060 bytes。測試 APK 649,085 bytes，包含新版 `RouteFlowTest`，instrumentation 只指向 QA。APK ZIP 完整性、Debug／QA 內建景點資產比對、45 份資源 XML 解析及布局 ID 檢查、`git diff --check` 均通過。
- ADB 沒有連線裝置。下一步先用獨立 QA 驗收底部導覽切換、系統返回與 TalkBack，再檢查窄畫面、大字體與旋轉。以一站與五站以上的行程檢查排序、停留、休息、刪除與儲存，以及下一站、分段及單點 Google Maps 和地圖重試。裝置測試與人工操作待驗證。介面與測試依賴尚未提交的整合檔，整組留在工作樹。

## 2026-12-07 V2.1 介面與效能基準

- 使用者回報改版前核心功能已操作通過。工作樹包含既有 V2.0 整合修改，改版以該工作樹為基準。原始碼核對 Activity、輸入框、按鈕、出發地下拉選單、回饋 Service／BroadcastReceiver、我的行程 ContentProvider、成功動畫及 Room 操作與頁面停留紀錄。
- 改版前於可用 4,646 MiB RAM、確認既有 Gradle Daemon 閒置後，以 AGENTS.md 的 JBR／Wrapper 加 `--offline --no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process :app:assembleDebug :app:testDebugUnitTest` 建構成功（38 秒）。56 項 JVM 測試全部通過，Debug APK 7,981,855 bytes。ADB 無連線裝置，冷啟動、滑動及記憶體的裝置基準待測。XML 靜態基準（節點數／最大深度，未展開 include）：登入 18／5、首頁 13／4、規劃 69／6、個人中心 16／4、路線 32／3。
- 共用 Material 3 配色、間距、文字、按鈕、欄位、卡片、警示與路線向量資源，`:app:assembleDebug` 成功（50 秒），本機提交 `1018752`。
- 八個頁面的改版已接到既有操作。會員欄位加入即時提示，首頁最多顯示三筆當前帳號最近儲存的行程，沿用 ContentProvider 開啟詳情。規劃加入三步驟、可收合選填區及固定操作列，路線加入摘要、警示與時間軸。行程清單顯示日期、出發地、估算時間及站點數。個人中心分組呈現帳號、回饋及資料來源。共用系統安全區與 IME padding。
- 頁面階段執行 `:app:assembleDebug :app:testDebugUnitTest`。首次測試編譯發現新 DAO 方法需同步更新測試替身，補齊後建構成功（46 秒），56 項 JVM 測試通過。XML 解析、單檔重複 ID 及 Git 空白檢查通過。獨立共用頁面資源提交 `06755d5`。涉及既有未提交的 V2.0 會員、規劃、路線與 Room 整合檔留在工作樹。
- 效能與重構：景點卡片共用列、重用現有 View 並更新勾選狀態，單列 XML 從 5 個節點／3 層降至 4 個節點／2 層。含固定操作列與分類卡片的規劃頁從 69／6 增至 76／7，登入從 18／5 降至 16／5，路線從 32／3 降至 29／3。地圖預先投影標記與路徑，同視窗重試只取缺少的圖磚，離開畫面取消舊結果。新北景點成功下載結果跨畫面共用 10 分鐘，天氣沿用既有有界快取。帳號、行程與 Provider 共用 `accounts.db` 的 Room 實例，查詢仍在工作執行緒，沿用 schema 2 與既有遷移。
- 主機 JBR 25.0.2 排程實測：使用等同 App 的 250 筆景點及 24 組出發條件，改版前後各執行三個 JVM 程序，每程序暖機 9,600 次並取九批各 4,800 次的中位數，再比較三程序中位數。每次自動排程由 107.91 µs 降至 79.47 µs（約 26.4%），24 組條件共選出 110 站，站點順序、各段時間、距離與已知費用摘要一致。本機提交 `79e7b45`。這組數字只涵蓋主機上的同步排程。裝置記憶體、畫面切換、網路延遲和捲動流暢度待測。
- `:app:assembleDebug :app:testDebugUnitTest` 成功（62 秒），56 項 JVM 測試零失敗、錯誤或略過。保留原有夜間主題設定並共用 V2.1 主題後，最終 Debug 增量建構成功（14 秒，單元測試輸入未變更）。`py -V:Astral/CPython3.14.6 docs/Verify-SavedTripSql.py` 另通過 4 項主機 SQLite 測試。合併 QA 旗標的首次建構在任務解析時找不到 `testDebugUnitTest`，已分開執行 Debug 回歸與 QA 編譯。
- 最終 `:app:assembleDebug :app:testDebugUnitTest :app:lintDebug` 成功（100 秒）。56 項 JVM 測試全過，Lint 0 錯誤、51 警告，主要為 API 28 標題屬性、未引用資源及 Kotlin 慣用寫法。最初離線 Lint 缺少固定版本的檢查依賴，以既有 Maven 來源補齊後重驗。依檢查結果移除四處重複背景繪製，並調整向量圖相容屬性及行程卡片文字資源。
- Debug `app/build/outputs/apk/debug/app-debug.apk` 為 `com.example.wheretogo`，版本 2.1／3，9,437,892 bytes。`-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 成功（46 秒）。整理 XML 空白後，`-PisolatedQa=true :app:assembleDebug :app:assembleQa :app:assembleQaAndroidTest` 最終封裝成功（21 秒）。QA APK 9,437,896 bytes，`com.example.wheretogo.qa`，版本 2.1／3。測試 APK 625,864 bytes，已查驗 instrumentation 只指向 QA。三份 APK 的 ZIP 完整性及 Debug／QA 的內建景點資產一致性檢查通過。
- ADB 未發現裝置。集中驗證期間可用約 3.7–4.2 GiB，Pixel 8 配置 2 GiB 客體記憶體，還需宿主與圖形開銷，延續既有裝置驗收暫停決定。下一步是在有已連線裝置與配置符合門檻的獨立 QA 環境執行裝置測試及人工回歸。重點包括字體放大、窄畫面、橫向鍵盤、旋轉與返回、原始帳號與行程的相容性、回饋廣播與操作紀錄，以及 OSM、導航和天氣的實際操作。冷啟動、長清單捲動及地圖記憶體的前後數字仍待裝置量測。

## 2026-12-03 期末課程合規補強

- 七項課程元件原始碼複審均有正式接入。`FeedbackService` 寫入 Room 後發出套件內廣播，`ProfileFeedbackModel` 在 20 秒後保留待確認請求並接受遲到結果。`SavedTripProvider` 仍由「我的行程」透過 `ContentResolver` 查閱。登入及規劃保留文字輸入、實際按鈕和可展開的 Material 出發地下拉選單。行程及回饋確認寫入後共用 `CompletionAnimation` 的原生 ViewPropertyAnimator。ViewModel 每次成功只消費一次動畫，系統關閉動畫時只顯示確認文字，畫面停止時取消動畫並復原外觀。
- OSM 著作權署名及連結置於底圖框內。個人中心提供交通部觀光署與新北市政府觀光旅遊局的資料集名稱、修訂日或上架年份，以及授權連結。沿用新北市 JSON 線上搜尋，並標示與北台灣內建目錄不同的涵蓋範圍。企畫書原列 Nominatim 及選用 Overpass，現行差異見 [規劃資料來源](PLANNING_DATA_SOURCES.md)。
- 另從內建目錄加入極東公園、東港榕樹公園、南方澳遊客中心三個候選，保留三芝遊客中心。在符合時間、預算、距離與可判讀營業時間時提供途中建議，須點選加入。自動排程成功與既有行程更新成功新增 `auto_arrange_route`、`update_trip` 使用事件。沿用現有資料庫與遷移。
- 低記憶體驗證於 4,615 MiB 可用 RAM 下順序執行，使用 `--no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process`。`':app:testDebugUnitTest' --tests 'com.example.wheretogo.RestAreaTest' ':app:assembleDebug'` 成功（62 秒），實際跑 2 項休息點測試，零失敗、錯誤或略過。第一次呼叫的 PowerShell 參數未引用而在任務解析時停止，修正引號後通過。XML 解析及 `git diff --check` 通過。Debug APK `app/build/outputs/apk/debug/app-debug.apk`，版本 2.0／2，9,403,667 bytes。休息點模型與測試本機提交 `edb1206`；與既有未提交功能共用的整合檔保留於工作樹。
- 裝置驗收仍暫停，未啟動模擬器或重建既有 QA APK。恢復後先以獨立 QA 套件驗證兩處成功動畫與停用動畫、回饋延遲及 Room 寫入、OSM 署名與授權連結，再檢查線上與離線範圍、不加入或加入休息點的路線、事件寫入及 A～F 展示流程。新北市資料取代企畫書原列搜尋服務的說明需納入簡報。

## 2026-12-03 V2.0 接續

12/02 最後一輪在 Codex 關閉時中斷，Gradle 未留下成功結束紀錄，接續時確認輸出仍為上一版。已依原規格保留工作樹和 2 GB 可用 RAM 門檻。

| 項目 | 目前狀態 |
| --- | --- |
| 250 筆景點、離線匯入、推薦與自動排程 | 初版資產及匯入腳本已提交 `1cbcbe2`。V2.0 接續補上 Room 版本檢查與重複、損壞匯入的獨立測試。 |
| 出發條件、單向時間、手動編輯 | 維持原有定位授權及 Asia/Taipei。已修正進入規劃後出發時間跨過當下分鐘就失效的問題，也允許手動行程超支後顯示提醒及儲存。 |
| 儲存、分享與相容性 | 繼續使用 `accounts.db` schema 2 和原有 1→2 遷移。新快照保存各段原估算分鐘，舊快照仍可讀。分享先預覽與確認，由使用者在 Android 分享面板自行選擇對象。 |
| 地圖、導航與天氣 | 延用 V2.0 預覽、分段 Google Maps 和 Open-Meteo 邏輯。最新版仍待裝置驗證。 |

- 本次以既有 JBR、`--no-daemon --max-workers=1 -Pkotlin.compiler.execution.strategy=in-process` 執行 `:app:testDebugUnitTest :app:assembleDebug`，55 項 JVM 測試全部通過。測試涵蓋跨日、單向總時間、分段導航、快照相容與天氣時段。獨立 QA 的 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 亦已成功編譯。
- 最終增量建構成功，涵蓋同座標景點與休息點標記、定位硬體選用及行程草稿恢復。Debug 為 `com.example.wheretogo`（9,402,035 bytes），獨立 QA 為 `com.example.wheretogo.qa`（9,402,043 bytes），兩者均為 2.0／2。QA 測試 APK 為 `com.example.wheretogo.qa.test`（625,864 bytes）。Debug 和 QA APK 內的 `assets/attractions.json` 均與專案資產逐位元組一致。247 筆官方匯入資料中，61 筆有可辨識的票價、116 筆有公布營業資料、23 筆可依抵達時間計算營業狀態。
- 已驗證的 V2.0 模型與單元測試提交為 `1d0180c`。涉及整合與裝置驗證的程式及測試保留於工作樹。下個優先項目為裝置驗收。
- 本輪未啟動 Pixel 8，延續裝置 QA 暫停決定。上一輪 Android 系統服務重啟後可用 RAM 約 1.9 GB，低於 2 GB 門檻。裝置驗收時先確認可用 RAM 與獨立 QA 套件，再執行 `CatalogImportTest`、`SavedTripMigrationTest`、規劃與完整行程流程。資料庫遷移、離線操作、定位及拒絕權限、分享面板、實際導航與天氣、冷啟動和頁面切換效能均待驗收。

## 2026-12-02 V2.0 正式交付開發

- 已盤點並沿用本機會員、帳號隔離、我的行程、個人中心、意見回饋、OSM 與 Open-Meteo。
- 離線目錄已從交通部觀光署資料產生，包含既有景點共 250 筆。新北 60、臺北 50、桃園 50、宜蘭 40、新竹縣 20、新竹市 10、基隆 20。批次匯入方式與資料限制見 [規劃資料來源](PLANNING_DATA_SOURCES.md)。
- 景點使用獨立 Room `attractions.db` schema 1。APK 目錄按官方來源修訂時間匯入，景點和版本標記在同一交易內更新。既有 `accounts.db` schema 2 延用原遷移，舊行程快照 v1、v2 可讀，V2.0 新行程使用快照 v3。
- 已接入日期時間、僅在主動點選時請求前景概略位置、加權推薦、單向機車粗估、自動規劃、順序與停留時間編輯、休息點、餐飲預留、帳號範圍內確認更新及預覽後分享。舊行程的出發時間若未記錄，畫面保留未記錄狀態。
- 已接入 OSM 路線摘要自動載圖、直線順序示意、標記詳情、Google Maps 機車模式連結及分段、Open-Meteo 抵達時段預報和短時間快取。上述項目目前正在執行建構與單元驗證。
- 本機效能數值與裝置操作尚未量測。裝置 QA 仍沿用暫停決定和 2 GB 可用 RAM 門檻。前一批系統服務重啟的紀錄保留下方。

## 2026-12-02 期末衝刺

已核對專案內 12 頁企畫書的功能章節、既有 A～H 對照及目前程式。以下狀態以工作樹為準，舊紀錄保留在下方。

| 範圍 | 實作現況與待驗證 |
| --- | --- |
| A／B 會員和首頁 | 本機 Room 註冊、登入、登入保留與登出已存在。首頁已接「我的行程」。使用者 12/02 初測首頁與既有登入狀態正常。 |
| C 條件設定 | 可選四個常用起點，或依名稱、地址搜尋新北市官方觀光景點作為起點。時間、每人預算、選填的交通預留費與多選偏好可一併設定。出發地及費用隨行程快照保留。 |
| D 景點選擇 | 本機依條件推薦與搜尋、線上新北市景點搜尋、勾選與取消已接入。線上來源為新北市官方資料，以名稱或地址在手機篩選，選擇可跨搜尋與畫面重建保留。 |
| E／F 路線與詳情 | 既有建議順序、按需 OSM 地圖、單點外部地圖與 Open-Meteo。新增可選的三芝遊客中心休息建議，重算時間並隨行程保存。無相容地圖 App 時可開啟瀏覽器的 Google Maps 路線頁。使用者 12/02 初測排序及 Open-Meteo 正常。 |
| G 我的行程 | 接上同一 `accounts.db` 的新增表遷移、登入帳號範圍、儲存及重開詳情。保留景點座標、參觀順序和原始估算說明。經使用者明確授權，已加入確認後刪除目前帳號單筆行程的入口。詳情透過 App 內部唯讀 ContentProvider 查詢。 |
| H 個人中心與課程要求 | 個人中心提供帳號、我的行程、App 資訊、登出和本機意見回饋。Room 保存主要操作與頁面停留時間。使用者觸發短時 Service 儲存回饋，完成後由私有 BroadcastReceiver 顯示結果。外部分享方案因可能將任意回饋內容送給未指定第三方而遭自動審核拒絕，目前回饋保留在本機且排除備份。 |

- 估算以往返直線距離折算交通時間，加入的休息點計入停留。預算檢查使用已知入場費及使用者填寫的交通預留額。未知線上景點票價與其他未填金額未計入。行程快照 v1 仍可讀取，含交通預留額時使用 v2。天氣維持查詢當下附近整點預報。
- 新北市開放資料可免費使用，固定目錄在規劃工作階段快取，關鍵字與帳號留在裝置。公開 Nominatim 的共享限流及服務切換條件未具備。現有來源為 [新北市官方景點資料集](https://data.ntpc.gov.tw/datasets/b3a30a19-4b89-4da2-8d99-18200dc5dfde) 及 [三芝遊客中心](https://newtaipei.travel/zh-tw/attractions/detail/109609)。
- 12/02 使用者初測 45 項單元測試全過，Pixel 8 API 35 可開啟與安裝執行 App，基本規劃及天氣有結果。此證據早於本輪修改。
- 12/02 中段 Wrapper `:app:assembleDebug :app:testDebugUnitTest` 成功（49 秒），Debug APK 9,155,077 bytes，47 項 JVM 測試零失敗、零錯誤、零略過。另以 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 成功（48 秒），已確認 APK 套件分別為 `com.example.wheretogo.qa`、`com.example.wheretogo.qa.test`。兩次均採單 worker 及 in-process Kotlin 編譯。啟用 QA 參數時 Debug 單元測試任務不可用，因此分兩次順序執行。
- 12/02 主機 `py -V:Astral/CPython3.14.6 docs/Verify-SavedTripSql.py` 的 4 項測試均通過。修改的規劃 XML 可解析，`git diff --check` 通過。新北市景點 API 以 HTTPS 回傳 200，測得 509 筆。線上資料客戶端已提交 `bc0467f`，排序及休息點邏輯已提交 `2617d87`。
- 12/02 中段在 Pixel 8 API 35 新安裝獨立 QA 套件，`am instrument -w` 執行套件識別、Room 遷移、會員資料庫和空表單點擊共 6 項，`OK (6 tests)`。遷移測試使用臨時資料庫。ADB 座標操作腳本受鍵盤和捲動影響，人工流程尚未驗收。一般 Debug 套件未安裝覆蓋。
- 12/02 完整批次的 `:app:assembleDebug :app:testDebugUnitTest` 成功（59 秒），47 項 JVM 測試零失敗、零錯誤、零略過，Debug APK 9,161,222 bytes。另以 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 成功（48 秒），QA 和測試 APK 已更新至獨立套件。
- 12/02 完整批次的 `SprintFlowTest` 首次在 Pixel 8 啟動時中斷，instrumentation 回報程序結束，同時 Android system log 顯示多個系統程序因系統重啟而結束。未觀察到 App 例外堆疊，也未取得案例通過證據。裝置隨後恢復，主機連續檢查約 1.9 GB 可用 RAM，依專案門檻暫緩重跑。
- 使用者已指示暫停裝置 QA。本次啟動的 Pixel 8 在桌面停留時已關閉，保留其既有資料與獨立 QA 套件。出發地、交通預算與導航備援批次僅執行低記憶體建構及單元測試。
- 12/02 最新 `:app:assembleDebug :app:testDebugUnitTest` 成功（56 秒），51 項 JVM 測試零失敗、零錯誤、零略過。Debug APK 為 `app/build/outputs/apk/debug/app-debug.apk`（9,167,562 bytes）。同一低記憶體配置的 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest` 成功（48 秒），兩個 QA APK 已保留在建構輸出。出發地篩選、預留交通費、快照相容與導航網址的邏輯已提交 `4278feb`。此輪未執行裝置測試。
- App 整合與端到端測試程式完整保留在工作樹。合併暫存這批檔案的本機提交因包含尚未跑完的 Android QA 而遭自動審核拒絕。獨立驗證的資料、排序與預算邏輯已有本機提交。
- 恢復裝置驗證時，在可用 RAM 達 2 GB 且確認目標為 Pixel 8 API 35 後，更新獨立 QA APK，再執行 `am instrument -w -e class com.example.wheretogo.SprintFlowTest,com.example.wheretogo.auth.SavedTripMigrationTest com.example.wheretogo.qa.test/androidx.test.runner.AndroidJUnitRunner`。接著驗證線上景點、交通預算、天氣、外部導航與完整展示操作。

## 1. 專案整體狀態與最近更新時間

更新：2026-11-15（Asia/Taipei）。Android App 使用 Kotlin、XML、Room；依專案企畫書及 A～H UI 逐步實作。日常採 16 GB RAM 低記憶體模式，不啟動 Android Studio GUI 或模擬器。下表狀態分開記錄實作與各項驗證；**建構通過不等於完成驗收**。完整既有紀錄保存在 [歷史紀錄](DEVELOPMENT_HISTORY_2026-11-15.md)，其中舊下一步與舊 IDE 建議已由本檔和 AGENTS.md 取代。

## 2. 最近完成的工作

- 外部地圖：各景點入口及沒有可用 App 的提示已接入；由外部 App 設定導航，非多點道路導航。URI 邏輯及測試已提交 `eb30a9b`；畫面串接仍是既有未提交檔案的一部分。
- 獨立 QA：`app/build.gradle.kts` 新增 `.qa` build type，只有指定 `-PisolatedQa=true` 時 instrumentation 才指向 QA。Debug 與 QA 測試 APK 均已編譯；QA 尚待裝置驗證。
- 本次整理持久協作規則及狀態入口；保留先前紀錄與所有既有程式變更。
- 路線與規劃裝置測試共用 QA 前提：只允許獨立 QA package、已存在的帳號資料庫及有效的 `qa_` 帳號 session；條件不符時略過，不能當作通過。修改位於先前未追蹤的測試檔及新測試輔助檔，尚待裝置執行。
- 目的地天氣的 WMO 代碼辨識元件已實作，未知代碼保持 UNKNOWN；建構及單元測試通過。完整天氣流程仍待裝置驗證。
- 天氣查詢與行程畫面已實作：使用者主動查詢各景點，顯示查詢時最近整點預報、地點時區、氣溫、天氣及前一小時降雨機率；缺值、失敗、取消、有限快取與重試均有處理。行程尚無出發／抵達時間，不能推稱抵達時預報。來源與授權連結已標示；裝置及實際 UI 驗證仍待完成。
- 天氣資料層、單元測試及 Gson 依賴以獨立 index 精確建立本機 commit `e71d69f`；提交前檢查四個檔案的 staged diff，提交後確認正式 index 無暫存，並比對既有 Gradle、規劃、路線與天氣畫面共八個檔案雜湊不變。未 push。
- 新增獨立抵達時間計算元件：在明確提供出發 epoch 及每段交通／停留分鐘數時，計算各站抵達時間，拒絕負數及運算溢位；已建構與單元測試通過。尚未接入既有行程、出發時間輸入或天氣 UI，不代表抵達時間預報已完成。
- 時間輸入來源與完整性模型已實作：使用者出發時間須含明確時區；各段交通及停留必須標示使用者輸入、外部服務估算或具說明的系統預設。缺項明確回報，不填補預設；完整時沿用既有時間計算並保留來源，溢位明確回報。僅供程式模型使用，未顯示預測抵達時間。
- 天氣預報時間選取已加上 30 分鐘最大距離檢查；當逐時資料有缺口或超出相鄰時間範圍時回報不可用，不以相距過遠的預報冒充目標時段。建構及單元測試通過；裝置驗證仍待集中執行。
- 行程保存第一階段：已實作保存快照與帳號範圍操作介面，沿用現有條件及景點模型，保留景點順序、名稱／座標／地址與估算說明；記憶體替身測試跨帳號讀取／刪除、輸入驗證及快照獨立性。尚未接 Room、session 或 UI，沒有實際持久化。
- 使用者已選擇沿用 `accounts.db` 並提供非破壞性 migration。已完成版本化行程快照編解碼，拒絕未知版本、未知欄位及損壞資料，並測試資料往返；**尚未實作或啟用資料庫 migration**，會員資料與備份設定均未變更。
- 已準備新增行程表及帳號限定查詢的 SQL；使用既有 v1 會員 schema 在主機記憶體 SQLite 測試，涵蓋會員保留、跨帳號存取／刪除、外鍵限制、表格衝突及交易失敗回滾。這不是 Android Room migration 驗證，SQL 尚未接入正式資料庫；有行程的帳號會被外鍵限制刪除，避免隱性連帶刪除行程。

## 3. 功能進度表

狀態用語：尚未開始、開發中、已實作待測試、建構通過、單元測試通過、裝置驗證通過、完成驗收。下表同列多種狀態，以限定實際驗證範圍。

| 功能 | 狀態與範圍 | 尚缺 |
| --- | --- | --- |
| A 會員 | 已實作；先前建構、單元及裝置流程驗證通過 | 使用者人工驗收；相關程式仍未提交 |
| B 首頁 | 開發中；規劃入口及登出已接 | 我的行程、個人中心等 |
| C 出遊條件 | 部分已實作、建構與單元測試通過；先前部分裝置案例分批通過 | 任意出發地搜尋、整體驗收 |
| D 景點 | 本機推薦、搜尋及勾選已實作，建構／單元通過；舊畫面案例分批通過 | 線上搜尋及完整驗收 |
| E 路線與地圖 | 排序、估算、按需 OSM 底圖已實作；建構／相關單元測試通過 | 路線裝置驗證、休息建議；不代表道路導航 |
| F 行程詳情與外部地圖 | 單點外部地圖與天氣查詢畫面已實作、建構及單元測試通過 | 外部地圖與天氣裝置驗證、抵達時間預報、休息點、行程詳情及儲存 |
| G 我的行程 | 開發中：快照、版本化編解碼及帳號範圍操作介面已實作，建構／單元測試通過 | Room migration 與儲存實作、與登入 session 綁定、畫面、程序重啟及裝置驗證 |
| H 個人中心 | 開發中；首頁已有帳號顯示及登出 | 其他企畫書項目 |
| 課程元件 | 尚未開始 | 依實際功能接入並驗證 |

## 4. 建構及測試結果

- 2026-11-15：Wrapper CLI `--no-daemon --max-workers=1 :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest`：`BUILD SUCCESSFUL in 38s`，24 項單元測試本次執行、零 failures/errors/skipped；Debug APK 8,965,727 bytes。完整本機 JBR 與 Wrapper 指令見 AGENTS.md，需在參數後加入上述 task。
- 2026-11-15：同一 Wrapper CLI、同樣資源參數，加 `-PisolatedQa=true :app:assembleQa :app:assembleQaAndroidTest`：`BUILD SUCCESSFUL in 34s`；這是編譯，不是裝置測試。
- 2026-11-15：同一 Wrapper CLI、同樣資源參數，加 `-PisolatedQa=true :app:assembleQaAndroidTest`：`BUILD SUCCESSFUL in 35s`，4 tasks 執行；QA session 防護已編譯，未執行裝置測試。此階段只改裝置測試，不重跑不受影響的單元測試。
- 2026-11-15：相同 `:app:assembleQaAndroidTest` 再執行以驗證共用 QA 前提，`BUILD SUCCESSFUL in 41s`，4 tasks 執行；僅編譯，裝置測試仍待執行。
- 2026-11-15：Wrapper CLI 同上，使用 `--no-daemon --max-workers=1 '-Pkotlin.compiler.execution.strategy=in-process' :app:assembleDebug :app:testDebugUnitTest`：`BUILD SUCCESSFUL in 52s`，26 項單元測試、0 failures/errors/skipped；Debug APK 8,965,727 bytes，22:13:56。第一次未引用含點號的 PowerShell 參數，Gradle 誤認為 task、未進編譯；修正引號後通過。
- 2026-11-15：相同資源參數執行 `:app:assembleDebug :app:testDebugUnitTest`，`BUILD SUCCESSFUL in 2m 6s`，41 tasks 執行；29 項單元測試、零 failures/errors/skipped，Debug APK 7,713,555 bytes（22:24:04）。天氣資料層含解析測試；網路與 UI 尚未驗證。
- 2026-11-15：同一 Wrapper CLI 使用 `--no-daemon --max-workers=1 '-Pkotlin.compiler.execution.strategy=in-process' :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest`，`BUILD SUCCESSFUL in 1m 19s`，71 tasks 執行；30 項單元測試零 failures/errors/skipped，測試 APK 僅編譯。之後加入來源及授權連結，以相同資源參數執行 `:app:assembleDebug :app:testDebugUnitTest`，`BUILD SUCCESSFUL in 16s`；單元測試 up-to-date，Debug APK 9,105,991 bytes（22:32:24）。
- 2026-11-15：相同 Wrapper CLI 資源參數執行 `:app:assembleDebug :app:testDebugUnitTest` 驗證抵達時間元件與邊界修正，`BUILD SUCCESSFUL in 36s`，9 tasks 執行；33 項單元測試、零 failures/errors/skipped，Debug APK 9,105,991 bytes（22:41:28）。這是純計算元件，尚未執行裝置測試。
- 2026-11-15：相同 Wrapper CLI、`--no-daemon --max-workers=1 '-Pkotlin.compiler.execution.strategy=in-process' :app:assembleDebug :app:testDebugUnitTest`，`BUILD SUCCESSFUL in 39s`，9 tasks 執行；36 項單元測試、零 failures/errors/skipped，Debug APK 9,105,991 bytes（22:48:30）。來源與缺值模型為純計算程式，未執行裝置測試。
- 2026-11-15：相同 Wrapper CLI 資源參數及 `:app:assembleDebug :app:testDebugUnitTest` 驗證預報時間缺口邊界，`BUILD SUCCESSFUL in 37s`，9 tasks 執行；37 項單元測試、零 failures/errors/skipped，Debug APK 9,105,991 bytes（22:51:00）。未執行裝置測試。
- 2026-11-15：相同 Wrapper CLI、`--no-daemon --max-workers=1 '-Pkotlin.compiler.execution.strategy=in-process' :app:assembleDebug :app:testDebugUnitTest`，`BUILD SUCCESSFUL in 38s`，9 tasks 執行；41 項單元測試、零 failures/errors/skipped，Debug APK 9,105,991 bytes（22:58:34）。行程保存使用記憶體替身測試，Room 與裝置未驗證。
- 2026-11-15：相同 Wrapper CLI 資源參數及 `:app:assembleDebug :app:testDebugUnitTest`，`BUILD SUCCESSFUL in 38s`，9 tasks 執行；43 項單元測試、零 failures/errors/skipped，Debug APK 9,105,991 bytes（23:05:24）。涵蓋快照順序與估算說明往返、未知版本／欄位及損壞資料；未執行裝置測試。
- 2026-11-15：`py -V:Astral/CPython3.14.6 docs/Verify-SavedTripSql.py` 在主機記憶體 SQLite 3.53.1 執行 4 項測試通過；相同 Wrapper CLI 資源參數及 `:app:assembleDebug :app:testDebugUnitTest` 顯示 `BUILD SUCCESSFUL in 39s`，43 項單元測試零失敗／略過，Debug APK 9,105,991 bytes（23:08:42）。尚未進行 Android SQLite／Room 或裝置測試。
- 使用公開淺水灣景點座標向 Open-Meteo 執行一次 HTTPS 查詢，回傳 Asia/Taipei 和各 48 筆逐時欄位；這是服務回應檢查，不等於 Android 裝置網路驗證。服務免費方案限非商業用途與流量額度，見 [使用條款](https://open-meteo.com/en/terms)及[授權](https://open-meteo.com/en/licence)。
- 先前 23 項通過是新增 ExternalMapTest 前的結果；較新的實際執行共 24 項。歷史會員／規劃裝置結果及中斷紀錄見歷史檔。
- 路線、外部地圖按鈕、QA 隔離與最新測試 APK：**待裝置驗證**。未將使用者人工操作標為通過。

## 5. 已知問題與風險

- Pixel 8 曾顯示 ADB offline；不反覆啟動或修復，集中測試時再安全處理。不得清除、重設、覆蓋資料或登出現有帳號。
- 規劃條件與勾選目前僅為 Activity 暫存，冷啟動或離開流程無法保證草稿保留。
- QA 裝置測試須先確認裝置、套件及獨立 QA session；RouteFlowTest 和 PlanningFlowTest 已共用 QA package 與帳號查核，但該防護尚待裝置驗證。
- 天氣流程及 UI 尚待裝置驗證，包括無網路、部分資料、取消／重建、授權連結與重試；單機間隔及短暫快取不能保證跨裝置遵守服務流量上限。現行預報不是抵達時間預報。
- 天氣資料層的 Gson 依賴已使用獨立 index 安全提交；天氣畫面控制器與資源依賴先前未提交的規劃、路線畫面，仍保留未提交，避免混入歷史工作。
- 個別與整趟估算使用直線距離假設；本機三筆景點並非線上搜尋。線上來源及政策前提見 [資料來源](PLANNING_DATA_SOURCES.md)。
- 抵達時間資料不足：目前沒有使用者出發日期／時刻，交通只有「直線距離 × 1.5、45 km/h」的整趟粗略估算（2026-12-21 依使用者指示由 25 km/h 調整為較接近實際的機車速度；`TravelEstimate.AVERAGE_KMH`、畫面說明字串及 `V2RouteTest` 預期值同步更新），三個景點的 60 分鐘停留是系統預設，並非使用者輸入或道路服務結果。現階段不可把它們宣稱為可靠抵達時間。
- 會員 `accounts.db` 目前為 Room version 1；行程儲存尚無持久化實作。正式資料庫方案須先設計非破壞性遷移或資料隔離，並確認帳號範圍及備份一致性；不得用 destructive migration 或清除資料避開問題。
- 2026-11-15 靜態資料流檢查：條件 → 本機推薦／勾選 → `RoutePlanner` 距離排序 → 行程清單／地圖／天氣選點已接；條件變更會移除不再符合的勾選。排序仍只從 `PlanningCatalog.attractions` 解析 ID，未來線上搜尋結果不能直接沿用，否則會被當作不存在；行程保存快照尚未接收此路線，行程詳情與「我的行程」尚未完成。這是原始碼檢查，非本次裝置測試。
- Room 方案已由使用者選定沿用 `accounts.db`，必須以明確的非破壞性遷移保留會員；需使用隔離的測試資料庫驗證舊帳號完整保留、帳號隔離、交易及重啟，未完成前不得宣稱遷移驗證通過。禁止 destructive migration 或清除資料。
- 待後續產品決策：可由使用者逐段輸入（控制度高但操作較多）、使用清楚標示的現有粗略估算及預設（容易使用但誤差可能大），或接入符合零付費及使用條件的道路服務（可能受額度、可用性及機車路線支援限制）。需確認選擇與 UI 呈現後才接入抵達時間預報；此階段不擅自選用。

## 6. 尚未提交的變更

依 2026-11-15 的 `git status`：會員、首頁、規劃、路線／地圖、天氣畫面、資源、Gradle／QA 設定及裝置測試均有既有未提交修改與新增檔案；`.vscode/` 亦為既有未追蹤內容。不要整批提交或覆寫；每次重新檢查狀態。專案外 `../HW.zip` 不得加入。

## 7. 下一個優先開發功能

依已選定的 `accounts.db` 方案實作非破壞性 migration、帳號範圍查詢及隔離測試，保留既有備份排除設定；在隔離裝置測試通過前不要將未驗證的 migration 接入正式帳號開啟流程。線上景點、保存快照接線及行程詳情仍未完成；暫停擴充抵達時間模型及其天氣整合。

## 8. 後續待辦事項

1. 完成需求內其餘功能；避免把假資料或示意畫面當成真實資料。
2. 累積相關功能後集中驗證路線、外部地圖與 QA 版本；先確定裝置／套件及資料隔離。
3. 完成帳號範圍內的行程保存、重新查看、刪除與程序重啟驗證，再做整合及展示流程驗收。
4. 每個功能或重要階段更新此檔，記錄日期、實際指令、結果、風險及下一步；詳細舊證據留在歷史檔。
