# Plan: App Architecture Refactor

## Overview

将 `app` 包按职责拆分为子包、将 `feature.monitor` 大型文件拆分、补全 ArchGuard 测试扫描配置、并稳定化构建配置，使任何单包实体数 ≤25、LOC ≤800，并消除测试覆盖率盲区。

| Phase | 名称 | 依赖 | 预估 diff 行数（实际编辑行数，不含被移动文件自身） |
|---|---|---|---|
| P1 | 测试配置补全 | 无 | ~10 行（仅 manifest.json） |
| P0-a | `app.flash` 拆分（叶节点一） | 无 | ~27 行 |
| P0-b | `app.navigation` 拆分（叶节点二） | 无 | ~11 行 |
| P0-c | `app.debug` 拆分 | 无 | ~20 行（含 debug Manifest 2 行） |
| P0-d | `app.task` 拆分 | P0-a 完成 | ~28 行 |
| P0-e | `app.shell` 拆分 + import 同步 | P0-a / P0-b / P0-c / P0-d 全部完成 | ~35 行 |
| P2 | `feature.monitor` 大型文件拆分 | P0 全部完成 | ~50 行（新文件头 + import 块） |
| P3 | 构建配置稳定化 | 无 | ~5 行 |

> **注**：列名由"预估总行数变化"修正为"预估 diff 行数"。原版 P0-c/d/e 的数值（100/120/180）将被移动文件的全部行数计入，与 P0-a/b 的统计口径不一致，已统一为**只计实际需要修改或新增的行数**（package 声明 + import 补充），不包括仅做物理移动的文件行数。

---

## Phase 列表

---

### Phase P1 — 测试配置补全

**目标**

在 `.archguard/query/manifest.json` 中增加 `extensions.patternConfig`，将 `src/test/` 下 28 个 JVM 单元测试纳入 ArchGuard test-analysis 的 `unit` 类型扫描，使 `entityCoverageRatio` 从 0 上升至 ≥0.3。

**前置依赖**

无。可独立最先执行。

**Stage P1-S1 — 修改 manifest.json**

- 文件：`.archguard/query/manifest.json`（1 个文件）
- 操作：在 `scopes` 同级增加 `extensions.patternConfig` 字段，内容如下：
  ```json
  "extensions": {
    "patternConfig": {
      "unitTestPatterns": ["**/src/test/**/*Test.kt"],
      "integrationTestPatterns": [
        "**/src/androidTest/**/*Test.kt",
        "**/src/androidTest/**/*InstrumentedTest.kt"
      ]
    }
  }
  ```
- 估算：+10 行，0 行删除
- 验收标准：
  - `manifest.json` JSON 格式合法（`jq .` 无错误）
  - **执行前验证**：先通过 `archguard_detect_test_patterns` MCP 工具获取当前 ArchGuard 版本的建议 `patternConfig` 结构，确认 `unitTestPatterns` / `integrationTestPatterns` 是否为当前版本接受的字段名。若字段名不一致（如某些版本使用 `testCasePatterns` / `assertionPatterns`），以 `detect_test_patterns` 返回的 schema 为准。
  - 重新运行 ArchGuard 扫描后 `test-analysis.json` 中出现 `src/test/` 路径的文件条目
  - `patternConfigSource` 显示 `"manual"`（如仍为 `"auto"` 说明 CLI 版本不支持，需升级后重试）

**Phase P1 完成标准**

- `./gradlew test` 通过（无需改动任何测试或主源代码）
- `./gradlew assembleDebug` 成功编译

---

### Phase P0-a — `app.flash` 子包拆分

**目标**

将 Flash 选择状态、本地包模型/解析/导入相关文件迁入 `app.flash` 子包，确立 `LocalFlashPackageUiState` 的包边界。

**前置依赖**

无。`app.flash` 中的文件不被 `app` 内其他主源文件（除 `AppShell.kt`、`TaskPages.kt`）所依赖，可独立先做。

**Stage P0-a-S1 — 迁移 flash 相关文件**

- 文件（共 4 个）：
  - `app/src/main/java/com/example/androidmotty/app/FlashSelection.kt`（22 行）
  - `app/src/main/java/com/example/androidmotty/app/LocalFlashPackage.kt`（15 行）
  - `app/src/main/java/com/example/androidmotty/app/LocalFlashPackageParser.kt`（182 行）
  - `app/src/main/java/com/example/androidmotty/app/LocalFlashPackageImporter.kt`（48 行）
