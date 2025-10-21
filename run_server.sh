#!/bin/bash

# 启动文件传输服务端

echo "启动文件传输服务端..."

# 检查Maven是否可用
if command -v mvn &> /dev/null; then
    mvn exec:java -Dexec.mainClass="com.filetransfer.server.FileTransferServer"
else
    java -cp build com.filetransfer.server.FileTransferServer
fi