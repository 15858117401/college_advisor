package com.college_advisor.service.tools.impl;

import com.college_advisor.service.tools.Tool;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GetCourseSectionsTool implements Tool {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public GetCourseSectionsTool(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override public String name() { return "get_course_sections"; }

    @Override public String description() {
        return "查询某门课的所有上课时间、CRN、教授、地点信息。用于：用户询问课程安排" +
               "（如'STAT 432什么时候上'、'谁教STAT 107'、'STAT 400的CRN是多少'）。";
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
            "SELECT section_type, section, crn, days, time_start, time_end, location, instructor " +
            "FROM course_sections WHERE course_code = ? ORDER BY section_type, section",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("section_type", rs.getString("section_type"));
                row.put("section", rs.getString("section"));
                row.put("crn", rs.getString("crn"));
                row.put("days", rs.getString("days"));
                row.put("time_start", rs.getString("time_start"));
                row.put("time_end", rs.getString("time_end"));
                row.put("location", rs.getString("location"));
                row.put("instructor", rs.getString("instructor"));
                return row;
            },
            code
        );

        if (rows.isEmpty()) {
            return mapper.writeValueAsString(Map.of("error", "未找到课程分节信息: " + code));
        }
        return mapper.writeValueAsString(Map.of("course_code", code, "sections", rows));
    }
}