- 操作：
  1. 在 `app/src/main/java/com/example/androidmotty/app/flash/` 创建目录
  2. 移动上述 4 个文件到新目录
  3. 将每个文件顶部 `package com.example.androidmotty.app` 改为 `package com.example.androidmotty.app.flash`
- 估算：4 个文件 ×1 行包声明修改 = 4 行；同时在 `AppShell.kt` 和 `TaskPages.kt` 补充 import（约 4 行新增 import，现有 `app.*` 通配符 import 若存在则删除对应行）
- 总估算：~15 行修改

**Stage P0-a-S2 — 更新引用方（AppShell + TaskPages）**

- 文件（共 2 个）：
  - `app/src/main/java/com/example/androidmotty/app/AppShell.kt`
  - `app/src/main/java/com/example/androidmotty/app/TaskPages.kt`
- 操作：在两个文件中增加 `import com.example.androidmotty.app.flash.*`（或具体类名 import），无需修改逻辑
- 估算：~4 行新增 import

**Stage P0-a-S3 — 更新测试文件 import**

- 文件（共 5 个）：
  - `app/src/test/java/com/example/androidmotty/app/AppShellFlashSelectionTest.kt`
  - `app/src/test/java/com/example/androidmotty/app/LocalFlashPackageParserTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/app/AppShellLocalPackageImportTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/app/FlashTaskPageTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/app/FlashSourcePickerSheetTest.kt`（在 `com.example.androidmotty.app` 包内通过同包访问使用了 `FlashProjectSelection`，移包后需补显式 import）
- 操作：将引用 `LocalFlashPackageUiState`、`LocalFlashPackage`、`LocalFlashPackageParser`、`LocalFlashPackageImporter`、`FlashProjectSelection` 的 import 行（或同包隐式引用）更新为 `com.example.androidmotty.app.flash.*`
- 估算：~8 行 import 修改

**Phase P0-a 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- `grep -r "com.example.androidmotty.app.LocalFlash\|com.example.androidmotty.app.FlashSelection\|com.example.androidmotty.app.FlashProjectSelection" app/src/main/ app/src/test/ app/src/androidTest/` 无输出（确认旧包路径无遗留）

---

### Phase P0-b — `app.navigation` 子包拆分

**目标**

将路由定义、导航锁、Shell 规格常量迁入 `app.navigation` 子包。

**前置依赖**

无。`AppDestination.kt`、`TaskNavigationLock.kt`、`TaskShellSpec.kt` 均为叶节点文件，不互相跨包依赖。

**Stage P0-b-S1 — 迁移 navigation 相关文件**

- 文件（共 3 个）：
  - `app/src/main/java/com/example/androidmotty/app/AppDestination.kt`（12 行）
  - `app/src/main/java/com/example/androidmotty/app/TaskNavigationLock.kt`（61 行）
  - `app/src/main/java/com/example/androidmotty/app/TaskShellSpec.kt`（133 行）
- 操作：
  1. 创建 `app/src/main/java/com/example/androidmotty/app/navigation/` 目录
  2. 移动上述 3 个文件
  3. 更新每个文件的 `package` 声明为 `com.example.androidmotty.app.navigation`
- 估算：3 行包声明修改

**Stage P0-b-S2 — 更新引用方 import**

- 受影响文件（主源）：
  - `AppShell.kt`（引用 `AppDestination`、`TaskNavigationLock` 函数 `taskNavigationLockedMessageForRoute`）
  - `app/src/main/java/com/example/androidmotty/ui/theme/Theme.kt`（引用 `TaskShellSpec`——文件不在 `app` 包内，IDE "Move File" 可能遗漏，必须手动更新）
  - ~~`TaskPages.kt`~~（实测不引用 `AppDestination`，无需修改）
- 受影响文件（测试）：
  - `app/src/test/java/com/example/androidmotty/app/TaskNavigationLockTest.kt`
  - `app/src/test/java/com/example/androidmotty/app/TaskShellSpecTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/feature/monitor/TunnelFlowInstrumentedTest.kt`（引用 `AppDestination`）
- 操作：新增 `import com.example.androidmotty.app.navigation.*`
- 估算：~10 行 import 修改

