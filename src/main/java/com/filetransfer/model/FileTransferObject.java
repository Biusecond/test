package com.filetransfer.model;

import java.io.Serializable;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 文件传输对象，代表要传输的文件内容
 */
public class FileTransferObject implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String fileName;
    private byte[] content;
    private String fileExtension;
    private boolean enableMd5Check;
    private String md5Hash;
    
    public FileTransferObject(String fileName, byte[] content, String fileExtension) {
        this(fileName, content, fileExtension, false);
    }
    
    public FileTransferObject(String fileName, byte[] content, String fileExtension, boolean enableMd5Check) {
        this.fileName = fileName;
        this.content = content != null ? content : new byte[0];
        this.fileExtension = fileExtension;
        this.enableMd5Check = enableMd5Check;
        
        if (enableMd5Check) {
            this.md5Hash = calculateMd5();
        }
    }
    
    /**
     * 计算文件内容的MD5值
     */
    private String calculateMd5() {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hash = md.digest(content);
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("MD5 algorithm not available", e);
        }
    }
    
    /**
     * 获取传输用的文件名（包含MD5校验码）
     */
    public String getTransferFileName() {
        if (enableMd5Check && md5Hash != null) {
            return fileName + "_" + md5Hash + "." + fileExtension;
        } else {
            return fileName + "." + fileExtension;
        }
    }
    
    /**
     * 验证MD5校验码
     */
    public boolean verifyMd5() {
        if (!enableMd5Check) {
            return true;
        }
        String currentMd5 = calculateMd5();
        return currentMd5.equals(md5Hash);
    }
    
    // Getters and Setters
    public String getFileName() {
        return fileName;
    }
    
    public void setFileName(String fileName) {
        this.fileName = fileName;
    }
    
    public byte[] getContent() {
        return content;
    }
    
    public void setContent(byte[] content) {
        this.content = content;
        if (enableMd5Check) {
            this.md5Hash = calculateMd5();
        }
    }
    
    public String getFileExtension() {
        return fileExtension;
    }
    
    public void setFileExtension(String fileExtension) {
        this.fileExtension = fileExtension;
    }
    
    public boolean isEnableMd5Check() {
        return enableMd5Check;
    }
    
    public void setEnableMd5Check(boolean enableMd5Check) {
        this.enableMd5Check = enableMd5Check;
        if (enableMd5Check && md5Hash == null) {
            this.md5Hash = calculateMd5();
        }
    }
    
    public String getMd5Hash() {
        return md5Hash;
    }
    
    public int getContentLength() {
        return content.length;
    }
}