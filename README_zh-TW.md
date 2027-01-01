<p align="center">
  <img src="preview/logo.png" width="180" alt="KataGO Android 標誌" />
</p>

<h1 align="center">KataGO Android</h1>

<p align="center">
  <strong>Jetpack Compose + Fluent UI 圍棋客戶端，內建 KataGo 引擎，支援自行新增 AI 提供商、棋局解說與工具呼叫</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/platform-Android%20arm64--v8a-green" alt="platform" />
  <img src="https://img.shields.io/badge/KataGo-1.19.0-blue" alt="KataGo" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.20-purple" alt="Kotlin" />
  <img src="https://img.shields.io/badge/AGP-8.13.2-orange" alt="AGP" />
  <img src="https://img.shields.io/badge/license-MIT-lightgrey" alt="license" />
</p>

<p align="center">
  <a href="README.md">简体中文</a> • <strong>繁體中文</strong>
</p>

<p align="center">
  <a href="#功能">功能</a> •
  <a href="#預覽">預覽</a> •
  <a href="#超級儲存庫結構">超級儲存庫</a> •
  <a href="#快速開始">快速開始</a> •
  <a href="#建置">建置</a> •
  <a href="#ai-解說架構">AI 解說</a> •
  <a href="#ai-提供商設定">提供商設定</a>
</p>

---

## 概覽

KataGO Android 是一款內建 KataGo 引擎的 Android 圍棋（Weiqi / Baduk）客戶端，支援本機 CPU / GPU 對弈，以及由使用者自行設定 AI 提供商驅動的棋局解說、覆盤、錯題訓練、對話問答與工具呼叫。應用程式採用「對局 / 覆盤 / 設定」底部導覽，覆盤頁內建棋譜庫、整盤報告、AI 教練與棋步筆記。

本儲存庫是一個**超級儲存庫（super-repo）**：以 vendor copy 的形式整合所有必要元件，可直接在儲存庫內修改 KataGo、clvk 等原始碼（僅 `arm64-v8a`）。

> **應用程式版本：** 1.0.6（versionCode 20270102）· **KataGo：** 1.19.0（上游 `master` 的 vendor copy，含本機 Android 補丁）· **平台：** 僅 `arm64-v8a`

---

## 功能

- **人機對弈：** 9 / 13 / 19 路棋盤、選擇執黑或執白、讓子、虛著、悔棋、終局數子與全螢幕勝負結果頁。
- **對弈準備與 Human SL 棋力設定：** 從模型清單選擇「對弈」後會先進入準備頁，可設定 9 / 13 / 19 路棋盤、執黑或執白，也可直接切換到讀局選擇存檔。若載入的是 KataGo Human-SL 棋力模型（應用程式會讀取權重頭部自動辨識），準備頁會額外顯示棋力設定：可選「現代業餘」「AI 時代前的業餘棋風」或「職業棋手」；前兩者依目標級位（20 級–9 段）設定水準，職業風格依參考年份檔位（1800–2023）選擇年代。啟動引擎時應用程式會將所選檔案寫入產生的 `humanSLProfile` 設定，不會修改原始模型檔；實際棋力也會受搜尋深度等參數影響。
- **雙引擎：**
  - CPU `libkatago.so` — 透過 `exec()` 啟動獨立程序，使用 GTP 管線通訊；
  - GPU `libkatago_opencl.so` — 以 shared library 形式由 JNI 載入應用程式程序內（避免 linker namespace 限制），同樣使用 GTP 管線通訊。
- **GPU 加速（clvk）：** 透過 Vulkan 執行 OpenCL；標準版使用轉送 stub，可匯入或在應用程式內下載完整 `libOpenCL.so`（clvk），驅動程式無法使用時自動退回 CPU。在「設定 → 引擎設定」中還提供實驗性的「強制 GPU 使用 FP16 計算」開關：開啟後下一局會在產生的引擎設定中寫入 `openclUseFP16 = true`，即使 GPU 預設未啟用 FP16 也強制使用 FP16 計算；關閉後不寫入該設定，由調校自動決定；原本預設啟用 FP16 的調校不受影響（可能出現精度下降或相容性問題）。
- **自訂參數檔與自訂調校（實驗性）：**
  - 「設定 → 分析參數」底部的「使用自訂參數檔（實驗性）」開啟後，原有滑桿與數值編輯會被停用，引擎改用外置儲存 `Download/KataGO-AOS/params/analysis.cfg` 中的設定；首次啟用時自動產生預設檔案（含目前搜尋量、思考時長、執行緒數等設定），可直接編輯後在對局與分析中生效，檔案為空或無法讀取時退回滑桿設定。
  - 「設定 → 引擎設定」中的「使用自訂調優參數（實驗性）」開啟後，會把快取目錄 `opencltuning/` 中最新的 OpenCL 調優檔案複製到 `Download/KataGO-AOS/params/tuning.txt`；若外置檔案不存在，可在該卡片中從本機匯入調優檔案（需包含 `VERSION=` 首行）。GPU 對局啟動時會透過 `openclTunerFile` 直接載入該檔案。