**Phase P0-b 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- `grep -r "com.example.androidmotty.app.AppDestination\|com.example.androidmotty.app.TaskNavigation\|com.example.androidmotty.app.TaskShellSpec" app/src/main/ app/src/test/ app/src/androidTest/` 无输出（旧路径无遗留）

---

### Phase P0-c — `app.debug` 子包拆分

**目标**

将 debug 入口文件迁入 `app.debug` 子包，并同步更新 `debug/AndroidManifest.xml` 中的组件名。

**前置依赖**

无。`DebugLaunchRequest.kt`、`DebugDiagnostics.kt` 以及 debug source set 的两个文件均为相对独立的 debug 功能，不依赖待拆分的其他 app 子包。

**Stage P0-c-S1 — 迁移主源 debug 文件**

- 文件（共 2 个）：
  - `app/src/main/java/com/example/androidmotty/app/DebugLaunchRequest.kt`（177 行）
  - `app/src/main/java/com/example/androidmotty/app/DebugDiagnostics.kt`（99 行）
- 操作：
  1. 创建 `app/src/main/java/com/example/androidmotty/app/debug/` 目录
  2. 移动两个文件
  3. 更新 `package` 声明为 `com.example.androidmotty.app.debug`
- 估算：2 行包声明修改

**Stage P0-c-S2 — 迁移 debug source set 文件**

- 文件（共 2 个）：
  - `app/src/debug/java/com/example/androidmotty/app/ComposeTestHostActivity.kt`（22 行）
  - `app/src/debug/java/com/example/androidmotty/app/DebugCommandReceiver.kt`（63 行）
- 操作：
  1. 创建 `app/src/debug/java/com/example/androidmotty/app/debug/` 目录
  2. 移动两个文件
  3. 更新 `package` 声明为 `com.example.androidmotty.app.debug`
- 估算：2 行包声明修改

**Stage P0-c-S3 — 更新 debug AndroidManifest.xml**

- 文件：`app/src/debug/AndroidManifest.xml`
- 操作：
  - `android:name=".app.ComposeTestHostActivity"` → `android:name=".app.debug.ComposeTestHostActivity"`
  - `android:name=".app.DebugCommandReceiver"` → `android:name=".app.debug.DebugCommandReceiver"`
- 估算：2 行修改

**Stage P0-c-S4 — 更新引用方 import**

- 受影响文件：
  - `app/src/main/java/com/example/androidmotty/MainActivity.kt`（不在 `app` 包内，显式 import `DebugLaunchRequest`，IDE 重构可能遗漏，必须手动更新）
  - `AppShell.kt`（引用 `DebugLaunchRequest`、`DebugDiagnostics`）
  - `app/src/test/java/com/example/androidmotty/app/AppShellTest.kt`（在同包下隐式使用 `DebugLaunchRequest`，移包后需补显式 import）
  - `app/src/test/java/com/example/androidmotty/app/DebugLaunchRequestTest.kt`
  - `app/src/test/java/com/example/androidmotty/app/DebugDiagnosticsTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/testutil/DebugLaunchIntents.kt`（引用 `DebugLaunchRequest`）
  - `app/src/androidTest/java/com/example/androidmotty/app/DebugEntryPointsInstrumentedTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/app/HostedComposeTestRule.kt`（在同包下隐式使用 `ComposeTestHostActivity`，移包后需补显式 import）
  - `app/src/androidTest/java/com/example/androidmotty/app/FlashSourcePickerSheetTest.kt`（在同包下大量使用 `ComposeTestHostActivity`，移包后需补显式 import；**注意此文件已在 P0-a-S3 中修改过 import 区域，本 Phase 需在同一分支上顺序执行以避免合并冲突**）
- 操作：新增 `import com.example.androidmotty.app.debug.*`
- 估算：~12 行 import 修改（跨 9 个文件）

**Phase P0-c 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译（debug 构建）
- debug apk 安装后 `ComposeTestHostActivity` 和 `DebugCommandReceiver` 可正常注册（AndroidManifest 组件名已更新）

---

### Phase P0-d — `app.task` 子包拆分

**目标**

将任务页面 Composable 和共享 UI 原语迁入 `app.task` 子包。

**前置依赖**

P0-a（`app.flash`）必须完成——`TaskPages.kt` 中引用了 `LocalFlashPackageUiState`，待 P0-a 将其迁到 `app.flash` 后，`app.task` 可通过 `app.flash` import 解决，不产生同层循环依赖。

