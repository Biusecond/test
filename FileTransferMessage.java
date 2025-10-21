package com.filetransfer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 文件传输消息封装类
 */
public class FileTransferMessage {
    
    private byte commandCode;
    private byte[] data;
    
    public FileTransferMessage(byte commandCode, byte[] data) {
        this.commandCode = commandCode;
        this.data = data != null ? data : new byte[0];
    }
    
    public byte getCommandCode() {
        return commandCode;
    }
    
    public byte[] getData() {
        return data;
    }
    
    /**
     * 将消息序列化为字节数组
     */
    public byte[] toBytes() {
        ByteBuffer buffer = ByteBuffer.allocate(1 + data.length);
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.put(commandCode);
        buffer.put(data);
        return buffer.array();
    }
    
    /**
     * 从字节数组反序列化消息
     */
    public static FileTransferMessage fromBytes(byte[] bytes) {
        if (bytes.length < 1) {
            throw new IllegalArgumentException("Invalid message format");
        }
        
        byte commandCode = bytes[0];
        byte[] data = new byte[bytes.length - 1];
        System.arraycopy(bytes, 1, data, 0, data.length);
        
        return new FileTransferMessage(commandCode, data);
    }
    
    /**
     * 创建文件名发送消息 (0x11)
     */
    public static FileTransferMessage createFilenameMessage(int blockSize, String filename) {
        byte[] filenameBytes = filename.getBytes();
        ByteBuffer buffer = ByteBuffer.allocate(2 + filenameBytes.length);
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.putShort((short) blockSize);
        buffer.put(filenameBytes);
        
        return new FileTransferMessage(FileTransferProtocol.CMD_SEND_FILENAME, buffer.array());
    }
    
    /**
     * 创建文件名响应消息 (0x12)
     */
    public static FileTransferMessage createFilenameResponse(byte result) {
        return new FileTransferMessage(FileTransferProtocol.CMD_FILENAME_RESPONSE, new byte[]{result});
    }
    
    /**
     * 创建文件内容发送消息 (0x13)
     */
    public static FileTransferMessage createFileContentMessage(int blockNumber, byte[] content) {
        ByteBuffer buffer = ByteBuffer.allocate(2 + content.length);
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.putShort((short) blockNumber);
        buffer.put(content);
        
        return new FileTransferMessage(FileTransferProtocol.CMD_SEND_FILE_CONTENT, buffer.array());
    }
    
    /**
     * 创建文件内容响应消息 (0x14)
     */
    public static FileTransferMessage createFileContentResponse(int blockNumber, byte result) {
        ByteBuffer buffer = ByteBuffer.allocate(3);
        buffer.order(ByteOrder.BIG_ENDIAN);
        buffer.putShort((short) blockNumber);
        buffer.put(result);
        
        return new FileTransferMessage(FileTransferProtocol.CMD_FILE_CONTENT_RESPONSE, buffer.array());
    }
    
    /**
     * 创建文件传输完成消息 (0xF9)
     */
    public static FileTransferMessage createTransferCompleteMessage(byte result) {
        return new FileTransferMessage(FileTransferProtocol.CMD_FILE_TRANSFER_COMPLETE, new byte[]{result});
    }
    
    /**
     * 解析文件名消息
     */
    public FilenameData parseFilenameMessage() {
        if (commandCode != FileTransferProtocol.CMD_SEND_FILENAME || data.length < 2) {
            throw new IllegalArgumentException("Invalid filename message");
        }
        
        ByteBuffer buffer = ByteBuffer.wrap(data);
        buffer.order(ByteOrder.BIG_ENDIAN);
        int blockSize = buffer.getShort() & 0xFFFF;
        byte[] filenameBytes = new byte[data.length - 2];
        buffer.get(filenameBytes);
        String filename = new String(filenameBytes);
        
        return new FilenameData(blockSize, filename);
    }
    
    /**
     * 解析文件内容消息
     */
    public FileContentData parseFileContentMessage() {
        if (commandCode != FileTransferProtocol.CMD_SEND_FILE_CONTENT || data.length < 2) {
            throw new IllegalArgumentException("Invalid file content message");
        }
        
        ByteBuffer buffer = ByteBuffer.wrap(data);
        buffer.order(ByteOrder.BIG_ENDIAN);
        int blockNumber = buffer.getShort() & 0xFFFF;
        byte[] content = new byte[data.length - 2];
        buffer.get(content);
        
        return new FileContentData(blockNumber, content);
    }
    
    /**
     * 解析文件内容响应消息
     */
    public FileContentResponseData parseFileContentResponse() {
        if (commandCode != FileTransferProtocol.CMD_FILE_CONTENT_RESPONSE || data.length != 3) {
            throw new IllegalArgumentException("Invalid file content response message");
        }
        
        ByteBuffer buffer = ByteBuffer.wrap(data);
        buffer.order(ByteOrder.BIG_ENDIAN);
        int blockNumber = buffer.getShort() & 0xFFFF;
        byte result = buffer.get();
        
        return new FileContentResponseData(blockNumber, result);
    }
    
    // 内部数据类
    public static class FilenameData {
        public final int blockSize;
        public final String filename;
        
        public FilenameData(int blockSize, String filename) {
            this.blockSize = blockSize;
            this.filename = filename;
        }
    }
    
    public static class FileContentData {
        public final int blockNumber;
        public final byte[] content;
        
        public FileContentData(int blockNumber, byte[] content) {
            this.blockNumber = blockNumber;
            this.content = content;
        }
    }
    
    public static class FileContentResponseData {
        public final int blockNumber;
        public final byte result;
        
        public FileContentResponseData(int blockNumber, byte result) {
            this.blockNumber = blockNumber;
            this.result = result;
        }
    }
}