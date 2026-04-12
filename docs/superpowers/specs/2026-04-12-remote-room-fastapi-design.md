# 远程双人房间联机设计文档

## 1. 目标

在现有本地双人小游戏原型的基础上，完成下一阶段的最小远程联机能力建设，使两台 Android 设备可以通过自建后端进行房间同步和对局推进。

本阶段目标是“能跑通远程房间链路”，而不是做完整线上产品。重点是把当前本地内存状态流，替换为“服务端真相源 + 客户端同步渲染”的架构。

本阶段完成后，应支持以下演示流程：

- 玩家 A 创建远程房间
- 玩家 B 通过房间码加入房间
- 双方准备状态实时同步
- 房主开始游戏
- 服务端推进固定 3 局对局
- 双方客户端接收同一份房间快照并渲染结果

## 2. 范围

### 2.1 本阶段包含

- 新建独立服务端项目
- 服务端技术栈采用 `Python + FastAPI + WebSocket`
- 服务端使用内存管理房间和对局状态
- Android 客户端新增远程仓库实现
- Android 客户端通过 HTTP 创建/加入房间
- Android 客户端通过 WebSocket 接收房间状态广播
- 房间状态、准备状态、开始游戏、继续下一局由服务端统一推进
- 保持现有 Compose + ViewModel + Repository 架构不被推翻

### 2.2 本阶段不包含

- 用户登录与账号体系
- 数据库存储
- Redis
- 多实例部署
- 断线重连恢复
- 房主转移
- 房间长期持久化
- 二维码设备绑定
- 设备反馈回传
- 安全加固和正式生产配置

## 3. 技术选型

### 3.1 客户端

- Android
- Kotlin
- Jetpack Compose
- ViewModel + StateFlow
- 继续使用现有 `GameRepository` 抽象
- HTTP 建议使用 `Retrofit + OkHttp`
- WebSocket 建议使用 `OkHttp WebSocket`
- JSON 序列化建议使用 `kotlinx.serialization`

### 3.2 服务端

- Python 3.12
- FastAPI
- Uvicorn
- Pydantic
- FastAPI 原生 WebSocket
- 单进程内存房间管理

### 3.3 选择理由

针对“快速自由项目，能跑就行”的要求，`FastAPI + WebSocket + 内存状态` 是实现成本最低、联调速度最快的方案。其不足是服务重启后房间丢失、后续扩展能力有限，但这些问题均不属于本阶段阻塞项。

## 4. 架构结论

### 4.1 总体架构

本阶段采用以下结构：

- Android UI 层：负责展示界面、接收用户操作
- Android ViewModel 层：负责消费远程房间快照并生成 UI 状态
- Android Repository 层：屏蔽本地模式与远程模式差异
- FastAPI 服务端：房间真相源，统一处理状态推进
- WebSocket 广播层：向房间内所有在线玩家推送最新房间快照

### 4.2 真相源原则

远程模式下，服务端是唯一真相源：

- 客户端不再自行计算房间推进结果
- 客户端不再独立决定回合状态
- 客户端发送“动作请求”
- 服务端更新房间状态
- 服务端广播完整房间快照
- 客户端仅根据快照刷新界面

这样可以避免两台设备本地状态漂移，也为后续加入设备绑定和设备反馈留出稳定接入点。

## 5. Android 侧改造方案

### 5.1 保留现有边界

以下结构继续保留：

- `GameRepository` 接口
- 现有 `RoomViewModel`
- 现有 `MatchViewModel`
- 现有 `Room` / `MatchSession` / `Player` 等领域模型
- 现有本地实现 `LocalGameRepository`

### 5.2 新增远程实现

建议新增：

- `RemoteGameRepository`
- HTTP API 数据模型
- WebSocket 消息模型
- Room DTO 到现有领域模型的映射层

职责如下：

- `RemoteGameRepository`
  - 发起创建房间、加入房间、查询房间请求
  - 建立房间 WebSocket 连接
  - 接收服务端快照并更新 `observeRoom(roomId)`
  - 将用户操作转换为服务端 action 消息

### 5.3 对 ViewModel 的影响

ViewModel 尽量不直接感知网络实现细节，只继续依赖 `GameRepository`。这意味着远程模式应尽量适配当前接口，而不是把网络协议泄漏到页面层。

必要时可对 `GameRepository` 做有限扩展，但原则是：

- 保持接口仍然围绕房间和对局操作
- 不让 ViewModel 直接持有 WebSocket
- 不让页面直接处理协议消息

## 6. 服务端方案

### 6.1 工程结构建议

建议新建独立服务端项目，例如：

- `server/main.py`
- `server/api/rooms.py`
- `server/ws/rooms.py`
- `server/core/models.py`
- `server/core/room_manager.py`
- `server/core/game_service.py`
- `server/core/protocol.py`
- `server/core/errors.py`

### 6.2 核心职责

- `room_manager`
  - 房间创建
  - 房间加入
  - 在线连接管理
  - 房间状态更新
  - 广播快照
- `game_service`
  - 开始比赛
  - 推进三局对战
  - 生成每局结果
  - 汇总最终结果
