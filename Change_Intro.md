# 用户画像分层与架构升级技术文档

## 1. 背景与目标

### 1.1 当前痛点

在原有的画像系统中，用户的所有偏好（电商购物、视频娱乐、文章阅读）被混合存储在一个非结构化的文本或扁平字段中。这导致 Agent 在执行特定任务时出现**上下文污染**。

* **示例**：用户在电商画像中表现为“价格敏感/只买打折商品”，当用户搜索“视频”时，Agent 错误地将“价格敏感”作为约束，导致推荐了低质量或免费的视频内容，而非用户真正感兴趣的高质量内容。

### 1.2 升级目标

1. **画像分层 (Layering)**：实现**基础信息、电商、视频、文章**四个维度的物理隔离。
2. **全链路兼容 (Compatibility)**：
   * 保留原有的 A/B 画像测试逻辑（理性版 vs 感性版）。
   * 保留用户反馈重试机制（Feedback Loop）。
   * 保留前端展示逻辑（Summary 总结 + Tags 权重标签）。
3. **精准检索**：`KeywordAgent` 根据当前任务类型，只提取对应的垂域画像，彻底阻断领域间的干扰。
4. **RAG 增强**：引入本地向量知识库，实现热门数据的预热与长效存储，提升检索效率与结果丰富度。

## 2. 数据库架构变更

本次修改主要集中在 `DomainModels.java` 中的 `UserProfile` 实体。采用 **“冗余存储 + 逻辑分离”** 的策略以保证兼容性。

### 2.1 UserProfile 表结构变更


| 字段名             | 类型   | 新增/保留      | 说明                                                                                                                                   |
| ------------------ | ------ | -------------- | -------------------------------------------------------------------------------------------------------------------------------------- |
| `version`          | String | **保留**       | A/B Test 版本标识 ('A' 或 'B')。                                                                                                       |
| `profileData`      | TEXT   | **保留(兼容)** | **[展示层数据]** 存储完整的 JSON 字符串。包含`summary`(前端展示),`tags`(权重标签) 以及所有分层数据的备份。旧版前端直接读取此字段解析。 |
| `basicProfile`     | TEXT   | **新增**       | **[逻辑层数据]** 基础属性（年龄、职业、生活状态）。                                                                                    |
| `commodityProfile` | TEXT   | **新增**       | **[逻辑层数据]** 电商/购物垂域偏好（价格、品牌、物流）。                                                                               |
| `videoProfile`     | TEXT   | **新增**       | **[逻辑层数据]** 视频/娱乐垂域偏好（时长、题材、画质）。                                                                               |
| `articleProfile`   | TEXT   | **新增**       | **[逻辑层数据]** 文章/资讯垂域偏好（深度、领域、风格）。                                                                               |

### 2.2 ProfileCandidate 表 (中间态)

* `candidateData` 字段的语义发生变更：
  * **旧含义**：纯文本的画像描述。
  * **新含义**：标准的 JSON 结构字符串，包含 `summary`, `tags`, `basic`, `commodity`, `video`, `article` 所有字段。

## 3. Prompt 工程改造

Prompt 必须强制 LLM 输出特定的 JSON 结构，以同时满足“前端展示”和“后端分层”的需求。

### 3.1 统一 JSON 协议

所有生成画像的 Prompt (`gen-a.st`, `gen-b.st`, `refine.st`) 输出均统一为以下结构：

```
{
    "summary": "一段用于展示给用户的完整画像总结（兼容旧前端）。",
    "tags": { "关键词A": 1.0, "关键词B": 0.8 }, // 用于反馈调节的权重标签
    "basic": "...",      // 分层数据
    "commodity": "...",  // 分层数据
    "video": "...",      // 分层数据
    "article": "..."     // 分层数据
}
```

* **gen-a.st (理性版)** ：Prompt 指令侧重于基于事实的推断，JSON 中的描述语言偏客观。
* **gen-b.st (感性版)** ：Prompt 指令侧重于心理侧写和动机分析，JSON 中的描述语言偏感性。
* **refine.st (修正版)** ：接收包含旧 JSON 和用户反馈的 Context，要求 LLM 更新上述所有字段。

## 4. 核心业务逻辑变更

### 4.1 画像生成链路 (ProfileAgent)

位于 `ProfileAgent.java`。

1. **Candidate 生成阶段**：
   * 根据 A/B 策略选择 Prompt。
   * 调用 LLM 获取 JSON 响应。
   * 将 **完整 JSON** 存入 `ProfileCandidate` 表的 `candidateData` 字段。
   * *兼容性*：支持多轮生成（Round 1, 2, 3），逻辑与旧版一致。
