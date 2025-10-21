#!/bin/bash

# 文件下发系统演示脚本

echo "=========================================="
echo "文件下发系统演示"
echo "=========================================="
echo ""

# 检查是否已编译
if [ ! -d "build" ] || [ -z "$(find build -name "*.class" -type f)" ]; then
    echo "项目未编译，正在编译..."
    ./build.sh
    if [ $? -ne 0 ]; then
        echo "编译失败，退出演示"
        exit 1
    fi
    echo ""
fi

echo "系统功能说明："
echo "1. 支持串行文件传输（同一时间只能传输一个文件）"
echo "2. 支持MD5校验确保文件完整性"
echo "3. 支持多种文件类型（.lst, .jpg, .bmp, .gif, .wmv）"
echo "4. 完善的错误处理和重试机制"
echo "5. 幂等性保证"
echo ""

echo "协议指令："
echo "- 0x11: 发送文件名"
echo "- 0x12: 文件名发送响应"
echo "- 0x13: 发送文件内容"
echo "- 0x14: 文件内容发送响应"
echo "- 0xF9: 文件发送完毕"
echo ""

echo "使用方法："
echo "1. 在一个终端中运行: ./run_server.sh"
echo "2. 在另一个终端中运行: ./run_client.sh"
echo ""

echo "演示步骤："
echo "1. 客户端发送文件名（带MD5校验）"
echo "2. 服务端验证并响应"
echo "3. 客户端分块发送文件内容"
echo "4. 服务端接收并验证每个块"
echo "5. 文件传输完成后进行MD5校验"
echo "6. 发送传输完成响应"
echo ""

echo "按回车键开始演示..."
read

echo "启动服务端（后台运行）..."
java -cp build com.filetransfer.server.FileTransferServer &
SERVER_PID=$!

# 等待服务端启动
sleep 2

echo "启动客户端进行测试..."
java -cp build com.filetransfer.client.FileTransferClient

echo ""
echo "演示完成！"
echo "按回车键停止服务端..."
read

# 停止服务端
kill $SERVER_PID 2>/dev/null
echo "服务端已停止"