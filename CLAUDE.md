# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build & Run Commands

```bash
# Run the application (starts on port 8080)
./mvnw spring-boot:run

# Build skipping tests
./mvnw clean package -DskipTests

# Run all tests
./mvnw test

# Graph skeleton tests (no Spring, no network — fast)
./mvnw test -Dtest=GraphSkeletonTest

# Live LLM routing tests (hits Gemini API, ~15s)
./mvnw test -Dtest=RouterLlmTest

# SimpleTask integration test (hits Gemini API + Supabase DB, slow)
./mvnw test -Dtest=SimpleTaskMockedRouterTest

# SimpleTask LLM test (hits Gemini API + Supabase DB)
./mvnw test -Dtest=SimpleTaskLlmTest

# Spring context test (requires local profile)
./mvnw test -Dtest=CollegeAdvisorApplicationTests

# RAG parser unit tests (no Spring, no network — fast)
./mvnw test -Dtest=StatMdParserTest

# Plan generation LLM test (hits Gemini API, no DB)
./mvnw test -Dtest=BuildSinglePlanLlmTest

# Multi-task plan LLM test (hits Gemini API, no DB)
./mvnw test -Dtest=MultiTaskPlanLlmTest

# Clarify node LLM tests (hits Gemini API)
./mvnw test -Dtest=ClarifyLlmTest
./mvnw test -Dtest=ClarifyNodeLlmTest

# Full sub-agent pipeline test (hits Gemini API + Supabase DB, slow)
./mvnw test -Dtest=RecommenderLlmTest
```

## Architecture

**No REST API.** The system is graph-only — no controllers or HTTP endpoints. Entry points are `Main.main()` (skeleton runner) and `CollegeAdvisorApplication.main()` (Spring Boot, auto-activates `local` profile). Requests are submitted programmatically to the compiled `StateGraph`.

Spring Boot 4.0.5 (Java 17) multi-agent college advising system using **langgraph4j 1.8.13** for graph orchestration and **langchain4j 1.13.1** for all LLM interactions. Gemini 2.5 Flash is the model, configured in `src/main/resources/application-local.properties`.

### Graph (`service/graph/`)

`ParentGraph.java` compiles a `StateGraph<MainState>` with the following public `build()` overloads:

| Overload | Usage |
|----------|-------|
| `build()` | Defaults to `build("simple_task")` |
| `build(GeminiRouterClient, ChatModel, CourseDataTools, CourseSectionTools, GraduationTools, ProfessorRatingTools, SkillTools)` | Production — all nodes real |
| `build(GeminiRouterClient, ChatModel)` | No-DB tests — real router + planning nodes, stub ExecutionSubgraph |
| `build(String forceRoute, ChatModel, CourseDataTools, CourseSectionTools, GraduationTools, ProfessorRatingTools)` | Stub-router tests — real SimpleTaskNode |
| `build(String forceRoute, ChatModel)` | Stub-router tests — real planning nodes, no DB |
| `build(String forceRoute)` | Skeleton tests — all stub nodes |

Every request enters `router`, which calls Gemini to classify intent, then branches:

| Route | Node(s) | When |
|-------|---------|------|
| `clarify` | ClarifyNode → output | Ambiguous input |
| `simple_task` | SimpleTaskNode → output | Simple lookup/calculation |
| `build_single_plan` | SingleTaskNode → execution_subgraph | Single sub-agent task |
| `planner` | MultiTaskNode → execution_subgraph | Multi-task composite |

Error path: any node sets `currentError` in state → `ErrorHandlerNode` → retry or `FatalErrorNode` → END.

### langchain4j AiServices pattern

Every tool-using node builds its own `CollegeAdvisorAgent` proxy via `AiServices.builder()`:

```java
this.agent = AiServices.builder(CollegeAdvisorAgent.class)
        .chatModel(model)
        .tools(courseData, sections, graduation, profRating)
        .systemMessageProvider(id -> SYSTEM_PROMPT)
        .build();
```

`CollegeAdvisorAgent` is a single-method interface: `String chat(@UserMessage String userInput)`. Each node supplies its own `SYSTEM_PROMPT` constant inline (never in files). langchain4j owns the tool-call loop internally.

Nodes using this pattern: `SimpleTaskNode`, `RecommenderNode`. Future nodes (`SchedulerNode`, `CoursePlannerNode`) should follow the same pattern.

### ReactAgent (`service/agent/ReactAgent.java`)

A standalone wrapper around langchain4j `AiServices` kept for reuse. Constructor: `ReactAgent(ChatModel model, Object... tools)` or `ReactAgent(ChatModel model, String additionalPrompt, Object... tools)`. Method: `String run(String userInput)`. Active nodes do not use it — they build `AiServices` directly.

### ExecutionSubgraph (`service/graph/nodes/executionNodes/ExecutionSubgraph`)

A separate compiled subgraph for multi-step planning routes:

```
START → dispatcher → {recommender | scheduler | course_planner}
                           ↓ (all done)              ↓ (more tasks)
                      subgraph_output ←──── dispatcher (loop)
                           ↓
                          END
```

`DispatcherNode` picks the next ready task and writes `currentTaskId`. Each sub-agent node processes the task `goal`, appends a `TaskResult`, then routes back to `dispatcher` or `subgraph_output`. `SchedulerNode` and `CoursePlannerNode` are stubs.

### Tools (`service/tools/`)