- **重點研究（KataGo `focus`）：** 輪到你且引擎閒置時，點擊棋盤工具列的準星按鈕進入重點研究；可設 50%–90% 的定向投入比例（預設 75%），再點選一個合法空點作為重點著法。被選點顯示琥珀色準星，狀態列即時顯示該手訪問數與黑方勝率；再次點其他空點可即時改選。定向訪問是加在常規搜尋之上的額外訪問，不計入根節點訪問數或常規 visits/playouts 上限，但仍消耗思考時間並受最大思考時長限制。研究中點擊棋盤只選點、不落子；再點高亮準星或狀態列的「結束研究」恢復普通分析。
- **對局分析（勝率曲線 / 變化圖）：** 點擊棋盤工具列的分析圖示開啟全螢幕「對局分析」頁（目前局面尚無分析資料時會先啟動引擎分析）。「勝率曲線」依手數記錄黑方勝率，可點擊或拖曳曲線、拖曳滑桿或使用 ±1 按鈕回看任意一手，未分析的位置保留為空缺；「變化圖」依編號展示引擎從目前局面推演的後續著法，可逐步前進或後退，退到第 0 手即回到原局面。窄螢幕採用棋盤在上、控制區在下的配置，寬螢幕自動切換為棋盤與資料左右雙欄。
- **底部導覽（對局 / 覆盤 / 設定）：** 主導覽採用底部導覽列，可在「設定 → 介面設定」調節底部導覽列不透明度與模糊半徑；窄螢幕與寬螢幕下分別使用底部欄 / 側邊導覽。
- **覆盤與棋譜庫：** 「覆盤」頁可匯入 SGF（≤ 2 MB，9 / 13 / 19 路主線），也可直接覆盤已儲存的對局；棋譜庫支援依名稱搜尋、收藏、多選刪除（只移除覆盤庫紀錄，不刪原存檔、筆記與分析資料）、匯出 SGF，並可標記「我執黑 / 我執白 / 都不是」。
- **覆盤回放與試下：** 覆盤介面支援第一手 / 最後一手、自動播放 / 暫停、跳轉到指定手、上一失誤 / 下一失誤；可切換候選點顯示與歸屬（ownership）熱圖，並可進入「試下」模式在棋盤上擺變化（不儲存，退出即放棄）。
- **整盤報告：** 彙整 AI 一致率、平均勝率損失、平均目損、關鍵好手、分階段失誤 / 有效手數，以及依嚴重程度（正常 / 值得關注 / 疑似失誤 / 嚴重失誤 / 重大失誤）標註的失誤清單，點擊條目可跳轉到對應手數；支援匯出 Markdown 報告（含逐手局面資料、診斷標籤與搜尋次數）。統計僅計入前後均至少搜尋 32 次的棋步，階段依棋盤大小粗分，與 AI 首選吻合的著法不判錯。
- **AI 覆盤教練：** 在已設定 AI 提供商的前提下，可按「通俗易懂 / 入門 / 進階 / 高級」講解水準產生「單手講解」或「整盤總結」，並支援圍繞目前局面繼續追問；開啟「整盤分析完成後自動總結」前會提示傳送內容與可能產生的費用，講解儲存在本機，追問對話僅暫時保留。
- **AI 棋步筆記：** 棋步筆記支援 Markdown 編輯與預覽；完成整盤分析後，可按「關鍵棋步」或「全部棋步」一鍵產生 AI 筆記建議，預覽並勾選後全部或部分追加到原筆記（已有筆記保留，AI 內容以分隔線追加）。
- **錯題訓練與成長：** 彙整已分析對局中的本人失誤產生錯題（標註手數、階段、勝率損失與目數損失），支援收藏、重練與練習：在棋盤上落子作答後由 KataGo 驗證，命中首選或損失不超過 2 個百分點且不超過 1 目（有資料時）即判為正確；可按全部 / 收藏 / 待重練 / 記錄 / 統計篩選，統計頁展示分階段表現、失誤特徵頻次與跨局趨勢。已驗證作答僅統計近 1,000 次並儲存在本機，訓練資料在外部目錄不可用時退回應用程式內部儲存空間。
- **覆盤佇列：** 長棋局的整盤分析在背景以前景服務（`specialUse`，帶喚醒鎖）執行，面板與通知顯示排隊、分析中、暫停、失敗等狀態與預計剩餘時間，支援暫停、恢復、重試、重新分析與取消；分析中斷後可重試補完剩餘局面。
- **對局結束介面：** 終局改為全螢幕結果頁，展示勝 / 負 / 和徽章、結果（含對手認輸）、手數、用時、執子與棋盤路數，以及終局局面。
- **對手搜尋量上限（KataGo `visitCapContempt`，實驗性教學模式）：** 在「設定 → 分析參數」中把對手建模為每個局面只搜尋 N 次。`0`（預設）關閉；有效值為 `2` 或更大，滑桿範圍 0–128，點擊數值可手動輸入至 1024。建議上限明顯高於搜尋執行緒數，過近時介面會警告。開啟後自動追加 `useNoisePruning = false` 與 `valueWeightExponent = 0`，對局頂欄顯示「對手上限 N」。該假設會同時影響引擎下棋與分析的勝率/目差，可能讓引擎面對更強對手時處於劣勢，不適合當作預設分析口徑。
- **引擎記錄與效能診斷：** 點擊棋盤工具列的終端圖示開啟「引擎記錄與效能」。記錄頁即時顯示附相對時間戳的引擎與 GTP 通訊記錄，預設跟隨最新輸出，向上捲動可查看歷史；疑似路徑、URL、權杖或密碼等敏感片段會自動去識別化並截斷。效能頁顯示目前或上次搜尋的 `visits/s`、根節點造訪次數、搜尋時間，以及整個應用程式行程的常駐記憶體 RSS 與執行緒數（包含行程內的 OpenCL 引擎，不含獨立執行的 CPU 引擎）。在「設定 → 引擎設定」中還可開啟啟動時顯示引擎記錄，或在 GPU 崩潰鎖定後手動解除停用限制（不會強制啟用 GPU）。
- **AI 助手（預設關閉）：**
  - **不預設任何廠商**，由使用者點擊「新增提供商」自行填寫提供商名稱、介面協定、API Key、Base URL 與「使用的模型ID」（如 `gpt-4o-mini`、`deepseek-chat`）；
  - 支援 OpenAI 相容介面、Anthropic Claude 原生介面、Google Gemini 原生介面，以及 Cloudflare Workers AI（填寫 Account ID、API Token 與模型名）；
  - 支援刪除提供商（含二次確認彈窗，取消不會更動設定）、測試連線、故障自動轉移與多輪上下文對話；
  - **自訂提示詞：** 在「設定 → AI 助手 → 自訂提示詞」中可為對局講解、全域分析、覆盤教練和問答補充風格、術語或重點關注；自訂內容只作補充，不替換事實依據與輸出規則，啟用後會隨請求傳送給所選服務商，並隨設定備份一起匯出 / 還原；
  - 設定儲存在本機，並隨加密設定備份匯出/還原。
