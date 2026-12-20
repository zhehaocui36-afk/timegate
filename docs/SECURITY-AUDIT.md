# 安全审计 · 闸 / TimeGate（S12）

> **版本** v1.0 · **状态** 通过（G2 出口） · **更新** 2026-12-08 · **owner** S12
> 对照 `docs/REQUIREMENTS.md` R-02 / R-24 / R-46 / R-81 / R-83 / R-110 / R-111 与
> `docs/TEST-PLAN.md` §3.5 的 ST-01 ~ ST-06 逐条取证。
> 审计对象：Debug 与 Release 两个合并 Manifest + `app/src/main` 全量源码。**本轮未修改任何产品代码。**

---

## 0. 结论

| ID | 审计项 | 对应需求 | 结果 | 证据 |
|---|---|---|---|---|
| ST-01 | 合并 Manifest 无 `INTERNET` | R-02 · R-83 | ✅ 通过 | §1：debug / release 两个 APK 的 `aapt2 dump permissions` 均无 `android.permission.INTERNET` |
| ST-02 | exported 组件审计 | R-46 | ✅ 通过（1 项白名单例外） | §2：业务组件仅 `MainActivity`（launcher）与 `BootReceiver`（`BOOT_COMPLETED` 系统广播）为 `exported=true` |
| ST-03 | 无障碍自我限权 | R-24 | ✅ 通过 | §3：`getText(` / `getContentDescription(` 命中 **0**；只订阅 `typeWindowStateChanged`；`canRetrieveWindowContent="false"` |
| ST-04 | Entity 无 `Date` 字段 | R-81 | ✅ 通过 | §5：五张表全部用 `day_key TEXT`，源码无 `java.util.Date` / `LocalDate` 字段 |
| ST-05 | 回桌面唯一路径 | R-111 | ✅ 通过 | §4：全仓 `performGlobalAction` 仅 `AccessibilityBridge.goHome()` 1 处 |
| ST-06 | 无 WebView | R-110 | ✅ 通过 | §6：`WebView` / `loadUrl` / `WebSettings` 代码引用 0 处（仅注释提到「无 WebView」） |
| — | 日志脱敏 | R-24 延伸 | ✅ 通过 | §7：6 处 `Log` 均不输出 `intentText` / `alternative` 等用户输入 |
| — | 密钥与网络 SDK | R-02 · R-83 | ✅ 通过 | §8：仓库无密钥文件、无硬编码密钥、无 okhttp/retrofit/ktor/firebase 等联网依赖 |

**一句话**：零联网承诺成立，无障碍只读包名，回桌面只有一条路径；唯一 `exported=true` 的例外是系统开机广播接收器（已由项目负责人认可，见 §2.3）。

---

## 1. ST-01 · 合并 Manifest 权限（R-02）

### 1.1 实际权限清单（9 条）

```
$ aapt2 dump permissions app/build/outputs/apk/debug/app-debug.apk
uses-permission: name='android.permission.PACKAGE_USAGE_STATS'
uses-permission: name='android.permission.SYSTEM_ALERT_WINDOW'
uses-permission: name='android.permission.POST_NOTIFICATIONS'
uses-permission: name='android.permission.FOREGROUND_SERVICE'
uses-permission: name='android.permission.FOREGROUND_SERVICE_SPECIAL_USE'
uses-permission: name='android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS'
uses-permission: name='android.permission.RECEIVE_BOOT_COMPLETED'
uses-permission: name='android.permission.BIND_ACCESSIBILITY_SERVICE'
uses-permission: name='android.permission.VIBRATE'
permission: com.timegate.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION     ← androidx 库自建，非系统权限
```

