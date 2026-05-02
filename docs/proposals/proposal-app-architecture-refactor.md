# Proposal: App Architecture Refactor

**Status:** Draft  
**Date:** 2026-05-02  
**Scope:** `com.example.androidmotty.app`, `feature.monitor`, test infrastructure, build configuration hygiene

---

## ⚠️ 架构师审查备注

> **审查日期：** 2026-05-02  
> **审查人：** 架构师（基于代码实测 + ArchGuard JSON 数据核对）

发现以下需修正的问题（已就地修改文档，此节作摘要）：

1. **方案三根因描述严重错误**：原文声称 ArchGuard 将 `src/test/` 下的 28 个 JVM 文件"误分类为 integration"，但实际检查 `.archguard/query/test-analysis.json` 可见其中 **完全没有** `src/test/` 路径的文件——它们根本未进入 test-analysis 扫描，而非被误分类。co-change 数据中 `app/build.gradle.kts` 的邻居已覆盖到 `src/test/` 文件，说明 ArchGuard 的 class 分析层面确实扫描到了这 28 个文件（已出现在 `fileStats` 中），但 test-analysis 模块的 scope 仅扫描了 `src/androidTest` 目录。根因与修复方案均需修正（见方案三）。

2. **方案一表格中 `TaskShellSpec.kt` 被重复分配且 `BaudRateSelector.kt` 归属错误**：`TaskShellSpec.kt` 原同时出现在 `app.navigation` 行和 `app` 根保留行，已修正为仅放入 `app.navigation`。`BaudRateSelector.kt` 是独立文件（非 `TaskChrome.kt` 的一部分），它被 `feature.monitor` 通过 `import com.example.androidmotty.app.BaudRateSelector` 引用，应随 `TaskChrome.kt` 一同迁入 `app.task`；`app` 根仅保留 `ProjectPackageDocumentWriter.kt`。

3. **方案四 `MonitorOutputSignature` 归属错误**：该私有数据类仅被 `MonitorConsolePanel` 的自动滚动逻辑使用，不应放入 `MonitorDevicePanel.kt`，已移至 `MonitorConsolePanel.kt`。

4. **方案五 co-change 数值有误**：原文声称 `app/build.gradle.kts` 与 `.idea/misc.xml`、`.idea/gradle.xml` 存在强度 0.86/0.75 的协同变更，但实际 git-history 数据显示 `app/build.gradle.kts` 的 top co-change 邻居中**不含任何 `.idea` 文件**（最高强度邻居为 `gradle/libs.versions.toml`，strength=1.00）。有强 co-change 的是根目录 `build.gradle.kts`（项目初始化时批量提交的 1.00，无实际治理价值）。已据实修正描述和数值。

5. **实体数统计偏高**：原文"ArchGuard 识别 `app` 包实体数为 66，占 35%"，实测 `app` 主源文件实体数为 **40**（含 debug source set 共 42），非 66。190 总实体数包含了所有测试文件实体。已修正。

6. **LOC 数据不一致**：Scope 行"5563 LOC"与表格"合计 3762"矛盾，且 `DebugDiagnostics.kt` 标注为 177 行，实测为 99 行（177 是 `DebugLaunchRequest.kt` 的行数）。已修正。

---

## 背景

ArchGuard 对 AndroidMotty 项目的最新分析揭示了四类架构问题：

1. **P0** — `app` 包过于臃肿，路由、ViewModel 逻辑、UI 组件、领域模型全部混在一起，约 37% 的主源代码集中于此。
2. **P1** — `LocalFlashPackageUiState` 被 6 处依赖，跨层传递 UI 状态；test-analysis 扫描范围仅覆盖 `src/androidTest`，导致 28 个 `src/test/` JVM 单元测试文件完全不在 test-analysis 内，entityCoverageRatio = 0。
3. **P2** — `feature.monitor` 包只有 4 个 ArchGuard 实体但 `UsbMonitorScreen.kt` 已达 679 行，`MonitorConsolePanel` 混合了滚动状态管理、自动滚动逻辑和输入区，单个 Composable 职责过重。
4. **P3** — `.idea`/`gradle` 配置文件与业务代码高频协同变更，说明构建和 IDE 配置未被稳定下来。

