package com.example.recommendagents.aspect;

import com.example.recommendagents.model.DomainModels.AgentActionLog;
import com.example.recommendagents.repository.AgentActionLogRepository;
import com.example.recommendagents.service.TokenUsageService;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.UUID;

@Aspect
@Component
public class AgentTraceAspect {

    private static final Logger logger = LoggerFactory.getLogger(AgentTraceAspect.class);

    @Autowired private AgentActionLogRepository logRepository;
    @Autowired private TokenUsageService tokenService;

    /**
     * 记录 Agent 的执行动作的日志
     */
    @Around("execution(* com.example.recommendagents.agent.*.*(..))")
    public Object traceAgentExecution(ProceedingJoinPoint joinPoint) throws Throwable {

        String agentName = joinPoint.getTarget().getClass().getSimpleName();
        String methodName = joinPoint.getSignature().getName();
        String className = joinPoint.getTarget().getClass().getSimpleName();

        Object[] args = joinPoint.getArgs();
        // 排除非 AI 核心方法以减少噪音
        if (methodName.startsWith("get") || methodName.startsWith("set")) {
            return joinPoint.proceed();
        }

        // 1. 调用前打印
        logger.info("🔵 [Agent 开始执行] {} -> {}", agentName, methodName);        System.out.println(String.format("   参数: %s", Arrays.toString(args)));

        long start = System.currentTimeMillis();
        long startTokens = tokenService.getTotalTokens();
        String traceId = UUID.randomUUID().toString().substring(0, 8);

        Object result = null;
        try {
            result = joinPoint.proceed();
            long duration = System.currentTimeMillis() - start;
            logger.info("🟢 [Agent 结束执行] {} -> {} ({}ms)", agentName, methodName, duration);

            if (result != null) {
                String resStr = result.toString();
                // 如果结果太长（如列表），截断显示
                if (resStr.length() > 200) resStr = resStr.substring(0, 200) + "... (内容过长截断)";
                logger.info(String.format("   结果: %s", resStr));
            } else {
                logger.warn("   结果: null");
            }

            return result;
        } catch (Throwable ex) {
            long duration = System.currentTimeMillis() - start;
            // 明确打印异常日志，并继续抛出，让 Orchestrator 捕获
            logger.warn("🔴 [Agent Error] {} -> {} ({}ms): {}", agentName, methodName, duration, ex.getMessage());
            throw ex;
        } finally {
            long duration = System.currentTimeMillis() - start;
            long tokenCost = tokenService.getTotalTokens() - startTokens;

            // 只有当真正消耗了 Token 或耗时较长时才记录
            if (tokenCost > 0 || duration > 50) {
                log(className, methodName, traceId, duration, tokenCost, "SUCCESS");
            }

            System.out.println("--------------------------------------------------");
        }
    }


    /**
     * 记录到数据库
     */
    private void log(String agent, String method, String traceId, long time, long tokens, String content) {
        try {
            // 注意：这里无法直接获取 userId，如果需要，可以从 ThreadLocal 或参数解析获取
            // 这里简单记录为 0L (System)
            AgentActionLog log = new AgentActionLog();
            log.setUserId(0L);
            log.setActionType(agent + ":" + method);
            log.setContent(content);
            log.setExecutionTimeMs(time);
            log.setTokenCost(tokens);
            log.setTraceId(traceId);
            logRepository.save(log);
        } catch (Exception e) {
            logger.error("日志写入失败: " + e.getMessage());
        }
    }
}