# UI 规格 · 闸 / TimeGate（S10）

> **版本** v1.1 · **状态** 已交付（T-04 ~ T-08 收尾，2026-12-08） · **更新** 2026-12-08 · **owner** S10
> **唯一视觉权威**：`demo/index.html`（冻结只读）；**组件唯一入口**：`docs/DESIGN.md` §10
> **需求口径**：`docs/REQUIREMENTS.md` R-63 / R-90 / R-91 / R-100~R-103 / R-110 / R-82
> **上游交接**：`docs/handoff/S05.md`（组件）、`S06.md`（仓库/Clock/DayKey）、`S07.md`（引导/偏好）、`S09.md`（闸门计时）、`S12.md` §四 CR-6 / CR-7（本轮修法）

---

## 0. 一句话

四 Tab（今日 / 应用 / 统计 / 我的）+ 一个全屏专注覆盖层；所有数据经 `TimeGateRepository` 的 Flow 实时刷新，所有时间经 S06 的 `Clock` / `DayKey` / `RemainingTime`，页面层只消费 S05 的 10 个组件、不新造按钮，也不额外加 tint。

---

## 1. 页面 ↔ 需求 ID ↔ 截图

| # | 页面（Composable） | 需求 ID | 关键元素 | 截图（S11 真机 / S13 归档） |
|---|---|---|---|---|
| 0 | `ui/nav/TimeGateRoot` | R-10、R-103、R-110 | `isOnboarded` 分流、`TimeGateTheme` 壳、深浅色无白闪、玻璃通透度覆盖、入口接线 | `docs/assets/screenshots/00-nav-dark.png` / `00-nav-light.png` |
| 0b | `ui/nav/MainShell` | R-100~R-103、R-110 | 玻璃胶囊 `TgTabBar`（**占位**，今日/应用/统计/我的）、专注覆盖层 | `docs/assets/screenshots/00-tabs.png` |
| 1 | `ui/today/TodayScreen` | **R-101** | 构成环 `TgRing(segments)`、主 CTA（环下方）、图例、比昨天、最想先放下、挑应用 | `01-today.png` / `01-today-empty.png` |
| 2 | `ui/apps/AppsScreen` | **R-100**、R-13 | `TgListRow` 列表、添加 / 移除 / 改名 / 单应用上限（1–120）、空态 `TgEmptyState` | `02-apps.png` / `02-apps-empty.png` / `02-apps-add.png` |
| 3 | `ui/stats/StatsScreen` | **R-102** | 7 天柱图（今日实色、其余 40% 半透明）、按应用排行、闸门漏斗 total/passed/abandoned | `03-stats.png` / `03-stats-zero.png` |
| 4 | `ui/focus/FocusScreen` | **R-90**、**R-91**、**R-63** | 25 分钟 / 10 分钟倒计时、放弃专注、完成时轻震动、演示加速提示 | `04-focus-25.png` / `04-focus-10.png` |
| 5 | `ui/settings/SettingsScreen` | **R-103**、R-82、R-83 | 主题（系统/浅/深）、玻璃通透度、震动反馈、时间加速（仅 Debug）、清空全部数据 | `05-settings.png` / `05-settings-debug.png` |

> 截图文件由 S11 真机走查产出、S13 归档到 `docs/assets/screenshots/`；本表是占位清单，S10 不写 `docs/assets/**`（归 S13）。

---

## 2. 导航结构与入口接线

```
MainActivity.setContent（S04 已落地，2026-11-11）
└─ TimeGateRoot
   ├─ TimeGateTheme(darkTheme = 主题偏好 / 系统)
   │  └─ CompositionLocalProvider(LocalTimeGateColors provides 玻璃通透度覆盖)
   ├─ if (!OnboardingPreferences.isOnboarded(context))
   │     OnboardingFlow(onFinished = { markOnboarded; 切首页 })
   └─ else MainShell
         ├─ 有进行中 focus_session → FocusScreen（全屏，隐藏 TabBar）
         └─ 无 → Column { Box(weight(1f)) { 四 Tab 内容 }; TgTabBar 占位 }
```

### 2.1 导航占位与胶囊玻璃外观（T-04 / T-05 / T-06，2026-12-08）

S12 实测（C-7）：Find X8 / 1256×2760px / `font_scale=1.0` 下，「开始 25 分钟专注」整块落在悬浮胶囊 bounds 内，首屏不可见、误点切到「统计」；S11 的 CR-2（200% 字号 / 横屏遮挡）同根因——**浮层 + 写死的 110dp 补偿高度，两者没有联动**。

