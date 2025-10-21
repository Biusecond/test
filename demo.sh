#!/bin/bash

# 文件传输服务器演示脚本

echo "=== 文件传输服务器演示 ==="
echo

# 检查Java环境
if ! command -v java &> /dev/null; then
    echo "错误: 未找到Java环境，请安装Java 11或更高版本"
    exit 1
fi

# 检查Maven环境
if ! command -v mvn &> /dev/null; then
    echo "错误: 未找到Maven环境，请安装Maven"
    exit 1
fi

echo "1. 编译项目..."
mvn clean compile -q

if [ $? -ne 0 ]; then
    echo "编译失败"
    exit 1
fi

echo "✓ 编译完成"
echo

echo "2. 运行测试..."
mvn test -q

if [ $? -ne 0 ]; then
    echo "测试失败"
    exit 1
fi

echo "✓ 测试通过"
echo

echo "3. 打包项目..."
mvn package -q -DskipTests

if [ $? -ne 0 ]; then
    echo "打包失败"
    exit 1
fi

echo "✓ 打包完成"
echo

echo "4. 启动服务器（后台运行）..."
java -jar target/file-transfer-server-1.0.0.jar 8080 &
SERVER_PID=$!

echo "✓ 服务器已启动 (PID: $SERVER_PID)"
echo

# 等待服务器启动
sleep 3

echo "5. 运行客户端演示..."
java -cp target/file-transfer-server-1.0.0.jar com.filetransfer.client.FileTransferClient

echo
echo "6. 停止服务器..."
kill $SERVER_PID 2>/dev/null

echo "✓ 演示完成"
echo
echo "=== 使用说明 ==="
echo "启动服务器: java -jar target/file-transfer-server-1.0.0.jar [端口]"
echo "运行客户端: java -cp target/file-transfer-server-1.0.0.jar com.filetransfer.client.FileTransferClient"
echo "查看日志: tail -f logs/file-transfer-server.log"