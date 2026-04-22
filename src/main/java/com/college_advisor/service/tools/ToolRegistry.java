package com.college_advisor.service.tools;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ToolRegistry {

    public interface Tool {
        String name();
        String description();
        Map<String, Object> parametersSchema();
        String execute(Map<String, Object> args) throws Exception;
    }


    private final Map<String, Tool> tools = new LinkedHashMap<>();

    public ToolRegistry(List<Tool> toolList) {
        for (Tool t : toolList) {
            tools.put(t.name(), t);
        }
    }

    public Tool get(String name) {
        Tool t = tools.get(name);
        if (t == null) throw new IllegalArgumentException("Unknown tool: " + name);
        return t;
    }

    public List<Tool> all() {
        return List.copyOf(tools.values());
    }

    /**
     * 生成 Gemini function declarations 列表，直接放入请求的 tools[0].functionDeclarations。
     */
    public List<Map<String, Object>> toFunctionDeclarations() {
        return tools.values().stream()
                .map(t -> Map.of(
                        "name", t.name(),
                        "description", t.description(),
                        "parameters", t.parametersSchema()
                ))
                .toList();
    }
}
