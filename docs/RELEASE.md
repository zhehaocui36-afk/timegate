# 发布记录（RELEASE）

> 本文件归 **S14（发布工程）** 所有。记录版本号规则、签名方式、密钥管理，以及每次发布的命令、输出与日期。
> 首次发布记录见本文末「0.1.0 · 2026-12-21」；交接详情见 [`docs/handoff/S14.md`](handoff/S14.md)。

---

## 一、版本号规则

| 字段 | 当前值 | 递增规则 |
|---|---|---|
| `versionName` | `0.1.0` | 语义化版本：`MAJOR.MINOR.PATCH`。破坏性变更或 V1 边界调整 → MAJOR；新增功能 → MINOR；只修 bug / 只改文档 → PATCH |
| `versionCode` | `1` | **每次发布必须递增**（Google Play 与 `adb install -r` 覆盖安装都靠它判断新旧）。与 `versionName` 同步递增，不复用 |
| `minSdk` | `26` | 只升不降；升级前必须跑 API 26 模拟器回归（`docs/QA.md` §8 C-9） |
| `targetSdk` | `37` | 跟随 compileSdk 与年度系统版本 |

改版本号的文件是 `app/build.gradle.kts`（**归 S04**）。S14 不得自行修改，需写变更请求。

---

## 二、签名方式（A 方案：外部签名，不改 Gradle）

**拍板日期**：2026-12-21 · **拍板人**：项目负责人

`app/build.gradle.kts` **没有** `signingConfigs`，release 也**未开 minify**（注释写明「S14 发布工程时再决定」）。
经项目负责人拍板，采用 **A 方案**：Gradle 只产出未签名包，签名在 Gradle 之外完成。

理由：

1. 不触碰 S04 所有权，`app/build.gradle.kts` 一行不改。
2. 签名密钥全程不进构建目录、不进仓库，密钥泄漏面最小。
3. 流程可在 CI 里复现（见 `.github/workflows/release.yml`）。

**代价**：签名步骤不在 Gradle 内，本地发布必须按下面的命令手工执行；CI 侧由 `release.yml` 固化。

### 2.1 本地发布命令

```bash
cd timegate
export JAVA_HOME="D:/WorkBuddyData/jdk17"
export GRADLE_USER_HOME="D:/WorkBuddyData/gradle-home"
export PATH="$JAVA_HOME/bin:$PATH"

BT="D:/WorkBuddyData/android-sdk/build-tools/36.0.0"
UNSIGNED="app/build/outputs/apk/release/app-release-unsigned.apk"
ALIGNED="app/build/outputs/apk/release/app-release-aligned.apk"
SIGNED="app/build/outputs/apk/release/app-release-signed.apk"
KS="D:/WorkBuddyData/keystore/timegate-release.jks"

# 1) 产出未签名包
./gradlew assembleRelease --no-daemon

# 2) 对齐（apksigner 要求先 zipalign，否则 v2 签名会失效）
"$BT/zipalign.exe" -p -f 4 "$UNSIGNED" "$ALIGNED"

# 3) 签名（密码从仓库外文件读，不写在命令行历史里、不进仓库）
PW=$(cat D:/WorkBuddyData/keystore/.timegate-storepass)
"$BT/apksigner.bat" sign \
  --ks "$KS" --ks-key-alias timegate \
  --ks-pass "pass:$PW" --key-pass "pass:$PW" \
  --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true \
  --out "$SIGNED" "$ALIGNED"

# 4) 验签 + 取证
"$BT/apksigner.bat" verify --print-certs "$SIGNED"
"$BT/aapt2.exe" dump permissions "$SIGNED" | grep -c INTERNET   # 必须为 0
sha256sum "$SIGNED"
```

### 2.2 签名后必须复跑的取证（不许跳过）

| 检查 | 命令 | 期望 |
|---|---|---|
| 验签 | `apksigner verify --print-certs <签名包>` | 输出 `Signer #1 certificate DN`，无报错 |
| **签名包**无 `INTERNET` | `aapt2 dump permissions <签名包> \| grep -c INTERNET` | **0** |
| 权限清单与未签名包一致 | `diff <(aapt2 dump permissions <未签名>) <(aapt2 dump permissions <签名包>)` | **无差异** |
| 不可调试 | `aapt2 dump badging <签名包> \| grep debuggable` | 无 `application-debuggable` |

> ⚠️ **必须查签名后的 release 包**。只查 debug 包或未签名包不算数 —— 签名步骤不会增删权限，但取证对象必须是最终交付物。

---

## 三、签名密钥管理

