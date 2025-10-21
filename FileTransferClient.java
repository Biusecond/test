package com.filetransfer;

import java.io.*;
import java.net.*;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 文件下发客户端测试类
 * 用于测试文件下发服务端的功能
 */
public class FileTransferClient {
    
    private final String serverHost;
    private final int serverPort;
    private Socket socket;
    private DataInputStream input;
    private DataOutputStream output;
    
    public FileTransferClient(String serverHost, int serverPort) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
    }
    
    /**
     * 连接到服务器
     */
    public boolean connect() {
        try {
            socket = new Socket(serverHost, serverPort);
            input = new DataInputStream(socket.getInputStream());
            output = new DataOutputStream(socket.getOutputStream());
            System.out.println("已连接到服务器: " + serverHost + ":" + serverPort);
            return true;
        } catch (IOException e) {
            System.err.println("连接服务器失败: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * 断开连接
     */
    public void disconnect() {
        try {
            if (input != null) input.close();
            if (output != null) output.close();
            if (socket != null) socket.close();
            System.out.println("已断开与服务器的连接");
        } catch (IOException e) {
            System.err.println("断开连接时发生错误: " + e.getMessage());
        }
    }
    
    /**
     * 发送文件
     * @param filename 文件名
     * @param fileContent 文件内容
     * @param blockSize 块大小
     * @param useMD5 是否使用MD5校验
     * @return 是否发送成功
     */
    public boolean sendFile(String filename, byte[] fileContent, int blockSize, boolean useMD5) {
        if (!connect()) {
            return false;
        }
        
        try {
            // 1. 发送文件名
            String finalFilename = filename;
            if (useMD5) {
                String md5Hash = FileContentProcessor.calculateMD5(fileContent);
                finalFilename = FileContentProcessor.generateFilenameWithMD5(filename, md5Hash);
                System.out.println("计算MD5校验码: " + md5Hash);
            }
            
            System.out.println("发送文件名: " + finalFilename);
            FileTransferMessage filenameMessage = FileTransferMessage.createFilenameMessage(blockSize, finalFilename);
            sendMessage(filenameMessage);
            
            // 2. 接收文件名响应
            FileTransferMessage filenameResponse = receiveMessage();
            if (filenameResponse == null || filenameResponse.getCommandCode() != FileTransferProtocol.CMD_FILENAME_RESPONSE) {
                System.err.println("文件名响应无效");
                return false;
            }
            
            byte result = filenameResponse.getData()[0];
            if (result == FileTransferProtocol.RESULT_FAILURE) {
                System.err.println("文件名发送失败");
                return false;
            } else if (result == FileTransferProtocol.RESULT_FILE_EXISTS) {
                System.out.println("文件已存在");
                return true; // 文件已存在，认为发送成功
            }
            
            System.out.println("文件名发送成功，开始发送文件内容");
            
            // 3. 分块发送文件内容
            List<FileContentProcessor.FileBlock> blocks = FileContentProcessor.splitIntoBlocks(fileContent, blockSize);
            System.out.println("文件分为 " + blocks.size() + " 个块");
            
            for (FileContentProcessor.FileBlock block : blocks) {
                System.out.println("发送第 " + block.getBlockNumber() + " 块，大小: " + block.getContent().length);
                
                FileTransferMessage contentMessage = FileTransferMessage.createFileContentMessage(
                    block.getBlockNumber(), block.getContent());
                sendMessage(contentMessage);
                
                // 接收块响应
                FileTransferMessage contentResponse = receiveMessage();
                if (contentResponse == null || contentResponse.getCommandCode() != FileTransferProtocol.CMD_FILE_CONTENT_RESPONSE) {
                    System.err.println("文件内容响应无效");
                    return false;
                }
                
                FileTransferMessage.FileContentResponseData responseData = contentResponse.parseFileContentResponse();
                if (responseData.result != FileTransferProtocol.RESULT_SUCCESS) {
                    System.err.println("文件块 " + responseData.blockNumber + " 发送失败");
                    return false;
                }
                
                System.out.println("文件块 " + responseData.blockNumber + " 发送成功");
                
                // 模拟网络延迟
                Thread.sleep(10);
            }
            
            // 4. 如果最后一个块大小等于块大小，需要发送一个空块表示结束
            if (blocks.size() > 0) {
                FileContentProcessor.FileBlock lastBlock = blocks.get(blocks.size() - 1);
                if (lastBlock.getContent().length == blockSize) {
                    System.out.println("发送空块表示文件传输结束");
                    FileTransferMessage emptyBlockMessage = FileTransferMessage.createFileContentMessage(
                        lastBlock.getBlockNumber() + 1, new byte[0]);
                    sendMessage(emptyBlockMessage);
                    
                    // 接收空块响应
                    FileTransferMessage emptyResponse = receiveMessage();
                    if (emptyResponse != null) {
                        System.out.println("空块响应: " + emptyResponse.getCommandCode());
                    }
                }
            }
            
            System.out.println("文件发送完成");
            return true;
            
        } catch (Exception e) {
            System.err.println("发送文件时发生错误: " + e.getMessage());
            return false;
        } finally {
            disconnect();
        }
    }
    
    /**
     * 发送消息
     */
    private void sendMessage(FileTransferMessage message) throws IOException {
        byte[] messageBytes = message.toBytes();
        output.writeInt(messageBytes.length);
        output.write(messageBytes);
        output.flush();
    }
    
    /**
     * 接收消息
     */
    private FileTransferMessage receiveMessage() throws IOException {
        int messageLength = input.readInt();
        if (messageLength <= 0) {
            return null;
        }
        
        byte[] messageBytes = new byte[messageLength];
        input.readFully(messageBytes);
        
        return FileTransferMessage.fromBytes(messageBytes);
    }
    
    /**
     * 测试方法
     */
    public static void main(String[] args) {
        String serverHost = "localhost";
        int serverPort = 8888;
        
        if (args.length >= 2) {
            serverHost = args[0];
            serverPort = Integer.parseInt(args[1]);
        }
        
        FileTransferClient client = new FileTransferClient(serverHost, serverPort);
        
        // 创建测试文件内容
        String testContent = "这是一个测试文件内容。\n" +
                           "This is a test file content.\n" +
                           "文件下发功能测试。\n" +
                           "File transfer test.";
        byte[] fileContent = testContent.getBytes();
        
        System.out.println("开始测试文件下发功能");
        System.out.println("文件大小: " + fileContent.length + " 字节");
        
        // 测试1: 不使用MD5校验
        System.out.println("\n=== 测试1: 不使用MD5校验 ===");
        boolean success1 = client.sendFile("test.txt", fileContent, 64, false);
        System.out.println("测试1结果: " + (success1 ? "成功" : "失败"));
        
        // 等待一下
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // 测试2: 使用MD5校验
        System.out.println("\n=== 测试2: 使用MD5校验 ===");
        boolean success2 = client.sendFile("test.txt", fileContent, 32, true);
        System.out.println("测试2结果: " + (success2 ? "成功" : "失败"));
        
        // 等待一下
        try {
            Thread.sleep(1000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        
        // 测试3: 大文件测试
        System.out.println("\n=== 测试3: 大文件测试 ===");
        byte[] largeFileContent = new byte[1024 * 10]; // 10KB
        for (int i = 0; i < largeFileContent.length; i++) {
            largeFileContent[i] = (byte) (i % 256);
        }
        
        boolean success3 = client.sendFile("large_file.bin", largeFileContent, 1024, true);
        System.out.println("测试3结果: " + (success3 ? "成功" : "失败"));
        
        System.out.println("\n所有测试完成");
    }
}