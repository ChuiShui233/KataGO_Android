<p align="center">
  <img src="preview/logo.png" width="180" alt="KataGO Android 标志" />
</p>

<h1 align="center">KataGO Android</h1>

<p align="center">
  <strong>Jetpack Compose + Fluent UI 围棋客户端，内置 KataGo 引擎，支持棋局解说与工具调用</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/platform-Android%20arm64--v8a-green" alt="platform" />
  <img src="https://img.shields.io/badge/KataGo-1.19.0-blue" alt="KataGo" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.20-purple" alt="Kotlin" />
  <img src="https://img.shields.io/badge/AGP-8.13.2-orange" alt="AGP" />
  <img src="https://img.shields.io/badge/license-MIT-lightgrey" alt="license" />
</p>

<p align="center">
  <strong>简体中文</strong> • <a href="README_zh-TW.md">繁體中文</a>
</p>

<p align="center">
  <a href="#功能">功能</a> •
  <a href="#预览">预览</a> •
  <a href="#超级仓库结构">超级仓库</a> •
  <a href="#快速开始">快速开始</a> •
  <a href="#构建">构建</a> •
  <a href="#ai-解说架构">AI 解说</a> •
  <a href="#ai-提供商配置">提供商配置</a>
</p>

---

## 概览

KataGO Android 是一款内置 KataGo 引擎的 Android 围棋（Weiqi / Baduk）客户端，支持本地 CPU / GPU 对弈，以及由用户自行配置 AI 提供商驱动的棋局解说、复盘、错题训练、对话问答与工具调用。应用采用「对局 / 复盘 / 设置」底部导航，复盘页内置棋谱库、整盘报告、AI 教练与棋步笔记。

本仓库是一个**超级仓库（super-repo）**：以 vendor copy 的形式聚合所有必要组件，可直接在仓库内修改 KataGo、clvk 等源码（仅 `arm64-v8a`）。

> **应用版本：** 1.0.6（versionCode 20270102）· **KataGo：** 1.19.0（上游 `master` 的 vendor copy，含本地 Android 补丁）· **平台：** 仅 `arm64-v8a`

---

## 功能

- **人机对弈：** 9 / 13 / 19 路棋盘、选择执黑或执白、让子、虚着、悔棋、终局数子与全屏胜负结果页。
- **对弈准备与 Human SL 棋力设定：** 从模型列表选择「对弈」后先进入准备页，可设置 9 / 13 / 19 路棋盘、执黑或执白，也可直接切换到读局选择存档。若载入的是 KataGo Human-SL 棋力模型（应用会读取权重头部自动识别），准备页会额外显示棋力设置：可选「现代业余」「AI 时代前的业余棋风」或「职业棋手」；前两者按目标级位（20 级–9 段）设定水平，职业风格按参考年份档位（1800–2023）选择年代。启动引擎时应用会把所选档案写入生成的 `humanSLProfile` 配置，不修改原始模型文件；实际棋力还会受搜索深度等参数影响。
- **双引擎：**
  - CPU `libkatago.so` — 通过 `exec()` 启动独立进程，使用 GTP 管道通信；
  - GPU `libkatago_opencl.so` — 以 shared library 形式由 JNI 加载到应用进程内（避免 linker namespace 限制），同样使用 GTP 管道通信。
- **GPU 加速（clvk）：** 通过 Vulkan 运行 OpenCL；标准版使用转发 stub，可导入或在应用内下载完整 `libOpenCL.so`（clvk），驱动不可用时自动回退 CPU。在「设置 → 引擎设置」中还提供实验性的「强制 GPU 使用 FP16 计算」开关：开启后下一局会在生成的引擎配置中写入 `openclUseFP16 = true`，即使 GPU 默认未启用 FP16 也强制使用 FP16 计算；关闭后不写入该配置，由调优自动决定；原本默认启用 FP16 的调优不受影响（可能出现精度下降或兼容性问题）。
- **自定义参数文件与自定义调优（实验性）：**
  - 「设置 → 分析参数」底部的「使用自定义参数文件（实验性）」开启后，原有滑块与数值编辑会被禁用，引擎改用外置存储 `Download/KataGO-AOS/params/analysis.cfg` 中的配置；首次启用时自动生成默认文件（含当前搜索量、思考时长、线程数等设置），可直接编辑后在对局与分析中生效，文件为空或不可读时回退到滑块配置。
  - 「设置 → 引擎设置」中的「使用自定义调优参数（实验性）」开启后，会把缓存目录 `opencltuning/` 中最新的 OpenCL 调优文件复制到 `Download/KataGO-AOS/params/tuning.txt`；若外置文件中不存在，可在该卡片中从本地导入调优文件（需包含 `VERSION=` 首行）。GPU 对局启动时会通过 `openclTunerFile` 直接加载该文件。
