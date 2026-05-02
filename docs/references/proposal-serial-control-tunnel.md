# Proposal: 控制信号透传 Tunnel（Serial Control Signal Tunnel）

**状态：** Draft（已经架构审查，待实测验证）  
**日期：** 2026-05-02  
**审查日期：** 2026-05-02  
**范围：** `server/ioctl_tty_shim.c`、`server/tunnel.py`、`frontend/tunnel-controller.ts`、`frontend/serial-runtime.ts`  
**相关文档：** `docs/proposals/serial-tunnel.md`、`docs/proposals/proposal-monitor-tunnel-bootloader-signal.md`、`docs/proposals/proposal-esp32-esp8266-flash-support.md`

---

## 背景

### 当前 tunnel 的数据流

MOTTY 的 tunnel 模式（`server/tunnel.py`）在 PTY master fd 和 WebSocket 之间搬运原始字节。服务端 `TunnelBridge.ws_to_pty`（第 125–154 行）直接将 WebSocket binary frame 写入 `master_fd`；`TunnelBridge.attach_reader`（第 85–112 行）将 PTY 的可读事件转发给 `pty_rx` 队列，再由 `pty_to_ws`（第 114–123 行）送往浏览器。全程只有字节流，无控制信号通道。

浏览器端对称结构在 `frontend/tunnel-controller.ts` 的 `runTunnelBridge`（第 264–393 行）中：`state.serialPort.readable` 的字节被 `state.ws.send(value)` 送到服务端，`ws.onmessage` 收到字节后写入 `state.tunnelWriter`。同样只有字节。

### DTR/RTS 在 PTY 上的问题

PTY slave 不是真实 UART，内核 ioctl `TIOCMSET/TIOCMBIS/TIOCMBIC` 在 PTY 设备上返回 `EINVAL`。目前的解决办法是 `server/ioctl_tty_shim.so`（`server/ioctl_tty_shim.c` 第 44–48 行）——静默吞掉这三个 ioctl，直接 `return 0`，没有任何副作用：

```c
case TIOCMSET:
case TIOCMBIS:
case TIOCMBIC:
    /* Swallow modem-signal set operations silently. */
    return 0;
```

`TIOCMGET`（第 50–53 行）返回一个全零的 modem-status word：

```c
case TIOCMGET:
    /* Return a zeroed modem-status word (no signals asserted). */
    if (arg) memset(arg, 0, sizeof(int));
    return 0;
```

注释头部（第 8–9 行）写道"actual reset is done manually or via the browser's WebSerial setSignals() call"，但这条路径从未被实现——shim 只是让工具不报错，并未将信号意图传递给任何人。

**当前 shim 初始化机制**：`init_real_ioctl()`（第 30–33 行）是一个懒初始化函数，在每次 `ioctl()` 调用时按需执行，而非 `__attribute__((constructor))` 构造器。扩展时需注意：若在 `ioctl()` 首次调用前就需要建立 Unix socket（如希望在工具启动时即连接），应显式改为构造器；若延迟到首次 ioctl 才连接，现有懒初始化结构可直接复用。

### 浏览器端已有能力

`frontend/serial-runtime.ts` 的 `SerialPortLike` 接口（第 15–26 行）已声明 `setSignals()`（第 21–25 行）；`enterBootloaderMode`（第 110–134 行）已实现 ESP32 标准的 DTR/RTS 脉冲序列（拉高 RTS 100 ms → 释放），专用于 Boot Mode Tunnel 初始化。Web Serial API 的 `port.setSignals()` 和 `port.getSignals()` 在桌面 Chrome（v89+）上稳定可用。

`enterBootloaderMode` 的实际信号序列为：

```
DTR=false → RTS=true → wait(100ms) → DTR=true → RTS=false → wait(50ms) → DTR=false
```

这与 esptool 的 `ClassicReset` 策略（`D0|R1|W100|D1|R0|W50|D0`）一致，共发出 **5 次** `setSignals()` 调用，中间有两个时间窗口（100 ms 和 50 ms）。

### 问题的实际影响

1. **ESP32 esptool via tunnel**：`esptool.py` 通过 `ttyV0` 连接时，依赖 DTR=0 触发 EN（Reset）、RTS=1 触发 IO0（BOOT）进入下载模式。shim 吞掉信号后，芯片无法自动复位，需用户手动按 BOOT+EN，tunnel 路径实用性大幅受限。

