# 服务端 API 规格

本文档描述 **当前实现** 对外提供的 HTTP / WebSocket API 规格。  
它不是 proposal，也不记录演进讨论；当服务端行为发生变化时，应优先更新本文档。

相关实现：

- [server/app.py](/home/yale/work/motty/server/app.py:1)
- [server/http_handlers.py](/home/yale/work/motty/server/http_handlers.py:1)
- [server/tunnel.py](/home/yale/work/motty/server/tunnel.py:1)
- [server/projects.py](/home/yale/work/motty/server/projects.py:1)

## 总览

| 路径 | 方法 / 协议 | 说明 |
|------|-------------|------|
| `/` | `GET` | 返回 Web App 首页 |
| `/bflbtool.js` | `GET` | 返回静态 `bflbtool.js` |
| `/static/{path}` | `GET` | 返回静态资源 |
| `/api/projects` | `GET` | 返回服务端已发现项目列表 |
| `/api/projects/{project_id}/package` | `GET` | 下载项目标准固件包 zip |
| `/firmware/{project_id}/{filename}` | `GET` | 下载某个项目的固件文件 |
| `/sdk/flash_para/{chip}` | `GET` | 下载指定芯片的 `flash_para.bin` |
| `/tunnel` | WebSocket | PTY 字节流隧道 |

## 通用约束

- 服务默认监听参数由 CLI 决定，当前默认是 `0.0.0.0:8765`。
- 静态资源响应带 no-cache 头：
  - `Cache-Control: no-cache, no-store, must-revalidate`
  - `Pragma: no-cache`
  - `Expires: 0`
- 项目由启动参数 `--project PATH` 扫描得出，SDK 资源由 `--sdk PATH` 提供。
- 当前项目发现优先级：
  1. 项目根目录 `firmware.json`
  2. 项目根目录 `flash_prog_cfg.ini`（BouffaloSDK；服务端在内存中生成等价 `firmware.json` 投影）
  3. `build/*.bin` fallback 扫描
- `flash_prog_cfg.ini` 当前只稳定支持可直接解析为十六进制地址的段；`@partition` 等无法安全恢复真实烧录地址的配置会被打印 warning 并跳过。
- `project_id` 由服务端根据项目名 slug 生成；若 slug 冲突，会自动追加 `-2`、`-3` 等后缀。[server/projects.py](/home/yale/work/motty/server/projects.py:176)
- `GET /api/projects`、`GET /api/projects/{project_id}/package`、`GET /firmware/{project_id}/{filename}` 在每次请求处理时都会重新发现项目并刷新文件元数据，而不是只依赖启动时快照。

## `GET /`

返回 `server/static/index.html`。

### 成功响应

- 状态码：`200 OK`
- 类型：`text/html`

### 失败响应

- 无额外业务失败分支；若静态文件缺失则由 `aiohttp` 文件响应层报错。

## `GET /bflbtool.js`

返回 `server/static/bflbtool.js`。

### 成功响应

- 状态码：`200 OK`
- 类型：静态 JS 文件

## `GET /static/{path}`

返回 `server/static/` 下的静态资源。

### 成功响应

- 状态码：`200 OK`
- 类型：由文件类型决定

### 失败响应

- `403 Forbidden`
  - 发生条件：`path` 解析后越出 `server/static/`
- `404 Not Found`
  - 发生条件：目标文件不存在

## `GET /api/projects`

返回服务端已识别项目列表。

### 响应格式

```json
[
  {
    "id": "webesp",
    "name": "webesp",
    "chip": "bl616",
    "erase": "segment",
    "baud_rate": 2000000,
    "revision": "8d497f0fd95b6d7d14f5d0ee62f8ff0f8d8f0a1f6d9bfe8d7fa7a5c5f9ab1234",
    "package": {
      "available": true,
      "filename": "webesp-firmware.zip",
      "reason": ""
    },
    "firmware": [
      {
        "name": "Boot2",
        "file": "boot2_bl616_isp_release_v8.1.8.bin",
        "addr": "0x000000",
        "size_bytes": 4096,
        "modified_at": "2026-04-24T03:04:05Z",
        "sha256": "0d4b93146f79968657afdad8b23d423973bf7a7e97690d146e6b6cfcc24e617e"
      }
    ]
  }
]
```

### 字段说明

