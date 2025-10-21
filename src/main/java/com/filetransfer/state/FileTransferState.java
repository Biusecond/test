package com.filetransfer.state;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.Map;

/**
 * 文件传输状态管理类
 * 确保同一时间只能发送一个文件（串行处理）
 */
public class FileTransferState {
    
    // 全局锁，确保文件传输的串行性
    private static final ReentrantLock globalTransferLock = new ReentrantLock();
    
    // 当前正在传输的文件信息
    private static volatile String currentTransferringFile = null;
    
    // 每个客户端的文件传输状态
    private static final Map<String, ClientTransferState> clientStates = new ConcurrentHashMap<>();
    
    /**
     * 尝试开始文件传输
     * @param clientId 客户端ID
     * @param filename 文件名
     * @return true表示可以开始传输，false表示有其他文件正在传输
     */
    public static boolean tryStartTransfer(String clientId, String filename) {
        globalTransferLock.lock();
        try {
            // 检查是否有其他文件正在传输
            if (currentTransferringFile != null && !currentTransferringFile.equals(filename)) {
                return false;
            }
            
            // 设置当前传输文件
            currentTransferringFile = filename;
            
            // 初始化客户端状态
            clientStates.put(clientId, new ClientTransferState(filename));
            
            return true;
        } finally {
            globalTransferLock.unlock();
        }
    }
    
    /**
     * 完成文件传输
     * @param clientId 客户端ID
     */
    public static void completeTransfer(String clientId) {
        globalTransferLock.lock();
        try {
            ClientTransferState state = clientStates.get(clientId);
            if (state != null && state.getFilename().equals(currentTransferringFile)) {
                currentTransferringFile = null;
            }
            clientStates.remove(clientId);
        } finally {
            globalTransferLock.unlock();
        }
    }
    
    /**
     * 获取客户端传输状态
     * @param clientId 客户端ID
     * @return 客户端传输状态，如果不存在返回null
     */
    public static ClientTransferState getClientState(String clientId) {
        return clientStates.get(clientId);
    }
    
    /**
     * 检查是否有文件正在传输
     * @return true表示有文件正在传输
     */
    public static boolean isTransferInProgress() {
        return currentTransferringFile != null;
    }
    
    /**
     * 获取当前正在传输的文件名
     * @return 当前正在传输的文件名，如果没有则返回null
     */
    public static String getCurrentTransferringFile() {
        return currentTransferringFile;
    }
    
    /**
     * 客户端文件传输状态
     */
    public static class ClientTransferState {
        private final String filename;
        private final long startTime;
        private int expectedBlockNumber;
        private int blockSize;
        private boolean filenameReceived;
        private boolean transferComplete;
        private final StringBuilder fileContent;
        private String originalFilename;
        private String md5Hash;
        
        public ClientTransferState(String filename) {
            this.filename = filename;
            this.startTime = System.currentTimeMillis();
            this.expectedBlockNumber = 1;
            this.filenameReceived = false;
            this.transferComplete = false;
            this.fileContent = new StringBuilder();
        }
        
        public String getFilename() { return filename; }
        public long getStartTime() { return startTime; }
        public int getExpectedBlockNumber() { return expectedBlockNumber; }
        public int getBlockSize() { return blockSize; }
        public boolean isFilenameReceived() { return filenameReceived; }
        public boolean isTransferComplete() { return transferComplete; }
        public String getFileContent() { return fileContent.toString(); }
        public String getOriginalFilename() { return originalFilename; }
        public String getMd5Hash() { return md5Hash; }
        
        public void setBlockSize(int blockSize) { this.blockSize = blockSize; }
        public void setFilenameReceived(boolean filenameReceived) { this.filenameReceived = filenameReceived; }
        public void setTransferComplete(boolean transferComplete) { this.transferComplete = transferComplete; }
        public void setOriginalFilename(String originalFilename) { this.originalFilename = originalFilename; }
        public void setMd5Hash(String md5Hash) { this.md5Hash = md5Hash; }
        
        public void appendContent(String content) {
            this.fileContent.append(content);
        }
        
        public void incrementExpectedBlockNumber() {
            this.expectedBlockNumber++;
        }
        
        public boolean isExpectedBlock(int blockNumber) {
            return blockNumber == expectedBlockNumber;
        }
        
        public void reset() {
            this.expectedBlockNumber = 1;
            this.filenameReceived = false;
            this.transferComplete = false;
            this.fileContent.setLength(0);
            this.originalFilename = null;
            this.md5Hash = null;
        }
    }
}