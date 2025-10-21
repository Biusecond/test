package com.filetransfer.error;

import com.filetransfer.protocol.FileTransferProtocol;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 文件传输错误处理器
 * 提供幂等性保证和错误处理机制
 */
public class FileTransferErrorHandler {
    
    // 客户端重试次数记录
    private static final Map<String, AtomicInteger> clientRetryCount = new ConcurrentHashMap<>();
    
    // 最大重试次数
    private static final int MAX_RETRY_COUNT = 3;
    
    // 客户端错误状态记录
    private static final Map<String, ClientErrorState> clientErrorStates = new ConcurrentHashMap<>();
    
    /**
     * 处理客户端错误
     * @param clientId 客户端ID
     * @param errorType 错误类型
     * @param errorMessage 错误消息
     * @return 是否应该重试
     */
    public static boolean handleClientError(String clientId, ErrorType errorType, String errorMessage) {
        System.err.println("客户端 " + clientId + " 发生错误: " + errorType + " - " + errorMessage);
        
        // 获取或创建客户端错误状态
        ClientErrorState errorState = clientErrorStates.computeIfAbsent(clientId, k -> new ClientErrorState());
        
        // 记录错误
        errorState.recordError(errorType, errorMessage);
        
        // 检查重试次数
        AtomicInteger retryCount = clientRetryCount.computeIfAbsent(clientId, k -> new AtomicInteger(0));
        int currentRetryCount = retryCount.get();
        
        if (currentRetryCount >= MAX_RETRY_COUNT) {
            System.err.println("客户端 " + clientId + " 重试次数超过限制，停止处理");
            return false;
        }
        
        // 根据错误类型决定是否重试
        boolean shouldRetry = shouldRetryForErrorType(errorType);
        
        if (shouldRetry) {
            retryCount.incrementAndGet();
            System.out.println("客户端 " + clientId + " 将重试，当前重试次数: " + retryCount.get());
        }
        
        return shouldRetry;
    }
    
    /**
     * 重置客户端错误状态
     * @param clientId 客户端ID
     */
    public static void resetClientErrorState(String clientId) {
        clientRetryCount.remove(clientId);
        clientErrorStates.remove(clientId);
        System.out.println("客户端 " + clientId + " 错误状态已重置");
    }
    
    /**
     * 根据错误类型判断是否应该重试
     * @param errorType 错误类型
     * @return 是否应该重试
     */
    private static boolean shouldRetryForErrorType(ErrorType errorType) {
        switch (errorType) {
            case NETWORK_ERROR:
            case TIMEOUT_ERROR:
            case BLOCK_NUMBER_MISMATCH:
                return true; // 网络相关错误可以重试
            case INVALID_COMMAND:
            case INVALID_FILENAME:
            case UNSUPPORTED_FILE_TYPE:
            case MD5_CHECKSUM_ERROR:
                return false; // 逻辑错误不应该重试
            case FILE_WRITE_ERROR:
                return true; // 文件写入错误可以重试
            case UNKNOWN_ERROR:
            default:
                return false; // 未知错误不重试
        }
    }
    
    /**
     * 获取客户端错误统计
     * @param clientId 客户端ID
     * @return 错误统计信息
     */
    public static String getClientErrorStats(String clientId) {
        ClientErrorState errorState = clientErrorStates.get(clientId);
        if (errorState == null) {
            return "无错误记录";
        }
        
        AtomicInteger retryCount = clientRetryCount.get(clientId);
        int retries = retryCount != null ? retryCount.get() : 0;
        
        return String.format("重试次数: %d, 错误总数: %d, 最后错误: %s", 
                retries, errorState.getTotalErrors(), errorState.getLastError());
    }
    
    /**
     * 错误类型枚举
     */
    public enum ErrorType {
        NETWORK_ERROR("网络错误"),
        TIMEOUT_ERROR("超时错误"),
        INVALID_COMMAND("无效指令"),
        INVALID_FILENAME("无效文件名"),
        UNSUPPORTED_FILE_TYPE("不支持的文件类型"),
        BLOCK_NUMBER_MISMATCH("块号不匹配"),
        MD5_CHECKSUM_ERROR("MD5校验错误"),
        FILE_WRITE_ERROR("文件写入错误"),
        UNKNOWN_ERROR("未知错误");
        
        private final String description;
        
        ErrorType(String description) {
            this.description = description;
        }
        
        public String getDescription() {
            return description;
        }
    }
    
    /**
     * 客户端错误状态
     */
    private static class ClientErrorState {
        private int totalErrors = 0;
        private String lastError = null;
        private long lastErrorTime = 0;
        
        public void recordError(ErrorType errorType, String errorMessage) {
            this.totalErrors++;
            this.lastError = errorType.getDescription() + ": " + errorMessage;
            this.lastErrorTime = System.currentTimeMillis();
        }
        
        public int getTotalErrors() { return totalErrors; }
        public String getLastError() { return lastError; }
        public long getLastErrorTime() { return lastErrorTime; }
    }
}