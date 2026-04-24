package com.college_advisor.config;

import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.GeminiAgentClient;
import com.college_advisor.service.graph.client.GeminiRouterClient;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.rag.client.GeminiEmbeddingClient;
import com.college_advisor.service.tools.ToolRegistry;
import com.college_advisor.service.tools.FilterCoursesTool;
import com.college_advisor.service.tools.FindCoursesByInstructorTool;
import com.college_advisor.service.tools.FindCoursesByPrerequisiteTool;
import com.college_advisor.service.tools.GetCourseDetailsTool;
import com.college_advisor.service.tools.GetCourseSectionsTool;
import com.college_advisor.service.tools.GetGraduationRequirementsTool;
import com.college_advisor.service.tools.SearchCoursesTool;
import com.college_advisor.service.tools.SearchRateMyProfessorTool;
import com.college_advisor.service.tools.SearchRedditTool;
import com.college_advisor.service.tools.TavilyClient;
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

    @Value("${tavily.api-key}")
    private String tavilyApiKey;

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
    public TavilyClient tavilyClient() {
        return new TavilyClient(tavilyApiKey);
    }

    @Bean
    public ToolRegistry toolRegistry(JdbcTemplate jdbcTemplate,
                                     GeminiEmbeddingClient geminiEmbeddingClient) {
        TavilyClient tavily = tavilyClient();
        return new ToolRegistry(List.of(
                new SearchCoursesTool(jdbcTemplate, geminiEmbeddingClient),
                new GetCourseDetailsTool(jdbcTemplate),
                new FilterCoursesTool(jdbcTemplate),
                new FindCoursesByPrerequisiteTool(jdbcTemplate),
                new GetCourseSectionsTool(jdbcTemplate),
                new GetGraduationRequirementsTool(jdbcTemplate),
                new FindCoursesByInstructorTool(jdbcTemplate),
                new SearchRedditTool(tavily),
                new SearchRateMyProfessorTool(tavily)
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