- **重点研究（KataGo `focus`）：** 轮到你且引擎空闲时，点击棋盘工具栏的准星按钮进入重点研究；可设 50%–90% 的定向投入比例（默认 75%），再点选一个合法空点作为重点着法。被选点显示琥珀色准星，状态行实时显示该手访问数与黑方胜率；再次点其他空点可即时改选。定向访问是加在常规搜索之上的额外访问，不计入根节点访问数或常规 visits/playouts 上限，但仍消耗思考时间并受最大思考时长限制。研究中点击棋盘只选点、不落子；再点高亮准星或状态行的「结束研究」恢复普通分析。
- **对局分析（胜率曲线 / 变化图）：** 点击棋盘工具栏的分析图标打开全屏「对局分析」页（当前局面尚无分析数据时会先启动引擎分析）。「胜率曲线」按手记录黑方胜率，可点击或拖动曲线、拖动滑杆或使用 ±1 按钮回看任意一手，未分析的位置保留为空缺；「变化图」按编号展示引擎从当前局面推演的后续着法，可逐步前进或回退，退到第 0 手即回到原局面。窄屏采用棋盘在上、控制区在下的布局，宽屏自动切换为棋盘与数据左右双栏。
- **底部导航（对局 / 复盘 / 设置）：** 主导航采用底部导航栏，可在「设置 → 界面设置」调节底部导航栏不透明度与模糊半径；窄屏与宽屏下分别使用底部栏 / 侧边导航。
- **复盘与棋谱库：** 「复盘」页可导入 SGF（≤ 2 MB，9 / 13 / 19 路主线），也可直接复盘已保存的对局；棋谱库支持按名称搜索、收藏、多选删除（只移除复盘库记录，不删原存档、笔记与分析数据）、导出 SGF，并可标记「我执黑 / 我执白 / 都不是」。
- **复盘回放与试下：** 复盘界面支持第一手 / 最后一手、自动播放 / 暂停、跳转到指定手、上一失误 / 下一失误；可切换候选点显示与归属（ownership）热图，并可进入「试下」模式在棋盘上摆变化（不保存，退出即放弃）。
- **整盘报告：** 汇总 AI 一致率、平均胜率损失、平均目损、关键好手、分阶段失误 / 有效手数，以及按严重程度（正常 / 值得关注 / 疑似失误 / 严重失误 / 重大失误）标注的失误列表，点击条目可跳转到对应手数；支持导出 Markdown 报告（含逐手局面数据、诊断标签与搜索次数）。统计仅计入前后均至少搜索 32 次的棋步，阶段按棋盘大小粗分，与 AI 首选吻合的着法不判错。
- **AI 复盘教练：** 在已配置 AI 提供商的前提下，可按「通俗易懂 / 入门 / 进阶 / 高级」讲解水平生成「单手讲解」或「整盘总结」，并支持围绕当前局面继续追问；开启「整盘分析完成后自动总结」前会提示发送内容与可能产生的费用，讲解保存在本机，追问对话仅临时保留。
- **AI 棋步笔记：** 棋步笔记支持 Markdown 编辑与预览；完成整盘分析后，可按「关键棋步」或「全部棋步」一键生成 AI 笔记建议，预览并勾选后全部或部分追加到原笔记（已有笔记保留，AI 内容以分隔线追加）。
- **错题训练与成长：** 汇总已分析对局中的本人失误生成错题（标注手数、阶段、胜率损失与目数损失），支持收藏、重练与练习：在棋盘上落子作答后由 KataGo 校验，命中首选或损失不超过 2 个百分点且不超过 1 目（有数据时）即判为正确；可按全部 / 收藏 / 待重练 / 记录 / 统计筛选，统计页展示分阶段表现、失误特征频次与跨局趋势。已验证作答仅统计近 1,000 次并保存在本机，训练数据在外部目录不可用时回退到应用内部存储。
- **复盘队列：** 长棋局的整盘分析在后台以前台服务（`specialUse`，带唤醒锁）执行，面板与通知显示排队、分析中、暂停、失败等状态与预计剩余时间，支持暂停、恢复、重试、重新分析与取消；分析中断后可重试补完剩余局面。
- **对局结束界面：** 终局改为全屏结果页，展示胜 / 负 / 和徽章、结果（含对手认输）、手数、用时、执子与棋盘路数，以及终局局面。
- **对手搜索量上限（KataGo `visitCapContempt`，实验性教学模式）：** 在「设置 → 分析参数」中把对手建模为每个局面只搜索 N 次。`0`（默认）关闭；有效值为 `2` 或更大，滑块范围 0–128，点击数值可手输至 1024。建议上限明显高于搜索线程数，过近时界面会警告。开启后自动追加 `useNoisePruning = false` 与 `valueWeightExponent = 0`，对局顶栏显示「对手上限 N」。该假设会同时影响引擎行棋与分析的胜率/目差，可能让引擎面对更强对手时处于劣势，不适合作为默认分析口径。
- **引擎日志与性能诊断：** 点击棋盘工具栏的终端图标打开「引擎日志与性能」。日志页实时显示带相对时间戳的引擎与 GTP 通信记录，默认跟随最新输出，向上滚动可查看历史；疑似路径、URL、令牌或口令等敏感片段会自动脱敏截断。性能页显示当前或上次搜索的 `visits/s`、根节点访问数、搜索用时，以及整个应用进程的常驻内存 RSS 和线程数（包含进程内 OpenCL 引擎，不含独立运行的 CPU 引擎）。在「设置 → 引擎设置」中还可开启启动时显示引擎日志，或在 GPU 崩溃锁定后手动解除禁用限制（不会强制启用 GPU）。
- **AI 助手（默认关闭）：**
  - **不预置任何默认厂商**，由用户点击「添加提供商」自行填写提供商名称、接口协议、API Key、Base URL 与「使用的模型ID」（如 `gpt-4o-mini`、`deepseek-chat`）；
  - 支持 OpenAI 兼容接口、Anthropic Claude 原生接口、Google Gemini 原生接口，以及 Cloudflare Workers AI（填写 Account ID、API Token 与模型名）；
  - 支持删除提供商（带二次确认弹窗，取消不会改动配置）、测试连接、故障自动转移与多轮上下文对话；
  - **自定义提示词：** 在「设置 → AI 助手 → 自定义提示词」中可为对局讲解、全局分析、复盘教练和问答补充风格、术语或重点关注；自定义内容只作补充，不替换事实依据与输出规则，启用后会随请求发送给所选服务商，并随配置备份一起导出 / 恢复；
  - 配置保存在本机，并随加密配置备份导出/恢复。
