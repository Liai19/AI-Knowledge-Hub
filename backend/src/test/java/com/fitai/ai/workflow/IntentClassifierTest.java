package com.fitai.ai.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitai.ai.llm.LlmChatResult;
import com.fitai.ai.llm.LlmService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IntentClassifierTest {

    @Test
    void validIntentIsParsed() {
        LlmService llmService = mock(LlmService.class);
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("{\"intent\":\"TOOL\",\"confidence\":0.9}", 1, 1, 2));
        IntentClassifier classifier = new IntentClassifier(llmService, new ObjectMapper());

        WorkflowDecision decision = classifier.classify("有多少文档");
        assertEquals("TOOL", decision.intent());
        assertEquals(0.9, decision.confidence(), 0.001);
    }

    @Test
    void invalidIntentFallsBackToRag() {
        LlmService llmService = mock(LlmService.class);
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("{\"intent\":\"HACK\",\"confidence\":1.0}", 1, 1, 2));
        IntentClassifier classifier = new IntentClassifier(llmService, new ObjectMapper());

        assertEquals("RAG", classifier.classify("x").intent());
    }

    @Test
    void garbageOutputFallsBackToRag() {
        LlmService llmService = mock(LlmService.class);
        when(llmService.chat(anyList()))
                .thenReturn(new LlmChatResult("抱歉，我无法理解", 1, 1, 2));
        IntentClassifier classifier = new IntentClassifier(llmService, new ObjectMapper());

        assertEquals("RAG", classifier.classify("x").intent());
    }
}
