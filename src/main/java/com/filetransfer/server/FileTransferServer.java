package com.filetransfer.server;

import com.filetransfer.protocol.FileTransferMessage;
import com.filetransfer.protocol.FileTransferProtocol;
import com.filetransfer.state.FileTransferState;
import com.filetransfer.util.FileTransferUtils;
import com.filetransfer.error.FileTransferErrorHandler;

import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 文件传输TCP服务端
 * 实现文件下发功能，支持串行处理和幂等性保证
 */
public class FileTransferServer {
    
    private final int port;
    private final ExecutorService executorService;
    private volatile boolean running = false;
    private ServerSocket serverSocket;
    
    public FileTransferServer(int port) {
        this.port = port;
        this.executorService = Executors.newCachedThreadPool();
    }
    
    /**
     * 启动服务端
     */
    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;
        
        System.out.println("文件传输服务端启动，监听端口: " + port);
        
        // 启动主服务线程
        executorService.submit(this::acceptConnections);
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
            System.err.println("关闭服务端Socket时出错: " + e.getMessage());
        }
        
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        System.out.println("文件传输服务端已停止");
    }
    
    /**
     * 接受客户端连接
     */
    private void acceptConnections() {
        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                String clientId = clientSocket.getInetAddress().getHostAddress() + ":" + clientSocket.getPort();
                System.out.println("客户端连接: " + clientId);
                
                // 为每个客户端创建处理线程
                executorService.submit(new ClientHandler(clientSocket, clientId));
                
            } catch (IOException e) {
                if (running) {
                    System.err.println("接受客户端连接时出错: " + e.getMessage());
                }
            }
        }
    }
    
    /**
     * 客户端处理线程
     */
    private class ClientHandler implements Runnable {
        private final Socket clientSocket;
        private final String clientId;
        private final DataInputStream inputStream;
        private final DataOutputStream outputStream;
        
        public ClientHandler(Socket clientSocket, String clientId) throws IOException {
            this.clientSocket = clientSocket;
            this.clientId = clientId;
            this.inputStream = new DataInputStream(clientSocket.getInputStream());
            this.outputStream = new DataOutputStream(clientSocket.getOutputStream());
        }
        
        @Override
        public void run() {
            try {
                while (running && !clientSocket.isClosed()) {
                    // 读取消息长度（假设前4字节为消息长度）
                    int messageLength = inputStream.readInt();
                    if (messageLength <= 0 || messageLength > 1024 * 1024) { // 限制消息大小
                        System.err.println("无效的消息长度: " + messageLength);
                        break;
                    }
                    
                    // 读取消息内容
                    byte[] messageData = new byte[messageLength];
                    inputStream.readFully(messageData);
                    
                    // 解析消息
                    FileTransferMessage message = FileTransferMessage.parse(messageData);
                    
                    // 处理消息
                    processMessage(message);
                    
                }
            } catch (IOException e) {
                System.err.println("处理客户端 " + clientId + " 时出错: " + e.getMessage());
            } finally {
                cleanup();
            }
        }
        
        /**
         * 处理接收到的消息
         */
        private void processMessage(FileTransferMessage message) throws IOException {
            byte commandCode = message.getCommandCode();
            
            switch (commandCode) {
                case FileTransferProtocol.CMD_SEND_FILENAME:
                    handleFilenameMessage(message);
                    break;
                case FileTransferProtocol.CMD_SEND_FILE_CONTENT:
                    handleFileContentMessage(message);
                    break;
                default:
                    System.err.println("未知的指令码: 0x" + Integer.toHexString(commandCode & 0xFF));
                    break;
            }
        }
        
        /**
         * 处理文件名消息 (0x11)
         */
        private void handleFilenameMessage(FileTransferMessage message) throws IOException {
            try {
                FileTransferMessage.FilenameData filenameData = message.parseFilenameData();
                String filename = filenameData.getFilename();
                int blockSize = filenameData.getBlockSize();
                
                System.out.println("收到文件名: " + filename + ", 块大小: " + blockSize);
                
                // 验证块大小
                if (blockSize <= 0 || blockSize > FileTransferProtocol.MAX_BLOCK_SIZE) {
                    FileTransferErrorHandler.handleClientError(clientId, 
                        FileTransferErrorHandler.ErrorType.INVALID_COMMAND, "无效的块大小: " + blockSize);
                    sendFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
                    return;
                }
                
                // 检查是否有其他文件正在传输
                if (!FileTransferState.tryStartTransfer(clientId, filename)) {
                    FileTransferErrorHandler.handleClientError(clientId, 
                        FileTransferErrorHandler.ErrorType.INVALID_COMMAND, "有其他文件正在传输");
                    sendFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
                    System.out.println("有其他文件正在传输，拒绝文件: " + filename);
                    return;
                }
                
                // 解析文件名，提取原始文件名和MD5校验码
                FileTransferUtils.FilenameInfo filenameInfo = FileTransferUtils.parseFilename(filename);
                
                // 验证文件类型
                if (!FileTransferUtils.isSupportedFileType(filenameInfo.getOriginalFilename())) {
                    FileTransferErrorHandler.handleClientError(clientId, 
                        FileTransferErrorHandler.ErrorType.UNSUPPORTED_FILE_TYPE, 
                        "不支持的文件类型: " + filenameInfo.getOriginalFilename());
                    sendFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
                    return;
                }
                
                // 检查文件是否已存在（这里简化为总是返回成功）
                boolean fileExists = false; // 实际实现中应该检查文件系统
                
                // 更新客户端状态
                FileTransferState.ClientTransferState state = FileTransferState.getClientState(clientId);
                if (state != null) {
                    state.setBlockSize(blockSize);
                    state.setFilenameReceived(true);
                    state.setOriginalFilename(filenameInfo.getOriginalFilename());
                    state.setMd5Hash(filenameInfo.getMd5Hash());
                }
                
                // 重置错误状态
                FileTransferErrorHandler.resetClientErrorState(clientId);
                
                // 发送响应
                byte result = fileExists ? FileTransferProtocol.RESULT_FILE_EXISTS : FileTransferProtocol.RESULT_SUCCESS;
                sendFilenameResponse(result);
                
                System.out.println("文件名处理完成: " + filename + ", 结果: " + result);
                
            } catch (Exception e) {
                FileTransferErrorHandler.handleClientError(clientId, 
                    FileTransferErrorHandler.ErrorType.UNKNOWN_ERROR, e.getMessage());
                System.err.println("处理文件名消息时出错: " + e.getMessage());
                sendFilenameResponse(FileTransferProtocol.RESULT_FAILURE);
            }
        }
        
        /**
         * 处理文件内容消息 (0x13)
         */
        private void handleFileContentMessage(FileTransferMessage message) throws IOException {
            try {
                FileTransferMessage.FileContentData contentData = message.parseFileContentData();
                int blockNumber = contentData.getBlockNumber();
                byte[] content = contentData.getContent();
                
                System.out.println("收到文件内容块: " + blockNumber + ", 大小: " + content.length);
                
                // 获取客户端状态
                FileTransferState.ClientTransferState state = FileTransferState.getClientState(clientId);
                if (state == null || !state.isFilenameReceived()) {
                    FileTransferErrorHandler.handleClientError(clientId, 
                        FileTransferErrorHandler.ErrorType.INVALID_COMMAND, "文件名未接收或状态无效");
                    sendFileContentResponse(blockNumber, FileTransferProtocol.RESULT_FAILURE);
                    return;
                }
                
                // 检查块号是否连续
                if (!state.isExpectedBlock(blockNumber)) {
                    boolean shouldRetry = FileTransferErrorHandler.handleClientError(clientId, 
                        FileTransferErrorHandler.ErrorType.BLOCK_NUMBER_MISMATCH, 
                        "块号不连续，期望: " + state.getExpectedBlockNumber() + ", 实际: " + blockNumber);
                    
                    System.err.println("块号不连续，期望: " + state.getExpectedBlockNumber() + ", 实际: " + blockNumber);
                    sendFileContentResponse(blockNumber, FileTransferProtocol.RESULT_FAILURE);
                    return;
                }
                
                // 处理文件内容（这里简化为存储到内存）
                String contentStr = new String(content, "UTF-8");
                state.appendContent(contentStr);
                state.incrementExpectedBlockNumber();
                
                // 检查是否为最后一个块
                if (content.length < state.getBlockSize()) {
                    // 文件传输完成
                    completeFileTransfer(state);
                }
                
                // 发送成功响应
                sendFileContentResponse(blockNumber, FileTransferProtocol.RESULT_SUCCESS);
                
            } catch (Exception e) {
                FileTransferErrorHandler.handleClientError(clientId, 
                    FileTransferErrorHandler.ErrorType.UNKNOWN_ERROR, e.getMessage());
                System.err.println("处理文件内容消息时出错: " + e.getMessage());
                sendFileContentResponse(0, FileTransferProtocol.RESULT_FAILURE);
            }
        }
        
        /**
         * 完成文件传输
         */
        private void completeFileTransfer(FileTransferState.ClientTransferState state) throws IOException {
            try {
                // 验证MD5校验码（如果存在）
                if (state.getMd5Hash() != null) {
                    String calculatedMd5 = FileTransferUtils.calculateMD5(state.getFileContent());
                    if (!calculatedMd5.equals(state.getMd5Hash())) {
                        FileTransferErrorHandler.handleClientError(clientId, 
                            FileTransferErrorHandler.ErrorType.MD5_CHECKSUM_ERROR, 
                            "MD5校验失败，期望: " + state.getMd5Hash() + ", 实际: " + calculatedMd5);
                        System.err.println("MD5校验失败");
                        sendTransferCompleteResponse(FileTransferProtocol.RESULT_FAILURE);
                        return;
                    }
                }
                
                // 这里可以保存文件到文件系统或进行其他处理
                System.out.println("文件传输完成: " + state.getOriginalFilename());
                System.out.println("文件内容长度: " + state.getFileContent().length());
                
                // 显示错误统计
                String errorStats = FileTransferErrorHandler.getClientErrorStats(clientId);
                System.out.println("客户端 " + clientId + " 错误统计: " + errorStats);
                
                state.setTransferComplete(true);
                sendTransferCompleteResponse(FileTransferProtocol.RESULT_SUCCESS);
                
            } catch (Exception e) {
                FileTransferErrorHandler.handleClientError(clientId, 
                    FileTransferErrorHandler.ErrorType.UNKNOWN_ERROR, e.getMessage());
                System.err.println("完成文件传输时出错: " + e.getMessage());
                sendTransferCompleteResponse(FileTransferProtocol.RESULT_FAILURE);
            } finally {
                // 清理状态
                FileTransferState.completeTransfer(clientId);
            }
        }
        
        /**
         * 发送文件名响应 (0x12)
         */
        private void sendFilenameResponse(byte result) throws IOException {
            FileTransferMessage response = FileTransferMessage.createFilenameResponse(result);
            sendMessage(response);
        }
        
        /**
         * 发送文件内容响应 (0x14)
         */
        private void sendFileContentResponse(int blockNumber, byte result) throws IOException {
            FileTransferMessage response = FileTransferMessage.createFileContentResponse(blockNumber, result);
            sendMessage(response);
        }
        
        /**
         * 发送文件传输完成响应 (0xF9)
         */
        private void sendTransferCompleteResponse(byte result) throws IOException {
            FileTransferMessage response = FileTransferMessage.createTransferCompleteMessage(result);
            sendMessage(response);
        }
        
        /**
         * 发送消息到客户端
         */
        private void sendMessage(FileTransferMessage message) throws IOException {
            byte[] messageBytes = message.toBytes();
            outputStream.writeInt(messageBytes.length);
            outputStream.write(messageBytes);
            outputStream.flush();
        }
        
        /**
         * 清理资源
         */
        private void cleanup() {
            try {
                FileTransferState.completeTransfer(clientId);
                FileTransferErrorHandler.resetClientErrorState(clientId);
                if (inputStream != null) inputStream.close();
                if (outputStream != null) outputStream.close();
                if (clientSocket != null && !clientSocket.isClosed()) {
                    clientSocket.close();
                }
                System.out.println("客户端 " + clientId + " 连接已关闭");
            } catch (IOException e) {
                System.err.println("清理客户端 " + clientId + " 资源时出错: " + e.getMessage());
            }
        }
    }
    
    /**
     * 主方法，用于测试
     */
    public static void main(String[] args) {
        FileTransferServer server = new FileTransferServer(8888);
        
        try {
            server.start();
            
            // 等待用户输入以停止服务
            System.out.println("按回车键停止服务...");
            System.in.read();
            
        } catch (IOException e) {
            System.err.println("启动服务时出错: " + e.getMessage());
        } finally {
            server.stop();
        }
    }
}