### 现状度量（代码实测）

| 包 | 主源文件数 | 主要文件 LOC |
|---|---|---|
| `com.example.androidmotty.app` | 14 个 .kt（main source set） | `AppShell.kt` 1557, `TaskPages.kt` 1027, `TaskChrome.kt` 272, `DebugLaunchRequest.kt` 177, `LocalFlashPackageParser.kt` 182, `DebugDiagnostics.kt` 99 … 合计 3762 |
| `com.example.androidmotty.feature.monitor` | 1 个 .kt | `UsbMonitorScreen.kt` 679 |

ArchGuard 识别 `app` main source set 中的实体数为 **40**（含 debug source set 2 个文件共 **42**），全项目 190 个实体中包含测试文件实体；`app` 主源文件 LOC 为 3762，占全主源代码（7706 行）的约 **49%**（若仅与 `src/main/` 的 7706 行比较）或占 ArchGuard 语义 LOC 统计的约 **37%**。

---

## 目标

1. 将 `app` 包按职责分解为多个子包，使任何单个包的实体数下降至 ≤25、LOC ≤800。
2. 将 `LocalFlashPackageUiState` 的使用范围收窄到与 Flash 功能直接相关的两个包内，消除跨层暴露。
3. 为 ArchGuard 补充 `patternConfig`，将 28 个 `src/test/` JVM 单元测试文件纳入 test-analysis 扫描范围并分类为 `unit` 类型，使 `entityCoverageRatio` 从 0 升至 ≥0.3。
4. 把 `UsbMonitorScreen.kt` 中的 `MonitorConsolePanel`（含自动滚动逻辑）和 `MonitorInputSection` 各自拆分为独立文件。
5. 将 `gradle/libs.versions.toml` 从业务 PR 中解耦（当前与 `app/build.gradle.kts` co-change strength=1.00），并将 `.idea/deploymentTargetSelector.xml` 等运行时 IDE 状态文件移出版本控制。

---

## 方案设计

### 方案一：`app` 包拆分（P0）

**问题根源**

`app/src/main/java/com/example/androidmotty/app/` 下目前聚集了以下完全不同性质的文件：

- 路由定义：`AppDestination.kt`（12 LOC）
- 顶层 Composable 入口 + 所有 page 的 NavHost 胶水代码：`AppShell.kt`（1557 LOC）
- 任务页面布局：`TaskPages.kt`（1027 LOC）
- 通用 UI 原语（按钮、卡片等）：`TaskChrome.kt`（272 LOC）
- 导航锁逻辑：`TaskNavigationLock.kt`（61 LOC）
- Flash 选择状态：`FlashSelection.kt`（22 LOC），其中包含 `LocalFlashPackageUiState`
- 本地包解析与导入：`LocalFlashPackage.kt`、`LocalFlashPackageParser.kt`、`LocalFlashPackageImporter.kt`
- Debug 入口：`DebugLaunchRequest.kt`、`DebugDiagnostics.kt`
- 产品 spec 常量：`TaskShellSpec.kt`
- 其他工具：`BaudRateSelector.kt`、`ProjectPackageDocumentWriter.kt`

**拟定子包及职责**

