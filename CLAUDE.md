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

# Spring context test (requires local profile)
./mvnw test -Dtest=CollegeAdvisorApplicationTests

# RAG parser unit tests (no Spring, no network — fast)
./mvnw test -Dtest=StatMdParserTest
```

## Architecture

Spring Boot 4.0.5 (Java 17) multi-agent college advising system using **langgraph4j 1.8.13** for graph orchestration. Gemini 2.5 Flash is the LLM model, configured in `src/main/resources/application-local.properties`.

### Graph (`service/graph/`)

`ParentGraph.java` compiles a `StateGraph<MainState>` with three `build()` overloads:
- `build()` — defaults to `build("react_agent")`, used by `Main.java` skeleton runner
- `build(GeminiRouterClient)` — production (LLM routing)
- `build(String forceRoute)` — testing (forced stub routing, no network)

`Main.java` is a standalone (non-Spring) skeleton runner that invokes `ParentGraph.build()` directly — useful for quick local path validation without starting the full server.

Every request enters `router`, which calls Gemini to classify intent, then branches:

| Route | Node(s) | When |
|-------|---------|------|
| `clarify` | ClarifyNode → output | Ambiguous input |
| `react_agent` | ReactAgentNode ⇄ ReactToolsNode | Simple lookup/calculation |
| `build_single_plan` | BuildSinglePlanNode → execution_subgraph | Single sub-agent task |
| `planner` | PlannerNode → execution_subgraph | Multi-task composite |

Error path: any node sets `currentError` in state → routed to `ErrorHandlerNode` → retry (back to source node) or `FatalErrorNode` → END.

Nodes are grouped by responsibility under `service/graph/nodes/`:
- `routerNode/` — RouterNode (implemented)
- `error/` — ErrorHandlerNode, FatalErrorNode (implemented)
- `executionNodes/ReactNode/` — ReactAgentNode, ReactToolsNode (stubs)
- `executionNodes/ClarifyNode/` — ClarifyNode (stub)
- `executionNodes/PlanNode/` — BuildSinglePlanNode, PlannerNode, ExecutionSubgraphNode (stubs)
- `OutputNode.java` — at nodes root

### State (`service/graph/state/ErrorState/`)

`MainState` extends langgraph4j `AgentState`. Fields registered in SCHEMA (channel semantics):

| Field | Channel | Type | Notes |
|-------|---------|------|-------|
| `errorContext` | `base` | `ErrorContext` | All error state wrapped in one object |
| `nodeHistory` | `appender` | `List<String>` | Each node appends its name on execution |

Dynamic fields (written by nodes, no channel registration): `userInput`, `routeDecision`, `response`, `executionStatus`, `plan`.

**Important:** Any custom object stored in state must implement `java.io.Serializable` — langgraph4j serializes state internally.

`ErrorContext` (record) contains:
- `currentError: ErrorInfo` — which node failed, error type/message, whether retryable
- `nodeRetries: Map<String, Integer>` — per-node retry count (limit: `MAX_RETRIES = 3`)
- `errorDecision: String` — routing decision written by ErrorHandlerNode

### Node contract

Each node implements `NodeAction<MainState>`:
- `apply()` — does work, returns `Map<String, Object>` of state updates (include `"nodeHistory", "node_name"` in every node)
- `route()` — reads state, returns next node name; always check `state.currentError() != null` first

`response` is the single output field — nodes write their user-facing reply here. `OutputNode` reads `state.response()` and delivers it to the caller.

### Router (only fully-implemented node)

`RouterNode` has dual-mode construction:
- `RouterNode(String fixedRoute)` — stub, used by tests
- `RouterNode(GeminiRouterClient)` — production, calls Gemini with `temperature=0`, `thinkingBudget=0`, `maxOutputTokens=50`

`GeminiRouterClient.classify()` returns one of: `clarify`, `react_agent`, `build_single_plan`, `planner`. Falls back to `react_agent` silently on any API error.

### Spring wiring

`GeminiConfig` (`@Configuration`) reads `google.ai.gemini.api-key` and `google.ai.gemini.model-name`, produces `GeminiRouterClient` and `CompiledGraph<MainState>` beans. `CollegeAdvisorApplicationTests` requires `@ActiveProfiles("local")` to load the API key.

The project depends on both `spring-boot-starter-webflux` and `spring-boot-starter-webmvc` (dual reactive + traditional stack). PostgreSQL driver is on the runtime classpath — a running Postgres instance is required for production but not for skeleton/LLM tests.

### RAG ingestion pipeline (`service/rag/`)

Offline pipeline that parses a course catalog markdown file and stores vector embeddings in PostgreSQL for retrieval.

**Flow:** `stat.md` → `StatMdParser` → `CatalogIngestionService` → `GeminiEmbeddingClient` → Supabase/pgvector

- `StatMdParser` — parses `src/main/resources/stat.md` into `ParsedCatalog` (graduation requirements + `List<CourseDraft>`). Each `CourseDraft` contains metadata and a `List<CourseSectionDraft>` (sections with CRN, meeting times, instructor, GPA/difficulty stats).
- `GeminiEmbeddingClient` — calls Gemini `embedContent` API (model: `gemini-embedding-001`), returns `float[]` for pgvector storage.
- `CatalogIngestionService` — orchestrates parsing + embedding + JDBC upsert into three tables: `graduation_requirements`, `courses` (with vector column), `course_sections`.

Run with the `ingest` Spring profile: `./mvnw spring-boot:run -Dspring-boot.run.profiles=ingest`

`StatMdParserTest` — pure unit test, no Spring, no network. Run with:
```bash
./mvnw test -Dtest=StatMdParserTest
```

### Testing pattern

`GraphSkeletonTest` — no Spring, no network. Calls `ParentGraph.build(forceRoute)` directly. All new node logic should be testable this way first. `Nodes/router/RouterLlmTest` — instantiates `GeminiRouterClient` directly from properties, tests only classification logic (hits live Gemini API).
