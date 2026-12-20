# 隐私说明 · 闸 / TimeGate

> **一句话**：你的数据只存在你自己的手机上。应用**没有联网权限**，没有账号，没有云同步，没有统计 SDK，也没有崩溃上报。

本文面向最终用户。所有结论的取证过程见 [`docs/SECURITY-AUDIT.md`](SECURITY-AUDIT.md)（安全审计，owner S12）。

---

## 1. 应用没有联网能力

| 事实 | 怎么验证的 |
|---|---|
| 合并后的 Manifest **无 `INTERNET` 权限** | debug / release 两个 APK 各跑一次 `aapt2 dump permissions`，`INTERNET` 命中 0 次 |
| 依赖里没有联网 SDK | `gradle/libs.versions.toml` + `app/build.gradle.kts` 检索 `okhttp / retrofit / ktor / volley / firebase / play-services` → 0 命中；依赖只有 AndroidX |
| 没有账号、没有云同步 | 代码里没有登录与网络上传调用 |
| 数据不可被 adb 备份导出 | Manifest `android:allowBackup="false"` |

没有 `INTERNET` 权限，意味着应用进程在能力层面就无法建立网络连接——这不是一句"我们承诺不上传"，而是包里根本没有这个权限。

> CI 每次构建都会重新断言这一条（`.github/workflows/ci.yml`）。

---

## 2. 应用在你的手机上存了什么

全部存在本机 SQLite（Room）里，共 5 张表：

| 表 | 存什么 | 为什么要存 |
|---|---|---|
| `app_policy` | 你选了哪些受管应用、别名、单应用上限 | 闸门据此判断要不要拦 |
| `usage_session` | 每次放行后实际用了多久 | 今日构成环、统计 |
| `gate_log` | 每次闸门的时长 / **你写的意图** / 替代选择 / 结果 | 统计漏斗（通过 / 放弃） |
| `focus_session` | 专注会话（计划时长、是否完成） | 专注页续接与统计 |
| `day_summary` | 按天聚合的汇总 | 跨天与历史展示 |

注意：**你在闸门里写的"意图"和"替代"文字会存在本机**（`gate_log`），因为统计漏斗要用。它们不会被写到日志里（见 §5），也不会离开这台手机。

---

## 3. 权限与用途

应用声明 9 条权限，用途如下（完整取证见 `docs/SECURITY-AUDIT.md` §1.1）：

| 权限 | 用途 | 必需？ |
|---|---|---|
| `PACKAGE_USAGE_STATS` | 读每个应用今天用了多久 | 必需 |
| `SYSTEM_ALERT_WINDOW` | 把闸门盖在受管应用之上 | 必需 |
| `POST_NOTIFICATIONS` | 常驻倒计时通知与剩 1 分钟预警 | 必需 |
| `FOREGROUND_SERVICE` | 检测 / 计时前台服务 | 必需（自动授予） |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Android 14+ 的前台服务类型 | 必需（自动授予） |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 电池白名单，避免息屏被杀 | 必需 |
| `RECEIVE_BOOT_COMPLETED` | 开机恢复监控（ColorOS 17 上不生效） | 可选 |
| `BIND_ACCESSIBILITY_SERVICE` | 「退出」回桌面 + 闸门即时覆盖 | 可选 |
| `VIBRATE` | 专注完成震动 | 体验 |

**没有**定位、通讯录、麦克风、相机、存储、剪贴板等权限。

---

## 4. 无障碍服务会看到什么

无障碍服务是可选增强。开启后它**自我限权**：

- 只订阅**窗口切换事件**（`typeWindowStateChanged`），用来判断"你刚打开了哪个应用"。
- 只读**包名**，不读屏幕文字：全仓 `getText(` / `getContentDescription(` 命中 **0** 次，`canRetrieveWindowContent="false"`。
- 不做点击、不做输入；唯一的全局动作是「退出」时的回桌面（全仓仅 1 处 `performGlobalAction`）。

---

## 5. 日志

全仓共 6 处 `Log` 调用，**都不输出你写的内容**：

- 异常栈（服务启动失败、查询失败等）；
- 一条前台命中日志，只含**包名**与来源（`foreground hit: <包名> via <来源>`），不含屏幕内容;
- 没有 `Log.*(intentText)` / `Log.*(alternative)` 这类写法。

---

## 6. 数据怎么删

- **设置 → 我的 → 清空全部数据**：立即删除本机全部记录。
- **卸载应用**：随应用数据一并删除。
- 应用不提供导出功能，也没有远端副本——删掉就是删掉了。

---

## 7. 不做什么

- 不上传、不分析、不共享你的数据；
- 不含第三方广告 / 统计 / 崩溃上报 SDK；
- 不做家长监督、好友 PK、排行榜这类需要把数据给别人看的功能。

---

## 8. 变更与取证

- 权限与组件审计：[`docs/SECURITY-AUDIT.md`](SECURITY-AUDIT.md)
- 5 项必需权限怎么开、ColorOS 的坑：[`docs/DEVICE-COMPAT.md`](DEVICE-COMPAT.md)
- 仓库安全报告方式：[`SECURITY.md`](../SECURITY.md)
- 本说明随版本更新，变更记录见 [`CHANGELOG.md`](../CHANGELOG.md)
