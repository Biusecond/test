# 文件下发服务端架构图

## 核心组件

```
FileTransferServer (TCP服务端主类)
├── FileTransferState (状态管理)
│   ├── ReentrantLock (串行发送保证)
│   ├── AtomicBoolean (传输状态)
│   └── ConcurrentHashMap (会话管理)
├── FileTransferMessage (消息封装)
│   ├── 协议指令 (0x11,0x12,0x13,0x14,0xF9)
│   └── 消息序列化 (ByteBuffer)
└── FileContentProcessor (文件处理)
    ├── 文件分块 (splitIntoBlocks)
    ├── MD5校验 (calculateMD5)
    └── 文件类型验证 (isSupportedFileType)
```

## 文件传输流程

```
1. 客户端连接
   ↓
2. 发送文件名 (0x11)
   ├── 块大小(2B) + 文件名(nB)
   ↓
3. 文件名响应 (0x12)
   ├── 执行结果(1B): 1成功/0失败/2文件已存在
   ↓
4. 发送文件内容 (0x13)
   ├── 块号(2B) + 数据内容
   ↓
5. 内容响应 (0x14)
   ├── 块号(2B) + 执行结果(1B): 1成功/0失败
   ↓
6. 传输完成 (0xF9)
   ├── 执行结果(1B): 1发送成功/0发送失败
```

## 幂等性保证机制

```
会话管理
├── 会话ID (UUID)
├── 状态检查 (isTransferring)
├── 重复发送检测 (activeSessions)
└── 断点续传 (validateBlockNumber)

串行发送保证
├── ReentrantLock 互斥锁
├── 同一时间只能传输一个文件
└── 自动清理超时会话
```

## 关键特性

- **线程安全**: 使用ReentrantLock和AtomicBoolean保证并发安全
- **幂等性**: 支持重复发送和断点续传
- **串行发送**: 确保同一时间只能传输一个文件
- **错误处理**: 完整的错误码和异常处理机制
- **资源管理**: 自动清理超时会话和连接