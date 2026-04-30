# Proposal: 浏览器端 ESP32 / ESP8266 Flash 支持

**状态：** Draft  
**日期：** 2026-04-26  
**范围：** `server/projects.py`、`server/http_handlers.py`、`frontend/flash-runtime.ts`、`frontend/flash-controller.ts`、`frontend/view-model.ts`、`frontend/types.ts`、`server/static/`  
**相关代码：** `server/projects.py`、`server/http_handlers.py`、`server/app.py`、`frontend/flash-runtime.ts`、`frontend/flash-controller.ts`、`frontend/types.ts`、`frontend/view-model.ts`  
**相关文档：** `docs/server-api.md`、`docs/proposals/browser-local-flash.md`、`docs/proposals/serial-tunnel.md`、`docs/proposals/proposal-flash-project-selection.md`、`docs/proposals/proposal-flash-prog-cfg-project-discovery.md`

---

## 背景

MOTTY 当前浏览器端 flash 功能只支持 Bouffalo BL616/BL618 芯片，依赖 `server/static/bflbtool.js` 实现的 Bouffalo eFlash Loader 协议。ESP32 在 tunnel 模式下已可用（通过 PTY 透传，`esptool.py` 连接 `ttyV0` 烧录成功），但浏览器端 flash 对 ESP32 和 ESP8266 完全不可用。

当前限制分布在多个层面：

### 1. 后端芯片白名单硬编码

`server/projects.py:16` 定义了 `SUPPORTED_CHIPS = ("bl616", "bl618")`，所有芯片推导、flash_para 查找、API 参数校验都绑定此列表：

- `_infer_chip_from_paths()` 仅在此列表中匹配芯片名
- `_expand_flash_prog_candidates()` 的 `$(CHIPNAME)` 替换仅迭代此列表
- `find_flash_para()` 仅探测 `bl616`/`bl618` 的 SDK 路径
- `handle_flash_para()` 仅接受 `bl616`/`bl618` 作为有效 chip 参数
- `assess_project_package()` 要求所有芯片类型都存在对应的 `flash_para.bin`

### 2. ESP-IDF 项目显式跳过

`server/projects.py:378-381` 对 `build/flasher_args.json` (ESP-IDF 标准产物) 的处理是打印 warning 并返回 `None`，即跳过整个项目。

```python
flasher_args = root / "build" / "flasher_args.json"
if flasher_args.exists():
    print(f"[warn] {root}: flasher_args.json (ESP-IDF) 暂不支持，跳过", flush=True)
    return None
```

### 3. Arduino 项目无结构化发现

ESP32 Arduino 编译产物在 `build/esp32-generic/` 下，包含 `bootloader.bin`、`partitions.bin`、`boot_app0.bin`、以及应用固件。当前 `discover_project()` 的 fallback 扫描路径是 `build/*.bin`（非递归），可能抓不到嵌套在 `build/esp32-generic/` 下的文件；即使抓到，也会因为 `addr` 为 `null` 而被前端判定为不可烧录。

### 4. flash_para.bin 强制必需

`assess_project_package()` 要求所有芯片都存在 `flash_para.bin`，ESP32/ESP8266 不需要此文件。`build_project_package_archive()` 也强制包含 `flash_para.bin` 到 ZIP 中。

前端的 `downloadFirmwareAssets()` 和 `loadFirmwareBundleFromZip()` 同样强制要求 `flash_para.bin` 存在。

### 5. 前端 flash job 创建硬绑定 bflbtool.js

`flash-runtime.ts:243-251` 的 `ensureBflbFlashJob()` 硬编码了 `bflbtool.js` 的动态导入路径和 `BflbFlashJob` 构造函数：

```typescript
export async function ensureBflbFlashJob(
  importer: FlashImporter = (specifier) => import(specifier),
): Promise<FlashJobConstructor> {
  if (cachedFlashJob === null) {
    const module = await importer(`/bflbtool.js?v=${Date.now()}`);
    cachedFlashJob = module.BflbFlashJob;
  }
  return cachedFlashJob;
}
```

`flash-controller.ts:52` 直接调用 `ensureBflbFlashJob()`，然后 `createFlashJob()` 用 `BflbFlashJob` 构造 `FlashJobLike`。整个烧录执行路径从 flash library 加载到 job 创建都是针对 BL616/BL618 的。

### 6. 前端可烧录性判定仅接受 bl616/bl618

`view-model.ts:73` 的 `deriveProjectFlashability()` 只判定 `bl616`/`bl618` 为可烧录芯片：

```typescript
const supportsChip = project.chip === 'bl616' || project.chip === 'bl618';
```

### 7. 烧录协议根本不同

BL616/BL618 使用 Bouffalo 私有 eFlash Loader 协议（握手、efuse 操作、flash_para 注入、分段写），而 ESP32/ESP8266 使用 Espressif ROM bootloader 协议（SLIP 帧封装 + ESP 命令集 start_flash / mem_begin / mem_data / mem_end / change_baud）。两者在协议层面没有任何复用空间。

