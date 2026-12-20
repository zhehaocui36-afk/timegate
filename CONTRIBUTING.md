# 贡献指南 · 闸 / TimeGate

先说清楚现状：**这是一个个人维护的开源项目，V1（`0.1.0`）功能已完成、尚未发布。** Issue 和 PR 都欢迎，但合并节奏取决于维护者一个人的时间。

---

## 动手之前

1. **先开 Issue 讨论**产品行为改动。闸门的"三问"、无每日总预算、凌晨 4:00 跨天等都是已冻结的产品决策（[`docs/DECISIONS.md`](docs/DECISIONS.md)），不是随手可改的实现细节。
2. **看文件归属**：[`docs/OWNERSHIP.md`](docs/OWNERSHIP.md) 写明了每类文件归谁。不要改动冻结区：
   - `demo/**`（网页原型，冻结只读）；
   - `docs/PROJECT.md`、`docs/REQUIREMENTS*.md`、`docs/TRACEABILITY.md`、`docs/TEST-PLAN.md`（S01 / S02 冻结）;
   - 别人的所有权文件（例如 `docs/QA.md` 归测试包、`docs/UI-SPEC.md` 归界面包）。
3. **需求口径**在 [`docs/REQUIREMENTS.md`](docs/REQUIREMENTS.md)（`R-xx`），改行为请附上对应需求 ID。

---

## 环境

需要 **JDK 17** 与 Android SDK；Gradle 由 wrapper 自带，不需要预装 Android Studio。

```bash
git clone https://github.com/zhehaocui36-afk/timegate.git
cd timegate
export JAVA_HOME="D:/WorkBuddyData/jdk17"        # 任意 JDK 17
export GRADLE_USER_HOME="D:/WorkBuddyData/gradle-home"
export PATH="$JAVA_HOME/bin:$PATH"

./gradlew testDebugUnitTest assembleDebug lintDebug   # 132 tests / 0 failed · lint 0 error
./gradlew :app:connectedDebugAndroidTest              # 16 tests / 0 failed（需真机或模拟器）
./gradlew :app:jacocoCoreReport                       # 核心覆盖率报告
```

三条命令都不需要额外的 init script。更多细节：[`docs/BUILD.md`](docs/BUILD.md)、[`docs/QA.md`](docs/QA.md) §9。

---

## 提交前自检

PR 会被 CI 拦下三条硬门禁，请本地先跑：

| 门禁 | 要求 |
|---|---|
| Lint | `lintDebug` **0 error** |
| 覆盖率 | 核心逻辑（day_key / 计时 / 闸门状态机）行覆盖率 **≥ 80%**（当前 99.3%） |
| 零联网 | 合并 Manifest **不得出现 `INTERNET`** —— 这条不接受任何例外 |

另外请确认：

- [ ] 没有提交密钥或签名文件（`.jks` / `.keystore` / `.p12` / `.pem`）；
- [ ] 没有改动冻结区（`demo/**`、S01 / S02 冻结文档）；
- [ ] 改了产品代码就补测试；改了 UI 逻辑请说明是否影响 200% 字号与读屏文本；
- [ ] 涉及真机行为的改动，附上设备 / 系统版本与复现步骤。

---

## 不会接受的方向

- 加联网、账号、云同步、遥测或崩溃上报；
- 加家长监督、好友 PK、排行榜；
- 上架任何应用商店渠道；
- 引入"每日总预算"或把三问改成可关闭。

---

## 提交信息

中文或英文均可，写清**动机**而不只是改了什么，例如：

```
fix(gate): 意图不足两字时禁用继续按钮

R-43 要求意图写满两字才前进；此前自定义时长为 0 时仍可提交。
```

---

## 相关文档

- [`README.md`](README.md) · [`CHANGELOG.md`](CHANGELOG.md) · [`SECURITY.md`](SECURITY.md) · [`docs/PRIVACY.md`](docs/PRIVACY.md)
- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) · [`docs/QA.md`](docs/QA.md) · [`docs/DEVICE-COMPAT.md`](docs/DEVICE-COMPAT.md)
- 逐包交接：[`docs/handoff/`](docs/handoff/)