- **AI 工具调用（Function Calling）：** AI 可在回答前调用 6 个实时工具获取 KataGo 分析与棋局数据：
  - `get_katago_analysis` — 当前局面总体分析：黑/白胜率、目差、根节点访问量、utility、最佳着手及变化图；
  - `get_katago_candidates` — KataGo 候选落点排行：访问量与占比、胜率、目差、先验、utility、变化图；
  - `get_katago_pv` — 按候选排名或坐标获取主变化图（PV）；
  - `get_board_state` — 当前完整棋盘布局与落子记录；
  - `get_game_info` — 棋盘路数、手数、行棋方、玩家执子、贴目、提子数及分析是否对应当前局面；
  - `get_move_history` — 最近棋谱及每步记录到的黑方胜率。
- **Token 默认更充裕：** 新建提供商单次最大 Token 默认 **4096**，可按需调整；路由会把该配置真正应用到请求。
- **失误自动检测：** 根据 KataGo 报告的历史胜率波动自动判断重大失误/一般失误，仅在必要时调用 AI，节省 Token 与费用。
- **请求队列与路由：** 优先级「用户主动请求 > 重大失误 > 转折点 > 一般失误 > 战斗 > 好棋」，自动丢弃过期请求；支持手动、自动、轮询、最快、质量优先（BEST）、故障转移等策略。**不包含模型计费/价格估算，也不存在 CHEAPEST 路由。**
- **安全与统计：** API Key 使用 Android Keystore + AES-GCM 加密保存；`AiUsageManager` 只统计请求数、Token 消耗与延迟，不做费用估算，也不参与路由。
- **棋盘与界面体验：**
  - 俯视木纹棋盘、立体棋子、坐标标签（A–T / 数字）；棋盘间距可调并自动适配安全区；
  - 落子采用「点击预览 → 再次点击确认」防误触；
  - 落子动画只做轻微下落淡入，不再整盘缩放或棋子回弹，且会先暂停后台分析避免掉帧；可在设置中关闭动画；
  - 内置 6 个落子音效样本，落子被接受后随机轮换播放并带轻微音量、音高变化，不会连续重复同一样本；落子预览、虚着和存档回放不播放，加载失败时静默且不延迟落子，可在「设置 → 对局设置」关闭「落子音效」；
  - 支持显示手数、AI 思考时的候选点/访问占比、AI 建议落点高亮、AI 助手对话与全屏指导模式；
  - 棋盘工具栏提供手数、重点研究、对局分析和引擎日志四个快捷图标；棋盘区域以徽章实时显示黑白双方的提子数；
  - 对局界面提供全屏 / 退出全屏按钮：全屏时隐藏系统栏与所有面板，只保留棋盘和退出全屏按钮，支持双指缩放棋盘、拖动平移，并可在缩放后一键重置缩放；退出全屏后自动恢复并重置缩放；
  - 可在「设置 → 对局设置」开启「对局时隐藏棋盘的其他按钮」：开启后对局界面只保留棋盘和全屏按钮，其余按钮与面板全部隐藏，关闭开关即可恢复；
  - 棋盘在竖屏下的尺寸只由页面稳定约束决定，不随状态栏/AI 气泡增删而抖动；
  - 输入法弹出时设置页与输入弹窗自动避让键盘，不留下大块空白；
  - 折叠屏展开、平板或横屏时自动切换为「左侧完整棋盘 + 右侧 AI 解说/指导/操作」双栏布局。
- **棋手资料与个性化：** 在「设置 → 界面设置」中可为玩家与 AI 分别设置显示名称和头像：从相册选图并裁切头像、移除头像或重置名称。个性化区域支持自定义背景图片（选择、裁切或移除）、背景模糊、遮罩明暗、棋盘不透明度、棋盘间距，以及底部导航栏的不透明度与模糊半径。
- **对局与模型管理：** 手动存档与自动存档分别列出；自动存档默认每手写入独立恢复点，可调整为每 1–20 手一次，悔棋撤回的分支不会残留在恢复点中；支持保存/读取对局、从存档继续对弈、本地导入或网络下载模型。网络模型列表同时抓取 katagotraining.org 的常规网络与「Extra Networks」中的 Human-Trained 网络（单独标记），下载列表缓存于本机。
- **操作确认与防误触：** 虚着、悔棋及开始新对局前会弹出确认提示；悔棋确认支持勾选「当前对局不再提示」，开始新对局前会提醒先保存当前棋局。
- **配置备份：** 设置与 AI 提供商配置（含加密的 API Key）可导出为加密 ZIP 并恢复；恢复时旧字段会被安全忽略。
- **引擎容错与兼容：** 启动失败自动重试并显示诊断信息；所有原生库按 16 KB 页大小对齐，兼容 Android 15/16+ 的 16 KB 内存页设备。
- **支持作者与交流群：** 「设置 → 关于」提供「支持作者」赞赏入口与 QQ 交流群（可复制群号或通过链接加入群聊）。
- **多语言：** 简体中文、繁体中文、English、日本語、한국어、Deutsch（新增功能文案均提供 6 种语言翻译）。

---

## 预览

以下为应用实际运行截图：