| 新子包 | 迁入文件 | 职责说明 |
|---|---|---|
| `app.navigation` | `AppDestination.kt`、`TaskNavigationLock.kt`、`TaskShellSpec.kt` | 路由表、导航锁规则、Shell 尺寸规格及设备格式化工具（`resolveSelectedDeviceId`、`deviceCardStatus` 等被 `feature.monitor` 直接引用，整体保持在同一包内可避免跨包碎片化） |
| `app.shell` | `AppShell.kt`（保留 Composable `AppShell`、`TaskDestinationScaffold`、`ServiceConfigRoute`、`FlashSourcePickerSheet` 等 Composable 及 `AppShell` object 中的工厂方法） | 顶层 NavHost 胶水、Shell 骨架 |
| `app.task` | `TaskPages.kt`（`TunnelTaskPage`、`FlashTaskPage`、`DeviceSelectorField`、`PackageDownloadUiState` 等）、`TaskChrome.kt`（`ShellLayoutSpec`、`TaskPrimaryButton`）、`BaudRateSelector.kt` | 各任务页面 Composable、共享 UI 原语（按钮、卡片、InfoChip、波特率选择器） |
| `app.flash` | `FlashSelection.kt`（`FlashProjectSelection`、`LocalFlashPackageUiState`）、`LocalFlashPackage.kt`、`LocalFlashPackageParser.kt`、`LocalFlashPackageImporter.kt` | Flash 选择状态、本地包模型、解析、导入 |
| `app.debug` | `DebugLaunchRequest.kt`、`DebugDiagnostics.kt`、`debug/DebugCommandReceiver.kt`、`debug/ComposeTestHostActivity.kt` | Debug 入口解析、诊断状态（仅 debug 构建引用） |
| `app` (根保留) | `ProjectPackageDocumentWriter.kt` | 跨多任务的极轻型工具，无额外依赖 |

> **注：** `app.debug` 对应的 debug source set 文件（`app/src/debug/java/…/app/`）也一并迁移到同名路径，包声明随之更新。

**迁移原则**
- 一次只移动一个子包，每次移动后确保现有测试全部通过再继续。
- `app.flash` 迁移完成后，`feature.monitor` 对 `app` 包的 7 个 import（`BaudRateSelector`、`DeviceSelectorField`、`TaskPrimaryButton`、`resolveSelectedDeviceId`、`ShellLayoutSpec`、`DebugDiagnostics`、`deviceCardStatus`）迁移后将分别指向 `app.task`（`BaudRateSelector`、`DeviceSelectorField`、`TaskPrimaryButton`、`ShellLayoutSpec`）和 `app.navigation`（`resolveSelectedDeviceId`、`deviceCardStatus`）以及 `app.debug`（`DebugDiagnostics`）——需在包拆分的同一 PR 中同步更新 `UsbMonitorScreen.kt` 的 import，不得遗留悬空引用。
- **特别注意 `app` 包外引用方**：`MainActivity.kt`（`com.example.androidmotty` 包）import 了 `AppShell` 和 `DebugLaunchRequest`；`Theme.kt`（`ui.theme` 包）import 了 `TaskShellSpec`。这些文件不在 `app` 包内，IDE 的"Move File"重构可能遗漏它们，必须手动检查和更新 import。

---

### 方案二：`LocalFlashPackageUiState` 局部化（P1）

**当前分布**

`LocalFlashPackageUiState` 定义在 `app/FlashSelection.kt`，被以下位置直接引用：

- `app/AppShell.kt`（6 处，生产实例化 `Validating`、`Ready`、`Invalid`）
- `app/TaskPages.kt`（约 11 处，用于 `FlashProjectPanel` 渲染分支）
- `app/src/test/…/AppShellFlashSelectionTest.kt`（2 处，测试）
- `app/src/androidTest/…/AppShellLocalPackageImportTest.kt`（2 处，测试）
- `app/src/androidTest/…/FlashTaskPageTest.kt`（1 处，测试）

这 6 处都集中在 Flash 功能域内（`app.shell`、`app.task`、`app.flash` 和对应测试），属于合理的功能内聚，不属于"跨层泄漏"。

**需要验证/修复的点**

检查是否存在 `feature.monitor`、`feature.projects`、`data.api`、`config` 等无关包对 `LocalFlashPackageUiState` 的引用：

```bash
grep -rn "LocalFlashPackageUiState" \
  app/src/main/java/com/example/androidmotty/feature/ \
  app/src/main/java/com/example/androidmotty/data/ \
  app/src/main/java/com/example/androidmotty/config/
```

当前代码搜索结果为空，说明跨层渗透尚未发生。**本方案的目标是在 `app` 包拆分完成后，将 `LocalFlashPackageUiState` 的包声明确立在 `app.flash` 内，并通过 ArchGuard 的依赖检查规则阻止其向 `feature.*`、`data.*` 层扩散。**

