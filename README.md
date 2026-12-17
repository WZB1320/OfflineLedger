# OfflineLedger — 离线记账

一款纯本地 Android 记账 App，侧载自用。核心理念：**数据永不出户** —— 应用不申请 INTERNET 权限（`offline` 版在内核层面物理断网），所有支付数据仅存储在本地私有目录，字段级加密落盘。

## 核心特性

### 三路数据获取

| 通道 | 角色 | 覆盖率 | 用户负担 |
|---|---|---|---|
| **xlsx 账单导入** | 地基 + 对账基准（微信/支付宝官方全量导出） | 100% | 每月/每季度手动一次 |
| **通知监听** | 日常自动记账 | 70~80%（免密支付等不产生通知） | 一次授权 |
| **无障碍读屏** | 可选补漏（含页面采样诊断，默认关闭） | — | 主动开启 |

三路汇入同一管线：解析 → 去重/合并回填 → 自动归类 → 字段级加密 → SQLite。

### 自动分类与合并回填

- **三级规则链**：用户修正记忆 → 关键词规则（外置 JSON）→ 兜底「未分类」，不引入 AI 模型
- **合并回填**：xlsx 导入对既有通知记录先合并、后判重，按交易单号/宽松指纹回填商户名与官方分类，杜绝双记账
- **二级分类体系**：预置 12 个一级分类 + 常用二级分类，支持自定义；用户修正被永久记忆（精确到二级）
- **常用分类 chips**：按收支方向统计「至少记过 2 次」的分类，冷启动时整行隐藏

### 记账与统计

- 手动「记一笔」，默认分类「餐饮-买菜」，保存即提示成功
- 流水页：点击任意记录直接编辑/删除（二次确认），月份可任意回溯 24 个月
- 统计页：分类占比条点击展开该分类月度明细；换月加载经缓存/预取/减少解密优化
- 本地导出备份（CSV/xlsx 读取与导出均在本地完成）

## 隐私与安全设计

| 层 | 措施 |
|---|---|
| 网络层 | `offline` 版零 INTERNET 权限，物理断网；`plus` 版当前同样未启用网络（预留规则单向下载） |
| 存储层 | 字段级 AES-GCM 加密（密钥由 Android Keystore 托管，`synchronized` 防并发覆盖），索引字段存 HMAC 摘要 |
| 采集层 | 无障碍服务仅在微信/支付宝前台时触发，仅解析含支付标记的页面，同应用 1.5 秒限读一次 |
| 诊断层 | 页面采样开关默认关闭，开启时明确告知，关闭即清空全部采样明文 |

依赖层面刻意保持**零第三方运行时依赖**（无 Retrofit/OkHttp/Room/Glide/Firebase/友盟等），杜绝依赖库通过 manifest 合并偷带 INTERNET 权限。

## 双构建版本

| | `offline` | `plus` |
|---|---|---|
| INTERNET 权限 | 无（内核级断网） | 当前无，预留规则更新 |
| 网络代码 | 无 | 无（未来收敛在 `net/RuleUpdater.kt` 单文件） |
| 适用场景 | 担心任何风险时的兜底 | 日常使用 |

两版共用同一 applicationId 与签名，可互相覆盖安装、账本数据不丢（因此不能同时安装）。

## 构建与验证

```bash
# 统一入口：tools/build.sh 自带 JDK/SDK/Gradle 工具链路径，无需本地环境配置
bash tools/build.sh                                        # 默认构建两 flavor 的 debug APK
bash tools/build.sh :app:testOfflineDebugUnitTest :app:testPlusDebugUnitTest  # 双 flavor 单测
bash tools/build.sh :app:assembleOfflineRelease            # release 构建

# 验证脚本（tools/）
tools/verify_offline.sh        # 直读四个 APK，确认无 INTERNET 权限
tools/verify_launch.py         # 启动冒烟验证
tools/verify_parser_rules.py   # 解析规则校验
```

注意：自 2026-09-17 引入 productFlavors 后，变体任务名全部带 flavor（如 `:app:testOfflineDebugUnitTest`）。首次构建需在沙箱外执行（Gradle 需联网拉依赖）。

最新产物位于 `dist/`（当前版本 **0.2.16**，versionCode 19，仅 arm64-v8a）：
`app-offline-debug.apk`、`app-plus-debug.apk` 及对应 release 未签名包。

版本发布遵循 `release-flow` 纪律：功能提交 → 版本号升级 → 双 flavor 单测 → 四 APK 构建 → 离线与启动验证 → 分步提交。

## 项目结构

```
app/src/main/java/com/ledger/offline/
  capture/    通知监听、无障碍读屏、页面采样、xlsx/CSV 导入
  parse/      解析规则（外置 JSON）、交易解析、xlsx 读取
  classify/   自动分类、商户名归一化
  data/       SQLite、DAO、合并匹配、月度窗口
  crypto/     FieldCipher 字段级加密
  ui/         MainActivity、流水/统计/分类选择
app/src/plus/ plus 版差异源（预留网络模块）
docs/         方案设计、开源方案调研
tools/        构建、离线验证、启动验证、规则校验脚本
samples/      真实账单样本（gitignore，供回归测试）
```

## 设计文档

- [docs/方案设计.md](docs/方案设计.md) — 总体设计方案（需求边界、架构、数据获取策略、里程碑）
- [docs/开源方案调研.md](docs/开源方案调研.md) — GitHub 开源记账方案调研
- [AGENTS.md](AGENTS.md) — 本仓库 AI 编码代理的强制约定

## 已知边界（非缺陷）

- 通知经常不带收款方，此类记录标「未识别商户」，修正一次后永久记忆
- 通知监听覆盖率 70~80%，账目完整性依赖定期 xlsx 导入补齐（导出申请在微信/支付宝 App 内完成）
- 国产 ROM 需一次性配置后台白名单
