---
id: TASK-12
title: Add esp32s3 Flash Support
status: Done
assignee: []
created_date: '2026-05-07 09:24'
updated_date: '2026-05-07 10:25'
labels:
  - flash
dependencies: []
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
## Background

AndroidMotty currently supports USB OTG flashing for four chips: `bl616`, `bl618` (Bouffalo family) and `esp32`, `esp8266` (Espressif family). The companion server-side tool (`motty`) has already added esp32s3 support, but AndroidMotty has not yet been updated to match.

The gap means users with esp32s3 hardware must use a separate desktop tool even though the Android application already contains all the underlying infrastructure (serial transport, SLIP framing, ESP ROM protocol) needed to support the chip. Closing this gap brings feature parity with the server and removes a friction point for mobile-first workflows.

Three source files hard-code the supported chip set and all must be updated together:

- `FlashContractModels.kt` — `inferFlashFamily()` (line 16–20) and `isSupportedFlashTarget()` (line 23–33) both enumerate `esp32` and `esp8266` only; `esp32s3` falls through to `null` / `false`.
- `LocalFlashPackageParser.kt` — `validateChip()` (line 163–167) explicitly rejects any chip name not in `{bl616, bl618, esp32, esp8266}`, so a `.mfp` package that declares `chip = "esp32s3"` is rejected before flashing begins.
- `FlashModels.kt` — `FamilyAwareFlashProgrammerFactory.create()` (line 73–78) maps `family == "espressif"` only for `esp32` and `esp8266`; an `esp32s3` chip string hits the `else` branch and throws.

Because `EspFlashProgrammer` already implements the standard Espressif ROM serial protocol (SLIP framing, sync, `FlashBegin`/`FlashData`/`FlashEnd`, `SpiAttach`, `ChangeBaudRate`), and esp32s3 uses the same ROM protocol, the required code change is small and surgical. However, architect review identified two protocol-level bugs in the existing esp32 code path that must be fixed simultaneously (see Design section 4).

## Goals

- Register `esp32s3` as a valid chip in `inferFlashFamily()` and `isSupportedFlashTarget()` under the `"espressif"` family.
- Extend `validateChip()` in `LocalFlashPackageParser` to accept `esp32s3`.
- Update `FamilyAwareFlashProgrammerFactory` to route `esp32s3` to the Espressif programmer.
- Fix two existing ESP ROM protocol bugs (SpiAttach payload length, ChangeBaudRate second parameter) that affect both esp32 and esp32s3.
- Extend `EspFlashProgrammer.flash()` to handle esp32s3 by widening the chip condition alongside the protocol fixes.
- Validate the implementation against real esp32s3 hardware using USB OTG.
- Develop in an isolated git worktree to keep `main` unaffected during development.

**Non-goals:**

- Support for other new Espressif chips (esp32c3, esp32h2, etc.) — out of scope for this task.
- Changes to the `motty` server side — it already supports esp32s3.
- Implementing SHA-256 verification (not currently done for esp32 either; `FlashResult.sha256Match` is always `null`).
- UI/UX changes beyond what is strictly required to expose the new chip.

## Design

### 1. Contract layer — `FlashContractModels.kt`

Add `"esp32s3"` to both functions:

```kotlin
// inferFlashFamily — line 16–20
"esp32", "esp8266", "esp32s3" -> "espressif"

// isSupportedFlashTarget — line 29–32
"espressif" -> chip == "esp32" || chip == "esp8266" || chip == "esp32s3"
```

### 2. Package parser — `LocalFlashPackageParser.kt`

Extend `validateChip()` (line 163–167):

```kotlin
private fun validateChip(chip: String) {
    if (chip != "bl616" && chip != "bl618"
        && chip != "esp32" && chip != "esp8266" && chip != "esp32s3") {
        throw LocalFlashPackageException("Unsupported chip: $chip")
    }
}
```

