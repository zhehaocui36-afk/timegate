## 改了什么

<!-- 一两句话说清动机与改动范围。 -->

## 关联

- 需求 ID：`R-__`（见 [`docs/REQUIREMENTS.md`](../docs/REQUIREMENTS.md)）
- Issue：#

## 类型

- [ ] 修复缺陷
- [ ] 新增功能
- [ ] 文档 / 截图 / 仓库治理
- [ ] 测试 / CI
- [ ] 重构（不改行为）

## 检查清单

**CI 三道硬门禁（不接受例外）**

- [ ] `lintDebug` 0 error
- [ ] 核心逻辑行覆盖率 ≥ 80%（day_key / 计时 / 闸门状态机）
- [ ] 合并 Manifest 无 `INTERNET` 权限

**仓库卫生**

- [ ] 未提交密钥或签名文件（`.jks` / `.keystore` / `.p12` / `.pem`）
- [ ] 未改动冻结区（`demo/**`、`docs/PROJECT.md`、`docs/REQUIREMENTS*.md`、`docs/TRACEABILITY.md`、`docs/TEST-PLAN.md`）
- [ ] 改动文件符合 [`docs/OWNERSHIP.md`](../docs/OWNERSHIP.md) 的归属约定

**质量**

- [ ] 改了产品代码 → 补了测试（单测 / 仪器测试）
- [ ] 改了 UI → 说明对 200% 字号与读屏文本的影响
- [ ] 涉及真机行为 → 附设备 / 系统版本与复现步骤
- [ ] 涉及界面 → 附截图

## 风险与回滚

<!-- 这次改动最坏会怎样？怎么退回去？ -->
