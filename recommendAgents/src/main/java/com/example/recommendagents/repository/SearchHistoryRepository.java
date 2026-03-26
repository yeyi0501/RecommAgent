package com.example.recommendagents.repository;

import com.example.recommendagents.model.SearchRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;


/**
 * 搜索历史记录仓库接口
 * 用于 CRUD 操作和按用户查询搜索历史记录
 */
@Repository
public interface SearchHistoryRepository extends JpaRepository<SearchRecord, Long> {
    List<SearchRecord> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByUserIdAndHasReadFalse(Long userId);


    // SearchRecord 必须是独立类，不能放到DomainModels类下，否则 Hibernate 无法识别它。
    @Modifying
    @Transactional
    @Query("UPDATE SearchRecord s SET s.hasRead = true WHERE s.userId = :userId AND s.hasRead = false")
    void markAllAsRead(@Param("userId") Long userId);
}