- **AI 工具呼叫（Function Calling）：** AI 可在回答前呼叫 6 個即時工具取得 KataGo 分析與棋局資料：
  - `get_katago_analysis` — 目前局面整體分析：黑/白勝率、目差、根節點訪問量、utility、最佳著手及變化圖；
  - `get_katago_candidates` — KataGo 候選落點排行：訪問量與佔比、勝率、目差、先驗、utility、變化圖；
  - `get_katago_pv` — 依候選排名或座標取得主變化圖（PV）；
  - `get_board_state` — 目前完整棋盤配置與落子紀錄；
  - `get_game_info` — 棋盤路數、手數、行棋方、玩家執子、貼目、提子數及分析是否對應目前局面；
  - `get_move_history` — 最近棋譜及每步記錄到的黑方勝率。
- **Token 預設更充裕：** 新建提供商單次最大 Token 預設 **4096**，可依需求調整；路由會將此設定實際套用到請求。
- **失誤自動偵測：** 依 KataGo 回報的歷史勝率波動自動判斷重大失誤/一般失誤，僅在必要時呼叫 AI，節省 Token 與費用。
- **請求佇列與路由：** 優先順序「使用者主動請求 > 重大失誤 > 轉折點 > 一般失誤 > 戰鬥 > 好棋」，自動捨棄過期請求；支援手動、自動、輪詢、最快、品質優先（BEST）、故障轉移等策略。**不包含模型計費/價格估算，也不存在 CHEAPEST 路由。**
- **安全與統計：** API Key 使用 Android Keystore + AES-GCM 加密儲存；`AiUsageManager` 只統計請求數、Token 消耗與延遲，不做費用估算，也不參與路由。
- **棋盤與介面體驗：**
  - 俯視木紋棋盤、立體棋子、座標標籤（A–T / 數字）；棋盤間距可調並自動配合安全區域；
  - 落子採用「點擊預覽 → 再次點擊確認」防誤觸；
  - 落子動畫只做輕微下落淡入，不再整盤縮放或棋子回彈，且會先暫停背景分析避免掉幀；可在設定中關閉動畫；
  - 內建 6 個落子音效樣本，落子被接受後隨機輪換播放並帶輕微音量、音高變化，不會連續重複同一個樣本；落子預覽、虛著和存檔回放不播放，載入失敗時靜默且不延遲落子，可在「設定 → 對局設定」關閉「落子音效」；
  - 支援顯示手數、AI 思考時的候選點/訪問佔比、AI 建議落點高亮、AI 助手對話與全螢幕指導模式；
  - 棋盤工具列提供手數、重點研究、對局分析和引擎記錄四個快捷圖示；棋盤區域以徽章即時顯示黑白雙方的提子數；
  - 對局介面提供全螢幕 / 退出全螢幕按鈕：全螢幕時隱藏系統列與所有面板，只保留棋盤和退出全螢幕按鈕，支援雙指縮放棋盤、拖動平移，並可在縮放後一鍵重設縮放；退出全螢幕後自動恢復並重設縮放；
  - 可在「設定 → 對局設定」開啟「對局時隱藏棋盤的其他按鈕」：開啟後對局介面只保留棋盤和全螢幕按鈕，其餘按鈕與面板全部隱藏，關閉開關即可恢復；
  - 棋盤在直向下的尺寸只由頁面穩定約束決定，不隨狀態列/AI 氣泡增減而抖動；
  - 輸入法彈出時設定頁與輸入彈窗自動避讓鍵盤，不留下大塊空白；
  - 摺疊螢幕展開、平板或橫向時自動切換為「左側完整棋盤 + 右側 AI 解說/指導/操作」雙欄配置。
- **棋手資料與個人化：** 在「設定 → 介面設定」中可為玩家與 AI 分別設定顯示名稱和頭像：從相簿選圖並裁切頭像、移除頭像或重設名稱。個人化區域支援自訂背景圖片（選擇、裁切或移除）、背景模糊、遮罩明暗、棋盤不透明度、棋盤間距，以及底部導覽列的不透明度與模糊半徑。
- **對局與模型管理：** 手動存檔與自動存檔分開列出；自動存檔預設每手寫入獨立恢復點，可調整為每 1–20 手一次，悔棋撤回的分支不會殘留在恢復點中；支援儲存/讀取對局、從存檔繼續對弈、本機匯入或網路下載模型。網路模型清單同時抓取 katagotraining.org 的常規網路與「Extra Networks」中的 Human-Trained 網路（單獨標記），下載清單快取於本機。
- **操作確認與防誤觸：** 虛著、悔棋及開始新對局前會顯示確認提示；悔棋確認支援勾選「目前對局不再提示」，開始新對局前會提醒先儲存目前棋局。
- **設定備份：** 設定與 AI 提供商設定（含加密的 API Key）可匯出為加密 ZIP 並還原；還原時舊欄位會被安全忽略。
- **引擎容錯與相容性：** 啟動失敗自動重試並顯示診斷資訊；所有原生函式庫按 16 KB 頁面大小對齊，相容 Android 15/16+ 的 16 KB 記憶體頁面裝置。
- **支持作者與交流群：** 「設定 → 關於」提供「支持作者」贊賞入口與 QQ 交流群（可複製群號或透過連結加入群聊）。
- **多語言：** 简体中文、繁體中文、English、日本語、한국어、Deutsch（新增功能文案均提供 6 種語言翻譯）。

---

## 預覽

以下為應用程式實際執行截圖：

