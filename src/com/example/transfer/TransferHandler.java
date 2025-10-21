package com.example.transfer;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TransferHandler implements Runnable {
    private final FrameIO io;
    private final InMemoryObjectStore store;
    private final AtomicBoolean globalInFlight; // ensures only one concurrent transfer globally
    private final ObjectReceiver objectReceiver; // optional callback for decoded Java object

    private TransferSession session;

    public TransferHandler(FrameIO io, InMemoryObjectStore store, AtomicBoolean globalInFlight, ObjectReceiver objectReceiver) {
        this.io = io;
        this.store = store;
        this.globalInFlight = globalInFlight;
        this.objectReceiver = objectReceiver;
    }

    @Override
    public void run() {
        try {
            while (true) {
                FrameIO.Frame f = io.readFrame();
                if (f == null) {
                    break;
                }
                switch (f.cmd) {
                    case Protocol.CMD_FILENAME:
                        handleFileName(f.payload);
                        break;
                    case Protocol.CMD_FILEDATA:
                        handleFileData(f.payload);
                        break;
                    default:
                        // ignore unknown
                        break;
                }
            }
        } catch (IOException e) {
            // connection closed or error
        } finally {
            if (session != null && session.isCompleted()) {
                // already responded with 0xF9 inside handle completion
            } else if (session != null) {
                sendFinal(false);
            }
            // release global lock if held
            if (globalInFlight.get()) {
                globalInFlight.set(false);
            }
        }
    }

    private void handleFileName(byte[] payload) throws IOException {
        if (payload.length < 2) {
            respondFileName(Protocol.RESULT_FAIL);
            return;
        }
        ByteBuffer buf = ByteBuffer.wrap(payload).asReadOnlyBuffer();
        int blockSize = Short.toUnsignedInt(buf.getShort());
        byte[] nameBytes = new byte[buf.remaining()];
        buf.get(nameBytes);
        String name = new String(nameBytes, StandardCharsets.UTF_8).trim();

        if (name.isEmpty()) {
            respondFileName(Protocol.RESULT_FAIL);
            return;
        }

        // acquire global single-flight
        if (!globalInFlight.compareAndSet(false, true)) {
            respondFileName(Protocol.RESULT_FAIL);
            return;
        }

        if (store.exists(name)) {
            respondFileName(Protocol.RESULT_EXISTS);
            // keep lock to allow subsequent data if client decides to overwrite? Spec says exists case; we will not accept data.
            globalInFlight.set(false);
            return;
        }

        try {
            session = new TransferSession(blockSize, name);
            respondFileName(Protocol.RESULT_SUCCESS);
        } catch (IllegalArgumentException ex) {
            respondFileName(Protocol.RESULT_FAIL);
            globalInFlight.set(false);
        }
    }

    private void handleFileData(byte[] payload) throws IOException {
        if (session == null) {
            // not started
            respondFileData(0, Protocol.RESULT_FAIL);
            return;
        }
        if (payload.length < 2) {
            respondFileData(0, Protocol.RESULT_FAIL);
            return;
        }
        ByteBuffer buf = ByteBuffer.wrap(payload).asReadOnlyBuffer();
        int blockNo = Short.toUnsignedInt(buf.getShort());
        byte[] data = new byte[buf.remaining()];
        buf.get(data);

        boolean ok = session.acceptBlock(blockNo, data);
        respondFileData(blockNo, ok ? Protocol.RESULT_SUCCESS : Protocol.RESULT_FAIL);

        if (ok && session.isCompleted()) {
            boolean md5ok = session.verifyMd5IfPresent();
            if (md5ok) {
                store.put(session.getFileName(), session.getAllBytes());
                if (objectReceiver != null) {
                    objectReceiver.onReceived(session.getFileName(), session.getAllBytes());
                }
                sendFinal(true);
            } else {
                sendFinal(false);
            }
            globalInFlight.set(false);
        }
    }

    private void respondFileName(byte result) throws IOException {
        io.writeFrame(Protocol.CMD_FILENAME_RESP, new byte[] { result });
    }

    private void respondFileData(int blockNo, byte result) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(3);
        b.putShort((short) (blockNo & 0xFFFF));
        b.put(result);
        io.writeFrame(Protocol.CMD_FILEDATA_RESP, b.array());
    }

    private void sendFinal(boolean success) {
        try {
            io.writeFrame(Protocol.CMD_FINAL_RESP, new byte[] { success ? Protocol.RESULT_SUCCESS : Protocol.RESULT_FAIL });
        } catch (IOException ignored) {
        }
    }
}
