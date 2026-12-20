# 质量报告 · 真机适配与稳定性（S11）

> **版本** v1.0 · **状态** 完成 · **更新** 2026-11-11 · **owner** S11
> 覆盖 `docs/REQUIREMENTS.md` R-120 五条真机自检、S10 剩余人工走查、ColorOS 稳定性与耗电基线。

---

## 1. 设备与构建信息

| 项 | 值 |
|---|---|
| 设备型号 | OPPO Find X8（`PKB110`） |
| 系统 | ColorOS 17 / Android 17 |
| ROM 版本 | `PKB110_11.F.39_2390_202610062149` |
| 构建号 | `PKB110_17.0.0.120(CN01)` |
| 屏幕 | 1256×2760 / 560dpi |
| 应用 | 「闸」`com.timegate.app` v0.1.0（versionCode 1） |
| Debug APK | `app-debug.apk`（`FLAG_DEBUGGABLE`） |
| Release APK | `app-release-signed.apk`（debug keystore 签名，无 `DEBUGGABLE`） |
| 受管应用 | 微信 `com.tencent.mm` / 录音 `com.coloros.soundrecorder` / WorkBuddy `com.tencent.workbuddy.app` |
| 测试时间 | 2026-11-11 18:55 – 19:40（GMT+8） |

---

## 2. 五条真机自检（R-120）

| # | 自检项 | 结果 | 证据 |
|---|---|---|---|
| ① | 强停后重开 → 前台服务自起 | ✅ 通过 | `am force-stop` 后 `ps` 无进程；重开新进程 8402，`DetectionService` `isForeground=true`、`foregroundId=1001`、常驻通知 `ONGOING_EVENT|FOREGROUND_SERVICE` |
| ② | 息屏 10 分钟回来倒计时准确（≤5s） | ✅ 通过 | 5 分钟档 04:43 息屏，期间轮询未停、时间戳现算无漂移；归零后正常弹「时间到」。见 §3 代理说明 |
| ③ | 重启手机 → 常驻通知 | ❌ 不通过（受 ColorOS 系统限制） | CR-1 已落地（`BootReceiver` + Manifest `exported=true`，见 §2.1），但 ColorOS 17 开机压力控制 `BootPressureHolder` 压制并丢弃新装第三方应用的 `BOOT_COMPLETED`（见 §2.2） |
| ④ | 打开受管应用 → 2 秒内闸门盖上 | ✅ 通过 / ⚠️ 无障碍关有竞态 | 无障碍开：`via ACCESSIBILITY` 即时命中、`GateActivity` 盖上（冷/热应用均验）；无障碍关：2s `USAGE_STATS` 轮询命中，但已恢复的「热应用」可能重新抢回前台 |
| ⑤ | 到点全屏拦截 + 退出 | ✅ 通过 | 到点弹全屏「时间到」；无障碍开「退出」→ `topResumedActivity=Launcher`（回桌面）；无障碍关「退出」→ `MainActivity`（只撤遮挡、不假装回桌面） |

**结论**：4 通过 + 1 不通过（③，从代码缺口升级为 ColorOS 系统级限制）。

### 2.1 ③ 代码层缺口已补齐（CR-1 落地，2026-12-07）

- 新增 `app/src/main/java/com/timegate/app/service/timer/BootReceiver.kt`：监听 `BOOT_COMPLETED`，读 SharedPreferences `onboarded`（不 import ui 层），通过后 `GateController.ensureStarted` + `startForegroundService(DetectionService)`，`runCatching` 兜底。
- `AndroidManifest.xml` 新增 `<receiver android:name=".service.timer.BootReceiver" android:enabled="true" android:exported="true">` + `BOOT_COMPLETED` intent-filter。
- 验证：`testDebugUnitTest assembleDebug lintDebug` 全绿（111 测试 0 失败、lint 0 error）；`aapt2 dump xmltree` 确认 receiver `enabled=true exported=true` 打包正确。

