package com.college_advisor.service.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FindCoursesByInstructorTool implements ToolRegistry.Tool {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public FindCoursesByInstructorTool(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public String name() { return "find_courses_by_instructor"; }

    @Override public String description() {
        return "按教授姓名查询其所教课程。用于：用户询问某教授教什么课，或想了解某教授的课是否值得选" +
               "（如'Professor Wang 教什么课'、'Wang 教授的课有哪些'）。返回课程代码和教授全名。";
    }

    @Override public Map<String, Object> parametersSchema() {
        return Map.of(
            "type", "object",
            "properties", Map.of(
                "instructor_name", Map.of("type", "string",
                    "description", "教授姓名或姓氏，如 'Wang' 或 'Professor Smith'")
            ),
            "required", List.of("instructor_name")
        );
    }

    @Override public String execute(Map<String, Object> args) throws Exception {
        String name = (String) args.get("instructor_name");

        List<Map<String, Object>> rows = jdbc.query(
            "SELECT DISTINCT course_code, instructor FROM course_sections " +
            "WHERE instructor ILIKE ? ORDER BY course_code",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("instructor",  rs.getString("instructor"));
                return row;
            },
            "%" + name + "%"
        );

        return mapper.writeValueAsString(Map.of(
            "instructor_query", name,
            "courses", rows,
            "count", rows.size()
        ));
    }
}
