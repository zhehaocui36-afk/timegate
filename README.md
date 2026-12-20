# 闸 · TimeGate

> 打开之前，先想一下。

一个帮你在打开手机应用之前**停一秒**的 Android 应用。交互机制来自何同学 2021 年的「时间锁」，界面与实现为独立重写。

原来的「时间锁」在 2021 年做过一次 40 人实验：五种戒手机方法里，只有"打开前先问一句"这一种让使用时间下降了 **41%**（其余四种在 7%–16% 之间）。它后来停止维护了——没有暗色模式、教程是几个指向已下线服务器的外链、文案里还留着「第一个模块」这种占位符。

这个项目想把那 41% 重新做对。

---

## 当前状态

**Android 原生版（Kotlin + Jetpack Compose），V1 功能已完成。** 工程在 [`app/`](app/)，单模块，`minSdk 26` / `targetSdk 37`，当前版本 `0.1.0`（versionCode 1）。

| 项 | 事实 |
|---|---|
| 单元测试 | **132 个 JVM 单测 + 16 个仪器测试，0 失败** |
| 核心逻辑行覆盖率 | **99.3%**（day_key / 计时 / 闸门状态机，151/152 行；唯一未覆盖行是不可达的防御分支） |
| Lint | 0 error / 21 warning |
| CI | 覆盖率 ≥ 80% 门禁、模拟器仪器测试、合并 Manifest 无 `INTERNET` 断言 |
| 权限 | 合并 Manifest 9 条，**无 `INTERNET` 权限**（debug / release 双包 `aapt2 dump permissions` 确认） |

以上数字与 [`docs/QA.md`](docs/QA.md) §0 的 G2 对照表逐项一致，**干净克隆可复现**（命令见 [`docs/QA.md`](docs/QA.md) §9）。

> 尚未完成的一项：**TalkBack 实机朗读的人工复核**（语义审计已通过，见下文「无障碍」）。

---

## 安装

1. 到 **GitHub Releases** 下载签名 APK：<https://github.com/zhehaocui36-afk/timegate/releases>
2. 装完第一次打开会走引导：**教程 3 屏 → 权限页 → 选应用页**（没有「跳过」，走完才进首页）。
3. 按 [`docs/DEVICE-COMPAT.md`](docs/DEVICE-COMPAT.md) 配完 **5 项必需权限**和 ColorOS 的 3 个坑，否则拦截会失效。

目前只提供 GitHub Releases 的签名 APK 这一种安装方式。

---

## 权限（装完必看）

| # | 能力 | 怎么给（ColorOS 17） | 不给会怎样 |
|---|---|---|---|
| 1 | 使用情况访问 | 设置 → 应用 → 特殊应用权限 → 使用情况访问 → 开启「闸」 | 统计全 0，闸门不触发，到点不拦 |
| 2 | 悬浮窗 | 设置 → 应用 → 特殊应用权限 → 显示在其他应用上层 → 允许 | 闸门弹不出来，拦截失效 |
| 3 | 通知 | 设置 → 通知 → 应用通知管理 → 闸 → 允许 | 无常驻通知、无预警，服务更易被杀 |
| 4 | 前台服务 | 随装自动授予（正常权限），无需操作 | — |
| 5 | 电池白名单 | 设置 → 电池 → 应用耗电管理 → 闸 → **允许完全后台行为** | 息屏几分钟服务就被杀 |

**可选**：无障碍服务（`BIND_ACCESSIBILITY_SERVICE`）。开启后「退出」能把你送回桌面、闸门即时盖上；关闭时闸门靠 2 秒轮询，可能输给刚恢复的热应用。

完整清单、图文步骤与 ColorOS 三个坑：[`docs/DEVICE-COMPAT.md`](docs/DEVICE-COMPAT.md) §1 / §2。权限逐条取证：[`docs/SECURITY-AUDIT.md`](docs/SECURITY-AUDIT.md) §1。