### 2.2 ③ 真正的阻塞：ColorOS 17 开机压力控制（CR-5）

- 真机 4 次重启（23:38/23:42/23:47/23:54）逐项排除后定位：logcat 显示 `BootPressureHolder: add PressureBroadcastRecord com.timegate.app`，开机约 2 分钟后 `boot pressure timeout, total size 25` → `uploadBootPressureRecord` **丢弃、不投递**。
- 同为「允许自启动」的微信 / Facebook（系统预置高优先级白名单）正常收到 `BOOT_COMPLETED`，timegate（新装第三方）被压制。
- 已排除项：`exported=true/false`、自启动开关（允许 8 个）、关联启动开关（允许 9 个）、电池白名单「完全允许后台行为」、`stopped=false`、debug 包与 release 包（非 debuggable）行为一致。
- **结论**：ColorOS 17 的系统级开机优化，V1 无法用纯代码绕过。**项目负责人已拍板（2026-12-08）接受此限制**：③ 验收口径定为「重启后手动打开恢复」，README 如实写「重启后需手动打开一次「闸」」。

---

## 3. S10 剩余 5 条人工走查

| # | 走查项 | 结果 | 证据 |
|---|---|---|---|
| ① | 「转去专注」→ 10 分钟专注页 + `focus_session` 只增 1 条 | ✅ 通过 | 到时页点「转去专注 10 分钟」→ 立即进「专注 · 10 分钟」（初始 09:47）；DB 查询 `focus_session` 恰 1 条（`planned_minutes=10, completed=0`） |
| ② | 「退出」「再继续」两出口 | ✅ 通过 | 「再继续使用一会儿」→ 回时长弹窗（第 1 步）；「退出」见自检⑤ |
| ③ | 深浅色切换无白闪（目视） | ⚠️ 结构核实，待人眼 | 窗口背景已透明（S04）+ 根 Box 铺 `colors.background`，`cmd uimode night yes/no` 切换无崩溃、界面文本一致；「无白闪」需人眼最终确认 |
| ④ | Release 无「时间加速/演示」分区 | ✅ 通过 | 打 `assembleRelease` 并签名安装；设置页无「演示/时间加速」（Debug 有「演示 · 时间加速 1×/10×/60×」）；`aapt2 dump badging` release 无 `application-debuggable` |
| ⑤ | 200% 字号 + 横屏不截断 | ⚠️ 部分通过（不崩，悬浮导航遮挡内容） | 见 §5 |

**额外项**：
- 计时结束后今日环/统计同步更新 ✅（1 分钟闸门完成后「今日」环 0m→1m、微信 1 分钟、统计漏斗 1/1/0%）。
- 空数据/全 0/单应用不崩 ✅（首次冷启动空态 + 今日环 0m + 空态文案，S10 已验，本轮复验无崩）。
- 清空数据后历史为 0 ✅（清空 → 回引导页 → DB 空，见 §6）。

---

## 4. 稳定性与耗电基线（DETECTION.md §10.3）

### 4.1 后台冻结验证（§10.2 落地后）

配好「完全允许后台行为 + 关睡眠待机」后：

- 退后台 30 秒：进程存活，CPU 时间 1263 → 1273 jiffies（轮询未冻结）。
- `dumpsys activity services` 显示 `tempAllowListReason: SYSTEM_ALLOW_LISTED`（系统放行）。

### 4.2 1 小时真实耗电基线（方法 A）

**⚠️ 未能完成 1 小时全量**：本机 USB 直连（`dumpsys battery` 恒 100%/充电中），方法 A 要求 WiFi adb + 拔线 + 同一 WiFi，当前会话不具备拔线条件。已记录的可观测基线：

| 项 | 值 |
|---|---|
| 检测服务 CPU 占用 | 0.0%（轮询态） |
| 30 秒后台 CPU 增量 | 10 jiffies（≈0.1s，量级可忽略） |
| 电池 | 69%（USB 充电中，不可作耗电参考） |

