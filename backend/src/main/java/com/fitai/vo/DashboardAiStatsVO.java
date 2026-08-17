package com.fitai.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class DashboardAiStatsVO {

    private Integer totalCalls;
    private Integer todayCalls;
    private Integer ragCalls;
    private Double successRate;
    private Double avgLatencyMs;
    private Long totalTokens;
}