| 项 | 修法 | 为什么有效 |
|---|---|---|
| T-04 | `MainShell` 改 `Column { Box(weight(1f)) { 四页 }; TgTabBar() }`，去掉 `align(BottomCenter)` 浮层 | 导航成为**占位**兄弟节点，页面可滚动视口在胶囊上方结束；内容 bounds 不可能与胶囊相交，200% 字号胶囊变高时 `weight(1f)` 自动收口 |
| T-05 | 四页根布局的 `bottom = 110.dp` 改为 `TgTabBarMetrics.contentBottomPadding`（12dp 呼吸间距）；胶囊尺寸抽成 `TgTabBarMetrics.barHeight / compactBarHeight / horizontalPadding / verticalPadding / outerHeight` 单一来源 | 110dp 是「补偿浮层高度」的魔法数，占位后失去意义；小间距只用于视觉呼吸，不再随胶囊高度失效 |
| T-06 | `TgTabBar` 外层加 `navigationBarsPadding()` | 胶囊底边原先距屏幕底仅 35px，全面屏手势条会压住标签 |
| T-07 | 主 CTA「开始 25 分钟专注」上移到构成环正下方 | 窄屏首屏即可触达主操作，不必先滚动（拍板结论见 §8 第 7 条） |
| T-08 | 设置页「震动反馈」开关 / 「玻璃通透度」滑块从调用侧补 `Modifier.semantics { contentDescription = … }` | TalkBack 读得出具体控件名；S05 的 T-09（组件形参）仍是后续变更请求 |

**视觉不变（硬约束）**：胶囊仍是「半透明渐变面 + 顶部 1dp 高光 + 底部暗边 + 0.5dp 描边」的玻璃（`DESIGN.md` §8），50% 圆角、选中项 `tintOn`（tint 第 1 处）、弹簧指示器全部原样保留；本次只改**容器结构**，不动 `ui/theme/**` 与任何色值 / 圆角 / 视觉 token。`TgTabBarMetrics` 只抽取与原来完全相同的数值（64 / 56 / 16 / 10dp）。

**验收口径**：不靠「测试通过」判断——浮层时代 `performScrollTo()` 无法把节点滚到「不被遮挡」的位置（遮挡不算裁剪）。必须实测 `uiautomator` 语义树里主 CTA bounds 与胶囊 bounds **无交集**：默认字号首屏可见，200% 字号滚到底仍无交集。取证见 `docs/handoff/S10.md`「T-04 ~ T-08 收尾」。

**应用入口接线（S09「给 S10」第 1 条）**：`TimeGateRoot` 在引导完成后用 `LaunchedEffect` 顺序启动

1. `GateController.ensureStarted(appContext)` —— 订阅 `ForegroundMonitor.events`、编排闸门；
2. `startForegroundService(Intent(appContext, DetectionService::class.java))` —— 前台检测服务。

二者不接则「打开受管应用不会弹闸门、检测不跑」。启动失败用 `runCatching` 兜底并写日志，不崩、不阻断用户（`R-33`）。放在导航壳而非 `TimeGateApp`，避免用户未授权就起服务。

**转去专注（S09「给 S10」第 2 条）**：`TimeoutActivity.onStartFocus` 已派发 `GateEvent.StartFocus` 并由 `GateFlow` 插入一条 10 分钟 `focus_session`。`MainShell` 观察 `observeFocusSessions()`，由 `FocusMath.resumableSession()` 取最新一条未完成、未写 `endedAt`、未过期的会话直接续接，**不重复插入**。完成 → `updateFocusSession(copy(endedAt=now, completed=true))`；放弃 → `completed=false`（同样写 `endedAt` 以关闭页面）。25 分钟专注由今日页入口自行 `insertFocusSession`。

> ✅ 2026-11-11 收尾复核：S09 已在 `onStartFocus` 里 `dispatch(StartFocus)` 后用 `setClassName` 拉起 MainActivity（`EXTRA_OPEN_FOCUS=true`），S04 的 `onCreate` / `onNewIntent` 均读取该 extra，S10 的 `MainShell.fromTimeout` 据此进入 10 分钟专注覆盖层；S04 另已补 `Theme.TimeGate` 的透明窗口背景。三环节签名与 extra 字面值逐一对齐、无重复 `insertFocusSession`。端到端「点按钮立刻进 10 分钟专注页」需完整闸门计时流程，交 S11 人工走查，见 `docs/handoff/S10.md`「收尾复核与闭环验证」。

**专注期间仍走闸门**：专注页只是覆盖层，不停 `DetectionService`、不改 `app_policy.managed`，因此打开受管应用照常触发闸门（R-90）。

---

## 3. 数据口径（只经 TimeGateRepository）

