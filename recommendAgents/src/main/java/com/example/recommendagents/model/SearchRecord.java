package com.example.recommendagents.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;
import java.time.LocalDateTime;


/**
 * 搜索记录实体类
 * 用于存储用户的搜索历史记录，包括查询内容、搜索类型、AI 提取的关键词等
 */
@Entity
@Table(name = "search_histories")
@Data
@NoArgsConstructor
public class SearchRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Long userId;
    private String query;
    private String searchType;

    // 记录 AI 提取的关键词，供前端展示
    private String aiKeywords;

    @Column(columnDefinition = "TEXT")
    private String resultJson;

    private LocalDateTime createdAt = LocalDateTime.now();

    /** AI检索结果是否已读 */
    private boolean hasRead = false;
}