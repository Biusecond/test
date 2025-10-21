#!/bin/bash

# 文件下发系统构建脚本

echo "开始构建文件下发系统..."

# 检查Maven是否可用
if command -v mvn &> /dev/null; then
    echo "使用Maven构建..."
    mvn clean compile
    if [ $? -eq 0 ]; then
        echo "Maven编译成功！"
        echo ""
        echo "使用方法："
        echo "1. 启动服务端："
        echo "   mvn exec:java -Dexec.mainClass=\"com.filetransfer.server.FileTransferServer\""
        echo ""
        echo "2. 运行测试客户端："
        echo "   mvn exec:java -Dexec.mainClass=\"com.filetransfer.client.FileTransferClient\""
        echo ""
        echo "3. 或者直接运行："
        echo "   ./run_server.sh  # 启动服务端"
        echo "   ./run_client.sh  # 运行客户端"
    else
        echo "Maven编译失败！"
        exit 1
    fi
else
    echo "Maven不可用，使用javac编译..."
    
    # 创建输出目录
    mkdir -p build
    
    # 编译Java文件
    echo "编译Java源文件..."
    javac -d build -cp src/main/java src/main/java/com/filetransfer/**/*.java
    
    if [ $? -eq 0 ]; then
        echo "编译成功！"
        echo ""
        echo "使用方法："
        echo "1. 启动服务端："
        echo "   java -cp build com.filetransfer.server.FileTransferServer"
        echo ""
        echo "2. 运行测试客户端："
        echo "   java -cp build com.filetransfer.client.FileTransferClient"
        echo ""
        echo "3. 或者直接运行："
        echo "   ./run_server.sh  # 启动服务端"
        echo "   ./run_client.sh  # 运行客户端"
    else
        echo "编译失败！"
        exit 1
    fi
fi