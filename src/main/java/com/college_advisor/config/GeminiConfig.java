package com.college_advisor.config;

import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.GeminiRouterClient;
import com.college_advisor.service.graph.state.MainState;
import com.college_advisor.service.rag.client.GeminiEmbeddingClient;
import com.college_advisor.service.tools.*;
import dev.langchain4j.model.googleai.GoogleAiGeminiChatModel;
import org.bsc.langgraph4j.CompiledGraph;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;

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
    public GoogleAiGeminiChatModel geminiChatModel(
            @Value("${google.ai.gemini.api-key}") String apiKey,
            @Value("${google.ai.gemini.model-name}") String modelName) {
        return GoogleAiGeminiChatModel.builder()
                .apiKey(apiKey)
                .modelName(modelName)
                .temperature(0.2)
                .build();
    }

    @Bean
    public CourseDataTools courseDataTools(JdbcTemplate jdbc,
                                           GeminiEmbeddingClient embeddingClient) {
        return new CourseDataTools(jdbc, embeddingClient);
    }

    @Bean
    public CourseSectionTools courseSectionTools(JdbcTemplate jdbc) {
        return new CourseSectionTools(jdbc);
    }

    @Bean
    public GraduationTools graduationTools(JdbcTemplate jdbc) {
        return new GraduationTools(jdbc);
    }

    @Bean
    public ProfessorRatingTools professorRatingTools(TavilyClient tavilyClient) {
        return new ProfessorRatingTools(tavilyClient);
    }

    @Bean
    public SkillTools skillTools(JdbcTemplate jdbc) {
        return new SkillTools(jdbc);
    }

    @Bean
    public CompiledGraph<MainState> compiledGraph(
            GeminiRouterClient geminiRouterClient,
            GoogleAiGeminiChatModel geminiChatModel,
            CourseDataTools courseDataTools,
            CourseSectionTools courseSectionTools,
            GraduationTools graduationTools,
            ProfessorRatingTools professorRatingTools,
            SkillTools skillTools) throws Exception {
        return ParentGraph.build(
                geminiRouterClient,
                geminiChatModel,
                courseDataTools,
                courseSectionTools,
                graduationTools,
                professorRatingTools,
                skillTools);
    }
}
