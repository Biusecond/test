import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.concurrent.*;

/**
 * 文件传输TCP服务端
 * 处理客户端连接和协议交互
 */
public class FileTransferServer {
    
    private final int port;
    private final FileTransferManager transferManager;
    private final ExecutorService executorService;
    private ServerSocket serverSocket;
    private volatile boolean running = false;
    
    public FileTransferServer(int port) {
        this(port, new FileTransferManager());
    }
    
    public FileTransferServer(int port, FileTransferManager transferManager) {
        this.port = port;
        this.transferManager = transferManager;
        this.executorService = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r);
            t.setName("FileTransfer-Worker");
            t.setDaemon(false);
            return t;
        });
    }
    
    /**
     * 启动服务器
     */
    public void start() throws IOException {
        if (running) {
            throw new IllegalStateException("服务器已在运行");
        }
        
        serverSocket = new ServerSocket(port);
        running = true;
        
        System.out.println("文件传输服务器启动，监听端口: " + port);
        
        // 接受客户端连接
        executorService.submit(() -> {
            while (running) {
                try {
                    Socket clientSocket = serverSocket.accept();
                    System.out.println("接受客户端连接: " + clientSocket.getRemoteSocketAddress());
                    
                    // 处理客户端连接
                    executorService.submit(new ClientHandler(clientSocket));
                } catch (IOException e) {
                    if (running) {
                        System.err.println("接受连接失败: " + e.getMessage());
                    }
                }
            }
        });
    }
    
    /**
     * 停止服务器
     */
    public void stop() {
        running = false;
        
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException e) {
            System.err.println("关闭服务器套接字失败: " + e.getMessage());
        }
        
        executorService.shutdown();
        try {
            if (!executorService.awaitTermination(5, TimeUnit.SECONDS)) {
                executorService.shutdownNow();
            }
        } catch (InterruptedException e) {
            executorService.shutdownNow();
        }
        
        transferManager.shutdown();
        System.out.println("文件传输服务器已停止");
    }
    
    /**
     * 客户端处理器
     */
    private class ClientHandler implements Runnable {
        
        private final Socket socket;
        private InputStream inputStream;
        private OutputStream outputStream;
        private final BlockingQueue<ProtocolMessage> responseQueue;
        
        public ClientHandler(Socket socket) {
            this.socket = socket;
            this.responseQueue = new LinkedBlockingQueue<>();
        }
        
        @Override
        public void run() {
            try {
                inputStream = socket.getInputStream();
                outputStream = socket.getOutputStream();
                
                // 启动消息接收线程
                Thread receiveThread = new Thread(this::receiveMessages);
                receiveThread.setName("FileTransfer-Receiver");
                receiveThread.start();
                
                // 处理文件传输（示例：这里应该根据实际业务触发）
                // 实际使用时，可以通过其他方式触发文件传输
                
                receiveThread.join();
                
            } catch (Exception e) {
                System.err.println("客户端处理异常: " + e.getMessage());
                e.printStackTrace();
            } finally {
                closeConnection();
            }
        }
        
        /**
         * 接收消息线程
         */
        private void receiveMessages() {
            try {
                while (running && !socket.isClosed()) {
                    ProtocolMessage message = receiveMessage();
                    if (message != null) {
                        handleMessage(message);
                    }
                }
            } catch (IOException e) {
                if (running) {
                    System.err.println("接收消息失败: " + e.getMessage());
                }
            }
        }
        
        /**
         * 接收协议消息
         */
        private ProtocolMessage receiveMessage() throws IOException {
            // 读取帧头
            int startFlag = inputStream.read();
            if (startFlag != ProtocolConstants.START_FLAG) {
                System.err.println("无效的帧头: " + String.format("0x%02X", startFlag));
                return null;
            }
            
            // 读取指令码
            int commandCode = inputStream.read();
            if (commandCode == -1) {
                throw new IOException("连接已关闭");
            }
            
            // 读取数据域长度
            byte[] lengthBytes = new byte[2];
            int read = inputStream.read(lengthBytes);
            if (read != 2) {
                throw new IOException("读取数据域长度失败");
            }
            int dataLength = ByteBuffer.wrap(lengthBytes).getShort() & 0xFFFF;
            
            // 读取数据域
            byte[] dataField = new byte[dataLength];
            if (dataLength > 0) {
                int offset = 0;
                while (offset < dataLength) {
                    int count = inputStream.read(dataField, offset, dataLength - offset);
                    if (count == -1) {
                        throw new IOException("读取数据域失败");
                    }
                    offset += count;
                }
            }
            
            // 读取校验和
            int checksum = inputStream.read();
            if (checksum == -1) {
                throw new IOException("读取校验和失败");
            }
            
            // 读取帧尾
            int endFlag = inputStream.read();
            if (endFlag != ProtocolConstants.END_FLAG) {
                System.err.println("无效的帧尾: " + String.format("0x%02X", endFlag));
                return null;
            }
            
            return new ProtocolMessage((byte) commandCode, dataField);
        }
        
        /**
         * 发送协议消息
         */
        private void sendMessage(ProtocolMessage message) throws IOException {
            byte[] messageBytes = message.toBytes();
            outputStream.write(messageBytes);
            outputStream.flush();
        }
        
        /**
         * 处理接收到的消息
         */
        private void handleMessage(ProtocolMessage message) {
            System.out.println("收到消息: 指令码=0x" + 
                    String.format("%02X", message.getCommandCode()));
            
            // 将响应消息放入队列
            responseQueue.offer(message);
        }
        
        /**
         * 创建消息发送器（用于文件传输）
         */
        public FileTransferManager.MessageSender createMessageSender() {
            return new FileTransferManager.MessageSender() {
                @Override
                public ProtocolMessage sendAndWaitResponse(ProtocolMessage request,
                                                          byte expectedResponseCmd,
                                                          long timeoutMs) throws Exception {
                    // 发送请求
                    sendMessage(request);
                    
                    // 等待响应
                    return waitResponse(expectedResponseCmd, timeoutMs);
                }
                
                @Override
                public ProtocolMessage waitResponse(byte expectedCmd, long timeoutMs) throws Exception {
                    ProtocolMessage response = responseQueue.poll(timeoutMs, TimeUnit.MILLISECONDS);
                    if (response == null) {
                        throw new TimeoutException("等待响应超时");
                    }
                    
                    if (response.getCommandCode() != expectedCmd) {
                        throw new IllegalStateException(
                                String.format("收到意外的指令码: 期望=0x%02X, 实际=0x%02X",
                                        expectedCmd, response.getCommandCode()));
                    }
                    
                    return response;
                }
            };
        }
        
        /**
         * 关闭连接
         */
        private void closeConnection() {
            try {
                if (socket != null && !socket.isClosed()) {
                    socket.close();
                }
            } catch (IOException e) {
                System.err.println("关闭连接失败: " + e.getMessage());
            }
        }
    }
    
    /**
     * 触发文件传输（供外部调用）
     */
    public FileTransferManager.TransferResult triggerTransfer(
            FileData fileData, int blockSize, Socket clientSocket) throws Exception {
        
        ClientHandler handler = new ClientHandler(clientSocket);
        FileTransferManager.MessageSender sender = handler.createMessageSender();
        
        return transferManager.transferFile(fileData, blockSize, sender);
    }
    
    public FileTransferManager getTransferManager() {
        return transferManager;
    }
}
