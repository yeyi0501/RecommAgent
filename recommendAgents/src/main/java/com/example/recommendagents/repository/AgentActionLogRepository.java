package com.example.recommendagents.repository;

import com.example.recommendagents.model.DomainModels.AgentActionLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;


/**
 * 代理操作日志仓库接口
 * 用于 CRUD 操作和按用户查询操作日志
 */
@Repository
public interface AgentActionLogRepository extends JpaRepository<AgentActionLog, Long> {
    // 可以按时间倒序查日志
    List<AgentActionLog> findByUserIdOrderByTimestampDesc(Long userId);
}
