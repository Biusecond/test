package com.filetransfer.session;

import com.filetransfer.model.FileTransferObject;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 文件传输会话，管理单个文件的传输状态
 */
public class FileTransferSession {
    
    public enum SessionState {
        IDLE,           // 空闲状态
        FILENAME_SENT,  // 文件名已发送
        TRANSFERRING,   // 正在传输
        COMPLETED,      // 传输完成
        FAILED          // 传输失败
    }
    
    private final String sessionId;
    private final FileTransferObject fileObject;
    private final int blockSize;
    private final ReentrantLock lock = new ReentrantLock();
    
    private SessionState state = SessionState.IDLE;
    private AtomicInteger currentBlockNumber = new AtomicInteger(1);
    private int totalBlocks;
    private long startTime;
    private String lastError;
    
    public FileTransferSession(String sessionId, FileTransferObject fileObject, int blockSize) {
        this.sessionId = sessionId;
        this.fileObject = fileObject;
        this.blockSize = blockSize;
        this.totalBlocks = calculateTotalBlocks();
        this.startTime = System.currentTimeMillis();
    }
    
    private int calculateTotalBlocks() {
        int contentLength = fileObject.getContentLength();
        return (contentLength + blockSize - 1) / blockSize; // 向上取整
    }
    
    /**
     * 获取指定块号的数据
     */
    public byte[] getBlockData(int blockNumber) {
        lock.lock();
        try {
            if (blockNumber < 1 || blockNumber > totalBlocks) {
                return null;
            }
            
            int startIndex = (blockNumber - 1) * blockSize;
            int endIndex = Math.min(startIndex + blockSize, fileObject.getContentLength());
            
            byte[] blockData = new byte[endIndex - startIndex];
            System.arraycopy(fileObject.getContent(), startIndex, blockData, 0, blockData.length);
            
            return blockData;
        } finally {
            lock.unlock();
        }
    }
    
    /**
     * 检查是否是最后一个块
     */
    public boolean isLastBlock(int blockNumber) {
        return blockNumber == totalBlocks;
    }
    
    /**
     * 检查块大小是否小于指定块大小（表示文件传输完毕）
     */
    public boolean isBlockSizeLessThanExpected(int blockNumber) {
        byte[] blockData = getBlockData(blockNumber);
        return blockData != null && blockData.length < blockSize;
    }
    
    /**
     * 验证块号是否连续
     */
    public boolean isValidBlockNumber(int blockNumber) {
        return blockNumber == currentBlockNumber.get();
    }
    
    /**
     * 前进到下一个块
     */
    public void advanceToNextBlock() {
        lock.lock();
        try {
            currentBlockNumber.incrementAndGet();
        } finally {
            lock.unlock();
        }
    }
    
    /**
     * 重置当前块号（用于重传）
     */
    public void resetCurrentBlock() {
        // 当前块号保持不变，允许重传
    }
    
    // Getters and Setters
    public String getSessionId() {
        return sessionId;
    }
    
    public FileTransferObject getFileObject() {
        return fileObject;
    }
    
    public int getBlockSize() {
        return blockSize;
    }
    
    public SessionState getState() {
        lock.lock();
        try {
            return state;
        } finally {
            lock.unlock();
        }
    }
    
    public void setState(SessionState state) {
        lock.lock();
        try {
            this.state = state;
        } finally {
            lock.unlock();
        }
    }
    
    public int getCurrentBlockNumber() {
        return currentBlockNumber.get();
    }
    
    public int getTotalBlocks() {
        return totalBlocks;
    }
    
    public long getStartTime() {
        return startTime;
    }
    
    public String getLastError() {
        lock.lock();
        try {
            return lastError;
        } finally {
            lock.unlock();
        }
    }
    
    public void setLastError(String lastError) {
        lock.lock();
        try {
            this.lastError = lastError;
        } finally {
            lock.unlock();
        }
    }
    
    /**
     * 获取传输进度百分比
     */
    public double getProgress() {
        if (totalBlocks == 0) return 100.0;
        return ((double) (currentBlockNumber.get() - 1) / totalBlocks) * 100.0;
    }
    
    @Override
    public String toString() {
        return String.format("FileTransferSession{sessionId='%s', state=%s, progress=%.2f%%, currentBlock=%d/%d}", 
                           sessionId, state, getProgress(), currentBlockNumber.get() - 1, totalBlocks);
    }
}