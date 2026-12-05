# flyRecorder — 需求文档 v0.1

> 状态：草案，待确认 · 2026-12-05

## 1. 定位

个人**飞行记录 + 统计** Android App（Kotlin / Jetpack Compose），视觉语言为 Material 3 Expressive。
参考 Flighty 的信息密度与仪式感，但 MVP **不做实时追踪**，先把「记下每一次飞行、看见自己的飞行足迹」做到极致。

- 用户：先自用（不上架，不考虑 GMS / 国内渠道差异）
- 航班范围：国内 + 国际；**「国内」按澳大利亚设计**（Qantas / Virgin Australia / Jetstar / Rex，SYD/MEL/BNE/PER…，AEST/AEDT/AWST 等多时区）
- 语言：**英文为主**（en-AU：日期 `Thu, 18 Dec`、km、24h 可切 12h）；保留简体中文设计稿，后续做多语言（Android string resources + 应用内语言切换）
- 流程：**先在 Figma 完成 hifi → 再开始 coding**

## 2. MVP 功能

### 2.1 添加航班
- 输入 **航班号 + 日期** → 调用航班 API 自动填充：航司、出发/到达机场、计划与实际起降时间、航站楼、机型、飞机注册号
- 查不到（历史太久 / API 不覆盖）时 → **手动录入**：机场搜索（IATA/ICAO/城市/中文名）、航司搜索、时间、机型
- 用户补充字段：座位号、舱位（经济/超经/商务/头等）、座位类型（靠窗/中间/过道）、出行目的（商务/休闲/其他）、备注
- 同一天多段（中转）可连续添加

### 2.2 航班列表（首页）
- 分「即将出行」与「历史」两段
- 即将出行卡片：倒计时、起降时间（当地时间）、航站楼/登机口、状态（**打开 App / 下拉时刷新**，非推送）
- 历史按年份分组，可按航司/机场/年份筛选，支持搜索

### 2.3 航班详情
- 时间线：计划 vs 实际（起飞、落地），延误分钟数
- 航线大圆弧地图、飞行距离（大圆距离）、飞行时长
- 机型、注册号、该注册号是否飞过（"你第 3 次坐这架飞机"）
- 编辑 / 删除

### 2.4 统计（"护照"页）
- 总航班数、总里程（km / mi，含"绕地球 x 圈"）、总飞行时长
- 机场数、航司数、国家/地区数、机型数
- Top 榜：最常飞航线、机场、航司、机型
- 最长 / 最短航班、最早 / 最晚出发
- 按年份 / 全部 切换
- 足迹地图：所有航线大圆弧 + 机场点

### 2.5 设置
- 主题：种子色预设 / 跟随壁纸（Material You）、深色 / 浅色 / 跟随系统
- 单位：km / mi；时间：24h / 12h
- 语言：English / 简体中文（v1.1）
- 数据：导出 / 导入 JSON（完整备份）、导出 CSV

## 3. v2 及以后（MVP 不做，但架构预留）
- 实时追踪 + 状态变化推送（延误、登机口变更、起降）
- Android 16 进度式 Live Update 通知、桌面 Widget
- 前序航班追踪（"我的飞机现在在哪"）
- 从 Flighty CSV / 日历 / 邮件确认函导入
- 年度回顾（可分享图片）、登机牌照片 / 扫码
- 云同步

## 4. 数据

| 类型 | 来源 | 说明 |
| --- | --- | --- |
| 机场 | OurAirports（公有领域） | 打包进 App，离线搜索；补中文名 |
| 航司 / 机型 | OpenFlights（ODbL，需署名）+ 手工补充 | 打包进 App |
| 航班查询（澳洲国内 + 国际） | AeroDataBox（RapidAPI，有免费额度） | 主数据源；待验证 Rex 等区域航司覆盖 |
| 航班查询（中国航班，可选） | 飞常准 Variflight API（付费） | 仅在需要中国国内航班细节时接入 |

- 封装 `FlightDataSource` 接口，按航司/航线路由到不同提供方，查询失败退回手动录入
- 自用阶段 API Key 放 `local.properties`，不进仓库
- 距离用机场经纬度本地计算大圆距离，不依赖 API
- **所有时间存 UTC + 机场时区**，展示用当地时间

## 5. 技术栈（草案）
- Kotlin、Jetpack Compose、Material 3（Expressive API）
- 架构：单 Activity + Navigation Compose，MVVM + Repository
- 存储：Room（航班）+ 预置只读库（机场/航司/机型）、DataStore（设置）
- 网络：Ktor 或 Retrofit + kotlinx.serialization；时间：kotlinx-datetime
- DI：Hilt 或 Koin（倾向 Koin，轻量）
- 地图：MVP 用 **Compose Canvas 自绘矢量世界地图**（离线、风格可完全贴合设计系统）；v2 实时追踪再考虑 MapLibre
- 配色：MaterialKolor（种子色 → M3 ColorScheme）+ `dynamicColorScheme`（壁纸取色）
- minSdk 31（Material You 动态取色），targetSdk 最新

## 6. Hifi 设计范围（Figma）

尺寸：Pixel 412 × 915 dp；每个页面出 **深色 + 浅色**。

0. **设计系统页**：Figma Variables（颜色 light/dark 两套 mode、圆角、间距、字号），组件库
1. 首页：即将出行 + 历史列表（含空状态）
2. 添加航班：输入航班号/日期 → 查询结果确认 → 补充信息；手动录入分支
3. 航班详情
4. 统计 / 护照页
5. 足迹地图（全屏）
6. 设置 + 主题选择

组件：浮动底部导航、航班卡片（即将/历史两种密度）、状态徽章、时间线、Segmented List、Chip Row、统计卡（Bento）、机场搜索行、大圆弧航线图

## 7. 待确认
- [ ] 航班 API 预算（每月多少可以接受）
- [ ] 大概有多少条历史航班要补录？是否需要从其他 App 导入（Flighty / 航旅纵横 / 表格）
- [ ] 主力测试机型号 / Android 版本
- [ ] App 名称是否就叫 flyRecorder
