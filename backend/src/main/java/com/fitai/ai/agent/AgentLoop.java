package com.fitai.ai.agent;

import com.fitai.ai.llm.ChatMessage;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import com.fitai.ai.llm.LlmToolCall;
import com.fitai.ai.tool.ToolRegistry;
import com.fitai.ai.tool.ToolResult;
import com.fitai.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 可控 Agent Loop：
 * 每轮调用 LLM（携带 tools）→ 有 tool_calls 则逐个执行并回传结果 → 无 tool_calls 即最终答案。
 * 限制：最大步数、最大 Tool 调用次数、总耗时；重复调用检测；Tool 失败最多重试一次。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentLoop {

    private final LlmService llmService;
    private final ToolRegistry toolRegistry;

    public LlmChatResult run(AgentContext context, int maxSteps, int maxToolCalls, long timeoutMillis) {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        Map<String, Integer> retryCounts = new HashMap<>();
        Map<String, String> lastErrors = new HashMap<>();
        Set<String> executedCalls = new HashSet<>();
        LlmChatResult result = null;

        while (context.getStep() < maxSteps) {
            if (System.currentTimeMillis() >= deadline) {
                throw new BusinessException(50212, "任务执行时间过长，请缩小问题范围后重试。");
            }
            result = llmService.chatWithTools(context.getMessages(), toolRegistry.definitions());
            context.incrementStep();

            if (result.toolCalls() == null || result.toolCalls().isEmpty()) {
                return result;
            }
            if (context.getToolCallsTotal() + result.toolCalls().size() > maxToolCalls) {
                throw new BusinessException(50213, "工具调用次数超过上限，已停止。");
            }

            List<String> keys = result.toolCalls().stream()
                    .map(toolCall -> toolCall.name() + "|" + toolCall.arguments())
                    .toList();
            if (keys.stream().allMatch(executedCalls::contains)) {
                throw new BusinessException(50214, "检测到重复的工具调用，已停止。");
            }

            context.getMessages().add(new ChatMessage("assistant",
                    result.content() == null ? "" : result.content(), result.toolCalls(), null));

            for (LlmToolCall toolCall : result.toolCalls()) {
                context.incrementToolCalls();
                String key = toolCall.name() + "|" + toolCall.arguments();
                ToolResult toolResult;
                int tries = retryCounts.getOrDefault(key, 0);
                if (tries >= 1 && lastErrors.containsKey(key)) {
                    // 同一 Tool + 参数已重试过一次，不再执行
                    toolResult = ToolResult.error(toolCall.name(), "该工具已重试过，最近错误: " + lastErrors.get(key));
                } else {
                    toolResult = toolRegistry.execute(toolCall.name(), toolCall.arguments(), context.getUserId());
                    if (!toolResult.success() && tries == 0) {
                        retryCounts.put(key, 1);
                        lastErrors.put(key, toolResult.errorMessage());
                        toolResult = toolRegistry.execute(toolCall.name(), toolCall.arguments(), context.getUserId());
                    }
                }
                if (toolResult.success()) {
                    executedCalls.add(key);
                }

                String toolContent = toolResult.success()
                        ? toolResult.resultJson()
                        : "{\"error\": \"" + escapeJson(toolResult.errorMessage()) + "\"}";
                context.getMessages().add(new ChatMessage("tool", toolContent, null, toolCall.id()));
                context.getSteps().add(new AgentStep(
                        context.getStep(),
                        toolCall.name(),
                        toolCall.arguments(),
                        toolResult.success(),
                        toolResult.success() ? toolResult.resultJson() : toolResult.errorMessage(),
                        summarize(toolResult)));
            }
        }
        throw new BusinessException(50211, "已达到最大步骤数，请缩小问题范围后重试。");
    }

    private String summarize(ToolResult toolResult) {
        String content = toolResult.success() ? toolResult.resultJson() : toolResult.errorMessage();
        if (content == null) {
            return "";
        }
        return content.length() <= 300 ? content : content.substring(0, 300) + "...";
    }

    private String escapeJson(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
