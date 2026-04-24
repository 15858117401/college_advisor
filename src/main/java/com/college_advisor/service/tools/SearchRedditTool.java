package com.college_advisor.service.tools;

import java.util.List;
import java.util.Map;

public class SearchRedditTool implements ToolRegistry.Tool {

    private final TavilyClient tavilyClient;

    public SearchRedditTool(TavilyClient tavilyClient) {
        this.tavilyClient = tavilyClient;
    }

    @Override public String name() { return "search_reddit"; }

    @Override public String description() {
        return "在 Reddit 上搜索课程或教授的真实评价和讨论。用于：用户想了解某门课/某教授的口碑" +
               "（如'大家怎么评价 STAT 432'、'Professor Wang 好不好'）。返回相关帖子摘要。";
    }

    @Override public Map<String, Object> parametersSchema() {
        return Map.of(
            "type", "object",
            "properties", Map.of(
                "query", Map.of("type", "string",
                    "description", "搜索词，如 'STAT 432 UIUC review' 或 'Professor Wang UIUC statistics'")
            ),
            "required", List.of("query")
        );
    }

    @Override public String execute(Map<String, Object> args) throws Exception {
        String query = (String) args.get("query");
        return tavilyClient.search(query, "reddit.com");
    }
}
