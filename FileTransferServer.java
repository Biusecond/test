package com.filetransfer;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.List;
import java.util.UUID;

/**
 * 文件下发TCP服务端
 * 实现完整的文件下发协议，支持串行发送和幂等性
 */
public class FileTransferServer {
    
    private final int port;
    private final FileTransferState stateManager;
    private final ExecutorService executorService;
    private final ScheduledExecutorService scheduledExecutor;
    private ServerSocket serverSocket;
    private volatile boolean running = false;
    
    public FileTransferServer(int port) {
        this.port = port;
        this.stateManager = new FileTransferState();
        this.executorService = Executors.newCachedThreadPool();
        this.scheduledExecutor = Executors.newScheduledThreadPool(2);
    }
    
    /**
     * 启动服务端
     */
    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;
        
        // 启动清理超时会话的定时任务
        scheduledExecutor.scheduleAtFixedRate(() -> {
            stateManager.cleanupTimeoutSessions(300000); // 5分钟超时
        }, 60, 60, TimeUnit.SECONDS);
        
        System.out.println("文件下发服务端启动，监听端口: " + port);
        
        // 接受客户端连接
        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                System.out.println("客户端连接: " + clientSocket.getRemoteSocketAddress());
                
                // 为每个客户端创建处理线程
                executorService.submit(new ClientHandler(clientSocket));
            } catch (IOException e) {
                if (running) {
                    System.err.println("接受客户端连接时发生错误: " + e.getMessage());
                }
            }
        }
    }
    
    /**
     * 停止服务端
     */
    public void stop() {
        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("关闭服务端时发生错误: " + e.getMessage());
        }
        
        executorService.shutdown();
        scheduledExecutor.shutdown();
        stateManager.forceCleanup();
        
        System.out.println("文件下发服务端已停止");
    }
    
    /**
     * 客户端处理器
     */
    private class ClientHandler implements Runnable {
        private final Socket clientSocket;
        private final String sessionId;
        
        public ClientHandler(Socket clientSocket) {
            this.clientSocket = clientSocket;
            this.sessionId = UUID.randomUUID().toString();
        }
        
        @Override
        public void run() {
            try (DataInputStream input = new DataInputStream(clientSocket.getInputStream());
                 DataOutputStream output = new DataOutputStream(clientSocket.getOutputStream())) {
                
                System.out.println("开始处理客户端会话: " + sessionId);
                
                while (running && !clientSocket.isClosed()) {
                    try {
                        // 读取消息长度（假设前4字节为消息长度）
                        int messageLength = input.readInt();
                        if (messageLength <= 0 || messageLength > 1024 * 1024) { // 最大1MB
                            System.err.println("无效的消息长度: " + messageLength);
                            break;
                        }
                        
                        // 读取消息内容
                        byte[] messageBytes = new byte[messageLength];
                        input.readFully(messageBytes);
                        
                        // 解析并处理消息
                        FileTransferMessage message = FileTransferMessage.fromBytes(messageBytes);
                        FileTransferMessage response = processMessage(message, sessionId);
                        
                        // 发送响应
                        if (response != null) {
                            byte[] responseBytes = response.toBytes();
                            output.writeInt(responseBytes.length);
                            output.write(responseBytes);
                            output.flush();
                        }
                        
                    } catch (EOFException e) {
                        System.out.println("客户端断开连接: " + sessionId);
                        break;
                    } catch (IOException e) {
                        System.err.println("处理客户端消息时发生错误: " + e.getMessage());
                        break;
                    }
                }
                
            } catch (IOException e) {
                System.err.println("客户端处理异常: " + e.getMessage());
            } finally {
                try {
                    clientSocket.close();
                } catch (IOException e) {
                    System.err.println("关闭客户端连接时发生错误: " + e.getMessage());
                }
                
                // 清理当前会话
                stateManager.completeTransfer(sessionId, false);
                System.out.println("客户端会话结束: " + sessionId);
            }
        }
    }
    
    /**
     * 处理接收到的消息
     */
    private FileTransferMessage processMessage(FileTransferMessage message, String sessionId) {
        byte commandCode = message.getCommandCode();
        
        switch (commandCode) {
            case FileTransferProtocol.CMD_SEND_FILENAME:
                return handleFilenameMessage(message, sessionId);
            case FileTransferProtocol.CMD_SEND_FILE_CONTENT:
                return handleFileContentMessage(message, sessionId);
            default:
                System.err.println("未知的指令码: 0x" + Integer.toHexString(commandCode & 0xFF));
                return null;
        }
    }
    
    /**
     * 处理文件名消息 (0x11)
     */
    private FileTransferMessage handleFilenameMessage(FileTransferMessage message, String sessionId) {
        try {
            FileTransferMessage.FilenameData filenameData = message.parseFilenameMessage();
            
            System.out.println("收到文件名消息 - 会话: " + sessionId + 
                             ", 文件名: " + filenameData.filename + 
                             ", 块大小: " + filenameData.blockSize);
            
            // 验证块大小
            if (filenameData.blockSize <= 0 || filenameData.blockSize > FileTransferProtocol.MAX_BLOCK_SIZE) {
                System.err.println("无效的块大小: " + filenameData.blockSize);
                return FileTransferMessage.createFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
            }
            
            // 验证文件类型
            if (!FileContentProcessor.isSupportedFileType(filenameData.filename)) {
                System.err.println("不支持的文件类型: " + filenameData.filename);
                return FileTransferMessage.createFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
            }
            
            // 检查是否已有文件在传输中
            if (stateManager.isTransferring()) {
                System.err.println("已有文件在传输中，拒绝新的传输请求");
                return FileTransferMessage.createFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
            }
            
            // 检查文件是否已存在（这里简化处理，实际应该检查存储）
            // 为了演示，我们假设文件不存在
            boolean fileExists = false;
            if (fileExists) {
                return FileTransferMessage.createFilenameResponse(FileTransferProtocol.RESULT_FILE_EXISTS);
            }
            
            // 开始新的文件传输会话
            // 注意：这里需要客户端提供文件内容，实际实现中可能需要先存储文件名信息
            boolean transferStarted = stateManager.tryStartTransfer(sessionId, filenameData.filename, 
                                                                  filenameData.blockSize, null, null);
            
            if (transferStarted) {
                System.out.println("文件传输会话开始: " + sessionId);
                return FileTransferMessage.createFilenameResponse(FileTransferProtocol.RESULT_SUCCESS);
            } else {
                System.err.println("无法开始文件传输会话: " + sessionId);
                return FileTransferMessage.createFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
            }
            
        } catch (Exception e) {
            System.err.println("处理文件名消息时发生错误: " + e.getMessage());
            return FileTransferMessage.createFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
        }
    }
    
    /**
     * 处理文件内容消息 (0x13)
     */
    private FileTransferMessage handleFileContentMessage(FileTransferMessage message, String sessionId) {
        try {
            FileTransferMessage.FileContentData contentData = message.parseFileContentMessage();
            
            System.out.println("收到文件内容消息 - 会话: " + sessionId + 
                             ", 块号: " + contentData.blockNumber + 
                             ", 内容大小: " + contentData.content.length);
            
            // 获取当前传输会话
            FileTransferState.FileTransferSession session = stateManager.getCurrentSession(sessionId);
            if (session == null) {
                System.err.println("未找到传输会话: " + sessionId);
                return FileTransferMessage.createFileContentResponse(contentData.blockNumber, 
                                                                   FileTransferProtocol.RESULT_FAILURE);
            }
            
            // 验证块号是否连续
            if (!stateManager.validateBlockNumber(sessionId, contentData.blockNumber)) {
                System.err.println("块号不连续 - 期望: " + session.getExpectedBlockNumber() + 
                                 ", 实际: " + contentData.blockNumber);
                return FileTransferMessage.createFileContentResponse(contentData.blockNumber, 
                                                                   FileTransferProtocol.RESULT_FAILURE);
            }
            
            // 这里应该将文件内容写入存储
            // 为了演示，我们只是模拟处理
            boolean writeSuccess = writeFileBlock(session, contentData.blockNumber, contentData.content);
            
            if (writeSuccess) {
                // 更新期望的块号
                stateManager.updateExpectedBlockNumber(sessionId, contentData.blockNumber);
                
                // 检查是否为最后一个块
                if (contentData.content.length < session.getBlockSize()) {
                    // 文件传输完成
                    boolean transferSuccess = finalizeFileTransfer(session);
                    stateManager.completeTransfer(sessionId, transferSuccess);
                    
                    if (transferSuccess) {
                        System.out.println("文件传输完成: " + sessionId);
                        // 发送文件传输完成消息
                        sendTransferCompleteMessage(sessionId, FileTransferProtocol.RESULT_SUCCESS);
                    } else {
                        System.err.println("文件传输失败: " + sessionId);
                        sendTransferCompleteMessage(sessionId, FileTransferProtocol.RESULT_FAILURE);
                    }
                }
                
                return FileTransferMessage.createFileContentResponse(contentData.blockNumber, 
                                                                   FileTransferProtocol.RESULT_SUCCESS);
            } else {
                System.err.println("写入文件块失败: " + contentData.blockNumber);
                return FileTransferMessage.createFileContentResponse(contentData.blockNumber, 
                                                                   FileTransferProtocol.RESULT_FAILURE);
            }
            
        } catch (Exception e) {
            System.err.println("处理文件内容消息时发生错误: " + e.getMessage());
            return FileTransferMessage.createFileContentResponse(0, FileTransferProtocol.RESULT_FAILURE);
        }
    }
    
    /**
     * 写入文件块（模拟实现）
     */
    private boolean writeFileBlock(FileTransferState.FileTransferSession session, int blockNumber, byte[] content) {
        // 这里应该实现实际的文件写入逻辑
        // 为了演示，我们只是模拟成功
        try {
            Thread.sleep(10); // 模拟写入延迟
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
    
    /**
     * 完成文件传输（模拟实现）
     */
    private boolean finalizeFileTransfer(FileTransferState.FileTransferSession session) {
        // 这里应该实现文件传输完成的逻辑，如MD5校验等
        // 为了演示，我们只是模拟成功
        try {
            Thread.sleep(50); // 模拟处理延迟
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
    
    /**
     * 发送文件传输完成消息
     */
    private void sendTransferCompleteMessage(String sessionId, byte result) {
        // 这里应该通过客户端连接发送消息
        // 为了演示，我们只是记录日志
        System.out.println("发送文件传输完成消息 - 会话: " + sessionId + ", 结果: " + result);
    }
    
    /**
     * 主方法，用于测试
     */
    public static void main(String[] args) {
        int port = 8888;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("无效的端口号，使用默认端口: " + port);
            }
        }
        
        FileTransferServer server = new FileTransferServer(port);
        
        // 添加关闭钩子
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println("正在关闭服务端...");
            server.stop();
        }));
        
        try {
            server.start();
        } catch (IOException e) {
            System.err.println("启动服务端失败: " + e.getMessage());
        }
    }
}