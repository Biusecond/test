import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/**
 * 文件传输使用示例
 */
public class FileTransferExample {
    
    public static void main(String[] args) {
        // 示例1: 启动服务器
        exampleServer();
        
        // 示例2: 客户端触发文件传输
        // exampleClientTransfer();
        
        // 示例3: 幂等性和串行传输演示
        // exampleIdempotencyAndSerial();
    }
    
    /**
     * 示例1: 启动文件传输服务器
     */
    public static void exampleServer() {
        try {
            // 创建文件传输管理器
            FileTransferManager manager = new FileTransferManager(30000, 3);
            
            // 创建服务器，监听8888端口
            FileTransferServer server = new FileTransferServer(8888, manager);
            
            // 启动服务器
            server.start();
            
            System.out.println("文件传输服务器已启动...");
            
            // 保持服务器运行
            Thread.sleep(Long.MAX_VALUE);
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    /**
     * 示例2: 客户端主动触发文件传输
     */
    public static void exampleClientTransfer() {
        try {
            // 创建文件传输管理器
            FileTransferManager manager = new FileTransferManager();
            
            // 准备要传输的文件数据（这里是Java对象，不是真实文件）
            String content = "这是一个测试文件内容，包含一些中文字符和英文 ABC123";
            FileData fileData = new FileData(
                    "test_file.txt",
                    content.getBytes(StandardCharsets.UTF_8),
                    true  // 使用MD5校验
            );
            
            System.out.println("准备传输文件: " + fileData.getFilename());
            System.out.println("文件大小: " + fileData.getSize() + " 字节");
            System.out.println("传输文件名: " + fileData.getTransferFilename());
            
            // 创建会话
            FileTransferSession session = manager.startTransfer(fileData, 1024);
            System.out.println("传输会话已创建: " + session.getSessionId());
            
            // 模拟传输流程（实际应该连接到真实的TCP客户端）
            simulateTransferProcess(manager, session);
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    /**
     * 示例3: 演示幂等性和串行传输
     */
    public static void exampleIdempotencyAndSerial() {
        FileTransferManager manager = new FileTransferManager();
        
        // 创建测试文件数据
        FileData fileData1 = new FileData(
                "file1.jpg",
                generateTestData(1024 * 10),  // 10KB
                false
        );
        
        FileData fileData2 = new FileData(
                "file2.mp4",
                generateTestData(1024 * 50),  // 50KB
                true
        );
        
        try {
            // 尝试同时传输两个文件（应该失败）
            System.out.println("=== 测试串行传输控制 ===");
            
            FileTransferSession session1 = manager.startTransfer(fileData1, 4096);
            System.out.println("文件1传输会话已创建: " + session1.getSessionId());
            
            try {
                // 这应该抛出异常，因为已有文件正在传输
                FileTransferSession session2 = manager.startTransfer(fileData2, 4096);
                System.out.println("错误：不应该能创建第二个会话！");
            } catch (IllegalStateException e) {
                System.out.println("正确：阻止了并发传输 - " + e.getMessage());
            }
            
            // 模拟传输完成
            session1.setState(FileTransferSession.TransferState.COMPLETED);
            
            // 现在可以传输第二个文件
            FileTransferSession session2 = manager.startTransfer(fileData2, 4096);
            System.out.println("文件2传输会话已创建: " + session2.getSessionId());
            
            // 演示幂等性 - 重复发送相同块
            System.out.println("\n=== 测试幂等性（块重发） ===");
            
            ProtocolMessage block1_first = manager.sendNextBlock(session2);
            System.out.println("第一次发送块1");
            
            // 模拟失败，重发
            ProtocolMessage block1_retry = manager.resendCurrentBlock(session2);
            System.out.println("重发块1（幂等性保证）");
            
            // 处理成功响应
            boolean hasMore = manager.handleBlockResponse(session2, 1, ProtocolConstants.RESULT_SUCCESS);
            System.out.println("块1处理成功，还有更多块: " + hasMore);
            
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            manager.shutdown();
        }
    }
    
    /**
     * 示例4: 完整的文件传输流程（带Mock客户端）
     */
    public static void exampleCompleteTransfer() {
        FileTransferManager manager = new FileTransferManager();
        
        // 创建文件数据
        FileData fileData = new FileData(
                "demo.bmp",
                generateTestData(20000),  // 20KB
                true  // 使用MD5
        );
        
        System.out.println("=== 完整文件传输流程演示 ===");
        System.out.println("文件名: " + fileData.getFilename());
        System.out.println("传输名: " + fileData.getTransferFilename());
        System.out.println("文件大小: " + fileData.getSize() + " 字节");
        
        try {
            // 创建Mock消息发送器
            FileTransferManager.MessageSender mockSender = createMockMessageSender();
            
            // 执行完整传输
            FileTransferManager.TransferResult result = manager.transferFile(
                    fileData, 4096, mockSender);
            
            System.out.println("\n传输结果: " + result);
            
            if (result.isSuccess()) {
                System.out.println("✓ 文件传输成功！");
                System.out.println("  会话信息: " + result.getSession());
            } else {
                System.out.println("✗ 文件传输失败: " + result.getMessage());
            }
            
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            manager.shutdown();
        }
    }
    
    /**
     * 模拟传输流程
     */
    private static void simulateTransferProcess(FileTransferManager manager, 
                                               FileTransferSession session) {
        try {
            // 1. 发送文件名
            System.out.println("\n步骤1: 发送文件名");
            ProtocolMessage filenameMsg = manager.sendFilename(session);
            System.out.println("  消息构建完成，指令码: 0x" + 
                    String.format("%02X", filenameMsg.getCommandCode()));
            
            // 模拟收到成功响应
            manager.handleFilenameResponse(session, ProtocolConstants.RESULT_SUCCESS);
            System.out.println("  文件名发送成功，状态: " + session.getState());
            
            // 2. 发送文件块
            System.out.println("\n步骤2: 发送文件块");
            int blockCount = 0;
            while (session.getCurrentBlockNumber() < session.getTotalBlocks()) {
                ProtocolMessage blockMsg = manager.sendNextBlock(session);
                blockCount++;
                
                System.out.println("  发送块 " + session.getCurrentBlockNumber() + 
                        "/" + session.getTotalBlocks() + 
                        "，进度: " + session.getProgress() + "%");
                
                // 模拟收到成功响应
                boolean hasMore = manager.handleBlockResponse(session, 
                        session.getCurrentBlockNumber(), 
                        ProtocolConstants.RESULT_SUCCESS);
                
                if (!hasMore) {
                    break;
                }
            }
            
            // 3. 传输完成
            System.out.println("\n步骤3: 传输完成");
            manager.handleTransferComplete(session, ProtocolConstants.RESULT_SUCCESS);
            System.out.println("  最终状态: " + session.getState());
            System.out.println("  总计发送: " + blockCount + " 个块");
            
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    
    /**
     * 创建Mock消息发送器（用于测试）
     */
    private static FileTransferManager.MessageSender createMockMessageSender() {
        return new FileTransferManager.MessageSender() {
            @Override
            public ProtocolMessage sendAndWaitResponse(ProtocolMessage request,
                                                      byte expectedResponseCmd,
                                                      long timeoutMs) throws Exception {
                // Mock实现：总是返回成功
                if (request.getCommandCode() == ProtocolConstants.CMD_SEND_FILENAME) {
                    return ProtocolMessage.buildFilenameResponse(ProtocolConstants.RESULT_SUCCESS);
                } else if (request.getCommandCode() == ProtocolConstants.CMD_SEND_BLOCK) {
                    // 解析块号
                    byte[] data = request.getDataField();
                    int blockNumber = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
                    return ProtocolMessage.buildBlockResponse(blockNumber, ProtocolConstants.RESULT_SUCCESS);
                }
                throw new Exception("未知的请求类型");
            }
            
            @Override
            public ProtocolMessage waitResponse(byte expectedCmd, long timeoutMs) throws Exception {
                // Mock实现：传输完成总是成功
                if (expectedCmd == ProtocolConstants.CMD_TRANSFER_COMPLETE) {
                    return ProtocolMessage.buildTransferComplete(ProtocolConstants.RESULT_SUCCESS);
                }
                throw new Exception("未知的响应类型");
            }
        };
    }
    
    /**
     * 生成测试数据
     */
    private static byte[] generateTestData(int size) {
        byte[] data = new byte[size];
        for (int i = 0; i < size; i++) {
            data[i] = (byte) (i % 256);
        }
        return data;
    }
}