### 8. 硬件参数差异

| | BL616/BL618 | ESP32 | ESP8266 |
|---|---|---|---|
| 处理器 | RISC-V | Xtensa LX6 | Xtensa LX106 |
| Flash 协议 | eFlash Loader | ROM bootloader + SLIP | ROM bootloader + SLIP |
| 默认波特率 | 2000000 | 115200 | 115200 |
| flash_para.bin | 必需 | 不需要 | 不需要 |
| 分区结构 | boot2@0x0, partition@0xE000, FW@var | 多分区 (bootloader@0x1000, partitions@0x8000, app@0x10000) | 类似 ESP32 但地址不同 |

---

## 目标

1. 后端新增 `esp32` 和 `esp8266` 芯片类型支持，扩展 `SUPPORTED_CHIPS`。
2. 实现 ESP-IDF 项目发现：解析 `build/flasher_args.json` 将 ESP-IDF 编译产物映射为 MOTTY 标准项目结构。
3. 让 `flash_para.bin` 变为芯片相关的可选资源，ESP32/ESP8266 不强制要求。
4. 前端支持动态 flash library 加载，根据芯片类型选择 `bflbtool.js` 或 `esptool-js`。
5. 集成 `esptool-js`（https://github.com/espressif/esptool-js），提供与 `bflbtool.js` 对等的浏览器 flash 能力。
6. 保持 tunnel 模式对 ESP32/ESP8266 的兼容性不受影响。

非目标：

- 不修改 `Bl616SyncProxy`（仅 tunnel 模式使用，与浏览器 flash 无关）。
- 不实现 ESP32/ESP8266 的 `flash_prog_cfg.ini` 解析（ESP 生态不使用此配置格式）。
- 不在本次范围内支持 ESP32-S2/S3/C3/C6 等衍生芯片（但设计应预留扩展空间）。
- 不修改 tunnel 模式的任何行为。
- 不改变现有 BL616/BL618 的烧录体验。

---

## 方案设计

## 1. 后端 SUPPORTED_CHIPS 扩展

### 1.1 芯片定义

`server/projects.py:16` 从：

```python
SUPPORTED_CHIPS = ("bl616", "bl618")
```

扩展为：

```python
SUPPORTED_CHIPS = ("bl616", "bl618", "esp32", "esp8266")
```

同时引入芯片元数据映射，描述每种芯片的 flash 参数特征：

```python
CHIP_META = {
    "bl616": {"flash_para_required": True, "default_baud": 2000000, "family": "bouffalo"},
    "bl618": {"flash_para_required": True, "default_baud": 2000000, "family": "bouffalo"},
    "esp32":  {"flash_para_required": False, "default_baud": 115200, "family": "espressif"},
    "esp8266":{"flash_para_required": False, "default_baud": 115200, "family": "espressif"},
}
```

理由：
- `flash_para_required` 控制 `assess_project_package()` 和 API 行为
- `default_baud` 作为项目发现时的默认波特率
- `family` 用于前端 flash library 选择

### 1.2 flash_para.bin 可选化

`assess_project_package()` 当前对所有芯片强制要求 `flash_para.bin`。修改为仅对 `flash_para_required=True` 的芯片强制要求：

```python
def assess_project_package(root, firmware_list, chip, flash_para_paths=None):
    chip_meta = CHIP_META.get(chip)
    if chip_meta and chip_meta["flash_para_required"]:
        flash_para = (flash_para_paths or {}).get(chip)
        if flash_para is None:
            return False, f"缺少当前芯片的 flash_para.bin（chip={chip}）"
    # ... 后续文件校验不变
```

`build_project_package_archive()` 同样仅在芯片需要 `flash_para.bin` 时包含此文件。注意该函数在 `server/projects.py:305-307` 还有一个前置 guard：`if not flash_para_abs: raise ValueError(...)`，这也需要修改为仅对 `flash_para_required=True` 的芯片生效。

### 1.3 handle_flash_para 芯片校验

`server/http_handlers.py:87` 的芯片白名单从 `("bl616", "bl618")` 扩展为接受所有 `SUPPORTED_CHIPS`，但对 `flash_para_required=False` 的芯片返回 `204 No Content`。

选择 `204 No Content` 的理由：`204` 属于 2xx 范围，`response.ok` 为 `true`，但 `response.arrayBuffer()` 返回空 buffer。前端需显式检查 `response.status === 204` 而非仅依赖 `response.ok`。这比 `404` 更精确——语义是"合法请求但该芯片不需要此资源"，前端不必报错。

### 1.4 find_flash_para 保持现状

`find_flash_para()` 仍仅探测 Bouffalo SDK 路径下的 `flash_para.bin`（`bl616`/`bl618`）。ESP32 不需要此文件，无需扩展 SDK 探测逻辑。

---

## 2. ESP-IDF flasher_args.json 项目发现

### 2.1 flasher_args.json 格式

