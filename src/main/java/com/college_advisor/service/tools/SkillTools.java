package com.college_advisor.service.tools;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSetMetaData;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Skill document loader — RecommenderNode exclusive.
 * Loads strategy markdown from resources/skills/ and appends pre-fetched DB data.
 */
public class SkillTools {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper = new ObjectMapper();

    public SkillTools(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Tool("加载推荐策略 skill 文档（含预取课程数据）。识别到以下场景时调用：\n" +
         "- minimal_graduation [triggers: easy, light workload, low effort, no attendance, online, afternoon, 混毕业, 轻松毕业]\n" +
         "- grad_school_prep [triggers: grad school, PhD, master's, research, doctoral, 考研, 申请研究生]\n" +
         "加载后直接使用文档中的预取数据，不要重复这些检索。")
    public String loadSkill(
            @P("skill 名称：'minimal_graduation' 或 'grad_school_prep'") String skillName) throws Exception {
        String staticContent = loadMarkdown(skillName);
        String prefetched = prefetch(skillName);
        return staticContent + "\n\n" + prefetched;
    }

    private String loadMarkdown(String skillName) throws Exception {
        String path = "skills/" + skillName + ".md";
        try (InputStream in = SkillTools.class.getClassLoader().getResourceAsStream(path)) {
            if (in == null) {
                return "# Skill not found: " + skillName +
                       "\nAvailable: minimal_graduation, grad_school_prep";
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private LinkedHashMap<String, Object> mapRow(java.sql.ResultSet rs) throws java.sql.SQLException {
        LinkedHashMap<String, Object> row = new LinkedHashMap<>();
        ResultSetMetaData meta = rs.getMetaData();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            row.put(meta.getColumnName(i), rs.getObject(i));
        }
        return row;
    }

    private String prefetch(String skillName) throws Exception {
        return switch (skillName) {
            case "grad_school_prep"   -> prefetchGradSchool();
            case "minimal_graduation" -> prefetchMinimalGraduation();
            default -> "## Pre-fetched Data\n(none for this skill)";
        };
    }

    private String prefetchGradSchool() throws Exception {
        List<Map<String, Object>> requiredCore = jdbc.query(
            "SELECT course_code, difficulty, avg_gpa, workload_hrs_per_week " +
            "FROM course_chunks WHERE course_code IN ('STAT 400', 'STAT 410', 'STAT 425', 'STAT 426') " +
            "ORDER BY course_code",
            (rs, i) -> mapRow(rs)
        );
        List<Map<String, Object>> theoryElectives = jdbc.query(
            "SELECT course_code, difficulty, avg_gpa, workload_hrs_per_week " +
            "FROM course_chunks WHERE course_code IN (" +
            "'STAT 431','STAT 433','STAT 448','STAT 447','STAT 429') " +
            "ORDER BY avg_gpa DESC",
            (rs, i) -> mapRow(rs)
        );
        return "## Pre-fetched Data (do NOT re-run these searches)\n\n" +
               "### Required core (theory foundation)\n" +
               mapper.writeValueAsString(requiredCore) + "\n\n" +
               "### Theory-heavy electives (recommended for grad school)\n" +
               mapper.writeValueAsString(theoryElectives);
    }

    private String prefetchMinimalGraduation() throws Exception {
        List<Map<String, Object>> introCourses = jdbc.query(
            "SELECT course_code, difficulty, avg_gpa, workload_hrs_per_week, attendance_required " +
            "FROM course_chunks WHERE course_code IN ('STAT 107', 'STAT 200', 'STAT 212') " +
            "ORDER BY workload_hrs_per_week ASC",
            (rs, i) -> mapRow(rs)
        );
        List<Map<String, Object>> requiredCore = jdbc.query(
            "SELECT course_code, difficulty, avg_gpa, workload_hrs_per_week " +
            "FROM course_chunks WHERE course_code IN ('STAT 400', 'STAT 410', 'STAT 425', 'STAT 426') " +
            "ORDER BY course_code",
            (rs, i) -> mapRow(rs)
        );
        List<Map<String, Object>> electivePool = jdbc.query(
            "SELECT course_code, difficulty, avg_gpa, workload_hrs_per_week, attendance_required " +
            "FROM course_chunks WHERE course_code IN (" +
            "'STAT 385','STAT 424','STAT 427','STAT 428','STAT 429','STAT 430'," +
            "'STAT 431','STAT 432','STAT 433','STAT 434','STAT 437','STAT 440'," +
            "'STAT 443','STAT 447','STAT 448','STAT 480') " +
            "ORDER BY workload_hrs_per_week ASC, avg_gpa DESC",
            (rs, i) -> mapRow(rs)
        );
        return "## Pre-fetched Data (do NOT re-run these searches)\n\n" +
               "### Intro course options (pick 1)\n" +
               mapper.writeValueAsString(introCourses) + "\n\n" +
               "### Required core (unavoidable)\n" +
               mapper.writeValueAsString(requiredCore) + "\n\n" +
               "### Elective pool — choose 4, sorted by workload ASC\n" +
               mapper.writeValueAsString(electivePool);
    }
}
