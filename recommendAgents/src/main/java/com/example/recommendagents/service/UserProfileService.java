package com.example.recommendagents.service;

import com.example.recommendagents.model.DomainModels.UserProfile;
import com.example.recommendagents.repository.UserProfileRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;


/**
 * 用户画像服务
 * 负责用户画像的缓存、查询和更新
 */
@Service
public class UserProfileService {

    private static final Logger logger = LoggerFactory.getLogger(UserProfileService.class);
    private static final String CACHE_PREFIX = "CACHE:PROFILE:";
    private static final Duration CACHE_TTL = Duration.ofHours(1);

    // 延时双删的等待时间 (毫秒)
    // 这个时间应该大于 "数据库主从同步时间" + "读取脏数据写入缓存的耗时"
    private static final long DELAY_MILLIS = 500;

    // 调度线程池，用于执行异步延时任务
    private final ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(4);

    @Autowired private UserProfileRepository profileRepo;
    @Autowired private RedisTemplate<String, Object> redisTemplate;
    @Autowired private ObjectMapper objectMapper;

    /**
     * 获取用户画像 (旁路缓存)
     * 读缓存 -> 读库 -> 写缓存
     */
    public UserProfile getProfile(Long userId) {
        String key = CACHE_PREFIX + userId;

        // 1. 查 Redis
        try {
            Object cached = redisTemplate.opsForValue().get(key);
            if (cached != null) {
                if (cached instanceof String) {
                    return objectMapper.readValue((String) cached, UserProfile.class);
                } else if (cached instanceof UserProfile) {
                    return (UserProfile) cached;
                }
            }
        } catch (Exception e) {
            logger.warn("Redis读取画像失败，降级查库: {}", e.getMessage());
        }

        // 2. 查 DB
        UserProfile profile = profileRepo.findByUserId(userId);

        // 3. 回写 Redis
        if (profile != null) {
            try {
                String json = objectMapper.writeValueAsString(profile);
                redisTemplate.opsForValue().set(key, json, CACHE_TTL);
            } catch (Exception e) {
                logger.warn("Redis写入画像失败: {}", e.getMessage());
            }
        }

        return profile;
    }

    /**
     * 更新/保存画像 (延迟双删策略)
     * 策略: 写库 -> 删缓存 -> 延时 -> 再删缓存
     */
    public UserProfile saveProfile(UserProfile profile) {
        // 1. 写数据库
        UserProfile saved = profileRepo.save(profile);
        String key = CACHE_PREFIX + profile.getUserId();

        // 2. 第一次删除缓存 (防止后续立即进来的读请求读到脏数据)
        deleteCache(key);

        // 3. [核心] 延时双删 (异步执行，不阻塞主线程)
        scheduler.schedule(() -> {
            try {
                logger.info(">>> [延迟双删] 开始执行第二次删除: Key={}", key);
                deleteCache(key);
            } catch (Exception e) {
                logger.error(">>> [延迟双删] 执行失败", e);
            }
        }, DELAY_MILLIS, TimeUnit.MILLISECONDS);

        logger.info(">>> 用户画像已更新，已触发双删策略: User {}", profile.getUserId());
        return saved;
    }

    /**
     * 删除缓存
     */
    private void deleteCache(String key) {
        try {
            Boolean result = redisTemplate.delete(key);
            logger.debug("Deleted Redis Key: {}, Result: {}", key, result);
        } catch (Exception e) {
            logger.error("Failed to delete Redis key: {}", key, e);
        }
    }
}