ESP-IDF 编译产物 `<project>/build/flasher_args.json` 典型结构：

```json
{
  "extra_esptool_args": {
    "before": "default_reset",
    "after": "hard_reset",
    "flash_mode": "dio",
    "flash_size": "4MB"
  },
  "flash_files": {
    "bootloader/bootloader.bin": "0x1000",
    "partition_table/partition-table.bin": "0x8000",
    "boot_app0.bin": "0xe000",
    "app.bin": "0x10000"
  },
  "bootloader": {"offset": "0x1000", "file": "bootloader/bootloader.bin"},
  "app": {"offset": "0x10000", "file": "app.bin"},
  "partition_table": {"offset": "0x8000", "file": "partition_table/partition-table.bin"}
}
```

### 2.2 解析与映射

在 `discover_project()` 中，`flasher_args.json` 的处理从"跳过"改为"解析为项目投影"。优先级调整为：

1. `<root>/firmware.json`（不变）
2. `<root>/flash_prog_cfg.ini`（不变，BouffaloSDK）
3. `<root>/build/flasher_args.json`（**新增解析，ESP-IDF**）
4. `<root>/build/*.bin` fallback（不变）

实现一个新的发现函数 `_discover_espidf_project(root)`：

- 读取 `build/flasher_args.json`
- 提取 `flash_files` 中的每对 `{相对路径: 地址}`
- 文件名作为 `name`（可对常见文件做友好命名，如 `bootloader.bin` -> `Bootloader`）
- 相对路径作为 `file`（所有 flash_files 内的相对路径均以 `build/` 为基准，`_discover_espidf_project` 负责拼接为 `<root>/build/<relative>` 的绝对路径）
- 芯片类型从文件路径推导（`esp32`/`esp8266`），不可推导时回退至 `CHIP_META` 按 `family: "espressif"` 匹配默认 `esp32`
- `baud_rate` 采用 ESP 默认值 115200（`CHIP_META` 中的 `default_baud`）
- `erase` 模式默认为 `segment`
- **提取 `extra_esptool_args` 中的 `flash_size`、`flash_mode`、`flash_freq`** — 这三个参数是 `esptool-js` `writeFlash()` 的必要参数，需要存入 firmware.json payload（新增可选字段），前端透传给 `EspLoaderJob`

安全约束：
- 所有 `file` 路径必须以 `build/` 为根，不允许越出项目目录
- 路径必须实际存在
- `addr` 必须是合法十六进制地址

**多目标构建兼容**：ESP-IDF v5.x 支持 `idf.py set-target` 切换芯片，构建产物可能在 `build/esp32/` 而非 `build/` 下。`_discover_espidf_project()` 需要先检测 `flasher_args.json` 所在的实际目录（通常是 `build/` 或 `build/<target>/`），以该目录为基准解析所有相对路径。对不支持的变体，保守跳过并打印 warning。

### 2.3 Arduino 项目兼容

ESP32 Arduino 编译产物在 `build/esp32-generic/` 下的 `.bin` 文件，虽然 Arduino IDE/CLI 不生成 `flasher_args.json`，但如果用户手动创建 `firmware.json` 指向这些文件，当前的 `firmware.json` 发现路径即可覆盖。

推荐在文档中给出 Arduino 项目的 `firmware.json` 模板，不要求自动解析：

```json
{
  "chip": "esp32",
  "name": "my-arduino-project",
  "erase": "segment",
  "baud_rate": 115200,
  "firmware": [
    {"name": "Bootloader", "file": "build/esp32-generic/bootloader.bin", "addr": "0x1000"},
    {"name": "Partitions",  "file": "build/esp32-generic/partitions.bin",  "addr": "0x8000"},
    {"name": "Boot App",    "file": "build/esp32-generic/boot_app0.bin",   "addr": "0xe000"},
    {"name": "Application", "file": "build/esp32-generic/app.bin",         "addr": "0x10000"}
  ]
}
```

对于 `build/*.bin` fallback 扫描，建议扩展 glob 为 `build/**/*.bin`（递归），让 Arduino 嵌套结构的产物至少出现在项目列表中，即使地址未知。

### 2.4 API 对外契约

`/api/projects` 响应结构基本不变。`chip` 字段取值为 `"esp32"` 或 `"esp8266"`，`baud_rate` 为 115200。响应新增 `family` 字段（由 `CHIP_META[chip].family` 提供，取值如 `"espressif"` 或 `"bouffalo"`），前端以 `family` 为单一真相源选择 flash library，而非自行重复芯片到 family 的映射。此设计避免后端和前端的芯片族映射逻辑分散维护。

---

## 3. 前端 flash library 动态加载

### 3.1 当前硬编码问题

`flash-runtime.ts` 的 `ensureBflbFlashJob()` 和 `createFlashJob()` 都硬绑定 `BflbFlashJob`。`flash-controller.ts` 的 `runFlash()` 直接调用 `ensureBflbFlashJob()`。

### 3.2 动态加载方案

