package com.example.transfer;

public interface ObjectReceiver {
    void onReceived(String fileName, byte[] data);
}
