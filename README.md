# Tiny Gateway

本地只读 HTTP 网关 · JDK 8+，示例后端使用 Python 3

只监听 127.0.0.1。`/health` 用于健康检查。网关去掉 `/api` 前缀，转发查询参数，拒绝跳转。上例每分钟允许 30 次转发，超额返回 429。

## 运行示例

在项目根目录打开 PowerShell，依次执行以下命令。

```powershell
javac -encoding UTF-8 Gateway.java GatewayTest.java
python demo.py
```

保持示例后端运行，在第二个终端运行 `java Gateway 9020 9010 30`。第三个终端执行 `curl.exe http://127.0.0.1:9020/api/hello`，应返回 `/hello`。按 Ctrl+C 停止服务。

## 验证

先按上方示例编译 Java 文件。在项目根目录执行以下测试。

```powershell
java GatewayTest
```

## 使用范围

仅适合开发环境和受信任的本地后端。固定单个上游，共享限额。只接受简单路径和 GET 请求，响应体上限 1 MiB，不转发原始请求头，响应统一按二进制处理。