**Stage P0-d-S1 — 迁移 task 相关文件**

- 文件（共 3 个）：
  - `app/src/main/java/com/example/androidmotty/app/TaskPages.kt`（1027 行）
  - `app/src/main/java/com/example/androidmotty/app/TaskChrome.kt`（272 行）
  - `app/src/main/java/com/example/androidmotty/app/BaudRateSelector.kt`（108 行）
- 操作：
  1. 创建 `app/src/main/java/com/example/androidmotty/app/task/` 目录
  2. 移动 3 个文件
  3. 更新每个文件 `package` 声明为 `com.example.androidmotty.app.task`
  4. 在 `TaskPages.kt` 中补充 `import com.example.androidmotty.app.flash.*`（flash 文件原来在同一包，移包后需显式 import）；`TaskChrome.kt` 不引用任何 flash 类型，**无需**添加 flash import
- 估算：3 行包声明 + ~3 行 import 新增（仅 TaskPages.kt）= ~6 行

**Stage P0-d-S2 — 更新引用方 import**

- 受影响文件（主源）：
  - `AppShell.kt`（在同包下隐式使用 `TaskPages.kt`/`TaskChrome.kt` 中的 Composable，P0-d 后需新增 `import com.example.androidmotty.app.task.*`）
- 受影响文件（测试）：
  - `app/src/test/java/com/example/androidmotty/app/AppShellTest.kt`（使用 `ShellLayoutSpec.taskPageVerticalPaddingDp`，P0-d 后需新增 task import）
  - `app/src/androidTest/java/com/example/androidmotty/app/FlashTaskPageTest.kt`（使用 `FlashTaskPage`、`PackageDownloadUiState`）
  - `app/src/androidTest/java/com/example/androidmotty/app/TunnelTaskPageTest.kt`（使用 `TunnelTaskPage`）
  - `app/src/androidTest/java/com/example/androidmotty/app/TaskPageStateIsolationTest.kt`（使用 `TunnelTaskPage`、`FlashTaskPage`）
  - `app/src/androidTest/java/com/example/androidmotty/app/TaskDestinationScaffoldTest.kt`（使用 `TaskPrimaryButton`）
  - `app/src/androidTest/java/com/example/androidmotty/app/FlashTaskEmptyStateTest.kt`（使用 `FlashTaskPage`）
- ~~`AppShellPackageDownloadSaveTest.kt`~~、~~`MobilePreviewCatalogTest.kt`~~、~~`PreviewLayoutRolesTest.kt`~~、~~`PreviewEndpointRenderingTest.kt`~~ 经实测**不引用任何 task 包实体**，无需修改。
- 操作：新增 `import com.example.androidmotty.app.task.*`（所有列出文件均在 `com.example.androidmotty.app` 包内通过同包访问，移包后需补显式 import）
- 估算：~18 行 import 修改（跨 7 个文件）

**Phase P0-d 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- `UsbMonitorScreen.kt` 中 `BaudRateSelector`、`DeviceSelectorField`、`TaskPrimaryButton`、`ShellLayoutSpec` 的 import 此阶段暂时不修改（仍指向旧 `app.*` 路径），P0-e 一并处理

---

### Phase P0-e — `app.shell` 拆分 + import 全量同步

**目标**

将 `AppShell.kt` 迁入 `app.shell` 子包，同时一次性将 `UsbMonitorScreen.kt` 对 `app` 包的 7 个 import 全部更新到正确的子包路径，并补充 `app.flash` 的 ArchGuard 依赖约束规则。

**前置依赖**

P0-a、P0-b、P0-c、P0-d 全部完成（AppShell 依赖所有其他子包）。

> **⚠️ 双向包依赖说明**：`TaskPages.kt`（将在 `app.task`）直接调用 `AppShell` object 的静态式方法（`tunnelPrimaryActionModel`、`flashPrimaryActionModel`、`resolveFlashSelection`、`flashTargetSummary`、`flashBlockedMessage`），因此 P0-e 完成后 `app.task` → `app.shell` 和 `app.shell` → `app.task` 同时存在，形成**双向包依赖**。在同一 Gradle 模块（`:app`）内 Kotlin/JVM 允许双向包依赖，编译不会失败。
>
> **这是一个应在本 Refactor 后优先解决的架构问题**：`app.shell` 的职责是顶层 NavHost 胶水，不应暴露 `tunnelPrimaryActionModel` 等 ViewModel 级工厂方法给 `app.task` 反向依赖。这些无状态纯函数应提取到 `app.task` 或新建 `app.viewmodel` 包，使依赖方向统一为 `app.shell` → `app.task` / `app.viewmodel`。**本 Refactor 范围内不做此拆分**，但拆分完成后应立即跟进消除。

