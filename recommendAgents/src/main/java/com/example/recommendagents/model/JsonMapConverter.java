package com.example.recommendagents.model;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import java.util.HashMap;
import java.util.Map;

/**
 * 用于将 Map<String, Double> 转换为 JSON 字符串存储在数据库中
 */
@Converter
public class JsonMapConverter implements AttributeConverter<Map<String, Double>, String> {
    private static final ObjectMapper mapper = new ObjectMapper();

    @Override
    public String convertToDatabaseColumn(Map<String, Double> attribute) {
        try {
            return mapper.writeValueAsString(attribute != null ? attribute : new HashMap<>());
        } catch (Exception e) {
            return "{}";
        }
    }

    @Override
    public Map<String, Double> convertToEntityAttribute(String dbData) {
        try {
            if (dbData == null) return new HashMap<>();
            return mapper.readValue(dbData, new TypeReference<Map<String, Double>>() {});
        } catch (Exception e) {
            return new HashMap<>();
        }
    }
}