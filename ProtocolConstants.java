/**
 * 协议常量定义
 */
public class ProtocolConstants {
    
    // 指令码定义
    public static final byte CMD_SEND_FILENAME = 0x11;        // 发送文件名
    public static final byte CMD_FILENAME_RESPONSE = 0x12;    // 文件名响应
    public static final byte CMD_SEND_BLOCK = 0x13;           // 发送文件块
    public static final byte CMD_BLOCK_RESPONSE = 0x14;       // 文件块响应
    public static final byte CMD_TRANSFER_COMPLETE = (byte) 0xF9; // 传输完成
    
    // 执行结果
    public static final byte RESULT_SUCCESS = 0x01;           // 成功
    public static final byte RESULT_FAILURE = 0x00;           // 失败
    public static final byte RESULT_FILE_EXISTS = 0x02;       // 文件已存在
    
    // 转义字符
    public static final byte ESCAPE_CHAR = 0x7D;              // 转义字符
    public static final byte START_FLAG = 0x7E;               // 起始标志
    public static final byte END_FLAG = 0x7E;                 // 结束标志
    
    // 默认配置
    public static final int DEFAULT_BLOCK_SIZE = 8192;        // 默认块大小 8KB
    public static final int MAX_BLOCK_SIZE = 65535;           // 最大块大小
    public static final int MAX_RETRY_COUNT = 3;              // 最大重试次数
    public static final int TIMEOUT_SECONDS = 30;             // 超时时间（秒）
}
