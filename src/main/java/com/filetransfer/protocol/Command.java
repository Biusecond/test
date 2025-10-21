package com.filetransfer.protocol;

/**
 * 文件传输协议指令码定义
 */
public class Command {
    // 文件名发送指令
    public static final byte SEND_FILENAME = 0x11;
    // 文件名发送回复
    public static final byte FILENAME_RESPONSE = 0x12;
    // 文件内容发送指令
    public static final byte SEND_FILE_CONTENT = 0x13;
    // 文件内容发送回复
    public static final byte FILE_CONTENT_RESPONSE = 0x14;
    // 文件发送完毕回复
    public static final byte FILE_TRANSFER_COMPLETE = (byte) 0xF9;
    
    // 执行结果状态码
    public static final byte SUCCESS = 0x01;
    public static final byte FAILURE = 0x00;
    public static final byte FILE_EXISTS = 0x02;
}