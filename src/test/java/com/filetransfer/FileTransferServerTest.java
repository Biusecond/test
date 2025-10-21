package com.filetransfer;

import com.filetransfer.handler.FileTransferProtocolHandler;
import com.filetransfer.manager.SerialFileTransferManager;
import com.filetransfer.model.FileTransferObject;
import com.filetransfer.protocol.Command;
import com.filetransfer.protocol.ProtocolMessage;
import com.filetransfer.server.FileTransferServer;
import com.filetransfer.service.impl.InMemoryFileService;
import org.junit.jupiter.api.*;

import java.io.*;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * 文件传输服务器测试
 */
public class FileTransferServerTest {
    
    private static final int TEST_PORT = 18080;
    private FileTransferServer server;
    private Thread serverThread;
    
    @BeforeEach
    void setUp() throws Exception {
        // 准备测试文件
        setupTestFiles();
        
        // 创建使用共享文件服务的服务器
        server = new FileTransferServer(TEST_PORT) {
            @Override
            protected FileTransferProtocolHandler createProtocolHandler() {
                return new FileTransferProtocolHandler(fileService);
            }
        };
        
        // 启动服务器
        serverThread = new Thread(() -> {
            try {
                server.start();
            } catch (IOException e) {
                e.printStackTrace();
            }
        });
        serverThread.start();
        
        // 等待服务器启动
        Thread.sleep(1000);
    }
    
    @AfterEach
    void tearDown() throws Exception {
        server.stop();
        if (serverThread != null) {
            serverThread.interrupt();
            serverThread.join(5000); // 等待线程结束
        }
        
        // 清理传输管理器状态
        SerialFileTransferManager.getInstance().cancelCurrentTransfer("Test cleanup");
        
        // 等待一段时间确保所有资源都被释放
        Thread.sleep(100);
    }
    
    private InMemoryFileService fileService;
    
    private void setupTestFiles() {
        // 创建共享的文件服务实例
        fileService = new InMemoryFileService();
        
        // 创建测试文件1
        String content1 = "This is a test file content for testing file transfer protocol.";
        FileTransferObject file1 = new FileTransferObject("test1", content1.getBytes(StandardCharsets.UTF_8), "txt", true);
        fileService.saveFile("test1.txt", file1);
        
        // 创建测试文件2（较大的文件）
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 1000; i++) {
            sb.append("Line ").append(i).append(": This is test content for large file transfer.\\n");
        }
        FileTransferObject file2 = new FileTransferObject("large_test", sb.toString().getBytes(StandardCharsets.UTF_8), "txt", true);
        fileService.saveFile("large_test.txt", file2);
        
        // 创建图片文件（模拟）
        byte[] imageData = new byte[1024]; // 1KB 模拟图片数据
        for (int i = 0; i < imageData.length; i++) {
            imageData[i] = (byte) (i % 256);
        }
        FileTransferObject imageFile = new FileTransferObject("test_image", imageData, "jpg", false);
        fileService.saveFile("test_image.jpg", imageFile);
        