| 权限 | 归类 | 来源 | 说明 |
|---|---|---|---|
| `PACKAGE_USAGE_STATS` | 必需 #1 | `docs/PERMISSIONS.md` §1.1 | 前台检测主源（`AppOps`，需系统设置页授予） |
| `SYSTEM_ALERT_WINDOW` | 必需 #2 | §1.2 | 闸门盖在受管应用之上 + Android 10+ 后台起 Activity 豁免 |
| `POST_NOTIFICATIONS` | 必需 #3 | §1.3 | 常驻倒计时通知与剩 1 分钟预警 |
| `FOREGROUND_SERVICE` | 必需 #4 | §1.4 | 检测 / 计时前台服务 |
| `FOREGROUND_SERVICE_SPECIAL_USE` | 必需 #4 | §1.4 | Android 14+ 的 FGS 类型，缺则抛 `MissingForegroundServiceTypeException` |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 必需 #5 | §1.5 | 电池白名单，避免息屏被杀 |
| `RECEIVE_BOOT_COMPLETED` | 可选 #6 | §2 | 开机广播（ColorOS 实际会压制，见 QA.md 已知限制） |
| `BIND_ACCESSIBILITY_SERVICE` | 可选 #7 | §2 | 无障碍加速（可选增强） |
| `VIBRATE` | 体验 | `ui/focus` · `service/timer` | 专注完成震动，非敏感 |

### 1.2 零联网取证

- **Debug**：`aapt2 dump permissions app-debug.apk` → 上表，`INTERNET` 出现次数 **0**。
- **Release**：`aapt2 dump permissions app-release-unsigned.apk` → 同样 9 条，`INTERNET` **0**。
- **无联网 SDK**：`gradle/libs.versions.toml` + `app/build.gradle.kts` 中检索 `okhttp|retrofit|ktor|volley|firebase|play-services` → **0 命中**。依赖只有 AndroidX（core / lifecycle / activity / compose / room）。
- **CI 侧**：`.github/workflows/ci.yml` 已有 `aapt2 dump permissions` + `grep INTERNET` 断言（S04 落地），与本审计互证。

> 结论：应用进程没有 `INTERNET` 权限，即便未来误引入联网代码也无法建立 socket（R-02 的「能力层面」保证）。

---

## 2. ST-02 · exported 组件审计（R-46）

### 2.1 Release 包（对外发布形态，最重要）

| 组件 | 类型 | exported | 判定 |
|---|---|---|---|
| `com.timegate.app.MainActivity` | Activity | **true** | ✅ 唯一 launcher（`MAIN` / `LAUNCHER`），必须 true |
| `com.timegate.app.service.timer.BootReceiver` | Receiver | **true** | ⚠️ **白名单例外**，见 §2.3 |
| `com.timegate.app.service.detection.DetectionService` | Service | false | ✅ |
| `com.timegate.app.service.detection.TimeGateAccessibilityService` | Service | false | ✅ 无障碍服务由 `BIND_ACCESSIBILITY_SERVICE` 保护，无须 exported |
| `com.timegate.app.ui.gate.GateActivity` | Activity | false | ✅ 只能由本应用拉起，防外部伪造闸门 |
| `com.timegate.app.ui.timeout.TimeoutActivity` | Activity | false | ✅ 同上（也导致仪器测试无法 `adb am start` 直拉，见 handoff/S11.md 已知坑） |
| `com.timegate.app.service.timer.TimerService` | Service | false | ✅ |
| `androidx.startup.InitializationProvider` | Provider | false | ✅ 三方库初始化（lifecycle / emoji2 / profileinstaller），`authorities=com.timegate.app.androidx-startup` |
| `androidx.room.MultiInstanceInvalidationService` | Service | false | ✅ Room 三方组件 |

### 2.2 Debug 包额外项（不进 Release）

| 组件 | exported | 用途 | 判定 |
|---|---|---|---|
| `androidx.activity.ComponentActivity` | false | **S12 新增**：Compose 仪器测试的空壳宿主，声明在 `app/src/debug/AndroidManifest.xml` | ✅ `exported=false`，release 包不存在（已用 `aapt2` 对比确认） |
| `androidx.compose.ui.tooling.PreviewActivity` | true | Compose `@Preview` 预览工具（`debugImplementation ui-tooling` 自带） | ✅ 仅 debug、仅 IDE 预览使用，release 包不存在 |

### 2.3 白名单例外 · `BootReceiver`

