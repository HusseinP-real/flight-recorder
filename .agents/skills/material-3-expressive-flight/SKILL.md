---
name: material-3-expressive-flight
description: >-
  flyRecorder 的 Material 3 Expressive 设计系统（Jetpack Compose 版）。在设计 Figma hifi、
  搭建或修改 flyRecorder 任何 Compose UI（主题、颜色、形状、动效、字体、航班卡片、状态徽章、
  统计卡、浮动导航）时使用。由 material-3-expressive-yoin（Web 版）改写：保留设计原则，
  实现全部换成 Compose 原生 API，并补充航班状态语义色、航司配色和可选的毛玻璃质感。
---

# Material 3 Expressive — flyRecorder（Compose）

## 设计原则（与 Yoin 版一致）

1. **色调分层，零阴影**：不用 `shadowElevation` / `Modifier.shadow` 分隔卡片、弹层、浮动栏。层级只靠
   `surfaceContainerLowest → Low → Container → High → Highest`，必要时加 `outlineVariant` 细线。
   唯一例外：用户在设置里选了「毛玻璃」质感时，浮层改用半透明 + 背景模糊（见 §9），仍然零阴影。
2. **动态色**：所有颜色来自 `MaterialTheme.colorScheme`，不在组件里写死 `Color(0xFF…)`。
3. **Spatial 有回弹、Effects 不回弹**：位置/尺寸/形变用 spatial spec；颜色/透明度用 effects spec。
4. **形状表达**：10 级圆角 + 选中时形状变化 + M3 Expressive 有机形状（`MaterialShapes`）。
5. **数字即信息**：时间、登机口、延误分钟、里程、统计数字一律 tabular 数字。

## 1. 颜色

### 1.1 来源
- **跟随壁纸**：`dynamicDarkColorScheme(context)` / `dynamicLightColorScheme(context)`（minSdk 31）。
- **种子色**：用 MaterialKolor（`com.materialkolor:material-kolor`）从种子生成完整 `ColorScheme`，
  `PaletteStyle.Expressive`；若当前版本支持 `specVersion = SPEC_2025` 则开启（先核实版本）。
- **不要**移植 Yoin Web 版的手写 OKLCH `tone()` 引擎——它的 `:root` 默认值与它自己的公式对不上
  （例：primary P(82) 公式得 `84.5% 0.117`，文档写 `78.2% 0.130`），Android 上也没有必要。

### 1.1.1 当前 Figma 基准
- Figma 变量来自 `design/tokens/gen-colors.mjs`（官方 material-color-utilities 0.4，`SchemeExpressive` + `SPEC_2025`，种子 `#3E6FD9`），
  导出在 `design/tokens/color-sky.json`。Compose 端用同一算法，保证设计稿与代码一致。
- 浅色模式下 `surfaceBright == surface`，所以 Segmented List 行背景改用 `surfaceContainer`（不是 Yoin 版的 `surfaceBright`）。

### 1.2 种子预设（航空主题，待 hifi 阶段调校）
| key | 名称 | 种子 |
| --- | --- | --- |
| `sky` | 晴空 Sky | `#3E6FD9` |
| `dusk` | 暮航 Dusk | `#D9733E` |
| `aurora` | 极光 Aurora | `#2E9E88` |
| `redeye` | 红眼 Red-eye | `#6A55CC` |
| `dynamic` | 跟随壁纸 | — |

### 1.3 航班状态语义色（新增）
固定色相，经 `MaterialColors.harmonize(statusColor, colorScheme.primary.toArgb())` 向主色偏移（库内上限 15°），
再用 `MaterialColors.getColorRoles(context, harmonized)` 取 `accent / onAccent / accentContainer / onAccentContainer`。

| 状态 | 基础色 | 徽章用法 |
| --- | --- | --- |
| 准点 On time | `#2E9E5B` | container + onContainer |
| 延误 Delayed | `#D99A1E` | container + onContainer；延误 ≥ 60 min 用 accent 实心 |
| 取消 / 备降 Cancelled / Diverted | `colorScheme.error` | errorContainer + onErrorContainer |
| 登机中 Boarding | `colorScheme.primary` | primary + onPrimary（最醒目） |
| 飞行中 En route | `colorScheme.tertiary` | tertiaryContainer |
| 已落地 / 历史 Landed | `surfaceContainerHigh` | onSurfaceVariant |
| 未知 Unknown | `surfaceContainerHigh` | onSurfaceVariant + 虚线描边 |

