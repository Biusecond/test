package com.filetransfer;

import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 文件传输状态管理类
 * 保证同一时间只能发送一个文件，实现串行发送和幂等性
 */
public class FileTransferState {
    
    private final ReentrantLock transferLock = new ReentrantLock();
    private final AtomicBoolean isTransferring = new AtomicBoolean(false);
    private final AtomicInteger currentBlockNumber = new AtomicInteger(0);
    private final Map<String, FileTransferSession> activeSessions = new ConcurrentHashMap<>();
    
    /**
     * 文件传输会话信息
     */
    public static class FileTransferSession {
        private final String sessionId;
        private final String filename;
        private final int blockSize;
        private final byte[] fileContent;
        private final String md5Hash;
        private final long startTime;
        private volatile int expectedBlockNumber;
        private volatile boolean isCompleted;
        private volatile boolean isFailed;
        
        public FileTransferSession(String sessionId, String filename, int blockSize, 
                                 byte[] fileContent, String md5Hash) {
            this.sessionId = sessionId;
            this.filename = filename;
            this.blockSize = blockSize;
            this.fileContent = fileContent;
            this.md5Hash = md5Hash;
            this.startTime = System.currentTimeMillis();
            this.expectedBlockNumber = 1;
            this.isCompleted = false;
            this.isFailed = false;
        }
        
        // Getters and setters
        public String getSessionId() { return sessionId; }
        public String getFilename() { return filename; }
        public int getBlockSize() { return blockSize; }
        public byte[] getFileContent() { return fileContent; }
        public String getMd5Hash() { return md5Hash; }
        public long getStartTime() { return startTime; }
        public int getExpectedBlockNumber() { return expectedBlockNumber; }
        public void setExpectedBlockNumber(int expectedBlockNumber) { this.expectedBlockNumber = expectedBlockNumber; }
        public boolean isCompleted() { return isCompleted; }
        public void setCompleted(boolean completed) { this.isCompleted = completed; }
        public boolean isFailed() { return isFailed; }
        public void setFailed(boolean failed) { this.isFailed = failed; }
    }
    
    /**
     * 尝试开始文件传输
     * @param sessionId 会话ID
     * @param filename 文件名
     * @param blockSize 块大小
     * @param fileContent 文件内容
     * @param md5Hash MD5校验码
     * @return 是否成功开始传输
     */
    public boolean tryStartTransfer(String sessionId, String filename, int blockSize, 
                                  byte[] fileContent, String md5Hash) {
        if (isTransferring.get()) {
            return false; // 已有文件在传输中
        }
        
        transferLock.lock();
        try {
            if (isTransferring.get()) {
                return false;
            }
            
            // 检查是否已存在相同的传输会话（幂等性）
            if (activeSessions.containsKey(sessionId)) {
                FileTransferSession existingSession = activeSessions.get(sessionId);
                if (existingSession.isCompleted()) {
                    // 已完成，可以重新开始
                    activeSessions.remove(sessionId);
                } else if (!existingSession.isFailed()) {
                    // 正在传输中，拒绝新的传输请求
                    return false;
                } else {
                    // 之前失败，可以重新开始
                    activeSessions.remove(sessionId);
                }
            }
            
            // 创建新的传输会话
            FileTransferSession session = new FileTransferSession(sessionId, filename, 
                                                                blockSize, fileContent, md5Hash);
            activeSessions.put(sessionId, session);
            isTransferring.set(true);
            currentBlockNumber.set(0);
            
            return true;
        } finally {
            transferLock.unlock();
        }
    }
    
    /**
     * 完成文件传输
     * @param sessionId 会话ID
     * @param success 是否成功
     */
    public void completeTransfer(String sessionId, boolean success) {
        transferLock.lock();
        try {
            FileTransferSession session = activeSessions.get(sessionId);
            if (session != null) {
                if (success) {
                    session.setCompleted(true);
                } else {
                    session.setFailed(true);
                }
            }
            
            // 清理状态
            activeSessions.remove(sessionId);
            isTransferring.set(false);
            currentBlockNumber.set(0);
        } finally {
            transferLock.unlock();
        }
    }
    
    /**
     * 获取当前传输会话
     * @param sessionId 会话ID
     * @return 传输会话，如果不存在返回null
     */
    public FileTransferSession getCurrentSession(String sessionId) {
        return activeSessions.get(sessionId);
    }
    
    /**
     * 检查是否有文件正在传输
     * @return 是否有文件正在传输
     */
    public boolean isTransferring() {
        return isTransferring.get();
    }
    
    /**
     * 获取下一个块号
     * @return 下一个块号
     */
    public int getNextBlockNumber() {
        return currentBlockNumber.incrementAndGet();
    }
    
    /**
     * 验证块号是否连续
     * @param sessionId 会话ID
     * @param blockNumber 块号
     * @return 是否连续
     */
    public boolean validateBlockNumber(String sessionId, int blockNumber) {
        FileTransferSession session = activeSessions.get(sessionId);
        if (session == null) {
            return false;
        }
        
        return blockNumber == session.getExpectedBlockNumber();
    }
    
    /**
     * 更新期望的块号
     * @param sessionId 会话ID
     * @param blockNumber 当前块号
     */
    public void updateExpectedBlockNumber(String sessionId, int blockNumber) {
        FileTransferSession session = activeSessions.get(sessionId);
        if (session != null) {
            session.setExpectedBlockNumber(blockNumber + 1);
        }
    }
    
    /**
     * 清理超时的会话
     * @param timeoutMs 超时时间（毫秒）
     */
    public void cleanupTimeoutSessions(long timeoutMs) {
        long currentTime = System.currentTimeMillis();
        activeSessions.entrySet().removeIf(entry -> {
            FileTransferSession session = entry.getValue();
            return (currentTime - session.getStartTime()) > timeoutMs;
        });
    }
    
    /**
     * 强制清理所有会话
     */
    public void forceCleanup() {
        transferLock.lock();
        try {
            activeSessions.clear();
            isTransferring.set(false);
            currentBlockNumber.set(0);
        } finally {
            transferLock.unlock();
        }
    }
}