package com.example.recommendagents.service;

import com.example.recommendagents.model.DomainModels.SearchItem;
import com.example.recommendagents.service.tool.SearchTool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 搜索工具服务
 * 负责根据用户输入的类型和关键词调用不同的搜索工具
 */
@Service
public class SearchToolService {

    @Autowired private List<SearchTool> tools;

    public List<SearchItem> search(String type, List<String> keywords) {
        String query = String.join(" ", keywords);
        for (SearchTool tool : tools) {
            if (tool.supports(type)) {
                return tool.search(query);
            }
        }
        return new ArrayList<>();
    }
}