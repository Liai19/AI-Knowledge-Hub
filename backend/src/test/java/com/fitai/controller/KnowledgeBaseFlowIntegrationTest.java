package com.fitai.controller;

import com.fitai.support.BaseIntegrationTest;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class KnowledgeBaseFlowIntegrationTest extends BaseIntegrationTest {

    @Test
    void createAndListOwnKnowledgeBases() throws Exception {
        String token = register("kbowner1");
        createKnowledgeBase(token, "产品文档");

        mockMvc.perform(get("/api/knowledge-bases")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].name").value("产品文档"))
                .andExpect(jsonPath("$.data[0].status").value(1))
                .andExpect(jsonPath("$.data[0].docCount").value(0));
    }

    @Test
    void getOwnKnowledgeBase() throws Exception {
        String token = register("kbowner2");
        Long id = createKnowledgeBase(token, "技术文档");

        mockMvc.perform(get("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value("技术文档"))
                .andExpect(jsonPath("$.data.ownerId").isNumber());
    }

    @Test
    void updateOwnKnowledgeBase() throws Exception {
        String token = register("kbowner3");
        Long id = createKnowledgeBase(token, "公司规章");

        mockMvc.perform(put("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + token)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "公司规章-新版", "description", "更新后的描述", "status", 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.name").value("公司规章-新版"))
                .andExpect(jsonPath("$.data.description").value("更新后的描述"));
    }

    @Test
    void deleteOwnKnowledgeBase() throws Exception {
        String token = register("kbowner4");
        Long id = createKnowledgeBase(token, "临时知识库");

        mockMvc.perform(delete("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));

        mockMvc.perform(get("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40402));
    }

    @Test
    void userACannotAccessUserBKnowledgeBase() throws Exception {
        String tokenA = register("kbuser_a");
        String tokenB = register("kbuser_b");
        Long id = createKnowledgeBase(tokenA, "A 的私有知识库");

        // 查看 / 修改 / 删除 均返回 403
        mockMvc.perform(get("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));

        mockMvc.perform(put("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(
                                Map.of("name", "篡改", "description", "", "status", 1))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));

        mockMvc.perform(delete("/api/knowledge-bases/" + id)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(40301));
    }

    @Test
    void nonexistentKnowledgeBaseReturns404() throws Exception {
        String token = register("kbowner5");

        mockMvc.perform(get("/api/knowledge-bases/999999")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40402));
    }

    @Test
    void unauthenticatedAccessReturns401() throws Exception {
        mockMvc.perform(get("/api/knowledge-bases"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101));

        mockMvc.perform(post("/api/knowledge-bases")
                        .contentType("application/json")
                        .content("{\"name\":\"x\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(40101));
    }
}