| 截图 | 界面说明 |
|:----:|----------|
| <img src="preview/preview_12.jpg" width="200" alt="主页：模型列表" /> | **主页 · 模型列表**<br>深色主题主页列出已下载的模型（文件名与体积，涵盖 Human-SL 与不同规模的 kata1 权重），每项右侧可一键「开始对弈」；下方还有导入、下载模型与刷新列表的入口。 |
| <img src="preview/preview_3.jpg" width="200" alt="对弈准备：Human SL 棋力设置" /> | **对弈准备 · Human SL 棋力设定**<br>从模型进入对弈前的准备页：选择 9 × 9、13 × 13 或 19 × 19 棋盘与执黑/执白；Human-SL 模型额外提供棋风与目标级位设置，可加载棋局或开始对弈。 |
| <img src="preview/preview_1.jpg" width="200" alt="对局主界面：重点研究选点" /> | **对局主界面 · 重点研究选点**<br>19 路对局进行中：棋盘实时叠加候选点与访问占比，顶部显示双方提子徽章、手数与重点研究提示；底部是虚着、悔棋、手数、准星、对局分析和引擎日志工具按钮，以及玩家/AI 头像、胜率条与用时。 |
| <img src="preview/preview_13.jpg" width="460" alt="大屏幕适配：横屏三栏对局界面" /> | **大屏幕适配 · 横屏三栏对局**<br>大屏幕横向布局：左侧集中显示返回、工具栏、双方头像与用时、胜率条、提子、保存和新对局；中间为完整的大尺寸 19 路棋盘；右侧放置虚着、悔棋和行棋状态提示，让对局信息与操作分区排列，充分利用横向空间。 |
| <img src="preview/preview_4.jpg" width="200" alt="选择存档：手动与自动存档" /> | **选择存档 · 手动/自动存档**<br>存档选择器以「手动存档」「自动存档」标签切换，每条记录显示棋盘缩略图、日期时间、棋盘路数、手数与执子方，右侧可删除。 |
| <img src="preview/preview_2.jpg" width="200" alt="对局分析：胜率曲线" /> | **对局分析 · 胜率曲线**<br>全屏分析当前对局：上方棋盘按手数回放，下方显示黑方胜率曲线、手数滑杆与 ±1 步进，可切换为「变化图」查看引擎推演。 |
| <img src="preview/preview_15.jpg" width="200" alt="复盘：棋谱库" /> | **复盘 · 棋谱库**<br>「复盘」页顶部可导入 SGF，并提供「错题训练与成长」入口；支持按名称搜索、收藏与多选，棋谱库以缩略图列出每局的时间、路数、手数与结果（如 W+33.0、B+R）。 |
| <img src="preview/preview_16.jpg" width="200" alt="复盘：AI 教练" /> | **复盘 · AI 教练**<br>复盘界面中棋盘按手数回放并标注手数与胜率，下方手数滑杆支持 ±1 步进；在「KataGo / 整盘报告 / AI 教练 / 棋步笔记」标签中切换到 AI 教练，可切换「单手讲解」「整盘总结」，查看当前局面分析以及实际走法与预测走法的比较。 |
| <img src="preview/preview_17.jpg" width="200" alt="错题训练：错题列表" /> | **错题训练 · 错题列表**<br>汇总已分析对局中的本人失误：顶部显示题数、正确率与统计口径；可按「全部 / 收藏 / 待重练 / 记录 / 统计」筛选，每道错题标注手数、阶段、胜率损失与目数损失，支持「开始练习 / 重练」与收藏。 |
| <img src="preview/preview_18.jpg" width="200" alt="错题训练：分阶段统计" /> | **错题训练 · 分阶段统计**<br>「统计」页按布局、中盘、收官三个阶段展示失误手数占比与平均胜率损失，并列出「与首选相距较远」「目损」「打吃」「提子」「胜率反转」「棋形紧凑」等薄弱点参考频次。 |
| <img src="preview/preview_5.jpg" width="200" alt="引擎日志与性能：日志" /> | **引擎日志与性能 · 日志**<br>实时滚动显示带相对时间戳的引擎与 GTP 协议日志，搜索轮次、`→` / `←` 通信方向与 `info` 搜索统计清晰可见，敏感内容会脱敏截断。 |
| <img src="preview/preview_6.jpg" width="200" alt="引擎日志与性能：性能分析" /> | **引擎日志与性能 · 性能分析**<br>查看上次或当前搜索的 `visits/s`、根节点访问次数与搜索用时，以及应用进程的常驻内存 RSS 和线程数。 |
| <img src="preview/preview_11.jpg" width="200" alt="引擎启动：加载与诊断日志" /> | **引擎启动 · 加载与诊断日志**<br>开始对弈时的引擎启动页：显示加载动画与「正在启动引擎…」，开启启动日志后底部实时输出 clvk/OpenCL 设备初始化与调优参数加载信息。 |
| <img src="preview/preview_8.jpg" width="200" alt="设置：分析参数" /> | **设置 · 分析参数**<br>调整每手搜索量、每手最大思考时长、搜索线程数、PV 分析长度、神经网络批量大小，以及实验性的「对手搜索量上限」。页面底部还提供「使用自定义参数文件（实验性）」开关：开启后上述滑块与数值编辑将被禁用，引擎改用外置存储 `Download/KataGO-AOS/params/analysis.cfg` 中的配置（首次启用时自动生成默认文件，可直接编辑）。 |
| <img src="preview/preview_7.jpg" width="200" alt="设置：引擎设置" /> | **设置 · 引擎设置**<br>选择引擎（自动 / GPU / CPU）后，可配置「强制使用 GPU」「从已有模型复制调优参数」「强制 GPU 使用 FP16 计算（实验性）」「显示启动日志」等开关；FP16 项会说明其会写入 `openclUseFP16` 以及可能带来的精度与兼容性影响。另提供「使用自定义调优参数（实验性）」：开启后自动把缓存中的 OpenCL 调优文件复制到外置存储 `Download/KataGO-AOS/params/tuning.txt`，文件缺失时可从本地导入调优文件，GPU 对局会通过 `openclTunerFile` 直接加载该文件。 |
| <img src="preview/preview_14.jpg" width="200" alt="设置：AI 助手" /> | **设置 · AI 助手**<br>「AI 助手」设置页：开启后可按「仅重大失误」等策略自动分析，选择优先使用的提供商、失败时自动切换、棋盘中显示 AI 讲解、禁用 AI 思考，并可填写自定义提示词补充讲解风格与关注点。 |
| <img src="preview/preview_9.jpg" width="200" alt="设置：界面设置与个性化" /> | **设置 · 界面设置与个性化**<br>切换主题与语言，设置棋盘间距、自定义背景图片（选择/裁剪/移除）、遮罩明暗、棋盘不透明度与背景模糊；下方还提供棋手资料与头像设置。 |
| <img src="preview/preview_10.jpg" width="200" alt="设置：关于" /> | **设置 · 关于**<br>展示应用图标、版本与构建信息、GitHub 项目链接，以及内置引擎 KataGo 1.19.0 · OpenCL (clvk/Vulkan) 和技术栈。 |


