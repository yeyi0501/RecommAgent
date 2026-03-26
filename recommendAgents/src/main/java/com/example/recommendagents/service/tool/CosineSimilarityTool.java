package com.example.recommendagents.service.tool;

import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class CosineSimilarityTool {

    /**
     * 计算两个向量的余弦相似度
     * @return 0.0 - 1.0 (越接近 1 越相似)
     */
    public double calculate(List<Double> vecA, List<Double> vecB) {
        if (vecA == null || vecB == null || vecA.size() != vecB.size()) {
            return 0.0;
        }

        double dotProduct = 0.0;
        double normA = 0.0;
        double normB = 0.0;

        for (int i = 0; i < vecA.size(); i++) {
            dotProduct += vecA.get(i) * vecB.get(i);
            normA += Math.pow(vecA.get(i), 2);
            normB += Math.pow(vecB.get(i), 2);
        }

        if (normA == 0 || normB == 0) {
            return 0.0;
        }

        return dotProduct / (Math.sqrt(normA) * Math.sqrt(normB));
    }
}
