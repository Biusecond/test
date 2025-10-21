package com.filetransfer.protocol;

import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * 协议消息封装类
 */
public class ProtocolMessage {
    private byte command;
    private byte[] data;
    
    public ProtocolMessage(byte command, byte[] data) {
        this.command = command;
        this.data = data != null ? data : new byte[0];
    }
    
    public byte getCommand() {
        return command;
    }
    
    public byte[] getData() {
        return data;
    }
    
    /**
     * 将消息序列化为字节数组
     */
    public byte[] toBytes() {
        ByteBuffer buffer = ByteBuffer.allocate(1 + data.length);
        buffer.put(command);
        buffer.put(data);
        return buffer.array();
    }
    
    /**
     * 从字节数组反序列化消息
     */
    public static ProtocolMessage fromBytes(byte[] bytes) {
        if (bytes == null || bytes.length < 1) {
            throw new IllegalArgumentException("Invalid message bytes");
        }
        
        byte command = bytes[0];
        byte[] data = new byte[bytes.length - 1];
        System.arraycopy(bytes, 1, data, 0, data.length);
        
        return new ProtocolMessage(command, data);
    }
    
    @Override
    public String toString() {
        return String.format("ProtocolMessage{command=0x%02X, dataLength=%d}", 
                           command & 0xFF, data.length);
    }
}