具体实施：
1. 将 `FlashSelection.kt` 迁移至 `app/flash/` 子目录（包声明改为 `com.example.androidmotty.app.flash`）。
2. 在 `.archguard/query/manifest.json` 的 `extensions` 中增加依赖约束规则：`app.flash` 不得被 `feature.*`、`data.*`、`config` 引用。
3. 在 CI 步骤中运行 `archguard detect-cycles` 以捕获违规。

---

### 方案三：测试配置补全（P1）

**问题根源（已校正）**

ArchGuard 的 `patternConfigSource` 为 `"auto"`，**实测 `.archguard/query/test-analysis.json` 中只有 14 个 `src/androidTest/` 文件，`src/test/` 下的 28 个 JVM 单元测试文件完全不在 test-analysis 中**——它们不是被"误分类为 integration"，而是根本未被 test-analysis 模块扫描到。注意：ArchGuard 的 class 分析层面（`fileStats`）确实扫描到了全部 28 个 `src/test/` 文件，说明 parser 正常工作；问题在于 test-analysis 的扫描 scope 仅覆盖了 `src/androidTest` 目录，`src/test/` 目录被遗漏。

`entityCoverageRatio = 0` 的根本原因是：test-analysis 中只有 `androidTest` 文件，而这些文件的 `coveredEntityIds` 为空（ArchGuard 无法通过 instrumented 测试的 import 关系推断出被测主源实体），因此所有文件都被标记为 `orphan_test`。

当前 JVM 单元测试文件（`src/test/`，共 28 个）：

```
app/src/test/java/com/example/androidmotty/app/AppShellTest.kt
app/src/test/java/com/example/androidmotty/app/AppShellFlashSelectionTest.kt
app/src/test/java/com/example/androidmotty/app/TaskNavigationLockTest.kt
app/src/test/java/com/example/androidmotty/app/TaskShellSpecTest.kt
app/src/test/java/com/example/androidmotty/usb/Bl61xFlashProgrammerTest.kt
app/src/test/java/com/example/androidmotty/usb/EspFlashProgrammerTest.kt
app/src/test/java/com/example/androidmotty/usb/MonitorSessionRuntimeTest.kt
app/src/test/java/com/example/androidmotty/data/api/MottyApiParserTest.kt
… (共 28 个，覆盖 app、config、data.api、feature.monitor、feature.projects、usb 六个包)
```

**具体方案**

1. 在 `.archguard/query/manifest.json` 的顶层（与 `scopes` 同级）增加 `extensions.patternConfig`，明确将 `src/test/` 纳入 unit 类型扫描：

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

> **风险提示**：`patternConfig` 是否为当前部署版本的 ArchGuard 所支持的字段需通过实际运行验证。此外，`unitTestPatterns` / `integrationTestPatterns` 字段名可能因 ArchGuard 版本而异（某些版本使用的是 `testCasePatterns` / `assertionPatterns` 等不同 schema）。建议在执行 P1 前先通过 `archguard_detect_test_patterns` MCP 工具获取当前版本的建议 `patternConfig` 结构，对照后再写入 manifest。若 `patternConfigSource` 在执行后仍显示 `"auto"` 而非 `"manual"`，说明该字段被忽略，需升级 ArchGuard CLI 版本。

2. 提升 `coveredEntityIds` 覆盖率：ArchGuard 通过分析测试文件对主源类的 **import 关系** 建立覆盖映射。当前 28 个 JVM 单元测试文件均已正确 import 被测类，一旦 test-analysis 能识别它们为 `unit` 类型，`entityCoverageRatio` 应自动提升。无需新增测试用例即可解决指标归零问题。以下是已存在、无需补充的覆盖情况：
   - `TaskNavigationLockTest.kt` → 已覆盖 `TaskNavigationLock.kt`
   - `AppShellFlashSelectionTest.kt` → 已覆盖 `AppShell.kt` 的 Flash 选择逻辑
   - `LocalFlashPackageParserTest.kt` → 已覆盖 `LocalFlashPackageParser.kt`
   - `TaskShellSpecTest.kt` → 已覆盖 `TaskShellSpec.kt` 中的 `formatDeviceIdentity`、`deviceCardStatus` 等函数

