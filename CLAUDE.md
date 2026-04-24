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

# SimpleTask LLM test (hits Gemini API, no DB)
./mvnw test -Dtest=SimpleTaskLlmTest

# Spring context test (requires local profile)
./mvnw test -Dtest=CollegeAdvisorApplicationTests

# RAG parser unit tests (no Spring, no network — fast)
./mvnw test -Dtest=StatMdParserTest

# Plan generation LLM test (hits Gemini API, no DB)
./mvnw test -Dtest=BuildSinglePlanLlmTest

# Clarify node LLM tests (hits Gemini API)
./mvnw test -Dtest=ClarifyLlmTest
./mvnw test -Dtest=ClarifyNodeLlmTest
```

## Architecture

Spring Boot 4.0.5 (Java 17) multi-agent college advising system using **langgraph4j 1.8.13** for graph orchestration. Gemini 2.5 Flash is the LLM model, configured in `src/main/resources/application-local.properties`.

### Graph (`service/graph/`)

`ParentGraph.java` compiles a `StateGraph<MainState>` with five `build()` overloads:

| Overload | Usage |
|----------|-------|
| `build()` | defaults to `build("simple_task")` |
| `build(GeminiRouterClient, GeminiAgentClient, ToolRegistry)` | production — LLM routing + full ReAct |
| `build(GeminiRouterClient, GeminiAgentClient)` | plan-only — real LLM routing + plan generation (SingleTaskNode/MultiTaskNode), stub ExecutionSubgraph (no DB needed) |
| `build(String forceRoute, GeminiAgentClient, ToolRegistry)` | integration testing — stub router, real ReAct |
| `build(String forceRoute)` | skeleton testing — stub router, stub nodes |
| `build(GeminiRouterClient)` | **@Deprecated** — stub nodes |

Every request enters `router`, which calls Gemini to classify intent, then branches:

| Route | Node(s) | When |
|-------|---------|------|
| `clarify` | ClarifyNode → output | Ambiguous input |
| `simple_task` | SimpleTaskNode → output | Simple lookup/calculation |
| `build_single_plan` | BuildSinglePlanNode → execution_subgraph | Single sub-agent task |
| `planner` | PlannerNode → execution_subgraph | Multi-task composite |

Error path: any node sets `currentError` in state → `ErrorHandlerNode` → retry (back to source node) or `FatalErrorNode` → END.

Nodes are grouped by responsibility under `service/graph/nodes/`:
- `routerNode/` — RouterNode (implemented)
- `error/` — ErrorHandlerNode, FatalErrorNode (implemented)
- `executionNodes/SimpleTaskNode/` — SimpleTaskNode (implemented; thin wrapper around ReactAgent)
- `executionNodes/ClarifyNode/` — ClarifyNode (implemented)
- `executionNodes/PlanNode/` — SingleTaskNode, MultiTaskNode (implemented), ExecutionSubgraphNode (implemented; delegates to ExecutionSubgraph)
- `executionNodes/SubAgentNodes/` — DispatcherNode (implemented), RecommenderNode, SchedulerNode, CoursePlannerNode (implemented with ReactAgent), SubgraphOutputNode (stub)
- `executionNodes/SubAgentNodes/error/` — SubgraphErrorHandlerNode (mirrors ErrorHandlerNode but operates on SubgraphState; MAX_RETRIES = 3)
- `executionNodes/ExecutionSubgraph.java` — compiles the sub-agent subgraph
- `OutputNode.java` — at nodes root

### ReAct Agent (`service/agent/`)

`ReactAgent` is a standalone service that manages the full ReAct loop internally. Conversation history is kept as local variables — no state spillover. `SimpleTaskNode` is a thin wrapper that calls `reactAgent.run(userInput, tools, systemPrompt)` and writes the result to `response`.

`MAX_TOOL_CALLS = 8` per invocation; exceeding it returns a graceful fallback. The loop: chat → if text response → return; else execute all function_calls → append tool results → repeat.

`ConversationMessage` and `Part` live in `service/agent/` (not in state). `Part` is a record with `type` (`text`, `thought`, `function_call`, `function_response`), `name`, and `content`. `PromptLoader` loads system prompts from classpath resources.

### ExecutionSubgraph (`service/graph/nodes/executionNodes/ExecutionSubgraph`)

A separate compiled subgraph for multi-step planning routes. Wiring forms a dispatch loop:

```
START → dispatcher → {recommender | scheduler | course_planner}
                           ↓ (all tasks done)          ↓ (more tasks remain)
                      subgraph_output ←──────── dispatcher (loop)
                           ↓
                          END