---

## 技术栈

| 层级 | 技术 |
|------|------|
| UI | Jetpack Compose + Fluent UI |
| 构建 | Gradle 8.13 + AGP 8.13.2（Release 启用 R8 混淆与资源压缩） |
| 异步 | Kotlin Coroutines + Flow |
| 网络 | HttpURLConnection |
| 存储 | SharedPreferences + Android Keystore |
| 引擎 | KataGo（`KataGo/cpp`，`USE_BACKEND=OPENCL`） |
| GPU | clvk（在 Vulkan 上运行 OpenCL） |

---

## 超级仓库结构

本仓库直接内嵌各上游项目的 vendor copy，以便直接在超级仓库内修改 `KataGo` 等源码；需要同步时由脚本下载干净的上游 ZIP，并自动重放仓库内保存的本地 Android 补丁。

```
KataGO_Android-source/          # 超级仓库（本仓库）
├── KataGo/                     # https://github.com/lightvector/KataGo#master 的 vendor copy（含 Android 本地补丁）
├── vulkan-build/clvk/          # https://github.com/kpet/clvk#main 的 vendor copy
├── build-tools/
│   ├── opencl-headers/         # https://github.com/KhronosGroup/OpenCL-Headers#main 的 vendor copy
│   ├── android-toolchain.cmake # arm64-v8a，自动探测 NDK（r25b 及更新版本）
│   ├── build-android-opencl.sh # 编译 libkatago_opencl.so
│   ├── build-android.bat       # Windows 一键构建 APK（Debug / Release，标准 / 内置驱动）
│   ├── android-clang / android-clang++ # NDK 包装脚本
│   ├── vendor-patches/         # 本地 Android 补丁（KataGo/clvk），同步时自动重放
│   └── sync-vendor.sh          # 安全同步上游 ZIP 并重放本地补丁（失败不改动现有目录）
├── KataGO_Android/             # Android 应用工程（Kotlin / Compose）
│   ├── app/src/main/kotlin/com/chuishui/katago/
│   ├── app/src/main/jniLibs/arm64-v8a/
│   └── gradle/
├── preview/                    # 界面截图与应用标志（logo.png）
├── README.md                   # 本文件（简体中文）
└── README_zh-TW.md             # 繁體中文
```

---

## 快速开始

### 环境要求

| 工具 | 版本/说明 |
|------|-----------|
| Android SDK | compileSdk 35，minSdk 29，targetSdk 35 |
| Android NDK | r25b 或更新（通过 `ANDROID_NDK` / `ANDROID_NDK_HOME` / `../ndk/android-ndk-r*` 自动探测；应用工程固定使用 `ndkVersion = 27.0.12077973` 仅用于剥离预编译 `.so` 符号） |
| JDK | 17 或更新（AGP 8.13 要求；Kotlin `jvmTarget` 为 11） |
| Gradle | 8.13（通过工程内 wrapper `./gradlew` 使用） |

### 获取源码

```bash
git clone <仓库地址> KataGO_Android-source
cd KataGO_Android-source

# 仅在 clvk 上游更新后需要
git -C vulkan-build/clvk submodule update --init --recursive
```

### 编译 GPU 引擎（可选）

```bash
# 自动探测 NDK，也可 export ANDROID_NDK=/path/to/ndk
./build-tools/build-android-opencl.sh
# 产物：KataGO_Android/app/src/main/jniLibs/arm64-v8a/libkatago_opencl.so
```

### 编译 APK

```bash
cd KataGO_Android
./gradlew assembleDebug
# 标准版产物：KataGO_Android/app/build/outputs/apk/debug/app-debug.apk
```

#### Windows 一键构建（bat）

在 Windows 命令提示符（cmd）中于仓库根目录运行。脚本会自动定位 JDK、Android SDK 与工程内的 Gradle wrapper，无需 Git Bash：

```bat
rem 标准版 Debug（默认）
build-tools\build-android.bat
rem 内置完整 clvk 驱动版 Debug
build-tools\build-android.bat builtin
rem 标准版 / 内置驱动版签名 Release
build-tools\build-android.bat release
build-tools\build-android.bat builtin-release
rem 同时构建两种 Debug 包
build-tools\build-android.bat both
```

`both` 的最终 `app-debug.apk` 为内置版，同时会在同一目录另存 `KataGO-Android-standard-debug.apk` 与 `KataGO-Android-builtin-debug.apk`，并各自附带对应的 `.idsig` 文件。Debug 与 Release 均仅启用 APK Signature Scheme v2 + v3 + v4，禁用 v1；v4 的 `.idsig` 旁路签名文件需要与 APK 一起保留、分发和安装。`release` / `builtin-release` 通过环境变量 `KATA_ANDROID_KEYSTORE_PASSWORD` 与 `KATA_ANDROID_KEY_PASSWORD` 读取签名口令，可选 `KATA_ANDROID_KEYSTORE`、`KATA_ANDROID_KEY_ALIAS`；`build-tools\build-android.bat help` 可查看全部命令、选项及原始 Gradle 参数透传。脚本只打包仓库中已有的预编译 `arm64-v8a` 原生库，不会在 Windows 上重新交叉编译 KataGo / clvk。

