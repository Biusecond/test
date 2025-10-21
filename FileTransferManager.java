import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 文件传输管理器
 * 实现串行传输控制和幂等性保证
 */
public class FileTransferManager {
    
    // 串行传输锁 - 同一时间只能传输一个文件
    private final ReentrantLock transferLock = new ReentrantLock();
    
    // 当前活跃的传输会话
    private final AtomicReference<FileTransferSession> currentSession = new AtomicReference<>();
    
    // 所有会话历史记录（用于幂等性检查）
    private final Map<String, FileTransferSession> sessionHistory = new ConcurrentHashMap<>();
    
    // 传输超时时间（毫秒）
    private final long transferTimeoutMs;
    
    // 重试配置
    private final int maxRetryCount;
    
    // 定时清理线程池
    private final ScheduledExecutorService cleanupExecutor;
    
    public FileTransferManager() {
        this(ProtocolConstants.TIMEOUT_SECONDS * 1000, ProtocolConstants.MAX_RETRY_COUNT);
    }
    
    public FileTransferManager(long transferTimeoutMs, int maxRetryCount) {
        this.transferTimeoutMs = transferTimeoutMs;
        this.maxRetryCount = maxRetryCount;
        this.cleanupExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "FileTransferManager-Cleanup");
            t.setDaemon(true);
            return t;
        });
        
        // 定期清理过期会话（每分钟）
        cleanupExecutor.scheduleAtFixedRate(this::cleanupExpiredSessions, 1, 1, TimeUnit.MINUTES);
    }
    
    /**
     * 开始文件传输
     * 实现串行控制 - 同一时间只能传输一个文件
     * 
     * @param fileData 文件数据
     * @param blockSize 块大小
     * @return 传输会话
     * @throws IllegalStateException 如果已有文件正在传输
     */
    public FileTransferSession startTransfer(FileData fileData, int blockSize) {
        // 尝试获取传输锁（非阻塞）
        if (!transferLock.tryLock()) {
            FileTransferSession active = currentSession.get();
            throw new IllegalStateException(
                    "已有文件正在传输，请等待当前传输完成。当前传输: " + 
                    (active != null ? active.getFileData().getFilename() : "未知"));
        }
        
        try {
            // 检查是否已有活跃会话
            FileTransferSession existingSession = currentSession.get();
            if (existingSession != null && !isSessionTerminated(existingSession)) {
                throw new IllegalStateException(
                        "已有活跃传输会话: " + existingSession.getSessionId());
            }
            
            // 创建新会话
            String sessionId = generateSessionId();
            FileTransferSession session = new FileTransferSession(sessionId, fileData, blockSize);
            
            // 设置为当前会话
            currentSession.set(session);
            sessionHistory.put(sessionId, session);
            
            return session;
        } finally {
            transferLock.unlock();
        }
    }
    
    /**
     * 发送文件名阶段
     * 幂等性保证：重复发送相同文件名返回相同结果
     */
    public ProtocolMessage sendFilename(FileTransferSession session) {
        validateSession(session);
        
        // 状态转换
        if (session.getState() == FileTransferSession.TransferState.INIT) {
            session.setState(FileTransferSession.TransferState.SENDING_FILENAME);
        }
        
        // 构建发送文件名消息
        String transferFilename = session.getFileData().getTransferFilename();
        return ProtocolMessage.buildSendFilename(session.getBlockSize(), transferFilename);
    }
    
    /**
     * 处理文件名响应
     */
    public void handleFilenameResponse(FileTransferSession session, byte result) {
        validateSession(session);
        
        if (result == ProtocolConstants.RESULT_SUCCESS) {
            // 文件名发送成功，准备发送文件块
            session.setState(FileTransferSession.TransferState.SENDING_BLOCKS);
        } else if (result == ProtocolConstants.RESULT_FILE_EXISTS) {
            // 文件已存在 - 这是幂等性的体现
            session.setState(FileTransferSession.TransferState.COMPLETED);
            session.setErrorMessage("文件已存在");
        } else {
            // 发送失败
            session.setState(FileTransferSession.TransferState.FAILED);
            session.setErrorMessage("文件名发送失败");
            releaseSession(session);
        }
    }
    
    /**
     * 发送文件块
     * 幂等性保证：支持块的重复发送
     */
    public ProtocolMessage sendNextBlock(FileTransferSession session) {
        validateSession(session);
        
        if (session.getState() != FileTransferSession.TransferState.SENDING_BLOCKS) {
            throw new IllegalStateException("会话状态不正确，当前状态: " + session.getState());
        }
        
        // 获取下一个块号
        int blockNumber = session.nextBlockNumber();
        
        // 获取块数据
        byte[] blockData = session.getBlockData(blockNumber);
        
        // 构建发送块消息
        return ProtocolMessage.buildSendBlock(blockNumber, blockData);
    }
    
    /**
     * 重发当前块（用于失败重试）
     */
    public ProtocolMessage resendCurrentBlock(FileTransferSession session) {
        validateSession(session);
        
        int currentBlock = session.getCurrentBlockNumber();
        if (currentBlock < 1) {
            throw new IllegalStateException("没有可重发的块");
        }
        
        // 获取当前块数据
        byte[] blockData = session.getBlockData(currentBlock);
        
        // 构建发送块消息（使用当前块号，不递增）
        return ProtocolMessage.buildSendBlock(currentBlock, blockData);
    }
    
    /**
     * 处理文件块响应
     */
    public boolean handleBlockResponse(FileTransferSession session, int blockNumber, byte result) {
        validateSession(session);
        
        // 验证块号连续性
        int expectedBlockNumber = session.getCurrentBlockNumber();
        if (blockNumber != expectedBlockNumber) {
            session.setErrorMessage(String.format("块号不连续，期望 %d，实际 %d", 
                    expectedBlockNumber, blockNumber));
            return false;
        }
        
        if (result != ProtocolConstants.RESULT_SUCCESS) {
            session.setErrorMessage("块 " + blockNumber + " 发送失败");
            return false;
        }
        
        // 检查是否是最后一个块
        boolean isLastBlock = session.isLastBlock(blockNumber);
        
        // 如果最后一个块的大小等于指定块大小，需要发送空块
        if (isLastBlock) {
            byte[] lastBlockData = session.getBlockData(blockNumber);
            if (lastBlockData.length == session.getBlockSize()) {
                // 需要发送空块
                isLastBlock = false;
            }
        }
        
        return !isLastBlock; // 返回是否还有更多块
    }
    
    /**
     * 发送空块（文件大小刚好是块大小倍数时需要）
     */
    public ProtocolMessage sendEmptyBlock(FileTransferSession session) {
        validateSession(session);
        
        int blockNumber = session.nextBlockNumber();
        return ProtocolMessage.buildSendBlock(blockNumber, new byte[0]);
    }
    
    /**
     * 处理传输完成消息
     */
    public void handleTransferComplete(FileTransferSession session, byte result) {
        validateSession(session);
        
        if (result == ProtocolConstants.RESULT_SUCCESS) {
            session.setState(FileTransferSession.TransferState.COMPLETED);
        } else {
            session.setState(FileTransferSession.TransferState.FAILED);
            session.setErrorMessage("传输完成但验证失败（可能MD5校验失败）");
        }
        
        // 释放会话
        releaseSession(session);
    }
    
    /**
     * 完整的文件传输流程（带重试）
     */
    public TransferResult transferFile(FileData fileData, int blockSize, 
                                       MessageSender sender) throws InterruptedException {
        FileTransferSession session = null;
        int retryCount = 0;
        
        while (retryCount <= maxRetryCount) {
            try {
                // 开始传输
                if (session == null) {
                    session = startTransfer(fileData, blockSize);
                }
                
                // 1. 发送文件名
                ProtocolMessage filenameMsg = sendFilename(session);
                ProtocolMessage filenameResp = sender.sendAndWaitResponse(
                        filenameMsg, ProtocolConstants.CMD_FILENAME_RESPONSE, transferTimeoutMs);
                
                byte filenameResult = filenameResp.parseFilenameResponse();
                handleFilenameResponse(session, filenameResult);
                
                if (session.getState() == FileTransferSession.TransferState.COMPLETED) {
                    // 文件已存在，直接返回成功（幂等性）
                    return new TransferResult(true, session, "文件已存在");
                }
                
                if (session.getState() == FileTransferSession.TransferState.FAILED) {
                    throw new TransferException("文件名发送失败");
                }
                
                // 2. 发送文件块
                boolean hasMore = true;
                while (hasMore) {
                    ProtocolMessage blockMsg = sendNextBlock(session);
                    ProtocolMessage blockResp = sender.sendAndWaitResponse(
                            blockMsg, ProtocolConstants.CMD_BLOCK_RESPONSE, transferTimeoutMs);
                    
                    ProtocolMessage.BlockResponse blockResponse = blockResp.parseBlockResponse();
                    hasMore = handleBlockResponse(session, 
                            blockResponse.getBlockNumber(), blockResponse.getResult());
                    
                    if (!hasMore && session.getErrorMessage() != null) {
                        throw new TransferException("文件块发送失败: " + session.getErrorMessage());
                    }
                }
                
                // 3. 等待传输完成消息
                ProtocolMessage completeMsg = sender.waitResponse(
                        ProtocolConstants.CMD_TRANSFER_COMPLETE, transferTimeoutMs);
                byte completeResult = completeMsg.parseTransferComplete();
                handleTransferComplete(session, completeResult);
                
                if (session.getState() == FileTransferSession.TransferState.COMPLETED) {
                    return new TransferResult(true, session, "传输成功");
                } else {
                    throw new TransferException("传输失败: " + session.getErrorMessage());
                }
                
            } catch (Exception e) {
                retryCount++;
                if (retryCount > maxRetryCount) {
                    if (session != null) {
                        session.setState(FileTransferSession.TransferState.FAILED);
                        session.setErrorMessage("重试次数超限: " + e.getMessage());
                        releaseSession(session);
                    }
                    return new TransferResult(false, session, "传输失败: " + e.getMessage());
                }
                
                // 等待后重试
                Thread.sleep(1000 * retryCount);
                if (session != null) {
                    session.resetBlockNumber();
                    session.setState(FileTransferSession.TransferState.INIT);
                }
            }
        }
        
        return new TransferResult(false, session, "未知错误");
    }
    
    /**
     * 验证会话有效性
     */
    private void validateSession(FileTransferSession session) {
        if (session == null) {
            throw new IllegalArgumentException("会话不能为空");
        }
        
        FileTransferSession current = currentSession.get();
        if (current != session) {
            throw new IllegalStateException("会话不是当前活跃会话");
        }
        
        // 检查超时
        if (session.getDuration() > transferTimeoutMs) {
            session.setState(FileTransferSession.TransferState.FAILED);
            session.setErrorMessage("传输超时");
            releaseSession(session);
            throw new IllegalStateException("会话已超时");
        }
    }
    
    /**
     * 释放会话
     */
    private void releaseSession(FileTransferSession session) {
        currentSession.compareAndSet(session, null);
    }
    
    /**
     * 检查会话是否已终止
     */
    private boolean isSessionTerminated(FileTransferSession session) {
        FileTransferSession.TransferState state = session.getState();
        return state == FileTransferSession.TransferState.COMPLETED ||
               state == FileTransferSession.TransferState.FAILED;
    }
    
    /**
     * 清理过期会话
     */
    private void cleanupExpiredSessions() {
        long now = System.currentTimeMillis();
        sessionHistory.entrySet().removeIf(entry -> {
            FileTransferSession session = entry.getValue();
            return isSessionTerminated(session) && 
                   (now - session.getDuration() > 3600000); // 1小时后清理
        });
    }
    
    /**
     * 生成会话ID
     */
    private String generateSessionId() {
        return UUID.randomUUID().toString();
    }
    
    /**
     * 获取当前会话
     */
    public FileTransferSession getCurrentSession() {
        return currentSession.get();
    }
    
    /**
     * 关闭管理器
     */
    public void shutdown() {
        cleanupExecutor.shutdown();
    }
    
    /**
     * 消息发送器接口
     */
    public interface MessageSender {
        /**
         * 发送消息并等待响应
         */
        ProtocolMessage sendAndWaitResponse(ProtocolMessage request, 
                                           byte expectedResponseCmd, 
                                           long timeoutMs) throws Exception;
        
        /**
         * 等待响应消息
         */
        ProtocolMessage waitResponse(byte expectedCmd, long timeoutMs) throws Exception;
    }
    
    /**
     * 传输结果类
     */
    public static class TransferResult {
        private final boolean success;
        private final FileTransferSession session;
        private final String message;
        
        public TransferResult(boolean success, FileTransferSession session, String message) {
            this.success = success;
            this.session = session;
            this.message = message;
        }
        
        public boolean isSuccess() {
            return success;
        }
        
        public FileTransferSession getSession() {
            return session;
        }
        
        public String getMessage() {
            return message;
        }
        
        @Override
        public String toString() {
            return String.format("TransferResult[success=%s, message=%s, session=%s]",
                    success, message, session);
        }
    }
    
    /**
     * 传输异常
     */
    public static class TransferException extends Exception {
        public TransferException(String message) {
            super(message);
        }
        
        public TransferException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
