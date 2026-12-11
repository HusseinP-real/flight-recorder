# Build prompts

Paste one prompt into a new session, in order. The build order and Figma node IDs are in `docs/NEXT_STEPS.md` ("Designed, ready to build"). Commit each step before starting the next.

The Figma file is `0uuJeKUdYrujI1rQMekWLU`, on the Screens page. In the import section the rows are: light EN / dark EN / light zh-CN.

## 1. 登机牌扫码 + 截图识别（不用 AI 的部分）

```text
先读 docs/NEXT_STEPS.md 和 .agents/skills/material-3-expressive-flight/SKILL.md。

要做：从图片录入航班的第一步，先不接任何 AI 模型。
设计稿在 Figma 文件 0uuJeKUdYrujI1rQMekWLU，Screens 页的分区「EN · Import from screenshot (proposal)」（node 73:1123）。第一行是浅色英文，第二行深色，第三行中文。本步要实现的稿：
- 73:1124 入口：添加航班页加「Boarding pass」「Screenshot」两个块和隐私说明
- 74:1150 系统分享面板：flyRecorder 作为图片分享目标，显示为「Add flight」
- 74:1223 识别中（进度和三步状态）
- 73:1180 核对页：多个候选航班，可勾选，不确定的字段标黄，已在记录里的置灰
- 75:1151 没找到航班（把读到的零碎信息带进手动填写）

范围：
1. 登机牌：用 ML Kit Barcode Scanning 读 BCBP（PDF417/Aztec），写一个纯函数解析 BCBP 字段，并加单元测试。
2. 截图：ML Kit Text Recognition（拉丁 + 中文）加 ML Kit Entity Extraction（航班号、日期），再用纯函数把结果拼成候选的 FlightDraft：用 Airports 匹配机场，按航班号去重，标记已存在的航班。都要有 JVM 单元测试。
3. 入口：分享图片（ACTION_SEND image/*）和选中文字菜单（ACTION_PROCESS_TEXT）都走同一条识别流程。
4. 核对页和没找到页按设计稿做，状态用纯函数生成，并补齐中英文字符串。
5. 时间缺失或被截断时，如果当天已经查过 AviationStack 可以补，没有就标为不确定，让用户核对。不要为此新增 API 调用次数。

先给我计划，我确认后再写代码。做完跑测试，在模拟器上用一张订票截图验证。
```

## 2. 接入 Gemini Nano

```text
先读 docs/NEXT_STEPS.md 和设计规范 SKILL.md，再看看图片录入的代码（上一步已经做好）。

要做：把本机的 Gemini Nano（ML Kit GenAI Prompt API / AICore）接进识别流程，用来把 OCR 文字整理成结构化的航班字段，提高截图识别率。
Figma 设计稿（文件 0uuJeKUdYrujI1rQMekWLU，分区 73:1123）：
- 74:1223 识别页底部的「On this phone · Gemini Nano」标签
- 75:1235 设置页「Import from pictures」分组，其中「On-device models」那一行显示 Gemini Nano 的状态

要求：
- 先查清 Prompt API 当前的用法、支持的设备，以及 Pixel 10 Pro 模拟器能不能用。
- 设备不支持或模型没下载好时，退回上一步的规则识别，界面照常可用，设置里显示状态。
- 模型输出要按 JSON 结构严格校验，校验不通过就丢弃。机场、日期仍以 Airports 和规则识别为准。
- 设置分组：自动识别开关先放着、默认关；「On-device models」、「Selected text」、「Boarding pass scanner」三行按稿做。

先给计划。
```

## 3. 在线 AI（自带 API 密钥）

```text
先读 docs/NEXT_STEPS.md 和设计规范 SKILL.md，再看看现有的图片识别流程。

要做：「Online AI」，用户自带 API 密钥，本机识别不了时把图片发给在线模型。
Figma 设计稿（文件 0uuJeKUdYrujI1rQMekWLU，分区 73:1123，第 8–11 列，每列有浅色、深色、中文三版）：
- 77:1276 Online AI 设置页：总开关；何时使用（Only when needed / Every time）；服务商 Claude / OpenAI / Gemini / Custom；API key；Model；连接状态和 Test again
- 78:1318 选 Custom 时：多一个 Base URL，兼容 OpenAI 接口
- 78:1396 开启在线 AI 后的添加航班页文案
- 78:1453 开启在线 AI 后的识别页（本机没找到 → 正在询问 Claude）
- 75:1235 设置页里的「Online AI」行

要求：
- 密钥用 Android Keystore 加密保存，不能进备份 JSON，不能写进日志。
- 从手机直接请求服务商，不经过任何中间服务器。
- 在线模型返回的结果走和本机识别同一套校验和核对页。
- Claude 默认模型用当前的 Haiku；调用前先查最新的 API 用法和模型名。
- 所有提到「不会上传」的文案，要根据设置正确切换。

先给计划。
```