### ⚠️ ColorOS 17：重启后要手动开一次闸

**在 ColorOS 17 上，重启手机后需手动打开一次「闸」才能恢复监控与常驻通知（受系统开机压力控制限制，非 bug）。**

开机广播接收器（`RECEIVE_BOOT_COMPLETED`）已实现，在标准 Android 上有效；但 ColorOS 17 的开机压力控制会丢弃新装第三方应用的 `BOOT_COMPLETED`。根因与取证见 [`docs/DEVICE-COMPAT.md`](docs/DEVICE-COMPAT.md) §2「附 · 开机压力控制」。

---

## 交互

```
点开受管应用
   ↓
时长弹窗    5 分钟 / 15 分钟 / 自定义（1–120），底部常驻「直接退出」
   ↓
第 2 问     你打开它想做什么？（写满两个字才能继续）
   ↓
第 3 问     放下它，你能先去做什么？
   ↓
使用中      倒计时，剩 1 分钟提醒
   ↓
时间到      主按钮「退出」｜「再继续使用一会儿」｜「转去专注 10 分钟」
```

**几个刻意的设计**

- **时长在最前面**。先定边界，再谈理由。反过来等于给他一个说服自己的机会。
- **「再继续」不是加 5 分钟**，而是回到时长弹窗重选。每次续，都要重新面对那三个数字。
- **没有"每日总预算"**。试过，没用——真正起作用的是"这一次用多久"，不是"今天还剩多少"。首页的环因此改成了**构成环**：每段颜色深浅代表一个应用占今天总时长的比例，只回答"时间花在哪了"。
- **不说教**。文案里没有"自律""坚持""加油"。
- **跨天以凌晨 4:00 为界**。0 点重置等于每天白送一份额度，而 23:50 恰恰是最典型的失控点。

---

## 它不管什么

- 不做家长监督、好友 PK、云同步、账号体系；数据只存在本机。
- **合并 Manifest 无 `INTERNET` 权限**，依赖里也没有联网 SDK——取证见 [`docs/SECURITY-AUDIT.md`](docs/SECURITY-AUDIT.md) §1。
- 不判断"好应用 / 坏应用"，只按你的选择执行。
- 无障碍服务自我限权：只订阅窗口切换事件、只读包名，**不读取任何屏幕文字**（[`docs/SECURITY-AUDIT.md`](docs/SECURITY-AUDIT.md) §3）。

---

## 无障碍

- **语义审计通过**：引导三屏 / 权限页 / 首页四 Tab / 设置页 / 闸门三问，可点击节点都有读屏文本（设置页的「无标签控件」上限已收紧到 0）。
- **200% 字号**：16 个仪器测试在 `font_scale=2.0` 下全部通过，内容可滚动可达。
- ⚠️ **TalkBack 实机朗读尚未完成人工复核**（设备首次启用 TalkBack 会弹 7 页向导，自动化走不动；本轮只做到语义树完备性）。因此本项目**不宣称**"已通过 TalkBack 完整验证"。口径见 [`docs/QA.md`](docs/QA.md) §6。

---

## 已知限制

| 限制 | 说明 |
|---|---|
| ColorOS 17 重启后需手动开闸 | 见上文，受系统开机压力控制限制 |
| TalkBack 实机朗读未复核 | 见上文「无障碍」 |
| 无障碍关闭时盖门有竞态 | 2 秒轮询可能输给已恢复的热应用（`docs/QA.md` §8 C-3） |
| 横屏遮挡未复测 | 只在 200% 字号下复测通过，横屏仍需目视（`docs/QA.md` §8 C-13） |
| 强停会停用无障碍服务 | Android 标准行为，需重新开启 |

---

## 截图

真机截图（OPPO Find X8 / ColorOS 17），共 24 张，全部在 [`docs/assets/screenshots/`](docs/assets/screenshots/)。