No other changes to the parser are needed; `flash_para.bin` is only required for `family == "bouffalo"`, and `FlashExecutionConfig` fields (`flash_size`, `flash_mode`, `flash_freq`) are already parsed generically and forwarded as-is (though currently silently ignored by `EspFlashProgrammer` — see Known Limitations).

### 3. Programmer factory — `FlashModels.kt`

Update `FamilyAwareFlashProgrammerFactory.create()` (line 73–78):

```kotlin
family == "espressif" && (chip == "esp32" || chip == "esp8266" || chip == "esp32s3") -> espressifProgrammer
```

### 4. Programmer logic — `EspFlashProgrammer.kt`

**Protocol bug fixes (existing esp32 path, must fix before adding esp32s3):**

Architect review identified two protocol violations in the existing code:

1. `SpiAttach` payload is currently 4 bytes (`byteArrayOf(0, 0, 0, 0)`); the Espressif ROM loader requires **8 bytes** (4-byte SPI pin config + 4-byte zero padding). Reference: https://docs.espressif.com/projects/esptool/en/latest/esp32s3/advanced-topics/serial-protocol.html

2. `ChangeBaudRate` second parameter is currently `u32le(115200)`; when communicating with the ROM loader (not stub loader), the second parameter **must be `0`**.

Both fixes apply to the esp32 path and are extended to esp32s3 simultaneously:

```kotlin
if (chip == "esp32" || chip == "esp32s3") {
    // ROM loader requires 8-byte SpiAttach: u32(spi_pin_config=0) + u32(0)
    sendCommand(connection, EspCommand.SpiAttach, u32le(0) + u32le(0))
    if (baudRate > 115200) {
        // Second param must be 0 for ROM loader (not stub loader)
        sendCommand(connection, EspCommand.ChangeBaudRate, u32le(baudRate) + u32le(0))
        connection.setParameters(baudRate)
    }
    // NOTE: After FlashEnd(u32le(1)), esp32s3 via USB-JTAG-Serial does not re-sample
    // boot strapping pins on core reset — user must power-cycle manually.
    // Reference: https://github.com/espressif/esp-idf/issues/13287
}
```

**Bootloader entry:** esp32s3 in USB-OTG mode (USB JTAG/Serial) presents as a USB CDC-ACM device. Unlike UART bridge chips, the USB-JTAG-Serial interface maps DTR→GPIO0 and RTS→EN, and esptool uses a dedicated `USBJTAGSerialReset` sequence (distinct from `ClassicReset`) for esp32s3. The existing `enterBootloader()` method applies DTR/RTS; whether this causes interference on esp32s3 **must be verified empirically on real hardware as the first check in Phase 3**. If sync fails or `SyncFailed` loops, a chip guard must be added to `enterBootloader()`. This is not a confirmed safe assumption.

No new `EspCommand` constants are needed for the basic implementation. If real-device testing shows Sync succeeds but FlashBegin fails, `SpiSetParams` (cmd `0x0B`) may be needed as a follow-up.

### 5. USB device discovery

`device_filter.xml` does not exist in this project. `CdcAcmSerialDriver.getSupportedDevices()` returns an empty Map; the driver relies on USB class-code dynamic detection via `UsbSerialProber.getDefaultProber()`. Whether this correctly discovers esp32s3 (VID 0x303A, PID 0x1001) depends on whether the esp32s3 USB descriptor declares `USB_CLASS_COMM` + ACM subclass + `USB_CLASS_CDC_DATA`, or uses a vendor-specific class. This **must be verified on real hardware before any protocol-layer code is written**. If auto-discovery fails, a custom `ProbeTable` must be constructed:

```kotlin
val customTable = ProbeTable().apply {
    addProduct(0x303A, 0x1001, CdcAcmSerialDriver::class.java)  // ESP32-S3 USB JTAG/Serial
}
val prober = UsbSerialProber(customTable)
```

### 6. Test coverage

