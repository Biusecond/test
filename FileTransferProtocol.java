package com.filetransfer;

/**
 * 文件下发协议常量定义
 */
public class FileTransferProtocol {
    
    // 指令码定义
    public static final byte CMD_SEND_FILENAME = 0x11;      // 发送文件名
    public static final byte CMD_FILENAME_RESPONSE = 0x12;  // 文件名响应
    public static final byte CMD_SEND_FILE_CONTENT = 0x13;  // 发送文件内容
    public static final byte CMD_FILE_CONTENT_RESPONSE = 0x14; // 文件内容响应
    public static final byte CMD_FILE_TRANSFER_COMPLETE = 0xF9; // 文件发送完毕
    
    // 执行结果定义
    public static final byte RESULT_SUCCESS = 1;    // 成功
    public static final byte RESULT_FAILURE = 0;    // 失败
    public static final byte RESULT_FILE_EXISTS = 2; // 文件已存在
    
    // 协议常量
    public static final int MAX_BLOCK_SIZE = 65535;  // 最大块大小
    public static final int DEFAULT_BLOCK_SIZE = 1024; // 默认块大小
    public static final int BLOCK_NUMBER_SIZE = 2;    // 块号大小（字节）
    public static final int RESULT_SIZE = 1;         // 执行结果大小（字节）
    public static final int BLOCK_SIZE_FIELD_SIZE = 2; // 块大小字段大小（字节）
    
    // 支持的文件类型
    public static final String[] SUPPORTED_EXTENSIONS = {
        ".lst", ".jpg", ".bmp", ".gif", ".wmv"
    };
}