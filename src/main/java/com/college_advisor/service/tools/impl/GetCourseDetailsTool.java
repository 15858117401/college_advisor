package com.college_advisor.service.tools.impl;

import com.college_advisor.service.tools.Tool;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GetCourseDetailsTool implements Tool {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public GetCourseDetailsTool(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public String name() { return "get_course_details"; }

    @Override public String description() {
        return "按课程代码精确查询课程完整信息。用于：用户询问某门具体课程的详情" +
               "（如'STAT 432是什么课'、'STAT 107难吗'、'STAT 400几学分'、'这门课先修是什么'）。";
    }

    @Override public Map<String, Object> parametersSchema() {
        return Map.of(
            "type", "object",
            "properties", Map.of(
                "course_code", Map.of("type", "string", "description", "课程代码，如 'STAT 432'")
            ),
            "required", List.of("course_code")
        );
    }

    @Override public String execute(Map<String, Object> args) throws Exception {
        String code = (String) args.get("course_code");

        List<Map<String, Object>> rows = jdbc.query(
            "SELECT course_code, name, role, credits, prerequisites, description, " +
            "       avg_gpa, difficulty, workload_hrs_per_week, assessment_style, attendance_required " +
            "FROM courses WHERE course_code = ?",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("name", rs.getString("name"));
                row.put("role", rs.getString("role"));
                row.put("credits", rs.getString("credits"));
                row.put("prerequisites", rs.getString("prerequisites"));
                row.put("description", rs.getString("description"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("workload_hrs_per_week", rs.getString("workload_hrs_per_week"));
                row.put("assessment_style", rs.getString("assessment_style"));
                row.put("attendance_required", rs.getObject("attendance_required"));
                return row;
            },
            code
        );

        if (rows.isEmpty()) {
            return mapper.writeValueAsString(Map.of("error", "未找到课程: " + code));
        }
        return mapper.writeValueAsString(rows.get(0));
    }
}
