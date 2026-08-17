package com.fitai.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI aiKnowledgeHubOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("AI Knowledge Hub API")
                        .description("企业级智能知识库与 Agent 问答系统 API（RAG / Function Calling / Agent / Workflow）")
                        .version("1.0.0"))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"))
                .components(new Components().addSecuritySchemes("bearerAuth",
                        new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("登录 / 注册后返回的 JWT Token，格式：Bearer &lt;token&gt;")));
    }
}
