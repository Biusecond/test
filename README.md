# 文件下发协议实现方案

## 概述

这是一个完整的Java实现，用于处理基于TCP协议的文件下发功能。实现了协议规范中定义的所有要求，包括：

- ✅ 完整的协议消息封装（0x11、0x12、0x13、0x14、0xF9）
- ✅ 串行传输控制（同一时间只能传输一个文件）
- ✅ 幂等性保证（支持重试和重复发送）
- ✅ MD5校验支持
- ✅ 数据转义处理
- ✅ 超时和重试机制
- ✅ TCP服务端实现
- ✅ 文件内容为Java对象（非真实文件）

## 核心类说明

### 1. ProtocolConstants.java
协议常量定义，包括指令码、执行结果、转义字符等。

### 2. ProtocolMessage.java
协议消息封装类，提供：
- 消息构建（文件名、文件块、响应等）
- 消息解析
- 数据转义/反转义
- 消息序列化

### 3. FileData.java
文件数据对象，支持：
- 文件内容存储（字节数组）
- MD5校验码生成
- 传输文件名生成

### 4. FileTransferSession.java
文件传输会话，管理单个文件的传输状态：
- 状态机（INIT → SENDING_FILENAME → SENDING_BLOCKS → COMPLETED/FAILED）
- 块号管理
- 进度跟踪
- 超时检测

### 5. FileTransferManager.java ⭐️ 核心类
文件传输管理器，实现关键功能：

#### 串行传输控制
```java
private final ReentrantLock transferLock = new ReentrantLock();
private final AtomicReference<FileTransferSession> currentSession = new AtomicReference<>();
```
使用锁机制保证同一时间只能有一个文件在传输。

#### 幂等性保证
- 支持块的重复发送（`resendCurrentBlock`）
- 会话状态跟踪（防止重复创建）
- 自动重试机制（可配置重试次数）

#### 完整传输流程
```java
public TransferResult transferFile(FileData fileData, int blockSize, MessageSender sender)
```
实现了协议规范中定义的三个步骤：
1. 发送文件名（0x11 → 0x12）
2. 发送文件块（0x13 → 0x14，循环）
3. 传输完成（0xF9）

### 6. FileTransferServer.java
TCP服务端实现：
- 多客户端连接处理
- 消息接收和发送
- 协议解析

## 使用示例

### 示例1: 启动服务器

```java
FileTransferManager manager = new FileTransferManager(30000, 3);
FileTransferServer server = new FileTransferServer(8888, manager);
server.start();
```

### 示例2: 客户端触发文件传输

```java
// 1. 创建文件数据对象（非真实文件）
String content = "测试文件内容";
FileData fileData = new FileData(
    "test_file.txt",
    content.getBytes(StandardCharsets.UTF_8),
    true  // 使用MD5校验
);

// 2. 创建传输管理器
FileTransferManager manager = new FileTransferManager();

// 3. 开始传输（自动处理整个流程）
FileTransferManager.MessageSender sender = createMessageSender();
FileTransferManager.TransferResult result = manager.transferFile(
    fileData, 
    4096,  // 块大小
    sender
);

if (result.isSuccess()) {
    System.out.println("传输成功！");
}
```

### 示例3: 手动控制传输流程

```java
// 1. 创建会话
FileTransferSession session = manager.startTransfer(fileData, 4096);

// 2. 发送文件名
ProtocolMessage filenameMsg = manager.sendFilename(session);
// ... 发送到客户端并等待响应
manager.handleFilenameResponse(session, responseResult);

// 3. 发送文件块
while (hasMoreBlocks) {
    ProtocolMessage blockMsg = manager.sendNextBlock(session);
    // ... 发送到客户端并等待响应
    hasMoreBlocks = manager.handleBlockResponse(session, blockNumber, result);
}

// 4. 处理传输完成
manager.handleTransferComplete(session, completeResult);
```

## 关键特性详解

### 1. 串行传输控制

**需求**: "同一时间，只能发送一个文件，即文件发送只能串行发送"

**实现**:
```java
public FileTransferSession startTransfer(FileData fileData, int blockSize) {
    if (!transferLock.tryLock()) {
        throw new IllegalStateException("已有文件正在传输");
    }
    try {
        // 创建新会话
        currentSession.set(session);
    } finally {
        transferLock.unlock();
    }
}
```

