package com.filetransfer.service;

import com.filetransfer.model.FileTransferObject;

/**
 * 文件服务接口
 * 用于管理文件对象的获取和存储
 */
public interface FileService {
    
    /**
     * 根据文件名获取文件对象
     */
    FileTransferObject getFileByName(String filename);
    
    /**
     * 保存文件对象
     */
    void saveFile(String filename, FileTransferObject fileObject);
    
    /**
     * 删除文件
     */
    boolean deleteFile(String filename);
    
    /**
     * 检查文件是否存在
     */
    boolean fileExists(String filename);
    
    /**
     * 获取文件列表
     */
    String[] listFiles();
}