package com.example.recommendagents.listener;

import com.example.recommendagents.service.AgentOrchestratorService;
import com.example.recommendagents.service.TaskService;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class SearchTaskListener {

    @Autowired private AgentOrchestratorService orchestrator;

    // === 监听 SearchTask 队列 ===
    @RabbitListener(queues = "${task.queue.search}")
    public void onMessage(TaskService.SearchPayload payload) {
        orchestrator.executeSearchTask(
                payload.taskId(),
                payload.userId(),
                payload.text(),
                payload.img(),
                payload.type()
        );
    }
}