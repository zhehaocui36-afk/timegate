# 检测 · 前台检测（S08）

> **版本** v1.0 · **状态** 第一步完成（本地 `testDebugUnitTest` + `assembleDebug` 全绿）· **更新** 2026-11-10
> 需求口径：`docs/REQUIREMENTS.md` R-24 / R-30 / R-31 / R-32 / R-33 / R-34。
> 架构依据：`docs/ARCHITECTURE.md` §5（检测 → 闸门 → 计时）、§6（服务生命周期）、ADR-0006（detection-strategy）。

本文说明前台检测的两路来源、优先级、去重窗口、失败降级与无障碍自我限权。真机实测数据（第二步）会回填到「实测」段。

---

## 1. 目标（一句话）

2 秒内识别用户打开了哪个**受管应用**，同一前台事件只触发一次闸门，且**不读屏幕内容**。

---

## 2. 两路检测源与优先级

| 源 | 类 | 机制 | 优先级 | 延迟 |
|---|---|---|---|---|
| **使用统计**（主源） | `usage/UsageStatsSource` | `UsageStatsManager.queryEvents` 每 2 秒轮询（R-30） | **主源，必需** | ≤ 2 秒 |
| **无障碍**（可选加速） | `usage/AccessibilitySource` + `service/detection/TimeGateAccessibilityService` | `TYPE_WINDOW_STATE_CHANGED` 事件驱动（R-31） | 可选增强 | 0–200ms（相对切换时刻） |

**优先级规则**：

- 无障碍只是「提前拿包名」的加速器，与主源**写同一份去重状态**（同一个 `ForegroundDetector`），谁先到谁触发，另一路被去重。
- **无障碍关闭时检测照常工作**（主源兜底）；开启时只把首次命中提前 0–200ms，**不成为必需项**（R-31）。
- 无障碍开启后仍只读包名、不读屏幕（R-24）。

---

## 3. 数据流

```text
UsageStatsSource ──2 秒轮询──┐
                              ├─► ForegroundDetector ──► ForegroundMonitor.events (StateFlow<ForegroundEvent?>)
AccessibilityService ──事件──┘        （去重 + 过滤）              ▲ 命中受管应用才非 null
                                                            │
                                                        S09 订阅 .filterNotNull() 触发闸门
```

- `ForegroundDetector`（纯 Kotlin）：去重、过滤、失败降级。
- `ForegroundMonitor`（进程级单例）：持有 `StateFlow<ForegroundEvent?>`，两源统一汇入，供 S09 订阅。
- `DetectionService`（前台服务）：2 秒轮询主源 + 常驻通知，`START_STICKY` 自起。

---

## 4. 去重窗口（R-32）

- 默认窗口：**60 秒**（`ForegroundDetector.DEFAULT_DEDUP_WINDOW_MILLIS`）。
- 规则：**同一受管应用连续前台事件，在窗口内只触发一次**；以下情况**立即重新触发**（无视窗口剩余）：
  1. 切到其他应用再切回（含未受管应用、桌面、自身）；
  2. 距上次触发已超过窗口（「重新计窗口」的安全网）。
- 为什么需要窗口：应用启动瞬间会产生一串连续的 resume/foreground 事件，窗口把它们压成一次；同时把「短暂拿不到包名」的抖动吸收掉，避免误重复触发。

---

## 5. 忽略自身与桌面（R-34）

- 自身：`context.packageName`（`com.timegate.app`）。
- 桌面：`Intent(ACTION_MAIN).addCategory(CATEGORY_HOME)` 解析出的包名集合。
- 二者不触发闸门，但都记作一次「切换」，使切回受管应用时能重新触发。
- ⚠️ Android 11+ 枚举 HOME 需要 `<queries>` 声明 `CATEGORY_HOME`（见 `docs/handoff/S08.md` 变更请求）；未落地前桌面仍因「未受管」而不触发，属可接受降级。

---

## 6. 失败降级（R-33）

- `UsageStatsSource` 未授予 `PACKAGE_USAGE_STATS` 或 `queryEvents` 抛异常 → 记日志、返回 `null`，**绝不抛出、不弹窗、不崩溃**。
- `ForegroundDetector` 收到 `null` / 空串 → 直接返回 `null`（不触发、不去重重置），失败后仍可继续正常检测。
- 息屏（拿不到前台包名）与「检测失败」走同一条 null 路径：不触发、不崩溃。