引入 flash library 注册表，按芯片 `family` 映射。`family` 由后端 `/api/projects` 返回（`CHIP_META[chip].family` 加入 API 响应），前端不自行重复芯片到 family 的映射逻辑：

```typescript
const FLASH_LIBRARY_REGISTRY: Record<string, {
  modulePath: string;
  constructorKey: string;
}> = {
  bouffalo: {
    modulePath: '/bflbtool.js',
    constructorKey: 'BflbFlashJob',
  },
  espressif: {
    modulePath: '/esptool-js-bundle.js',
    constructorKey: 'EspLoaderJob',
  },
};
```

新增 `ensureFlashJobForChip(family: string)` 函数：

1. 通过 `family` 查找注册表条目
2. 动态导入对应 module
3. 按 `constructorKey` 提取构造函数
4. 缓存已加载的 FlashJobConstructor（Map<family, FlashJobConstructor>）

`flash-controller.ts` 的 `runFlash()` 改为调用 `ensureFlashJobForChip(project.family)` 替代当前硬编码的 `ensureBflbFlashJob()`。

**`FlashImporter` 类型泛化**：当前 `frontend/flash-runtime.ts:5` 的 `FlashImporter` 类型硬编码返回 `{ BflbFlashJob }`：

```typescript
// 旧类型
type FlashImporter = (specifier: string) => Promise<{ BflbFlashJob: FlashJobConstructor }>;

// 新类型 — 泛化为通用模块导入
type FlashImporter = (specifier: string) => Promise<Record<string, unknown>>;
```

`ensureFlashJobForChip` 通过运行时 key-lookup（`module[constructorKey]`）提取构造函数，而非编译时类型属性访问。动态导入绕过 TypeScript 编译时类型检查，这是已知的类型擦除边界。

### 3.3 FlashJobOptions 接口调整

当前 `FlashJobOptions` 中 `flashPara` 为必填（`frontend/types.ts:116`）：

```typescript
export interface FlashJobOptions {
  firmware: DownloadedSegment[];
  flashPara: Uint8Array;     // 必填
  bootBaudRate: number;
  flashBaudRate: number;
  eraseMode: string;
  chunkSize: number;
  sync: FlashSyncConfig;
  timeouts: FlashTimeoutConfig;
  retries: FlashRetryConfig;
  serial: FlashSerialConfig;
}
```

仅将 `flashPara` 改为可选，并新增 ESP 芯片所需的 flash 配置字段（其余字段不变）：

```typescript
export interface FlashJobOptions {
  firmware: DownloadedSegment[];
  flashPara?: Uint8Array;    // 改为可选，仅 Bouffalo 芯片需要
  bootBaudRate: number;      // 不变
  flashBaudRate: number;     // 不变
  eraseMode: string;         // 不变
  chunkSize: number;         // 不变
  sync: FlashSyncConfig;     // 不变
  timeouts: FlashTimeoutConfig; // 不变
  retries: FlashRetryConfig; // 不变
  serial: FlashSerialConfig; // 不变
  // ESP 芯片 flash 配置（新增可选字段，仅 esptool-js 路径使用）
  flashSize?: string;        // 如 "4MB", "keep"
  flashMode?: string;        // 如 "dio", "qio", "keep"
  flashFreq?: string;        // 如 "40m", "80m", "keep"
}
```

这三个 ESP 配置字段来源于 `flasher_args.json` 的 `extra_esptool_args`，由 `_discover_espidf_project()` 解析并存入 firmware.json payload。前端从项目 payload 中提取并传入 `EspLoaderJob`。默认值均为 `"keep"`（由 esptool-js 内部检测当前 flash 参数）。

### 3.4 DownloadedFirmware 接口调整

同样将 `flashPara` 改为可选：

```typescript
export interface DownloadedFirmware {
  segments: DownloadedSegment[];
  flashPara?: Uint8Array;
}
```

### 3.5 downloadFirmwareAssets 可选化 flash_para 下载

当前 `flash-runtime.ts:41-46` 无条件下载 `flash_para.bin`。修改为根据 `family` 决定是否下载（`family` 由后端 API 返回）：

```typescript
const FLASH_PARA_REQUIRED_FAMILIES = ['bouffalo'];
if (FLASH_PARA_REQUIRED_FAMILIES.includes(project.family)) {
  const flashParaResponse = await fetchImpl(`/sdk/flash_para/${project.chip}`);
  if (!flashParaResponse.ok) {
    throw new Error('flash_para.bin 不可用（服务端需要 --sdk 参数）');
  }
  const flashPara = new Uint8Array(await flashParaResponse.arrayBuffer());
  // ...
}
```

`espressif` family 芯片不进入此分支，因此不会触发 `GET /sdk/flash_para/esp32` 请求（避免收到 204 响应的处理）。

同理，`loadFirmwareBundleFromZip()` 中对 `flash_para.bin` 的强制要求改为按 `family` 判断：先解析 `firmware.json` 中的 `chip` 字段，查表确定 `family`，仅 `bouffalo` family 强制要求 `flash_para.bin` 存在。