**Stage P0-e-S1 — 迁移 AppShell.kt**

- 文件（共 1 个）：
  - `app/src/main/java/com/example/androidmotty/app/AppShell.kt`（1557 行）
- 操作：
  1. 创建 `app/src/main/java/com/example/androidmotty/app/shell/` 目录
  2. 移动 `AppShell.kt`
  3. 更新 `package` 声明为 `com.example.androidmotty.app.shell`
  4. 在 `AppShell.kt` 中追加所需的显式 import（`app.flash.*`、`app.navigation.*`、`app.debug.*`、`app.task.*`）
- 估算：1 行包声明 + ~4 行 import 新增 = ~5 行

**Stage P0-e-S2 — 更新 UsbMonitorScreen.kt 的 7 个 import**

- 文件（共 1 个）：
  - `app/src/main/java/com/example/androidmotty/feature/monitor/UsbMonitorScreen.kt`
- 操作：将以下 import 更新到正确子包：
  - `com.example.androidmotty.app.BaudRateSelector` → `com.example.androidmotty.app.task.BaudRateSelector`
  - `com.example.androidmotty.app.DeviceSelectorField` → `com.example.androidmotty.app.task.DeviceSelectorField`
  - `com.example.androidmotty.app.TaskPrimaryButton` → `com.example.androidmotty.app.task.TaskPrimaryButton`
  - `com.example.androidmotty.app.resolveSelectedDeviceId` → `com.example.androidmotty.app.navigation.resolveSelectedDeviceId`
  - `com.example.androidmotty.app.ShellLayoutSpec` → `com.example.androidmotty.app.task.ShellLayoutSpec`
  - `com.example.androidmotty.app.DebugDiagnostics` → `com.example.androidmotty.app.debug.DebugDiagnostics`
  - `com.example.androidmotty.app.deviceCardStatus` → `com.example.androidmotty.app.navigation.deviceCardStatus`
- 估算：7 行 import 替换

**Stage P0-e-S3 — 更新测试文件及跨包引用方中指向 AppShell 的 import**

- 受影响文件：
  - `app/src/main/java/com/example/androidmotty/MainActivity.kt`（不在 `app` 包内，显式 import `AppShell`，IDE 重构可能遗漏，必须手动更新）
  - `app/src/test/java/com/example/androidmotty/app/AppShellTest.kt`
  - `app/src/test/java/com/example/androidmotty/app/AppShellFlashSelectionTest.kt`
  - `app/src/test/java/com/example/androidmotty/app/Phase10ReviewTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/app/ServiceConfigRouteTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/app/TaskDestinationScaffoldTest.kt`
  - `app/src/androidTest/java/com/example/androidmotty/app/FlashSourcePickerSheetTest.kt`
- 操作：新增 `import com.example.androidmotty.app.shell.*`
- 估算：~10 行 import 修改

**Stage P0-e-S4 — 补充 ArchGuard 依赖约束规则**

- 文件：`.archguard/query/manifest.json`
- 操作：在 `extensions` 下增加依赖约束，防止 `app.flash` 被 `feature.*`、`data.*`、`config` 引用：
  ```json
  "dependencyConstraints": [
    {
      "from": ["feature.*", "data.*", "config"],
      "disallows": ["app.flash"]
    }
  ]
  ```
- 估算：~8 行新增

**Phase P0-e 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- `grep -rn "com.example.androidmotty.app\.[A-Z]" app/src/main/java/com/example/androidmotty/feature/ app/src/test/ app/src/androidTest/` 的输出中不含旧 `app` 根包直接引用（仅 `app.flash`、`app.navigation`、`app.task`、`app.debug`、`app.shell` 子包路径）
- `app` 根包仅剩 `ProjectPackageDocumentWriter.kt`

---

### Phase P2 — `feature.monitor` 大型 Composable 拆分

**目标**

将 `UsbMonitorScreen.kt`（679 行）拆分为 3 个文件，使最大单文件 LOC ≤250。