| 截圖 | 介面說明 |
|:----:|----------|
| <img src="preview/preview_12.jpg" width="200" alt="首頁：模型清單" /> | **首頁 · 模型清單**<br>深色主題首頁列出已下載的模型（檔名與大小，涵蓋 Human-SL 與不同規模的 kata1 權重），每項右側可一鍵「開始對弈」；下方還有匯入、下載模型與重新整理清單的入口。 |
| <img src="preview/preview_3.jpg" width="200" alt="對弈準備：Human SL 棋力設定" /> | **對弈準備 · Human SL 棋力設定**<br>從模型進入對弈前的準備頁：選擇 9 × 9、13 × 13 或 19 × 19 棋盤與執黑/執白；Human-SL 模型額外提供棋風與目標級位設定，可載入棋局或開始對弈。 |
| <img src="preview/preview_1.jpg" width="200" alt="對局主介面：重點研究選點" /> | **對局主介面 · 重點研究選點**<br>19 路對局進行中：棋盤即時疊加候選點與訪問佔比，頂部顯示雙方提子徽章、手數與重點研究提示；底部是虛著、悔棋、手數、準星、對局分析和引擎記錄工具按鈕，以及玩家/AI 頭像、勝率條與用時。 |
| <img src="preview/preview_13.jpg" width="460" alt="大螢幕適配：橫向三欄對局介面" /> | **大螢幕適配 · 橫向三欄對局**<br>大螢幕橫向配置：左側集中顯示返回、工具列、雙方頭像與用時、勝率條、提子、儲存與新對局；中間為完整的大尺寸 19 路棋盤；右側放置虛著、悔棋與行棋狀態提示，讓對局資訊與操作分區排列，充分利用橫向空間。 |
| <img src="preview/preview_4.jpg" width="200" alt="選擇存檔：手動與自動存檔" /> | **選擇存檔 · 手動/自動存檔**<br>存檔選擇器以「手動存檔」「自動存檔」標籤切換，每筆記錄顯示棋盤縮圖、日期時間、棋盤路數、手數與執子方，右側可刪除。 |
| <img src="preview/preview_2.jpg" width="200" alt="對局分析：勝率曲線" /> | **對局分析 · 勝率曲線**<br>全螢幕分析目前對局：上方棋盤依手數回放，下方顯示黑方勝率曲線、手數滑桿與 ±1 步進，可切換為「變化圖」查看引擎推演。 |
| <img src="preview/preview_15.jpg" width="200" alt="覆盤：棋譜庫" /> | **覆盤 · 棋譜庫**<br>「覆盤」頁頂部可匯入 SGF，並提供「錯題訓練與成長」入口；支援依名稱搜尋、收藏與多選，棋譜庫以縮圖列出每局的時間、路數、手數與結果（如 W+33.0、B+R）。 |
| <img src="preview/preview_16.jpg" width="200" alt="覆盤：AI 教練" /> | **覆盤 · AI 教練**<br>覆盤介面中棋盤依手數回放並標註手數與勝率，下方手數滑桿支援 ±1 步進；在「KataGo / 整盤報告 / AI 教練 / 棋步筆記」標籤中切換到 AI 教練，可切換「單手講解」「整盤總結」，查看目前局面分析以及實際走法與預測走法的比較。 |
| <img src="preview/preview_17.jpg" width="200" alt="錯題訓練：錯題清單" /> | **錯題訓練 · 錯題清單**<br>彙整已分析對局中的本人失誤：頂部顯示題數、正確率與統計口徑；可按「全部 / 收藏 / 待重練 / 記錄 / 統計」篩選，每道錯題標註手數、階段、勝率損失與目數損失，支援「開始練習 / 重練」與收藏。 |
| <img src="preview/preview_18.jpg" width="200" alt="錯題訓練：分階段統計" /> | **錯題訓練 · 分階段統計**<br>「統計」頁依布局、中盤、收官三個階段展示失誤手數佔比與平均勝率損失，並列出「與首選相距較遠」「目損」「打吃」「提子」「勝率反轉」「棋形緊湊」等薄弱點參考頻次。 |
| <img src="preview/preview_5.jpg" width="200" alt="引擎記錄與效能：記錄" /> | **引擎記錄與效能 · 記錄**<br>即時捲動顯示附相對時間戳的引擎與 GTP 協定記錄，搜尋輪次、`→` / `←` 通訊方向與 `info` 搜尋統計清晰可見，敏感內容會去識別化並截斷。 |
| <img src="preview/preview_6.jpg" width="200" alt="引擎記錄與效能：效能分析" /> | **引擎記錄與效能 · 效能分析**<br>查看上次或目前搜尋的 `visits/s`、根節點造訪次數與搜尋時間，以及應用程式行程的常駐記憶體 RSS 和執行緒數。 |
| <img src="preview/preview_11.jpg" width="200" alt="引擎啟動：載入與診斷記錄" /> | **引擎啟動 · 載入與診斷記錄**<br>開始對弈時的引擎啟動頁：顯示載入動畫與「正在啟動引擎…」，開啟啟動記錄後底部即時輸出 clvk/OpenCL 裝置初始化與調優參數載入資訊。 |
| <img src="preview/preview_8.jpg" width="200" alt="設定：分析參數" /> | **設定 · 分析參數**<br>調整每手搜尋量、每手最大思考時長、搜尋執行緒數、PV 分析長度、神經網路批次大小，以及實驗性的「對手搜尋量上限」。頁面底部還提供「使用自訂參數檔（實驗性）」開關：開啟後上述滑桿與數值編輯將被停用，引擎改用外置儲存 `Download/KataGO-AOS/params/analysis.cfg` 中的設定（首次啟用時自動產生預設檔案，可直接編輯）。 |
| <img src="preview/preview_7.jpg" width="200" alt="設定：引擎設定" /> | **設定 · 引擎設定**<br>選擇引擎（自動 / GPU / CPU）後，可設定「強制使用 GPU」「從已有模型複製調優參數」「強制 GPU 使用 FP16 計算（實驗性）」「顯示啟動記錄」等開關；FP16 項會說明其會寫入 `openclUseFP16` 以及可能帶來的精度與相容性影響。另提供「使用自訂調優參數（實驗性）」：開啟後自動把快取中的 OpenCL 調優檔案複製到外置儲存 `Download/KataGO-AOS/params/tuning.txt`，檔案缺少時可從本機匯入調優檔案，GPU 對局會透過 `openclTunerFile` 直接載入該檔案。 |
| <img src="preview/preview_14.jpg" width="200" alt="設定：AI 助手" /> | **設定 · AI 助手**<br>「AI 助手」設定頁：開啟後可按「僅重大失誤」等策略自動分析，選擇優先使用的提供商、失敗時自動切換、棋盤中顯示 AI 講解、停用 AI 思考，並可填寫自訂提示詞補充講解風格與關注點。 |
| <img src="preview/preview_9.jpg" width="200" alt="設定：介面設定與個人化" /> | **設定 · 介面設定與個人化**<br>切換主題與語言，設定棋盤間距、自訂背景圖片（選擇/裁切/移除）、遮罩明暗、棋盤不透明度與背景模糊；下方還提供棋手資料與頭像設定。 |
| <img src="preview/preview_10.jpg" width="200" alt="設定：關於" /> | **設定 · 關於**<br>展示應用程式圖示、版本與建置資訊、GitHub 專案連結，以及內建引擎 KataGo 1.19.0 · OpenCL (clvk/Vulkan) 與技術堆疊。 |


