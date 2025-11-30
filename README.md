# OpenManus Java Edition

[![Java](https://img.shields.io/badge/Java-21+-orange.svg)](https://www.oracle.com/java/)
[![Maven](https://img.shields.io/badge/Maven-3.6+-blue.svg)](https://maven.apache.org/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

OpenManus 的 Java 实现版本，一个功能强大的 AI Agent 框架，支持工具调用、浏览器自动化等功能。

## ✨ 特性

- 🤖 **智能 Agent 系统**：基于 Think-Act-Observe 模式的 Agent 核心循环
- 🛠️ **工具调用系统**：支持函数调用格式，易于扩展
- 🌐 **浏览器自动化**：基于 Playwright 实现，支持网页浏览、内容提取等
- 💾 **记忆管理**：支持内存和 Redis 两种存储方式
- 🔌 **LLM 集成**：支持 OpenAI 兼容格式（DashScope、OpenAI 等）
- ⚡ **虚拟线程支持**：基于 JDK 21 虚拟线程，提供高性能并发执行
- 🔄 **两种执行方案**：递归方案和虚拟线程方案，灵活选择

## 🚀 快速开始

### 前置要求

1. **JDK 21+**（支持虚拟线程）
2. **Maven 3.6+**
3. **Redis**（可选，用于持久化记忆）
4. **LLM API Key**（支持 OpenAI 兼容格式，如 DashScope、OpenAI）

### 安装步骤

1. **克隆仓库**
   ```bash
   git clone https://github.com/your-username/bao-openmanus.git
   cd bao-openmanus
   ```

2. **配置 API Key**

   方式 1：使用环境变量（推荐）
   ```bash
   export OPENMANUS_LLM_API_KEY="your-api-key-here"
   export OPENMANUS_LLM_MODEL="qwen-max"
   export OPENMANUS_LLM_BASE_URL="https://dashscope.aliyuncs.com/compatible-mode/v1"
   ```

   方式 2：编辑配置文件
   ```bash
   cp src/main/resources/application.yml src/main/resources/application-local.yml
   # 编辑 application-local.yml，填入你的 API Key
   ```

3. **运行应用**
   ```bash
   mvn spring-boot:run
   ```

### 配置说明

编辑 `src/main/resources/application.yml` 或通过环境变量配置：

```yaml
openmanus:
  llm:
    provider: openai
    api-key: ${OPENMANUS_LLM_API_KEY:your-api-key-here}  # 通过环境变量或配置文件设置
    model: ${OPENMANUS_LLM_MODEL:qwen-max}
    base-url: ${OPENMANUS_LLM_BASE_URL:https://dashscope.aliyuncs.com/compatible-mode/v1}
    max-tokens: 4096
    temperature: 0.0

  memory:
    redis-enabled: ${REDIS_MEMORY_ENABLED:false}  # 是否使用 Redis
    max-messages: 100

  agent:
    max-steps: 20
    workspace-root: "./workspace"

  browser:
    headless: false  # 浏览器是否无头模式
```

**重要提示**：请勿将包含真实 API Key 的配置文件提交到 Git 仓库！

## 📝 使用示例

启动后，你会看到命令行交互界面：

```
=== OpenManus Java Edition ===
Type 'exit' or 'quit' to stop.

You: 
```

### 示例 1：网页浏览和信息提取

```
You: 访问 https://example.com 并告诉我页面标题是什么
```

### 示例 2：搜索和浏览

```
You: 访问百度首页，搜索 'Java 虚拟线程'，然后提取搜索结果页面的前三个标题
```

### 示例 3：多步骤任务

```
You: 访问 https://github.com，搜索 "OpenManus"，然后告诉我第一个搜索结果
```

## 🛠️ 功能特性

### 已实现功能

- ✅ **Agent 核心循环**：Think-Act-Observe 模式
- ✅ **工具调用系统**：支持函数调用格式
- ✅ **浏览器自动化**：基于 Playwright 实现
  - 导航、点击、输入、滚动
  - 内容提取（支持搜索结果页面智能提取）
  - 等待、返回等操作
- ✅ **记忆管理**：支持内存和 Redis 两种存储方式
- ✅ **LLM 集成**：支持 OpenAI 兼容格式
- ✅ **两种执行方案**：
  - 递归方案：`ManusAgent`（默认）
  - 虚拟线程方案：`VirtualThreadManusAgent`

### 工具列表

- **BrowserTool**：浏览器自动化工具
  - `go_to_url`：导航到指定 URL
  - `click_element`：点击页面元素
  - `input_text`：输入文本
  - `extract_content`：提取页面内容（智能识别搜索结果页面）
  - `scroll_down` / `scroll_up`：页面滚动
  - `wait`：等待指定时间
  - `go_back`：返回上一页
- **TerminateTool**：终止工具，用于结束任务

## 📚 项目结构

```
src/
├── main/
│   ├── java/
│   │   └── com/openmanus/
│   │       ├── domain/          # 领域模型
│   │       │   ├── agent/       # Agent 实现
│   │       │   ├── llm/         # LLM 接口
│   │       │   ├── memory/      # 记忆管理
│   │       │   └── tool/        # 工具系统
│   │       ├── infrastructure/  # 基础设施
│   │       │   ├── config/      # 配置
│   │       │   ├── llm/         # LLM 实现
│   │       │   └── memory/      # 记忆实现
│   │       └── OpenManusApplication.java
│   └── resources/
│       └── application.yml
└── test/                        # 测试代码
```

## 🧪 测试

运行所有测试：

```bash
mvn test
```

运行特定测试：

```bash
mvn test -Dtest=ManusAgentTest
```

## ⚙️ 配置选项

### LLM 配置

| 配置项 | 环境变量 | 默认值 | 说明 |
|--------|---------|--------|------|
| `openmanus.llm.api-key` | `OPENMANUS_LLM_API_KEY` | - | API Key（必填） |
| `openmanus.llm.model` | `OPENMANUS_LLM_MODEL` | `qwen-max` | 模型名称 |
| `openmanus.llm.base-url` | `OPENMANUS_LLM_BASE_URL` | DashScope URL | API 基础 URL |
| `openmanus.llm.provider` | - | `openai` | 提供商（openai/dashscope） |
| `openmanus.llm.max-tokens` | `OPENMANUS_LLM_MAX_TOKENS` | `4096` | 最大 token 数 |
| `openmanus.llm.temperature` | `OPENMANUS_LLM_TEMPERATURE` | `0.0` | 采样温度 |

### 记忆配置

| 配置项 | 环境变量 | 默认值 | 说明 |
|--------|---------|--------|------|
| `openmanus.memory.redis-enabled` | `REDIS_MEMORY_ENABLED` | `false` | 是否启用 Redis |
| `openmanus.memory.max-messages` | `OPENMANUS_MEMORY_MAX_MESSAGES` | `100` | 最大消息数 |
| `openmanus.memory.conversation-ttl-days` | `REDIS_CONVERSATION_TTL_DAYS` | `7` | 对话过期时间（天） |

### Agent 配置

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `openmanus.agent.max-steps` | `20` | Agent 最大执行步数 |
| `openmanus.agent.workspace-root` | `./workspace` | 工作目录 |

### 浏览器配置

| 配置项 | 默认值 | 说明 |
|--------|--------|------|
| `openmanus.browser.headless` | `false` | 是否无头模式 |
| `openmanus.browser.disable-security` | `true` | 是否禁用安全策略 |

## 🔧 开发指南

### 添加新工具

1. 创建工具类继承 `BaseTool`
2. 实现 `execute()` 方法
3. 在 `OpenManusApplication` 中添加工具

示例：

```java
public class MyTool extends BaseTool {
    public MyTool() {
        super("my_tool", "Tool description", createParametersSchema());
    }
    
    @Override
    public CompletableFuture<ToolResult> execute(Map<String, Object> params) {
        return CompletableFuture.supplyAsync(() -> {
            // 实现工具逻辑
            return ToolResult.success("Tool executed successfully");
        });
    }
}
```

### 使用虚拟线程方案

在 `OpenManusApplication.java` 中，可以切换为虚拟线程方案：

```java
// 递归方案（默认）
CompletableFuture<ManusAgent> agentFuture = ManusAgent.create(...);

// 虚拟线程方案
CompletableFuture<VirtualThreadManusAgent> agentFuture = VirtualThreadManusAgent.create(...);
```

## 🔒 安全提示

1. **不要提交敏感信息**：请勿将包含真实 API Key 的配置文件提交到 Git
2. **使用环境变量**：推荐使用环境变量来配置敏感信息
3. **使用 .gitignore**：确保 `application-local.yml` 等本地配置文件已添加到 `.gitignore`

## 📄 许可证

本项目采用 MIT 许可证。详见 [LICENSE](LICENSE) 文件。

## 🤝 贡献

欢迎提交 Issue 和 Pull Request！

1. Fork 本仓库
2. 创建特性分支 (`git checkout -b feature/AmazingFeature`)
3. 提交更改 (`git commit -m 'Add some AmazingFeature'`)
4. 推送到分支 (`git push origin feature/AmazingFeature`)
5. 开启 Pull Request

## 📞 联系方式

如有问题或建议，请通过以下方式联系：

- 提交 [Issue]
- 发送邮件：[937529229@qq.com]

## 🙏 致谢

- [LangChain4j](https://github.com/langchain4j/langchain4j) - LLM 集成框架
- [Playwright](https://playwright.dev/) - 浏览器自动化
- [Spring Boot](https://spring.io/projects/spring-boot) - 应用框架

---

**注意**：本项目仍在积极开发中，API 可能会有变化。欢迎反馈和建议！