- **为什么 `exported=true`**：`BOOT_COMPLETED` 是 **protected broadcast**，只有系统（`android.uid.system`）能发送；第三方应用即使显式构造该广播也会被系统拒绝。因此 `exported=true` 在这里不产生「任意应用可唤起接收器」的风险。
- **为什么不能设 false**：ColorOS 17 对 `exported=false` 的系统广播接收器**不投递**（S09/S11 真机实测，见 `handoff/S11.md` §五 CR-5）。设为 false 等于自废开机恢复能力。
- **接收器做了什么**：`onReceive` 只读 SharedPreferences 的 `onboarded`，为 true 时 `GateController.ensureStarted` + `startForegroundService(DetectionService)`，全程 `runCatching` 兜底；不解析 Intent 数据、不执行外部输入。
- **结论**：列白名单例外，接受。真机上 ColorOS 仍会压制新装应用（CR-5，已由项目负责人 2026-12-08 拍板接受）。

---

## 3. ST-03 · 无障碍自我限权（R-24）

| 约束 | 取证方式 | 结果 |
|---|---|---|
| 代码不出现 `getText(` / `getContentDescription(` | `grep -rn "getText(\|getContentDescription(\|getChildNodes\|getNodeInfo" app/src/main/java \| wc -l` | **0** |
| 只订阅 `typeWindowStateChanged` | `res/xml/accessibility_service_config.xml`：`accessibilityEventTypes="typeWindowStateChanged"`；`TimeGateAccessibilityService.onAccessibilityEvent` 内 `if (event.eventType != TYPE_WINDOW_STATE_CHANGED) return` | ✅ 双重保证 |
| 只读 `event.packageName` | `accessibilitySource.onWindowStateChanged(event.packageName?.toString())` | ✅ 唯一读取字段 |
| `canRetrieveWindowContent="false"` | 同上 XML 配置 | ✅ |
| 不申请 interactive windows | XML 无 `canPerformGestures` / `canRequestFilterKeyEvents` / `canRequestTouchExplorationMode`；`accessibilityFlags="flagDefault"` | ✅ |
| 只用于「退出回桌面」 | `performGlobalAction(GLOBAL_ACTION_HOME)` 仅 1 处，见 §4 | ✅ |

无障碍配置原文：

```xml
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault"
    android:canRetrieveWindowContent="false"
    android:description="@string/timegate_accessibility_description"
    android:notificationTimeout="100" />
```

> 也就是说：这个无障碍服务「看得见哪个包名到了前台」，但**读不到屏幕上任何一个字**。

---

## 4. ST-05 · 回桌面唯一路径（R-111）

```bash
$ grep -rn "performGlobalAction\|GLOBAL_ACTION" app/src/main/java
service/timer/AccessibilityBridge.kt:8   * 注释
service/timer/AccessibilityBridge.kt:29  * 注释
service/timer/AccessibilityBridge.kt:31  service?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) == true
```

- 全仓 **只有 1 处调用**，在 `AccessibilityBridge.goHome()`。
- **没有**任何 `Intent(ACTION_MAIN).addCategory(CATEGORY_HOME)` 式的后台 HOME 跳转（Android 10+ 被系统限制，属反模式）。
- 无障碍实例缺失时 `goHome()` 返回 `false`，上层只撤遮挡、不假装成功（R-22 降级路径）。

---

## 5. ST-04 · Entity 无 `Date` 字段（R-81）

| 表 | 日期表达 | 时间戳表达 |
|---|---|---|
| `app_policy` | 无日期字段 | — |
| `usage_session` | `day_key TEXT` | `started_at` / `left_at` / `ended_at`（`Long`，epoch millis） |
| `gate_log` | `day_key TEXT` | `opened_at` / `closed_at`（`Long`） |
| `focus_session` | `day_key TEXT` | `started_at` / `ended_at`（`Long`） |
| `day_summary` | `day_key TEXT`（主键） | — |

```bash
$ grep -rn "Date\|LocalDate\|Instant\|Calendar" app/src/main/java/com/timegate/app/data/
# 命中 0 个字段声明，全部是注释里的「无 Date 字段」说明
```

- `Converters.kt` 只转换 `GateOutcome` 枚举，不涉及日期类型。
- 换日规则集中在 `domain/time/DayKey.kt`（本地 04:00），单测覆盖率 **100%**（见 QA.md §3）。

