---
name: release-flow
description: OfflineLedger 的版本发布纪律流程，含功能提交、版本号升级、双 flavor 单测、四 APK 构建、离线与启动验证、分步提交。当用户要求出包、升版本、发布新版本或改动完成后按发布纪律收尾时使用。不要用于不需要出包的纯代码修改。
---

# OfflineLedger 发布流程

本仓库自用 Android 记账 App（单仓库、侧载、无应用商店）。所有命令在
Windows PowerShell 中执行，工作目录为仓库根 `e:\AI\OfflineLedger`。

AGENTS.md 两条铁律先于一切：每次改动完成后必须 git commit；测试全部通过
才可交付。流程分两个阶段，**不要把功能提交和版本号提交揉成一个 commit**。

## 触发时机

- 用户说「出包 / 升版本 / 构建 x.y.z / 发布 / 按流程走一遍」→ 走完整流程
- 用户只让改代码、未提版本 → 只做阶段一，**禁止擅自升版本号**
- 版本号升级必须有用户明确意图（真机要装新包验证的修复才升号）

## 阶段一 · 功能（可反复迭代）

1. 改代码，同步写或更新单测。修复实现与既定纪律的偏差时，必须补正反例单测。
2. 跑双 flavor 单测（命令见下），用 `scripts/check-tests.ps1` 解析结果：
   两个 flavor 的 failures + errors 都为 0 才算绿。**不要硬编码用例总数**
   （基线持续增长，只断言零失败）。
3. 功能完成即提交功能 commit，不要等出包时一起提。
   - 提交信息中文，写入 `build\commit_msg.txt`，用 `git commit -F` 提交，完事删除该临时文件。
   - 教训：0.2.13 曾出包后跨会话未提交，导致没有任何 commit 对应该版本号，
     dist 里的 APK 无法从单一 commit 复现。

## 阶段二 · 发布（用户确认出包后才做）

4. 改 `app/build.gradle.kts` 的 `versionCode`（+1）与 `versionName`（x.y.z）。
5. 构建四 APK。**严禁并发启动两个 gradle 构建**——会抢锁白跑十几分钟，
   上一个命令结束前不许启动下一个。
6. 验证三项，任一不过则回阶段一修复（版本号尚未提交，可自由改）：
   - `verify_offline.sh`：四 APK 直读，必须 PASS（无 INTERNET 等）
   - `verify_launch.py` offline debug
   - `verify_launch.py` plus debug（Python 脚本，**不是 bash**；plus 必带 APK 路径参数）
7. 全过后提交发布 commit，内容只含版本号（及 parser_rules 版本号等发布元信息），
   保证 dist 里每个 APK 版本都能对应到恰好一个 commit。
8. 向用户报告：推荐安装 `dist/app-plus-debug.apk`，明确版本号 `x.y.z-plus`，
   附本次改动要点与测试/验证结果。

## 标准命令

跑双 flavor 单测（沙箱内必须带 in-process 标志，Kotlin daemon 默认要写
`C:\Users\zongb\AppData\Local\kotlin\daemon`，沙箱白名单外会失败）：

```powershell
& "C:\Program Files\Git\bin\bash.exe" tools/build.sh :app:testOfflineDebugUnitTest :app:testPlusDebugUnitTest "-Pkotlin.compiler.execution.strategy=in-process" *> build\test_run.log; $LASTEXITCODE
powershell -ExecutionPolicy Bypass -File .trae\skills\release-flow\scripts\check-tests.ps1
```

构建四 APK（debug + release × offline + plus，产物由 build.sh 同步到 dist/）：

```powershell
& "C:\Program Files\Git\bin\bash.exe" tools/build.sh :app:assembleDebug :app:assembleRelease "-Pkotlin.compiler.execution.strategy=in-process" *> build\build_run.log; $LASTEXITCODE
```

三项验证：

```powershell
& "C:\Program Files\Git\bin\bash.exe" tools/verify_offline.sh
python tools/verify_launch.py dist/app-offline-debug.apk app/src/main
python tools/verify_launch.py dist/app-plus-debug.apk app/src/main
```

## 故障附录（均为构建环境问题，不是代码问题）

- `Could not read workspace metadata from ...\.gradle\caches\transforms-4\<hash>\metadata.bin`：
  transforms 缓存损坏（历史构建中断遗留）。先删报错条目；多个条目连环损坏就
  整体删除 `C:\Users\zongb\.gradle\caches\transforms-4`。
- `Configuration cache fingerprint ... Failed to instrument class ...`：
  configuration-cache 持有已失效引用。执行
  `./gradlew --stop` 后删除仓库内 `.gradle/configuration-cache`，再构建。
- 构建输出显示 EXIT=0 但 dist 时间戳是旧的：检查是否曾有被后台化的构建
  仍在运行，等待日志出现 `BUILD SUCCESSFUL` 与「已同步产物」两行再验证。
- `check-tests.ps1` 在 PS5 报 `string is missing the terminator` 或
  XML 强转失败（中文测试名乱码）：PS5 对无 BOM 的 .ps1 按 GBK 解析。
  该脚本必须保存为 **UTF-8 with BOM**（Edit 工具若剥掉 BOM，用
  `[System.IO.File]::WriteAllBytes` 把 EF BB BF 补回头部）；脚本内读
  XML 必须 `Get-Content -Encoding UTF8`。首次演练即因此修复过一次。
