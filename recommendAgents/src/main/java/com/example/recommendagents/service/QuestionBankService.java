package com.example.recommendagents.service;

import com.example.recommendagents.model.DomainModels.Question;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.Collections;
import java.util.List;

@Service
public class QuestionBankService {

    private static final Logger logger = LoggerFactory.getLogger(QuestionBankService.class);

    @Autowired private ResourceLoader resourceLoader;
    @Autowired private ObjectMapper objectMapper;

    private List<Question> questions = Collections.emptyList();

    @PostConstruct
    public void init() {
        try {
            Resource resource = resourceLoader.getResource("classpath:data/questions.json");
            try (InputStream is = resource.getInputStream()) {
                questions = objectMapper.readValue(is, new TypeReference<List<Question>>() {});
            }
            logger.info("成功加载 {} 道问卷题目", questions.size());
        } catch (Exception e) {
            logger.error("加载问卷题目失败", e);
        }
    }

    public List<Question> getAllQuestions() {
        return questions;
    }

    public Question getQuestion(int id) {
        return questions.stream().filter(q -> q.getId() == id).findFirst().orElse(null);
    }
}