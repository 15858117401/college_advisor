package com.college_advisor.config;

import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiRouterClient;
import com.college_advisor.service.graph.state.ErrorState.MainState;
import com.college_advisor.service.rag.client.GeminiEmbeddingClient;
import com.college_advisor.service.tools.ToolRegistry;
import com.college_advisor.service.tools.impl.FilterCoursesTool;
import com.college_advisor.service.tools.impl.FindCoursesByPrerequisiteTool;
import com.college_advisor.service.tools.impl.GetCourseDetailsTool;
import com.college_advisor.service.tools.impl.GetCourseSectionsTool;
import com.college_advisor.service.tools.impl.GetGraduationRequirementsTool;
import com.college_advisor.service.tools.impl.SearchCoursesTool;
import org.bsc.langgraph4j.CompiledGraph;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

@Configuration
public class GeminiConfig {

    @Value("${google.ai.gemini.api-key}")
    private String apiKey;

    @Value("${google.ai.gemini.model-name}")
    private String modelName;

    @Bean
    public GeminiRouterClient geminiRouterClient() {
        return new GeminiRouterClient(apiKey, modelName);
    }

    @Bean
    public GeminiEmbeddingClient geminiEmbeddingClient(
            @Value("${google.ai.gemini.api-key}") String apiKey,
            @Value("${google.ai.gemini.embedding-model-name}") String embeddingModelName) {
        return new GeminiEmbeddingClient(apiKey, embeddingModelName, 768);
    }

    @Bean
    public ToolRegistry toolRegistry(JdbcTemplate jdbcTemplate,
                                     GeminiEmbeddingClient geminiEmbeddingClient) {
        return new ToolRegistry(List.of(
                new SearchCoursesTool(jdbcTemplate, geminiEmbeddingClient),
                new GetCourseDetailsTool(jdbcTemplate),
                new FilterCoursesTool(jdbcTemplate),
                new FindCoursesByPrerequisiteTool(jdbcTemplate),
                new GetCourseSectionsTool(jdbcTemplate),
                new GetGraduationRequirementsTool(jdbcTemplate)
        ));
    }

    @Bean
    public GeminiAgentClient geminiAgentClient(
            @Value("${google.ai.gemini.api-key}") String apiKey,
            @Value("${google.ai.gemini.model-name}") String modelName) {
        return new GeminiAgentClient(apiKey, modelName);
    }

    @Bean
    public CompiledGraph<MainState> compiledGraph(
            GeminiRouterClient geminiRouterClient,
            GeminiAgentClient geminiAgentClient,
            ToolRegistry toolRegistry) throws Exception {
        return ParentGraph.build(geminiRouterClient, geminiAgentClient, toolRegistry);
    }
}