2. **画像激活阶段 (`activateCandidate`)** ：
   * 用户在前端确认某一个版本后，触发此方法。
   * **解析 JSON**：从 `candidateData` 中读取 JSON 树。
   * **分发存储**：
     * `summary` + `tags` + `layers` -> 存入 `UserProfile.profileData` (保兼容)。
     * `basic` -> 存入 `UserProfile.basicProfile`。
     * `commodity` -> 存入 `UserProfile.commodityProfile`。
     * `video` -> 存入 `UserProfile.videoProfile`。
     * `article` -> 存入 `UserProfile.articleProfile`。

### 4.2 关键词生成链路 (KeywordAgent)

位于 `KeywordAgent.java`。这是解决上下文污染的核心。

* **旧逻辑**：直接读取 `profileData`（全文），不管搜什么都把整个画像喂给 LLM。
* **新逻辑**：
  * 输入参数：`searchType` (COMMODITY / VIDEO / ARTICLE)。
  * **动态提取**：
    * `IF type == VIDEO` -> 仅提取 `basicProfile` + `videoProfile`。
    * `IF type == COMMODITY` -> 仅提取 `basicProfile` + `commodityProfile`。
    * `IF type == ARTICLE` -> 仅提取 `basicProfile` + `articleProfile`。
  * **结果**：LLM 在生成视频关键词时，根本“看”不到用户的购物偏好，从而物理阻断干扰。

### 4.3 前端服务层 (UserProfileService)

位于 `UserProfileService.java`。

* **`getUserProfileMap`** ：
  * 优先尝试解析 `profileData` 为 JSON。
  * 如果解析成功，提取 `summary` 和 `tags` 返回给前端（确保前端页面不白屏，逻辑不变）。
  * 同时返回 `basic`, `commodity` 等字段，供未来前端升级展示更详细的分层信息。
  * *兜底*：如果解析失败，将文本原样作为 `summary` 返回。

## 5. 兼容性与回退策略

### 5.1 旧数据兼容

* 对于数据库中已存在的旧 `UserProfile` 记录（`profileData` 为纯文本，分层字段为空）：
  * `KeywordAgent` 做了兜底处理：如果分层字段为空，会回退到读取 `profileData`，虽然此时仍有上下文污染，但保证了系统不崩溃。
  * 建议：上线后引导老用户点击“重新生成画像”以完成数据迁移。

### 5.2 流程兼容

* **A/B Test**：逻辑完全保留，只是 A/B 内容变成了结构化的 JSON。
* **用户反馈**：逻辑完全保留，Prompt 会同时接收旧 JSON 和新反馈文本进行更新。

## 6. RAG 架构与定时任务 

为了提升系统的响应速度并积累“知识”，引入了基于本地向量存储的 RAG 机制。

### 6.1 本地向量存储

* **技术选型**：`SimpleVectorStore` (Spring AI)。
* **存储介质**：内存 + 本地文件持久化。
* **文件路径**：`./vector_store.json`。
* **工作机制**：
  * 应用启动时，从 JSON 文件加载向量数据到内存。
  * 每次写入（Add）或删除（Delete）操作后，手动触发 `persist()` 方法将内存快照回写到 JSON 文件，防止数据丢失。

### 6.2 RAG 优先搜索策略 (FilterAgent)

搜索链路从单一的爬虫升级为 **“RAG 优先 + 爬虫兜底 + 结果回填”** 的闭环：

1. **Step 1 (Retrieve)**：优先在本地向量库中搜索相似内容。
   * 如果命中结果数量满足要求（如 >= 6 条）且相似度分数达标（>= 0.4），直接返回，**零延迟**。
2. **Step 2 (Crawl)**：如果向量库结果不足，触发实时爬虫（Selenium）。
   * 使用 Headless 模式访问当当/B站。
3. **Step 3 (Feedback)**：将爬虫抓取到的新数据向量化，回填写入向量库。
   * 实现“越用越聪明”，随着用户搜索次数增加，知识库逐渐丰富。

### 6.3 定时任务体系

为了维护向量库的“新鲜度”和“有效性”，设计了两个核心定时任务。

#### 任务 A：数据预热

* **频率**：每天凌晨 3:00。
* **逻辑**：
  1. 从预设的**热门关键词池**（如“热销手机”、“热门影视”）中随机选取关键词。
  2. 调用 `HotTopicTool`，强制使用 **Headless (无头/静默)** 模式启动爬虫。
  3. 抓取苏宁和 B 站的最新热门数据。
  4. 向量化后存入本地库。
* **目的**：确保第二天用户搜索热门话题时，能直接命中 RAG，无需等待爬虫。

#### 任务 B：数据清洗 

* **频率**：每周日凌晨 4:00。
* **逻辑**：
  1. 扫描向量库中的数据（通过宽泛关键词召回）。
  2. 对每条数据的 URL 发起轻量级 **HEAD 请求**。
  3. 如果返回 404 或连接超时，标记为失效。
  4. 从向量库中物理剔除失效数据并持久化保存。
* **目的**：防止给用户推荐已下架的商品或已删除的视频。