---

## 技術堆疊

| 層級 | 技術 |
|------|------|
| UI | Jetpack Compose + Fluent UI |
| 建置 | Gradle 8.13 + AGP 8.13.2（Release 啟用 R8 混淆與資源壓縮） |
| 非同步 | Kotlin Coroutines + Flow |
| 網路 | HttpURLConnection |
| 儲存 | SharedPreferences + Android Keystore |
| 引擎 | KataGo（`KataGo/cpp`，`USE_BACKEND=OPENCL`） |
| GPU | clvk（在 Vulkan 上執行 OpenCL） |

---

## 超級儲存庫結構

本儲存庫直接內嵌各上游專案的 vendor copy，以便直接在超級儲存庫內修改 `KataGo` 等原始碼；需要同步時由腳本下載乾淨的上游 ZIP，並自動重放儲存庫內保存的本機 Android 補丁。

```
KataGO_Android-source/          # 超級儲存庫（本儲存庫）
├── KataGo/                     # https://github.com/lightvector/KataGo#master 的 vendor copy（含 Android 本機補丁）
├── vulkan-build/clvk/          # https://github.com/kpet/clvk#main 的 vendor copy
├── build-tools/
│   ├── opencl-headers/         # https://github.com/KhronosGroup/OpenCL-Headers#main 的 vendor copy
│   ├── android-toolchain.cmake # arm64-v8a，自動偵測 NDK（r25b 及更新版本）
│   ├── build-android-opencl.sh # 編譯 libkatago_opencl.so
│   ├── build-android.bat       # Windows 一鍵建置 APK（Debug / Release，標準 / 內建驅動）
│   ├── android-clang / android-clang++ # NDK 包裝腳本
│   ├── vendor-patches/         # 本機 Android 補丁（KataGo/clvk），同步時自動重放
│   └── sync-vendor.sh          # 安全同步上游 ZIP 並重放本機補丁（失敗不改動現有目錄）
├── KataGO_Android/             # Android 應用程式專案（Kotlin / Compose）
│   ├── app/src/main/kotlin/com/chuishui/katago/
│   ├── app/src/main/jniLibs/arm64-v8a/
│   └── gradle/
├── preview/                    # 介面截圖與應用程式標誌（logo.png）
├── README.md                   # 简体中文
└── README_zh-TW.md             # 本檔案（繁體中文）
```

---

## 快速開始

### 環境需求

| 工具 | 版本/說明 |
|------|-----------|
| Android SDK | compileSdk 35，minSdk 29，targetSdk 35 |
| Android NDK | r25b 或更新（透過 `ANDROID_NDK` / `ANDROID_NDK_HOME` / `../ndk/android-ndk-r*` 自動偵測；應用程式專案固定使用 `ndkVersion = 27.0.12077973` 僅用於剝離預編譯 `.so` 符號） |
| JDK | 17 或更新（AGP 8.13 要求；Kotlin `jvmTarget` 為 11） |
| Gradle | 8.13（透過專案內 wrapper `./gradlew` 使用） |

### 取得原始碼

```bash
git clone <儲存庫位址> KataGO_Android-source
cd KataGO_Android-source

# 僅在 clvk 上游更新後需要
git -C vulkan-build/clvk submodule update --init --recursive
```

### 編譯 GPU 引擎（選用）

```bash
# 自動偵測 NDK，也可先 export ANDROID_NDK=/path/to/ndk
./build-tools/build-android-opencl.sh
# 產物：KataGO_Android/app/src/main/jniLibs/arm64-v8a/libkatago_opencl.so
```

### 編譯 APK

```bash
cd KataGO_Android
./gradlew assembleDebug
# 標準版產物：KataGO_Android/app/build/outputs/apk/debug/app-debug.apk
```

#### Windows 一鍵建置（bat）

在 Windows 命令提示字元（cmd）中於儲存庫根目錄執行。腳本會自動尋找 JDK、Android SDK 與專案內的 Gradle wrapper，無需 Git Bash：

```bat
rem 標準版 Debug（預設）
build-tools\build-android.bat
rem 內建完整 clvk 驅動程式版 Debug
build-tools\build-android.bat builtin
rem 標準版 / 內建驅動程式版簽署 Release
build-tools\build-android.bat release
build-tools\build-android.bat builtin-release
rem 同時建置兩種 Debug 套件
build-tools\build-android.bat both
```

`both` 最終的 `app-debug.apk` 為內建版，同時會在同一目錄另存 `KataGO-Android-standard-debug.apk` 與 `KataGO-Android-builtin-debug.apk`，並各自附帶對應的 `.idsig` 檔案。Debug 與 Release 均僅啟用 APK Signature Scheme v2 + v3 + v4，停用 v1；v4 的 `.idsig` 旁路簽署檔案需要與 APK 一起保留、分發和安裝。`release` / `builtin-release` 透過環境變數 `KATA_ANDROID_KEYSTORE_PASSWORD` 與 `KATA_ANDROID_KEY_PASSWORD` 讀取簽署口令，可選 `KATA_ANDROID_KEYSTORE`、`KATA_ANDROID_KEY_ALIAS`；`build-tools\build-android.bat help` 可查看全部命令、選項及原始 Gradle 參數透傳。腳本只封裝儲存庫中已有的預編譯 `arm64-v8a` 原生程式庫，不會在 Windows 上重新交叉編譯 KataGo / clvk。

