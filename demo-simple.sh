#!/bin/bash

# 简单的文件传输服务器演示脚本

echo "=== 文件传输服务器演示 ==="
echo

# 启动服务器（后台运行）
echo "1. 启动文件传输服务器..."
java -jar target/file-transfer-server-1.0.0.jar 8080 &
SERVER_PID=$!

echo "✓ 服务器已启动 (PID: $SERVER_PID, 端口: 8080)"
echo

# 等待服务器启动
sleep 2

echo "2. 运行客户端演示..."
java -cp target/file-transfer-server-1.0.0.jar com.filetransfer.client.FileTransferClient

echo
echo "3. 停止服务器..."
kill $SERVER_PID 2>/dev/null
wait $SERVER_PID 2>/dev/null

echo "✓ 演示完成"
echo
echo "=== 项目特性 ==="
echo "✓ 串行文件传输（同一时间只能传输一个文件）"
echo "✓ 幂等性控制（重复请求返回相同结果）"
echo "✓ MD5校验（可选的文件完整性验证）"
echo "✓ 多客户端支持（但文件传输串行执行）"
echo "✓ 完整的会话管理"
echo "✓ 协议兼容（完全按照规范实现）"