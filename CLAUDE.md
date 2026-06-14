# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 项目概览

这是一个LLM（大语言模型）学习项目，使用Maven多模块结构，基于Spring Boot 3.3.5 + Java 21。四个模块分别探索不同的LLM集成框架，但都使用阿里云DashScope（通义千问系列模型）作为后端。

## 构建与运行

```bash
# 根目录构建所有模块
mvn clean compile -f pom.xml

# 构建单个模块
mvn clean compile -pl spring-ai
mvn clean compile -pl langchain4j
mvn clean compile -pl function-call

# 运行测试
mvn test -f pom.xml
mvn test -pl <module-name>

# 运行单个模块（Spring Boot启动）
mvn spring-boot:run -pl spring-ai
mvn spring-boot:run -pl langchain4j
mvn spring-boot:run -pl function-call
```

每个模块都是一个独立的Spring Boot应用，有自己的`application.yml`和端口配置。注意：`function-call`和`langchain4j`默认都使用端口8022，同时启动前需修改其中一个的端口。

## 模块架构

### 1. spring-ai (端口: 8080)
使用 **Spring AI** 框架，集成阿里云DashScope和本地Ollama。

- **DashScope后端**: 通过`spring-ai-alibaba-starter-dashscope`适配，底层模型为Qwen系列
- **Ollama后端**: 本地运行`deepseek-r1:7b`模型 (base-url: `http://localhost:11434`)
- **ChatClient模式**: `ClientController`, `StructuredOutputController`, `ChatMemoryController` 使用Spring AI的`ChatClient` fluent API（推荐方式）
- **底层ChatModel模式**: `ChatModelController` 直接注入`DashScopeChatModel`调用
- **对话记忆**:
  - 内存版: `ChatMemoryController` 使用`MessageWindowChatMemory`（窗口大小3-10条）
  - 数据库版: `JdbcChatMemoryController` + `JdbcChatMemoryRepository` 持久化到MySQL
- **结构化输出**: `StructuredOutputController` 展示`BeanOutputConverter`、`MapOutputConverter`、`ParameterizedTypeReference<List<T>>`
- **系统提示词模板**: 存放在`src/main/resources/templates/`，使用StringTemplate (`.st`) 和普通的文本模板 (`.pt`)

### 2. langchain4j (端口: 8022)
使用 **LangChain4j** 框架，同样对接DashScope兼容接口。

- **底层API模式** (`LangChainController`): 手动管理`ChatMessage`列表、手动构建`ChatRequest`、手动处理tool execution流程
- **高层AI Service模式** (`LangChainHighLevelController`): 使用`@AiService`注解的接口，框架自动代理生成实现
  - `LangChainAiService`: 基础对话、流式对话、模板化对话、结构化输出
  - `LangChainMemoryAiService`: 带`@MemoryId`的对话记忆
  - `MedicalPromptRoutingService`: 多路由场景——根据用户意图将请求路由到不同system prompt的方法
- **Tool Calling**: 定义了`TemperatureTools`（通过`@Tool`注解），LangChain4j自动处理tool的序列化和执行
- **对话记忆**:
  - 内存版: `MessageWindowChatMemory.withMaxMessages(10)`
  - Redis版: `RedisChatMemoryStore` 实现`ChatMemoryStore`接口，将对话序列化存储到Redis
- **Redis配置**: `RedisConfig` 配置了`RedisTemplate<String, String>`

### 3. function-call (端口: 8022)
专门练习 **Function Calling / Tool Use** 模式，使用Spring AI框架。

- **时间查询工具**: `TimeService`/`TimeTools` — 两种方式定义相同的"根据时区获取时间"功能：
  - `TimeService`: 通过`java.util.function.Function` + `@Description`注解注册为Bean（旧方式）
  - `TimeTools`: 通过`@Tool`注解直接定义（新方式，Spring AI 1.1.0+）
- **PDD退款场景**: `PddRefundController` 是一个完整的模拟场景——
  客服AI根据用户对商品的投诉，自动判断是否满足退款条件并调用退款工具
  - 使用`OrderTools`（`@Tool`注解）作为AI可调用的工具
  - 系统提示词模板: `pdd_refund_system_prompt.pt` 定义了退款判断的完整业务流程
  - `OrderChat` 和 `ChatStatus` 用于结构化对话状态管理

### 4. MCP (端口: 由Spring Boot自动分配)

使用 **Spring AI MCP Server**（Model Context Protocol），将本地服务暴露为AI可调用的工具。

- **MCP Server**: `McpServerStreamableApplication` 作为入口，通过`spring-ai-starter-mcp-server-webmvc`启动可流式传输的MCP服务端
- **工具注册**: 通过`MethodToolCallbackProvider`将`WeatherService`中的方法自动注册为MCP工具
- **业务服务**:
  - `WeatherService`: 天气查询（接收`WeatherRequest`，返回`WeatherResponse`）
  - `TradeService`: 交易相关
  - `OrderService`: 订单相关
  - `GoodsService`: 商品相关

## 关键技术点

### LLM后端都是DashScope
尽管三个模块的依赖名可能写的是`open-ai`或`openai`，但实际通过`base-url`指向DashScope兼容接口：
- 地址: `https://dashscope.aliyuncs.com/compatible-mode/v1`
- 模型: `qwen-max-latest`, `qwen-plus`
- 认证: API key通过配置文件注入

### ChatClient vs 底层API
Spring AI模块中同时存在两种调用模式，应优先使用`ChatClient`：
- `ChatClient` 提供advisor链（记忆、日志）、结构化输出转换、流式输出等高级功能
- 直接注入`DashScopeChatModel`/`OpenAiChatModel` 仅用于简单调用

### Tool定义的两种方式 (Spring AI)
- **旧方式**: `Function<Req, Resp>` Bean + `@Description`，在`ChatClient.prompt().toolNames("functionName")`中引用
- **新方式**: `@Tool`注解方法 + `@ToolParam`，直接`.tools(toolInstance)` 或自动发现

### 对话记忆配置模式
三个模块都使用`MessageWindowChatMemory`：
- 通过`ChatClient.Builder.defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())`注册
- 每次请求通过`advisors(spec -> spec.param(CONVERSATION_ID, chatId))`指定对话ID
- LangChain4j通过`@MemoryId`参数和`ChatMemoryStore`接口实现类似效果

### Log4j2 替代 Logback
根POM引入了`spring-boot-starter-log4j2`，排除了默认的Logback，所有模块使用Log4j2。

### 安全提醒
API密钥在多个`application.yml`和`HttpClientCaller.java`中被硬编码。在正式项目中应通过环境变量或密钥管理服务注入。