**前置依赖**

P0 全系列完成（P0-e）。拆分后文件的 import 路径将引用已稳定的 `app.task.*`、`app.navigation.*` 子包，无需再做 import 迁移。

**Stage P2-S1 — 提取 MonitorDevicePanel.kt**

- 文件操作：
  - 新建 `app/src/main/java/com/example/androidmotty/feature/monitor/MonitorDevicePanel.kt`
  - 从 `UsbMonitorScreen.kt` 剪切以下内容到新文件：
    - `MonitorDevicePanel` Composable（含 `MonitorPermissionStatus`、`MonitorBaudField`）
    - `monitorConsolePlaceholder` 纯函数
    - `monitorSerialStatusLines` 纯函数
  - 包声明保持 `com.example.androidmotty.feature.monitor`
- 估算：新文件约 100 行；`UsbMonitorScreen.kt` 减少约 100 行
- 行数变化合计：≤100 行净增

**Stage P2-S2 — 提取 MonitorConsolePanel.kt**

- 文件操作：
  - 新建 `app/src/main/java/com/example/androidmotty/feature/monitor/MonitorConsolePanel.kt`
  - 从 `UsbMonitorScreen.kt` 剪切以下内容到新文件：
    - `MonitorConsolePanel` Composable（含 `LaunchedEffect` 自动滚动逻辑）
    - `MonitorConsoleLine` Composable
    - `MonitorInputSection` Composable
    - `MonitorOutputSignature` 私有数据类（仅被 `MonitorConsolePanel` 的 `LaunchedEffect` 使用）
    - `nextMonitorLineEnding` 纯函数
    - `shouldAutoScrollMonitorOutput` 纯函数
    - `isMonitorOutputNearBottom` 纯函数
  - 包声明保持 `com.example.androidmotty.feature.monitor`
- 估算：新文件约 280 行；`UsbMonitorScreen.kt` 减少约 380 行（最终降至 ≤200 行）
- 行数变化合计：≤50 行净增（仅新增文件头/包声明）

**Stage P2-S3 — 验证测试无编译破坏**

- 受影响测试文件：
  - `app/src/test/java/com/example/androidmotty/feature/monitor/MonitorConsoleAutoScrollTest.kt`（49 行，测试自动滚动逻辑，可能引用 `MonitorOutputSignature` 或 `shouldAutoScrollMonitorOutput`）
  - `app/src/test/java/com/example/androidmotty/feature/monitor/MonitorInputChromeTest.kt`（已有）
- 操作：检查上述测试文件的 import——因包声明不变（仍是 `feature.monitor`），测试中无包路径 import 的话无需改动；若有直接引用需更新 import 到对应新文件的具体类名（同一包内 Kotlin 无需 import，此步骤通常为零改动）
- 估算：0–4 行 import 修改

**Phase P2 完成标准**

- `./gradlew test` 全部通过
- `./gradlew assembleDebug` 成功编译
- `UsbMonitorScreen.kt` LOC ≤200
- `MonitorDevicePanel.kt` LOC ≤150
- `MonitorConsolePanel.kt` LOC ≤300
- 公开接口（两个 `UsbMonitorScreen` 重载、`MonitorPrimaryAction`）签名不变

---

### Phase P3 — 构建配置稳定化

**目标**

将 `.idea/deploymentTargetSelector.xml` 等运行时 IDE 状态文件移出版本控制，并引入 CI 规则防止依赖版本升级与业务变更混合提交。

**前置依赖**

无。与其他 Phase 完全独立，可随时执行。

**Stage P3-S1 — 更新 .gitignore**

- 文件：`.gitignore`（1 个文件）
- 操作：在现有 `/.idea/caches` 等条目之后追加以下条目：
  ```
  /.idea/deploymentTargetSelector.xml
  /.idea/migrations.xml
  /.idea/compiler.xml
  ```
- 估算：+3 行
- 验收标准：`git status` 不再追踪上述文件（如文件已被追踪，需 `git rm --cached` 移除后重新提交）

**Stage P3-S2 — 记录依赖升级提交规范**

- 文件：`CONTRIBUTING.md`（如已存在）或在 `README.md` 中新增"提交规范"小节
- 操作：增加说明——`gradle/libs.versions.toml` 的版本升级必须在独立 PR 中提交，不得与 `app/src/main/` 下的业务变更混合
- 估算：~5 行文字