| 页面 | 读（Flow） | 写（suspend） | 时间口径 |
|---|---|---|---|
| 今日 | `observeManagedApps` / `observeUsageSessions(today)` / `observeDaySummary(today)` / `observeDaySummary(yesterday)` | — | `DayKey.today(zone, now)`；昨天 = `DayKey.of(now − 24h, zone)` |
| 应用 | `observeManagedApps` / `observeUsageSessions(today)` | `upsertApp` / `deleteApp` / `renameApp` | `DayKey.today` |
| 统计 | `observeDaySummary` × 7 / `observeUsageSessions` × 7 / `observeGateLogs` × 7（各 `combine`） | — | `StatsMath.lastSevenDayKeys`（`LocalDate.minusDays`，跨月跨年正确） |
| 专注 | `observeFocusSessions` | `insertFocusSession` / `updateFocusSession` | `RemainingTime.elapsedSeconds` 现算，不存剩余秒 |
| 设置 | SharedPreferences（不在 Room 五表） | `clearAll` + `OnboardingPreferences.reset` + `UiPreferences.reset` | — |

- **今日环中心总数**优先按 `usage_session.actual_minutes` 求和，无会话时才退回 `day_summary.total_minutes`；已移除应用的历史分钟归入「其他」，保证「环中心总数 = 各段之和」（R-101 验收）。
- S09 `GateFlow.finishSession` 同时写 `usage_session.actual_minutes` 与 `day_summary`，页面用 Flow 观察，因此**计时结束后今日环与统计同步更新**。
- **闸门漏斗**（S09「给 S10」第 3 条）：`gate_log.outcome` 中 `PASSED` 记 passed，三类 `ABANDONED_*` 记 abandoned，total = 全部日志数；统计口径为最近 7 天。
- 无任何页面直接碰 DAO、无 `System.currentTimeMillis()`（统一经 `Clock`；S07 `InstalledApps` 内部的时间读取属 S07 代码，S10 只读消费）。

---

## 4. 空态与边界（SOP S10 验收）

| 情况 | 处理 |
|---|---|
| 空数据 / 全部为 0 | 今日环只画灰色轨道 + `TgEmptyState`；统计柱高取最小可见高度、漏斗 0%；无除零、无 `max()` 空列表异常 |
| 只有 1 个应用 | 环只有 1 段且总和 = 总数；`AppsMath.canRemove(1) == false`，最后一个不允许移除（R-13），但仍保留空态分支 |
| 大字号 200% | 所有文案用 `sp` + `heightIn` / `wrapContentHeight`，不设 `maxLines` / `Ellipsis`；页面 `verticalScroll`；Chip 行可横向滚动；`TgRing` 中心 `unbounded` 不裁切 |
| 导航占位 / 200% 字号 | `TgTabBar` 是 `Column` 占位节点，内容视口 `weight(1f)` 自动收口；四页只留 `TgTabBarMetrics.contentBottomPadding`（12dp）呼吸间距，**无 110dp 魔法数**，胶囊变高也不遮挡 |
| 横屏 | 页面可滚动、无固定高度文字容器；7 根柱图各 `weight(1f)` 不重叠；`navigationBarsPadding()` 避让手势条 |
| 深浅色切换 | `TimeGateRoot` 只改 `darkTheme` 参数触发重组，不重建窗口；根 Box 铺 `colors.background`；窗口级白闪需 S04 变更请求（见 handoff） |
| 清空数据 | 二次确认 → 删库重建 + `onboarded` / UI 偏好重置 → 回引导页（R-82） |

---

## 5. 组件消费与 tint 落点

页面层只调用 `TgButton / TgCard / TgTabBar / TgSheet / TgRing / TgChip / TgSwitch / TgSlider / TgListRow / TgEmptyState`；唯一「非组件库」控件是改名用的 `BasicTextField`（组件库无输入框，与 S09 `GateScreens` 同一做法），没有自造按钮 / 卡片 / 开关。

| DESIGN.md §4 的 5 处 | S10 落点 |
|---|---|
| ① Tab 选中 | `TgTabBar`（组件内部） |
| ② 开关打开 | `TgSwitch`（组件内部） |
| ③ 环形分段 | `TgRing(segments)`：今日构成环、专注剩余环；段色只用 `colors.tintOn.copy(alpha)`，无硬编码色值 |
| ④ 图表 / 数据条 | `TgSlider` / `TgListRow.progress`（组件内部）；统计柱图、漏斗条自绘，走 `tint → tintOn` 渐变，今日实色、其余 40% 半透明 |
| ⑤ 可点文字与选中态 | `TgChip` 选中（组件内部） |

页面其余部分一律黑白灰；无 `Color(0x…)` 字面量。玻璃通透度通过 `CompositionLocalProvider(LocalTimeGateColors provides colors.copy(glassTop/glassBottom alpha))` 覆盖 S05 静态基线，**不改 S05 主题文件**。T-06 只给 `TgTabBar` 加 `navigationBarsPadding()`、T-05 只抽尺寸常量，均未改 S05 视觉 token（变更请求见 handoff/S10.md）。