3. 目标：patternConfig 生效后，`entityCoverageRatio` 预计从 0 上升至 ≥0.3（28 个 JVM 单元测试文件覆盖六个包的主要实体）。若仍偏低，再针对 `MonitorSessionRuntime.kt`（目前已有 `MonitorSessionRuntimeTest.kt` 但实体映射可能不完整）等文件补充 import 关联。

---

### 方案四：`feature.monitor` 大型 Composable 拆分（P2）

**问题根源**

`UsbMonitorScreen.kt`（679 行）承担以下职责：
- 两个公开重载的 `UsbMonitorScreen` Composable（runtime 模式 + state 注入模式）
- `MonitorPrimaryAction`（对外暴露）
- `MonitorDevicePanel`（设备选择 + 权限状态，约 90 行）
- `MonitorConsolePanel`（自动滚动状态管理 + 输出渲染，约 100 行）
- `MonitorInputSection`（输入框 + 发送逻辑 + 行结尾选择，约 130 行）
- `MonitorConsoleLine`（单行渲染）
- 多个纯函数辅助（`monitorConsolePlaceholder`、`shouldAutoScrollMonitorOutput`、`nextMonitorLineEnding`）

`MonitorConsolePanel` 本身包含复杂的副作用（`LaunchedEffect` 监听 `outputScrollState` + `state.logs`，并借助 `MonitorOutputSignature` 进行差异比较），不适合继续内联在一个 679 行的文件中。

**拟定拆分方案**

将 `UsbMonitorScreen.kt` 拆为以下 3 个文件，包声明均保持 `com.example.androidmotty.feature.monitor`：

| 新文件 | 内容 |
|---|---|
| `UsbMonitorScreen.kt`（保留，精简） | 两个 `UsbMonitorScreen` 重载入口、`MonitorPrimaryAction` |
| `MonitorDevicePanel.kt` | `MonitorDevicePanel`、`MonitorPermissionStatus`、`MonitorBaudField`、`monitorConsolePlaceholder`、`monitorSerialStatusLines` |
| `MonitorConsolePanel.kt` | `MonitorConsolePanel`（含自动滚动逻辑）、`MonitorConsoleLine`、`MonitorInputSection`、`MonitorOutputSignature`（私有数据类，仅在 `MonitorConsolePanel` 的 `LaunchedEffect` 中用于差异比较）、`nextMonitorLineEnding`、`shouldAutoScrollMonitorOutput`、`isMonitorOutputNearBottom` |

拆分后 `UsbMonitorScreen.kt` 预计降至 ≤200 行，每个新文件 ≤250 行。

该拆分不改变任何公开接口，不影响已有测试文件 `MonitorConsoleAutoScrollTest.kt`、`MonitorInputChromeTest.kt` 的编译。

---

### 方案五：构建配置协同变更稳定化（P3）

**问题根源（已校正）**

实测 ArchGuard git 历史数据（`.archguard/query/git-history/file-metrics.json`）：

- `app/build.gradle.kts` 的 co-change 邻居中**不含任何 `.idea` 文件**；最强邻居为 `gradle/libs.versions.toml`（strength=**1.00**），其次是 `settings.gradle.kts`（0.67），说明依赖版本升级始终随 build 脚本一起提交。
- `.idea/gradle.xml` 与 `.idea/misc.xml` 之间互为 1.00 强 co-change，`.idea/deploymentTargetSelector.xml`、`.idea/compiler.xml` 等与其 co-change 强度为 **0.50**——这些全部在 `.idea/` 目录内部形成联动，与业务代码无直接 co-change。
- 原文声称的 "0.86/0.75 强度" 不能在当前 git-history 数据中复现，已删除该错误数值。

实际需要治理的问题是 `app/build.gradle.kts` ↔ `gradle/libs.versions.toml`（strength=1.00）的强绑定，以及 `.idea/deploymentTargetSelector.xml` 被无必要地纳入版本控制。

**具体方案**

1. 将 `.idea/deploymentTargetSelector.xml`（IDE 运行时选择的调试设备状态）加入 `.gitignore`，避免其被提交。

   受影响文件：`.gitignore`（在现有 `.idea/*.xml` 排除规则基础上增加 `deploymentTargetSelector.xml`）