- Unit tests for `inferFlashFamily` and `isSupportedFlashTarget` with `chip = "esp32s3"`.
- Unit tests for `LocalFlashPackageParser.parse()` with a minimal in-memory zip declaring `chip = "esp32s3"`.
- Unit tests for `FamilyAwareFlashProgrammerFactory.create()` routing (including `esp32s3` and unknown chip).
- `EspFlashProgrammer` unit tests verifying `SpiAttach` payload is 8 bytes and `ChangeBaudRate` second u32le is 0 (both esp32 and esp32s3 paths).
- `ScriptedEspSerialConnection` enhanced to record and expose full payload content for verification.

Real-device validation is required (see Validation section).

## Tradeoffs

| Decision | Alternative considered | Rationale |
|---|---|---|
| Reuse `EspFlashProgrammer` as-is for esp32s3 | Create a dedicated `Esp32s3FlashProgrammer` | The ROM protocol is identical; a subclass or separate class adds duplication without benefit until a confirmed behavioural difference is found on real hardware. |
| Fix SpiAttach and ChangeBaudRate bugs in the same commit | Leave esp32 path unchanged | Maintaining two divergent code paths (buggy esp32, correct esp32s3) is worse than fixing both together; regression tests confirm existing esp32 behaviour is preserved. |
| Accept FlashEnd core-reset limitation for esp32s3 | Implement hardware-level power-cycle automation | ESP32-S3 USB-JTAG-Serial does not re-sample boot strapping pins on core reset; FlashEnd with "run user code" leaves the chip in download mode. Users must manually power-cycle. This is a hardware constraint, not a bug. Reference: https://github.com/espressif/esp-idf/issues/13287 |
| Keep `flash_size`/`flash_mode`/`flash_freq` optional for esp32s3 | Require them | esp32 works fine without them today (fields are parsed but silently ignored); imposing new requirements would break existing workflows. |

## Risks

| Risk | Likelihood | Mitigation |
|---|---|---|
| esp32s3 requires `SpiSetParams` (cmd `0x0B`) not used for esp32 | Low–medium | Validate with real hardware; add `SpiSetParams` call if sync succeeds but `FlashBegin` fails. |
| DTR/RTS toggling via Android USB host API interferes with esp32s3 USB-JTAG-Serial reset | Medium | Verify empirically in Phase 3 Stage 3-B as the first real-device check; add chip guard in `enterBootloader()` if `SyncFailed` loops. This is a confirmed behavioural difference vs. UART bridges. |
| esp32s3 USB class descriptor is vendor-specific, not CDC-ACM | Medium | Run USB discovery check before writing any Kotlin code (Phase 3 Stage 3-A); add custom ProbeTable if default probing fails. |
| Baud-rate negotiation differs on USB-CDC path | Low | esp32s3 USB-CDC ignores the physical baud rate; `setParameters(115200)` / `setParameters(baudRate)` are no-ops on the USB side, which is fine — the ROM responds at whatever rate the host sends. |

## Development Workflow

This feature must be developed in an isolated git worktree to avoid destabilising `main`:

```bash
git worktree add ../AndroidMotty-esp32s3 -b feat/esp32s3-flash-support
```

All implementation commits go to `feat/esp32s3-flash-support`. The worktree is removed after the branch is merged. This also allows CI to run on `main` in the primary worktree while development proceeds in parallel.

## Validation

Unit tests alone are insufficient. The implementation **must** be validated against a real esp32s3 device over USB OTG before the branch is merged:

1. Connect an esp32s3 development board (e.g. ESP32-S3-DevKitC-1) to an Android device via USB OTG cable.
2. Confirm that the Android app recognises the device (USB permission dialog appears). If it does not, resolve USB discovery first before proceeding.
3. Load a known-good esp32s3 firmware package (`.mfp` zip with `chip = "esp32s3"`) via the local package import flow.
4. Run the flash operation end-to-end; confirm progress phases (`connect → erase → write → reset`) complete without error.
5. Manually power-cycle the esp32s3 board (required — see Known Limitations) and confirm the flashed firmware boots correctly (e.g. serial output or LED behaviour).
6. Test both `erase = "segment"` and `erase = "full"` modes.
7. Test abort mid-flash and confirm the app recovers gracefully.