---

## 4. esptool-js 集成方案

### 4.1 esptool-js 概况

`esptool-js` 是 Espressif 官方维护的浏览器端 ESP ROM bootloader 协议实现，支持：
- ESP32、ESP32-S2、ESP32-S3、ESP32-C3、ESP32-C6、ESP8266
- ROM bootloader 协议（SLIP 帧封装 + ESP 命令集）
- 自动芯片检测（通过 ROM 应答）
- 分区写入、flash 参数配置、SHA256 校验
- WebSerial API 集成

### 4.2 交付形式

`esptool-js` 需要以预构建的 ES module bundle 形式部署到 `server/static/` 下。当前 `bflbtool.js` 是手维护的单文件，`esptool-js` 建议采用类似方式：从 `esptool-js` 源码打包为单文件 `esptool-js-bundle.js`，放置到 `server/static/` 目录。

### 4.3 封装接口

`esptool-js` 的实际 API 与 `BflbFlashJob` 显著不同。需要在打包层提供 `EspLoaderJob` 适配器，适配现有的 `FlashJobConstructor` 接口：

```typescript
class EspLoaderJob extends EventTarget implements FlashJobLike {
  constructor(port: SerialPortLike, options: FlashJobOptions);
  run(): Promise<FlashResult>;
  abort(): void;
}
```

`EspLoaderJob.run()` 内部生命周期（基于 esptool-js 实际 API）：

1. `transport = new Transport(port, false)` — 包装 SerialPort（第二个参数为 SLIP tracing 开关，生产环境为 `false`）
2. `await transport.connect(bootBaudRate)` — 打开端口并设置初始握手波特率
3. `transport.readLoop()` — 启动后台 SLIP 帧读取循环
4. `esploader = new ESPLoader({ transport, baudrate: bootBaudRate, terminal, ... })` — 创建 ESPLoader 实例，`terminal` 对象（`{ clean, writeLine, write }`）桥接到 `log` CustomEvent
5. `await esploader.main()` — 连接芯片 + 自动检测 chip_id + 上传 stub loader + 切换波特率 + 读取 flash ID
6. `await esploader.writeFlash({ fileArray, flashSize, flashMode, flashFreq, eraseAll, compress: true, reportProgress, calculateMD5Hash })` — 写入所有固件 segment，`reportProgress` 回调桥接到 `progress` CustomEvent
7. `await esploader.after(resetMode)` — 重置设备（默认 `"hard_reset"`，若 `--before no_reset --after no_reset` 场景则为 `"no_reset"`）
8. `await transport.disconnect()` — 关闭端口和读循环
9. `transport.waitForUnlock()` — 等待端口锁释放

**参数映射**：

| FlashJobOptions 字段 | esptool-js 参数 | 映射逻辑 |
|---|---|---|
| `bootBaudRate` | `ESPLoader.baudrate` + `transport.connect(baud)` | 初始握手波特率；stub loader 上传后 esptool-js 自动切换至更高速率（ESP32 可达 921600） |
| `eraseMode: "full"` | `writeFlash({ eraseAll: true })` | |
| `eraseMode: "segment"` | `writeFlash({ eraseAll: false })` | 默认值 |
| `flashSize` | `writeFlash({ flashSize })` | `"keep"` 或从 `flasher_args.json` 提取 |
| `flashMode` | `writeFlash({ flashMode })` | `"keep"` 或从 `flasher_args.json` 提取 |
| `flashFreq` | `writeFlash({ flashFreq })` | `"keep"` 或从 `flasher_args.json` 提取 |
| `flashPara` | 不使用 | ESP 的 SPI flash 参数内嵌在 bootloader 固件中 |

**MD5 校验与 `sha256Match` 的命名对齐**：`esptool-js` 的 `writeFlash` 通过 `calculateMD5Hash` 回调做 MD5 校验（非 SHA-256），而 `FlashResult` 的字段名是 `sha256Match`。由于 `MD5` 实现在浏览器原生 `crypto.subtle` 中不可用，`EspLoaderJob` 有两条路径：
- **方案 A**：引入 `crypto-js` 做 MD5（约 10KB），`sha256Match` 字段实际表示 MD5 匹配结果
- **方案 B**：不传 `calculateMD5Hash` 回调，跳过校验，`sha256Match` 返回 `null`

推荐方案 B（跳过 MD5 校验）。ESP32 ROM bootloader 在写入每个 block 后会返回校验响应，传输层已有完整性保证。方案 A 增大了打包体积且语义混淆更严重。后续可将 `FlashResult.sha256Match` 重命名为 `hashMatch`，但不在本次范围内（向后兼容考虑）。

