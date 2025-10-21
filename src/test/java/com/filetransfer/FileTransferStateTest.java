package com.filetransfer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import static org.junit.jupiter.api.Assertions.*;

/**
 * FileTransferState 单元测试
 */
public class FileTransferStateTest {
    
    private FileTransferState stateManager;
    
    @BeforeEach
    public void setUp() {
        stateManager = new FileTransferState();
    }
    
    @Test
    public void testTryStartTransfer() {
        String sessionId = "test-session-1";
        String filename = "test.txt";
        int blockSize = 1024;
        byte[] fileContent = "test content".getBytes();
        String md5Hash = "test-md5";
        
        // 第一次开始传输应该成功
        boolean result1 = stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        assertTrue(result1);
        assertTrue(stateManager.isTransferring());
        
        // 第二次尝试开始传输应该失败（已有文件在传输中）
        boolean result2 = stateManager.tryStartTransfer("test-session-2", "test2.txt", blockSize, fileContent, md5Hash);
        assertFalse(result2);
    }
    
    @Test
    public void testCompleteTransfer() {
        String sessionId = "test-session-1";
        String filename = "test.txt";
        int blockSize = 1024;
        byte[] fileContent = "test content".getBytes();
        String md5Hash = "test-md5";
        
        // 开始传输
        stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        assertTrue(stateManager.isTransferring());
        
        // 完成传输
        stateManager.completeTransfer(sessionId, true);
        assertFalse(stateManager.isTransferring());
        
        // 现在可以开始新的传输
        boolean result = stateManager.tryStartTransfer("test-session-2", "test2.txt", blockSize, fileContent, md5Hash);
        assertTrue(result);
    }
    
    @Test
    public void testGetCurrentSession() {
        String sessionId = "test-session-1";
        String filename = "test.txt";
        int blockSize = 1024;
        byte[] fileContent = "test content".getBytes();
        String md5Hash = "test-md5";
        
        // 开始传输
        stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        
        // 获取当前会话
        FileTransferState.FileTransferSession session = stateManager.getCurrentSession(sessionId);
        assertNotNull(session);
        assertEquals(sessionId, session.getSessionId());
        assertEquals(filename, session.getFilename());
        assertEquals(blockSize, session.getBlockSize());
        assertEquals(md5Hash, session.getMd5Hash());
        assertFalse(session.isCompleted());
        assertFalse(session.isFailed());
    }
    
    @Test
    public void testValidateBlockNumber() {
        String sessionId = "test-session-1";
        String filename = "test.txt";
        int blockSize = 1024;
        byte[] fileContent = "test content".getBytes();
        String md5Hash = "test-md5";
        
        // 开始传输
        stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        
        // 验证块号
        assertTrue(stateManager.validateBlockNumber(sessionId, 1));
        assertFalse(stateManager.validateBlockNumber(sessionId, 2));
        assertFalse(stateManager.validateBlockNumber(sessionId, 0));
        
        // 更新期望块号
        stateManager.updateExpectedBlockNumber(sessionId, 1);
        assertTrue(stateManager.validateBlockNumber(sessionId, 2));
    }
    
    @Test
    public void testGetNextBlockNumber() {
        String sessionId = "test-session-1";
        String filename = "test.txt";
        int blockSize = 1024;
        byte[] fileContent = "test content".getBytes();
        String md5Hash = "test-md5";
        
        // 开始传输
        stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        
        // 获取下一个块号
        int blockNumber1 = stateManager.getNextBlockNumber();
        assertEquals(1, blockNumber1);
        
        int blockNumber2 = stateManager.getNextBlockNumber();
        assertEquals(2, blockNumber2);
    }
    
    @Test
    public void testIdempotency() {
        String sessionId = "test-session-1";
        String filename = "test.txt";
        int blockSize = 1024;
        byte[] fileContent = "test content".getBytes();
        String md5Hash = "test-md5";
        
        // 第一次开始传输
        boolean result1 = stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        assertTrue(result1);
        
        // 完成传输
        stateManager.completeTransfer(sessionId, true);
        
        // 第二次开始相同会话的传输应该成功（幂等性）
        boolean result2 = stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        assertTrue(result2);
    }
    
    @Test
    public void testForceCleanup() {
        String sessionId = "test-session-1";
        String filename = "test.txt";
        int blockSize = 1024;
        byte[] fileContent = "test content".getBytes();
        String md5Hash = "test-md5";
        
        // 开始传输
        stateManager.tryStartTransfer(sessionId, filename, blockSize, fileContent, md5Hash);
        assertTrue(stateManager.isTransferring());
        
        // 强制清理
        stateManager.forceCleanup();
        assertFalse(stateManager.isTransferring());
        
        // 现在可以开始新的传输
        boolean result = stateManager.tryStartTransfer("test-session-2", "test2.txt", blockSize, fileContent, md5Hash);
        assertTrue(result);
    }
}