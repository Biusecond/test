package com.filetransfer.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 文件传输工具类
 * 提供MD5校验、文件转义等功能
 */
public class FileTransferUtils {
    
    // 文件名解析正则表达式：filename_MD5校验码.扩展名
    private static final Pattern FILENAME_PATTERN = Pattern.compile("^(.+)_([a-fA-F0-9]{32})\\.(.+)$");
    
    /**
     * 计算字符串的MD5校验码
     * @param content 要计算MD5的内容
     * @return MD5校验码（小写）
     */
    public static String calculateMD5(String content) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hashBytes = md.digest(content.getBytes("UTF-8"));
            return bytesToHex(hashBytes).toLowerCase();
        } catch (Exception e) {
            throw new RuntimeException("计算MD5时出错", e);
        }
    }
    
    /**
     * 计算字节数组的MD5校验码
     * @param content 要计算MD5的字节数组
     * @return MD5校验码（小写）
     */
    public static String calculateMD5(byte[] content) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] hashBytes = md.digest(content);
            return bytesToHex(hashBytes).toLowerCase();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException("计算MD5时出错", e);
        }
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
     * 解析文件名，提取原始文件名和MD5校验码
     * @param filename 完整文件名
     * @return 文件名信息
     */
    public static FilenameInfo parseFilename(String filename) {
        Matcher matcher = FILENAME_PATTERN.matcher(filename);
        if (matcher.matches()) {
            String originalName = matcher.group(1);
            String md5Hash = matcher.group(2);
            String extension = matcher.group(3);
            return new FilenameInfo(originalName + "." + extension, md5Hash, true);
        } else {
            return new FilenameInfo(filename, null, false);
        }
    }
    
    /**
     * 生成带MD5校验码的文件名
     * @param originalFilename 原始文件名
     * @param content 文件内容
     * @return 带MD5校验码的文件名
     */
    public static String generateFilenameWithMD5(String originalFilename, String content) {
        String md5Hash = calculateMD5(content);
        int lastDotIndex = originalFilename.lastIndexOf('.');
        if (lastDotIndex > 0) {
            String name = originalFilename.substring(0, lastDotIndex);
            String extension = originalFilename.substring(lastDotIndex);
            return name + "_" + md5Hash + extension;
        } else {
            return originalFilename + "_" + md5Hash;
        }
    }
    
    /**
     * 转义文件内容中需要转义的字符
     * 根据协议要求，需要对文件内容中需要转义的内容进行转义
     * @param content 原始内容
     * @return 转义后的内容
     */
    public static String escapeContent(String content) {
        if (content == null) {
            return null;
        }
        
        StringBuilder escaped = new StringBuilder();
        for (char c : content.toCharArray()) {
            switch (c) {
                case '\0': // NULL字符
                    escaped.append("\\0");
                    break;
                case '\n': // 换行符
                    escaped.append("\\n");
                    break;
                case '\r': // 回车符
                    escaped.append("\\r");
                    break;
                case '\t': // 制表符
                    escaped.append("\\t");
                    break;
                case '\\': // 反斜杠
                    escaped.append("\\\\");
                    break;
                default:
                    escaped.append(c);
                    break;
            }
        }
        return escaped.toString();
    }
    
    /**
     * 反转义文件内容
     * @param escapedContent 转义后的内容
     * @return 原始内容
     */
    public static String unescapeContent(String escapedContent) {
        if (escapedContent == null) {
            return null;
        }
        
        StringBuilder unescaped = new StringBuilder();
        for (int i = 0; i < escapedContent.length(); i++) {
            char c = escapedContent.charAt(i);
            if (c == '\\' && i + 1 < escapedContent.length()) {
                char next = escapedContent.charAt(i + 1);
                switch (next) {
                    case '0':
                        unescaped.append('\0');
                        i++; // 跳过下一个字符
                        break;
                    case 'n':
                        unescaped.append('\n');
                        i++; // 跳过下一个字符
                        break;
                    case 'r':
                        unescaped.append('\r');
                        i++; // 跳过下一个字符
                        break;
                    case 't':
                        unescaped.append('\t');
                        i++; // 跳过下一个字符
                        break;
                    case '\\':
                        unescaped.append('\\');
                        i++; // 跳过下一个字符
                        break;
                    default:
                        unescaped.append(c);
                        break;
                }
            } else {
                unescaped.append(c);
            }
        }
        return unescaped.toString();
    }
    
    /**
     * 验证文件扩展名是否支持
     * @param filename 文件名
     * @return true表示支持，false表示不支持
     */
    public static boolean isSupportedFileType(String filename) {
        if (filename == null) {
            return false;
        }
        
        String lowerFilename = filename.toLowerCase();
        return lowerFilename.endsWith(".lst") ||    // 播放列表文件
               lowerFilename.endsWith(".jpg") ||    // 图片文件
               lowerFilename.endsWith(".jpeg") ||
               lowerFilename.endsWith(".bmp") ||
               lowerFilename.endsWith(".gif") ||
               lowerFilename.endsWith(".wmv");      // 视频文件（WMV2格式）
    }
    
    /**
     * 文件名信息类
     */
    public static class FilenameInfo {
        private final String originalFilename;
        private final String md5Hash;
        private final boolean hasMD5;
        
        public FilenameInfo(String originalFilename, String md5Hash, boolean hasMD5) {
            this.originalFilename = originalFilename;
            this.md5Hash = md5Hash;
            this.hasMD5 = hasMD5;
        }
        
        public String getOriginalFilename() { return originalFilename; }
        public String getMd5Hash() { return md5Hash; }
        public boolean hasMD5() { return hasMD5; }
        
        @Override
        public String toString() {
            return "FilenameInfo{" +
                    "originalFilename='" + originalFilename + '\'' +
                    ", md5Hash='" + md5Hash + '\'' +
                    ", hasMD5=" + hasMD5 +
                    '}';
        }
    }
}