2. **BL616 路径 B（服务端 BLFlashCommand via tunnel）**：BL616 也需要 DTR/RTS 控制 CHIP_EN 和 BOOT，目前同样被 shim 静默丢弃。（路径 A 浏览器本地烧录已完整工作，不依赖此链路。）

3. **通用工具兼容性**：任何通过 `ttyV0` 使用 modem control signals 的工具（OpenOCD、avrdude、自定义工具等）均受影响。

---

## 目标

1. 使 `esptool.py` 通过 tunnel 路径能够自动控制 ESP32 的 BOOT/EN 脚，无需手动按键。
2. 为服务端工具（BLFlashCommand 等）通过 PTY 发出的 DTR/RTS ioctl 建立完整的端到端信号链路，直达浏览器侧的 Web Serial `setSignals()`。
3. 保持向后兼容：不支持 `setSignals` 的旧浏览器或 iOS/Android 降级为当前行为（信号静默丢弃）。

---

## 方案设计

### 三层架构

```
工具进程 (esptool/BLFlashCommand)
    │  TIOCMSET/TIOCMBIS/TIOCMBIC ioctl
    ▼
[层 1] ioctl_tty_shim.so 扩展
    │  截获 → 通过 Unix domain socket 写信号状态给 server
    ▼
[层 2] server/tunnel.py 协议帧化
    │  封装为带 type 前缀的 WebSocket 帧发送给浏览器
    ▼
[层 3] 浏览器 tunnel-controller.ts
       解析控制帧 → port.setSignals({ dataTerminalReady, requestToSend })
```

---

### 层 1：ioctl_tty_shim.c 扩展

**目标**：将截获的信号状态写给 server，替代当前的静默丢弃。

**机制**：shim 在初始化时连接到一个 Unix domain socket，路径从环境变量 `MOTTY_SIGNAL_SOCK` 读取（server 启动时设置，默认如 `/tmp/motty-signals.sock`）。连接时机有两种选择：

- **懒连接（推荐）**：在首次拦截到 `TIOCMSET/TIOCMBIS/TIOCMBIC` 时建立连接，复用现有 `init_real_ioctl()` 的懒初始化结构，无需改为 `__attribute__((constructor))`，代码改动最小。
- **构造器连接**：将连接逻辑提升为 `__attribute__((constructor))`，保证工具启动时即建立信道。优点是不遗漏首次 ioctl 前的任何信号，但对于 esptool 场景（信号集中在工具运行初期），懒连接完全足够。

拦截 `TIOCMSET/TIOCMBIS/TIOCMBIC` 时，读出新的 modem bits，将 DTR/RTS 状态序列化为一个固定格式的小包写入 socket：

```
[1 byte: 'S'][1 byte: DTR 0/1][1 byte: RTS 0/1]
```

**TIOCMBIS / TIOCMBIC 的位运算处理**：`TIOCMBIS` 置位（OR），`TIOCMBIC` 清位（AND NOT），`TIOCMSET` 直接赋值。shim 需维护一个本地 `int modem_bits` 状态，在拦截时正确计算最终 DTR/RTS 状态，再写入 IPC 包。伪代码：

```c
static int modem_bits = 0;
// 在 switch 内：
case TIOCMSET: modem_bits = *(int *)arg; break;
case TIOCMBIS: modem_bits |= *(int *)arg; break;
case TIOCMBIC: modem_bits &= ~(*(int *)arg); break;
int dtr = (modem_bits & TIOCM_DTR) ? 1 : 0;
int rts = (modem_bits & TIOCM_RTS) ? 1 : 0;
// 写入 IPC: 'S', dtr, rts
```

写操作使用 `send(..., MSG_DONTWAIT)`，不阻塞工具进程——如果 server 不在线，`ECONNREFUSED` 被静默忽略，行为退化为现有 shim 的静默丢弃，保持兼容。

**socket 类型选择**：建议使用 `SOCK_STREAM`（而非 `SOCK_DGRAM`）：stream socket 在 `send()` 失败时返回错误，便于 shim 检测 server 断连并重置连接状态；datagram socket 需要 server 先 `bind()` 才能接收，生命周期管理略复杂。两者在 Unix domain 上延迟均在 2–3 微秒级别，无实质性能差距。

