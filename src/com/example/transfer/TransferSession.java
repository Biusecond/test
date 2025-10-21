package com.example.transfer;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Optional;

public final class TransferSession {
    public enum State {
        IDLE,
        NAME_ACCEPTED,
        RECEIVING,
        COMPLETED,
        FAILED
    }

    private final String fileName;
    private final Optional<String> expectedMd5Hex; // parsed from file name if present
    private final int blockSize;

    private final ByteArrayOutputStream receivedBytes = new ByteArrayOutputStream();
    private int expectedNextBlockNo = 1;
    private int lastAckedBlockNo = 0;
    private byte[] lastAckedBlockBytes = new byte[0];
    private State state = State.IDLE;

    public TransferSession(int blockSize, String fileName) {
        if (blockSize < 0 || blockSize > Protocol.MAX_DATA_LENGTH) {
            throw new IllegalArgumentException("Invalid block size: " + blockSize);
        }
        this.blockSize = blockSize;
        this.fileName = fileName;
        this.expectedMd5Hex = parseMd5FromFileName(fileName);
        this.state = State.NAME_ACCEPTED;
    }

    public String getFileName() {
        return fileName;
    }

    public Optional<String> getExpectedMd5Hex() {
        return expectedMd5Hex;
    }

    public int getBlockSize() {
        return blockSize;
    }

    public State getState() {
        return state;
    }

    public int getExpectedNextBlockNo() {
        return expectedNextBlockNo;
    }

    public boolean acceptBlock(int blockNo, byte[] data) {
        if (state != State.NAME_ACCEPTED && state != State.RECEIVING) {
            state = State.FAILED;
            return false;
        }

        // Idempotency: allow retransmit of the last acked block if bytes are equal
        if (blockNo == lastAckedBlockNo) {
            if (Arrays.equals(lastAckedBlockBytes, data)) {
                return true; // idempotent OK
            } else {
                state = State.FAILED;
                return false; // same block number but different content
            }
        }

        // Enforce strict sequential ordering
        if (blockNo != expectedNextBlockNo) {
            state = State.FAILED;
            return false; // non-consecutive
        }

        state = State.RECEIVING;

        // Append only when it is the new expected block
        if (data.length > 0) {
            receivedBytes.write(data, 0, data.length);
        }

        lastAckedBlockNo = blockNo;
        lastAckedBlockBytes = Arrays.copyOf(data, data.length);
        expectedNextBlockNo += 1;

        // Completion rule: short block (< blockSize) indicates end. If equal to blockSize, host must send an empty block.
        if (data.length < blockSize) {
            state = State.COMPLETED;
        } else if (data.length == 0 && lastAckedBlockNo > 1) {
            state = State.COMPLETED;
        }
        return true;
    }

    public boolean isCompleted() {
        return state == State.COMPLETED;
    }

    public byte[] getAllBytes() {
        return receivedBytes.toByteArray();
    }

    public boolean verifyMd5IfPresent() {
        if (expectedMd5Hex.isEmpty()) {
            return true; // no MD5 check required
        }
        String actual = md5Hex(getAllBytes());
        return expectedMd5Hex.get().equalsIgnoreCase(actual);
    }

    private static Optional<String> parseMd5FromFileName(String name) {
        // pattern: base_MD5.ext (md5 is 32 hex chars)
        int lastDot = name.lastIndexOf('.')
;        if (lastDot <= 0) {
            return Optional.empty();
        }
        int underscore = name.lastIndexOf('_', lastDot);
        if (underscore <= 0) {
            return Optional.empty();
        }
        String md5Candidate = name.substring(underscore + 1, lastDot);
        if (md5Candidate.length() == 32 && md5Candidate.chars().allMatch(TransferSession::isHexChar)) {
            return Optional.of(md5Candidate.toLowerCase());
        }
        return Optional.empty();
    }

    private static boolean isHexChar(int c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    public static String md5Hex(byte[] data) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(data);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 not available", e);
        }
    }
}
