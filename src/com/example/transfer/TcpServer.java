package com.example.transfer;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public final class TcpServer implements AutoCloseable {
    private final int port;
    private final ExecutorService pool;
    private final InMemoryObjectStore store;
    private final AtomicBoolean globalInFlight = new AtomicBoolean(false);
    private final ObjectReceiver objectReceiver;

    private volatile boolean running = false;
    private ServerSocket serverSocket;

    public TcpServer(int port, int workerThreads, InMemoryObjectStore store) {
        this(port, workerThreads, store, null);
    }

    public TcpServer(int port, int workerThreads, InMemoryObjectStore store, ObjectReceiver objectReceiver) {
        this.port = port;
        this.pool = Executors.newFixedThreadPool(Math.max(1, workerThreads));
        this.store = store;
        this.objectReceiver = objectReceiver;
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(port);
        running = true;
        Thread acceptThread = new Thread(this::acceptLoop, "tcp-acceptor");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket s = serverSocket.accept();
                s.setTcpNoDelay(true);
                s.setSoTimeout(30_000);
                pool.submit(() -> {
                    try (Socket sock = s) {
                        FrameIO io = new FrameIO(sock.getInputStream(), sock.getOutputStream());
                        new TransferHandler(io, store, globalInFlight, objectReceiver).run();
                    } catch (IOException e) {
                        // ignore per-connection error
                    }
                });
            } catch (IOException e) {
                if (running) {
                    // log and continue
                }
            }
        }
    }

    @Override
    public void close() throws IOException {
        running = false;
        if (serverSocket != null) {
            try { serverSocket.close(); } catch (IOException ignored) {}
        }
        pool.shutdown();
        try { pool.awaitTermination(5, TimeUnit.SECONDS); } catch (InterruptedException ignored) {}
    }
}
