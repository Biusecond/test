package com.filetransfer.service.impl;

import com.filetransfer.model.FileTransferObject;
import com.filetransfer.service.FileService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.ConcurrentHashMap;

/**
 * 内存文件服务实现
 * 将文件对象存储在内存中
 */
public class InMemoryFileService implements FileService {
    private static final Logger logger = LoggerFactory.getLogger(InMemoryFileService.class);
    
    private final ConcurrentHashMap<String, FileTransferObject> fileStorage = new ConcurrentHashMap<>();
    
    @Override
    public FileTransferObject getFileByName(String filename) {
        logger.debug("Getting file: {}", filename);
        return fileStorage.get(filename);
    }
    
    @Override
    public void saveFile(String filename, FileTransferObject fileObject) {
        logger.info("Saving file: {}", filename);
        fileStorage.put(filename, fileObject);
    }
    
    @Override
    public boolean deleteFile(String filename) {
        logger.info("Deleting file: {}", filename);
        return fileStorage.remove(filename) != null;
    }
    
    @Override
    public boolean fileExists(String filename) {
        return fileStorage.containsKey(filename);
    }
    
    @Override
    public String[] listFiles() {
        return fileStorage.keySet().toArray(new String[0]);
    }
    
    /**
     * 获取存储统计信息
     */
    public String getStorageStats() {
        int totalFiles = fileStorage.size();
        long totalSize = fileStorage.values().stream()
                .mapToLong(f -> f.getContentLength())
                .sum();
        
        return String.format("Files: %d, Total size: %d bytes", totalFiles, totalSize);
    }
    
    /**
     * 清空所有文件
     */
    public void clearAll() {
        logger.warn("Clearing all files from storage");
        fileStorage.clear();
    }
}