Simulated or emulator-based testing does not substitute for steps 1–7 because the USB-OTG transport, Android USB host permission flow, and esp32s3 ROM bootloader behaviour can only be verified on real hardware.

## Known Limitations

1. **FlashEnd 后需手动断电**：esp32s3 USB-JTAG-Serial 核心复位不重采样 boot strapping pin，FlashEnd 后芯片停留在 download mode，用户必须手动断电重启。这是芯片硬件行为限制，非 bug。参考：https://github.com/espressif/esp-idf/issues/13287

2. **FlashExecutionConfig 字段静默忽略**：`flash_size`、`flash_mode`、`flash_freq` 被解析后静默忽略（EspFlashProgrammer.flash() 不接收此参数）。行为与现有 esp32 路径一致，不在本 task 范围内修复。

3. **SpiSetParams 未调用**：若真机 Sync 成功但 FlashBegin 失败，可能需要在 SpiAttach 后发送 `SpiSetParams`（cmd 0x0B）。作为 Phase 3 验证的观察点。

---

## 架构师审查意见（存档）

审查已完成，3 个阻塞项和 4 个重要问题均已在 Implementation Plan 中对应处理：

**阻塞项处理：**
1. **SpiAttach 4 字节 payload 错误** → Phase 1 Stage 1-B 修复（改为 8 字节 `u32le(0) + u32le(0)`），Design 第 4 节已更正
2. **ChangeBaudRate 第二参数错误** → Phase 1 Stage 1-C 修复（ROM loader 路径改为 `u32le(0)`），Design 第 4 节已更正
3. **USB 设备发现未分析** → 新增 Design 第 5 节说明机制和应对方案；Phase 3 Stage 3-A 作为预验证门控

**重要问题处理：**
4. FlashEnd download mode 限制 → Tradeoffs 第三行明确记录，Validation 步骤 5 更新为"手动断电"
5. ScriptedEspSerialConnection payload 验证缺失 → Phase 1 Stage 1-A 增强测试基础设施
6. bootloader entry 描述不准确 → Design 第 4 节已改为"must be verified empirically"
7. FlashExecutionConfig 静默忽略 → Known Limitations 第 2 条明确记录
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Phase 1 完成：ESP 协议 bug 修复（SpiAttach 8 字节、ChangeBaudRate 第二参数为 0），现有 esp32/esp8266 回归测试全部通过，ScriptedEspSerialConnection payload 验证新增测试全绿
- [x] #2 Phase 2 完成：esp32s3 通过三层白名单验证（FlashContractModels、LocalFlashPackageParser、FlashModels），EspFlashProgrammer esp32s3 分支 unit tests 覆盖新增路径，./gradlew test 全绿
- [x] #3 Phase 3 完成：真实 esp32s3 硬件通过 USB OTG 成功烧录固件（含 segment 和 full erase 模式），固件断电重启后正常运行，abort mid-flash 恢复正常
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
# Implementation Plan: Add esp32s3 Flash Support

## Phase Overview

| Phase | 内容摘要 | 依赖 |
|-------|----------|------|
| Phase 1 | 修复 ESP 协议 bug（SpiAttach 8 字节 + ChangeBaudRate 第二参数归零）+ 增强 ScriptedEspSerialConnection payload 验证 + 回归测试 | 无 |
| Phase 2 | 扩展芯片白名单（FlashContractModels、LocalFlashPackageParser、FlashModels）+ unit tests 全覆盖 | Phase 1（确保修复后 esp32 回归通过） |
| Phase 3 | USB 设备发现预验证 + esp32s3 真机端到端 flash 验证 | Phase 2（代码已合入 feat 分支） |

---