---

## 6. 设置项

| 项 | 控件 | 存储 | 生效范围 |
|---|---|---|---|
| 主题 系统 / 浅色 / 深色 | 3 × `TgChip` | `UiPreferences.KEY_THEME` | `TimeGateRoot` 的 `TimeGateTheme(darkTheme)`，即时重组 |
| 玻璃通透度 0–100（默认 60） | `TgSlider`（T-08 补 `contentDescription = "玻璃通透度"`） | `KEY_GLASS` | 覆盖 `LocalTimeGateColors.glassTop/glassBottom` 的 alpha |
| 震动反馈（默认开） | `TgSwitch`（T-08 补 `contentDescription = "震动反馈"`） | `KEY_HAPTIC` | S10 专注完成时的轻震动；S09 预警震动由 S09 自己控制（见 handoff 变更请求） |
| 时间加速 1× / 10× / 60× | 3 × `TgChip`，**仅 Debug 包渲染** | `KEY_SPEED` | 只加快专注页演示倒计时，不写回时间戳、不影响闸门计时 |
| 清空全部数据 | `TgSheet` 二次确认 + `TgButton(Danger)` | — | `clearAll()` + 偏好重置 + 回引导页 |

**时间加速的 Debug 判定**：`TimeGateNav.isDebugBuild(context)` 读 `ApplicationInfo.FLAG_DEBUGGABLE`，等价于 `BuildConfig.DEBUG`（Debug APK 为 true，Release 默认 false）。AGP 9 默认不生成 `BuildConfig` 类，故不引用它，避免为 S10 去改 S04 的 Gradle；Release 包整个「演示」分区不渲染，**没有入口**。若 S04 打开 `buildFeatures.buildConfig = true`，可替换为编译期常量（见 handoff 变更请求）。

---

## 7. 验收对照（SOP §5 S10）

| 验收标准 | 落地方式 |
|---|---|
| 四页与冻结版一致 | 结构 / 文案对齐 `demo/index.html` 四个 `data-screen`；四页全 Compose，无 WebView（R-110）；有意差异见 §8 |
| 空数据、全 0、只有 1 个应用都不崩 | 见 §4；`TodayMathTest` / `StatsMathTest` / `AppsMathTest` 逐项覆盖 |
| 计时结束后今日环与统计同步更新 | 全部走 `TimeGateRepository` 的 Flow，S09 写库即触发重组 |
| 切换深浅色无白闪 | 主题参数重组 + 根 Box 铺背景（窗口层残留见 handoff 变更请求） |
| 时间加速只在 Debug 可见 | `debugBuild` 分区渲染；Release 无入口 |
| 大字号与横屏不截断 | `sp` + `heightIn` + `verticalScroll`，见 §4 |
| **主 CTA 与导航不重叠（C-7 / CR-2）** | T-04 占位 + T-05 单一来源 + T-06 手势条避让 + T-07 上移；真机 `uiautomator` bounds 无交集（默认字号首屏、200% 字号滚到底两档实测） |

---

## 8. 与 demo 的有意差异（勿当 bug 修回）

1. demo 的「点任意一行进入闸门」改为「点一行打开详情 Sheet（查看 / 改名 / 上限 / 移除 / 现在打开）」——原生需显式管理入口。
2. demo「右键改名」改为 Sheet 内 `BasicTextField`，移动端无右键。
3. demo 清空「外观与演示设置会保留」；原生按 R-82「回到首次启动状态」同时重置 `onboarded` 与 UI 偏好，并有二次确认。
4. demo 时间加速同时加速闸门计时；原生 S10 只加速专注页演示倒计时（S09 计时服务未提供倍率注入点，见 handoff 变更请求）。
5. demo 漏斗为全局累计；原生按最近 7 天 `day_key` 聚合，与 7 天柱图 / 排行口径一致。
6. demo「现在打开」直接启动受管应用；原生同样启动，由 `DetectionService → GateController` 触发真实闸门。
7. **T-07 首屏信息层级结论（2026-12-08）**：demo 把「开始 25 分钟专注」放在页面最末；原生拍板采用「**主 CTA 上移到构成环正下方**」，让 359dp 窄屏首屏即可触达主操作，不依赖滚动、也不会与底部导航争抢命中区。冻结版其余顺序与文案不变。若后续项目负责人改选「接受窄屏需滚动」，只需把该按钮移回页面末尾并改写本条。
8. demo 的导航是悬浮覆盖层，页面靠固定底部留白避让；原生 T-04 起改为 `Column` 占位（视觉仍是同一颗玻璃胶囊），页面不再用魔法数补偿高度——结构差异，不是外观差异。
