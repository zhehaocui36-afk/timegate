# 第三方依赖与许可证

> 本文件归 **S13（文档与仓库治理）** 所有权，由 S14 于 2026-12-21 发布 `0.1.0` 时补齐。
> 依赖清单来源：`gradle/libs.versions.toml` + `app/build.gradle.kts`。
> 许可证取证方式：读取本机 Gradle 缓存中各依赖的 `.pom`，取 `<licenses><license><name>` 字段（2026-12-21 实测）。

---

## 一、随 APK 分发的运行时依赖（`implementation`）

全部为 **AndroidX / Jetpack**，许可证均为 **Apache License 2.0**。

| 依赖 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| `androidx.core:core-ktx` | 1.18.0 | Apache-2.0 | Kotlin 扩展基础库 |
| `androidx.lifecycle:lifecycle-runtime-ktx` | 2.11.0 | Apache-2.0 | 生命周期（前台服务 / Compose 收集） |
| `androidx.activity:activity-compose` | 1.13.0 | Apache-2.0 | Compose 宿主 Activity |
| `androidx.compose:compose-bom` | 2026.09.00 | Apache-2.0 | Compose 版本统一管理（BOM） |
| `androidx.compose.ui:ui` | 由 BOM 管 | Apache-2.0 | Compose UI 核心 |
| `androidx.compose.ui:ui-graphics` | 由 BOM 管 | Apache-2.0 | 图形 / 渐变 |
| `androidx.compose.ui:ui-tooling-preview` | 由 BOM 管 | Apache-2.0 | 预览注解（运行时保留） |
| `androidx.compose.material3:material3` | 由 BOM 管 | Apache-2.0 | Material 3 组件 |
| `androidx.compose.foundation:foundation` | 由 BOM 管 | Apache-2.0 | 布局 / 手势基础 |
| `androidx.compose.animation:animation` | 由 BOM 管 | Apache-2.0 | 动画 |
| `androidx.room:room-runtime` | 2.8.5 | Apache-2.0 | 本机 SQLite 持久层（5 张表） |
| `androidx.room:room-ktx` | 2.8.5 | Apache-2.0 | Room 的 Kotlin 协程扩展 |

**传递依赖**（由上述库引入，同为 AndroidX，许可证 Apache-2.0）：`annotation`、`collection`、`core`、`lifecycle-common / -runtime / -viewmodel / -savedstate / -process`、`activity`、`autofill`、`material-ripple`、`runtime-annotation / -retain`、`room-common`。

**无联网 SDK**：在 `gradle/libs.versions.toml` 与 `app/build.gradle.kts` 检索 `okhttp|retrofit|ktor|volley|firebase|play-services` → **0 命中**（与 `docs/SECURITY-AUDIT.md` §1.2 互证）。合并 Manifest 亦无 `INTERNET` 权限。

---

## 二、仅 Debug 变体使用（不进 release 包）

| 依赖 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| `androidx.compose.ui:ui-tooling` | 由 BOM 管 | Apache-2.0 | Compose 布局检查器 |
| `androidx.compose.ui:ui-test-manifest` | 由 BOM 管 | Apache-2.0 | Compose 测试宿主 Activity（`app/src/debug/AndroidManifest.xml`） |

> release 包已确认不含 `ui-test-manifest` 声明的测试宿主（`docs/handoff/S12.md` §五 坑 4）。

---

## 三、仅测试使用（不进任何 APK）

| 依赖 | 版本 | 许可证 | 用途 |
|---|---|---|---|
| `junit:junit` | 4.13.2 | **Eclipse Public License 1.0** | 132 个 JVM 单测 |
| `androidx.test.ext:junit` | 1.3.0 | Apache-2.0 | 仪器测试 runner 集成 |
| `androidx.test:core-ktx` | 1.7.0 | Apache-2.0 | 仪器测试核心 |
| `androidx.test:runner` | 1.7.0 | Apache-2.0 | `AndroidJUnitRunner` |
| `androidx.test.espresso:espresso-core` | 3.7.0 | Apache-2.0 | UI 断言 |
| `androidx.compose.ui:ui-test-junit4` | 由 BOM 管 | Apache-2.0 | Compose 语义树测试（16 个仪器测试） |

---

## 四、仅构建期使用（不进 APK）

| 工具 | 版本 | 许可证 | 说明 |
|---|---|---|---|
| Android Gradle Plugin | 9.5.0 | Apache-2.0 | 构建 |
| Kotlin（AGP 9 内置） | 2.4.21 | Apache-2.0 | 编译 |
| Compose Compiler Plugin | 2.4.21 | Apache-2.0 | `org.jetbrains.kotlin.plugin.compose` |
| KSP | 2.3.13 | Apache-2.0 | Room 注解处理 |
| `androidx.room:room-compiler` | 2.8.5 | Apache-2.0 | 生成 DAO 实现 |
| Gradle Wrapper | 9.6.0 | Apache-2.0 | 构建工具 |
| Android SDK build-tools / platform-tools | 36.0.0 | Android SDK 许可 | `aapt2` / `zipalign` / `apksigner` / `adb` |

---

## 五、本项目自身

| 项 | 值 |
|---|---|
| 许可证 | MIT，Copyright 2026 邹瀚逸（见根目录 `LICENSE`） |
| 签名 | 发布密钥自签，证书 DN `CN=TimeGate, OU=Release, O=TimeGate, C=CN`；指纹见 `docs/RELEASE.md` §三 |

---

## 六、核对记录

| 日期 | 核对人 | 结论 |
|---|---|---|
| 2026-12-21 | S14 | 逐依赖读取 POM 核对：AndroidX 全线 Apache-2.0；`junit:junit` 4.13.2 为 EPL-1.0（仅测试用，不随包分发）。无 GPL / AGPL / 闭源商业组件，无联网 SDK。 |

**下次发布前需复查**：升级 `libs.versions.toml` 中任一版本后，重新核对新增依赖的许可证，尤其是引入非 AndroidX 组件时。