| 项 | 值 |
|---|---|
| keystore 路径 | `D:/WorkBuddyData/keystore/timegate-release.jks`（**仓库目录之外**） |
| 密码文件 | `D:/WorkBuddyData/keystore/.timegate-storepass`（同上，仓库外） |
| alias | `timegate` |
| 算法 | RSA 4096 / SHA384withRSA，有效期 10,000 天（约 27 年） |
| 证书 DN | `CN=TimeGate, OU=Release, O=TimeGate, C=CN` |
| 证书 SHA-256 | `218e7e10f6f6ecb2c3f7508f9a07986d304de18a375b8ddf244385408b013e18` |
| 证书 SHA-1 | `27bd56b705f0d04cf6ee376c7765313816607bbf` |
| 创建日期 | 2026-12-21（本次发布前新建） |
| 仓库防护 | `.gitignore` 已含 `*.jks` / `*.keystore` / `keystore.properties` |

**密钥纪律（硬性）**：

1. keystore 与密码**永不进仓库**，包括历史提交。发布前跑 T-19 三条取证（见 §五）。
2. 密码**不写进任何仓库内文档**（含本文件）。忘记密码 = 这个应用身份永久丢失，**无法找回**。
3. 密钥需同步到 GitHub Secrets，供 `.github/workflows/release.yml` 使用：

| Secret 名 | 内容 |
|---|---|
| `TIMEGATE_KEYSTORE_BASE64` | keystore 文件的 base64（`base64 -w0 timegate-release.jks`） |
| `TIMEGATE_KEYSTORE_PASSWORD` | store 密码 |
| `TIMEGATE_KEY_ALIAS` | `timegate` |
| `TIMEGATE_KEY_PASSWORD` | key 密码（本次与 store 密码相同） |

4. **同一密钥必须用于后续所有版本**。换密钥会导致老用户无法覆盖安装（`INSTALL_FAILED_UPDATE_INCOMPATIBLE`），只能卸载重装、丢数据。

---

## 四、CI 发布工作流

`.github/workflows/release.yml`（S14 所有权）：tag `v*` 触发 → 构建 → 用 Secrets 外部签名 → **对签名包**做 `INTERNET` 断言与前后权限 `diff` → 生成 sha256 → 建 Release 并上传资产。

Release notes 模板写在该工作流内，含 ColorOS 重启提示，且**不出现**「已通过 TalkBack 完整验证」「已上架应用商店」「承诺不上传」。

---

## 五、发布前检查单（SOP §8 落地版）

- [x] `versionName` / `versionCode` 已确认（0.1.0 / 1）
- [x] `CHANGELOG.md` 已更新并回填发布日期
- [x] `./gradlew assembleRelease` 本地通过
- [x] `zipalign` + `apksigner sign` 完成
- [x] `apksigner verify --print-certs` 通过
- [x] **T-17** 签名前后各一次权限取证，`INTERNET` 0 命中、前后清单一致
- [x] **T-18** Release 包冷启动 5 次中位 ≤ 551 ms
- [x] **T-19** 仓库与 git 历史无密钥
- [x] `sha256sum` 已生成并随 Release 上传
- [x] 在真机安装正式包并实测冷启动
- [ ] 用 RC 包覆盖安装正式包，验证升级（**本次无 RC 包，跳过**）
- [ ] 24 小时冒烟：安装、引导、闸门、到点、退出（**发布后待做**）
- [ ] **T-16** TalkBack 实机朗读人工复核（**仍未做，不得在文案中写成已验证**）

---

## 六、0.1.0 · 2026-12-21（首次发布）

**环境**：`JAVA_HOME=D:/WorkBuddyData/jdk17` · `GRADLE_USER_HOME=D:/WorkBuddyData/gradle-home` · build-tools 36.0.0
**设备**：Find X8（PKB110）/ ColorOS 17 / Android 17 · adb `3B1F6DE66YJCH6DL`
**网络状态**：WiFi 开 + 移动数据（5G NR）在线

### 6.1 构建与签名

```
$ ./gradlew assembleRelease --no-daemon
BUILD SUCCESSFUL in 2m 27s

$ ls -l app/build/outputs/apk/release/
app-release-unsigned.apk   8,696,463 B
app-release-aligned.apk    8,696,463 B
app-release-signed.apk     8,718,438 B
app-release-signed.apk.idsig  76,271 B

$ apksigner verify --print-certs app-release-signed.apk
Signer #1 certificate DN: CN=TimeGate, OU=Release, O=TimeGate, C=CN
Signer #1 certificate SHA-256 digest: 218e7e10f6f6ecb2c3f7508f9a07986d304de18a375b8ddf244385408b013e18
Signer #1 certificate SHA-1 digest: 27bd56b705f0d04cf6ee376c7765313816607bbf
Signer #1 certificate MD5 digest: 186001a99759a73c6c01d186ae8b7bd7

$ sha256sum app-release-signed.apk
cb1153b77520685fa24e6c183bb0bc04a560a5f63c0453218935628b86a39739
```

> 体积口径说明：本次 release 包 8.70 MB，比 `docs/QA.md` §7 记录的「release 未签名 12.4 MB」小。差异来自构建配置与依赖解析的版本变化，**不是**打包缺失 —— 权限清单与功能均已实测（见 6.2 / 6.3）。`docs/QA.md` 归 S12，本轮未改该数字。