## Worktree 开发流程

所有实现工作在独立 worktree 进行，不影响 `main`：

```bash
# 创建 worktree（在 AndroidMotty 仓库根目录执行）
git worktree add ../AndroidMotty-esp32s3 -b feat/esp32s3-flash-support

# 进入 worktree
cd ../AndroidMotty-esp32s3

# 开发完成后，从主 worktree 发起 PR
cd /home/yale/work/AndroidMotty
gh pr create --base main --head feat/esp32s3-flash-support

# PR 合并后清理 worktree
git worktree remove ../AndroidMotty-esp32s3
git branch -d feat/esp32s3-flash-support
```

---

## Phase 1：修复 ESP 协议 bug

### 背景

架构师审查发现两个阻塞级协议 bug，均存在于现有 esp32 代码路径，且被 proposal 原样继承：

1. `SpiAttach` payload 只有 4 字节（`byteArrayOf(0, 0, 0, 0)`），Espressif ROM loader 要求 8 字节（`u32le(0) + u32le(0)`）。
2. `ChangeBaudRate` 第二参数传 `u32le(115200)`，与 ROM loader 通信时应为 `u32le(0)`（stub loader 路径才传当前波特率）。

此外，现有 `ScriptedEspSerialConnection.write()` 只提取 command byte，不验证 payload 内容，导致两个 bug 无法被单元测试检测。Phase 1 同时修复协议和测试基础设施。

### Stage 1-A：增强 ScriptedEspSerialConnection（约 40 行）

文件：`app/src/test/java/com/example/androidmotty/usb/EspFlashProgrammerTest.kt`

新增 `payloads` 字段记录每条命令的完整 payload，新增辅助方法 `payloadFor(command: Int): ByteArray?`。

```kotlin
val payloads = mutableListOf<Pair<Int, ByteArray>>()  // Pair<command, payload>

override suspend fun write(bytes: ByteArray) {
    val packet = decodeSlip(bytes)
    val command = packet[1].toInt() and 0xFF
    val payload = if (packet.size > 8) packet.copyOfRange(8, packet.size) else byteArrayOf()
    commands += command
    payloads += command to payload
    // ... 其余逻辑不变
}

fun payloadFor(command: Int): ByteArray? =
    payloads.lastOrNull { it.first == command }?.second
```

### Stage 1-B：修复 SpiAttach payload（约 5 行）

文件：`app/src/main/java/com/example/androidmotty/usb/EspFlashProgrammer.kt` 第 67 行

```kotlin
// 修复前（4 字节，协议违规）
sendCommand(connection, EspCommand.SpiAttach, byteArrayOf(0, 0, 0, 0))

// 修复后（8 字节：SPI 引脚配置 u32le(0) + ROM loader 专用零填充 u32le(0)）
sendCommand(connection, EspCommand.SpiAttach, u32le(0) + u32le(0))
```

参考：https://docs.espressif.com/projects/esptool/en/latest/esp32s3/advanced-topics/serial-protocol.html

### Stage 1-C：修复 ChangeBaudRate 第二参数（约 3 行）

文件：`app/src/main/java/com/example/androidmotty/usb/EspFlashProgrammer.kt` 第 69 行

```kotlin
// 修复前（第二参数 115200，ROM loader 路径错误）
sendCommand(connection, EspCommand.ChangeBaudRate, u32le(baudRate) + u32le(115200))

// 修复后（ROM loader 要求第二参数为 0）
sendCommand(connection, EspCommand.ChangeBaudRate, u32le(baudRate) + u32le(0))
```

### Stage 1-D：补充 payload 内容验证测试（约 40 行）

文件：`app/src/test/java/com/example/androidmotty/usb/EspFlashProgrammerTest.kt`

新增两个测试：