使用`ReentrantLock`和`AtomicReference`确保：
- 同一时间只有一个活跃会话
- 并发请求会被拒绝
- 线程安全

### 2. 幂等性保证

**需求**: "要保证整个操作的幂等性"

**实现机制**:

1. **文件名阶段幂等**
   - 如果文件已存在（0x12返回2），直接返回成功
   - 不重复创建会话

2. **文件块阶段幂等**
   - 支持块的重复发送（`resendCurrentBlock`）
   - 块号验证确保顺序性
   - 失败自动重试（最多3次）

3. **会话状态跟踪**
   - 记录所有会话历史
   - 防止重复操作

```java
// 重发机制
public ProtocolMessage resendCurrentBlock(FileTransferSession session) {
    int currentBlock = session.getCurrentBlockNumber();
    byte[] blockData = session.getBlockData(currentBlock);
    return ProtocolMessage.buildSendBlock(currentBlock, blockData);
}
```

### 3. 协议细节处理

#### 块大小处理
```java
// 支持1-65535字节的块大小
public static final int MAX_BLOCK_SIZE = 65535;
```

#### 文件名格式
```java
// 不带MD5: filename.ext
// 带MD5: filename_md5.ext
public String getTransferFilename() {
    if (useMD5) {
        return name + "_" + calculateMD5(content) + extension;
    }
    return filename;
}
```

#### 空块处理
```java
// 当最后一个块大小等于指定块大小时，需要发送空块
if (lastBlockData.length == session.getBlockSize()) {
    manager.sendEmptyBlock(session);
}
```

#### 数据转义
```java
private static byte[] escapeData(byte[] data) {
    for (byte b : data) {
        if (b == 0x7D || b == 0x7E) {
            baos.write(0x7D);
            baos.write(b ^ 0x20);
        } else {
            baos.write(b);
        }
    }
}
```

## 协议流程图

```
开始
  ↓
发送文件名 (0x11)
  ↓
接收响应 (0x12)
  ↓
成功? ─NO→ 失败
  ↓ YES
初始化块号=1
  ↓
发送文件块 (0x13)
  ↓
接收响应 (0x14)
  ↓
成功? ─NO→ 重试
  ↓ YES
块号+1
  ↓
还有数据? ─YES→ 返回发送文件块
  ↓ NO
接收完成消息 (0xF9)
  ↓
成功? ─YES→ 成功
  ↓ NO
失败
```

## 配置参数

```java
// 默认块大小: 8KB
DEFAULT_BLOCK_SIZE = 8192

// 最大块大小: 64KB-1
MAX_BLOCK_SIZE = 65535

// 最大重试次数: 3次
MAX_RETRY_COUNT = 3

// 超时时间: 30秒
TIMEOUT_SECONDS = 30
```

## 错误处理

### 常见错误及原因

1. **0x12返回失败**
   - 文件名不正确
   - 文件保存过程发生错误

2. **0x14返回失败**
   - 块号不连续
   - 写文件失败
   - 文件校验失败

3. **0xF9返回失败**
   - 文件格式错误
   - MD5校验失败

### 重试机制

```java
// 自动重试，每次重试间隔递增
int retryCount = 0;
while (retryCount <= maxRetryCount) {
    try {
        // 执行传输
    } catch (Exception e) {
        retryCount++;
        Thread.sleep(1000 * retryCount);
        session.resetBlockNumber();
    }
}
```

## 测试运行

### 编译
```bash
javac *.java
```

### 运行示例
```bash
# 示例1: 启动服务器
java FileTransferExample

# 示例2: 客户端传输
# 修改main方法调用 exampleClientTransfer()

# 示例3: 幂等性和串行测试
# 修改main方法调用 exampleIdempotencyAndSerial()

# 示例4: 完整传输流程
# 修改main方法调用 exampleCompleteTransfer()
```

## 扩展建议

1. **持久化**: 将会话信息持久化到数据库
2. **监控**: 添加传输进度监控和统计
3. **日志**: 集成日志框架（如SLF4J）
4. **安全**: 添加身份认证和加密传输
5. **集群**: 支持分布式部署（使用Redis存储会话）

## 注意事项

1. 这是TCP服务端实现，等待客户端连接
2. 文件内容存储在内存中（Java对象），适合小文件
3. 对于大文件，建议改用流式处理
4. 生产环境建议添加完善的日志和监控
5. 根据网络情况调整块大小和超时时间

## 许可证

本实现仅供参考学习使用。
