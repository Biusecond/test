# 文件下发系统

基于TCP协议的文件下发系统，实现了重庆创迪科技交通协议标准版的文件下发功能。

## 功能特性

- **串行处理**: 确保同一时间只能发送一个文件
- **幂等性保证**: 支持重试机制，避免重复处理
- **MD5校验**: 支持文件完整性验证
- **错误处理**: 完善的错误处理和重试机制
- **多客户端支持**: 支持多个客户端同时连接
- **协议兼容**: 完全符合协议规范

## 协议说明

### 指令码定义

- `0x11`: 发送文件名
- `0x12`: 文件名发送响应
- `0x13`: 发送文件内容
- `0x14`: 文件内容发送响应
- `0xF9`: 文件发送完毕

### 支持的文件类型

- 播放列表文件 (.lst)
- 图片文件 (.jpg, .jpeg, .bmp, .gif)
- 视频文件 (.wmv)

## 项目结构

```
src/
├── com/filetransfer/
│   ├── protocol/
│   │   ├── FileTransferProtocol.java    # 协议常量定义
│   │   └── FileTransferMessage.java     # 消息类
│   ├── state/
│   │   └── FileTransferState.java       # 状态管理
│   ├── util/
│   │   └── FileTransferUtils.java       # 工具类
│   ├── error/
│   │   └── FileTransferErrorHandler.java # 错误处理
│   ├── server/
│   │   └── FileTransferServer.java      # TCP服务端
│   └── client/
│       └── FileTransferClient.java      # 测试客户端
```

## 使用方法

### 启动服务端

```bash
# 编译项目
javac -d . com/filetransfer/**/*.java

# 启动服务端（默认端口8888）
java com.filetransfer.server.FileTransferServer
```

### 运行测试客户端

```bash
# 运行测试客户端
java com.filetransfer.client.FileTransferClient
```

## 核心功能实现

### 1. 串行处理保证

使用全局锁 `ReentrantLock` 确保同一时间只能有一个文件在传输：

```java
private static final ReentrantLock globalTransferLock = new ReentrantLock();
```

### 2. 幂等性保证

- 客户端重试次数限制（最大3次）
- 块号连续性检查
- 状态重置机制

### 3. MD5校验

支持带MD5校验码的文件名格式：
```
原始文件名: test.txt
MD5文件名: test_a1b2c3d4e5f6...32位MD5码.txt
```

### 4. 错误处理

- 网络错误：可重试
- 逻辑错误：不可重试
- 文件写入错误：可重试
- 超时错误：可重试

## 配置参数

- `MAX_BLOCK_SIZE`: 最大块大小（65535字节）
- `DEFAULT_BLOCK_SIZE`: 默认块大小（1024字节）
- `MAX_RETRY_COUNT`: 最大重试次数（3次）

## 测试用例

系统包含完整的测试用例：

1. **基本文件传输**: 不使用MD5校验的简单文件传输
2. **MD5校验传输**: 使用MD5校验的文件传输
3. **大文件传输**: 分多个块传输的大文件
4. **错误处理测试**: 各种错误场景的处理

## 注意事项

1. 文件内容为Java对象（String），非真实文件
2. 支持的文件类型有限制
3. 块大小不能超过65535字节
4. 同一时间只能传输一个文件
5. 需要发送空块表示文件传输结束（当最后一个块大小等于块大小时）

## 扩展功能

可以根据需要扩展以下功能：

- 文件持久化存储
- 更复杂的文件类型支持
- 加密传输
- 断点续传
- 传输进度监控