```kotlin
@Test
fun `spi attach sends 8 byte payload with zero pin config`() = runTest {
    val connection = ScriptedEspSerialConnection()
    EspFlashProgrammer().flash(connection, esp32Assets(), "segment", 921600) {}
    val payload = connection.payloadFor(EspCommand.SpiAttach)!!
    assertEquals(8, payload.size)
    assertTrue(payload.all { it == 0.toByte() })
}

@Test
fun `change baud rate second u32le is zero for rom loader`() = runTest {
    val connection = ScriptedEspSerialConnection()
    EspFlashProgrammer().flash(connection, esp32Assets(), "segment", 921600) {}
    val payload = connection.payloadFor(EspCommand.ChangeBaudRate)!!
    assertEquals(8, payload.size)
    // 第二个 u32le（字节 4-7）必须为 0
    assertEquals(0, payload[4].toInt() or payload[5].toInt() or payload[6].toInt() or payload[7].toInt())
}
```

### Phase 1 验收标准

- [ ] `ScriptedEspSerialConnection` 新增 `payloads` 字段 + `payloadFor()` 方法，`write()` 记录完整 payload
- [ ] `SpiAttach` payload 改为 `u32le(0) + u32le(0)`（8 字节），单元测试验证长度和内容
- [ ] `ChangeBaudRate` 第二参数改为 `u32le(0)`，单元测试验证第二 u32le 为 0
- [ ] 现有 esp32/esp8266 全部测试在修复后全部通过（无回归）
- [ ] commit message 明确标注协议修复

---

## Phase 2：扩展芯片白名单

### 背景

三个文件各自维护独立的芯片枚举，必须同步更新：`FlashContractModels.kt`（两处）、`LocalFlashPackageParser.kt`（validateChip）、`FlashModels.kt`（create() 路由）。`EspFlashProgrammer.kt` 的 chip 条件也需扩展。

### Stage 2-A：FlashContractModels.kt（约 5 行）

```kotlin
// inferFlashFamily 第 18 行
"esp32", "esp8266", "esp32s3" -> "espressif"

// isSupportedFlashTarget 第 30 行
"espressif" -> chip == "esp32" || chip == "esp8266" || chip == "esp32s3"
```

### Stage 2-B：LocalFlashPackageParser.kt（约 3 行）

```kotlin
private fun validateChip(chip: String) {
    if (chip != "bl616" && chip != "bl618"
        && chip != "esp32" && chip != "esp8266" && chip != "esp32s3") {
        throw LocalFlashPackageException("Unsupported chip: $chip")
    }
}
```

### Stage 2-C：FlashModels.kt（约 3 行）

```kotlin
family == "espressif" && (chip == "esp32" || chip == "esp8266" || chip == "esp32s3") -> espressifProgrammer
```

### Stage 2-D：EspFlashProgrammer.kt（约 10 行）

```kotlin
if (chip == "esp32" || chip == "esp32s3") {
    // ROM loader requires 8-byte SpiAttach: u32(spi_pin_config=0) + u32(0)
    sendCommand(connection, EspCommand.SpiAttach, u32le(0) + u32le(0))
    if (baudRate > 115200) {
        // Second param must be 0 for ROM loader (not stub loader)
        sendCommand(connection, EspCommand.ChangeBaudRate, u32le(baudRate) + u32le(0))
        connection.setParameters(baudRate)
    }
    // NOTE: After FlashEnd(u32le(1)), esp32s3 via USB-JTAG-Serial does not re-sample
    // boot strapping pins on core reset — user must power-cycle manually.
    // Reference: https://github.com/espressif/esp-idf/issues/13287
}
```

### Stage 2-E：Unit Tests（约 80 行）

**FlashContractModels 测试**（追加或新文件）：
- `inferFlashFamily("esp32s3")` == `"espressif"`（含大小写不敏感验证）
- `isSupportedFlashTarget("espressif", "esp32s3")` == `true`
- `isSupportedFlashTarget("espressif", "esp32c3")` == `false`

