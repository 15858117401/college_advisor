package com.college_advisor.service.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

/**
 * Graduation requirement tools.
 * Used by: SimpleTaskNode, RecommenderNode, CoursePlannerNode (future).
 */
public class GraduationTools {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public GraduationTools(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Tool("获取 STAT 专业的毕业要求，包括必修序列和高级选修选择。用于：用户询问专业要求" +
         "（如'STAT专业毕业要求是什么'、'需要选哪些必修课'、'高级选修怎么选'）。")
    public String getGraduationRequirements() throws Exception {
        List<Map<String, Object>> rows = jdbc.query(
            "SELECT major, requirements_text FROM requirements",
            (rs, i) -> Map.of(
                "major", rs.getString("major"),
                "requirements_text", rs.getString("requirements_text")
            )
        );

        if (rows.isEmpty()) {
            return mapper.writeValueAsString(Map.of("error", "未找到毕业要求"));
        }
        return mapper.writeValueAsString(Map.of("requirements", rows));
    }
}
