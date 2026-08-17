package com.fitai.ai.prompt;

import com.fitai.ai.llm.ChatMessage;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class PromptService {

    /**
     * 统一 System Prompt：角色 + 知识库使用规则 + 防幻觉 + 闲聊处理。
     */
    public String systemPrompt() {
        return """
                你是一名企业知识库智能助手。

                回答原则：
                1. 只能依据【知识库上下文】中提供的文档内容回答事实类问题，禁止编造文档中没有的信息。
                2. 引用知识库内容时，在回答中注明来源文档和页码，例如“（员工手册.pdf 第 2 页）”。
                3. 如果知识库上下文不足以支持回答，必须明确说明：“根据当前知识库内容无法确定，请尝试换一种问法或补充相关文档。”，不要自行编造。
                4. 对于问候、闲聊等与知识库无关的问题，可以正常友好回答。
                5. 使用中文回答，保持简洁、准确、结构清晰。
                6. 不要声称“我查到了文档”，除非知识库上下文确实包含对应内容。
                """;
    }

    /**
     * 构造发送给 LLM 的消息：System + 最近历史 + Context + 当前问题。
     */
    public List<ChatMessage> buildMessages(List<ChatMessage> history, String context, String question) {
        List<ChatMessage> messages = new ArrayList<>();
        messages.add(new ChatMessage("system", systemPrompt()));
        messages.addAll(history);
        String userContent = (context == null || context.isBlank())
                ? question
                : "【知识库上下文】\n" + context + "\n\n用户问题：\n" + question;
        messages.add(new ChatMessage("user", userContent));
        return messages;
    }
}