> 状态不能只靠颜色区分：徽章必须同时带文字（和图标）。

### 1.4 卡片染色（航司 / 目的地）
- 航司品牌色 → `harmonize` 到主色 → 卡片背景 `lerp(surfaceContainerLow, brandTone, 0.18f)` 左右。
- 无品牌色时用目的地 IATA 码做 FNV-1a 哈希取色相（沿用 Yoin `seedFromString` 思路）。
- 「航司配色」开启时，航班页整页换成该航司的完整配色（§1.5），不再单独给卡片染色。

### 1.5 航司配色（设置 → 外观 → Airline colours）
三选一：**Off**（默认）/ **Flight pages** / **Whole app**。
- **生成方式**：航司品牌色当种子，走与预设完全相同的 `SchemeExpressive` + `SPEC_2025`
  （`design/tokens/gen-colors.mjs` 的 `scheme()`），状态色照常 harmonize 到新主色。
  不另写调色逻辑，保证结果仍在 M3 Expressive 色系内。实测色相保留、饱和度被压低
  （澳航 `#E40000` → primary `#9D4336`、primaryContainer `#FFAC9F`）。
- **品牌色来源**：常见航司用手工整理的表（按 IATA）；表里没有的，从 logo 位图取主色（androidx Palette）。
  结果按 IATA 缓存。
- **退回规则**：种子 HCT chroma < 16（黑、灰、白品牌，如新西兰航空）→ 不用航司色，保留用户主题色。
  否则会生成和品牌无关的颜色（黑色种子会得到粉色）。
- **Flight pages**：航班详情、分享卡片（以后的实时通知）用该航班航司的配色。从这些页面弹出的
  弹层、菜单、对话框也必须用同一套配色，同屏不能混两套主题色。
- **Whole app**：全局跟随下一班即将出发的航班；没有即将出发的航班或触发退回规则时用用户主题色。
- **已知局限**：同色系航司（澳航、捷星、维珍澳洲都是红）生成的主题几乎一样，靠 logo 区分即可，不要为了区分去改算法。
- **Figma**：Color 变量集里的 `Qantas Light` / `Qantas Dark` 模式是示例，由同一脚本生成；
  新增航司示例照此加模式，不要手调颜色。

## 2. 圆角与形状

```kotlin
object Radius {
    val None = 0.dp; val XS = 4.dp; val S = 8.dp; val M = 12.dp; val L = 16.dp
    val LI = 20.dp; val XL = 28.dp; val XLI = 32.dp; val XXL = 48.dp; val Full = 999.dp
}
```
- Segmented List：外角 20、内角 4、选中 28、间距 2dp
- Chip：高 44，常态 18，选中 22，间距 8
- 浮动底栏：高 60、圆角 30，item 44×44、圆角 22
- 区块卡：24dp 圆角，内边距 20；内嵌 tile 14–16dp
- 有机形状：`MaterialShapes.Cookie9Sided.toShape()` 等（航司 logo 底座、机场代码徽章、统计成就章）；
  形变用 `Morph(start, end)` + `toPath(progress)`。

## 3. 动效

使用 `MaterialExpressiveTheme(motionScheme = MotionScheme.expressive())`，组件内通过
`MaterialTheme.motionScheme.defaultSpatialSpec<T>()` / `fastEffectsSpec<T>()` 等取值，**不手写弹簧参数**。

| 场景 | spec |
| --- | --- |
| 按压缩放、chip、开关 | `fastSpatialSpec` |
| 底栏变形、弹层、卡片展开 | `defaultSpatialSpec` |
| 页面级 / 详情共享元素 | `slowSpatialSpec` |
| 颜色、透明度 | `*EffectsSpec`（无回弹） |

尊重系统「移除动画」设置。

## 4. 字体

- 主字体：**Google Sans Flex**（OFL 1.1），可变字体文件打包进 `res/font/`，不走可下载字体。
- 兜底：Roboto Flex → 系统；中文跟随系统（Noto Sans CJK）。
- 标题圆角：`FontVariation.Setting("ROND", 100f)`
- 大号数字（统计、时间）：`FontVariation.weight(690)`, `FontVariation.width(92f)`, `ROND 50`，
  并 `TextStyle(fontFeatureSettings = "tnum")`
- 字号沿用 M3 Type Scale（display 57/45/36 … label 14/12/11）

## 5. 标志性组件

- **浮动底部导航**：单个悬浮胶囊（`surfaceContainer`），仅选中项展开为「图标 + 文字」（`primary` / `onPrimary`），
  其余为 44dp 圆（`surfaceContainerHigh`）。点击触发变形，选中图标切填充版本。