Release 簽署口令只在目前 cmd 視窗生效，先設定再建置（把中文說明換成真實口令）：

```bat
set "KATA_ANDROID_KEYSTORE_PASSWORD=你的金鑰庫口令"
set "KATA_ANDROID_KEY_PASSWORD=你的金鑰口令"
build-tools\build-android.bat builtin-release
```

預設使用 `app/keystore/katago-release.keystore` 與別名 `katago`；如金鑰庫位置或別名不同，再設定 `KATA_ANDROID_KEYSTORE`（金鑰庫路徑）與 `KATA_ANDROID_KEY_ALIAS`。不要把真實口令寫進腳本或提交到 Git。關閉視窗後需重新設定；如確實需要長期保存，可用 `setx` 寫入使用者環境變數，但它以明文保存且只對新開的 cmd 視窗生效。

#### 內建完整驅動版（離線，無需下載驅動程式）

標準版 APK 在 `app/src/main/jniLibs/arm64-v8a/libOpenCL.so` 只封裝精簡的轉送 stub，執行時從 `https://download.chuishui.top/libOpenCL.so` 下載完整驅動程式。

如需內建完整驅動程式、無需下載且隱藏匯入介面的離線包：

```bash
# 完整驅動程式位於 app/builtinLibs/arm64-v8a/libOpenCL.so
# 標準版使用的精簡 stub 仍保留在 app/src/main/jniLibs
./gradlew assembleDebug -PKATA_BUILTIN_CLVK=true
# 或簽署 Release
./gradlew assembleRelease -PKATA_BUILTIN_CLVK=true -PKATA_ANDROID_KEYSTORE_PASSWORD=你的金鑰庫口令 -PKATA_ANDROID_KEY_PASSWORD=你的金鑰口令
```

`KATA_BUILTIN_CLVK=true` 會設定 `BuildConfig.BUILTIN_CLVK=true`；Gradle 的 `prepareBuiltinClvk` 任務在 `merge*JniLibFolders` 前把 `builtinLibs` 暫時覆蓋到 `jniLibs`，封裝後自動還原 stub。執行時 `MainActivity.hasBuiltinDriver()`（`nativeLibraryDir/libOpenCL.so` 是有效 aarch64 ELF 且大於 1 MB）會自動隱藏 **設定 → OpenCL** 與首次啟動的 **Vulkan** 匯入頁，並停用下載/匯入。

Release 簽署（選用，透過 Gradle 屬性設定；未提供則不啟用簽署）：

```properties
KATA_ANDROID_KEYSTORE=/path/to/keystore.jks
KATA_ANDROID_KEYSTORE_PASSWORD=你的金鑰庫口令
KATA_ANDROID_KEY_ALIAS=你的金鑰別名
KATA_ANDROID_KEY_PASSWORD=你的金鑰口令
```

### 匯入模型

將 KataGo 權重檔案（`.bin.gz` / `.txt.gz`）放到裝置儲存空間：

```
/storage/emulated/0/Download/KataGO-AOS/model/
```

也可透過應用程式內檔案選擇器或網路直接匯入。

### GPU / clvk

- **標準版（轉送 stub）：** 需要完整的 clvk 版 `libOpenCL.so`（在 Vulkan 上執行 OpenCL）。請使用本儲存庫配套編譯的 clvk（為適配 KataGo 修改了官方原始碼）。可在應用程式內從 `https://download.chuishui.top/libOpenCL.so` 下載，或透過 **設定 → GPU** 的檔案選擇器匯入 `.zip` / `.so`（可由 `build-tools/install-clvk-lib.sh` 產生）。沒有有效驅動程式時 GPU 模式停用並退回 CPU。
- **內建版（完整驅動程式）：** 驅動程式已隨 APK 封裝，無需匯入；見上面的 `KATA_BUILTIN_CLVK=true` 建置。

```bash
# 使用 clvk CI 建置產物產生可匯入的 zip
./build-tools/install-clvk-lib.sh /path/to/libOpenCL-clvk-arm64-v8a.zip
```

### 16 KB 頁面大小裝置（Android 15/16+）

16 KB 頁面核心上的安裝程式會拒絕 `PT_LOAD` 段仍按 4 KB 對齊的 ARM64 ELF；僅做 APK/ZIP 對齊不夠。本儲存庫已提供 16 KB 相容的原生函式庫，並在每次 Gradle 建置時自動驗證：

- `libkatago.so`（Eigen CPU 執行檔）與 `libkatago_opencl.so`（程序內 JNI 引擎）已使用 NDK r28.2 從儲存庫內 KataGo 原始碼重新編譯，連結參數包含 `-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`。
- 標準版 OpenCL 轉送 shim 已由 `build-tools/opencl-shim/shim.c` 用相同連結參數重編；Compose 相依解析出的 `libandroidx.graphics.path.so` 本身已是 16 KB 對齊。
- 內建的 `app/builtinLibs/arm64-v8a/libOpenCL.so`（clvk 驅動程式）透過 `build-tools/realign-elf-16k.py` 重排了檔案位移並設定 `p_align=0x4000`；載入內容與虛擬位址不變，僅調整檔案位移與對齊。clvk CI 工作流程也加入了 16 KB 連結參數。
- Gradle 任務 `verifyNative16k` 在 `preBuild` 之前檢查所有隨包/內建 `.so`，若存在對齊不正確的 `LOAD` 段會直接令建置失敗。單獨執行：在 `KataGO_Android/` 下執行 `./gradlew :app:verifyNative16k`。

標準版 APK 內建的 CPU / JNI / shim 函式庫均已修復，可直接安裝；其執行時額外下載/匯入的 GPU clvk 驅動程式仍必須是 16 KB 對齊版本，因此 16 KB 裝置如需開箱即用的 GPU，請使用內建驅動程式版。升級修復前產生的舊 Release APK 仍不相容，需要重新建置。