2. 在项目 `README` / `CONTRIBUTING` 中明确约定：依赖版本升级（`gradle/libs.versions.toml`）需单独提 PR，不与业务功能变更混合。

3. 对 `gradle/libs.versions.toml` 的变更引入 CI check：若同一 PR 同时修改了 `libs.versions.toml` 和 `app/src/main/` 下的业务文件，则在 PR 评论中给出警告（可通过 GitHub Actions `dorny/paths-filter` 实现）。

4. 将 `migrations.xml`（Android Studio 迁移记录）和 `compiler.xml` 也加入 `.gitignore`，仅保留 `gradle.xml`、`misc.xml`（影响编译的关键配置）、`vcs.xml`。

---

## 权衡分析

| 方案 | 收益 | 代价 | 主要风险 |
|---|---|---|---|
| `app` 包拆分 | 包内聚合度提升；每个子包可独立理解和测试 | 14 个文件大量 import 需要更新；Android Studio 重构工具可部分自动化 | 中途编译失败；`feature.monitor` 对 `app.*` 的 7 个 import 需同步更新；拆分后 `app.task` ↔ `app.shell` 形成双向包依赖（架构气味，在同一 Gradle module 内编译不报错但违反单向依赖原则，需后续将 `AppShell` object 中的工厂方法提取到 `app.task` 或 `app.viewmodel`） |
| `LocalFlashPackageUiState` 局部化 | 明确 Flash 功能边界；便于未来将 Flash 独立为 Gradle module | `app.shell` 和 `app.task` 需新增 `app.flash` import | 实质变化很小，风险极低 |
| 测试配置补全 | ArchGuard 覆盖率指标恢复可用；28 个已存在的 JVM 单元测试被正确计入，无需新增用例 | 仅需修改 manifest.json 一处；现有 28 个测试无需改动 | patternConfig 字段格式若不被当前版本 ArchGuard 支持则需升级 CLI |
| `feature.monitor` 拆分 | 单文件 LOC 降至合理范围；自动滚动逻辑可独立测试 | 无功能改动；仅文件级别重组 | 极低，包声明不变、无接口改动 |
| 构建配置稳定化 | 减少无意义的 IDE 文件噪声；git blame 更准确 | 需要团队协议；CI 规则需维护 | 低，主要是流程约定 |

---

## 风险

1. **编译顺序依赖**：`app.shell`（`AppShell.kt`）大量引用 `app.task`（`TaskPages.kt`）中的 Composable，以及 `app.flash` 中的状态类。包拆分需严格按照依赖方向进行，建议先拆 `app.flash` 和 `app.navigation`（叶节点），再拆 `app.task`，最后拆 `app.shell`。

2. **测试 import 破坏**：`app/src/test/…/AppShellFlashSelectionTest.kt`、`AppShellTest.kt` 等直接 import `com.example.androidmotty.app.*`，包拆分后需更新这些 import。建议在 IDE 中批量重构并在 CI 中以 `./gradlew test` 确认。

3. **ArchGuard patternConfig 兼容性**：当前 manifest 中 `"patternConfigSource": "auto"` 说明 ArchGuard 使用了自动推断模式，手动配置覆盖是否生效取决于版本。若不兼容，需升级 ArchGuard CLI 版本再执行。

4. **Debug source set 迁移**：`app/src/debug/java/…/app/DebugCommandReceiver.kt` 和 `ComposeTestHostActivity.kt` 属于 debug buildType source set，迁入 `app.debug` 子包后，**`app/src/debug/AndroidManifest.xml`** 中的 `android:name`（当前为 `.app.ComposeTestHostActivity`、`.app.DebugCommandReceiver`）需同步改为 `.app.debug.ComposeTestHostActivity`、`.app.debug.DebugCommandReceiver`，否则 debug 构建安装后找不到组件而崩溃。注意主 `AndroidManifest.xml` 不涉及这两个组件，无需修改。

5. **协同变更规则执行力**：P3 的 CI check 仅能提示，不能强制阻断，最终依赖团队共识。