Five domain classes with `@Tool` annotations — langchain4j generates schemas automatically:

| Class | Tools | Dependencies |
|-------|-------|-------------|
| `CourseDataTools` | `searchCourses`, `getCourseDetails`, `filterCourses`, `findAvailableCourses`, `findCoursesByPrerequisite`, `findCoursesByInstructor` | `JdbcTemplate` + `GeminiEmbeddingClient` |
| `CourseSectionTools` | `getCourseSections` | `JdbcTemplate` |
| `GraduationTools` | `getGraduationRequirements` | `JdbcTemplate` |
| `ProfessorRatingTools` | `searchRateMyProfessor`, `searchReddit` | `TavilyClient` |
| `SkillTools` | `loadSkill` | `JdbcTemplate` |

`SkillTools` is recommender-exclusive (not given to `SimpleTaskNode`). `TavilyClient` wraps the Tavily search API with hand-rolled HTTP (no langchain4j equivalent at version 1.13.1). `GeminiEmbeddingClient` wraps `GoogleAiEmbeddingModel` from langchain4j.

### Skills (`src/main/resources/skills/`)

Static strategy documents loaded at runtime by `SkillTools.loadSkill()`. Two skills exist: `minimal_graduation` and `grad_school_prep`. Add new skills by dropping a `.md` file and adding a `prefetch` case in `SkillTools`.

### State (`service/graph/state/`)

**`MainState`** extends langgraph4j `AgentState`. Registered channels:

| Field | Channel | Type |
|-------|---------|------|
| `errorContext` | `base` | `ErrorContext` |
| `nodeHistory` | `appender` | `List<String>` |
| `taskContext` | `base` | `TaskContext` |

Dynamic fields (no channel registration): `userInput`, `routeDecision`, `response`, `currentTaskId`.

`TaskContext` is immutable and `Serializable`: wraps `plan` + `result`. Update via `state.taskContext().withPlan(...)` or `.withResult(...)`.

**`SubgraphState`** extends `AgentState` — used exclusively within `ExecutionSubgraph`. Dynamic fields: `userInput`, `currentTaskId`.

`Plan` is `record Plan(List<List<PlanTask>> chains)`. Outer list = parallel chains; within each chain tasks run sequentially. `PlanTask` fields: `id`, `taskType` (`recommender` | `scheduler` | `course_planner`), `goal`, `constraints`. Both implement `Serializable`.

**Important:** Any custom object stored in state must implement `java.io.Serializable`.

### Node contract

Each node implements `NodeAction<MainState>`:
- `apply()` — does work, returns `Map<String, Object>` of state updates; always include `"nodeHistory"` with the node name as its value (e.g. `"nodeHistory", "simple_task"`)
- `route()` — reads state, returns next node name; always check `state.currentError() != null` first

Nodes have two constructors: no-arg for skeleton/test (null agent), full-arg for production.

### Router (`service/graph/client/GeminiRouterClient.java`)

Wraps `GoogleAiGeminiChatModel` (`temperature=0`, `maxOutputTokens=800`). `classify(String userInput)` calls `buildPrompt()` (70-line routing rules) → `model.chat()` → `parseRoute()` (extracts last `category:` token, maps `composite_task` → `planner`). Falls back to `simple_task` on any error.

### Spring wiring

`GeminiConfig` (`@Configuration`) produces: `GeminiRouterClient`, `GeminiEmbeddingClient`, `TavilyClient`, `GoogleAiGeminiChatModel` (temp=0.2), `CourseDataTools`, `CourseSectionTools`, `GraduationTools`, `ProfessorRatingTools`, `SkillTools`, `CompiledGraph<MainState>`. `CollegeAdvisorApplicationTests` requires `@ActiveProfiles("local")`.

Properties in `application-local.properties`:
- `google.ai.gemini.api-key`
- `google.ai.gemini.model-name`
- `google.ai.gemini.embedding-model-name`
- `tavily.api-key`
- `spring.datasource.url/username/password`

**Gotcha:** Non-Spring tests call `.strip()` on the password value; Spring Boot does not. Trailing whitespace on `spring.datasource.password` causes `CollegeAdvisorApplicationTests` to fail with `PSQLException: password authentication failed`.

### Testing pattern

- `GraphSkeletonTest` — no Spring, no network; `build(forceRoute)` with stub nodes. Run first for any new node.
- `SimpleTaskMockedRouterTest` — no Spring; stub router + real `ChatModel` + real DB.
- `SimpleTaskLlmTest` / `RecommenderLlmTest` — no Spring; full production pipeline with real router + real DB.
- `BuildSinglePlanLlmTest` / `MultiTaskPlanLlmTest` — no Spring, no DB; tests plan generation only.
- `CollegeAdvisorApplicationTests` — full Spring context, requires `@ActiveProfiles("local")` and running DB.

### RAG ingestion pipeline (`service/rag/`)

Offline pipeline: `stat.md` → `StatMdParser` → `GeminiEmbeddingClient` → Supabase/pgvector. Two standalone entry points (no Spring):
- `IngestApplication` — upserts `graduation_requirements`, `courses`, `course_sections`
- `RagIngestApplication` — writes `course_chunks` with richer metadata

Run with `./mvnw exec:java -Dexec.mainClass=com.college_advisor.ingest.RagIngestApplication`.

**Note:** `service/rag/` is write-only — retrieval (vector search) is in `CourseDataTools.searchCourses()`.