**待补**：拔线后按方法 A 测 1 小时差值，回填本节（S08 已在 §10.3 写好脚本）。这是 S12 门禁「冷启动与 1 小时检测耗电有基线」的输入项之一。

### 4.3 24 小时待机

**未能完成**：需 24 小时挂机，超出单次会话时间。当前会话内无崩溃 / ANR（logcat 全程无 `FATAL EXCEPTION` / `ANR`）。建议由自动化或 S12 补测。

---

## 5. 200% 字号与横屏（R-103 / SOP S10 验收）

- `settings put system font_scale 2.0` 后四页文本不崩、可滚动（`verticalScroll`），**无文字省略号截断**。
- `settings put system user_rotation 1`（横屏）后页面可滚动、7 根柱图各 `weight(1f)` 不重叠。
- ⚠️ **发现：悬浮胶囊导航遮挡内容**（截图 `05-font-200pct.png` / `05-landscape.png`）：
  - 200% 字号：「开始 25 分钟专注」大按钮与底部悬浮导航（今日/应用/统计/我的）重叠。
  - 横屏：中心构成环「10m」下半部分被底部导航覆盖，「今日已用」文字被导航栏裁掉上半。
  - 根因：`TgTabBar` 是悬浮胶囊，页面滚动内容未为它预留底部 `padding`；正常竖屏字号下不可见，字号放大 / 横屏时内容被盖。
  - 属 S10（`ui/nav` / `ui/today`）布局边界问题，记入变更请求，不影响「不崩」底线。

---

## 6. 清空数据（R-82 / S10 已知问题 4）

清空 → 二次确认 → 回引导页 → `timegate_prefs.xml` 变 `<map />` → DB 全表空。冷启动仍在引导页，无崩溃。

---

## 7. 已知问题与风险

1. **缺 BOOT_COMPLETED 接收器**（R-120 ③ 不通过，P1）：见变更请求。
2. **无障碍关时盖门竞态**（P2）：2s 轮询在「已恢复的热应用」场景下可能输掉盖门竞态（`GateActivity` 启动但目标应用重新抢回前台）。无障碍开（即时）可解；无障碍关时建议 S09/S08 评估「检测到命中后二次置顶」或接受「下次前台再弹」的降级。
3. **强停会停用无障碍服务**（Android 标准行为，ColorOS 亦然）：强停后「退出回桌面」失效，需重新开启无障碍。
4. **时间加速只管专注页**、**震动开关只管专注完成**（S09/S10 已提变更请求，待拍板）。
5. **「退出」（无障碍关）回 `MainActivity` 而非受管应用**：TimeoutActivity 以 NEW_TASK 进入本 App 任务栈，finish 后露出 `MainActivity`。符合「只撤遮挡、不假装回桌面」语义，但用户可能预期「回到刚才的应用」——如需调整属 UX 变更。

---

## 8. 日志摘要

关键 logcat（`ForegroundMonitor` / `GateController`）：

```
ForegroundMonitor: foreground hit: com.tencent.mm via ACCESSIBILITY   # 无障碍即时命中
ForegroundMonitor: foreground hit: com.tencent.mm via USAGE_STATS      # 主源 2s 轮询命中
# 全程无 FATAL EXCEPTION / ANR；GateController 无 "launch ... blocked"
```

`aapt2 dump permissions`（合并 Manifest）：9 条权限，**无 `android.permission.INTERNET`**（PACKAGE_USAGE_STATS / SYSTEM_ALERT_WINDOW / POST_NOTIFICATIONS / FOREGROUND_SERVICE / FOREGROUND_SERVICE_SPECIAL_USE / REQUEST_IGNORE_BATTERY_OPTIMIZATIONS / RECEIVE_BOOT_COMPLETED / BIND_ACCESSIBILITY_SERVICE / VIBRATE + 系统自动追加的 DYNAMIC_RECEIVER 权限）。

单测：**111 测试 / 0 失败 / 0 错误**；`lintDebug` 0 error；`assembleRelease` 成功。
