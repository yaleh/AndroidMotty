# Proposal: 固件下载路径去歧义

**状态：** Draft  
**日期：** 2026-05-01  
**范围：** `server/projects.py`、`server/http_handlers.py`、`frontend/flash-runtime.ts`、`frontend/types.ts`、对应生成物与测试  
**相关代码：** [`server/projects.py`](/home/yale/work/motty/server/projects.py:1)、[`server/http_handlers.py`](/home/yale/work/motty/server/http_handlers.py:1)、[`frontend/flash-runtime.ts`](/home/yale/work/motty/frontend/flash-runtime.ts:1)、[`frontend/types.ts`](/home/yale/work/motty/frontend/types.ts:1)  
**相关文档：** [`docs/server-api.md`](/home/yale/work/motty/docs/server-api.md:1)、[`docs/proposals/proposal-flash-project-download-package.md`](/home/yale/work/motty/docs/proposals/proposal-flash-project-download-package.md:1)、[`docs/proposals/proposal-firmware-file-metadata.md`](/home/yale/work/motty/docs/proposals/proposal-firmware-file-metadata.md:1)

---

## Problem Statement

`motty` 当前的 Flash 项目发现链路把“展示用文件名”和“真实下载路径”混在了一起，导致浏览器 Flash 页在存在同名旧文件时会下载错目标。

现状链路如下：

- `server/projects.py` 的 `_build_firmware_record()` 会把公开 `firmware[].file` 压缩成 basename。
- `frontend/flash-runtime.ts` 的 `downloadFirmwareAssets()` 直接把这个 basename 拼进 `/firmware/{project_id}/{filename}`。
- `server/http_handlers.py` 的 `handle_firmware()` 先尝试 `<root>/build/{filename}`，只有失败才回退到项目投影里的 `_abs`。

这三个决定叠加后，若项目根 `build/` 下残留一个同名旧 bin，就会优先命中根目录旧文件，而不是 profile 目录或真实构建产物。该问题已经在 `webesp` 的 ESP32 项目上复现，并导致浏览器 Flash 页下载到错误的 `webesp.ino.bin`。

## Goals

1. 让公开项目元数据保留一个明确的“下载路径”字段，和展示文件名分离。
2. 让 `downloadFirmwareAssets()` 优先使用该真实下载路径。
3. 让 `handle_firmware()` 优先返回当前项目投影对应的文件，而不是被 `build/` 根下的同名旧文件抢占。
4. 保持现有 UI 文案和项目列表中显示的文件名不变。
5. 保持本地 ZIP 烧录、package 下载和现有项目发现行为不变。

## Non-Goals

- 不重做项目发现模型。
- 不新增新的 HTTP API 路由。
- 不改变 `/api/projects` 的主结构。
- 不把 package zip 的 `firmware.json` 重新设计成新的格式。
- 不在这次修复里解决所有历史遗留 bin 文件清理问题。

## Design

### 1. 在公开 firmware 记录中新增 `download_file`

`server/projects.py` 的 `_build_firmware_record()` 继续保留：

- `file`: 展示用 basename
- `name`: 展示名
- `addr`: 烧录地址

同时新增：

- `download_file`: 相对于 `build/` 根目录的真实下载路径

例如：

- `build/app.bin` -> `download_file: "app.bin"`
- `build/esp32-generic/webesp.ino.bin` -> `download_file: "esp32-generic/webesp.ino.bin"`

这样前端可以仍然显示简短文件名，但请求下载时使用真实路径，避免同名旧文件遮蔽。

### 2. `handle_firmware()` 优先使用项目投影记录

`server/http_handlers.py` 的下载路由仍然保持 `/firmware/{project_id}/{filename}` 不变，但解析顺序调整为：

1. 先尝试按项目投影中的下载路径或已解析绝对路径返回对应文件。
2. 若没有匹配到，再回退到 `<root>/build/{filename}` 的直接路径解析。

这样可以兼容旧链接，同时把项目投影定义为优先事实来源。

### 3. 前端下载使用 `download_file`

`frontend/flash-runtime.ts` 的 `downloadFirmwareAssets()` 改为优先请求：

- `file.download_file`

若该字段不存在，再回退到旧的 `file.file`，保证向后兼容。

`frontend/types.ts` 中的 `FirmwareFile` 增加可选 `download_file?: string`，不影响现有调用点。

### 4. 文档同步

`docs/server-api.md` 需要补充 `/firmware/{project_id}/{filename}` 的解析说明，说明公开项目元数据中存在展示字段 `file` 与下载字段 `download_file`。

## Alternatives

1. **只修改 `handle_firmware()` 的查找优先级，不新增 `download_file`。**  
   这能止血，但仍然让前端只拿到 basename，结构上没有把“展示名”和“下载路径”分开。

2. **把公开 `firmware[].file` 直接改成相对路径。**  
   这会破坏已有 UI 语义，并让详情区显示过长路径，不利于 Flash 页的可读性。

3. **新增单独的下载 API。**  
   这会扩大协议面，不符合当前只做最小修复的目标。

## Open Questions

1. `download_file` 是否也应在 `/api/projects/{id}/package` 的 package 预览里暴露？当前设计不需要，且 package zip 不依赖它。
2. 是否需要在服务端启动时扫描并警告 `build/` 根目录下的同名旧 bin？这可以作为后续卫生治理，不属于当前修复范围。

