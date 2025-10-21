#!/bin/bash

# 运行文件传输测试客户端

echo "运行文件传输测试客户端..."

# 检查Maven是否可用
if command -v mvn &> /dev/null; then
    mvn exec:java -Dexec.mainClass="com.filetransfer.client.FileTransferClient"
else
    java -cp build com.filetransfer.client.FileTransferClient
fi