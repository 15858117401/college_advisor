package com.college_advisor.service.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import jakarta.annotation.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Section scheduling tools: time slots, CRN, instructor, location.
 * Used by: SimpleTaskNode, RecommenderNode, SchedulerNode (future).
 */
public class CourseSectionTools {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public CourseSectionTools(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Tool("查询某门课的所有 section 信息（上课时间、CRN、教授、地点）。" +
         "用于：询问课程安排（'STAT 432什么时候上'、'谁教STAT 107'）；" +
         "或学生有时间偏好时（'我想要下午的课' → afterHour=12，'不想要早八' → afterHour=9）。" +
         "afterHour/beforeHour 为可选过滤，不传则返回全部 section。")
    public String getCourseSections(
            @P("课程代码，如 'STAT 432'") String courseCode,
            @P("只返回开始时间不早于该小时的 section（24小时制，如 12 = 中午12点后）（可选）") @Nullable Integer afterHour,
            @P("只返回开始时间不晚于该小时的 section（24小时制，如 17 = 下午5点前）（可选）") @Nullable Integer beforeHour) throws Exception {
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        conditions.add("course_code = ?");
        params.add(courseCode);

        if (afterHour != null) {
            conditions.add("EXTRACT(HOUR FROM time_start::time) >= ?");
            params.add(afterHour);
        }
        if (beforeHour != null) {
            conditions.add("EXTRACT(HOUR FROM time_start::time) < ?");
            params.add(beforeHour);
        }

        String sql = "SELECT section_type, section, crn, days, time_start, time_end, location, instructor " +
                     "FROM course_sections WHERE " + String.join(" AND ", conditions) +
                     " ORDER BY section_type, section";

        List<Map<String, Object>> rows = jdbc.query(
            sql,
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
            params.toArray()
        );

        if (rows.isEmpty()) {
            return mapper.writeValueAsString(Map.of(
                "course_code", courseCode,
                "sections", List.of(),
                "note", "没有符合时间条件的 section"
            ));
        }
        return mapper.writeValueAsString(Map.of("course_code", courseCode, "sections", rows));
    }
}