| 界面 | 截图 |
|---|---|
| 今日（浅色 / 深色） | [01-today.png](docs/assets/screenshots/01-today.png) · [01-today-dark.png](docs/assets/screenshots/01-today-dark.png) |
| 统计 | [03-stats.png](docs/assets/screenshots/03-stats.png) |
| 闸门盖住受管应用 | [gate-cover-wechat.png](docs/assets/screenshots/gate-cover-wechat.png) |
| 闸门第 3 问 | [gate-step3-alternative.png](docs/assets/screenshots/gate-step3-alternative.png) |
| 计时中 | [gate-countdown.png](docs/assets/screenshots/gate-countdown.png) |
| 时间到 | [timeout-page.png](docs/assets/screenshots/timeout-page.png) |
| 转去专注 10 分钟 | [focus-10min-from-timeout.png](docs/assets/screenshots/focus-10min-from-timeout.png) |
| 引导 · 教程 | [onboarding-03-tutorial.png](docs/assets/screenshots/onboarding-03-tutorial.png) |
| 引导 · 权限页（5/5 已开 / 可选项） | [onboarding-permissions-5of5.png](docs/assets/screenshots/onboarding-permissions-5of5.png) · [onboarding-permissions-optional.png](docs/assets/screenshots/onboarding-permissions-optional.png) |
| 引导 · 选应用 | [onboarding-select-apps.png](docs/assets/screenshots/onboarding-select-apps.png) |
| 设置（Debug 含演示 / Release 无演示） | [05-settings-debug.png](docs/assets/screenshots/05-settings-debug.png) · [05-settings-release-no-demo.png](docs/assets/screenshots/05-settings-release-no-demo.png) |
| 深色导航壳 | [00-nav-dark.png](docs/assets/screenshots/00-nav-dark.png) |
| 边界案例（200% 字号 / 横屏） | [05-font-200pct.png](docs/assets/screenshots/05-font-200pct.png) · [05-landscape.png](docs/assets/screenshots/05-landscape.png) |
| ColorOS · 应用详情 | [coloros-app-info.png](docs/assets/screenshots/coloros-app-info.png) |
| ColorOS · 电池「完全允许后台行为」 | [coloros-battery-allow-bg.png](docs/assets/screenshots/coloros-battery-allow-bg.png) · [coloros-battery-allow-bg-done.png](docs/assets/screenshots/coloros-battery-allow-bg-done.png) |
| ColorOS · 睡眠待机优化（开 / 关） | [coloros-sleep-standby-on.png](docs/assets/screenshots/coloros-sleep-standby-on.png) · [coloros-sleep-standby-off.png](docs/assets/screenshots/coloros-sleep-standby-off.png) |
| ColorOS · 自启动 / 关联启动 | [coloros-autostart-enabled.png](docs/assets/screenshots/coloros-autostart-enabled.png) · [coloros-assoc-start-enabled.png](docs/assets/screenshots/coloros-assoc-start-enabled.png) |

---

## 本地构建与复跑测试

需要 JDK 17 与 Android SDK；Gradle 由 wrapper 自带，不需要预装 Android Studio。

```bash
cd timegate
export JAVA_HOME="D:/WorkBuddyData/jdk17"        # 任意 JDK 17 即可
export GRADLE_USER_HOME="D:/WorkBuddyData/gradle-home"
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew testDebugUnitTest assembleDebug lintDebug   # 期望：132 tests / 0 failed · lint 0 error
./gradlew :app:connectedDebugAndroidTest              # 期望：16 tests / 0 failed（需连真机或模拟器）
./gradlew :app:jacocoCoreReport                       # 核心覆盖率报告
```

三条命令都不需要额外的 init script。覆盖率报告路径与设备矩阵见 [`docs/QA.md`](docs/QA.md) §9。

---

## 目录