**`setSignals` 类型边界**：`esptool-js` 的 `Transport` 内部调用 `port.setSignals({ dataTerminalReady, requestToSend })` 用于 DTR/RTS toggling 以进入 bootloader 模式。当前 `SerialPortLike` 接口（`frontend/serial-runtime.ts:15-21`）未包含 `setSignals` 方法。运行时实际传入的是真实的 Web Serial `SerialPort` 对象（具有 `setSignals`），但 TypeScript 编译时不可见。由于 `esptool-js-bundle.js` 是动态加载（`import()` 绕过 `tsc` 类型检查），这属于已知的类型擦除边界，无需修改 `SerialPortLike` 接口。

**`setDeviceLostCallback` 断连处理**：`Transport` 提供 `setDeviceLostCallback()`，`EspLoaderJob` 应绑定此回调，在 USB 断连时通过 `log` event 报告并终止 flash。

### 4.4 交付形式与模块加载

`esptool-js` 的 npm 包名为 `esptool-js`，CDN 路径为 `https://unpkg.com/esptool-js/lib/index.js`。需要以单文件 ES module bundle 形式部署到 `server/static/esptool-js-bundle.js`。

打包方式：
1. 使用 `esbuild` 或 `rollup` 将 `esptool-js` 及内嵌的 stub loader 二进制资源打包为单个 ESM 文件
2. 使用固定版本号（如 `esptool-js@1.6.0`），手维护打包产物（与 `bflbtool.js` 维护方式一致）
3. `EspLoaderJob` 适配器也打包进此 bundle，对外仅暴露 `EspLoaderJob` export

服务端新增路由 `GET /esptool-js-bundle.js` 返回 `server/static/esptool-js-bundle.js`：

- 参考 `handle_bflbtool_js()` 的实现模式
- 静态响应，带 no-cache 头（`Cache-Control: no-cache`）
- 预期文件大小 200–500 KB（含 esptool-js 核心 + stub loader 二进制 + Transport + ESPLoader）

`docs/server-api.md` 新增此端点文档。

---

## 5. 前端可烧录性判定扩展

`view-model.ts:73` 的 `deriveProjectFlashability()` 中芯片支持判定从：

```typescript
const supportsChip = project.chip === 'bl616' || project.chip === 'bl618';
```

扩展为包含 ESP 芯片，改用基于 family 的判定或直接使用 `SUPPORTED_CHIPS` 数组：

```typescript
const SUPPORTED_FLASH_CHIPS = ['bl616', 'bl618', 'esp32', 'esp8266'];
const supportsChip = SUPPORTED_FLASH_CHIPS.includes(project.chip);
```

---

## 6. ZIP 下载包兼容性

`loadFirmwareBundleFromZip()` 当前要求 ZIP 包必须包含 `flash_para.bin`。需要改为：仅当芯片需要 `flash_para.bin` 时校验此文件存在。

实现方式：
1. 先解析 `firmware.json` 中的 `chip` 字段
2. 根据 chip 判断是否需要 `flash_para.bin`
3. 仅 bouffalo family 时强制要求 `flash_para.bin` 存在

---

## 7. bflbtool.js 协议差异

`Bl616SyncProxy` (`server/bl616_proxy.py`) 仅用于 tunnel 模式，处理 BL616 的 `0x55` 同步字节时序问题。它不影响浏览器端 flash。ESP32/ESP8266 在 tunnel 模式下使用 `esptool.py` 时不需要此类代理。本次变更不需要修改 `Bl616SyncProxy`。

---

## 权衡分析

### 方案 A：要求 ESP32 用户仅使用 tunnel 模式

优点：
- 无需任何代码变更
- 风险为零

缺点：
- tunnel 模式的互联网延迟问题同样适用于 ESP32（133-348 秒）
- 与"浏览器本地 flash"的产品方向矛盾
- ESP32 用户无法享受本地 USB 烧录的速度优势

结论：不采用。这等于放弃 ESP32 的浏览器 flash。

### 方案 B：引入 esptool-js，完整实现本 proposal

优点：
- ESP32/ESP8266 获得浏览器端本地 flash 能力
- 设计预留扩展空间（ESP32-S2/S3/C3 等）
- 服务端芯片模型从"硬编码 Bouffalo"升级为"芯片族注册"
- flash_para.bin 可选化也惠及未来的非 Bouffalo 芯片
- 前端 flash library 动态加载为多协议共存提供架构基础

缺点：
- 需要集成和维护 esptool-js 打包产物
- 需要实现 EspLoaderJob 适配层
- `flasher_args.json` 解析需要覆盖各种 ESP-IDF 变体
- 增加 `SUPPORTED_CHIPS` 维护负担

结论：推荐采用。这是唯一能让 ESP32 在浏览器端 flash 的路径。

### 方案 C：将 esptool-js 集成到 bflbtool.js 内部

优点：
- 前端 flash-runtime 不需要动态加载逻辑

缺点：
- 违反单一职责，让 Bouffalo 协议实现文件混杂 Espressif 逻辑
- `bflbtool.js` 文件膨胀
- 后续新增芯片族时仍需继续扩展同一文件

结论：不采用。芯片族隔离是更可持续的架构。

