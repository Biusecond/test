# 文件下发服务端实现

基于TCP协议的文件下发服务端实现，完全符合重庆创迪科技交通协议标准版要求。

## 功能特性

- ✅ 完整的文件下发协议实现（指令码：0x11, 0x12, 0x13, 0x14, 0xF9）
- ✅ 支持文件分块传输，可配置块大小（最大65535字节）
- ✅ 支持MD5校验确保文件完整性
- ✅ 串行文件传输，同一时间只能发送一个文件
- ✅ 幂等性保证，支持重复发送和断点续传
- ✅ 支持多种文件类型（.lst, .jpg, .bmp, .gif, .wmv）
- ✅ 完整的错误处理和状态管理
- ✅ 线程安全的并发处理

## 协议实现

### 文件下发流程

1. **文件名发送** (0x11)
   - 上位机发送：块大小(2B) + 文件名(nB)
   - 设备回复：执行结果(1B) - 1成功/0失败/2文件已存在

2. **文件内容发送** (0x13)
   - 上位机发送：块号(2B) + 数据内容
   - 设备回复：块号(2B) + 执行结果(1B) - 1成功/0失败

3. **文件发送完毕** (0xF9)
   - 设备回复：执行结果(1B) - 1发送成功/0发送失败

### 关键特性

- **串行发送**：使用ReentrantLock确保同一时间只能传输一个文件
- **幂等性**：支持重复发送相同文件，避免重复处理
- **块号验证**：确保文件块按顺序接收
- **MD5校验**：可选的文件完整性校验
- **超时处理**：自动清理超时的传输会话

## 项目结构

```
src/main/java/com/filetransfer/
├── FileTransferProtocol.java      # 协议常量定义
├── FileTransferMessage.java       # 消息封装类
├── FileTransferState.java         # 状态管理（串行发送+幂等性）
├── FileContentProcessor.java      # 文件内容处理（分块+MD5）
├── FileTransferServer.java        # TCP服务端主类
└── FileTransferClient.java        # 客户端测试类
```

## 快速开始

### 1. 编译项目

```bash
mvn clean compile
```

### 2. 启动服务端

```bash
# 使用默认端口8888
mvn exec:java

# 或指定端口
java -cp target/classes com.filetransfer.FileTransferServer 9999
```

### 3. 运行客户端测试

```bash
# 使用默认服务器地址和端口
java -cp target/classes com.filetransfer.FileTransferClient

# 或指定服务器地址和端口
java -cp target/classes com.filetransfer.FileTransferClient localhost 8888
```

## 使用示例

### 服务端启动

```java
FileTransferServer server = new FileTransferServer(8888);
server.start();
```

### 客户端发送文件

```java
FileTransferClient client = new FileTransferClient("localhost", 8888);

// 准备文件内容
byte[] fileContent = "测试文件内容".getBytes();

// 发送文件（不使用MD5校验）
boolean success = client.sendFile("test.txt", fileContent, 1024, false);

// 发送文件（使用MD5校验）
boolean success = client.sendFile("test.txt", fileContent, 1024, true);
```

## 配置说明

### 块大小配置

- 默认块大小：1024字节
- 最大块大小：65535字节
- 可根据网络状况调整块大小以优化传输性能

### 超时配置

- 会话超时时间：5分钟
- 清理任务执行间隔：60秒

### 支持的文件类型

- 播放列表：`.lst`
- 图片文件：`.jpg`, `.bmp`, `.gif`
- 视频文件：`.wmv`

## 错误处理

### 常见错误码

- `0x01` (1)：操作成功
- `0x00` (0)：操作失败
- `0x02` (2)：文件已存在

### 失败原因

- **0x12返回失败**：文件名不正确、文件保存过程发生错误
- **0x14返回失败**：块号不连续、写文件失败、文件校验失败
- **0xF9返回失败**：文件格式错误或MD5校验失败

## 性能特性

- **并发处理**：支持多客户端同时连接
- **内存优化**：流式处理大文件，避免内存溢出
- **网络优化**：可配置块大小适应不同网络环境
- **资源管理**：自动清理超时会话和连接

## 扩展说明

### 自定义文件存储

当前实现使用模拟的文件存储，实际部署时需要实现：

```java
// 在FileTransferServer中实现
private boolean writeFileBlock(FileTransferSession session, int blockNumber, byte[] content) {
    // 实现实际的文件写入逻辑
    // 可以写入到文件系统、数据库或对象存储
}
```

### 自定义MD5校验

```java
// 在FileContentProcessor中扩展
public static boolean verifyMD5(byte[] data, String expectedMD5) {
    // 可以实现更复杂的校验逻辑
    return calculateMD5(data).equalsIgnoreCase(expectedMD5);
}
```

## 测试

运行单元测试：

```bash
mvn test
```

运行集成测试：

```bash
# 启动服务端
mvn exec:java &

# 运行客户端测试
java -cp target/classes com.filetransfer.FileTransferClient
```

## 注意事项

1. **线程安全**：所有操作都是线程安全的，支持多客户端并发访问
2. **资源清理**：服务端会自动清理超时的会话和连接
3. **错误恢复**：支持断点续传和重复发送
4. **协议兼容**：完全符合重庆创迪科技交通协议标准版要求

## 许可证

本项目仅供学习和参考使用。