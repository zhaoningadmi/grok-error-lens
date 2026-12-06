# Grok Error Lens

[English](README.md)

Grok Error Lens 是一个 Java 命令行工具和本地网页，用 Grok 流式输出报错日志或代码的中文解释和修复建议。

![本地 Web 界面，尚未提交分析](docs/media/web.png)

## 快速开始

### Docker 启动网页

需要 Docker Compose。把 `.env.example` 复制为 `.env`，并填写 [Grok API 控制台](https://console.x.ai/) 创建的 API Key。真实分析需要 API 团队有可用额度。密钥留空时也可以打开界面。

```powershell
docker compose up --build
```

打开 [localhost:8080](http://localhost:8080)，粘贴堆栈并提交。可以从侧栏打开已有会话追问。成功完成的消息保存在 Docker 卷里，重启后可以继续查看。

### Java 命令行

需要 JDK 17 和 Maven 3.6.3 或更新版本。项目固定以 Java 17 为目标，可以仅在当前终端使用独立 JDK 17。

```powershell
mvn verify
```

在当前终端设置环境变量 `XAI_API_KEY` 后运行：

```powershell
java -jar cli/target/grok-error-lens.jar --file examples/null-pointer.log
Get-Content -Raw examples/null-pointer.log | java -jar cli/target/grok-error-lens.jar -
```

命令行从进程环境读取变量，输入和输出使用 UTF-8。Docker Compose 会读取 `.env` 并向容器注入对应变量。

如果现有 Maven 设置包含自定义镜像，可用 `mvn -s .mvn/central-settings.xml -gs .mvn/central-settings.xml verify` 走 Maven Central。

## 配置

| 环境变量 | 默认值 | 用途 |
| --- | --- | --- |
| `XAI_API_KEY` | 空 | Grok API Bearer 密钥 |
| `XAI_MODEL` | `grok-4.7` | 请求的模型名 |
| `XAI_TIMEOUT_SECONDS` | `180` | 上游请求及读取流的总超时 |
| `HISTORY_PATH` | `./data/history` | Web 端 H2 数据库路径，Compose 环境下由卷提供 |
| `BIND_ADDRESS` | `127.0.0.1` | Web 服务监听地址。Compose 端口仅发布到宿主机回环地址 |

提交文本和近期对话会发送给 Grok。提交前请去掉密钥和敏感信息。应用在请求中设置 `store: false`，Web 端把完成的对话保存在本地数据库。Web 版面向本机单用户使用。

## 实现思路

- `grok-client` 接入 [Grok Responses API](https://docs.grok.com/developers/rest-api-reference/inference/responses)，解析 [SSE 流](https://docs.grok.com/developers/model-capabilities/text/streaming) 中的文本增量。
- `cli` 随生成向终端写出 UTF-8 文本，发生错误时返回非零状态。
- `server` 用 Spring Boot 服务页面和流式接口，用 H2 保存成功的对话。追问最多携带最近四轮上下文。
- 测试覆盖 SSE、HTTP 鉴权头、限流、流式超时和 Web 追问。测试上游用本地模拟。GitHub Actions 使用 Java 17 构建并上传 CLI JAR。

## 后续计划

- 导出和删除单个会话。
- 增加提交前自愿审阅和脱敏的功能。

使用 [MIT 协议](LICENSE)。

