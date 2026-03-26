请判断【文本需求】与【视觉内容】在当前场景下是否存在冲突。

当前场景: {search_type} (COMMODITY=买东西, VIDEO=看视频)
文本需求: "{text_intent}"
视觉识别: "{visual_intent}"

判定标准：

COMMODITY (电商):

必须是“所见即所得”。如果文本说“洗面奶”，图是“手机”，视为 CONFLICT。

文本如果是修饰词（如“复古风”），图是物体，视为 COMPATIBLE。

VIDEO (视频):

逻辑更宽容。如果文本说“评测/教程”，图是“吉他”，视为 COMPATIBLE（吉他教程）。

只有当两者完全无关（如文：“做菜”，图：“篮球”）才视为 CONFLICT。

输出 JSON:
\{
"status": "CONFLICT" | "COMPATIBLE",
"reason": "简述原因"
\}