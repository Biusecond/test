package com.example.transfer;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

public final class FrameIO {
    private final DataInputStream in;
    private final DataOutputStream out;

    public FrameIO(InputStream in, OutputStream out) {
        this.in = new DataInputStream(in);
        this.out = new DataOutputStream(out);
    }

    public static final class Frame {
        public final int cmd;
        public final byte[] payload;

        public Frame(int cmd, byte[] payload) {
            this.cmd = cmd;
            this.payload = payload;
        }
    }

    public Frame readFrame() throws IOException {
        int cmd;
        try {
            cmd = in.readUnsignedByte();
        } catch (EOFException eof) {
            return null; // stream closed
        }
        int len = in.readUnsignedShort();
        if (len < 0 || len > Protocol.MAX_DATA_LENGTH) {
            throw new IOException("Invalid frame length: " + len);
        }
        byte[] payload = new byte[len];
        in.readFully(payload);
        return new Frame(cmd, payload);
    }

    public void writeFrame(int cmd, byte[] payload) throws IOException {
        if (payload == null) payload = new byte[0];
        if (payload.length > Protocol.MAX_DATA_LENGTH) {
            throw new IOException("Payload too large: " + payload.length);
        }
        out.writeByte(cmd & 0xFF);
        out.writeShort(payload.length & 0xFFFF);
        out.write(payload);
        out.flush();
    }
}