Release 签名口令只在当前 cmd 窗口生效，先设置再构建（把中文说明换成真实口令）：

```bat
set "KATA_ANDROID_KEYSTORE_PASSWORD=你的密钥库口令"
set "KATA_ANDROID_KEY_PASSWORD=你的密钥口令"
build-tools\build-android.bat builtin-release
```

默认使用 `app/keystore/katago-release.keystore` 与别名 `katago`；如密钥库位置或别名不同，再设置 `KATA_ANDROID_KEYSTORE`（密钥库路径）与 `KATA_ANDROID_KEY_ALIAS`。不要把真实口令写进脚本或提交到 Git。关闭窗口后需重新设置；如确实需要长期保存，可用 `setx` 写入用户环境变量，但它以明文保存且只对新开的 cmd 窗口生效。

#### 内置完整驱动版（离线，无需下载驱动器）

标准版 APK 在 `app/src/main/jniLibs/arm64-v8a/libOpenCL.so` 只打包精简的转发 stub，运行时从 `https://download.chuishui.top/libOpenCL.so` 下载完整驱动。

如需内置完整驱动、无需下载且隐藏导入界面的离线包：

```bash
# 完整驱动位于 app/builtinLibs/arm64-v8a/libOpenCL.so
# 标准版使用的精简 stub 仍保留在 app/src/main/jniLibs
./gradlew assembleDebug -PKATA_BUILTIN_CLVK=true
# 或签名 Release
./gradlew assembleRelease -PKATA_BUILTIN_CLVK=true -PKATA_ANDROID_KEYSTORE_PASSWORD=你的密钥库口令 -PKATA_ANDROID_KEY_PASSWORD=你的密钥口令
```

`KATA_BUILTIN_CLVK=true` 会设置 `BuildConfig.BUILTIN_CLVK=true`；Gradle 的 `prepareBuiltinClvk` 任务在 `merge*JniLibFolders` 前把 `builtinLibs` 临时覆盖到 `jniLibs`，打包后自动还原 stub。运行时 `MainActivity.hasBuiltinDriver()`（`nativeLibraryDir/libOpenCL.so` 是有效 aarch64 ELF 且大于 1 MB）会自动隐藏 **设置 → OpenCL** 与首启 **Vulkan** 导入页，并禁用下载/导入。

Release 签名（可选，通过 Gradle 属性配置；不提供则不启用签名）：

```properties
KATA_ANDROID_KEYSTORE=/path/to/keystore.jks
KATA_ANDROID_KEYSTORE_PASSWORD=你的密钥库口令
KATA_ANDROID_KEY_ALIAS=你的密钥别名
KATA_ANDROID_KEY_PASSWORD=你的密钥口令
```

### 导入模型

将 KataGo 权重文件（`.bin.gz` / `.txt.gz`）放到设备存储：

```
/storage/emulated/0/Download/KataGO-AOS/model/
```

也可通过应用内文件选择器或网络直接导入。

### GPU / clvk

- **标准版（转发 stub）：** 需要完整的 clvk 版 `libOpenCL.so`（在 Vulkan 上运行 OpenCL）。请使用本仓库配套编译的 clvk（为适配 KataGo 修改了官方源码）。可在应用内从 `https://download.chuishui.top/libOpenCL.so` 下载，或通过 **设置 → GPU** 的文件选择器导入 `.zip` / `.so`（可由 `build-tools/install-clvk-lib.sh` 生成）。没有有效驱动时 GPU 模式禁用并回退 CPU。
- **内置版（完整驱动）：** 驱动已随 APK 打包，无需导入；见上面的 `KATA_BUILTIN_CLVK=true` 构建。

```bash
# 使用 clvk CI 构建产物生成可导入的 zip
./build-tools/install-clvk-lib.sh /path/to/libOpenCL-clvk-arm64-v8a.zip
```

### 16 KB 页大小设备（Android 15/16+）

16 KB 页内核上的安装程序会拒绝 `PT_LOAD` 段仍按 4 KB 对齐的 ARM64 ELF；仅做 APK/ZIP 对齐不够。本仓库已提供 16 KB 兼容的原生库，并在每次 Gradle 构建时自动校验：

- `libkatago.so`（Eigen CPU 可执行文件）与 `libkatago_opencl.so`（进程内 JNI 引擎）已使用 NDK r28.2 从仓库内 KataGo 源码重新编译，链接参数包含 `-Wl,-z,max-page-size=16384 -Wl,-z,common-page-size=16384`。
- 标准版 OpenCL 转发 shim 已由 `build-tools/opencl-shim/shim.c` 用相同链接参数重编；Compose 依赖解析出的 `libandroidx.graphics.path.so` 本身已是 16 KB 对齐。
- 内置的 `app/builtinLibs/arm64-v8a/libOpenCL.so`（clvk 驱动）通过 `build-tools/realign-elf-16k.py` 重排了文件偏移并设置 `p_align=0x4000`；载入内容与虚拟地址不变，仅调整文件偏移与对齐。clvk CI 工作流也加入了 16 KB 链接参数。
- Gradle 任务 `verifyNative16k` 在 `preBuild` 之前检查所有随包/内置 `.so`，若存在对齐不正确的 `LOAD` 段会直接令构建失败。单独执行：在 `KataGO_Android/` 下运行 `./gradlew :app:verifyNative16k`。

标准版 APK 内置的 CPU / JNI / shim 库均已修复，可直接安装；其运行期额外下载/导入的 GPU clvk 驱动仍必须是 16 KB 对齐版本，因此 16 KB 设备如需开箱即用的 GPU，请使用内置驱动版。升级修复前生成的旧 Release APK 仍不兼容，需要重新构建。

