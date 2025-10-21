#!/bin/bash

# 文件下发客户端测试脚本

echo "编译项目..."
mvn clean compile

if [ $? -ne 0 ]; then
    echo "编译失败，请检查代码"
    exit 1
fi

echo "启动文件下发客户端测试..."
echo "服务器: localhost:8888"
echo ""

java -cp target/classes com.filetransfer.FileTransferClient localhost 8888