**Stage P3-S3 — 添加 CI 路径过滤检查**（可选，根据 CI 平台配置）

- 文件：`.github/workflows/` 下合适的 workflow 文件（或新建 `dependency-hygiene.yml`）
- 操作：使用 `dorny/paths-filter` action，若同一 PR 同时改动了 `gradle/libs.versions.toml` 和 `app/src/main/**` 则在 PR 评论中输出警告（不阻断合并）
- 估算：~20 行 YAML（仅新增 workflow step）

**Phase P3 完成标准**

- `./gradlew assembleDebug` 成功编译
- `.gitignore` 包含上述三个 `.idea` 文件条目
- `git status` 对已跟踪的 `deploymentTargetSelector.xml` 等文件显示为"已忽略"或已从索引移除

---

## 测试策略

### TDD 原则

- 本 Refactor 不新增功能，所有 Phase 均以"现有测试不退步"为门槛。
- 每个 Stage 完成后立即运行 `./gradlew test`，确保 28 个 JVM 单元测试全部通过，再进入下一 Stage。
- P0 各阶段每次迁移完成后运行 `./gradlew connectedAndroidTest`（或在 CI 上触发 instrumented test job），确认 18 个 androidTest 文件无回归。
- P2 拆分完成后，`MonitorConsoleAutoScrollTest.kt` 和 `MonitorInputChromeTest.kt` 必须继续通过，不得修改测试逻辑。

### 覆盖率目标

| 指标 | 当前值 | 目标值 | 达成方式 |
|---|---|---|---|
| ArchGuard `entityCoverageRatio` | 0 | ≥0.3 | P1 patternConfig 补全后，28 个 JVM 单元测试文件自动映射 |
| 现有测试通过率 | 100% | 100% | 所有 Phase 的验收标准均含 `./gradlew test` 通过 |

---

## 风险与回滚

| 风险 | 概率 | 影响 | 缓解措施 |
|---|---|---|---|
| Android Studio IDE 重构工具遗漏 import | 中 | 编译失败 | 每个 Stage 后立即运行 `./gradlew assembleDebug`，不等到 Phase 结束 |
| **`app` 包外引用方（`MainActivity.kt`、`Theme.kt`）被遗漏** | **高** | **编译失败——`MainActivity` 是应用入口** | **P0-c-S4、P0-e-S3、P0-b-S2 已明确列出；IDE "Move File"不更新不同包的引用，必须手动 grep 确认** |
| `app.shell`（AppShell.kt 1557行）迁移时 import 遗漏量大 | 中 | 编译失败 | P0-e-S1 执行前确认 P0-a~P0-d 全部通过；优先用 IDE 的"Move File"功能自动更新引用 |
| debug source set 迁移后 `AndroidManifest.xml` 组件名未同步 | 中 | debug 构建运行时崩溃 | P0-c-S3 明确要求更新两处 `android:name`；验收标准包含安装后组件可注册 |
| `FlashSourcePickerSheetTest.kt` 跨 Phase 被多次修改（P0-a + P0-c） | 中 | 合并冲突 | P0-a 和 P0-c 在同一分支上顺序执行，不跨分支合并 |
| `DebugEntryPointsInstrumentedTest.kt` 通过 `endsWith("DebugCommandReceiver")` 校验组件名——包迁移后简单类名不变，字符串匹配仍成立 | 低 | 无功能影响 | 静默依赖，执行 P0-c 时顺带验证该测试仍然通过 |
| ArchGuard `patternConfig` 字段不被当前 CLI 版本支持；字段名 schema 可能因版本而异 | 中 | entityCoverageRatio 仍为 0 | 执行前用 `archguard_detect_test_patterns` 获取当前版本的 schema；执行后检查 `patternConfigSource` 是否变 `"manual"` |
| P3 CI 规则误阻合理 PR | 低 | 流程摩擦 | CI check 设计为"警告不阻断"，不影响合并 |

### 回滚策略

- 每个 Phase 在独立 git 分支上执行，Phase 完成并验证后合并。
- 若某 Phase 编译失败且无法快速修复，直接 `git checkout` 丢弃该分支，不影响主干。
- P0 各子 Phase（a/b/c/d/e）相互独立，除 P0-d 依赖 P0-a、P0-e 依赖全部 P0 外，任一子 Phase 失败不影响其他子 Phase 继续推进。
