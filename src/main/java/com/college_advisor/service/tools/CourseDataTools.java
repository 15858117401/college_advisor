package com.college_advisor.service.tools;

import com.college_advisor.service.rag.client.GeminiEmbeddingClient;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import jakarta.annotation.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Core course lookup tools used by most agents.
 * Covers: semantic search, detail lookup, attribute filtering, and eligibility check.
 */
public class CourseDataTools {

    private static final Pattern COURSE_CODE_PATTERN = Pattern.compile("[A-Z]{2,4}\\s+\\d{3}");

    private final JdbcTemplate jdbc;
    private final GeminiEmbeddingClient embeddingClient;
    private final ObjectMapper mapper = new ObjectMapper();

    public CourseDataTools(JdbcTemplate jdbc, GeminiEmbeddingClient embeddingClient) {
        this.jdbc = jdbc;
        this.embeddingClient = embeddingClient;
    }

    @Tool("语义搜索课程。用于：用户询问某类主题的课程（如'有没有机器学习相关的课'、'帮我找统计编程的课'）。" +
         "返回最相关的若干门课程及其基本信息。limit 默认 5，最大 10。")
    public String searchCourses(
            @P("搜索关键词或描述，如'机器学习'、'数据分析编程'") String query,
            @P("返回数量，默认 5，最大 10（可选）") @Nullable Integer limit) throws Exception {
        int lim = (limit == null) ? 5 : Math.min(limit, 10);

        float[] embedding = embeddingClient.embedText(query);
        StringJoiner sj = new StringJoiner(",", "[", "]");
        for (float v : embedding) sj.add(Float.toString(v));
        String vecStr = sj.toString();

        List<Map<String, Object>> rows = jdbc.query(
            "SELECT course_code, role, difficulty, avg_gpa, chunk_text " +
            "FROM course_chunks ORDER BY embedding <=> ?::vector LIMIT ?",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("role", rs.getString("role"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                row.put("chunk_text", rs.getString("chunk_text"));
                return row;
            },
            vecStr, lim
        );

        return mapper.writeValueAsString(Map.of("courses", rows));
    }

    @Tool("按课程代码精确查询课程完整信息。用于：用户询问某门具体课程的详情" +
         "（如'STAT 432是什么课'、'STAT 107难吗'、'STAT 400几学分'、'这门课先修是什么'）。")
    public String getCourseDetails(
            @P("课程代码，如 'STAT 432'") String courseCode) throws Exception {
        List<Map<String, Object>> rows = jdbc.query(
            "SELECT course_code, role, avg_gpa, difficulty, workload_hrs_per_week, attendance_required, chunk_text " +
            "FROM course_chunks WHERE course_code = ?",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("role", rs.getString("role"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("workload_hrs_per_week", rs.getInt("workload_hrs_per_week"));
                row.put("attendance_required", rs.getObject("attendance_required"));
                row.put("chunk_text", rs.getString("chunk_text"));
                return row;
            },
            courseCode
        );

        if (rows.isEmpty()) {
            return mapper.writeValueAsString(Map.of("error", "未找到课程: " + courseCode));
        }
        return mapper.writeValueAsString(rows.get(0));
    }

    @Tool("按结构化条件筛选课程。用于：用户描述课程特征而非具体课名。" +
         "'好过的课'→ difficulty=Low 且 minAvgGpa=3.2；" +
         "'轻松的课'→ maxWorkloadHrs=6；" +
         "'不用出席的课'→ attendanceRequired=false；" +
         "'必修课'→ role=required。可组合多个条件。")
    public String filterCourses(
            @P("难度：Low / Medium / Hard（可选）") @Nullable String difficulty,
            @P("每周最大工作量小时数（可选）") @Nullable Integer maxWorkloadHrs,
            @P("最低平均 GPA（可选）") @Nullable Double minAvgGpa,
            @P("是否必须出席（可选）") @Nullable Boolean attendanceRequired,
            @P("课程角色：required（必修）或留空查所有（可选）") @Nullable String role) throws Exception {
        List<String> conditions = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (difficulty != null) {
            conditions.add("difficulty = ?");
            params.add(difficulty);
        }
        if (maxWorkloadHrs != null) {
            conditions.add("workload_hrs_per_week <= ?");
            params.add(maxWorkloadHrs);
        }
        if (minAvgGpa != null) {
            conditions.add("avg_gpa >= ?");
            params.add(minAvgGpa);
        }
        if (attendanceRequired != null) {
            conditions.add("attendance_required = ?");
            params.add(attendanceRequired);
        }
        if (role != null) {
            conditions.add("role = ?");
            params.add(role);
        }

        String where = conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
        String sql = "SELECT course_code, role, difficulty, avg_gpa, " +
                     "workload_hrs_per_week, attendance_required FROM course_chunks" + where +
                     " ORDER BY avg_gpa DESC NULLS LAST LIMIT 20";

        List<Map<String, Object>> rows = jdbc.query(
            sql,
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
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

    @Tool("给定学生已修课列表，返回所有先修条件均已满足的课程（即学生现在有资格选的课）。" +
         "用于：'我修了STAT 107和STAT 200，现在能选什么课'，或 recommender 确定可选课池。" +
         "已修课程本身不会出现在结果中。")
    public String findAvailableCourses(
            @P("已修课程代码列表，如 [\"STAT 107\", \"STAT 200\"]") List<String> completedCourses) throws Exception {
        Set<String> completedSet = completedCourses.stream()
                .map(String::trim)
                .map(String::toUpperCase)
                .collect(Collectors.toSet());

        List<Map<String, Object>> allCourses = jdbc.query(
            "SELECT course_code, role, difficulty, avg_gpa, workload_hrs_per_week, " +
            "       attendance_required, chunk_text " +
            "FROM course_chunks ORDER BY course_code",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("role", rs.getString("role"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                row.put("workload_hrs_per_week", rs.getObject("workload_hrs_per_week"));
                row.put("attendance_required", rs.getObject("attendance_required"));
                row.put("chunk_text", rs.getString("chunk_text"));
                return row;
            }
        );

        List<Map<String, Object>> available = allCourses.stream()
                .filter(c -> !completedSet.contains(normalize(c.get("course_code"))))
                .filter(c -> {
                    List<String> prereqs = extractPrerequisites((String) c.get("chunk_text"));
                    return completedSet.containsAll(prereqs);
                })
                .map(c -> {
                    Map<String, Object> out = new LinkedHashMap<>(c);
                    out.remove("chunk_text");
                    return out;
                })
                .toList();

        return mapper.writeValueAsString(Map.of(
            "completed_courses", completedCourses,
            "available_courses", available,
            "count", available.size()
        ));
    }

    @Tool("查询以某门课为先修课的所有后续课程。用于：用户询问学完某门课之后能选什么" +
         "（如'我学了STAT 107，接下来能选什么课'）。")
    public String findCoursesByPrerequisite(
            @P("已完成的课程代码，如 'STAT 107'") String completedCourseCode) throws Exception {
        List<Map<String, Object>> rows = jdbc.query(
            "SELECT course_code, difficulty, avg_gpa, chunk_text " +
            "FROM course_chunks WHERE chunk_text ILIKE '%Prerequisites:%' || ? || '%' ORDER BY course_code",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("difficulty", rs.getString("difficulty"));
                row.put("avg_gpa", rs.getBigDecimal("avg_gpa"));
                row.put("chunk_text", rs.getString("chunk_text"));
                return row;
            },
            completedCourseCode
        );

        return mapper.writeValueAsString(Map.of(
            "completed_course", completedCourseCode,
            "unlocked_courses", rows,
            "count", rows.size()
        ));
    }

    @Tool("按教授姓名查询其所教课程。用于：用户询问某教授教什么课" +
         "（如'Professor Wang 教什么课'、'Wang 教授的课有哪些'）。返回课程代码和教授全名。")
    public String findCoursesByInstructor(
            @P("教授姓名或姓氏，如 'Wang' 或 'Professor Smith'") String instructorName) throws Exception {
        List<Map<String, Object>> rows = jdbc.query(
            "SELECT DISTINCT course_code, instructor FROM course_sections " +
            "WHERE instructor ILIKE ? ORDER BY course_code",
            (rs, i) -> {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("course_code", rs.getString("course_code"));
                row.put("instructor",  rs.getString("instructor"));
                return row;
            },
            "%" + instructorName + "%"
        );

        return mapper.writeValueAsString(Map.of(
            "instructor_query", instructorName,
            "courses", rows,
            "count", rows.size()
        ));
    }

    private List<String> extractPrerequisites(String chunkText) {
        if (chunkText == null) return List.of();
        int idx = chunkText.indexOf("Prerequisites:");
        if (idx == -1) return List.of();

        String section = chunkText.substring(idx + "Prerequisites:".length());
        int nextNewline = section.indexOf('\n');
        if (nextNewline != -1) section = section.substring(0, nextNewline);

        if (section.isBlank() || section.toLowerCase().contains("none")) return List.of();

        Matcher m = COURSE_CODE_PATTERN.matcher(section);
        List<String> prereqs = new ArrayList<>();
        while (m.find()) prereqs.add(m.group().toUpperCase());
        return prereqs;
    }

    private String normalize(Object code) {
        return code == null ? "" : code.toString().trim().toUpperCase();
    }
}
