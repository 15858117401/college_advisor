package com.college_advisor.service.tools;

import java.util.List;
import java.util.Map;

public class SearchRateMyProfessorTool implements ToolRegistry.Tool {

    private final TavilyClient tavilyClient;

    public SearchRateMyProfessorTool(TavilyClient tavilyClient) {
        this.tavilyClient = tavilyClient;
    }

    @Override public String name() { return "search_rate_my_professor"; }

    @Override public String description() {
        return "在 Rate My Professor 上查询教授评分和评价。用于：用户想了解某教授的评分" +
               "（如'Wang 教授评分怎样'、'Is Professor Smith rated highly'）。返回评分页面摘要。";
    }

    @Override public Map<String, Object> parametersSchema() {
        return Map.of(
            "type", "object",
            "properties", Map.of(
                "professor_name", Map.of("type", "string",
                    "description", "教授姓名，如 'Wang' 或 'John Smith'"),
                "university", Map.of("type", "string",
                    "description", "学校名称，默认 'UIUC'")
            ),
            "required", List.of("professor_name")
        );
    }

    @Override public String execute(Map<String, Object> args) throws Exception {
        String professor = (String) args.get("professor_name");
        String university = args.containsKey("university") && args.get("university") != null
                ? (String) args.get("university")
                : "UIUC";
        String query = professor + " " + university + " professor rating";
        return tavilyClient.search(query, "ratemyprofessors.com");
    }
}
