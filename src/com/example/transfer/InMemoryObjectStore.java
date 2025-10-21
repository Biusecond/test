package com.example.transfer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class InMemoryObjectStore {
    public static final class StoredObject {
        public final String fileName;
        public final byte[] data;
        public final long storedAtMillis;

        public StoredObject(String fileName, byte[] data) {
            this.fileName = fileName;
            this.data = data;
            this.storedAtMillis = System.currentTimeMillis();
        }
    }

    private final Map<String, StoredObject> fileNameToObject = new ConcurrentHashMap<>();

    public boolean exists(String fileName) {
        return fileNameToObject.containsKey(fileName);
    }

    public void put(String fileName, byte[] data) {
        fileNameToObject.put(fileName, new StoredObject(fileName, data));
    }

    public StoredObject get(String fileName) {
        return fileNameToObject.get(fileName);
    }

    public Map<String, StoredObject> snapshot() {
        return Map.copyOf(fileNameToObject);
    }
}
