# 闸门、计时与到时 · TimeGate（S09）

> **版本** v1.0 · **状态** 完成（本地 `testDebugUnitTest` + `assembleDebug` 全绿）· **更新** 2026-11-11
> 需求口径：`docs/REQUIREMENTS.md` R-40~R-46（闸门）、R-50~R-56（计时）、R-60~R-63（到时三出口）、R-111（回桌面）。
> 架构依据：`docs/ARCHITECTURE.md` §5（检测→闸门→计时数据流）、§6（服务与 Activity 生命周期）、ADR-0007（透明 Activity）。

---

## 1. 一句话

把「打开受管应用 → 三问闸门 → 计时 → 时间到三出口」做成真机可用的闭环；状态机是唯一权威，计时只存时间戳，到时由前台服务 + 悬浮窗权限启动、失败降级高优通知。

---

## 2. 状态图

```mermaid
stateDiagram-v2
    [*] --> IDLE
    IDLE --> DURATION : Open(受管应用前台命中)
    DURATION --> INTENT : ChooseDuration(5/15/1–120)
    DURATION --> IDLE : Exit → abandoned_duration
    INTENT --> ALTERNATIVE : EnterIntent(≥2 字)
    INTENT --> IDLE : Exit → abandoned_intent
    ALTERNATIVE --> IN_USE : ChooseAlternative(还是想打开) → PASSED
    ALTERNATIVE --> IDLE : 我先去做 / Exit → abandoned_alternative
    IN_USE --> TIMEOUT : Timeout(归零)
    IN_USE --> IDLE : EarlyFinish(提前结束)
    TIMEOUT --> IDLE : 退出(回桌面/撤遮挡)
    TIMEOUT --> DURATION : 再继续(重选时长)
    TIMEOUT --> IDLE : 转去专注(10 分钟) → START_FOCUS
```

- 顺序固定、不可跳过（R-45）：不存在 DURATION 直达 ALTERNATIVE 的路径。
- 每步「直接退出」都回 IDLE 并记 abandoned（R-44）；abandoned **只写 `gate_log`、不写 `usage_session`**（R-43/R-44）。
- `Open` 仅在 IDLE 生效 —— 状态机就是会话级去重的权威（S08 handoff：去重交给 S09 状态机）。

---

## 3. 组件与数据流

```text
DetectionService(S08) ──► ForegroundMonitor.events ──► GateController(S09)
                                                            │ Open → IDLE→DURATION
                                                            ▼
                                              GateActivity(透明)：三问 + 倒计时
                                                            │ 还是想打开 → RECORD_PASSED
                                                            ▼
                                              TimerService(前台)：计时 + 常驻通知 + 1 分钟预警
                                                            │ 归零
                                                            ▼
                                              TimeoutActivity(全屏)：退出 / 再继续 / 转去专注
```

| 层 | 类 | 职责 |
|---|---|---|
| `domain/gate` | `GateState` / `GateEvent` / `GateReducer` / `ActualMinutes` | 纯 Kotlin 状态机；零 `import android` |
| `service/timer` | `GateFlow` | 状态机 + 落库核心（可 JVM 单测） |
| | `GateController` | 订阅前台事件、串行化派发、拉起 Activity、起停计时 |
| | `TimerService` | 前台计时、常驻通知、1 分钟预警、到时、强停自起 |
| | `TimerNotifications` | 常驻倒计时通知 + 到时高优降级通知 |
| | `AccessibilityBridge` | 「退出回桌面」的 `performGlobalAction` 桥 |
| `ui/gate` | `GateActivity` + `GateScreens` | 透明三问 + 全屏倒计时 |
| `ui/timeout` | `TimeoutActivity` + `TimeoutScreen` | 时间到三出口 |

---

## 4. 服务与 Activity 生命周期

### 4.1 两个前台服务

| 服务 | 包 | 职责 | 生命周期 |
|---|---|---|---|
| `DetectionService` | `service/detection`（S08） | 持续检测前台包名 | `START_STICKY` + specialUse；产出 `ForegroundMonitor.events` |
| `TimerService` | `service/timer`（S09） | 计时 + 到时 | `START_STICKY` + specialUse + 常驻通知；只存时间戳 |