---

## 7. 息屏 / 亮屏语义

- 息屏：主源轮询可能返回 `null`（或仍返回最后前台应用，取决于系统），`ForegroundDetector` 对 `null` **不去重重置**。
- 亮屏：同一应用仍在窗口内 → **不重复触发**；窗口已超 → 重新触发（视为一次新的使用）。
- 单测覆盖：`ForegroundDetectorTest` 的「息屏再亮屏不重复触发」「息屏超过去重窗口后亮屏重新触发」。

---

## 8. 无障碍自我限权（R-24）

| 约束 | 落实位置 |
|---|---|
| 代码不出现 `getText(` / `getContentDescription(` | 全仓 grep 命中数 = **0** |
| 只订阅 `typeWindowStateChanged` | `TimeGateAccessibilityService.onAccessibilityEvent` + XML 配置 |
| 只读 `event.packageName` | `TimeGateAccessibilityService`（`event.packageName?.toString()`） |
| 不申请 interactive windows | XML 配置无 `canPerformGestures` / `canRequestFilterKeyEvents` |
| `canRetrieveWindowContent="false"` | `res/xml/accessibility_service_config.xml`（S04 落地，见变更请求） |

无障碍 XML 配置内容（变更请求交 S04 落地，见 `docs/handoff/S08.md`）：

```xml
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault"
    android:canRetrieveWindowContent="false"
    android:notificationTimeout="100" />
```

---

## 9. 类清单（S08 新增）

| 包 | 类 | 职责 |
|---|---|---|
| `usage` | `ForegroundEvent` | 命中事件（包名 / 时刻 / 源） |
| `usage` | `DetectionSource` | 检测源枚举（USAGE_STATS / ACCESSIBILITY） |
| `usage` | `ForegroundDetector` | 纯 Kotlin 去重 + 过滤 + 失败降级 |
| `usage` | `ForegroundSource` | 检测源抽象 |
| `usage` | `UsageStatsSource` | 主源（queryEvents，Android） |
| `usage` | `AccessibilitySource` | 无障碍加速透传（纯 Kotlin） |
| `usage` | `ForegroundMonitor` | 进程级共享 `StateFlow<ForegroundEvent?>` |
| `service/detection` | `DetectionService` | 前台服务 + 2 秒轮询 + 常驻通知 |
| `service/detection` | `TimeGateAccessibilityService` | 无障碍服务（只读包名） |
| `service/detection` | `DetectionNotifications` | 通知渠道 + 常驻通知 |

---

## 10. 实测（第二步真机走查，2026-11-10）

**设备**：OPPO Find X8（`PKB110`）· Android 17 · ColorOS（`PKB110_11.F.39`）· USB 调试。

**结论**：检测策略在目标真机成立，核心需求全过；发现并修复 1 个检测逻辑 bug、发现 1 个 ColorOS 后台冻结坑（交 S11）。

| 需求 | 结果 | 证据 |
|---|---|---|
| R-30 2 秒识别 | ✅ | 打开设置 app，下一轮询（2 秒内）拿到 `com.oplus.securitypermission` 并 `foreground hit` |
| R-32 去重 | ✅ | 连续 3 次轮询同一包名，仅第一次 `foreground hit` |
| R-34 忽略自身 | ✅ | `poll com.timegate.app` 无命中（桌面过滤由单测覆盖） |
| R-33 失败降级 | ✅ | 未授权使用情况访问时 `queryEvents` 返回空、服务不崩、每 2 秒正常轮询 |
| R-31 无障碍加速 | ✅ | 关闭时主源 `via USAGE_STATS` 命中；开启时无障碍先命中 `via ACCESSIBILITY`（较主源提前约 243ms），两路共享去重 |
| R-24 自我限权 | ✅ | 无障碍只读 `event.packageName`，全仓 grep `getText(`/`getContentDescription(` = 0 |

### 10.1 走查中发现并修复的 bug

`UsageStatsSource` 原实现用「最后一次 `ACTIVITY_RESUMED` 与 `ACTIVITY_PAUSED` 谁更新」判断当前前台。真机实测发现：**app 内部 activity 切换、前台服务通知、systemui 弹窗都会产生成对的 resume/pause，最后一条往往是 pause**，导致误判为 `null`（检测失败）。

