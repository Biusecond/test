import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 文件传输会话
 * 管理单个文件的传输状态
 */
public class FileTransferSession {
    
    /**
     * 传输状态枚举
     */
    public enum TransferState {
        INIT,               // 初始化
        SENDING_FILENAME,   // 发送文件名中
        SENDING_BLOCKS,     // 发送文件块中
        COMPLETED,          // 传输完成
        FAILED              // 传输失败
    }
    
    private final String sessionId;                 // 会话ID
    private final FileData fileData;                // 文件数据
    private final int blockSize;                    // 块大小
    private final AtomicInteger currentBlockNumber; // 当前块号
    private final AtomicLong createTime;            // 创建时间
    private volatile TransferState state;           // 传输状态
    private volatile String errorMessage;           // 错误信息
    private final int totalBlocks;                  // 总块数
    
    public FileTransferSession(String sessionId, FileData fileData, int blockSize) {
        this.sessionId = sessionId;
        this.fileData = fileData;
        this.blockSize = blockSize;
        this.currentBlockNumber = new AtomicInteger(0);
        this.createTime = new AtomicLong(System.currentTimeMillis());
        this.state = TransferState.INIT;
        
        // 计算总块数
        int fileSize = fileData.getSize();
        this.totalBlocks = (fileSize + blockSize - 1) / blockSize;
    }
    
    public String getSessionId() {
        return sessionId;
    }
    
    public FileData getFileData() {
        return fileData;
    }
    
    public int getBlockSize() {
        return blockSize;
    }
    
    public TransferState getState() {
        return state;
    }
    
    public void setState(TransferState state) {
        this.state = state;
    }
    
    public String getErrorMessage() {
        return errorMessage;
    }
    
    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }
    
    public int getCurrentBlockNumber() {
        return currentBlockNumber.get();
    }
    
    public int getTotalBlocks() {
        return totalBlocks;
    }
    
    /**
     * 获取下一个块号（从1开始）
     */
    public int nextBlockNumber() {
        return currentBlockNumber.incrementAndGet();
    }
    
    /**
     * 获取指定块号的数据
     */
    public byte[] getBlockData(int blockNumber) {
        if (blockNumber < 1 || blockNumber > totalBlocks) {
            throw new IllegalArgumentException("块号超出范围: " + blockNumber);
        }
        
        byte[] content = fileData.getContent();
        int offset = (blockNumber - 1) * blockSize;
        int length = Math.min(blockSize, content.length - offset);
        
        byte[] blockData = new byte[length];
        System.arraycopy(content, offset, blockData, 0, length);
        return blockData;
    }
    
    /**
     * 检查是否是最后一个块
     */
    public boolean isLastBlock(int blockNumber) {
        return blockNumber == totalBlocks;
    }
    
    /**
     * 获取会话持续时间（毫秒）
     */
    public long getDuration() {
        return System.currentTimeMillis() - createTime.get();
    }
    
    /**
     * 获取传输进度（百分比）
     */
    public int getProgress() {
        if (totalBlocks == 0) {
            return 100;
        }
        return (currentBlockNumber.get() * 100) / totalBlocks;
    }
    
    /**
     * 重置块号（用于重试）
     */
    public void resetBlockNumber() {
        currentBlockNumber.set(0);
    }
    
    @Override
    public String toString() {
        return String.format("Session[id=%s, file=%s, state=%s, progress=%d%%, blocks=%d/%d]",
                sessionId, fileData.getFilename(), state, getProgress(), 
                currentBlockNumber.get(), totalBlocks);
    }
}