---

## 风险

### 1. esptool-js 打包与维护

`esptool-js` 是外部依赖，需要确定版本、打包方式和更新策略。建议在首次实现时确定一个稳定版本并手维护打包文件（类似 `bflbtool.js` 的维护方式）。

### 2. ESP ROM bootloader 时序要求

ESP8266 和 ESP32 的 ROM bootloader 对 DTR/RTS toggling 时序有严格要求（进入 download mode）。`esptool-js` 内部通过 `port.setSignals()` 处理这些时序，但如果板子的 USB-UART 芯片的 DTR/RTS 控制不够精确，可能无法自动进入 bootloader 模式。

应对方式：
- 前端提供手动进入 bootloader 模式的指引（用户手动按键）
- 标注 `--before no_reset --after no_reset` 等价行为（MOTTY 当前已验证 tunnel 模式下生效）

### 3. flasher_args.json 格式变体

不同 ESP-IDF 版本或分支可能产生不同格式的 `flasher_args.json`。需要以当前 ESP-IDF v5.x 的稳定格式为主，对不支持的变体保持保守跳过（打印 warning）。

### 4. ZIP 下载包的向后兼容性

修改 `flash_para.bin` 为可选后，BL616/BL618 现有 ZIP 包格式不变。但 `loadFirmwareBundleFromZip()` 的逻辑变更可能影响现有本地 ZIP 加载。

应对方式：
- 在 `firmware.json` 中显式声明 `chip`
- `flash_para.bin` 缺失时仅在 chip 需要它时报错
- 为 ZIP 包加载补充芯片感知的单元测试

### 5. Android Chrome 的 WebSerial 限制

此问题对 ESP32 和 BL616 同样存在。ESP32 在 Android Chrome 稳定版（截至 2026-04-15 验证）同样无法通过 WebSerial 连接 USB OTG 设备。此风险与 ESP32 支持本身无关，但应在文档中说明。

### 6. parser 复杂度

`_discover_espidf_project()` 需要正确处理路径相对性（`flasher_args.json` 内路径相对于 `build/` 目录）。若 ESP-IDF 未来的多目标构建（`build/esp32/`、`build/esp32s3/`）产生嵌套结构，当前解析逻辑可能需要调整。

### 7. Stub loader 二进制依赖

`esptool-js` 内部上传 "stub loader" 二进制到 ESP 芯片 RAM 以加速 flash 操作。此二进制内嵌在 esptool-js bundle 中。打包时需确保 stub loader 的二进制资源（Base64 或 Uint8Array 字面量）正确包含在 bundle 内，否则 `esploader.main()` 会失败。

### 8. ESP8266 波特率限制

ESP8266 ROM bootloader 不支持 `change_baud` 命令。esptool-js 检测到 ESP8266 后自动保持在 115200。这意味着 ESP8266 全量 4MB flash 耗时约 5-10 分钟，显著长于 ESP32（stub loader 可升至 921600 baud）。前端应在 UI 中反映此差异（flash 耗时预估）。

### 9. flash_para 服务端 guard 修改遗漏

`build_project_package_archive()` 在 `server/projects.py:305-307` 有前置 guard `if not flash_para_abs: raise ValueError(...)`。如果 ESP32 项目没有 `flash_para_abs`（因不需要 `flash_para.bin`），此 guard 会直接崩溃。必须在修改 `build_project_package_archive` 时同时修改此 guard。

### 10. firmware.json 文件路径解析（fallback 依赖）

对于 ESP-IDF 项目的嵌套路径（如 `build/bootloader/bootloader.bin`），当前 `http_handlers.py:68` 的 `<root>/build/<filename>` 路径拼接无法直接定位。实际下载依赖 `http_handlers.py:76-79` 的 `_abs` fallback。此行为需要在 `_discover_espidf_project()` 的单元测试中显式覆盖。

---

## 验收标准

1. 以 `--project <esp-idf-project>` 启动服务，ESP-IDF 项目能出现在 `/api/projects` 中，`chip` 为 `"esp32"` 或 `"esp8266"`。
2. `/api/projects` 返回的 ESP 项目包含完整 `firmware[]`（至少 bootloader、partition table、app 三段），每段有正确的 `addr`。
3. 对 ESP 项目调用 `/api/projects/{id}/package` 返回的 ZIP 不含 `flash_para.bin`，仅包含 `firmware.json` + 固件 bin 文件。
4. `GET /sdk/flash_para/esp32` 返回 `204 No Content`（而非 400 或 503），前端不报错。
5. 前端选中 ESP32 项目后，"START" 按钮可用（不再因芯片类型被禁用）。
6. ESP32 项目的 `downloadFirmwareAssets()` 不尝试下载 `flash_para.bin`。
7. esptool-js 加载后能正常初始化 `EspLoaderJob` 并完成 ESP32 固件烧录。
8. BL616/BL618 的现有烧录流程完全不受影响。
9. tunnel 模式下 ESP32 的连接行为不变。

