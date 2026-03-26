# 🤖 智能多维画像推荐 Agent

基于 Spring Boot + Spring AI 的多 Agent 协同搜索与推荐系统。通过编排 Profile、Keyword、Filter、Optimization 等多个智能体，实现从用户画像构建、多模态意图识别到全网精准检索的完整闭环。

## 📖 项目简介

本项目是一个基于大模型的智能后端系统，旨在通过 Multi-Agent架构解决传统搜索推荐不够精准、无法理解复杂意图的问题。系统能够处理文本和图片输入，结合用户深层心理画像，在电商（苏宁）和视频（B站）平台进行自动化检索、筛选和精排。

### 核心特性

* **多模态交互**：支持“文本 + 图片”的混合搜索，自动识别视觉意图与文本意图的冲突。
* **动态用户画像 (A/B Test)**：通过问卷利用 DeepSeek 和 Qwen 双模型生成 A/B 版本画像，并支持基于用户反馈的动态权重调整。
* **智能搜索编排**：
  * **Keyword Agent**：意图识别、画像关键词混合。
  * **Filter Agent**：调用爬虫、Embedding 向量初筛、LLM 语义精排、自动降级兜底。
  * **Visual Agent**：基于视觉模型解析图片主体与风格。
* **自我进化**：**Optimization Agent** 根据用户的“点赞/点踩”行为，自动修正画像权重和负面关键词。
* **全链路监控**：完整的 Token 消耗统计、Agent 行为日志记录和异步任务追踪。

## 🛠 技术栈

### 核心框架

* **Java**: 17+
* **Spring Boot**: 3.x
* **Spring AI**: 接入 DeepSeek (Chat) 和 Qwen (Vision/Embedding)
* **Spring Data JPA**: MySQL 持久化
* **Selenium**: 自动化爬虫 (Chrome Driver)

### 中间件

* **MySQL**: 存储用户、画像、历史记录、日志。
* **Redis**: 缓存画像、搜索结果 (TTL)、Embedding 向量缓存。
* **RabbitMQ**: 异步处理搜索任务和用户反馈，实现削峰填谷。

## 📂 项目结构

```
com.example.recommendagents
├── agent/              # 🤖 核心 Agent 实现 (Filter, Keyword, Optimization, Profile, Visual)
├── aspect/             # 🔍 AOP 切面 (用于记录 Agent 执行耗时与 Token)
├── config/             # ⚙️ 配置类 (AI模型, RabbitMQ, Redis, Security, Async)
├── controller/         # 🌐 RESTful 接口
├── listener/           # 👂 MQ 监听器 (搜索任务, 反馈任务)
├── model/              # 📦 实体类与 DTO
├── repository/         # 💾 DAO 层
├── service/            # 🧠 业务逻辑与工具服务 (Crawler, Embedding, Task)
└── service/tool/       # 🛠️ 具体工具实现 (Bilibili/Suning Crawler, Cosine Tool)
```

## 🚀 快速开始

### 1. 环境准备

确保本地或服务器已安装以下环境：

* JDK 17+
* Maven 3.8+
* MySQL 8.0+
* Redis 6.0+
* RabbitMQ 3.8+
* Google Chrome 浏览器 (配合 Selenium 使用)

### 2. 数据库配置

创建数据库 `ai_recommend_db`：

```
CREATE DATABASE ai_recommend_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

项目启动时，JPA 会自动根据 `DomainModels` 创建数据表（`ddl-auto: update`）。

### 3. 配置文件设置

修改 `src/main/resources/application-dev.yml` (或 `application.yml`)，填入你的服务地址和 API Key：

```
spring:
  datasource:
    username: root          # 数据库账号
    password: your_password # 数据库密码
  data:
    redis:
      password: your_redis_pwd
  rabbitmq:
    username: guest         # RabbitMQ 账号
    password: guest

ai:
  openai: # DeepSeek 配置
    api-key: sk-xxxxxxxxxxxxxxxxxxxx
    base-url: [https://api.deepseek.com](https://api.deepseek.com)
  app:
    vision: # Qwen 配置
      api-key: sk-xxxxxxxxxxxxxxxxxxxx
```

### 4. 启动项目

```
mvn clean package
java -jar target/recommend-agents-0.0.1-SNAPSHOT.jar
```

启动成功后，控制台将输出：`>>> 推荐 Agent 系统已启动!`

## 📡 核心接口说明

### 认证模块 (`/api/v2/auth`)

* `POST /register`: 用户注册
* `POST /login`: 登录，返回 JWT Token

### 画像模块 (`/api/v3/profile`)

* `POST /generate`: 提交问卷，触发 A/B 画像生成（DeepSeek vs Qwen）。
* `POST /select`: 用户选择心仪的画像版本并激活。

### 搜索模块 (`/api/v3`)

* `POST /search`: 提交搜索任务。
  * 参数: `text` (文本需求), `image` (图片文件), `type` (COMMODITY/VIDEO)。
  * 返回: `taskId` (用于轮询)。
* `GET /task/status`: 轮询任务状态 (SSE 或 轮询均可适配)。

### 用户反馈 (`/api/v3/feedback`)

* `POST /feedback`: 提交对搜索结果的点赞/点踩，触发画像优化。

## 🧩 Agent 编排流程

1. **Request**: 用户输入 "我想买个手机" + [一张赛博朋克风格的图]。
2. **Keyword Agent**:
   * 分析文本意图 -> "手机"。
   * **Visual Agent** 分析图片 -> "赛博朋克风格"。
   * 融合意图 -> "赛博朋克风格 手机"。
   * 混合 **Profile Agent** 中的画像词（如 "性价比", "参数党"）。
3. **Filter Agent**:
   * 调用 `SuningCommodityTool` 爬取数据。
   * `EmbeddingService` + `CosineSimilarityTool` 计算向量相似度初筛 Top 12。
   * **LLM** 进行语义精排，输出 Top 6。
4. **Response**: 返回结果列表。
5. **Feedback**: 用户点赞 -> **Optimization Agent** 提升 "赛博朋克" 权重。

## ⚠️ 注意事项

1. **爬虫限制**: `SuningCommodityTool` 和 `BilibiliVideoTool` 依赖本地 Chrome 环境。如果部署在无头 Linux 服务器上，请确保已安装 Chrome 和对应版本的 ChromeDriver。
2. **Token 消耗**: 请关注 `AgentTraceAspect` 打印的日志，Token 消耗会记录在 `agent_action_logs` 表中。
3. **异步处理**: 搜索和反馈均为异步任务，请确保 RabbitMQ 服务正常运行。
