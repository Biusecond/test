package com.example.transfer;

public final class Protocol {
    private Protocol() {}

    // Command codes
    public static final int CMD_FILENAME = 0x11;      // PC -> Device: blockSize(2B) + filename(nB)
    public static final int CMD_FILENAME_RESP = 0x12; // Device -> PC: result(1B) 1=success,0=fail,2=exists
    public static final int CMD_FILEDATA = 0x13;      // PC -> Device: blockNo(2B) + data
    public static final int CMD_FILEDATA_RESP = 0x14; // Device -> PC: blockNo(2B) + result(1B) 1=success,0=fail
    public static final int CMD_FINAL_RESP = 0xF9;    // Device -> PC: result(1B) 1=success,0=fail

    // Frame format (TCP level framing for this implementation):
    // [1B cmd][2B dataLength big-endian][dataLength bytes of data]

    public static final int MAX_DATA_LENGTH = 0xFFFF; // 65535

    public static final byte RESULT_SUCCESS = 1;
    public static final byte RESULT_FAIL = 0;
    public static final byte RESULT_EXISTS = 2;
}
