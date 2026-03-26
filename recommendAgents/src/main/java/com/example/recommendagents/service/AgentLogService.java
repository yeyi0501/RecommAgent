package com.example.recommendagents.service;

import com.example.recommendagents.model.DomainModels.AgentActionLog;
import com.example.recommendagents.repository.AgentActionLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

/**
 * Agent 行为日志服务
 * 负责异步记录 Agent 执行的每一个操作到数据库
 * 每个操作记录包含用户ID、操作类型、操作内容、执行时间、消耗的 token 数量
 */
@Service
public class AgentLogService {

    private static final Logger logger = LoggerFactory.getLogger(AgentLogService.class);

    @Autowired
    private AgentActionLogRepository logRepository;

    /**
     * 异步记录 Agent 行为日志到数据库
     */
    @Async("aiTaskExecutor") // 使用异步线程池，不阻塞主流程
    public void logAction(Long userId, String traceId, String actionType, String content, long timeMs, long tokenCost) {
        try {
            AgentActionLog log = new AgentActionLog();
            log.setUserId(userId);
            log.setTraceId(traceId);
            log.setActionType(actionType);
            log.setContent(content);
            log.setExecutionTimeMs(timeMs);
            log.setTokenCost(tokenCost);

            logRepository.save(log);

        } catch (Exception e) {
            logger.error("日志写入失败", e);
        }
    }
}