修复：改为取「**最后一个 `ACTIVITY_RESUMED` 事件**」的包名作为当前前台（resume = 进入前台，最稳定）。修复后真机验证通过。

### 10.2 ColorOS 后台冻结（交 S11）

实测发现：**ColorOS 17 会在本应用退到后台后冻结进程（即使持有 specialUse 前台服务 + 常驻通知），轮询协程停止执行；应用回到前台后立即恢复。**

- 影响：用户切去受管应用（本应用退后台）时，检测可能被冻结暂停——这正是「检测→触发闸门」闭环的关键场景，**必须先解决**。
- 本问题属 SOP §9 风险表「ColorOS 杀掉前台服务」，S08 只发现并记录，不越权修复。

**S11 落地清单（照做即可，菜单措辞以真机为准，用设置顶部搜索框最稳）：**

1. **电池白名单**：设置 → 电池 → 应用耗电管理（或搜「耗电」）→「闸」→ 选「**允许完全后台行为**」（不是「智能省电」/「禁止后台」）。对应已声明的 `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`。
2. **关闭睡眠待机优化**：设置搜「睡眠待机」→ 关闭，或对「闸」单独豁免（ColorOS 会把后台 app 在待机时冻结）。
3. **应用速冻豁免**：设置搜「应用速冻」→ 把「闸」移出速冻名单（若存在该项）。
4. **自启动**：设置 → 应用 → 自启动管理（或搜「自启动」）→ 开「闸」（对应 `RECEIVE_BOOT_COMPLETED`，可选）。

**验证冻结已解决**：配好后，回桌面让「闸」退后台 30 秒，再用 `adb logcat -s DetectionService:V` 看是否仍有每 2 秒一次的 `poll` 日志（S08 走查时后台会停日志，解决后应持续）。

### 10.3 耗电基线测试方法（交 S11，照做即可）

**⚠️ 关键前提：USB 连电脑会供电，`dumpsys battery` 的电量百分比一直停在 100%，测不出耗电。** 必须用下面的方法之一，避开「电量百分比」这个失真指标。

**方法 A：WiFi adb + 拔线测（最准，推荐，唯一测真实电池耗电）**

```bash
adb tcpip 5555                            # 开启 WiFi adb
adb shell ip addr show wlan0              # 记下手机 IP，如 192.168.1.100
# → 拔掉 USB 线（纯电池供电）
adb connect 192.168.1.100:5555            # 改走 WiFi 连接
adb shell dumpsys battery | grep level    # 记录起点电量
# → 挂机 1 小时（检测服务运行，先按 10.2 解决冻结）
adb shell dumpsys battery | grep level    # 记录终点电量，差值 = 1 小时真实耗电
```

前提：手机与电脑同一 WiFi；ColorOS 需在开发者选项允许「无线调试」。

**方法 B：batterystats 的 drain 差值（不拔线，精度略低）**

```bash
adb shell dumpsys batterystats --reset     # 清空统计
# → 挂机 1 小时
adb shell dumpsys batterystats | grep -A2 "Estimated power use"
# 看 Computed drain / actual drain 的变化
```

注意：ColorOS 的 `Estimated power use (mAh)` 是**全局**耗电、无 UID 级明细；要测「检测服务单独」耗电，需「检测开 vs 检测关」两次各 1 小时对比差值。

**方法 C：CPU 时间近似（最省事，量级判断够用）**

```bash
adb shell dumpsys batterystats com.timegate.app | grep -iE "cpu|wake|foreground"
```

检测服务实测 **CPU 占用 0.0%、累计 CPU 仅 2.25 秒**（见下方基线），主要耗电就是「每 2 秒唤醒一次 CPU 查 `queryEvents`」，量级几乎可忽略。

**S08 已记录的短期基线**（供 S11 对比）：检测服务运行时 CPU 占用 **0.0%**、累计 CPU 时间约 2.25 秒、电量 100%、电池温度 30.8°C；`Estimated power use (mAh)`：Capacity 5520、Computed drain ≈ 98.0（自上次满电累计，非本 app 单独）。

**S11 待完成**：按方法 A 在「已解决冻结」后测 1 小时真实耗电基线，回填本节；发布前确保不劣化 20% 以上（SOP S12 验收）。

