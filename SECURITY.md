# 安全说明 · 闸 / TimeGate

## 报告安全问题

如果你发现了安全问题，请**不要**在公开 Issue 里贴可利用的细节。优先走私密通道：

1. **GitHub Security Advisory（推荐，私密）**：<https://github.com/zhehaocui36-afk/timegate/security/advisories/new>
2. 公开 Issue：可以描述现象与影响范围，但请省略可直接复现的攻击步骤。

这是一个个人维护的开源项目，**不承诺响应时限**；但报告会被认真看。

---

## 已经做了什么

| 项 | 现状 | 取证 |
|---|---|---|
| 联网能力 | 合并 Manifest **无 `INTERNET` 权限**；依赖无联网 SDK（`okhttp / retrofit / ktor / volley / firebase / play-services` 0 命中） | `docs/SECURITY-AUDIT.md` §1 |
| 导出组件 | 业务组件只有 `MainActivity`（launcher）与 `BootReceiver`（系统 `BOOT_COMPLETED` 广播，白名单例外）为 `exported=true` | §2 |
| 无障碍服务 | 只订阅窗口切换事件、只读包名；`getText(` / `getContentDescription(` 0 命中；`canRetrieveWindowContent="false"` | §3 |
| 回桌面路径 | 全仓 `performGlobalAction` 仅 1 处 | §4 |
| 数据库 | 实体无 `Date` 字段；`allowBackup="false"`，数据不可被 adb 备份导出 | §5 / §8 |
| WebView | 0 处引用 | §6 |
| 日志 | 6 处 `Log` 均不输出用户输入（意图 / 替代文本） | §7 |
| 密钥 | 仓库内无 `.jks` / `.keystore` / `.p12` / `.pem`，源码无硬编码密钥 | §8 |
| Release 包 | 无 `application-debuggable` | §8 |
| CI | 每次构建断言合并 Manifest 无 `INTERNET` | `.github/workflows/ci.yml` |

完整审计报告：[`docs/SECURITY-AUDIT.md`](docs/SECURITY-AUDIT.md)。隐私面向用户的说明：[`docs/PRIVACY.md`](docs/PRIVACY.md)。

---

## 签名与发布

- 签名密钥由发布流程保管在 **GitHub Secrets**，不入仓库；发布前后的权限复核流程见 `docs/handoff/S12.md` §四·五 F 区（T-17 / T-19）。
- 目前只通过 GitHub Releases 分发签名 APK。**请不要安装任何非 Releases 来源的"闸"安装包。**

---

## 支持的版本

| 版本 | 状态 |
|---|---|
| `0.1.0`（versionCode 1） | 开发完成，**尚未发布**（仓库暂无 Release / tag） |

发布历史见 [`CHANGELOG.md`](CHANGELOG.md)。