---

<a id="建置"></a>

## 建置

### 建置細節

- **工具鏈：** `build-tools/android-toolchain.cmake` — 僅 `arm64-v8a`，`CMAKE_SYSTEM_NAME=Android`，API 29。
- **引擎 CMake：** `build-tools/build-android-opencl.sh` 執行 `cmake -DUSE_BACKEND=OPENCL -DNDK=...` 與 `ninja`，修補 ELF 的 `DT_FLAGS_1`（清除 PIE）和 `.init_array` garbage，再安裝到 `jniLibs/arm64-v8a`。
- **應用程式：** `KataGO_Android/app/build.gradle.kts` 中 `abiFilters += "arm64-v8a"`，`packaging.jniLibs.useLegacyPackaging = true`；`verifyNative16k` 會在封裝前驗證每個隨包 ELF。
- **Release 最佳化：** `isMinifyEnabled = true`、`isShrinkResources = true`，使用 `proguard-android-optimize.txt` 與專案內 `proguard-rules.pro`（保留 JNI 入口 `KataNative`、所有 `native` 方法及 `ListenableWorker` 子類別建構子）；Lint 在 release 下同樣執行並遇錯即停（`checkReleaseBuilds = true`、`abortOnError = true`）。
- **Kotlin / JVM：** 使用 `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_11) } }`；`gradle.properties` 為 Kotlin 守護程序設定 `kotlin.daemon.jvmargs=-Xmx2048m -XX:-UseParallelGC`，避免低記憶體環境下守護程序啟動失敗。同一專案不要同時執行兩個 Gradle 建置。

### 單元測試

```bash
cd KataGO_Android
./gradlew testDebugUnitTest
```

---

<a id="ai-解說架構"></a>

## AI 解說架構

```
KataGo 引擎（GTP / info 串流）
     ↓
GoMistakeDetector（勝率變化偵測）
     ↓
GoAiEvent → GoAiCoach → GoAiPromptBuilder
     ↓
AiRouter（依事件類型選擇 BEST / AUTO / MANUAL 等）
     ↓
請求佇列（依優先順序執行，捨棄過期請求）
     ↓
AiProvider（OpenAI 相容 / Anthropic / Gemini / Cloudflare Workers AI）
     ↓
工具呼叫迴圈（依需求執行本機工具並回傳結果）
     ↓
AiCommentaryResult → UI
```

`GoAiPromptBuilder` 在啟用「自訂提示詞」時會把使用者補充的要求（最多 2000 字）附加到對局講解、全域分析、覆盤教練與問答的提示詞末尾，並附帶保護說明：只影響語氣、術語、深度與教學重點，不能覆蓋事實依據、輸出格式與工具呼叫規則。

### 失誤自動偵測

`GoMistakeDetector` 依 KataGo 勝率變化決定是否觸發 AI 分析：

| 模式 | 門檻 | 行為 |
|------|------|------|
| OFF | — | 從不自動呼叫 |
| MAJOR_MISTAKES | ≥ 10% | 僅重大失誤 |
| IMPORTANT_MISTAKES | ≥ 5% | 一般失誤 + 重大失誤 |
| AGGRESSIVE | ≥ 3% | 幾乎每步分析 |

### 路由策略

事件類型決定路由策略，並非全域統一選擇：

| 事件 | 策略 | 說明 |
|------|------|------|
| 重大失誤（BLUNDER） | BEST | 優先品質最好的提供商 |
| 一般失誤 / 轉折點 / 戰鬥 | AUTO | 依優先順序排序，失敗自動回退 |
| 好棋（GOOD_MOVE） | AUTO | 依優先順序排序，失敗自動回退（不再依費用選最便宜） |
| 使用者提問 | MANUAL | 在可用提供商中優先使用者指定的提供商 |
| 棋局總結 | AUTO | 依優先順序排序，失敗自動回退 |

`AUTO` 依使用者的提供商優先順序排序，**不考慮模型價格或計費**。本版本已移除費用估算表與 `CHEAPEST` 策略；`AiUsageManager` 只做 Token/延遲統計，不參與路由。

### 節省 Token 的設計

- 僅在勝率損失超過門檻時才自動呼叫 AI；
- 使用精簡 Prompt，一般解說不會無條件傳送完整棋盤 / SGF；
- 請求佇列自動捨棄過期請求；
- 一盤棋通常只需約 5–15 次 AI 請求；
- 全域 / 工具呼叫依需求執行，最多 6 輪工具迴圈，防止無限呼叫。

### AI 的兩種互動模式

**解說模式**（預設，底部精簡面板）

- 依 KataGo 資料（勝率、最佳著、PV、目差）讓模型用白話解釋；
- 呼叫 `GoAiCoach.answer()`，傳送精簡上下文；
- 可透過函式工具讀取目前局面的即時 KataGo 分析，Prompt 要求涉及勝率、形勢、推薦落點時先呼叫工具，禁止編造引擎數值；
- 失誤偵測器發現失誤時自動觸發。

**指導模式**（全螢幕對話，橫向滑動或切換進入）

- 傳送完整棋盤 JSON，讓模型自主推理全域思路，並可依需求呼叫工具核對 KataGo 資料；
- 呼叫 `GoAiCoach.answerGlobal()`，允許更長的生成預算：`reasoningEffort = "high"`、`timeout = 120s`，單次最大 Token 使用使用者的提供商設定（預設 4096）；
- 支援多輪對話並保留上下文；
- 推薦著法用 `[tip]D4[/tip]` 標記，系統會自動在棋盤上高亮；
- Debug 版可查看原始請求、回應摘要與工具呼叫紀錄。

### AI 工具呼叫

互動式提問（解說模式與指導模式）會帶上 6 個工具的原生 Function Calling 定義：

