package com.college_advisor.service.tools;

import com.college_advisor.service.rag.client.GeminiEmbeddingClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.StringJoiner;

public class SearchCoursesTool implements ToolRegistry.Tool {

    private final JdbcTemplate jdbc;
    private final GeminiEmbeddingClient embeddingClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public SearchCoursesTool(JdbcTemplate jdbc, GeminiEmbeddingClient embeddingClient) {
        this.jdbc = jdbc;
        this.embeddingClient = embeddingClient;
    }

    @Override public String name() { return "search_courses"; }

    @Override public String description() {
        return "语义搜索课程。用于：用户询问某类主题的课程（如'有没有机器学习相关的课'、'帮我找统计编程的课'）。" +
               "返回最相关的若干门课程及其基本信息。limit 默认 5，最大 10。";
    }

    @Override public Map<String, Object> parametersSchema() {
        return Map.of(
            "type", "object",
            "properties", Map.of(
                "query", Map.of("type", "string", "description", "搜索关键词或描述，如'机器学习'、'数据分析编程'"),
                "limit", Map.of("type", "integer", "description", "返回数量，默认 5，最大 10")
            ),
            "required", List.of("query")
        );
    }

    @Override public String execute(Map<String, Object> args) throws Exception {
        String query = (String) args.get("query");
        int limit = args.containsKey("limit") ? ((Number) args.get("limit")).intValue() : 5;
        limit = Math.min(limit, 10);

        float[] embedding = embeddingClient.embedText(query);
        StringJoiner sj = new StringJoiner(",", "[", "]");
        for (float v : embedding) sj.add(Float.toString(v));
        String vecStr = sj.toString();

        List<Map<String, Object>> rows = jdbc.query(
            "SELECT course_code, role, difficulty, avg_gpa, chunk_text " +
            "FROM course_chunks ORDER BY embedding <=> ?::vector LIMIT ?",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("role", rs.getString("role"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                row.put("chunk_text", rs.getString("chunk_text"));
                return row;
            },
            vecStr, limit
        );

        return mapper.writeValueAsString(Map.of("courses", rows));
    }
}