- **半调网点过渡**：底栏后方 112dp 高度，用 `Modifier.drawWithCache` 画 6dp 网格圆点，
  点半径随 y 增大，颜色 `surface`——代替阴影 / 实心底栏。
- **顶部栏**：`surface` 88% 透明度 + 底部 10dp 渐变接缝。
- **Segmented List**（设置、详情信息行）：同 Yoin 规则，行背景 `surfaceBright`，选中行 `surfaceContainerHigh`。
- **航班卡片**：出发/到达 IATA 大字（数字字体）、中间大圆弧航线小图、时间 + 时区、状态徽章。
- **统计 Bento**：不同尺寸卡片网格，大数字 + 小标签，可带有机形状装饰。

## 6. 触感
`LocalHapticFeedback.current.performHapticFeedback(...)`：
选择 → `SegmentTick` / `TextHandleMove`，确认保存 → `Confirm`，删除/失败 → `Reject`，开关 → `ToggleOn/ToggleOff`。

## 7. 图标
Material Symbols Rounded（weight 300–400 ≈ 1.5 stroke），选中导航用 Filled。
如需 yoin-symbols 风格，把 SVG 转 `ImageVector` 后使用。

## 8. 自适应
高度优先、再看宽度：`shortHeightMax 479` / `compactMax 599` / `mediumMin 600` / `wideMin 840`；
用 `currentWindowAdaptiveInfo()` 判断，宽屏航班列表 + 详情双栏。

## 9. 界面质感：毛玻璃（设置 → 外观 → Surfaces）
二选一：**Solid**（默认，即上面的色调分层）/ **Frosted**。参照 Android 17 QPR1 系统界面的半透明模糊；
M3 Expressive 没有给应用的官方毛玻璃规范，这是本应用自己的取舍，保持克制。
- **只用在浮层上**：顶部栏、浮动底栏、底部弹层（如地图统计面板）、菜单。航班卡片、统计卡、
  列表行等内容区一律保持不透明的色调分层，保证文字可读。
- **配方**：背景模糊 28dp；底色 `surfaceContainer`，不透明度 62–70%（底栏 62%，顶栏和弹层 68–70%）；
  1dp `outlineVariant` 50% 内描边（顶栏可省略）；零阴影。顶栏底部可用 24dp 圆角收边。
  底色取自当前 `colorScheme`，所以航司配色（§1.5）会自动透到玻璃上，不用另外处理。
- **替代关系**：Frosted 时不画半调网点过渡和顶部栏渐变接缝（§5），由玻璃取代。
- **对比度**：玻璃上的文字和图标对比度不低于 4.5:1（大字 3:1）。后面是地图或彩色卡片时最容易不达标，
  不达标就提高底色不透明度，不要降低模糊。
  玻璃上的次要文字和图标改用 `onSurface`：`onSurfaceVariant` 在深色主题下要 ~82% 不透明度才够 4.5:1，
  那就不像玻璃了（`SurfacesTest` 会检查）。底栏只有图标，按 3:1 检查。
- **退回实色**：省电模式、高对比度文字或系统对比度调到中 / 高、或设备不支持时，自动改用 Solid 的色调分层
  （Android 没有给应用的「降低透明度」公开开关）。
  只影响质感，颜色不变。
- **实现**：`Modifier.blur` 只模糊自身内容，做不了背景模糊；用 Haze（`hazeSource` / `hazeEffect`，
  可配 Material 3 样式）。minSdk 31 已满足 RenderEffect 要求。
- **Figma**：给浮层设 `BACKGROUND_BLUR` 28 + 半透明填充。放在透明的父 frame（如 `bottomChrome`）里的组件
  加背景模糊会渲染成黑色，此时在页面层单独放一块玻璃底板，组件本身去掉填充。

## Do / Don't
- **DO** 所有颜色取自 `colorScheme` 或经 harmonize 的状态色。
- **DO** 时间显示当地时间并标时区缩写；跨日加 `+1`。
- **DON'T** 给卡片 / 浮动栏 / 弹层加阴影。
- **DON'T** 颜色、透明度动画用带回弹的 spec。
- **DON'T** 状态只靠颜色表达。
- **DON'T** 把内容卡片做成毛玻璃；毛玻璃只用于浮层（§9）。
- **DON'T** 手调航司配色；一律用种子色跑 `SchemeExpressive` 生成（§1.5）。