`TimerService` 只在「放行进入计时」时由 `GateController` 拉起，不是常驻（检测服务才常驻）。

### 4.2 三个 Activity

| Activity | 主题 | 职责 | 触发者 |
|---|---|---|---|
| `MainActivity` | 正常 | 四 Tab 宿主 | 用户 |
| `GateActivity` | **透明** | 三问 + 倒计时 | `GateController`（前台事件命中） |
| `TimeoutActivity` | 全屏 | 时间到三出口 | `GateController`（TimerService 到时通知） |

### 4.3 强停自起（R-55）

`TimerService` 以 `START_STICKY` 启动，被系统强停后由系统重启；重启时（intent 为 null）若进程内仍有进行中的 `usage_session`（`GateController.flow.activeSession`），恢复常驻通知与计时。进程被杀后的恢复依赖 S11 的启动链路（自启动 + 开机广播）。

### 4.4 息屏补算（R-54）

计时只存 `startedAt` 时间戳，剩余时长每次 `RemainingTime.remainingSeconds(plannedSeconds, startedAt, now)` 现算。息屏 / 切后台期间倒计时照常流逝，回前台按时间戳补算，误差 ≤ 1 秒。

---

## 5. 后台启动限制与降级

| 场景 | 依赖 | 失败降级 |
|---|---|---|
| 后台弹出 `GateActivity`（打开受管应用时） | `SYSTEM_ALERT_WINDOW`（悬浮窗权限，P0）豁免 Android 10+ 后台启动限制 | `startActivity` 抛异常 → 记日志、不弹、不阻塞用户（R-33）；下次前台再弹 |
| 到时拉起 `TimeoutActivity` | 前台服务 + 悬浮窗权限；**不用 `USE_FULL_SCREEN_INTENT`**（Android 14 限制） | 启动失败 → 高优通知（`TimerNotifications.buildTimeout`，R-60） |
| 「退出」回桌面 | `BIND_ACCESSIBILITY_SERVICE`（可选）→ `AccessibilityBridge.goHome()` | 无障碍关闭或 goHome 失败 → 只撤遮挡、不假装成功（R-22/R-61） |

- `GateController` 属 `service` 层，**不得 `import ui`**：拉起 `GateActivity` / `TimeoutActivity` 一律用 `setClassName` 字符串显式启动（类名常量在 `GateController`）。
- 1 分钟预警的震动需 `VIBRATE`（普通权限），已写入变更请求；缺权限时静默降级、不影响计时。

---

## 6. 落库口径

| 动作 | `gate_log` | `usage_session` | `day_summary` |
|---|---|---|---|
| 直接退出 / 我先去做（abandoned） | ✅ abandoned（`durationMinutes`/`intent`/`alternative` 按到达步填） | ❌ 不写 | ❌ 不写 |
| 还是想打开（PASSED） | ✅ PASSED | ✅ 开始（只写 `startedAt`） | — |
| 到时（归零） | （已在 PASSED 写入） | ✅ `endedAt` + `actualMinutes = plannedMinutes` | ✅ `totalMinutes += planned` |
| 提前结束 | （同上） | ✅ `endedAt` + `actualMinutes = ActualMinutes.of(elapsed)` | ✅ 累加实际分钟 |

`ActualMinutes.of(elapsedMillis)`：向上取整、最少 1 分钟（30 秒 → 1，3 分 10 秒 → 4，R-53）。

---

## 7. 已知坑（继承自 S08，`docs/DETECTION.md` §10）

- **ColorOS 17 后台冻结**：本应用退后台后进程被冻结，检测轮询暂停。「打开受管应用盖闸门」闭环必须先解决电池白名单 + 关闭应用速冻/睡眠待机（S11 落地清单见 `DETECTION.md` §10.2）。
- 使用情况访问/设置的真实包名是 `com.oplus.securitypermission`（非 `com.android.settings`）。