| 工具 | 作用 |
|------|------|
| `get_katago_analysis` | 目前局面根節點分析：黑/白勝率、目差、訪問量、utility、最佳著與變化圖 |
| `get_katago_candidates` | 候選落點排行（可限 1–10 個）：訪問量/佔比、勝率、目差、先驗、utility、PV |
| `get_katago_pv` | 指定候選排名或座標的主變化圖 |
| `get_board_state` | 完整棋盤配置與落子紀錄 |
| `get_game_info` | 路數、手數、行棋方、玩家執子、貼目、提子數與分析對應手數 |
| `get_move_history` | 最近棋譜及每步記錄到的黑方勝率 |

- **即時讀取：** 每次工具執行時擷取最新棋局與 KataGo `info` 串流，多輪呼叫都能看到更新後的分析；
- **避免舊資料誤導：** 若最新分析對應的手數不是目前局面（例如 AI 剛開始思考、資料尚未就緒），工具回傳 `available=false` 並說明原因，不會把上一手的資料冒充目前結果；
- **協定適配：** OpenAI 相容介面使用 `tools` / `tool_calls` / `tool` 訊息；Claude 使用原生 `tool_use` / `tool_result`；Gemini 使用 `functionDeclarations` / `functionCall` / `functionResponse`；Cloudflare Workers AI 透過其 OpenAI 相容的 chat-completions 端點沿用 `tools` 呼叫；
- **安全降級：** 若某個模型不支援工具呼叫，會自動降級為一般問答；未知工具、參數錯誤或工具例外會轉換成模型可讀的錯誤訊息，不會崩潰。

### API Key 安全

- 使用 Android Keystore 儲存 AES-256 主金鑰；
- API Key 加密後以 `iv(12) + ciphertext` 的 Base64 字串儲存；
- 永不以明文寫入原始碼、Git、BuildConfig 或 SharedPreferences。

---

<a id="ai-提供商設定"></a>

## AI 提供商設定

在 **設定 → AI 助手** 中開啟 AI 助手（新安裝預設關閉），然後：

1. 點擊「新增提供商」，填寫**提供商名稱**並選擇介面協定：OpenAI 相容介面、Anthropic Claude 原生介面、Google Gemini 原生介面或 Cloudflare Workers AI（選擇後可直接填寫 Account ID（32 位十六進位）或完整 Base URL，模型名如 `@cf/meta/llama-3.3-70b-instruct-fp8-fast`）；
2. 填寫 **API Key、Base URL、使用的模型ID**（不再提供任何預設廠商、預設位址或預設模型）；
3. 最大 Token 預設 **4096**，可依需求調整；Temperature、優先順序、是否允許自動分析/問答也可自行設定；
4. 可先「測試連線」，再儲存；儲存後列出該提供商；
5. 提供商列按鈕依序為 **測試 / 刪除 / 設定**（刪除在設定左側）；點擊刪除先彈出確認方塊，確認後才移除，取消不會更動設定；
6. 可新增多個提供商；「優先使用提供商」選擇自動或某個已設定且啟用的提供商，開啟故障回退後，一個失敗會自動切換到其他可用提供商；
7. 頁面下方「自訂提示詞」可啟用並填寫補充要求（最多 2000 字），儲存後對後續 AI 請求生效，可隨時恢復預設；該內容會隨請求傳送給所選服務商，請勿填寫敏感資訊。

> 本應用程式不包含任何預設的官方或第三方廠商項目；你需要自行擁有相應服務的 API Key 並填寫其相容端點與模型 ID。模型計費、價格估算相關邏輯已從路由與用量統計中移除。

---

## Vendor 同步流程

`build-tools/sync-vendor.sh` 的安全同步流程：

1. 將上游 ZIP 下載到儲存庫內暫存工作目錄，驗證 ZIP 完整並完全解壓；
2. 依序自動重放 `build-tools/vendor-patches/` 中 KataGo、clvk 等元件的本機補丁；
3. 等所有元件都準備好後才替換現有目錄（舊目錄先備份，失敗會回滾）；下載、解壓或補丁衝突時不會改動現有 vendor 原始碼。

本機補丁由 `git apply` 套用，不依賴外部 `patch` 命令。補丁內容、目前對應上游基線及衝突時的更新方法見 [`build-tools/vendor-patches/README.md`](build-tools/vendor-patches/README.md)。

```bash
# 在 Git Bash 或 Linux/macOS 中同步上游並自動重放本機補丁（需要網路、curl/wget + unzip + git）
./build-tools/sync-vendor.sh

# 腳本不會自動暫存或提交；檢查同步結果
git status --short -- KataGo vulkan-build/clvk build-tools/opencl-headers
git diff --stat -- KataGo vulkan-build/clvk
```

上游預設分支：KataGo 為 **`master`**，clvk 與 OpenCL-Headers 為 **`main`**。若上游修改了本機補丁涉及的程式碼導致補丁無法套用，腳本會報錯退出並保持原 vendor 不變；此時先更新對應補丁再重試。若腳本提示部分新增上游檔案被巢狀 `.gitignore` 隱藏，請依提示先 `git add -f` 這些檔案再提交。

> 如果之後想改用 `git subtree`：
> `git subtree add --prefix=KataGo https://github.com/lightvector/KataGo.git master --squash`

---

## 授權

- 應用程式原創程式碼與專案自製落子音效：**MIT License**，見根目錄 [LICENSE](LICENSE)；應用程式內亦隨包附帶完整授權文本。
- 第三方元件：KataGo、clvk、OpenCL Headers、Eigen、AndroidX / Jetpack Compose、Kotlin、Compose Fluent UI、Cropify 等分別遵循各自授權。
- 完整第三方聲明、音效來源與各相依元件授權說明見隨應用程式打包的 [THIRD_PARTY_NOTICES.md](KataGO_Android/app/src/main/assets/licenses/THIRD_PARTY_NOTICES.md)，`assets/licenses/` 中亦附帶 MIT、Apache-2.0 完整文本。

## 致謝

- [KataGo](https://github.com/lightvector/KataGo) — lightvector
- [clvk](https://github.com/kpet/clvk) — 在 Vulkan 上執行 OpenCL
- Khronos OpenCL Headers

---

<p align="center">
  <a href="README.md">切換至简体中文版本 →</a>
</p>
