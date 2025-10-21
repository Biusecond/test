#!/bin/bash

# 文件下发服务端启动脚本

echo "编译项目..."
mvn clean compile

if [ $? -ne 0 ]; then
    echo "编译失败，请检查代码"
    exit 1
fi

echo "启动文件下发服务端..."
echo "端口: 8888"
echo "按 Ctrl+C 停止服务"
echo ""

java -cp target/classes com.filetransfer.FileTransferServer 8888