```
.
├─ app/                      Android 工程（Kotlin + Compose）
│  ├─ src/main/              产品代码
│  ├─ src/test/              132 个 JVM 单测
│  ├─ src/androidTest/       16 个仪器测试
│  └─ src/debug/             仪器测试宿主（仅 debug 变体，release 包不含）
├─ docs/                     设计与工程文档（见下方索引）
│  ├─ assets/screenshots/    真机截图 24 张
│  └─ handoff/               S01–S13 逐包交接
├─ demo/                     网页原型（冻结只读；是原型，不是最终 App）
├─ .github/workflows/        CI：构建 / lint / 单测 / 覆盖率门禁 / 模拟器仪器测试
├─ .github/                  Issue 模板与 PR 模板
├─ gradle/                   wrapper 与版本目录
├─ build.gradle.kts · settings.gradle.kts · gradle.properties
├─ CHANGELOG.md · CONTRIBUTING.md · SECURITY.md
├─ LICENSE                   MIT
└─ README.md
```

### 关于 `demo/`（网页原型）

[`demo/`](demo/) 是设计阶段的单文件网页原型，**是原型，不是最终 App**：它不能真的拦截你手机上的其他应用，数据存在浏览器本地。它是 Android 版的视觉参照物，仓库已冻结该目录、不再加功能。用法与边界见 [`demo/README.md`](demo/README.md)。

---

## 文档索引

| 文档 | 内容 |
|---|---|
| [`docs/QA.md`](docs/QA.md) | 测试范围、覆盖率、设备矩阵、性能基线、已知限制、复跑命令 |
| [`docs/SECURITY-AUDIT.md`](docs/SECURITY-AUDIT.md) | 权限清单、exported 组件、无障碍自我限权、零联网取证 |
| [`docs/DEVICE-COMPAT.md`](docs/DEVICE-COMPAT.md) | 5 项必需权限 + ColorOS 三个坑（面向最终用户） |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | 分层结构与依赖方向 |
| [`docs/REQUIREMENTS.md`](docs/REQUIREMENTS.md) | 需求 ID（R-xx）与验收标准 |
| [`docs/DECISIONS.md`](docs/DECISIONS.md) | 已拍板的产品与技术决策 |
| [`docs/PRIVACY.md`](docs/PRIVACY.md) | 面向用户的隐私说明：存了什么、权限用途、怎么删 |
| [`SECURITY.md`](SECURITY.md) | 安全问题怎么报、已经做了哪些加固 |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | 贡献指南、文件归属与提交前自检 |
| [`CHANGELOG.md`](CHANGELOG.md) | 版本变更记录（`0.1.0` 尚未发布） |

其他：[`docs/BUILD.md`](docs/BUILD.md)（构建）、[`docs/PERMISSIONS.md`](docs/PERMISSIONS.md)（权限设计）、[`docs/UI-SPEC.md`](docs/UI-SPEC.md)（界面规格）、[`docs/GATE.md`](docs/GATE.md)（闸门状态机）、[`docs/DETECTION.md`](docs/DETECTION.md)（前台检测）、[`docs/OWNERSHIP.md`](docs/OWNERSHIP.md)（文件归属）、[`docs/handoff/S12.md`](docs/handoff/S12.md) 与 [`docs/handoff/S13.md`](docs/handoff/S13.md)（交接）。

---

## 路线图

- [x] Android 原生版 V1：引导、四 Tab、构成环、三问闸门、计时、到时三出口、统计、专注
- [x] 测试与质量门禁：132 单测 + 16 仪器测试 + CI 覆盖率门禁
- [x] 文档：QA / 安全审计 / 设备适配 / 截图归档
- [ ] 签名 APK 发布到 GitHub Releases
- [ ] TalkBack 实机朗读人工复核（录屏留证）
- [ ] 每日复盘卡（21:30）
- [ ] CSV / JSON 导出

---

## 致谢

交互机制来自何同学的[「时间锁」](https://www.bilibili.com/video/BV1ev411x7en/)（2021）。原项目已停止维护，此项目为独立重写，不复用其代码与资源。

## License

[MIT](LICENSE)
