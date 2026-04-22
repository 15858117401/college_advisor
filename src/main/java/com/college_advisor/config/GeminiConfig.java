package com.college_advisor.config;

import com.college_advisor.service.graph.ParentGraph;
import com.college_advisor.service.graph.client.GeminiRouterClient;
import com.college_advisor.service.graph.state.ErrorState.MainState;
import org.bsc.langgraph4j.CompiledGraph;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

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
    public CompiledGraph<MainState> compiledGraph(GeminiRouterClient client) throws Exception {
        return ParentGraph.build(client);
    }
}