---

## 结论

MOTTY 当前浏览器 flash 能力受限于 Bouffalo 芯片的硬编码假设。为支持 ESP32/ESP8266，需要从底层芯片模型到前端 flash library 加载链路进行系统性扩展。核心变更是：

1. 后端芯片类型从"硬编码两个"升级为"芯片元数据注册"，`flash_para.bin` 从强制变为芯片相关可选资源
2. ESP-IDF `flasher_args.json` 从显式跳过变为结构化解析
3. 前端 flash library 从硬绑定 `bflbtool.js` 变为按芯片族动态加载
4. 集成 `esptool-js` 作为 Expressif 芯片族的浏览器 flash 协议库

这些变更共同构成了从"单芯片族硬编码"到"芯片族注册 + 动态协议加载"的架构升级，为未来支持更多芯片体系（如 nRF52、STM32 等）预留了扩展基础。

---

## 架构师审查记录

**审查日期：** 2026-04-26

以下问题在审查中识别并已修正到 proposal 中：

| ID | 类别 | 问题 | 决议 |
|---|---|---|---|
| C1 | 完整性 | `esptool-js` 实际 API（`Transport` + `ESPLoader.main()` + `writeFlash()`）与初版 proposal 中的简化描述不符 | 重写 Section 4.3，枚举完整生命周期（Transport → connect → readLoop → ESPLoader → main → writeFlash → after → disconnect） |
| C2 | 完整性 | 缺少 `flash_size`/`flash_mode`/`flash_freq` 从 `flasher_args.json` 到前端 `FlashJobOptions` 的传播路径 | `FlashJobOptions` 新增三个可选字段，`_discover_espidf_project()` 解析 `extra_esptool_args`，前端透传 |
| C3 | 完整性 | MD5 校验需要 `crypto-js` 依赖，浏览器 `crypto.subtle` 不支持 MD5 | 采用方案 B：跳过 MD5 校验，`sha256Match` 返回 `null`（记录在 Section 4.3） |
| N1 | 一致性 | 芯片到 family 的映射在后端和前端重复定义，存在分散维护风险 | 后端 `/api/projects` 响应新增 `family` 字段，前端以 `family` 为单一真相源 |
| N2 | 一致性 | `FlashResult.sha256Match` 在 ESP 路径实际是 MD5 结果，字段名产生误导 | 跳过 MD5 校验后此问题消除（`sha256Match` 为 `null`）。后续可重命名为 `hashMatch`，不在本次范围 |
| N3 | 一致性 | ESP-IDF 嵌套文件路径（`bootloader/bootloader.bin`）依赖 fallback 下载逻辑 | 风险 10 记录此依赖，需在单元测试中显式覆盖 |
| F4 | 可行性 | `FlashImporter` 类型硬编码 `{ BflbFlashJob }` 返回类型 | 泛化为 `Record<string, unknown>` + 运行时 key-lookup |
| F5 | 可行性 | `SerialPortLike` 缺少 `setSignals` 方法，esptool-js Transport 需要它 | 接受为动态加载的类型擦除边界，运行时传入真实 `SerialPort` 对象 |
| R1-R4 | 风险遗漏 | Stub loader 依赖、ESP8266 波特率限制、`build_project_package_archive` guard、文件路径 fallback | 新增风险 7-10，逐一记录应对方式 |

**审查结论：** 方案整体可行。`esptool-js` API 适配层的复杂度是本次最主要的实现风险——初版对 API 形态的假设过于简化，现已根据实际 API 校正。建议在 plan 中将 `EspLoaderJob` 适配器作为第一个实现 stage，尽早验证 `Transport` + `ESPLoader` 的生命周期集成的可行性。

**一致性审查（2026-04-26）：** 对照 Plan `docs/plans/21-esp32-esp8266-flash-support.md` 完成五项维度逐条检查：

| 维度 | 结果 |
|------|------|
| 目标→实现路径对齐 | 通过。6 项目标和 5 项非目标均覆盖。Section 2.4 已修正为与 N1 决议一致。 |
| Phase/Stage 划分 | 通过。每个 Stage ≤200 行，每个 Phase ≤500 行，依赖顺序正确，无循环依赖。Phase 5 预算已对齐。 |
| 验收标准对应 | 通过。全部 9 条验收标准在各 Phase 中有明确对应。 |
| 风险覆盖 | 通过。全部 10 项风险有 Plan 应对位置。风险 2 增加 Stage 5.2 文档化位置。 |
| 架构审查决议落实 | 通过。全部 8 项决议（C1-C3, N1-N3, F4-F5）在 Plan 中有明确落地 Stage。 |

发现并修正了 4 处不一致：Proposal Section 2.4 与 N1 矛盾（已修正）、Plan Stage 4.3 与 Stage 3.3 的 `loadFirmwareBundleFromZip()` 重复描述（已去重）、Phase 5 预算表偏差（已对齐）、风险 2 文档案应对位置遗漏（已补充）。