`TIOCMGET` 维持现有行为（返回零），或可从 server 缓存的最后一次 `getSignals()` 结果回写（可选，低优先级）。

**生命周期**：server 在 tunnel session 建立时（`handle_tunnel` 内，`TunnelBridge` 构造后）创建并监听该 Unix socket，而非在 `pty_runtime` 初始化阶段。理由：信号透传仅在有活跃 WebSocket tunnel 连接时有意义；tunnel 断开后信号帧无处发送，保持 IPC 监听属于资源浪费。

**socket 路径命名**：推荐 `/tmp/motty-signals-port-{port}.sock`（`{port}` 为 server 监听的 HTTP 端口）。理由：用户启动 server 时已显式指定 `--port`，因此该路径用户可预先推算，无需查询 server PID。如需在同一 port 上区分多实例（少见），可附加 PID：`/tmp/motty-signals-port-{port}-pid-{pid}.sock`。同一 server 进程内多次 tunnel session 重建使用相同路径——`unlink` 后立即 `bind` 是常规模式，shim 端 `EPIPE` 触发重连即可。

通过环境变量 `MOTTY_SIGNAL_SOCK` 传递给工具进程：因 server 不直接 `spawn` 工具进程，需在 server 启动日志中明确打印路径，并在文档中注明用户手动 `export MOTTY_SIGNAL_SOCK=/tmp/motty-signals-port-8765.sock` 后再运行 `LD_PRELOAD=...`。shim 进程退出时 socket fd 自动关闭，server 端对应 connection 的 `recv()` 返回 0，正常清理。

**工具进程的 IPC 连接时机**：esptool 等工具是独立进程，不由 server 直接 `spawn`——用户手动在另一终端运行 `LD_PRELOAD=./ioctl_tty_shim.so esptool.py ...`。因此 `MOTTY_SIGNAL_SOCK` 需在用户运行工具前已写入环境，server 应在 tunnel session 建立时将 socket 路径打印到日志（或暴露为 `/api/status` 字段），方便用户脚本读取。

**限制**：`LD_PRELOAD` 对 setuid 二进制不生效（内核安全限制）。这与当前 shim 的已知限制相同，不新增约束。

---

### 层 2：server/tunnel.py 协议帧化

**目标**：在现有 binary WebSocket 流上叠加一个轻量类型字节，区分数据帧和控制帧。

#### WebSocket 帧格式

在现有 binary payload 前插入 1 字节 `type`：

| type 值 | 方向 | 含义 |
|---------|------|------|
| `0x00`  | 双向 | 数据帧（原始字节，行为与现在完全相同） |
| `0x01`  | server → browser | 信号输出帧（server 要求 browser 执行 setSignals） |
| `0x02`  | browser → server | 信号输入帧（browser 上报 getSignals 结果，可选） |

信号帧（`0x01`）payload 结构（type 字节之后）：

```
[1 byte: DTR 0x00/0x01][1 byte: RTS 0x00/0x01]
```

总计 3 字节。

#### 兼容性策略

`type=0x00` 帧的 payload 与现有 raw binary 完全一致，旧版前端（不认识 type 前缀）会将 `0x00` 字节原样写入串口，造成数据污染。因此**协议升级需要前后端同步部署**，不能半升级运行。

MOTTY 目前的设计是 server 内嵌 `server/static/` 前端文件，两者作为同一发布单元部署，天然同步，混部风险极低。

可选方案：通过 WebSocket 握手的 `Sec-WebSocket-Protocol` 子协议字段协商，浏览器在请求头携带 `motty-v2`，server 回应后双方切换到带 type 的帧格式；如果 server 不回应子协议，退回旧格式。这样可支持新 server + 旧前端的混部，但增加握手逻辑，鉴于同步部署的天然保障，**当前阶段不推荐**，列为可选。

#### server 端处理

`TunnelBridge` 新增一个 `asyncio` 协程监听 Unix socket（由 shim 写入），收到信号状态包后构造 type=`0x01` 的 WebSocket 帧发送给浏览器：

```python
# 示意，非最终代码
async with self._ws_write_lock:
    await self.ws.send_bytes(bytes([0x01, dtr, rts]))
```

