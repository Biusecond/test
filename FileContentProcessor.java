package com.filetransfer;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;

/**
 * 文件内容处理器
 * 负责文件内容分块、MD5校验等功能
 */
public class FileContentProcessor {
    
    /**
     * 文件块信息
     */
    public static class FileBlock {
        private final int blockNumber;
        private final byte[] content;
        private final boolean isLastBlock;
        
        public FileBlock(int blockNumber, byte[] content, boolean isLastBlock) {
            this.blockNumber = blockNumber;
            this.content = content;
            this.isLastBlock = isLastBlock;
        }
        
        public int getBlockNumber() { return blockNumber; }
        public byte[] getContent() { return content; }
        public boolean isLastBlock() { return isLastBlock; }
    }
    
    /**
     * 将文件内容分块
     * @param fileContent 文件内容
     * @param blockSize 块大小
     * @return 文件块列表
     */
    public static List<FileBlock> splitIntoBlocks(byte[] fileContent, int blockSize) {
        List<FileBlock> blocks = new ArrayList<>();
        
        if (fileContent == null || fileContent.length == 0) {
            return blocks;
        }
        
        int totalBlocks = (int) Math.ceil((double) fileContent.length / blockSize);
        
        for (int i = 0; i < totalBlocks; i++) {
            int startIndex = i * blockSize;
            int endIndex = Math.min(startIndex + blockSize, fileContent.length);
            int actualBlockSize = endIndex - startIndex;
            
            byte[] blockContent = new byte[actualBlockSize];
            System.arraycopy(fileContent, startIndex, blockContent, 0, actualBlockSize);
            
            boolean isLastBlock = (i == totalBlocks - 1);
            blocks.add(new FileBlock(i + 1, blockContent, isLastBlock));
        }
        
        return blocks;
    }
    
    /**
     * 计算MD5校验码
     * @param data 数据
     * @return MD5校验码（十六进制字符串）
     */
    public static String calculateMD5(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hashBytes = md.digest(data);
            return bytesToHex(hashBytes);
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("MD5 algorithm not available", e);
        }
    }
    
    /**
     * 验证MD5校验码
     * @param data 数据
     * @param expectedMD5 期望的MD5校验码
     * @return 是否匹配
     */
    public static boolean verifyMD5(byte[] data, String expectedMD5) {
        String actualMD5 = calculateMD5(data);
        return actualMD5.equalsIgnoreCase(expectedMD5);
    }
    
    /**
     * 生成带MD5校验的文件名
     * @param originalFilename 原始文件名
     * @param md5Hash MD5校验码
     * @return 带MD5校验的文件名
     */
    public static String generateFilenameWithMD5(String originalFilename, String md5Hash) {
        int lastDotIndex = originalFilename.lastIndexOf('.');
        if (lastDotIndex == -1) {
            return originalFilename + "_" + md5Hash;
        }
        
        String nameWithoutExt = originalFilename.substring(0, lastDotIndex);
        String extension = originalFilename.substring(lastDotIndex);
        return nameWithoutExt + "_" + md5Hash + extension;
    }
    
    /**
     * 从带MD5校验的文件名中提取原始文件名
     * @param filenameWithMD5 带MD5校验的文件名
     * @return 原始文件名
     */
    public static String extractOriginalFilename(String filenameWithMD5) {
        // 查找最后一个下划线的位置
        int lastUnderscoreIndex = filenameWithMD5.lastIndexOf('_');
        if (lastUnderscoreIndex == -1) {
            return filenameWithMD5;
        }
        
        // 检查下划线后是否跟了32位MD5码
        String afterUnderscore = filenameWithMD5.substring(lastUnderscoreIndex + 1);
        int dotIndex = afterUnderscore.indexOf('.');
        if (dotIndex > 0) {
            String possibleMD5 = afterUnderscore.substring(0, dotIndex);
            if (possibleMD5.length() == 32 && isHexString(possibleMD5)) {
                // 提取原始文件名
                String beforeUnderscore = filenameWithMD5.substring(0, lastUnderscoreIndex);
                String extension = afterUnderscore.substring(dotIndex);
                return beforeUnderscore + extension;
            }
        }
        
        return filenameWithMD5;
    }
    
    /**
     * 验证文件类型是否支持
     * @param filename 文件名
     * @return 是否支持
     */
    public static boolean isSupportedFileType(String filename) {
        if (filename == null || filename.isEmpty()) {
            return false;
        }
        
        String lowerFilename = filename.toLowerCase();
        for (String extension : FileTransferProtocol.SUPPORTED_EXTENSIONS) {
            if (lowerFilename.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * 将字节数组转换为十六进制字符串
     * @param bytes 字节数组
     * @return 十六进制字符串
     */
    private static String bytesToHex(byte[] bytes) {
        StringBuilder result = new StringBuilder();
        for (byte b : bytes) {
            result.append(String.format("%02x", b));
        }
        return result.toString();
    }
    
    /**
     * 检查字符串是否为十六进制
     * @param str 字符串
     * @return 是否为十六进制
     */
    private static boolean isHexString(String str) {
        return str.matches("[0-9a-fA-F]+");
    }
}