package com.example.recommendagents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 启动类
 */
@SpringBootApplication
public class RecommendAgentsApplication {
    public static void main(String[] args) {
        SpringApplication.run(RecommendAgentsApplication.class, args);
        System.out.println(">>> 推荐 Agent 系统已启动!");
    }
}