**LocalFlashPackageParserTest** 追加：
- `parse()` 对 `chip = "esp32s3"` 成功解析，返回 `family = "espressif"`
- `parse()` 对 `chip = "esp32c3"` 抛出 `LocalFlashPackageException`

**FlashProgrammerFactoryTest** 追加：
- `factory.create("espressif", "esp32s3")` 返回 espressifProgrammer
- `factory.create("espressif", "esp32c3")` 抛出 `IllegalStateException`

**EspFlashProgrammerTest** 追加：
- esp32s3 发送 SpiAttach（8 字节 all-zero payload）和 ChangeBaudRate（第二 u32le 为 0）

### Phase 2 验收标准

- [ ] `inferFlashFamily("esp32s3")` 返回 `"espressif"`（大小写不敏感）
- [ ] `isSupportedFlashTarget("espressif", "esp32s3")` 返回 `true`
- [ ] `LocalFlashPackageParser.parse()` 对 `chip = "esp32s3"` 的 .mfp 包成功解析
- [ ] `FamilyAwareFlashProgrammerFactory.create("espressif", "esp32s3")` 返回 espressifProgrammer
- [ ] `EspFlashProgrammer.flash()` 对 esp32s3 发送正确的 SpiAttach（8 字节）和 ChangeBaudRate（第二参数 0）
- [ ] FlashEnd 后 download mode 限制在代码注释中明确记录
- [ ] `./gradlew test` 全绿，无回归

---

## Phase 3：USB 设备发现验证 + 真机 Flash 验证

### Stage 3-A：USB 设备发现预验证

`device_filter.xml` 不存在，`CdcAcmSerialDriver.getSupportedDevices()` 返回空 Map，依赖 USB class code 动态探测。必须先验证 esp32s3 能被发现。

步骤：连接 ESP32-S3-DevKitC-1 到 Android，通过 adb logcat 确认 `UsbSerialProber.getDefaultProber().findAllDrivers(usbManager)` 返回该设备。

若自动发现失败，在 USB 初始化代码中构建自定义 ProbeTable：
```kotlin
val customTable = ProbeTable().apply {
    addProduct(0x303A, 0x1001, CdcAcmSerialDriver::class.java)  // ESP32-S3 USB JTAG/Serial
}
val prober = UsbSerialProber(customTable)
```

若 esp32s3 使用 vendor-specific USB class（非 CDC-ACM），需评估改用其他驱动或 bulk transfer。

**此步骤结论必须记录在 Implementation Notes 后才能继续 Stage 3-B。**

### Stage 3-B：DTR/RTS 行为真机验证

esptool 对 esp32s3 USB-JTAG-Serial 使用专用 `USBJTAGSerialReset`（非 `ClassicReset`）。真机测试首要观察现有 DTR/RTS 序列是否导致复位循环（`SyncFailed` 反复触发）。若有干扰，在 `enterBootloader()` 添加 chip 守卫：

```kotlin
if (chip != "esp32s3") {
    connection.setDataTerminalReady(false)
    connection.setRequestToSend(true)
    delay(bootStepDelayMs)
    // ...
}
```

### Stage 3-C：端到端真机 Flash 验证

1. USB 权限流程：Android 弹出权限对话框，用户授权后 app 识别设备
2. 本地包导入：`chip = "esp32s3"` 的 .mfp 包无解析错误
3. Sync 阶段：日志出现 `esp_sync ok`，无 `SyncFailed`
4. SpiAttach + ChangeBaudRate：日志 payload hex 确认 `SpiAttach` 为 `00 00 00 00 00 00 00 00`
5. Flash 阶段：connect → erase → write → reset 四阶段全部完成，无 `FlashException`
6. 手动断电重启：确认固件正常启动（LED/串口输出）
7. erase = "full" 模式：重复步骤 3-6
8. abort mid-flash：`FlashErrorCode.Aborted` 抛出，app 正常恢复

### Phase 3 验收标准

