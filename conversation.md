# 对话记录 - WebSocket + STOMP 通知系统构建

**日期**: 2026-06-07
**项目**: 拥抱妈妈·爱在平安

---

## 用户需求

> 项目中无实时推送能力。请构建 WebSocket + STOMP 通知系统：支持妈妈回复实时推送、拥抱成就解锁弹窗、公益贡献变化通知。需实现心跳保活、断线重连、离线消息队列（Redis）、多设备会话同步，以及免打扰时段配置。

---

## 实现方案

### 技术选型
- **后端**: Spring Boot WebSocket + STOMP 协议
- **消息代理**: 简单内存代理（可扩展为 RabbitMQ/ActiveMQ）
- **离线消息/会话存储**: Redis
- **持久化**: MySQL 存储通知记录和用户设置
- **前端**: 微信小程序原生 WebSocket + 手动 STOMP 帧封装

### 核心功能实现

#### 1. 三种业务通知
| 通知类型 | 触发时机 | 说明 |
|---------|---------|------|
| MOTHER_REPLY | 妈妈发送新回复时 | 实时推送温暖消息提醒 |
| ACHIEVEMENT_UNLOCKED | 解锁新公益成就时 | 弹窗展示成就详情 |
| WELFARE_CONTRIBUTION | 公益贡献值更新时 | 通知贡献变化 |

#### 2. 连接保障机制
- **心跳保活**: 每10秒客户端发送心跳，服务端更新会话状态
- **断线重连**: 指数退避策略（3s, 6s, 9s...），最多重试10次
- **离线消息队列**: Redis List 存储，7天过期，最多100条
- **多设备同步**: 同一用户多设备同时在线时，消息推送到所有会话

#### 3. 免打扰配置
- 支持配置免打扰开关和时段
- 支持跨天时段（如 22:00 - 08:00）
- 各类通知可独立开关
- 震动、声音可独立配置

---

## 创建/修改的文件清单

### 后端 (Spring Boot)

#### 依赖配置
- `pom.xml` - 添加 spring-boot-starter-websocket、spring-messaging、spring-boot-starter-data-redis 依赖

#### 配置文件
- `src/main/resources/application.yml` - 添加 Redis、WebSocket 配置项
- `src/main/java/com/hugmom/back/config/WebSocketConfig.java` - STOMP 消息代理配置
- `src/main/java/com/hugmom/back/config/StompAuthChannelInterceptor.java` - STOMP 认证拦截器
- `src/main/java/com/hugmom/back/config/WebSocketEventListener.java` - WebSocket 连接事件监听
- `src/main/java/com/hugmom/back/config/RedisConfig.java` - Redis 序列化配置

#### 实体类
- `src/main/java/com/hugmom/back/entity/Notification.java` - 通知实体
- `src/main/java/com/hugmom/back/entity/NotificationSetting.java` - 通知设置实体
- `src/main/java/com/hugmom/back/entity/UserSession.java` - 用户会话实体
- `src/main/java/com/hugmom/back/common/NotificationType.java` - 通知类型常量

#### DTO
- `src/main/java/com/hugmom/back/dto/websocket/WsMessage.java` - WebSocket 消息包装
- `src/main/java/com/hugmom/back/dto/websocket/HeartbeatMessage.java` - 心跳消息

#### 数据层
- `src/main/java/com/hugmom/back/mapper/NotificationMapper.java` - Mapper 接口
- `src/main/resources/mapper/NotificationMapper.xml` - SQL 映射
- `database/schema.sql` - 新增通知表、通知设置表

#### 服务层
- `src/main/java/com/hugmom/back/service/NotificationService.java` - 服务接口
- `src/main/java/com/hugmom/back/service/impl/NotificationServiceImpl.java` - 核心服务实现

#### 控制层
- `src/main/java/com/hugmom/back/controller/NotificationController.java` - REST + WebSocket 控制器

#### 业务集成
- `src/main/java/com/hugmom/back/service/impl/EchoServiceImpl.java` - 在妈妈回复、成就解锁、公益贡献处添加通知触发

---

### 前端 (微信小程序)

- `utils/websocket.ts` - WebSocket + STOMP 客户端工具类（心跳、重连、订阅）
- `utils/api.ts` - 添加通知相关 API 接口

---

## 数据库变更

### 新增表
1. `hm_notification` - 通知消息表
2. `hm_notification_setting` - 通知设置表

详见 `database/schema.sql` 中第 12、13 表。

---

## 编译验证

后端代码已通过 Maven 编译验证：
```
[INFO] BUILD SUCCESS
```

---

## 架构图

```
┌─────────────────────────────────────────────────────────────┐
│                     微信小程序前端                            │
│  ┌───────────────────────────────────────────────────────┐  │
│  │  websocket.ts (STOMP 客户端)                           │  │
│  │  - 心跳保活 / 断线重连 / 消息订阅                       │  │
│  └───────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼ ws://host:8080/ws
┌─────────────────────────────────────────────────────────────┐
│                  Spring Boot 后端                            │
│  ┌─────────────────┐  ┌─────────────────┐  ┌────────────┐ │
│  │  WebSocketConfig│  │  Stomp 认证拦截   │  │ 事件监听    │ │
│  └─────────────────┘  └─────────────────┘  └────────────┘ │
│  ┌───────────────────────────────────────────────────────┐  │
│  │          NotificationService (核心服务)                 │  │
│  │  - 会话管理 / 离线消息 / 免打扰检查 / 多设备同步          │  │
│  └───────────────────────────────────────────────────────┘  │
│  ┌─────────────────┐              ┌─────────────────┐      │
│  │  MySQL 持久化    │              │  Redis 缓存      │      │
│  │  (通知/设置)     │              │  (会话/离线消息)  │      │
│  └─────────────────┘              └─────────────────┘      │
└─────────────────────────────────────────────────────────────┘
```

---

## 前端使用示例

```typescript
import { wsClient } from '@/utils/websocket'

// 连接 WebSocket
await wsClient.connect()

// 订阅特定类型通知
wsClient.subscribe('MOTHER_REPLY', (notification) => {
  console.log('收到妈妈回复:', notification)
  // 展示弹窗或震动反馈
})

// 全局监听所有消息
wsClient.onMessage((notification) => {
  console.log('收到通知:', notification)
  // 更新未读消息数等
})

// 断开连接
wsClient.disconnect()
```

---

## 部署注意事项

1. **Redis**: 需启动 Redis 服务，默认配置 localhost:6379
2. **数据库**: 执行 `database/schema.sql` 中的新增表
3. **Nginx**: 生产环境需配置 WebSocket 反向代理，开启 `Upgrade` 和 `Connection` 头
4. **HTTPS**: 生产环境建议使用 wss 协议，需配置 SSL 证书

---

## 后续可扩展

1. 消息推送回执机制
2. 消息已读状态多设备同步
3. 消息撤回功能
4. 集成厂商推送通道（极光、个推等）作为离线补偿
5. 消息中心聚合页面