数据帧（PTY→WS）在 payload 前追加 `0x00`：

```python
async with self._ws_write_lock:
    await self.ws.send_bytes(b'\x00' + forwarded)
```

**关键：WebSocket 写入串行化**。aiohttp 的 `WebSocketResponse.send_bytes()` **不保证多协程并发安全**——两个协程同时 `await ws.send_bytes(...)` 时，底层 `_writer.send()` 在背压等待点可能交错，破坏 WS 帧边界。本方案引入两个独立写入源（`pty_to_ws` 协程发送数据帧，`signal_listener` 协程发送信号帧），必须用 `asyncio.Lock` 序列化所有写入。`TunnelBridge.__init__` 中创建 `self._ws_write_lock = asyncio.Lock()`，所有 `ws.send_bytes()` 调用必须在 `async with self._ws_write_lock:` 内。

WS→PTY 方向：收到 `0x00` 前缀则剥离后调用 `proxy.from_ws(payload)` 再写入 PTY；收到 `0x01`/`0x02` 则路由到信号处理逻辑，不写入 PTY。

**`Bl616SyncProxy` 与帧剥离的交互顺序（关键）**：proxy 的 `from_pty()` **不变换数据**，永远返回原始 `data`（`server/bl616_proxy.py` 第 24 行 `return data`），仅在检测到 `0x55` sync 序列时通过 `os.write(master_fd, SYNC_ACK)` 注入伪造 ACK 作为副作用。因此 PTY→WS 方向 server 直接对 `proxy.from_pty()` 的返回值（即原始 `data`）追加 `0x00` 前缀即可；proxy 从未看到前缀字节，`0x55` 检测逻辑不受影响。WS→PTY 方向 `proxy.from_ws()` 接收的是剥离 type 字节后的裸数据（`msg.data[1:]`），其内部状态机对 `0x4f4b` 的搜索同样在裸字节上执行。两层帧化在 server 代码中保持严格的职责分离。

**Unix socket 监听协程的生命周期**：作为独立 `asyncio.Task` 在 `handle_tunnel` 中创建，**不**加入 `FIRST_COMPLETED` 等待集合。理由：若 socket 创建失败（路径冲突、权限拒绝等），加入 FIRST_COMPLETED 会导致 task 立即返回并误触发整个 tunnel 关闭。正确做法是在 `try/finally` 中独立管理：tunnel 主循环（`ws_task` 或 `pty_task` 之一）结束时，在 `finally` 中显式 `signal_listener_task.cancel()`，再 `await` 等待清理。这样 IPC 通道初始化或运行时的异常不会牵连数据通道。

---

### 层 3：浏览器端 tunnel-controller.ts

**目标**：解析控制帧并调用 Web Serial `setSignals()`。

当前 `ws.onmessage`（`tunnel-controller.ts` 第 430–446 行）将所有 `ArrayBuffer` 直接写入 `tunnelWriter`。当前代码实现为：

```typescript
state.ws.onmessage = (event) => {
  if (!state.tunnelWriter || state.activeMode !== ACTIVE_MODE.TUNNEL) { ... return; }
  const payload = event.data instanceof ArrayBuffer ? new Uint8Array(event.data) : new Uint8Array();
  // 直接写入 tunnelWriter
  void state.tunnelWriter.write(payload);
};
```

升级后变为：

```typescript
state.ws.onmessage = (event) => {
  const raw = event.data instanceof ArrayBuffer ? new Uint8Array(event.data) : new Uint8Array();
  if (raw.length === 0) return;
  const type = raw[0];
  const payload = raw.subarray(1);

  if (type === 0x00) {
    // 数据帧，行为不变
    if (!state.tunnelWriter || state.activeMode !== ACTIVE_MODE.TUNNEL) return;
    wsToSerialBytes += payload.length;
    wsToSerialChunks += 1;
    // ... 日志逻辑不变 ...
    void state.tunnelWriter.write(payload);
  } else if (type === 0x01 && raw.length >= 3) {
    // 控制信号帧
    const dtr = raw[1] === 1;
    const rts = raw[2] === 1;
    void state.serialPort?.setSignals?.({
      dataTerminalReady: dtr,
      requestToSend: rts,
    });
  }
  // type === 0x02 (signal-in) 暂不处理
};
```

