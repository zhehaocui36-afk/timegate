# 权限矩阵 · 闸 / TimeGate（S07）

> **版本** v1.0 · **状态** 完成 · **更新** 2026-11-10 · **owner** S07
> 依据 `docs/REQUIREMENTS.md` R-20 / R-21 / R-22 / R-23 / R-24、`docs/REQUIREMENTS-FREEZE-v1.0.md` §06、`docs/archive/HANDOFF.md` G.6。
> 本文件是 7 项能力的唯一文案来源；代码里同源（`permission/PermissionId.kt`），两处措辞保持一致。

---

## 0. 一句话

7 项能力 = **5 必需 + 2 可选**。每项都跳系统设置页、回来回读真实状态；必需项缺失不能进下一步，可选项缺失允许继续并说明后果。**没有任何「点一下算授权」的占位态。**

| # | 能力 | 必需 | Android 权限 | 状态可回读 |
|---|---|---|---|---|
| 1 | 使用情况访问 | ✅ 必需 | `PACKAGE_USAGE_STATS` | ✅ AppOps |
| 2 | 悬浮窗 | ✅ 必需 | `SYSTEM_ALERT_WINDOW` | ✅ `canDrawOverlays` |
| 3 | 通知 | ✅ 必需 | `POST_NOTIFICATIONS` | ✅ 通知开关 |
| 4 | 前台服务 | ✅ 必需 | `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_SPECIAL_USE` | —（正常权限，随装授予） |
| 5 | 电池白名单 | ✅ 必需 | `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | ✅ 电池豁免 |
| 6 | 自启动 | ⭕ 可选 | `RECEIVE_BOOT_COMPLETED` | —（正常权限；厂商开关无 API） |
| 7 | 无障碍 | ⭕ 可选 | `BIND_ACCESSIBILITY_SERVICE` | ✅ 服务开关 |

---

## 1. 必需 5 项（缺一不可，R-20）

### 1.1 使用情况访问

- **用途**：读取各应用的前台使用时长，用于统计并触发闸门。
- **怎么给**：设置 → 应用 → 特殊应用权限 → 使用情况访问 → 找到「闸」开启。
- **不给会怎样**：统计全是 0，闸门不会触发，到点也不拦截。
- **ColorOS 特殊开关**：菜单措辞随版本变（有的叫「权限管理」），用设置顶部搜索框搜「使用情况」最稳。

### 1.2 悬浮窗

- **用途**：让闸门能盖在受管应用上面；也是后台弹出闸门的前提（Android 10+ 后台启动 Activity 的豁免）。
- **怎么给**：设置 → 应用 → 特殊应用权限 → 显示在其他应用上层 → 允许「闸」。
- **不给会怎样**：闸门弹不出来，拦截失效。
- **ColorOS 特殊开关**：搜「悬浮窗」或「显示在其他应用上层」。

### 1.3 通知

- **用途**：计时期间的常驻通知，以及「剩 1 分钟」的预警。
- **怎么给**：设置 → 通知 → 应用通知管理 → 闸 → 允许通知（Android 13+ 首次会弹系统授权框）。
- **不给会怎样**：没有常驻通知，收不到预警，前台服务也更容易被系统回收。
- **ColorOS 特殊开关**：搜「通知」。

### 1.4 前台服务

- **用途**：让检测与计时服务在后台持续运行。
- **怎么给**：无需操作——这是「正常权限」，随安装自动授予；由 Manifest 声明 `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_SPECIAL_USE` 及 `foregroundServiceType="specialUse"`。
- **不给会怎样**：若 Manifest 漏声明，Android 14+ 启动服务即抛 `MissingForegroundServiceTypeException`；计时被系统杀。
- **ColorOS 特殊开关**：无独立开关；配合「电池白名单」与「自启动」才能保证不被杀。

> ⚠️ 此项**恒为「已开启」**（正常权限不可撤销）。它出现在引导页是为了让用户知道「为什么需要前台服务」，不是伪造授权。

### 1.5 电池白名单

- **用途**：免除省电限制，避免息屏几分钟服务就被杀。
- **怎么给**：设置 → 电池 → 应用耗电管理 → 闸 → 允许完全后台行为。
- **不给会怎样**：息屏几分钟后，计时与检测就失效。
- **ColorOS 特殊开关**：搜「耗电」→ 应用耗电管理 → 允许「完全后台行为」+「自启动」+「关联启动」；另需关闭「睡眠待机优化」或对「闸」单独豁免。

---

## 2. 可选 2 项（可选增强，R-21）

### 2.1 自启动

- **用途**：重启手机后自动拉起监控，不用手动打开一次。
- **怎么给**：厂商系统里的「自启动」开关：设置 → 应用 → 自启动管理 → 闸。
- **不给会怎样**：重启后需要手动打开一次「闸」，监控才恢复。
- **ColorOS 特殊开关**：搜「自启动」。这是厂商独立开关，**无标准 API 可回读**，因此引导页把它列为「可选增强」，状态按 AOSP 层（正常权限，已授予）显示，具体开关请到系统页确认。

### 2.2 无障碍

- **用途**：「时间到」后帮你一键回桌面。
- **怎么给**：设置 → 无障碍 → 已安装的服务 → 闸 → 开启。
- **不给会怎样**：「时间到」点「退出」只能撤掉遮挡，回不了桌面（R-22 降级）。
- **ColorOS 特殊开关**：搜「无障碍」。

> ⚠️ **自我限权（R-24）**：本服务的说明与实现都写死「**只读包名，不读屏幕文字**」——只订阅 `typeWindowStateChanged`、只读 `event.getPackageName()`，不申请 interactive windows，不调用 `getText()` / `getContentDescription()`。无障碍 XML 配置 `canRetrieveWindowContent="false"`。

---

## 3. `<queries>` 与应用列表（R-23）

- 选应用页靠 `PackageManager.queryIntentActivities(MAIN/LAUNCHER)` 枚举可管理应用。
- Android 11+ 必须在 Manifest 声明 `<queries>`（`MAIN` + `CATEGORY_LAUNCHER`），否则列表为空。
- **ColorOS 另有「应用列表」独立开关**（设置 → 权限管理 → 闸 → 其他权限 → 应用列表 → 允许），关掉后 `<queries>` 也返回空——表现为「应用列表是空的」，容易误判成代码 bug。

---

## 4. 权限降级（R-22）

- **无障碍关闭**时，「时间到」页点「退出」只撤遮挡，不调用 `performGlobalAction(GLOBAL_ACTION_HOME)`，不伪装回桌面成功。
- 回读与降级判断由 `permission/PermissionChecker` 提供状态，S09 在「到时三出口」据此分支。

---

## 5. 与代码 / 需求映射

| 需求 | 落点 |
|---|---|
| R-20 五必需 / R-21 两可选 | `permission/PermissionId.kt`（文案同源）|
| R-11 跳系统页 + 回读真实状态 | `permission/SettingsIntent.kt` + `permission/PermissionChecker.kt` + 引导页 onResume 回读 |
| R-12 必需阻断 / 可选放行 | `permission/PermissionReducer.kt`（纯函数，单测覆盖四态）|
| R-13 选应用默认勾选 top3 / 至少 1 个 | `ui/onboarding/SelectAppsScreen.kt` |
| R-23 `<queries>` | 变更请求交 S04（见 `docs/handoff/S07.md`）|
| R-24 无障碍自我限权 | 本节 §2.2；服务实现属 S08（`service/detection`）|

---

## 6. Manifest 声明清单（属 S04，待落地）

以下 7 项权限 + `<queries>` 由 S04 在 `AndroidManifest.xml` 声明（见 `docs/handoff/S07.md` 变更请求）：

```xml
<uses-permission android:name="android.permission.PACKAGE_USAGE_STATS"
    tools:ignore="ProtectedPermissions" />
<uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />
<uses-permission android:name="android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS" />
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
<uses-permission android:name="android.permission.BIND_ACCESSIBILITY_SERVICE" />

<queries>
    <intent>
        <action android:name="android.intent.action.MAIN" />
        <category android:name="android.intent.category.LAUNCHER" />
    </intent>
</queries>
```

> 均不涉及 `INTERNET`，符合零联网承诺（R-02）。