        System.out.println("Test files prepared: " + fileService.getStorageStats());
    }
    
    @Test
    void testFileNameSending() throws Exception {
        try (Socket socket = new Socket("localhost", TEST_PORT);
             BufferedOutputStream output = new BufferedOutputStream(socket.getOutputStream());
             BufferedInputStream input = new BufferedInputStream(socket.getInputStream())) {
            
            // 发送文件名请求
            String filename = "test1.txt";
            int blockSize = 1024;
            
            ByteBuffer buffer = ByteBuffer.allocate(2 + filename.length());
            buffer.putShort((short) blockSize);
            buffer.put(filename.getBytes(StandardCharsets.UTF_8));
            
            ProtocolMessage request = new ProtocolMessage(Command.SEND_FILENAME, buffer.array());
            sendMessage(output, request);
            
            // 接收响应
            ProtocolMessage response = receiveMessage(input);
            
            Assertions.assertEquals(Command.FILENAME_RESPONSE, response.getCommand());
            Assertions.assertEquals(1, response.getData().length);
            Assertions.assertEquals(Command.SUCCESS, response.getData()[0]);
            
            System.out.println("File name sending test passed");
        }
    }
    
    @Test
    void testCompleteFileTransfer() throws Exception {
        try (Socket socket = new Socket("localhost", TEST_PORT);
             BufferedOutputStream output = new BufferedOutputStream(socket.getOutputStream());
             BufferedInputStream input = new BufferedInputStream(socket.getInputStream())) {
            
            String filename = "test1.txt";
            int blockSize = 32; // 小块大小用于测试多块传输
            
            // 1. 发送文件名
            ByteBuffer nameBuffer = ByteBuffer.allocate(2 + filename.length());
            nameBuffer.putShort((short) blockSize);
            nameBuffer.put(filename.getBytes(StandardCharsets.UTF_8));
            
            ProtocolMessage nameRequest = new ProtocolMessage(Command.SEND_FILENAME, nameBuffer.array());
            sendMessage(output, nameRequest);
            
            ProtocolMessage nameResponse = receiveMessage(input);
            Assertions.assertEquals(Command.SUCCESS, nameResponse.getData()[0]);
            
            // 2. 获取文件内容进行分块传输
            FileTransferObject fileObject = fileService.getFileByName(filename);
            Assertions.assertNotNull(fileObject);
            
            byte[] fileContent = fileObject.getContent();
            int totalBlocks = (fileContent.length + blockSize - 1) / blockSize;
            
            // 3. 逐块发送文件内容
            for (int blockNumber = 1; blockNumber <= totalBlocks; blockNumber++) {
                int startIndex = (blockNumber - 1) * blockSize;
                int endIndex = Math.min(startIndex + blockSize, fileContent.length);
                
                byte[] blockData = new byte[endIndex - startIndex];
                System.arraycopy(fileContent, startIndex, blockData, 0, blockData.length);
                
                ByteBuffer contentBuffer = ByteBuffer.allocate(2 + blockData.length);
                contentBuffer.putShort((short) blockNumber);
                contentBuffer.put(blockData);
                
                ProtocolMessage contentRequest = new ProtocolMessage(Command.SEND_FILE_CONTENT, contentBuffer.array());
                sendMessage(output, contentRequest);
                
                ProtocolMessage contentResponse = receiveMessage(input);
                
                if (blockNumber == totalBlocks && blockData.length < blockSize) {
                    // 最后一个块且小于块大小，应该收到传输完成消息
                    Assertions.assertEquals(Command.FILE_TRANSFER_COMPLETE, contentResponse.getCommand());
                    Assertions.assertEquals(Command.SUCCESS, contentResponse.getData()[0]);
                } else {
                    // 普通块响应
                    Assertions.assertEquals(Command.FILE_CONTENT_RESPONSE, contentResponse.getCommand());
                    Assertions.assertEquals(3, contentResponse.getData().length);
                    
                    ByteBuffer responseBuffer = ByteBuffer.wrap(contentResponse.getData());
                    int responseBlockNumber = responseBuffer.getShort() & 0xFFFF;
                    byte result = responseBuffer.get();
                    
                    Assertions.assertEquals(blockNumber, responseBlockNumber);
                    Assertions.assertEquals(Command.SUCCESS, result);
                }
            }
            
            System.out.println("Complete file transfer test passed");
        }
    }
    
    @Test
    void testConcurrentFileTransfer() throws Exception {
        // 测试并发文件传输（应该被拒绝）
        Thread client1 = new Thread(() -> {
            try (Socket socket = new Socket("localhost", TEST_PORT);
                 BufferedOutputStream output = new BufferedOutputStream(socket.getOutputStream());
                 BufferedInputStream input = new BufferedInputStream(socket.getInputStream())) {
                
                String filename = "test1.txt";
                int blockSize = 1024;
                
                ByteBuffer buffer = ByteBuffer.allocate(2 + filename.length());
                buffer.putShort((short) blockSize);
                buffer.put(filename.getBytes(StandardCharsets.UTF_8));
                
                ProtocolMessage request = new ProtocolMessage(Command.SEND_FILENAME, buffer.array());
                sendMessage(output, request);
                
                Thread.sleep(2000); // 保持连接
                
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
        
        Thread client2 = new Thread(() -> {
            try {
                Thread.sleep(500); // 稍后启动
                
                try (Socket socket = new Socket("localhost", TEST_PORT);
                     BufferedOutputStream output = new BufferedOutputStream(socket.getOutputStream());
                     BufferedInputStream input = new BufferedInputStream(socket.getInputStream())) {
                    
                    String filename = "large_test.txt";
                    int blockSize = 1024;
                    
                    ByteBuffer buffer = ByteBuffer.allocate(2 + filename.length());
                    buffer.putShort((short) blockSize);
                    buffer.put(filename.getBytes(StandardCharsets.UTF_8));
                    
                    ProtocolMessage request = new ProtocolMessage(Command.SEND_FILENAME, buffer.array());
                    sendMessage(output, request);
                    
                    ProtocolMessage response = receiveMessage(input);
                    
                    // 第二个客户端应该被拒绝
                    Assertions.assertEquals(Command.FILENAME_RESPONSE, response.getCommand());
                    Assertions.assertEquals(Command.FAILURE, response.getData()[0]);
                    
                } catch (Exception e) {
                    e.printStackTrace();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        
        client1.start();
        client2.start();
        
        client1.join(5000);
        client2.join(5000);
        
        System.out.println("Concurrent file transfer test passed");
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
}