## 4. 航司配色

```text
先读 docs/NEXT_STEPS.md 和 .agents/skills/material-3-expressive-flight/SKILL.md，重点是 §1.5。

要做：设置 → 外观 → 「Airline colours」，三选一：Off / Flight pages / Whole app。
Figma 设计稿（文件 0uuJeKUdYrujI1rQMekWLU，Screens 页分区「EN · Frosted & airline colours (proposal)」，node 82:1426，上排浅色、下排深色）：
- 82:1427 外观设置页（把现有设置页里的主题部分拆成独立的「Appearance」页）
- 82:1643 用澳航配色的详情页（实色）
- 82:1737 整个应用跟随澳航
Figma 的 Color 变量集里有 Qantas Light / Qantas Dark 模式，可作颜色参考。

要求：
- 在应用里实时生成配色：用 MaterialKolor 或等价实现，SchemeExpressive + SPEC_2025，结果要和 design/tokens/gen-colors.mjs 的输出一致。用澳航 #E40000 写一个对照测试。
- 品牌色：常见航司手工整理一张表（先做澳洲和中国常飞的几十家）；表里没有的，从 AirlineMark 的 logo 位图用 androidx Palette 取色。按 IATA 缓存。
- 色度 < 16 时退回用户主题色。
- Flight pages 模式：详情页、分享卡片，以及从这两页弹出的弹层，都用该航司配色。
- Whole app 模式：全局跟随下一班即将出发的航班；没有就用用户主题色。
- 判断用哪套配色的逻辑写成纯函数并测试。

先给计划。
```

## 5. 毛玻璃

```text
先读 docs/NEXT_STEPS.md 和 .agents/skills/material-3-expressive-flight/SKILL.md，重点是 §9。航司配色已经做完了。

要做：设置 → 外观 → 「Surfaces」，Solid（默认）/ Frosted。
Figma 设计稿（文件 0uuJeKUdYrujI1rQMekWLU，分区 82:1426，上排浅色、下排深色）：
- 82:1427 设置页里的 Surfaces 选项
- 82:1548 毛玻璃顶栏的详情页
- 82:1737 毛玻璃浮动底栏的首页
- 82:1894 地图页：毛玻璃的顶部、统计面板和底栏

要求：
- 用 Haze 实现背景模糊。配方按 SKILL.md §9：模糊 28dp，surfaceContainer 不透明度 62–70%，描边，零阴影。
- 只给浮层加：顶部栏、浮动底栏、底部弹层、菜单。Frosted 时去掉半调网点和顶栏渐变。
- 系统开了「降低透明度」或省电模式时，自动退回 Solid。
- 在真机或模拟器上看地图页的性能，Map tab 之前专门做过提速，不能变卡。
- 检查玻璃上文字的对比度。

先给计划。
```

## 6. 截图后自动提醒（放最后）

```text
先读 docs/NEXT_STEPS.md 和设计规范 SKILL.md，再看看现有的图片识别流程。

要做：「Spot flights in new screenshots」，默认关闭。用户截图后，如果截图里有航班，发一条通知提醒添加。
Figma 设计稿（文件 0uuJeKUdYrujI1rQMekWLU，分区 73:1123）：
- 75:1187 通知：「Add both / Review / Not now」
- 75:1235 设置页里的开关

要求：
- 用 WorkManager 的内容 URI 触发器监听 MediaStore 里新的截图，不常驻后台。
- 照片权限要处理 Android 14+ 的「部分照片」授权：拿不到新截图时，设置里给出说明。
- 只在本机识别；即使开着在线 AI，自动提醒也不发送图片。
- 同一张截图只提醒一次。

先给计划。
```