---

## 构建

### 构建细节

- **工具链：** `build-tools/android-toolchain.cmake` — 仅 `arm64-v8a`，`CMAKE_SYSTEM_NAME=Android`，API 29。
- **引擎 CMake：** `build-tools/build-android-opencl.sh` 执行 `cmake -DUSE_BACKEND=OPENCL -DNDK=...` 与 `ninja`，修补 ELF 的 `DT_FLAGS_1`（清除 PIE）和 `.init_array` garbage，再安装到 `jniLibs/arm64-v8a`。
- **应用：** `KataGO_Android/app/build.gradle.kts` 中 `abiFilters += "arm64-v8a"`，`packaging.jniLibs.useLegacyPackaging = true`；`verifyNative16k` 会在打包前校验每个随包 ELF。
- **Release 优化：** `isMinifyEnabled = true`、`isShrinkResources = true`，使用 `proguard-android-optimize.txt` 与应用内 `proguard-rules.pro`（保留 JNI 入口 `KataNative`、所有 `native` 方法及 `ListenableWorker` 子类构造）；Lint 在 release 下同样执行并遇错即停（`checkReleaseBuilds = true`、`abortOnError = true`）。
- **Kotlin / JVM：** 使用 `kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_11) } }`；`gradle.properties` 为 Kotlin 守护进程设置 `kotlin.daemon.jvmargs=-Xmx2048m -XX:-UseParallelGC`，避免低内存环境下守护进程启动失败。同一工程不要同时运行两个 Gradle 构建。

### 单元测试

```bash
cd KataGO_Android
./gradlew testDebugUnitTest
```

---

<a id="ai-解说架构"></a>

## AI 解说架构

```
KataGo 引擎（GTP / info 流）
     ↓
GoMistakeDetector（胜率变化检测）
     ↓
GoAiEvent → GoAiCoach → GoAiPromptBuilder
     ↓
AiRouter（按事件类型选择 BEST / AUTO / MANUAL 等）
     ↓
请求队列（按优先级执行，丢弃过期请求）
     ↓
AiProvider（OpenAI / Anthropic / Gemini / Cloudflare Workers AI）
     ↓
工具调用循环（按需执行本地工具并回传结果）
     ↓
AiCommentaryResult → UI
```

`GoAiPromptBuilder` 在启用「自定义提示词」时会把用户补充的要求（最多 2000 字）附加到对局讲解、全局分析、复盘教练与问答的提示词末尾，并附带保护说明：只影响语气、术语、深度与教学重点，不能覆盖事实依据、输出格式与工具调用规则。

### 失误自动检测

`GoMistakeDetector` 根据 KataGo 胜率变化决定是否触发 AI 分析：

| 模式 | 阈值 | 行为 |
|------|------|------|
| OFF | — | 从不自动调用 |
| MAJOR_MISTAKES | ≥ 10% | 仅重大失误 |
| IMPORTANT_MISTAKES | ≥ 5% | 一般失误 + 重大失误 |
| AGGRESSIVE | ≥ 3% | 几乎每步分析 |

### 路由策略

事件类型决定路由策略，并非全局统一选择：

| 事件 | 策略 | 说明 |
|------|------|------|
| 重大失误（BLUNDER） | BEST | 优先质量最好的提供商 |
| 一般失误 / 转折点 / 战斗 | AUTO | 按优先级排序，失败自动回退 |
| 好棋（GOOD_MOVE） | AUTO | 按优先级排序，失败自动回退（不再按费用选最便宜） |
| 用户提问 | MANUAL | 在可用提供商中优先用户指定的提供商 |
| 棋局总结 | AUTO | 按优先级排序，失败自动回退 |

`AUTO` 按用户的提供商优先级排序，**不考虑模型价格或计费**。本版本已删除费用估算表与 `CHEAPEST` 策略；`AiUsageManager` 只做 Token/延迟统计，不参与路由。

### 节省 Token 的设计

- 仅在胜率损失超过阈值时才自动调用 AI；
- 使用紧凑 Prompt，普通解说不会无条件发送完整棋盘 / SGF；
- 请求队列自动丢弃过期请求；
- 一盘棋通常只需约 5–15 次 AI 请求；
- 全局 / 工具调用按需执行，最多 6 轮工具循环，防止无限调用。

### AI 的两种交互模式

**解说模式**（默认，底部紧凑面板）

- 基于 KataGo 数据（胜率、最佳着、PV、目差）让模型用人话解释；
- 调用 `GoAiCoach.answer()`，发送紧凑上下文；
- 可通过函数工具读取当前局面的实时 KataGo 分析，Prompt 要求涉及胜率、形势、推荐落点时先调用工具，禁止编造引擎数值；
- 失误检测器发现失误时自动触发。

**指导模式**（全屏对话，横向滑动或切换进入）

- 发送完整棋盘 JSON，让模型自主推理全局思路，并可按需调用工具核对 KataGo 数据；
- 调用 `GoAiCoach.answerGlobal()`，允许更长的生成预算：`reasoningEffort = "high"`、`timeout = 120s`，单次最大 Token 使用用户提供商配置（默认 4096）；
- 支持多轮对话并保留上下文；
- 推荐着法用 `[tip]D4[/tip]` 标记，系统会自动在棋盘上高亮；
- Debug 包可查看原始请求、响应摘要与工具调用记录。

### AI 工具调用

交互式提问（解说模式与指导模式）会带上 6 个工具的原生 Function Calling 定义：

