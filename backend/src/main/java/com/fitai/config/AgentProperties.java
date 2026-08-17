package com.fitai.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "agent")
public class AgentProperties {

    /** Agent Loop 最大步数 */
    private int maxSteps = 5;

    /** 单次任务最大 Tool 调用次数 */
    private int maxToolCalls = 10;

    /** 单次任务最大耗时（秒） */
    private long timeoutSeconds = 30;
}
