package com.example.transfer;

public class Main {
    public static void main(String[] args) throws Exception {
        int port = 9000;
        if (args.length > 0) {
            port = Integer.parseInt(args[0]);
        }
        InMemoryObjectStore store = new InMemoryObjectStore();
        ObjectReceiver receiver = (name, data) -> {
            System.out.println("Received object: " + name + ", bytes=" + data.length);
        };
        TcpServer server = new TcpServer(port, 4, store, receiver);
        server.start();
        System.out.println("TCP server started on port " + port);
        // Keep main alive
        Thread.currentThread().join();
    }
}
