package com.slsmart.experience.dto;

import java.util.Map;

public record AssistantAnswer(String key, String title, Map<String, Object> data) {
}