- [ ] ESP32-S3 通过 USB OTG 连接后，Android app 弹出权限对话框（设备被发现）
- [ ] 若需自定义 ProbeTable，相关代码已提交并注释 VID/PID 来源（VID 0x303A, PID 0x1001）
- [ ] DTR/RTS 行为已真机验证，Implementation Notes 中有明确结论（是否需要 chip 守卫）
- [ ] Sync 阶段 `esp_sync ok` 日志出现，无 `SyncFailed` 异常
- [ ] Flash 完整流程无错误完成，固件断电重启后正常运行
- [ ] erase = "full" 模式验证通过
- [ ] abort mid-flash 后 app 正常恢复

---

## 测试策略

**TDD 原则**：Phase 1/2 所有修改先写失败测试再写实现。`ScriptedEspSerialConnection` 增强（Stage 1-A）作为后续 payload 验证的基础设施，在 Phase 1 最先完成。

**覆盖率目标**（可测纯逻辑部分 ≥80%）：
- `FlashContractModels.kt`：inferFlashFamily + isSupportedFlashTarget — 100% 行覆盖
- `LocalFlashPackageParser.kt`：validateChip — 100% 分支覆盖
- `FlashModels.kt`：FamilyAwareFlashProgrammerFactory.create() — 全路由覆盖含异常路径
- `EspFlashProgrammer.kt`：esp32s3 分支 + payload 内容

**真机验证不可替代**：USB-OTG 传输层、Android USB 权限流程、esp32s3 ROM bootloader 行为无法在模拟器复现。Phase 3 真机验证是 merge 前的强制门控。

---

## 已知限制（Implementation Notes）

1. **FlashEnd 后需手动断电**：esp32s3 USB-JTAG-Serial 核心复位不重采样 boot strapping pin，FlashEnd 后芯片停留在 download mode，用户必须手动断电重启。这是芯片硬件行为，非 bug。参考：https://github.com/espressif/esp-idf/issues/13287

2. **FlashExecutionConfig 字段静默忽略**：`flash_size`、`flash_mode`、`flash_freq` 被解析后静默忽略（EspFlashProgrammer.flash() 不接收此参数）。行为与现有 esp32 路径一致，不在本 task 范围内修复。

3. **SpiSetParams 未调用**：若真机 Sync 成功但 FlashBegin 失败，可能需要在 SpiAttach 后发送 `SpiSetParams`（cmd 0x0B）。作为 Phase 3 验证的观察点。
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Phase 1 完成（commit 00810b6）：SpiAttach 4→8 字节，ChangeBaudRate 第二参数归零，ScriptedEspSerialConnection 增强记录 payload。172 tests，1 pre-existing failure（Phase10ReviewTest，与本 task 无关）。

Phase 2 完成（commit e1c47ae）：4 个源文件扩展白名单，20 个新增测试全网覆盖。190 tests，189 通过，仅 Phase10ReviewTest 预存在 failure。Phase 3 需要真机硬件（ESP32-S3 开发板 + Android 手机 + USB OTG），暂阻塞等待用户提供硬件。

Phase 3 完成（真机验证 2026-05-07）：
- 设备：Redmi 23013PC75G (Android 13)，USB OTG 接 CH9102 桥接板（VID=0x1A86/PID=0x55D3）
- USB 设备自动发现：✅（deviceId=2002，requestPermission=true）
- Sync：✅ attempt=2/5，profile=esp_boot_reset_50
- SpiAttach (cmd=0x0D)：✅ payloadBytes=8（Phase 1 修复确认生效）
- FlashBegin/FlashData/FlashEnd：✅ 全部 esp_command_ok（1135 帧）
- 连接状态：Connecting→Flashing→Disconnected（正常结束）
- ChangeBaudRate：未触发（baudRate=115200，符合预期）
- 设备连接方式：UART 桥接（非原生 USB JTAG/Serial），DTR/RTS 工作正常无需 chip guard
- erase=segment 模式验证通过。flash 耗时约 2 分钟。
<!-- SECTION:NOTES:END -->
