package com.filetransfer.manager;

import com.filetransfer.model.FileTransferObject;
import com.filetransfer.session.FileTransferSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 串行文件传输管理器
 * 保证同一时间只能传输一个文件，实现幂等性控制
 */
public class SerialFileTransferManager {
    private static final Logger logger = LoggerFactory.getLogger(SerialFileTransferManager.class);
    
    private final ReentrantLock transferLock = new ReentrantLock();
    private final AtomicReference<FileTransferSession> currentSession = new AtomicReference<>();
    private final ConcurrentHashMap<String, FileTransferSession> sessionHistory = new ConcurrentHashMap<>();
    
    // 单例实例
    private static final SerialFileTransferManager INSTANCE = new SerialFileTransferManager();
    
    private SerialFileTransferManager() {}
    
    public static SerialFileTransferManager getInstance() {
        return INSTANCE;
    }
    
    /**
     * 开始新的文件传输会话
     * 实现幂等性：如果相同的文件传输请求已存在，返回现有会话
     */
    public FileTransferSession startFileTransfer(String clientId, String fileName, 
                                               FileTransferObject fileObject, int blockSize) {
        transferLock.lock();
        try {
            String sessionId = generateSessionId(clientId, fileName);
            
            // 检查是否已存在相同的传输会话（幂等性）
            FileTransferSession existingSession = sessionHistory.get(sessionId);
            if (existingSession != null) {
                FileTransferSession.SessionState state = existingSession.getState();
                if (state == FileTransferSession.SessionState.TRANSFERRING || 
                    state == FileTransferSession.SessionState.FILENAME_SENT) {
                    logger.info("File transfer session already exists: {}", sessionId);
                    return existingSession;
                } else if (state == FileTransferSession.SessionState.COMPLETED) {
                    logger.info("File transfer already completed: {}", sessionId);
                    return existingSession;
                }
            }
            
            // 检查是否有其他文件正在传输
            FileTransferSession current = currentSession.get();
            if (current != null) {
                FileTransferSession.SessionState currentState = current.getState();
                if (currentState == FileTransferSession.SessionState.TRANSFERRING || 
                    currentState == FileTransferSession.SessionState.FILENAME_SENT) {
                    throw new IllegalStateException("Another file transfer is in progress: " + current.getSessionId());
                }
            }
            
            // 创建新的传输会话
            FileTransferSession newSession = new FileTransferSession(sessionId, fileObject, blockSize);
            currentSession.set(newSession);
            sessionHistory.put(sessionId, newSession);
            
            logger.info("Started new file transfer session: {}", sessionId);
            return newSession;
            
        } finally {
            transferLock.unlock();
        }
    }
    
    /**
     * 完成文件传输会话
     */
    public void completeFileTransfer(String sessionId, boolean success) {
        transferLock.lock();
        try {
            FileTransferSession session = sessionHistory.get(sessionId);
            if (session != null) {
                if (success) {
                    session.setState(FileTransferSession.SessionState.COMPLETED);
                    logger.info("File transfer completed successfully: {}", sessionId);
                } else {
                    session.setState(FileTransferSession.SessionState.FAILED);
                    logger.warn("File transfer failed: {}", sessionId);
                }
                
                // 如果这是当前会话，清除当前会话引用
                if (currentSession.get() == session) {
                    currentSession.set(null);
                }
            }
        } finally {
            transferLock.unlock();
        }
    }
    
    /**
     * 获取当前传输会话
     */
    public FileTransferSession getCurrentSession() {
        return currentSession.get();
    }
    
    /**
     * 根据会话ID获取传输会话
     */
    public FileTransferSession getSession(String sessionId) {
        return sessionHistory.get(sessionId);
    }
    
    /**
     * 检查是否有文件正在传输
     */
    public boolean isTransferInProgress() {
        FileTransferSession current = currentSession.get();
        if (current == null) {
            return false;
        }
        
        FileTransferSession.SessionState state = current.getState();
        return state == FileTransferSession.SessionState.TRANSFERRING || 
               state == FileTransferSession.SessionState.FILENAME_SENT;
    }
    
    /**
     * 取消当前传输
     */
    public void cancelCurrentTransfer(String reason) {
        transferLock.lock();
        try {
            FileTransferSession current = currentSession.get();
            if (current != null) {
                current.setState(FileTransferSession.SessionState.FAILED);
                current.setLastError(reason);
                currentSession.set(null);
                logger.warn("Cancelled file transfer: {} - {}", current.getSessionId(), reason);
            }
        } finally {
            transferLock.unlock();
        }
    }
    
    /**
     * 生成会话ID
     */
    private String generateSessionId(String clientId, String fileName) {
        return clientId + "_" + fileName + "_" + System.currentTimeMillis();
    }
    
    /**
     * 清理历史会话（可定期调用以释放内存）
     */
    public void cleanupOldSessions(long maxAgeMillis) {
        transferLock.lock();
        try {
            long currentTime = System.currentTimeMillis();
            sessionHistory.entrySet().removeIf(entry -> {
                FileTransferSession session = entry.getValue();
                boolean isOld = (currentTime - session.getStartTime()) > maxAgeMillis;
                boolean isCompleted = session.getState() == FileTransferSession.SessionState.COMPLETED ||
                                    session.getState() == FileTransferSession.SessionState.FAILED;
                return isOld && isCompleted;
            });
        } finally {
            transferLock.unlock();
        }
    }
    
    /**
     * 获取传输统计信息
     */
    public String getTransferStats() {
        FileTransferSession current = currentSession.get();
        int totalSessions = sessionHistory.size();
        
        if (current != null) {
            return String.format("Current: %s, Total sessions: %d", current.toString(), totalSessions);
        } else {
            return String.format("No active transfer, Total sessions: %d", totalSessions);
        }
    }
}