| 工具 | 作用 |
|------|------|
| `get_katago_analysis` | 当前局面根节点分析：黑/白胜率、目差、访问量、utility、最佳着与变化图 |
| `get_katago_candidates` | 候选落点排行（可限 1–10 个）：访问量/占比、胜率、目差、先验、utility、PV |
| `get_katago_pv` | 指定候选排名或坐标的主变化图 |
| `get_board_state` | 完整棋盘布局与落子记录 |
| `get_game_info` | 路数、手数、行棋方、玩家执子、贴目、提子数与分析对应手数 |
| `get_move_history` | 最近棋谱及每步记录到的黑方胜率 |

- **实时读取：** 每次工具执行时抓取最新棋局与 KataGo `info` 流，多轮调用都能看到更新后的分析；
- **避免旧数据误导：** 若最新分析对应的手数不是当前局面（例如 AI 刚开始思考、数据尚未就绪），工具返回 `available=false` 并说明原因，不会把上一手的数据冒充当前结果；
- **协议适配：** OpenAI 兼容接口使用 `tools` / `tool_calls` / `tool` 消息；Claude 使用原生 `tool_use` / `tool_result`；Gemini 使用 `functionDeclarations` / `functionCall` / `functionResponse`；Cloudflare Workers AI 通过其 OpenAI 兼容的 chat-completions 端点复用 `tools` 调用；
- **安全降级：** 若某个模型不支持工具调用，会自动降级为普通问答；未知工具、参数错误或工具异常会转换成模型可读的错误信息，不会崩溃。

### API Key 安全

- 使用 Android Keystore 保存 AES-256 主密钥；
- API Key 加密后以 `iv(12) + ciphertext` 的 Base64 字符串存储；
- 永不以明文写入源码、Git、BuildConfig 或 SharedPreferences。

---

<a id="ai-提供商配置"></a>

## AI 提供商配置

在 **设置 → AI 助手** 中开启 AI 助手（默认关闭），然后：

1. 点击「添加提供商」，填写**提供商名称**并选择接口协议：OpenAI 兼容接口、Anthropic Claude 原生接口、Google Gemini 原生接口或 Cloudflare Workers AI（选择后可直接填写 Account ID（32 位十六进制）或完整 Base URL，模型名如 `@cf/meta/llama-3.3-70b-instruct-fp8-fast`）；
2. 填写 **API Key、Base URL、使用的模型ID**（不再提供任何默认厂商、默认地址或默认模型）；
3. 最大 Token 默认 **4096**，可按需调整；Temperature、优先级、是否允许自动分析/问答也可自行配置；
4. 可先「测试连接」，再保存；保存后列出该提供商；
5. 提供商行按钮依次为 **测试 / 删除 / 配置**（删除在配置左侧）；点击删除先弹出确认框，确认后才移除，取消不会改动配置；
6. 可添加多个提供商；「优先使用提供商」选择自动或某个已配置且启用的提供商，开启故障回退后，一个失败会自动切换到其他可用提供商；
7. 页面下方「自定义提示词」可启用并填写补充要求（最多 2000 字），保存后对后续 AI 请求生效，可随时恢复默认；该内容会随请求发送给所选服务商，请勿填写敏感信息。

> 本应用不包含任何预置的官方或第三方厂商条目；你需要自行拥有相应服务的 API Key 并填写其兼容端点与模型 ID。模型计费、价格估算相关逻辑已从路由与用量统计中移除。

---

## Vendor 同步流程

`build-tools/sync-vendor.sh` 的安全同步流程：

1. 将上游 ZIP 下载到仓库内临时工作目录，校验 ZIP 完整并完全解压；
2. 按顺序自动重放 `build-tools/vendor-patches/` 中 KataGo、clvk 等组件的本地补丁；
3. 等所有组件都准备好后才替换现有目录（旧目录先备份，失败会回滚）；下载、解压或补丁冲突时不会改动现有 vendor 源码。

本地补丁由 `git apply` 应用，不依赖外部 `patch` 命令。补丁内容、当前对应上游基线及冲突时的更新方法见 [`build-tools/vendor-patches/README.md`](build-tools/vendor-patches/README.md)。

```bash
# 在 Git Bash 或 Linux/macOS 中同步上游并自动重放本地补丁（需要网络、curl/wget + unzip + git）
./build-tools/sync-vendor.sh

# 脚本不会自动暂存或提交；检查同步结果
git status --short -- KataGo vulkan-build/clvk build-tools/opencl-headers
git diff --stat -- KataGo vulkan-build/clvk
```

上游默认分支：KataGo 为 **`master`**，clvk 与 OpenCL-Headers 为 **`main`**。若上游修改了本地补丁涉及的代码导致补丁无法应用，脚本会报错退出并保持原 vendor 不变；此时先更新对应补丁再重试。若脚本提示部分新增上游文件被嵌套 `.gitignore` 隐藏，请按提示先 `git add -f` 这些文件再提交。

> 如果之后想改用 `git subtree`：
> `git subtree add --prefix=KataGo https://github.com/lightvector/KataGo.git master --squash`

---

## 许可

- 应用原创代码与项目自制落子音效：**MIT License**，见根目录 [LICENSE](LICENSE)；应用内也随包附带完整许可文本。
- 第三方组件：KataGo、clvk、OpenCL Headers、Eigen、AndroidX / Jetpack Compose、Kotlin、Compose Fluent UI、Cropify 等分别遵循各自许可。
- 完整第三方声明、音效来源与各依赖许可说明见随应用打包的 [THIRD_PARTY_NOTICES.md](KataGO_Android/app/src/main/assets/licenses/THIRD_PARTY_NOTICES.md)，`assets/licenses/` 中还附带 MIT、Apache-2.0 完整文本。

## 致谢

- [KataGo](https://github.com/lightvector/KataGo) — lightvector
- [clvk](https://github.com/kpet/clvk) — 在 Vulkan 上运行 OpenCL
- Khronos OpenCL Headers

---

<p align="center">
  <a href="README_zh-TW.md">切換至繁體中文版本 →</a>
</p>
