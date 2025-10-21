package com.filetransfer.client;

import com.filetransfer.protocol.Command;
import com.filetransfer.protocol.ProtocolMessage;

import java.io.*;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * 文件传输客户端示例
 * 用于测试和演示文件传输协议
 */
public class FileTransferClient {
    
    private final String serverHost;
    private final int serverPort;
    
    public FileTransferClient(String serverHost, int serverPort) {
        this.serverHost = serverHost;
        this.serverPort = serverPort;
    }
    
    /**
     * 模拟文件传输过程
     */
    public boolean transferFile(String filename, byte[] fileContent, int blockSize) {
        try (Socket socket = new Socket(serverHost, serverPort);
             BufferedOutputStream output = new BufferedOutputStream(socket.getOutputStream());
             BufferedInputStream input = new BufferedInputStream(socket.getInputStream())) {
            
            System.out.println("Connected to server: " + serverHost + ":" + serverPort);
            
            // 1. 发送文件名
            if (!sendFileName(output, input, filename, blockSize)) {
                System.err.println("Failed to send filename");
                return false;
            }
            
            // 2. 发送文件内容
            if (!sendFileContent(output, input, fileContent, blockSize)) {
                System.err.println("Failed to send file content");
                return false;
            }
            
            System.out.println("File transfer completed successfully");
            return true;
            
        } catch (IOException e) {
            System.err.println("Error during file transfer: " + e.getMessage());
            return false;
        }
    }
    
    private boolean sendFileName(BufferedOutputStream output, BufferedInputStream input, 
                               String filename, int blockSize) throws IOException {
        
        // 构造文件名消息
        ByteBuffer buffer = ByteBuffer.allocate(2 + filename.length());
        buffer.putShort((short) blockSize);
        buffer.put(filename.getBytes(StandardCharsets.UTF_8));
        
        ProtocolMessage request = new ProtocolMessage(Command.SEND_FILENAME, buffer.array());
        sendMessage(output, request);
        
        System.out.println("Sent filename: " + filename + ", block size: " + blockSize);
        
        // 接收响应
        ProtocolMessage response = receiveMessage(input);
        
        if (response.getCommand() == Command.FILENAME_RESPONSE) {
            byte result = response.getData()[0];
            if (result == Command.SUCCESS) {
                System.out.println("Filename accepted by server");
                return true;
            } else if (result == Command.FILE_EXISTS) {
                System.out.println("File already exists on server");
                return false;
            } else {
                System.out.println("Server rejected filename");
                return false;
            }
        }
        
        return false;
    }
    
    private boolean sendFileContent(BufferedOutputStream output, BufferedInputStream input,
                                  byte[] fileContent, int blockSize) throws IOException {
        
        int totalBlocks = (fileContent.length + blockSize - 1) / blockSize;
        System.out.println("Sending file in " + totalBlocks + " blocks");
        
        for (int blockNumber = 1; blockNumber <= totalBlocks; blockNumber++) {
            int startIndex = (blockNumber - 1) * blockSize;
            int endIndex = Math.min(startIndex + blockSize, fileContent.length);
            
            byte[] blockData = new byte[endIndex - startIndex];
            System.arraycopy(fileContent, startIndex, blockData, 0, blockData.length);
            
            // 发送块数据
            ByteBuffer contentBuffer = ByteBuffer.allocate(2 + blockData.length);
            contentBuffer.putShort((short) blockNumber);
            contentBuffer.put(blockData);
            
            ProtocolMessage contentRequest = new ProtocolMessage(Command.SEND_FILE_CONTENT, contentBuffer.array());
            sendMessage(output, contentRequest);
            
            System.out.printf("Sent block %d/%d (%d bytes)\\n", blockNumber, totalBlocks, blockData.length);
            
            // 接收响应
            ProtocolMessage response = receiveMessage(input);
            
            if (response.getCommand() == Command.FILE_CONTENT_RESPONSE) {
                ByteBuffer responseBuffer = ByteBuffer.wrap(response.getData());
                int responseBlockNumber = responseBuffer.getShort() & 0xFFFF;
                byte result = responseBuffer.get();
                
                if (responseBlockNumber != blockNumber || result != Command.SUCCESS) {
                    System.err.printf("Block %d failed: block=%d, result=%d\\n", 
                                    blockNumber, responseBlockNumber, result);
                    return false;
                }
                
            } else if (response.getCommand() == Command.FILE_TRANSFER_COMPLETE) {
                byte result = response.getData()[0];
                if (result == Command.SUCCESS) {
                    System.out.println("File transfer completed successfully");
                    return true;
                } else {
                    System.err.println("File transfer failed at completion");
                    return false;
                }
            } else {
                System.err.println("Unexpected response: " + response);
                return false;
            }
        }
        
        // 如果最后一个块大小等于块大小，发送空块表示结束
        if (fileContent.length % blockSize == 0) {
            ByteBuffer emptyBuffer = ByteBuffer.allocate(2);
            emptyBuffer.putShort((short) (totalBlocks + 1));
            
            ProtocolMessage emptyRequest = new ProtocolMessage(Command.SEND_FILE_CONTENT, emptyBuffer.array());
            sendMessage(output, emptyRequest);
            
            ProtocolMessage response = receiveMessage(input);
            if (response.getCommand() == Command.FILE_TRANSFER_COMPLETE) {
                byte result = response.getData()[0];
                return result == Command.SUCCESS;
            }
        }
        
        return true;
    }
    
    private void sendMessage(BufferedOutputStream output, ProtocolMessage message) throws IOException {
        byte[] messageBytes = message.toBytes();
        byte[] lengthBytes = intToBytes(messageBytes.length);
        
        output.write(lengthBytes);
        output.write(messageBytes);
        output.flush();
    }
    
    private ProtocolMessage receiveMessage(BufferedInputStream input) throws IOException {
        byte[] lengthBytes = new byte[4];
        int bytesRead = input.read(lengthBytes);
        if (bytesRead != 4) {
            throw new IOException("Failed to read message length");
        }
        
        int messageLength = bytesToInt(lengthBytes);
        byte[] messageBytes = new byte[messageLength];
        
        bytesRead = 0;
        while (bytesRead < messageLength) {
            int read = input.read(messageBytes, bytesRead, messageLength - bytesRead);
            if (read == -1) {
                throw new IOException("Unexpected end of stream");
            }
            bytesRead += read;
        }
        
        return ProtocolMessage.fromBytes(messageBytes);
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
    
    /**
     * 客户端示例主方法
     */
    public static void main(String[] args) {
        FileTransferClient client = new FileTransferClient("localhost", 8080);
        
        // 测试文件内容
        String testContent = "Hello, this is a test file for file transfer protocol demonstration.\\n" +
                           "The file transfer supports MD5 verification and idempotent operations.\\n" +
                           "Only one file can be transferred at a time to ensure data integrity.";
        
        byte[] fileContent = testContent.getBytes(StandardCharsets.UTF_8);
        
        // 传输文件
        boolean success = client.transferFile("demo.txt", fileContent, 64);
        
        if (success) {
            System.out.println("File transfer demo completed successfully!");
        } else {
            System.err.println("File transfer demo failed!");
        }
    }
}