```

`DispatcherNode.apply()` picks the next ready task and writes it to `currentTaskId`. Each sub-agent node runs `ReactAgent` on the task's `goal`, appends a `TaskResult` to `taskResults`, then routes back to `dispatcher` if tasks remain or to `subgraph_output` when done. `ExecutionSubgraphNode` invokes the subgraph with `{userInput, plan}` as initial state.

**Note:** `SubgraphErrorHandlerNode` exists under `SubAgentNodes/error/` and mirrors `ErrorHandlerNode` for `SubgraphState`, but is not yet wired into `ExecutionSubgraph`. Similarly, `ExecutionSubgraphNode.apply()` does not yet read `response` from the subgraph result — the `taskContext` result field is written as empty string (TODO: populated by SubgraphOutputNode).

### Tools (`service/tools/`)

`ToolRegistry.Tool` is a nested interface with four methods: `name()`, `description()`, `parametersSchema()`, `execute(Map<String,Object>)`. All tools implement it directly in the `service/tools/` package (no `impl/` sub-package).

Six tools registered in `ToolRegistry`:

| Tool | Function |
|------|---------|
| `SearchCoursesTool` | Semantic vector search via pgvector on `course_chunks` |
| `GetCourseDetailsTool` | Lookup by course code from `course_chunks` |
| `FilterCoursesTool` | Filter by difficulty / avg_gpa |
| `FindCoursesByPrerequisiteTool` | Filter by prerequisite relationships |
| `GetCourseSectionsTool` | Get section details (CRN, time, instructor) |
| `GetGraduationRequirementsTool` | Retrieve graduation requirement text |

`SearchCoursesTool` calls `GeminiEmbeddingClient.embedText()` to convert the query to a vector, then queries with `embedding <=> ?::vector`.

### State (`service/graph/state/`)

**`MainState`** extends langgraph4j `AgentState`. Fields registered in SCHEMA:

| Field | Channel | Type |
|-------|---------|------|
| `errorContext` | `base` | `ErrorContext` |
| `nodeHistory` | `appender` | `List<String>` |
| `taskContext` | `base` | `TaskContext` |

Dynamic fields (written by nodes, no channel registration): `userInput`, `routeDecision`, `response`, `currentTaskId`.

`TaskContext` is an immutable `Serializable` class wrapping `plan` + `result`. Nodes update it via `state.taskContext().withPlan(...)` or `.withResult(...)` and write back `"taskContext"`. `plan()` on `MainState` is a convenience accessor through `taskContext().plan()`.

**`SubgraphState`** extends `AgentState` and is used exclusively within `ExecutionSubgraph`. SCHEMA:

| Field | Channel | Type |
|-------|---------|------|
| `plan` | `base` | `Plan` |
| `taskResults` | `base` | `List<List<TaskResult>>` |
| `errorContext` | `base` | `ErrorContext` |
| `nodeHistory` | `appender` | `List<String>` |

Dynamic fields: `userInput`, `currentTaskId`.

`TaskResult` is `record TaskResult(String taskId, String result) implements Serializable`.

`Plan` is a record `Plan(List<List<PlanTask>> chains)` with a `Plan.fromJson(String, ObjectMapper)` helper that strips markdown fences. The outer list is parallel chains; within each chain tasks run sequentially. `PlanTask` is a record with fields: `id`, `taskType` (`recommender` | `scheduler` | `course_planner`), `goal`, `constraints` (List). Both implement `Serializable`.

**Important:** Any custom object stored in state must implement `java.io.Serializable`.

`ErrorContext` contains:
- `currentError: ErrorInfo` — which node failed, error type/message, retryable flag
- `nodeRetries: Map<String, Integer>` — per-node retry count (limit: `MAX_RETRIES = 3`)
- `errorDecision: String` — routing decision written by ErrorHandlerNode

### Node contract

Each node implements `NodeAction<MainState>`:
- `apply()` — does work, returns `Map<String, Object>` of state updates; always include `"nodeHistory", "node_name"`
- `route()` — reads state, returns next node name; always check `state.currentError() != null` first

Nodes with dual constructors: no-arg for skeleton/test (null clients), full-arg for production.

### Router

`RouterNode` dual-mode:
- `RouterNode(String fixedRoute)` — stub, used by tests
- `RouterNode(GeminiRouterClient)` — production, calls Gemini with `temperature=0`, `thinkingBudget=0`, `maxOutputTokens=50`

Returns one of: `clarify`, `simple_task`, `build_single_plan`, `planner`. The model reasons through 4 steps (clarify → composite_task → build_single_plan → simple_task) and outputs `Category: <value>` on the last line; `parseRoute` extracts the last `category:` occurrence. `composite_task` is mapped to the graph node name `planner`. Falls back to `simple_task` silently on any API error.

### Spring wiring

`GeminiConfig` (`@Configuration`) produces beans: `GeminiRouterClient`, `GeminiAgentClient`, `GeminiEmbeddingClient`, `ToolRegistry`, and `CompiledGraph<MainState>`. `GeminiAgentClient` receives `api-key` and `model-name` via `@Value`; `ToolRegistry` receives `JdbcTemplate` and `GeminiEmbeddingClient` as constructor args. `CollegeAdvisorApplicationTests` requires `@ActiveProfiles("local")`.

Properties read from `application-local.properties`:
- `google.ai.gemini.api-key`
- `google.ai.gemini.model-name`
- `google.ai.gemini.embedding-model-name`
- `spring.datasource.url/username/password`

**Gotcha:** Non-Spring tests call `.strip()` on the password value; Spring Boot does not. Trailing whitespace on `spring.datasource.password` causes `CollegeAdvisorApplicationTests` to fail with `PSQLException: password authentication failed` while the non-Spring react tests still pass.

Both `spring-boot-starter-webflux` and `spring-boot-starter-webmvc` are on the classpath. PostgreSQL is required for production and integration tests but not skeleton/LLM-only tests.

### RAG ingestion pipeline (`service/rag/`)

Offline pipeline: `stat.md` → `StatMdParser` → `GeminiEmbeddingClient` → Supabase/pgvector.

- `StatMdParser` — parses `src/main/resources/stat.md` into `ParsedCatalog` (graduation requirements + `List<CourseDraft>` with sections).
- `GeminiEmbeddingClient` — calls `embedContent` API (model: `gemini-embedding-001`, 768 dimensions).

Two standalone ingest entry points (no Spring — read `application-ingest.properties` directly):
- `IngestApplication` — upserts into `graduation_requirements`, `courses` (vector column), `course_sections`
- `RagIngestApplication` — writes to `course_chunks` with richer metadata (`role`, `difficulty`, `avg_gpa`, `workload_hrs_per_week`, `attendance_required`)

Run with `./mvnw exec:java -Dexec.mainClass=com.college_advisor.ingest.RagIngestApplication`.

**Note:** `service/rag/` is write-only — retrieval (vector search for tool calls) is implemented via `SearchCoursesTool` directly in the tools layer.

### Testing pattern

- `GraphSkeletonTest` — no Spring, no network; calls `ParentGraph.build(forceRoute)` with stub nodes. Use this first for any new node logic.
- `SimpleTaskMockedRouterTest` — no Spring; uses `ParentGraph.build(forceRoute, agentClient, toolRegistry)` with real Gemini + real Supabase DB. Tests the full ReAct tool loop via SimpleTaskNode.
- `SimpleTaskLlmTest` — no Spring; uses `ParentGraph.build(routerClient, agentClient, toolRegistry)` with real Gemini router + real Supabase DB. Full pipeline, no stub.
- `RouterLlmTest` — no Spring; instantiates `GeminiRouterClient` from properties, tests only classification.
- `BuildSinglePlanLlmTest` — no Spring, no DB; uses `ParentGraph.build(routerClient, agentClient)` to test SingleTaskNode plan generation.
- `ClarifyLlmTest` / `ClarifyNodeLlmTest` — no Spring; tests ClarifyNode LLM behavior directly.
- `CollegeAdvisorApplicationTests` — full Spring context, requires `@ActiveProfiles("local")` and a running DB.