- `id`
  - 服务端生成的项目 ID
  - 用于后续下载路径中的命名空间隔离
- `name`
  - 项目显示名
- `chip`
  - 当前支持显式识别 `bl616` / `bl618`
  - fallback bin 扫描项目可能为 `"unknown"`
- `erase`
  - 烧录擦除模式，通常为 `"segment"`
- `baud_rate`
  - 项目推荐 Flash 波特率
- `revision`
  - 项目公开快照版本
  - 由服务端根据当前公开项目字段规范化计算
  - 适合客户端判断项目元数据整体是否失效
- `package`
  - 项目标准包导出能力元数据
  - `available: boolean`
  - `filename: string`
  - `reason: string`
- `firmware`
  - 固件段数组
  - 每项包含：
    - `name: string`
    - `file: string`
    - `addr: string | null`
    - `size_bytes?: number | null`
    - `modified_at?: string | null`
    - `sha256?: string | null`

### 成功响应

- 状态码：`200 OK`
- 类型：`application/json`

### 备注

- 服务端内部私有字段，例如 `_abs`、`_root`、`_package_reason` 不会暴露。
- 若未传 `--project`，通常返回空数组 `[]`。
- 对于来自 `flash_prog_cfg.ini` 的项目，对外 JSON 结构与显式 `firmware.json` 项目相同；前端无需区分来源。
- `revision` 表示项目级公开快照版本；只要客户端可见且影响行为的公开字段变化，它就会变化。
- 对于显式 `firmware.json` 项目和 `flash_prog_cfg.ini` 投影项目，`size_bytes` 来自对应文件的 `st_size`，`modified_at` 为 UTC ISO 8601 时间字符串。
- 若结构化项目中的文件暂时无法 `stat()`，这两个字段会降级为 `null`，不会单独导致项目发现失败。
- `sha256` 表示单个固件文件内容的 SHA-256；适合客户端复用单文件缓存。
- 当文件无法读取或 hash 无法稳定计算时，`sha256` 会降级为 `null`。
- 对于 `build/*.bin` fallback 扫描项目，当前实现同样返回 `revision`，并复用统一文件元数据构造逻辑；若文件可读，也会返回 `size_bytes`、`modified_at`、`sha256`。

## `GET /api/projects/{project_id}/package`

下载某个项目的标准固件包 zip。

### 成功响应

- 状态码：`200 OK`
- 类型：`application/zip`
- 头：
  - `Content-Disposition: attachment; filename="<package.filename>"`

### zip 内容

zip 根目录固定包含：

- `firmware.json`
- `flash_para.bin`
- `firmware.json` 中引用的所有固件 bin

服务端会把包内固件文件扁平化到 zip 根目录，并同步重写 `firmware.json` 中的 `file` 字段为 basename。[server/projects.py](/home/yale/work/motty/server/projects.py:43)
若项目来自 `flash_prog_cfg.ini`，服务端会先使用内存中的动态 `firmware.json` 投影作为打包输入，再执行同样的扁平化与路径重写。

### 失败响应

- `404 Not Found`
  - 发生条件：`project_id` 不存在
- `409 Conflict`
  - 发生条件：项目包不可用
  - 常见原因：
    - 项目缺少 `firmware.json`
    - 固件文件缺失
    - 固件文件名扁平化后冲突
    - 当前芯片缺少 `flash_para.bin`

## `GET /firmware/{project_id}/{filename}`

### Client compatibility

- `firmware[].file` is the display filename shown in project metadata.
- `firmware[].download_file` is the real download path relative to the project's `build/` root.
- Android clients should request `download_file` when present and fall back to `file` when it is absent.
- The server should resolve the current project's projected firmware entry first, then fall back to `<project_root>/build/{filename}` for backward compatibility.

下载某个项目的固件文件。

### 成功响应

- 状态码：`200 OK`
- 类型：文件流响应

### 路径与文件解析规则

- 优先尝试读取 `<project_root>/build/{filename}`
- 若该路径不存在，会回退查找当前项目 `firmware[]` 中 `file == filename` 的已解析绝对路径
- 仅允许访问当前项目命名空间下的文件

### 失败响应

- `404 Not Found`
  - 发生条件：
    - `project_id` 不存在
    - 文件不存在
- `403 Forbidden`
  - 发生条件：
    - `filename` 解析后越出当前项目的 `build/` 根目录

