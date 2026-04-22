package com.college_advisor.service.tools.impl;

import com.college_advisor.service.tools.Tool;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FilterCoursesTool implements Tool {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public FilterCoursesTool(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public String name() { return "filter_courses"; }

    @Override public String description() {
        return "按结构化条件筛选课程。用于：用户描述课程特征而非具体课名。" +
               "'好过的课'→ difficulty=Low 且 min_avg_gpa=3.2；" +
               "'轻松的课'→ max_workload_hrs=6；" +
               "'不用出席的课'→ attendance_required=false；" +
               "'必修课'→ role=required。可组合多个条件。";
    }

    @Override public Map<String, Object> parametersSchema() {
        return Map.of(
            "type", "object",
            "properties", Map.of(
                "difficulty", Map.of("type", "string", "description", "难度：Low / Medium / Hard"),
                "max_workload_hrs", Map.of("type", "integer", "description", "每周最大工作量小时数"),
                "min_avg_gpa", Map.of("type", "number", "description", "最低平均 GPA"),
                "attendance_required", Map.of("type", "boolean", "description", "是否必须出席"),
                "role", Map.of("type", "string", "description", "课程角色：required（必修）或留空查所有")
            ),
            "required", List.of()
        );
    }

    @Override public String execute(Map<String, Object> args) throws Exception {
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (args.containsKey("difficulty") && args.get("difficulty") != null) {
            conditions.add("difficulty = ?");
            params.add(args.get("difficulty"));
        }
        if (args.containsKey("max_workload_hrs") && args.get("max_workload_hrs") != null) {
            conditions.add("workload_hrs_per_week::integer <= ?");
            params.add(((Number) args.get("max_workload_hrs")).intValue());
        }
        if (args.containsKey("min_avg_gpa") && args.get("min_avg_gpa") != null) {
            conditions.add("avg_gpa >= ?");
            params.add(((Number) args.get("min_avg_gpa")).doubleValue());
        }
        if (args.containsKey("attendance_required") && args.get("attendance_required") != null) {
            conditions.add("attendance_required = ?");
            params.add(args.get("attendance_required"));
        }
        if (args.containsKey("role") && args.get("role") != null) {
            conditions.add("role = ?");
            params.add(args.get("role"));
        }

        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        String sql = "SELECT course_code, name, role, difficulty, avg_gpa, " +
                     "workload_hrs_per_week, attendance_required FROM courses" + where +
                     " ORDER BY avg_gpa DESC NULLS LAST LIMIT 20";

        List<Map<String, Object>> rows = jdbc.query(
            sql,
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("name", rs.getString("name"));
                row.put("role", rs.getString("role"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                row.put("workload_hrs_per_week", rs.getString("workload_hrs_per_week"));
                row.put("attendance_required", rs.getObject("attendance_required"));
                return row;
            },
            params.toArray()
        );

        return mapper.writeValueAsString(Map.of("courses", rows, "count", rows.size()));
    }
}
