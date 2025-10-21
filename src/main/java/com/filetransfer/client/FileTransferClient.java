package com.filetransfer.client;

import com.filetransfer.protocol.FileTransferMessage;
import com.filetransfer.protocol.FileTransferProtocol;
import com.filetransfer.util.FileTransferUtils;

import java.io.*;
import java.net.Socket;
import java.util.concurrent.TimeUnit;

/**
 * 文件传输客户端
 * 用于测试文件下发功能
 */
public class FileTransferClient {
    
    private final String serverHost;
    private final int serverPort;
    private Socket socket;
    private DataInputStream inputStream;
    private DataOutputStream outputStream;
    
    public FileTransferClient(String serverHost, int serverPort) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
    }
    
    /**
     * 连接到服务器
     */
    public void connect() throws IOException {
        socket = new Socket(serverHost, serverPort);
        inputStream = new DataInputStream(socket.getInputStream());
        outputStream = new DataOutputStream(socket.getOutputStream());
        System.out.println("已连接到服务器: " + serverHost + ":" + serverPort);
    }
    
    /**
     * 断开连接
     */
    public void disconnect() throws IOException {
        if (inputStream != null) inputStream.close();
        if (outputStream != null) outputStream.close();
        if (socket != null && !socket.isClosed()) socket.close();
        System.out.println("已断开与服务器的连接");
    }
    
    /**
     * 发送文件
     * @param filename 文件名
     * @param content 文件内容
     * @param useMD5 是否使用MD5校验
     * @return 是否发送成功
     */
    public boolean sendFile(String filename, String content, boolean useMD5) {
        try {
            // 1. 发送文件名
            String finalFilename = useMD5 ? 
                FileTransferUtils.generateFilenameWithMD5(filename, content) : filename;
            
            System.out.println("发送文件名: " + finalFilename);
            FileTransferMessage filenameMessage = FileTransferMessage.createFilenameMessage(
                FileTransferProtocol.DEFAULT_BLOCK_SIZE, finalFilename);
            sendMessage(filenameMessage);
            
            // 2. 接收文件名响应
            FileTransferMessage filenameResponse = receiveMessage();
            FileTransferMessage.ResponseData responseData = filenameResponse.parseResponseData();
            
            if (responseData.getResult() != FileTransferProtocol.RESULT_SUCCESS) {
                System.err.println("文件名发送失败，结果码: " + responseData.getResult());
                return false;
            }
            
            System.out.println("文件名发送成功");
            
            // 3. 分块发送文件内容
            int blockSize = FileTransferProtocol.DEFAULT_BLOCK_SIZE;
            byte[] contentBytes = content.getBytes("UTF-8");
            int totalBlocks = (int) Math.ceil((double) contentBytes.length / blockSize);
            
            System.out.println("开始发送文件内容，总块数: " + totalBlocks);
            
            for (int i = 0; i < totalBlocks; i++) {
                int startIndex = i * blockSize;
                int endIndex = Math.min(startIndex + blockSize, contentBytes.length);
                int currentBlockSize = endIndex - startIndex;
                
                byte[] blockContent = new byte[currentBlockSize];
                System.arraycopy(contentBytes, startIndex, blockContent, 0, currentBlockSize);
                
                int blockNumber = i + 1;
                System.out.println("发送块 " + blockNumber + "/" + totalBlocks + 
                    ", 大小: " + currentBlockSize);
                
                FileTransferMessage contentMessage = FileTransferMessage.createFileContentMessage(
                    blockNumber, blockContent);
                sendMessage(contentMessage);
                
                // 接收块响应
                FileTransferMessage contentResponse = receiveMessage();
                FileTransferMessage.ResponseData contentResponseData = contentResponse.parseResponseData();
                
                if (contentResponseData.getResult() != FileTransferProtocol.RESULT_SUCCESS) {
                    System.err.println("块 " + blockNumber + " 发送失败，结果码: " + contentResponseData.getResult());
                    return false;
                }
                
                System.out.println("块 " + blockNumber + " 发送成功");
                
                // 模拟网络延迟
                Thread.sleep(10);
            }
            
            // 4. 如果最后一个块大小等于块大小，需要发送一个空块表示结束
            if (contentBytes.length % blockSize == 0) {
                System.out.println("发送结束标记块");
                FileTransferMessage endMessage = FileTransferMessage.createFileContentMessage(
                    totalBlocks + 1, new byte[0]);
                sendMessage(endMessage);
                
                FileTransferMessage endResponse = receiveMessage();
                FileTransferMessage.ResponseData endResponseData = endResponse.parseResponseData();
                
                if (endResponseData.getResult() != FileTransferProtocol.RESULT_SUCCESS) {
                    System.err.println("结束标记块发送失败");
                    return false;
                }
            }
            
            // 5. 接收文件传输完成响应
            FileTransferMessage completeResponse = receiveMessage();
            if (completeResponse.getCommandCode() == FileTransferProtocol.CMD_FILE_TRANSFER_COMPLETE) {
                FileTransferMessage.ResponseData completeData = completeResponse.parseResponseData();
                if (completeData.getResult() == FileTransferProtocol.RESULT_SUCCESS) {
                    System.out.println("文件传输完成！");
                    return true;
                } else {
                    System.err.println("文件传输失败，结果码: " + completeData.getResult());
                    return false;
                }
            } else {
                System.err.println("收到意外的响应: 0x" + 
                    Integer.toHexString(completeResponse.getCommandCode() & 0xFF));
                return false;
            }
            
        } catch (Exception e) {
            System.err.println("发送文件时出错: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }
    
    /**
     * 发送消息到服务器
     */
    private void sendMessage(FileTransferMessage message) throws IOException {
        byte[] messageBytes = message.toBytes();
        outputStream.writeInt(messageBytes.length);
        outputStream.write(messageBytes);
        outputStream.flush();
    }
    
    /**
     * 从服务器接收消息
     */
    private FileTransferMessage receiveMessage() throws IOException {
        int messageLength = inputStream.readInt();
        byte[] messageData = new byte[messageLength];
        inputStream.readFully(messageData);
        return FileTransferMessage.parse(messageData);
    }
    
    /**
     * 测试方法
     */
    public static void main(String[] args) {
        FileTransferClient client = new FileTransferClient("localhost", 8888);
        
        try {
            // 连接到服务器
            client.connect();
            
            // 测试文件1：不使用MD5校验
            String content1 = "这是一个测试文件的内容。\n包含多行文本。\n用于测试文件传输功能。";
            boolean success1 = client.sendFile("test.txt", content1, false);
            System.out.println("测试文件1发送结果: " + (success1 ? "成功" : "失败"));
            
            Thread.sleep(1000);
            
            // 测试文件2：使用MD5校验
            String content2 = "这是另一个测试文件，使用MD5校验。\n内容更长一些，用于测试MD5校验功能。\n包含特殊字符：!@#$%^&*()";
            boolean success2 = client.sendFile("test2.txt", content2, true);
            System.out.println("测试文件2发送结果: " + (success2 ? "成功" : "失败"));
            
            Thread.sleep(1000);
            
            // 测试文件3：大文件（分多个块）
            StringBuilder largeContent = new StringBuilder();
            for (int i = 0; i < 1000; i++) {
                largeContent.append("这是第 ").append(i).append(" 行内容。\n");
            }
            boolean success3 = client.sendFile("large_file.txt", largeContent.toString(), true);
            System.out.println("大文件发送结果: " + (success3 ? "成功" : "失败"));
            
        } catch (Exception e) {
            System.err.println("测试过程中出错: " + e.getMessage());
            e.printStackTrace();
        } finally {
            try {
                client.disconnect();
            } catch (IOException e) {
                System.err.println("断开连接时出错: " + e.getMessage());
            }
        }
    }
}