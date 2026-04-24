# Skill: Minimal Graduation

## Triggers
easy, light workload, low effort, no attendance, online, afternoon, 混毕业, 轻松毕业, minimal, stress-free, chill semester

## Goal
Help student graduate with minimum friction. Satisfy all degree requirements using the
lowest-effort path — least workload, fewest attendance obligations, highest GPA courses.

## Strategy
- Required core (STAT 400, 410, 425, 426) cannot be avoided — acknowledge this to student
- For the intro requirement (choose 1), recommend the easiest option based on pre-fetched comparison
- For electives (choose 4), optimize for: workload ASC → attendance_required=false → avg_gpa DESC
- If student mentions time preference (afternoon, no early morning), call get_course_sections with after_hour/before_hour
- If student mentions topic interest, filter elective pool by that topic only if workload is still acceptable
