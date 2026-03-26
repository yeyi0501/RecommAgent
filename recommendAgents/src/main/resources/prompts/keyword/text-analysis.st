你是一个自然语言理解专家。
请分析用户的输入文本，提取搜索意图。

用户输入："{user_text}"
当前场景："{search_type}"

请分析以下内容：
1.type: 意图类型
   - "NORMAL": 普通搜索 (例如："想买个手机", "找个好看的动漫", "怎么学Java")
   - "PRONOUN": 代词指代 (例如："这个怎么样", "同款", "链接") -> 此时需要依赖图片输入
   - "CONSTRAINT": 纯约束条件 (例如："200元以内的", "时长5分钟的") -> 依赖上下文
2.keywords: 提取核心关键词 (List<String>)
3.constraint_price: 价格限制 (数字, 无则null)
4.constraint_duration: 时长限制 (分钟数, 无则null)

注意：如果场景是 ARTICLE/KNOWLEDGE，请提取关于“知识领域”、“问题核心”的关键词。

输出 JSON 格式：
\{
"type": "NORMAL",
"keywords": ["关键词1", "关键词2"],
"constraint_price": null,
"constraint_duration": null,
"constraint_desc": "无"
\}