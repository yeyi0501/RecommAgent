package com.example.recommendagents.service.tool;

import com.example.recommendagents.model.DomainModels.SearchItem;
import java.util.List;

// 新增接口：定义搜索工具的标准行为
public interface SearchTool {
    /**
     * 判断当前工具是否支持该搜索类型
     * @param type e.g. "COMMODITY", "VIDEO"
     */
    boolean supports(String type);

    /**
     * 执行搜索 (使用默认配置的 Headless 模式)
     */
    List<SearchItem> search(String query);

    /**
     * 执行搜索 (强制指定 Headless 模式)
     * 用于区分：用户实时搜索（可能有头） vs 定时任务（强制无头）
     */
    List<SearchItem> search(String query, boolean headless);
}