---

## 6. ST-06 · 无 WebView（R-110）

```bash
$ grep -rni "webview\|loadUrl\|WebSettings" app/src/main app/build.gradle.kts gradle/libs.versions.toml
app/src/main/java/com/timegate/app/ui/nav/MainShell.kt:43: * - 悬浮胶囊导航用 [TgTabBar]，四个页面全部 Compose，无 WebView；
```

- 唯一命中是**注释**；无 `android.webkit.*` import、无 `AndroidView` 包 WebView。
- 依赖树里没有 `androidx.webkit`。
- 四个 Tab 页面（今日 / 应用 / 统计 / 我的）+ 闸门三问 + 到时页 + 专注页全部 Compose（R-110）。

---

## 7. 日志脱敏（R-24 延伸）

全仓 `Log` 调用共 6 处：

| 位置 | 内容 | 是否含用户输入 |
|---|---|---|
| `service/timer/GateController.kt:151` | `"start TimerService failed", t` | 否（异常栈） |
| `service/timer/GateController.kt:165` | `"launch GateActivity blocked", t` | 否 |
| `service/timer/GateController.kt:184` | `"launch TimeoutActivity blocked, fallback to notification", t` | 否 |
| `ui/nav/TimeGateRoot.kt:106` | `"DetectionService start failed", throwable` | 否 |
| `usage/ForegroundMonitor.kt:41` | `"foreground hit: ${event.packageName} via $source"` | 否（仅包名，非内容） |
| `usage/UsageStatsSource.kt:48` | `"queryEvents failed, fallback to null (R-33)", t` | 否 |

- **未发现**任何 `Log.*(intentText)` / `Log.*(alternativeText)` / 打印 `GateState` 全量的写法。
- 建议（非阻断）：`ForegroundMonitor` 的包名日志在 release 下可降级为 `Log.d` 或直接编译剔除；当前不构成隐私风险（包名不等于屏幕内容）。

---

## 8. 密钥与依赖卫生

| 检查 | 命令 | 结果 |
|---|---|---|
| 密钥文件 | `find . -name "*.jks" -o -name "*.keystore" -o -name "*.p12" -o -name "*.pem"`（排除 build 目录） | **0 个** |
| 硬编码密钥 | `grep -rniE "api[_-]?key\|secret\|token\|password\s*=" app/src/main/java` | 命中均为设计 token 注释（`Color.kt` / `Slider.kt`），**0 个真实密钥** |
| 联网依赖 | 见 §1.2 | **0 个** |
| `allowBackup` | Manifest `android:allowBackup="false"`（S04 落地） | ✅ 数据不可被 adb 备份导出 |
| `debuggable` 泄漏 | `aapt2 dump badging app-release-unsigned.apk` → 无 `application-debuggable` | ✅ release 不可调试 |

---

## 9. 审计结论与遗留

- **ST-01 ~ ST-06 全部通过**；唯一例外是 `BootReceiver` 的 `exported=true`，已在 §2.3 论证并列入白名单。
- 本轮曾发现、现已闭环的无障碍缺陷：
  - **CR-6**：设置页「震动反馈」`TgSwitch` 与「玻璃通透度」`TgSlider` 缺 `contentDescription`（TalkBack 只读「开关 / 滑块」）。
    已由 S05（T-09：组件加 `contentDescription` 形参）+ S10（T-08：调用侧补文案）修复；
    S12 的 `AccessibilitySemanticsTest` 已把「无读屏文本的开关/滑块」上限从 2 **收紧到 0** 并实测通过（T-11）。
    复核方式：`./gradlew :app:connectedDebugAndroidTest` 中 `AccessibilitySemanticsTest#首页四Tab与设置页的可点击元素都可读` 必须绿。
- 需要 S13/S14 在发布前复核的三件事：
  1. Release APK 的 `aapt2 dump permissions` 再次确认无 `INTERNET`（签名前后各一次）。
  2. GitHub Secrets 中的签名密钥不出现在仓库任何历史提交里（`git log -S` 抽查）。
  3. README 的「无联网」表述与本节一致。
