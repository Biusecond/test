import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 协议消息封装类
 */
public class ProtocolMessage {
    
    private byte commandCode;      // 指令码
    private byte[] dataField;      // 数据域
    
    public ProtocolMessage(byte commandCode, byte[] dataField) {
        this.commandCode = commandCode;
        this.dataField = dataField != null ? dataField : new byte[0];
    }
    
    public byte getCommandCode() {
        return commandCode;
    }
    
    public byte[] getDataField() {
        return dataField;
    }
    
    /**
     * 构建发送文件名消息
     */
    public static ProtocolMessage buildSendFilename(int blockSize, String filename) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            // 块大小 2字节
            baos.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort((short) blockSize).array());
            // 文件名
            baos.write(filename.getBytes("UTF-8"));
            return new ProtocolMessage(ProtocolConstants.CMD_SEND_FILENAME, baos.toByteArray());
        } catch (IOException e) {
            throw new RuntimeException("构建文件名消息失败", e);
        }
    }
    
    /**
     * 构建文件名响应消息
     */
    public static ProtocolMessage buildFilenameResponse(byte result) {
        return new ProtocolMessage(ProtocolConstants.CMD_FILENAME_RESPONSE, new byte[]{result});
    }
    
    /**
     * 构建发送文件块消息
     */
    public static ProtocolMessage buildSendBlock(int blockNumber, byte[] blockData) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            // 块号 2字节
            baos.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort((short) blockNumber).array());
            // 数据内容（需要转义）
            baos.write(escapeData(blockData));
            return new ProtocolMessage(ProtocolConstants.CMD_SEND_BLOCK, baos.toByteArray());
        } catch (IOException e) {
            throw new RuntimeException("构建文件块消息失败", e);
        }
    }
    
    /**
     * 构建文件块响应消息
     */
    public static ProtocolMessage buildBlockResponse(int blockNumber, byte result) {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            // 块号 2字节
            baos.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort((short) blockNumber).array());
            // 执行结果 1字节
            baos.write(result);
            return new ProtocolMessage(ProtocolConstants.CMD_BLOCK_RESPONSE, baos.toByteArray());
        } catch (IOException e) {
            throw new RuntimeException("构建文件块响应消息失败", e);
        }
    }
    
    /**
     * 构建传输完成消息
     */
    public static ProtocolMessage buildTransferComplete(byte result) {
        return new ProtocolMessage(ProtocolConstants.CMD_TRANSFER_COMPLETE, new byte[]{result});
    }
    
    /**
     * 解析文件名响应
     */
    public byte parseFilenameResponse() {
        if (commandCode != ProtocolConstants.CMD_FILENAME_RESPONSE || dataField.length < 1) {
            throw new IllegalStateException("无效的文件名响应消息");
        }
        return dataField[0];
    }
    
    /**
     * 解析文件块响应
     */
    public BlockResponse parseBlockResponse() {
        if (commandCode != ProtocolConstants.CMD_BLOCK_RESPONSE || dataField.length < 3) {
            throw new IllegalStateException("无效的文件块响应消息");
        }
        int blockNumber = ByteBuffer.wrap(dataField, 0, 2).order(ByteOrder.BIG_ENDIAN).getShort() & 0xFFFF;
        byte result = dataField[2];
        return new BlockResponse(blockNumber, result);
    }
    
    /**
     * 解析传输完成消息
     */
    public byte parseTransferComplete() {
        if (commandCode != ProtocolConstants.CMD_TRANSFER_COMPLETE || dataField.length < 1) {
            throw new IllegalStateException("无效的传输完成消息");
        }
        return dataField[0];
    }
    
    /**
     * 序列化为字节数组（带帧头帧尾）
     */
    public byte[] toBytes() {
        try {
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            // 帧头
            baos.write(ProtocolConstants.START_FLAG);
            // 指令码
            baos.write(commandCode);
            // 数据域长度 2字节
            baos.write(ByteBuffer.allocate(2).order(ByteOrder.BIG_ENDIAN).putShort((short) dataField.length).array());
            // 数据域
            baos.write(dataField);
            // 校验和（简单累加校验）
            byte checksum = calculateChecksum(commandCode, dataField);
            baos.write(checksum);
            // 帧尾
            baos.write(ProtocolConstants.END_FLAG);
            return baos.toByteArray();
        } catch (IOException e) {
            throw new RuntimeException("消息序列化失败", e);
        }
    }
    
    /**
     * 数据转义
     */
    private static byte[] escapeData(byte[] data) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        for (byte b : data) {
            if (b == ProtocolConstants.ESCAPE_CHAR || b == ProtocolConstants.START_FLAG) {
                baos.write(ProtocolConstants.ESCAPE_CHAR);
                baos.write(b ^ 0x20);
            } else {
                baos.write(b);
            }
        }
        return baos.toByteArray();
    }
    
    /**
     * 数据反转义
     */
    public static byte[] unescapeData(byte[] data) {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        boolean escaped = false;
        for (byte b : data) {
            if (escaped) {
                baos.write(b ^ 0x20);
                escaped = false;
            } else if (b == ProtocolConstants.ESCAPE_CHAR) {
                escaped = true;
            } else {
                baos.write(b);
            }
        }
        return baos.toByteArray();
    }
    
    /**
     * 计算校验和
     */
    private byte calculateChecksum(byte commandCode, byte[] dataField) {
        int sum = commandCode & 0xFF;
        for (byte b : dataField) {
            sum += b & 0xFF;
        }
        return (byte) (sum & 0xFF);
    }
    
    /**
     * 文件块响应数据类
     */
    public static class BlockResponse {
        private int blockNumber;
        private byte result;
        
        public BlockResponse(int blockNumber, byte result) {
            this.blockNumber = blockNumber;
            this.result = result;
        }
        
        public int getBlockNumber() {
            return blockNumber;
        }
        
        public byte getResult() {
            return result;
        }
    }
}