## `GET /sdk/flash_para/{chip}`

下载指定芯片的 `flash_para.bin`。

### 支持芯片

- `bl616`
- `bl618`

### 成功响应

- 状态码：`200 OK`
- 类型：`application/octet-stream`

### 失败响应

- `400 Bad Request`
  - 发生条件：`chip` 不是 `bl616` 或 `bl618`
- `503 Service Unavailable`
  - 发生条件：
    - 服务未以有效 `--sdk` 启动
    - 当前芯片的 `flash_para.bin` 未被定位到

### SDK 文件定位规则

服务启动时按以下优先级探测：

1. `<sdk>/tools/bflb_tools/bouffalo_flash_cube/chips/<chip>/efuse_bootheader/flash_para.bin`
2. `<sdk>/tools/bflb_tools/bouffalo_flash_cube/chips/<chip>/img_create_mcu/flash_para.bin`

实现：[server/projects.py](/home/yale/work/motty/server/projects.py:296)

## `GET /tunnel` WebSocket

建立浏览器与服务端 PTY 之间的字节流隧道。

### 协议语义

- 使用 WebSocket binary frame 传输原始字节
- 浏览器到 PTY、PTY 到浏览器均为二进制透传
- 当前实现包含 `Bl616SyncProxy`，因此并非完全裸转发；BL616 特定握手字节可能被代理层处理。[server/tunnel.py](/home/yale/work/motty/server/tunnel.py:67)
- `WebSocketResponse` 使用 `heartbeat=15`

### 会话约束

- 单会话独占
- 同一时刻只允许一个活跃隧道会话

### 连接成功

- WebSocket 升级成功后开始桥接
- 服务端会：
  - 建立 PTY reader
  - 启动 `ws_to_pty` 与 `pty_to_ws` 两个协程
  - 任一方向结束后取消另一方向并释放会话

### 失败关闭码

- `4000`
  - 发生条件：已有活跃隧道会话，服务端 busy
  - close message: `busy`
- `4001`
  - 发生条件：PTY 尚未就绪
  - close message: `pty not ready`

### 断开后的行为

- 服务端移除 PTY reader
- 释放单会话锁
- 关闭 capture（若启用）
- 重新分配 PTY 并重建 `ttyV0`

## 项目识别与 API 可见性

项目由 `server/projects.py` 识别：

1. 优先读取项目根目录 `firmware.json`
2. 若无 `firmware.json`，尝试解析项目根目录 `flash_prog_cfg.ini`
3. 若前两者都不可用，且存在 `build/*.bin`，进入 fallback bin 扫描模式

这会影响 API 行为：

- 来自 `flash_prog_cfg.ini` 的项目会以与显式 `firmware.json` 项目相同的公开结构出现在 `/api/projects`
- 若其固件文件、芯片类型和 `flash_para.bin` 条件满足，也可通过 `/api/projects/{project_id}/package` 导出标准 zip
- fallback bin 扫描项目仍会出现在 `/api/projects`
- 但：
  - `chip` 可能为 `"unknown"`
  - `firmware[*].addr` 可能为 `null`
  - `firmware[*].size_bytes`、`firmware[*].modified_at`、`firmware[*].sha256` 会在文件可读时返回真实值；读取失败时降级为 `null`
  - `package.available` 固定为 `false`
  - `package.reason` 会解释为何不能导出标准包

## 参考测试

下面这些测试最能反映当前 API 契约：

- [test/server_project_package_test.py](/home/yale/work/motty/test/server_project_package_test.py:1)
- [test/server_app_contract_test.py](/home/yale/work/motty/test/server_app_contract_test.py:1)
- [test/tunnel_e2e_test.py](/home/yale/work/motty/test/tunnel_e2e_test.py:1)

## 相关文档

- [README.md](/home/yale/work/motty/README.md:1)
- [docs/development-environment.md](/home/yale/work/motty/docs/development-environment.md:1)
- [docs/proposals/browser-local-flash.md](/home/yale/work/motty/docs/proposals/browser-local-flash.md:1)
- [docs/proposals/proposal-flash-project-download-package.md](/home/yale/work/motty/docs/proposals/proposal-flash-project-download-package.md:1)
- [docs/proposals/serial-tunnel.md](/home/yale/work/motty/docs/proposals/serial-tunnel.md:1)
