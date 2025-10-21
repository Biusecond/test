# 文件传输服务器

基于TCP的文件传输服务器，实现了串行文件传输和幂等性控制，支持MD5校验。

## 功能特性

- **串行文件传输**: 同一时间只能传输一个文件，确保数据完整性
- **幂等性控制**: 重复请求会返回相同结果，避免重复传输
- **MD5校验**: 支持文件内容的MD5校验，确保传输准确性
- **协议兼容**: 完全按照指定的文件传输协议实现
- **多客户端支持**: 支持多个客户端连接，但文件传输串行执行
- **会话管理**: 完整的传输会话生命周期管理

## 协议说明

### 指令码定义

- `0x11`: 文件名发送指令
- `0x12`: 文件名发送回复
- `0x13`: 文件内容发送指令
- `0x14`: 文件内容发送回复
- `0xF9`: 文件发送完毕回复

### 传输流程

1. **文件名发送**: 客户端发送文件名和块大小
2. **文件内容传输**: 按块顺序传输文件内容
3. **传输完成**: 服务器确认传输完成并进行MD5校验

## 项目结构

```
src/
├── main/java/com/filetransfer/
│   ├── protocol/           # 协议定义
│   │   ├── Command.java
│   │   └── ProtocolMessage.java
│   ├── model/              # 数据模型
│   │   └── FileTransferObject.java
│   ├── session/            # 会话管理
│   │   └── FileTransferSession.java
│   ├── manager/            # 传输管理
│   │   └── SerialFileTransferManager.java
│   ├── handler/            # 协议处理
│   │   └── FileTransferProtocolHandler.java
│   ├── service/            # 文件服务
│   │   ├── FileService.java
│   │   └── impl/InMemoryFileService.java
│   ├── server/             # 服务器
│   │   └── FileTransferServer.java
│   └── client/             # 客户端示例
│       └── FileTransferClient.java
└── test/java/com/filetransfer/
    └── FileTransferServerTest.java
```

## 快速开始

### 编译项目

```bash
mvn clean compile
```

### 运行测试

```bash
mvn test
```

### 启动服务器

```bash
# 使用默认端口8080
mvn exec:java -Dexec.mainClass="com.filetransfer.server.FileTransferServer"

# 或指定端口
mvn exec:java -Dexec.mainClass="com.filetransfer.server.FileTransferServer" -Dexec.args="9090"
```

### 运行客户端示例

```bash
mvn exec:java -Dexec.mainClass="com.filetransfer.client.FileTransferClient"
```

### 打包可执行JAR

```bash
mvn package
java -jar target/file-transfer-server-1.0.0.jar [port]
```

## 使用示例

### 服务器端

```java
// 启动服务器
FileTransferServer server = new FileTransferServer(8080);
server.start();

// 准备文件对象
FileTransferObject fileObject = new FileTransferObject(
    "test", 
    "Hello World".getBytes(), 
    "txt", 
    true  // 启用MD5校验
);

// 注册文件到服务器
FileTransferProtocolHandler handler = new FileTransferProtocolHandler();
handler.getFileService().saveFile("test.txt", fileObject);
```

### 客户端

```java
// 连接服务器并传输文件
FileTransferClient client = new FileTransferClient("localhost", 8080);
byte[] fileContent = "Hello World".getBytes();
boolean success = client.transferFile("test.txt", fileContent, 1024);
```

## 核心特性详解

### 1. 串行传输控制

`SerialFileTransferManager` 确保同一时间只能有一个文件传输会话：

- 使用 `ReentrantLock` 保证线程安全
- 维护当前活跃会话的原子引用
- 拒绝并发传输请求

### 2. 幂等性实现

- 基于客户端ID和文件名生成唯一会话ID
- 重复请求返回现有会话状态
- 支持断点续传场景

### 3. MD5校验

- 可选的MD5校验功能
- 传输完成后自动验证文件完整性
- 校验失败时返回错误状态

### 4. 会话管理

`FileTransferSession` 管理单个文件的传输状态：

- 跟踪传输进度和块号
- 支持块重传机制
- 提供详细的状态信息

## 配置说明

### 日志配置

日志配置文件位于 `src/main/resources/logback.xml`：

- 控制台输出: INFO级别
- 文件输出: 滚动日志，单文件最大10MB
- 日志保留: 30天

### 性能参数

- 最大块大小: 65535字节
- 最大消息大小: 1MB
- 会话清理周期: 1小时
- 连接超时: 30秒

## 错误处理

### 常见错误码

- `0x00`: 操作失败
- `0x01`: 操作成功
- `0x02`: 文件已存在

### 错误场景

1. **文件名发送失败**:
   - 文件名格式错误
   - 另一个文件正在传输
   - 文件保存失败

2. **文件内容传输失败**:
   - 块号不连续
   - 数据校验失败
   - 写入文件失败

3. **传输完成失败**:
   - MD5校验失败
   - 文件格式错误

## 扩展说明

### 自定义文件服务

实现 `FileService` 接口来自定义文件存储：

```java
public class DatabaseFileService implements FileService {
    @Override
    public FileTransferObject getFileByName(String filename) {
        // 从数据库获取文件
    }
    
    @Override
    public void saveFile(String filename, FileTransferObject fileObject) {
        // 保存文件到数据库
    }
}
```

### 添加认证

在 `FileTransferProtocolHandler` 中添加认证逻辑：

```java
private boolean authenticateClient(String clientId, String token) {
    // 实现客户端认证逻辑
}
```

## 监控和运维

### 传输统计

```java
SerialFileTransferManager manager = SerialFileTransferManager.getInstance();
String stats = manager.getTransferStats();
System.out.println(stats);
```

### 会话清理

```java
// 清理超过指定时间的旧会话
manager.cleanupOldSessions(TimeUnit.HOURS.toMillis(1));
```

## 注意事项

1. **线程安全**: 所有核心组件都是线程安全的
2. **内存管理**: 大文件传输时注意内存使用
3. **网络异常**: 客户端断开连接时会自动清理会话
4. **数据转义**: 文件内容中的特殊字符需要适当转义

## 许可证

本项目仅供学习和参考使用。