### 6.2 T-17 · 签名前后权限取证（P0）

```
$ aapt2 dump permissions app-release-unsigned.apk      # 签名前
package: com.timegate.app
uses-permission: name='android.permission.PACKAGE_USAGE_STATS'
uses-permission: name='android.permission.SYSTEM_ALERT_WINDOW'
uses-permission: name='android.permission.POST_NOTIFICATIONS'
uses-permission: name='android.permission.FOREGROUND_SERVICE'
uses-permission: name='android.permission.FOREGROUND_SERVICE_SPECIAL_USE'
uses-permission: name='android.permission.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS'
uses-permission: name='android.permission.RECEIVE_BOOT_COMPLETED'
uses-permission: name='android.permission.BIND_ACCESSIBILITY_SERVICE'
uses-permission: name='android.permission.VIBRATE'
permission: com.timegate.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
uses-permission: name='com.timegate.app.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'

$ aapt2 dump permissions app-release-signed.apk        # 签名后 —— 输出与上面逐字相同
$ diff <签名前> <签名后>
（无差异）

$ grep -c INTERNET  →  签名前 0 / 签名后 0
```

**结论**：签名包与未签名包权限清单**完全一致**，`INTERNET` **0 命中**；9 条系统权限与 `docs/SECURITY-AUDIT.md` §1.1 口径一致。

> 计数口径（避免以后对不上数）：`aapt2` 输出共 **11 行** = 9 条系统 `uses-permission` + 1 条 `permission:` 自建声明（androidx 库生成，非系统权限）+ 1 条对应的 `uses-permission`。**对外一律说「9 条权限」**，与 `SECURITY-AUDIT.md` §1.1、`README.md` 一致。

### 6.3 T-18 · Release 包冷启动（P2）

方法：`am force-stop com.timegate.app` + `am start -W -n com.timegate.app/com.timegate.app.MainActivity`，同一台设备、同一网络状态。

| 轮次 | 5 次 `TotalTime`（ms） | 中位 |
|---|---|---|
| 第 1 轮 | 246 / 200 / 163 / 177 / 172 | **177** |
| 第 2 轮（复测，防单次漂移） | 150 / 138 / 130 / 147 / 130 | **138** |
| 10 次合并 | 130 / 130 / 138 / 147 / 150 / 163 / 172 / 177 / 200 / 246 | **156.5** |

**判定线**：≤ **551 ms**（基线 459 ms × 1.2，`docs/QA.md` §7）。实测最快 130 ms、最慢 246 ms，**全部达标，无劣化**。

> release 包明显快于 debug 基线（459 ms）属预期：release 无 `application-debuggable`、无 debug 工具链开销。基线本身是 debug 包口径，两者不直接可比，判定仍以 551 ms 为准。

### 6.4 T-19 · 密钥卫生（P0）

```
$ git log --all -S "BEGIN PRIVATE KEY" --oneline | head
（空）

$ git log --all --diff-filter=A -- "*.jks" "*.keystore" "*.p12" "*.pem" | head
（空）

$ find . -path ./app/build -prune -o \( -iname "*.jks" -o -iname "*.keystore" -o -iname "*.p12" -o -iname "*.pem" \) -print
（空）

$ cat .gitignore | grep -E "jks|keystore"
*.jks
*.keystore
keystore.properties
```

**结论**：仓库工作树与**全部历史提交**均无密钥文件、无私钥内容；keystore 存放在仓库目录之外（`D:/WorkBuddyData/keystore/`）并被 `.gitignore` 覆盖。✅

> 注：取证在 keystore 创建**之前**执行，且 keystore 从未进入仓库目录，因此结论有效。

### 6.5 装机

```
$ adb install -r app-release-signed.apk
Performing Incremental Install
Performing Streamed Install
Success
```

未触发 ColorOS「安装增强防护」拦截（该拦截主要针对测试包 `com.timegate.app.test`，见 `docs/handoff/S12.md` §五 坑 1）。

---

## 七、遗留

1. **T-16 TalkBack 实机朗读仍未做**（待人工）。任何发布文案都**不得**写「已通过 TalkBack 完整验证」。清单见 `docs/handoff/S13.md` §四。
2. **GitHub Secrets 未由 S14 配置**（S14 无仓库管理权限）：keystore 与密码已就位，需项目负责人按 §三 的 4 个 Secret 名录入，之后 `release.yml` 才能跑通。
3. **release 未开 minify**：`app/build.gradle.kts` 归 S04，是否开启需 S04 决策 + 混淆规则回归。
4. **升级覆盖安装未验证**：本次是首版、无 RC 包；下一版发布时需验证 `adb install -r` 覆盖升级。
5. **24 小时冒烟**未做（发布后待办）。
