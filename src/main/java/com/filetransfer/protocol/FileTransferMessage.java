package com.filetransfer.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/**
 * 文件传输消息类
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
     * 解析接收到的字节数据为消息对象
     */
    public static FileTransferMessage parse(byte[] rawData) {
        if (rawData.length < 1) {
            throw new IllegalArgumentException("Invalid message data");
        }
        
        byte commandCode = rawData[0];
        byte[] data = new byte[rawData.length - 1];
        System.arraycopy(rawData, 1, data, 0, data.length);
        
        return new FileTransferMessage(commandCode, data);
    }
    
    /**
     * 将消息对象序列化为字节数组
     */
    public byte[] toBytes() {
        byte[] result = new byte[1 + data.length];
        result[0] = commandCode;
        System.arraycopy(data, 0, result, 1, data.length);
        return result;
    }
    
    /**
     * 创建文件名发送消息 (0x11)
     */
    public static FileTransferMessage createFilenameMessage(int blockSize, String filename) {
        byte[] filenameBytes = filename.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocate(2 + filenameBytes.length);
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
        buffer.putShort((short) blockNumber);
        buffer.put(content);
        return new FileTransferMessage(FileTransferProtocol.CMD_SEND_FILE_CONTENT, buffer.array());
    }
    
    /**
     * 创建文件内容响应消息 (0x14)
     */
    public static FileTransferMessage createFileContentResponse(int blockNumber, byte result) {
        ByteBuffer buffer = ByteBuffer.allocate(3);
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
     * 解析文件名消息数据
     */
    public FilenameData parseFilenameData() {
        if (commandCode != FileTransferProtocol.CMD_SEND_FILENAME || data.length < 2) {
            throw new IllegalArgumentException("Invalid filename message");
        }
        
        ByteBuffer buffer = ByteBuffer.wrap(data);
        int blockSize = buffer.getShort() & 0xFFFF;
        byte[] filenameBytes = new byte[data.length - 2];
        buffer.get(filenameBytes);
        String filename = new String(filenameBytes, StandardCharsets.UTF_8);
        
        return new FilenameData(blockSize, filename);
    }
    
    /**
     * 解析文件内容消息数据
     */
    public FileContentData parseFileContentData() {
        if (commandCode != FileTransferProtocol.CMD_SEND_FILE_CONTENT || data.length < 2) {
            throw new IllegalArgumentException("Invalid file content message");
        }
        
        ByteBuffer buffer = ByteBuffer.wrap(data);
        int blockNumber = buffer.getShort() & 0xFFFF;
        byte[] content = new byte[data.length - 2];
        buffer.get(content);
        
        return new FileContentData(blockNumber, content);
    }
    
    /**
     * 解析响应消息数据
     */
    public ResponseData parseResponseData() {
        if (data.length < 1) {
            throw new IllegalArgumentException("Invalid response message");
        }
        
        if (commandCode == FileTransferProtocol.CMD_FILENAME_RESPONSE || 
            commandCode == FileTransferProtocol.CMD_FILE_TRANSFER_COMPLETE) {
            return new ResponseData(data[0]);
        } else if (commandCode == FileTransferProtocol.CMD_FILE_CONTENT_RESPONSE) {
            if (data.length < 3) {
                throw new IllegalArgumentException("Invalid file content response message");
            }
            ByteBuffer buffer = ByteBuffer.wrap(data);
            int blockNumber = buffer.getShort() & 0xFFFF;
            byte result = buffer.get();
            return new ResponseData(blockNumber, result);
        }
        
        throw new IllegalArgumentException("Unknown response command code: " + commandCode);
    }
    
    /**
     * 文件名数据
     */
    public static class FilenameData {
        private final int blockSize;
        private final String filename;
        
        public FilenameData(int blockSize, String filename) {
            this.blockSize = blockSize;
            this.filename = filename;
        }
        
        public int getBlockSize() { return blockSize; }
        public String getFilename() { return filename; }
    }
    
    /**
     * 文件内容数据
     */
    public static class FileContentData {
        private final int blockNumber;
        private final byte[] content;
        
        public FileContentData(int blockNumber, byte[] content) {
            this.blockNumber = blockNumber;
            this.content = content;
        }
        
        public int getBlockNumber() { return blockNumber; }
        public byte[] getContent() { return content; }
    }
    
    /**
     * 响应数据
     */
    public static class ResponseData {
        private final int blockNumber;
        private final byte result;
        private final boolean hasBlockNumber;
        
        public ResponseData(byte result) {
            this.blockNumber = -1;
            this.result = result;
            this.hasBlockNumber = false;
        }
        
        public ResponseData(int blockNumber, byte result) {
            this.blockNumber = blockNumber;
            this.result = result;
            this.hasBlockNumber = true;
        }
        
        public int getBlockNumber() { return blockNumber; }
        public byte getResult() { return result; }
        public boolean hasBlockNumber() { return hasBlockNumber; }
    }
}