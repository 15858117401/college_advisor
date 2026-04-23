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
     * 返回一个新的 ToolRegistry，包含当前所有 base tools + 额外 tools。
     * 用于 sub-agents 在 base 之上叠加自己的专属工具。
     */
    public ToolRegistry plus(List<Tool> extraTools) {
        List<Tool> merged = new java.util.ArrayList<>(tools.values());
        merged.addAll(extraTools);
        return new ToolRegistry(merged);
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