- `protocol`
  - 定义 HTTP / WebSocket 的统一响应结构

## 7. 协议设计

### 7.1 统一响应结构

HTTP 和 WebSocket 都统一采用：

```json
{
  "code": 200,
  "message": "success",
  "data": {}
}
```

错误时：

```json
{
  "code": 500,
  "message": "room is full",
  "data": null
}
```

协议约定：

- `code = 200` 表示成功
- `code = 500` 表示失败
- `message` 包含失败原因或事件语义
- `data` 承载业务内容

### 7.2 HTTP 接口

建议保留以下最小接口：

- `POST /rooms`
  - 创建房间
  - 入参：`game_id`、`player_name`
  - 出参：`room_id`、`player_id`、房间快照
- `POST /rooms/{room_id}/join`
  - 加入房间
  - 入参：`player_name`
  - 出参：`room_id`、`player_id`、房间快照
- `GET /rooms/{room_id}`
  - 获取房间当前快照
- `GET /health`
  - 健康检查

### 7.3 WebSocket 接口

建议使用：

- `WS /ws/rooms/{room_id}?player_id=...`

客户端向服务端发送 action：

```json
{
  "type": "set_ready",
  "is_ready": true
}
```

```json
{
  "type": "start_match"
}
```

```json
{
  "type": "confirm_next_round"
}
```

```json
{
  "type": "toggle_auto_continue",
  "enabled": true
}
```

服务端统一回包为：

```json
{
  "code": 200,
  "message": "room_snapshot",
  "data": {
    "event": "room_snapshot",
    "room": {}
  }
}
```

### 7.4 快照优先原则

第一阶段 WebSocket 不做复杂增量同步，采用“完整快照广播优先”：

- 任一玩家操作后
- 服务端更新房间状态
- 服务端向房间内所有在线连接广播最新完整房间快照
- 客户端使用最新快照整体刷新本地状态

这样实现更稳定，也更利于联调排错。

## 8. 房间与对局状态

### 8.1 房间状态

建议沿用现有状态语义：

- `WAITING`
- `READY`
- `PLAYING`
- `ROUND_CONFIRMING`
- `FINISHED`

### 8.2 房间规则

- 房间最多两人
- 创建者为房主
- 双方都在房间内时，房间进入可准备状态
- 只有房主可以开始游戏
- 只有双方都已准备才允许开始游戏

### 8.3 对局推进规则

- 固定三局
- 每局结果由服务端生成
- 每局结束后进入 `ROUND_CONFIRMING`
- 若自动继续开启，则由服务端按规则推进下一局
- 第三局结束后直接汇总最终结果

## 9. 客户端与服务端的数据流

标准流程如下：

1. 玩家 A 通过 HTTP 创建房间
2. 服务端返回 `room_id` 和 `player_id`
3. 玩家 A 建立房间 WebSocket
4. 玩家 B 通过 HTTP 加入房间
5. 服务端返回 B 的 `player_id`
6. 玩家 B 建立房间 WebSocket
7. 任一玩家进行操作时，客户端发送 action
8. 服务端更新内存房间
9. 服务端广播完整房间快照
10. 双方客户端刷新 UI

## 10. 错误处理

第一阶段至少覆盖以下错误：

- 房间不存在
- 房间已满
- 玩家不存在
- 非房主启动游戏
- 未全部准备时尝试开始
- 非法状态下继续下一局
- 重复开始比赛
- WebSocket 连接参数不合法

错误返回统一为：

- `code = 500`
- `message` 中写明失败原因
- `data = null`

## 11. 本地联调要求

本阶段完成后，应支持以下联调方式：

- 在本地电脑启动 FastAPI 服务
- 两台 Android 设备连接同一局域网
- 客户端配置服务端地址
- 玩家 A 创建房间
- 玩家 B 加入房间
- 双方观察状态同步是否一致
- 房主开始游戏，验证三局流程是否由服务端统一推进

## 12. 交付结果

本阶段交付应包含：

- 一个可启动的 FastAPI 服务端工程
- Android 客户端远程联机模式
- 房间创建、加入、准备同步、开始游戏、对局推进的基础链路
- 本地双机联调可演示

## 13. 明确不做的事项

为了保证范围可控，本阶段不得额外扩张到以下方向：

- 二维码绑定逻辑
- 设备反馈回传
- 登录系统
- 云数据库
- Redis
- 复杂重连机制
- 正式部署脚本细化
- 安全鉴权

## 14. 后续阶段建议

在本阶段稳定后，后续推荐顺序为：

1. 设备二维码绑定
2. 设备反馈回传
3. 房间重连恢复
4. 状态持久化
5. 部署与运维完善

## 15. 最终结论

本项目下一阶段应先落地“远程房间同步最小可用版”，采用：

- Android 客户端现有架构延续
- 新增 `RemoteGameRepository`
- 新建 `FastAPI + WebSocket` 服务端
- 服务端内存维护房间状态
- 使用 `code / message / data` 统一协议
- `200` 视为成功，`500` 视为失败

该方案最符合当前“快速自由项目，先跑起来”的目标，也为后续设备绑定与设备反馈保留了清晰边界。
