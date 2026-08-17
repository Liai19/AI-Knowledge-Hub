package com.fitai.vo;

public record AgentStepVO(int step, String toolName, String arguments, boolean success, String summary) {
}