`setSignals()` 是 async，此处 `void` 是有意为之——与 ioctl 调用者之间隔着 WebSocket RTT，无法同步等待，fire-and-forget 是唯一可行模式（详见风险分析）。

`serial-runtime.ts` 的 `SerialPortLike.setSignals`（第 21–25 行）已声明为可选方法，调用前的 `?.` 安全检查天然兼容不支持信号的设备（iOS、Android Chrome、无 Web Serial 的环境）。

**serial→ws 方向（`runTunnelBridge`）**：`state.ws.send(value)` 当前发送裸字节（第 281 行），升级后改为 `state.ws.send(prependTypeByte(0x00, value))`，其中 `prependTypeByte` 构造一个带 `0x00` 前缀的新 `Uint8Array`。此改动对 `runTunnelBridge` 以外的逻辑无影响。

---

## 权衡分析

### 与独立子协议路径的对比

另一种方案是为控制信号单独开一个 WebSocket endpoint（如 `/tunnel/signals`）。优点：数据通道与信号通道完全解耦，不影响现有帧格式。缺点：需要维护两个 WebSocket 连接的生命周期同步，连接失败/重连时的边界条件更复杂；且 MOTTY 当前的单会话排他锁（`TunnelSessionRegistry`）需要跨两个连接扩展。

相比之下，type 前缀方案只扩展一个连接，运维复杂度低，优先选用。

### 与 PTY master 侧 ioctl 的对比

理论上可以在 server 进程内直接对 PTY master fd 发 `TIOCMSET`，无需 shim IPC。实际上 Linux PTY master 对 modem control ioctl 的支持同样受限，`TIOCMSET` 对 master 的语义是"设置 slave 可读的 modem status 寄存器"，并不驱动任何外部引脚，且此路径依然无法把信号传到浏览器侧的真实 UART。因此 shim IPC 是必要的。

### `Bl616SyncProxy` 的影响

`server/bl616_proxy.py` 的 `Bl616SyncProxy.from_pty`（第 15–24 行）检测 PTY→WS 方向的 `0x55` sync 字节；`from_ws`（第 26–43 行）在 `ack_sent` 状态下搜索并过滤浏览器发来的 `0x4f4b` ACK。

**帧化后的调用顺序**：

- **PTY→WS**：server 先调用 `proxy.from_pty(raw_pty_bytes)`，得到 `forwarded`，再构造 `b'\x00' + forwarded` 发送。proxy 始终处理无前缀的裸字节，`0x55` 检测不受影响。
- **WS→PTY**：server 收到帧后先剥离 type 字节（`payload = frame[1:]`），再调用 `proxy.from_ws(payload)`，写入 PTY。proxy 的 `0x4f4b` 搜索同样处理无前缀裸字节，不受影响。
- **信号帧（type=0x01）**：在 server 侧路由到 Unix socket 发送逻辑，完全绕过 proxy，不写 PTY，无交互。

两层机制的职责边界严格分离，无冲突。

---

## 风险分析

### 1. WebSocket RTT 延迟与信号时序

