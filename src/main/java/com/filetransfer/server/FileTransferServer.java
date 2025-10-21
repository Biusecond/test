package com.filetransfer.server;

import com.filetransfer.handler.FileTransferProtocolHandler;
import com.filetransfer.protocol.ProtocolMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 文件传输TCP服务器
 * 支持串行文件传输和幂等性控制
 */
public class FileTransferServer {
    private static final Logger logger = LoggerFactory.getLogger(FileTransferServer.class);
    
    private final int port;
    private final ExecutorService executorService;
    private final FileTransferProtocolHandler protocolHandler;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private ServerSocket serverSocket;
    
    public FileTransferServer(int port) {
        this(port, Executors.newCachedThreadPool());
    }
    
    public FileTransferServer(int port, ExecutorService executorService) {
        this.port = port;
        this.executorService = executorService;
        this.protocolHandler = createProtocolHandler();
    }
    
    /**
     * 创建协议处理器，子类可以重写此方法来提供自定义实现
     */
    protected FileTransferProtocolHandler createProtocolHandler() {
        return new FileTransferProtocolHandler();
    }
    
    /**
     * 启动服务器
     */
    public void start() throws IOException {
        if (running.get()) {
            logger.warn("Server is already running");
            return;
        }
        
        serverSocket = new ServerSocket(port);
        running.set(true);
        
        logger.info("File Transfer Server started on port {}", port);
        
        // 启动清理任务
        startCleanupTask();
        
        while (running.get()) {
            try {
                Socket clientSocket = serverSocket.accept();
                String clientId = clientSocket.getRemoteSocketAddress().toString();
                logger.info("New client connected: {}", clientId);
                
                // 为每个客户端创建处理线程
                executorService.submit(new ClientHandler(clientSocket, clientId, protocolHandler));
                
            } catch (IOException e) {
                if (running.get()) {
                    logger.error("Error accepting client connection", e);
                }
            }
        }
    }
    
    /**
     * 停止服务器
     */
    public void stop() {
        if (!running.get()) {
            return;
        }
        
        running.set(false);
        
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            logger.error("Error closing server socket", e);
        }
        
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(30, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        logger.info("File Transfer Server stopped");
    }
    
    /**
     * 启动定期清理任务
     */
    private void startCleanupTask() {
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);
        scheduler.scheduleAtFixedRate(() -> {
            try {
                // 清理超过1小时的旧会话
                com.filetransfer.manager.SerialFileTransferManager.getInstance()
                    .cleanupOldSessions(TimeUnit.HOURS.toMillis(1));
            } catch (Exception e) {
                logger.error("Error during cleanup task", e);
            }
        }, 1, 1, TimeUnit.HOURS);
    }
    
    public boolean isRunning() {
        return running.get();
    }
    
    public int getPort() {
        return port;
    }
    
    /**
     * 客户端处理器
     */
    private static class ClientHandler implements Runnable {
        private final Socket clientSocket;
        private final String clientId;
        private final FileTransferProtocolHandler protocolHandler;
        private final Logger logger = LoggerFactory.getLogger(ClientHandler.class);
        
        public ClientHandler(Socket clientSocket, String clientId, FileTransferProtocolHandler protocolHandler) {
            this.clientSocket = clientSocket;
            this.clientId = clientId;
            this.protocolHandler = protocolHandler;
        }
        
        @Override
        public void run() {
            try (BufferedInputStream input = new BufferedInputStream(clientSocket.getInputStream());
                 BufferedOutputStream output = new BufferedOutputStream(clientSocket.getOutputStream())) {
                
                logger.info("Client handler started for: {}", clientId);
                
                while (!clientSocket.isClosed()) {
                    try {
                        // 读取消息长度（假设前4字节为消息长度）
                        byte[] lengthBytes = new byte[4];
                        int bytesRead = input.read(lengthBytes);
                        if (bytesRead == -1) {
                            break; // 客户端断开连接
                        }
                        if (bytesRead < 4) {
                            logger.warn("Incomplete length header from client: {}", clientId);
                            continue;
                        }
                        
                        int messageLength = bytesToInt(lengthBytes);
                        if (messageLength <= 0 || messageLength > 1024 * 1024) { // 最大1MB
                            logger.warn("Invalid message length: {} from client: {}", messageLength, clientId);
                            continue;
                        }
                        
                        // 读取消息内容
                        byte[] messageBytes = new byte[messageLength];
                        bytesRead = 0;
                        while (bytesRead < messageLength) {
                            int read = input.read(messageBytes, bytesRead, messageLength - bytesRead);
                            if (read == -1) {
                                throw new IOException("Unexpected end of stream");
                            }
                            bytesRead += read;
                        }
                        
                        // 解析协议消息
                        ProtocolMessage request = ProtocolMessage.fromBytes(messageBytes);
                        logger.debug("Received message from {}: {}", clientId, request);
                        
                        // 处理消息
                        ProtocolMessage response = protocolHandler.handleMessage(clientId, request);
                        
                        // 发送响应
                        byte[] responseBytes = response.toBytes();
                        byte[] responseLengthBytes = intToBytes(responseBytes.length);
                        
                        output.write(responseLengthBytes);
                        output.write(responseBytes);
                        output.flush();
                        
                        logger.debug("Sent response to {}: {}", clientId, response);
                        
                    } catch (IOException e) {
                        logger.warn("IO error with client {}: {}", clientId, e.getMessage());
                        break;
                    } catch (Exception e) {
                        logger.error("Error processing message from client {}", clientId, e);
                        // 发送错误响应
                        try {
                            ProtocolMessage errorResponse = new ProtocolMessage((byte) 0x12, new byte[]{0x00});
                            byte[] errorBytes = errorResponse.toBytes();
                            byte[] errorLengthBytes = intToBytes(errorBytes.length);
                            output.write(errorLengthBytes);
                            output.write(errorBytes);
                            output.flush();
                        } catch (IOException ioException) {
                            logger.error("Failed to send error response to client {}", clientId, ioException);
                            break;
                        }
                    }
                }
                
            } catch (IOException e) {
                logger.error("Error handling client {}", clientId, e);
            } finally {
                try {
                    clientSocket.close();
                    logger.info("Client disconnected: {}", clientId);
                } catch (IOException e) {
                    logger.error("Error closing client socket: {}", clientId, e);
                }
            }
        }
        
        private int bytesToInt(byte[] bytes) {
            return ((bytes[0] & 0xFF) << 24) |
                   ((bytes[1] & 0xFF) << 16) |
                   ((bytes[2] & 0xFF) << 8) |
                   (bytes[3] & 0xFF);
        }
        
        private byte[] intToBytes(int value) {
            return new byte[]{
                (byte) (value >> 24),
                (byte) (value >> 16),
                (byte) (value >> 8),
                (byte) value
            };
        }
    }
    
    /**
     * 主方法，用于启动服务器
     */
    public static void main(String[] args) {
        int port = 8080;
        if (args.length > 0) {
            try {
                port = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                System.err.println("Invalid port number: " + args[0]);
                System.exit(1);
            }
        }
        
        FileTransferServer server = new FileTransferServer(port);
        
        // 添加关闭钩子
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        
        try {
            server.start();
        } catch (IOException e) {
            logger.error("Failed to start server", e);
            System.exit(1);
        }
    }
}