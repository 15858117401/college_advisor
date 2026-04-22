package com.college_advisor.service.tools.impl;

import com.college_advisor.service.tools.Tool;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FindCoursesByPrerequisiteTool implements Tool {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public FindCoursesByPrerequisiteTool(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public String name() { return "find_courses_by_prerequisite"; }

    @Override public String description() {
        return "查询以某门课为先修课的所有后续课程。用于：用户询问学完某门课之后能选什么" +
               "（如'我学了STAT 107，接下来能选什么课'）。";
    }

    @Override public Map<String, Object> parametersSchema() {
        return Map.of(
            "type", "object",
            "properties", Map.of(
                "completed_course_code", Map.of("type", "string",
                    "description", "已完成的课程代码，如 'STAT 107'")
            ),
            "required", List.of("completed_course_code")
        );
    }

    @Override public String execute(Map<String, Object> args) throws Exception {
        String code = (String) args.get("completed_course_code");

        List<Map<String, Object>> rows = jdbc.query(
            "SELECT course_code, name, prerequisites, difficulty, avg_gpa " +
            "FROM courses WHERE prerequisites ILIKE '%' || ? || '%' ORDER BY course_code",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("name", rs.getString("name"));
                row.put("prerequisites", rs.getString("prerequisites"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                return row;
            },
            code
        );

        return mapper.writeValueAsString(Map.of(
            "completed_course", code,
            "unlocked_courses", rows,
            "count", rows.size()
        ));
    }
}