**esptool `ClassicReset` 序列**（来源：[esptool/reset.py](https://github.com/espressif/esptool/blob/master/esptool/reset.py)）共 5 次 ioctl：

```
D0(DTR=false) → R1(RTS=true) → sleep(100ms) → D1(DTR=true) → R0(RTS=false) → sleep(50ms) → D0(DTR=false)
```

（与 `frontend/serial-runtime.ts` 第 127–133 行的 `enterBootloaderMode` 实现完全一致。）

tunnel 路径每次 ioctl 新增的端到端延迟链为：

```
ioctl → shim Unix socket write (2–3 μs) → server asyncio (~1 ms) → WS send (~1 ms) → 网络 RTT → 浏览器 setSignals()
```

- **Unix domain socket**：进程间内存拷贝，延迟 2–3 μs，可忽略。
- **server asyncio 调度**：event loop 下一次 `await` 切换，典型 < 1 ms。
- **网络 RTT**：局域网 1–5 ms，`adb reverse` / USB 隧道 5–15 ms，移动网络 30–80 ms。

**分析**：两个关键时间窗口（100 ms 和 50 ms）是 esptool 自身的 `sleep()`，在工具进程本地执行，不受 RTT 影响。RTT 只影响**信号到达浏览器**的绝对时刻，相当于整个序列被"向后平移"了一个 RTT。

真正的风险是：同一个时间步内连续的两个 ioctl（如 `D0→R1` 之间无 sleep）在浏览器侧的到达间隔取决于两次 WS 帧的发送间隙，在高负载或拥塞网络下可能反序或合并。但 esptool `ClassicReset` 对这两个信号的同步性要求不高（电路容差通常在数十 ms 量级），局域网场景风险可接受。

**移动网络场景**：若 RTT 超过 30 ms，信号脉冲的绝对时序抖动较大，但实测数据缺失。**P3 阶段须在真实 ESP32 + 移动网络条件下测量实际复位成功率。**

**缓解（可选）**：可在 shim 侧合并极短时间内（< 10 ms）的多次 ioctl 为单个 IPC 包，减少帧数；server 侧可对同一 session 的信号帧做防抖（debounce window 5 ms）。建议仅在 P3 实测发现问题时再引入。

### 2. shim IPC 通道生命周期

socket 路径基于 server 监听 port（如 `/tmp/motty-signals-port-8765.sock`），同一 server 进程多次 tunnel session 重建使用相同路径，`unlink` 后立即 `bind` 是常规模式。

- **同 server 多 session**：tunnel 1 断开后 server `unlink` socket；tunnel 2 建立后 `bind` 同一路径。shim 端的旧 fd 被 server 关闭时收到 `ECONNRESET`，下次 ioctl 触发 `ensure_signal_sock()` 重连即可。
- **server 重启（同 port）**：shim 的 fd 在 server 关闭时收到 `EPIPE`/`ECONNRESET`，重连到同一路径成功。env var 仍然有效，无需用户重新 export。
- **server 重启（换 port）**：env var 失效，用户需重新 export。可接受（属于明显的运维变更）。

工具进程崩溃（连接关闭）由 server 侧 `recv()` 返回 0 检测，正常清理对应 socket fd，无泄漏。tunnel session 结束时 server 主动关闭 Unix socket，shim 后续 `send()` 将得到 `EPIPE` 或 `ECONNRESET`，`send(..., MSG_DONTWAIT)` 失败时静默降级为当前的吞掉行为，不会导致工具崩溃，但信号丢失。

### 3. 协议升级的部署一致性

type 前缀格式要求前后端同步升级。通过 WebSocket 子协议协商可以缓解，但增加了握手逻辑。若选择不协商而强制升级，需要确保 server 和前端作为同一发布单元同步部署（MOTTY 目前的设计是 server 内嵌 static 文件，天然同步，风险较低）。

### 4. `setSignals()` 的平台可用性

- **桌面 Chrome**：稳定支持，已在 `enterBootloaderMode` 中使用。
- **iOS Safari / iOS Chrome**：无 Web Serial 支持，整个 tunnel 功能不可用，信号透传无意义。
- **Android Chrome 稳定版**：Web Serial 不支持 USB 串口（已验证，见 CLAUDE.md 约束）。

`?.` 调用链保证在不支持 `setSignals` 的环境下静默跳过，不引入新的兼容性问题。

---

## 与现有方案的关系

### Boot Mode Tunnel（`proposal-monitor-tunnel-bootloader-signal.md`）

当前 Boot Mode Tunnel（`tunnel-controller.ts` 第 454–466 行）在 tunnel 建立时由浏览器端主动调用 `enterBootloaderMode()`，这是一次性的初始化动作，由用户触发。本方案的控制信号透传是持续的、由工具进程按需发出的，二者互补而非冲突。

Boot Mode Tunnel 启用后，`enterBootloaderMode` 仍由浏览器侧调用（现有路径不变）；后续 esptool 烧录过程中发出的额外 DTR/RTS 操作（如 stub 加载后的再次复位）则通过本方案的信号帧传递。

**潜在冲突点**：Boot Mode Tunnel 的 `enterBootloaderMode` 在建立 tunnel 时由浏览器发出 `setSignals()` 序列，此时 server 侧 Unix socket 已在监听。若恰好有 shim 进程在相同时刻发出信号帧，server 可能同时处理两个信号来源（浏览器主动 + shim IPC）。在正常使用流程下（先建立 Boot Mode Tunnel → 再启动工具），时序不重叠；文档应在使用说明中明确这一操作顺序。

### BL616 本地烧录（路径 A）

浏览器直接通过 Web Serial 操作本地 BL616（`bflbtool.js`），不经过 tunnel，不受本方案影响。

### BL616 服务端烧录（路径 B，BLFlashCommand via tunnel）

`Bl616SyncProxy`（`server/bl616_proxy.py`）处理 BLFlashCommand 的 0x55 sync 握手，本方案在数据通道之外增加信号通道，两个机制正交。BLFlashCommand 的 DTR/RTS 控制 CHIP_EN/BOOT 脚的操作经 shim IPC 到达浏览器 `setSignals()`，补全了当前路径 B 中缺失的复位链路。

---

## 实施阶段建议

| 阶段 | 内容 | 优先级 |
|------|------|--------|
| P0 | shim IPC 通道：扩展 `ioctl_tty_shim.c`，维护本地 `modem_bits` 状态，TIOCMBIS/TIOCMBIC 正确位运算；在首次 TIOCM* 拦截时建立 Unix SOCK_STREAM 连接并发送 3 字节信号包；server 端 `TunnelBridge` 新增协程监听并打印日志 | 基础验证 |
| P1 | WebSocket 帧格式升级：PTY→WS 加 `0x00` 前缀，WS→PTY 剥离 type 字节后再传 proxy，server→browser 信号帧 `0x01` | 核心功能 |
| P2 | 浏览器端 `ws.onmessage` 解析 type 字节，`type=0x01` 时调用 `setSignals()`；`runTunnelBridge` 的 `ws.send()` 改为带 `0x00` 前缀 | 端到端打通 |
| P3 | 实测 ESP32 + esptool tunnel 自动复位（局域网 + 移动网络），记录复位成功率；如需调整，引入 shim 侧合并窗口或 server 侧 debounce | 验证 + 调优 |
| P4 | browser→server 信号帧（`0x02`，`getSignals()` 回报），可选 | 扩展能力 |

P0–P3 完成后，ESP32 esptool tunnel 路径的核心场景（自动进入下载模式烧录）即可工作。

---

## 架构审查注记

**审查日期：** 2026-05-02

### 审查结论

方案整体架构合理，三层分解清晰，与现有代码契合度高。以下为审查过程发现的关键问题和补充：

### 1. shim 未处理 TIOCMBIS / TIOCMBIC 的位运算

**原文问题**：原 proposal 仅描述"读出新的 modem bits"，未说明三种 ioctl 语义的差异。

**现状**：`ioctl_tty_shim.c` 当前对三者一律 `return 0`，无任何状态维护。扩展时若不区分 `TIOCMBIS`（置位）和 `TIOCMBIC`（清位），直接将 `arg` 作为绝对值使用，将导致信号状态计算错误。esptool 的 `ClassicReset` 使用 `pyserial` 的 `setDTR()`/`setRTS()`，底层实际调用 `TIOCMBIS`（置位）和 `TIOCMBIC`（清位），而非 `TIOCMSET`（赋值）。必须在 shim 中维护 `static int modem_bits` 并正确执行位运算。已在方案中补充伪代码。

### 2. Unix socket 生命周期绑定到 tunnel session，而非 pty_runtime

**原文问题**：原文将 Unix socket 的创建写在"`pty_runtime` 初始化阶段"。

**修正**：socket 应在 `TunnelBridge` 的 tunnel session 建立时创建，断开时销毁。`pty_runtime` 的生命周期长于单次 tunnel session，在无 WebSocket 连接时持续接受信号毫无意义。此修正已写入方案正文。

### 3. 工具进程不由 server spawn，MOTTY_SIGNAL_SOCK 传递路径需明确

**原文问题**：原文未说明环境变量如何到达工具进程。

**现状**：esptool 等工具由用户手动在另一终端启动（不是 server `spawn` 的子进程），server 无法直接注入环境变量。解决方案：server 在 tunnel session 建立时将 socket 路径打印到日志，用户在启动工具前手动 `export MOTTY_SIGNAL_SOCK=...`。此细节已写入方案正文。

### 4. Bl616SyncProxy 与帧化的交互顺序已明确验证无冲突

阅读 `bl616_proxy.py` 代码后确认：proxy 的 `from_pty()` 和 `from_ws()` 处理的是裸字节（type 字节剥离在 server `ws_to_pty` / `pty_to_ws` 层完成），proxy 从未看到 `0x00` 前缀，`0x55` 和 `0x4f4b` 的检测逻辑完全不受帧化影响。

### 5. esptool 实际使用 TIOCMBIS / TIOCMBIC，时序窗口分析已更新

通过查阅 [esptool/reset.py](https://github.com/espressif/esptool/blob/master/esptool/reset.py) 确认 `ClassicReset` 序列为 `D0|R1|W100ms|D1|R0|W50ms|D0`，共 5 次 ioctl。100 ms 和 50 ms 的时间窗口在工具进程本地 `sleep()` 中度过，RTT 仅影响信号到达浏览器的绝对时刻，不压缩脉冲宽度。局域网场景下延迟预算充裕；移动网络场景的实测验证保留在 P3 阶段。

### 6. signal-in（0x02，browser→server）的必要性判断

`getSignals()` 返回 CTS/DSR/DCD/RI 等输入信号。esptool 在正常烧录流程中不读取这些信号（仅需 DTR/RTS 输出）。`signal-in` 对当前核心场景无贡献，保留在 P4 作为可选扩展是合理的判断。

### 方案认可

P0–P3 路径技术上可行，代码改动范围清晰（仅涉及 `ioctl_tty_shim.c`、`server/tunnel.py`、`frontend/tunnel-controller.ts` 三个文件），不影响现有 BL616 本地烧录路径（路径 A）。建议按阶段实施，P3 真机实测前不引入防抖等复杂度。

---

## 二轮架构审查注记

**审查日期：** 2026-05-02（二轮）

二轮审查针对一轮通过后的方案细节进行了对比代码的深入检查，发现并修正以下问题：

### 7. WebSocket 写入并发安全（阻塞性问题，已修正）

**问题**：本方案引入 `signal_listener` 协程作为第二个 WS 写入源，与原有 `pty_to_ws` 协程并发。aiohttp 的 `WebSocketResponse.send_bytes()` **不保证多协程并发安全**，在背压等待点可能交错破坏 WS 帧边界。

**修正**：在 `TunnelBridge.__init__` 中创建 `self._ws_write_lock = asyncio.Lock()`，所有 `ws.send_bytes()` 调用必须包裹在 `async with self._ws_write_lock:` 中。已写入正文。

### 8. signal_listener 不应加入 FIRST_COMPLETED（已修正）

**问题**：原方案将 signal_listener task 加入 `asyncio.wait(..., return_when=FIRST_COMPLETED)`。若 Unix socket 创建失败（路径冲突、权限拒绝），此 task 立即返回会误触发整个 tunnel 关闭，使 IPC 故障牵连数据通道。

**修正**：signal_listener 作为独立 task 在 `try/finally` 中管理，不参与 FIRST_COMPLETED 决定；tunnel 主循环结束时显式 cancel 并 `await` 清理。已写入正文。

### 9. socket 路径命名改用 port（已修正）

**问题**：原方案用 `/tmp/motty-signals-{pid}.sock`，但用户通常通过 port 识别 server，PID 需 `pgrep` 查询，不便于发现。

**修正**：改为 `/tmp/motty-signals-port-{port}.sock`，用户可基于启动参数预先推算路径并写入工具脚本。已写入正文。

### 10. bl616_proxy.from_pty 不变换数据（澄清）

**问题**：原方案描述 "proxy 处理完裸 PTY 数据后，server 才在返回值前追加 `0x00`"，暗示 proxy 是数据 transform。

**实情**：`from_pty` 永远 `return data`（`bl616_proxy.py` 第 24 行），不变换字节，仅在检测到 `0x55` sync 时通过 `os.write(master_fd, SYNC_ACK)` 注入伪造 ACK 作为副作用。注入的 ACK 字节会经由 PTY readable 事件再次进入 `from_pty`，再次通过同样路径发往 WS。已修正描述精度。

### 实施约束更新

- **WS 写入**必须经 `_ws_write_lock`，所有相关 stage（Phase 3 数据前缀、Phase 3 信号帧、Phase 6 0x02 帧解析）都需遵守
- **signal_listener task** 在 `handle_tunnel` 的 `finally` 中独立 cancel
- **socket 路径**统一为 port 形式
