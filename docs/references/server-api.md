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
- `project_id` 由服务端根据项目名 slug 生成；若 slug 冲突，会自动追加 `-2`、`-3` 等后缀。[server/projects.py](/home/yale/work/motty/server/projects.py:176)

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
    "package": {
      "available": true,
      "filename": "webesp-firmware.zip",
      "reason": ""
    },
    "firmware": [
      {
        "name": "Boot2",
        "file": "boot2_bl616_isp_release_v8.1.8.bin",
        "addr": "0x000000"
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

### 成功响应

- 状态码：`200 OK`
- 类型：`application/json`

### 备注

- 服务端内部私有字段，例如 `_abs`、`_root`、`_package_reason` 不会暴露。
- 若未传 `--project`，通常返回空数组 `[]`。

## `GET /api/projects/{project_id}/package`

下载某个项目的标准固件包 zip。

### 成功响应

- 状态码：`200 OK`
- 类型：`application/zip`
- 头：
  - `Content-Disposition: attachment; filename="<project_id>-firmware.zip"`

### zip 内容

zip 根目录固定包含：

- `firmware.json`
- `flash_para.bin`
- `firmware.json` 中引用的所有固件 bin

服务端会把包内固件文件扁平化到 zip 根目录，并同步重写 `firmware.json` 中的 `file` 字段为 basename。[server/projects.py](/home/yale/work/motty/server/projects.py:43)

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

实现：[server/projects.py](/home/yale/work/motty/server/projects.py:207)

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
2. 若只有 `build/*.bin` 且无 `firmware.json`，进入 fallback bin 扫描模式

这会影响 API 行为：

- fallback bin 扫描项目仍会出现在 `/api/projects`
- 但：
  - `chip` 可能为 `"unknown"`
  - `firmware[*].addr` 可能为 `null`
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
