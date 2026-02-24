# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

NEVER TRY TO MODIFY "git" REPOSITORY!! SUCH AS COMMIT OR REVERT

you can read its history, however

## Project Overview

**beadio_backend** is a Kotlin/Ktor application that automates watching online course videos. It uses Playwright for browser automation and follows a layered architecture (Domain → Infrastructure → Service → API).

**CRITICAL**: `DevDoc.md` is the authoritative source for all design decisions, domain models, architecture layers, and business processes. When reference code conflicts with DevDoc, DevDoc takes precedence.

## Build & Development Commands

**Tech Stack**: Kotlin, Ktor 3.1, Playwright, Koin 4.0, kotlinx.serialization, kotlin-logging

```bash
./gradlew run                              # Run the server (port 8080)
./gradlew test                             # Run all tests
./gradlew test --tests "*SessionStateMachine*"  # Run specific test pattern
./gradlew buildFatJar                      # Create executable JAR
./gradlew buildImage                       # Build Docker image
```

**Requirements**: JVM 21+

## Architecture Layers

The project follows strict layered architecture:

```
api (Ktor routes + DTOs)
  ↓
service (business logic, state machines, logging, screenshots)
  ↓
infrastructure (SessionHost, Authenticator, Fetchers, Persistent)
  ↓
domain (Plan, Course, Video, SupportedSite, Config)
```

**Key Principles**:
- Use `Result<T>` for error handling across layers
- DI via Koin for extensibility
- Service layer owns kotlin-logging + Playwright screenshots on errors
- State machines for observable processes (login steps, video progress)

## Project Structure

The project follows strict layered architecture with clear separation of concerns:

**Domain Layer** (`domain/`): Core business models
- `Plan`, `Course`, `Video` - 3-level nested Map structure (site → course → video)
- `SupportedSite` - Sealed class with factory methods for all infrastructure components (sessionHost, authenticator, courseFetcher, videoFetcher, investigator, videoPlayer); serialized as site name string. Add new `data object` entries here to support new sites.
- `Config` - `browserChannel: String, lastPlanName: String?`; stored at `/data/config.json`
- `InvalidStateException` - Generic state mismatch exception

**Infrastructure Layer** (`infrastructure/`): External integrations
- `session/` - Playwright browser lifecycle management with dedicated dispatchers
- `fetcher/` - Course/video scraping from web pages
- `investigator/` - Video metadata collection (duration/watched progress)
- `player/` - Video playback automation
- `persistent/` - JSON-based file storage for plans/tokens/config
- `browser/` - Platform-aware browser channel detection (Mac/Windows)

**Service Layer** (`service/`): Business logic with state machines
- `session/` - Session creation and management state machines
- `plan/` - Plan creation workflow (fetch courses → select → fetch videos → save)
- `investigation/` - Background video metadata collection
- `execution/` - Automated video playback with progress tracking
- `config/` - Browser channel configuration management

**API Layer** (`api/`): Ktor routes and DTOs
- Per-module sealed response classes (`*GeneralResponse`, `*ExceptionResponse`)
- Routes for session, plan, investigation, execution, and shutdown management

**Utilities** (`util/`): Cross-cutting concerns
- `state/` - AbstractStateMachine, AbstractManagerFactory (manager lifecycle base class), LoggingStateMachine
- `logger/` - Self-describing exceptions with LogLevel enum
- `sessionsCheck/` - Shared session validation logic
- `deformatDuration/` - Duration string parser

## Testing

Contract tests use **Fake implementations** to verify interface contracts. Run specific tests:

```bash
./gradlew test --tests "*SessionStateMachine*"     # Session state machine
./gradlew test --tests "*SessionsManager*"        # Session manager
./gradlew test --tests "*PlanCreationManager*"    # Plan creation
./gradlew test --tests "*InvestigateManager*"      # Investigation
./gradlew test --tests "*ExecuteManager*"         # Execution
./gradlew test --tests "*SessionRoutes*"          # Session API routes
./gradlew test --tests "*PlanRoutes*"             # Plan API routes
```

## API Layer Design

Per-module sealed class pattern for DTOs:

```
GeneralResponse<T>                    # Base: message + data
  └─ ExceptionResponse<T>             # Adds exceptionType

Per module (Session, Plan, Investigation, Execution, Break):
  {Module}GeneralResponse             # Sealed: module-specific states
  {Module}ExceptionResponse           # Maps module exceptions → DTO
  {Module}ExceptionType               # Enum implements ExceptionType
```

Key patterns:
- Each module has its own `*GeneralResponse` sealed class and `*ExceptionResponse`
- Use `from()` companion factory methods to convert domain objects → DTOs
- All responses share consistent `message` field

## Exception & Logging System

**Sealed exception hierarchies** with self-describing log levels:

```
CustomException (abstract)                # message + logLevel + displayName
  ├─ SessionCreatingException (sealed)    # Infrastructure: auth/token errors
  │   ├─ AuthenticationFailedException       (INFO)
  │   ├─ LoginCanceledException              (WARN)
  │   ├─ LoginTimeoutException               (WARN)
  │   ├─ TokenNotFoundException              (DEBUG)
  │   └─ TokenReadException                  (WARN)
  ├─ SessionRunningException (sealed)     # Infrastructure: runtime errors
  ├─ FetcherException (sealed)            # Infrastructure: scraping errors
  │   ├─ CourseFetchFailedException          (WARN)
  │   └─ VideoFetchFailedException           (WARN)
  ├─ InvestigatorException (sealed)       # Infrastructure: investigation errors
  ├─ PlaybackException (sealed)           # Infrastructure: video playback errors
  ├─ SessionManagerException (sealed)     # Service: session CRUD errors
  │   ├─ SessionAlreadyExistsException       (WARN)
  │   ├─ SessionNotFoundException            (DEBUG)
  │   └─ SessionNotReadyException            (DEBUG)
  ├─ SitePlanCreationException (sealed)   # Service: single-site plan creation errors
  │   └─ IndexOutOfBoundsException           (DEBUG)
  ├─ PlanCreationException (sealed)       # Service: multi-site plan creation errors
  │   ├─ PlanSaveFailedException             (WARN)
  │   ├─ ManagerAlreadyExistsException       (DEBUG)
  │   └─ ManagerNotFoundException            (DEBUG)
  ├─ InvestigationException (sealed)     # Service: investigation manager errors
  │   ├─ AllVideosCollectedException         (DEBUG)
  │   ├─ ManagerAlreadyExistsException       (DEBUG)
  │   ├─ ManagerNotFoundException            (DEBUG)
  │   └─ PlanSaveFailedException             (ERROR)
  ├─ ExecutionException (sealed)         # Service: execution manager errors
  │   ├─ AllVideosFinishedException          (DEBUG)
  │   ├─ ManagerAlreadyExistsException       (DEBUG)
  │   ├─ ManagerNotFoundException            (DEBUG)
  │   └─ PlanSaveFailedException             (ERROR)
  ├─ ConfigException (sealed)            # Service: config errors
  │   ├─ InvalidBrowserChannelException      (WARN)
  │   └─ ConfigSaveFailedException           (WARN)
  ├─ PlanNotFoundException               # Service: plan file not found (DEBUG)
  ├─ SessionsNotReadyException            # Util: shared sessions validation (DEBUG)
  ├─ InvalidStateException                # Domain: generic state mismatch
  └─ UnsupportedSiteException             # API: route parameter validation (DEBUG)
```

**Key patterns**:
- Each `CustomException` declares its own `logLevel` — the exception itself knows its severity
- `KLogger.log(e: CustomException)` extension routes to the correct log method based on `logLevel`; only ERROR includes stack trace
- `displayName` provides user-facing Chinese text (used by API DTOs and `SessionState.Failed`)
- Per-layer sealed class: infrastructure exceptions vs service exceptions are separate hierarchies
- Using `Exception` instead of `Error`, unify style

**`displayName` flow across layers**:
```
Infrastructure Exception.displayName → *State.Failed.displayName → *GeneralResponse.from() → API
Service *ManagerException.displayName → *ExceptionResponse.from() → API
UnsupportedSiteException.displayName → UnsupportedSiteResponse.from() → API
```

**State machine error handling pattern**:
- `transitionTo()` automatically logs errors based on `CustomException.logLevel`
- `AbstractStateMachine<S>` provides `requireState<T>()`, `getOrTransitionFailed()`, and `runOrTransitionFailed()` to eliminate repetitive boilerplate
- State/FailedState marker interfaces in `util.state` for consistent state definitions

## State Machine Infrastructure

`AbstractStateMachine<S : State>` in `util/state/` provides:
- `transitionTo(newState)` - logs transition, handles Failed states
- `requireState<T>()` - type-safe state validation returning `Result<T>`
- `getOrTransitionFailed()` / `runOrTransitionFailed()` - eliminates repetitive error handling

`AbstractManagerFactory<M, S>` in `util/state/` provides shared `getManager()`, `getState()`, and `close()` for all manager factory implementations.

`LoggingStateMachine` wraps state transitions with structured logging.

Marker interfaces:
- `State` — requires `displayName: String`
- `FailedState` — extends State, requires `exception: Throwable`

`InvalidStateException` (domain layer) — generic state mismatch exception

## Domain Model Details

**Config Fields**:
- `browserChannel: String` - installed browser channel to use (e.g., `"chrome"`, `"msedge"`)
- `lastPlanName: String?` - most recently used plan name

**Plan Structure** (3-level nested Map-based indexing):
```
Plan
 └─ sites: Map<String, Map<String, Course>>    // site name → course map
     └─ Course
         └─ videos: Map<String, Video>          // video name → Video
```

**Video Fields**:
- `finished: Boolean` - completion status (site-specific, e.g., 95% may count as done)
- `duration: Int?` - total duration in seconds (from background investigation)
- `watched: Int?` - watched duration in seconds (from background investigation)

## Concurrency Model

**CRITICAL**: Playwright is thread-unsafe. Each `SessionHost` must:
- Own a dedicated Playwright instance
- Expose a `CoroutineDispatcher` (single-threaded) for all Playwright operations
- Parallel execution across sites = multiple Playwright instances
- Sequential execution within a site on its dedicated dispatcher

## Reference Code

`reference/` contains old code with **poor practices**. Use interfaces as reference, but implement with best practices. When DevDoc logic conflicts with reference code, follow DevDoc.

## Data Persistence

All persistent data stored in `/data` directory as JSON:
- Plans: `/data/plans/{planName}.json`
- Tokens: `/data/tokens/{siteName}.json` (storage state from Playwright)
- Config: `/data/config.json`

Use `JsonPersistent<T>` with pretty-print enabled.

## Frontend API Reference

Base URL: `http://localhost:8080`

All responses are JSON. Sealed class responses include a `type` discriminator field (kotlinx.serialization default).

### Typical Workflow

```
0. GET /config/browsers               → 获取已安装的浏览器渠道列表
0. PUT /config                        → 设置要使用的浏览器渠道
1. GET /sites                         → 获取支持的站点列表
2. POST /sessions/{siteName}          → 为每个站点创建会话
3. GET /sessions/{siteName}           → 轮询等待 Ready（会弹出浏览器让用户登录）
4. POST /plans/new                    → 创建计划（传入站点列表）
5. POST /plans/new/courses            → 开始收集课程
6. GET /plans/new                     → 轮询等待 AwaitingCourseSelection（data 包含课程列表）
7. POST /plans/new/videos             → 用户选择课程后，收集视频
8. GET /plans/new                     → 轮询等待 AwaitingPlanSave
9. PUT /plans/new                     → 保存计划
10. POST /investigation               → 启动视频信息收集（duration/watched）
11. GET /investigation                → 轮询等待 Completed
12. POST /execution                   → 启动视频播放
13. GET /execution                    → 轮询监控播放进度
14. POST /break                       → 关闭服务（优雅释放所有资源）
```

---

### 0. Config API

#### `GET /config/browsers`
返回当前平台已安装的浏览器渠道列表（用于填写 `browserChannel`）。

**Response** `200`:
```json
["chrome", "msedge"]
```

#### `GET /config`
返回当前配置。

**Response** `200` — Config:
```json
{ "browserChannel": "chrome", "lastPlanName": "my-plan" }
```

#### `PUT /config`
更新配置。`lastPlanName` 可省略（默认 null）。

**Request Body** — Config:
```json
{ "browserChannel": "chrome" }
```

**Response** `200` — 更新后的 Config

**错误响应** — ConfigExceptionResponse:

| HTTP 状态码 | exceptionType | 含义 |
|---|---|---|
| 400 | `INVALID_BROWSER_CHANNEL` | 指定渠道未安装 |
| 500 | `CONFIG_SAVE_FAILED` | 保存配置失败 |

---

### 1. Sites API

#### `GET /sites`
返回支持的站点名称列表。

**Response** `200`:
```json
["liru"]
```

---

### 2. Sessions API

#### `POST /sessions/{siteName}`
创建浏览器会话。会自动尝试加载已保存的 token，失败则弹出浏览器窗口让用户登录。

**Response** `200` — SessionGeneralResponse:
```json
{ "type": "api.SessionGeneralResponse.Processing", "message": "空闲" }
```

#### `GET /sessions/{siteName}`
获取会话当前状态。需要轮询此接口等待会话就绪。

**Response** `200` — SessionGeneralResponse (三种状态):
```
// 就绪
{ "type": "api.SessionGeneralResponse.Ready", "message": "会话就绪" }
// 处理中（Idle / CheckingToken / Authenticating 等）
{ "type": "api.SessionGeneralResponse.Processing", "message": "正在检查Token" }
// 失败
{ "type": "api.SessionGeneralResponse.Failed", "message": "登录超时" }
```

#### `POST /sessions/{siteName}/retry`
重试失败的会话。

**Response** `200` — SessionGeneralResponse

#### `DELETE /sessions`
关闭所有会话（释放所有浏览器实例）。

**Response** `200`

**错误响应** — SessionExceptionResponse:

| HTTP 状态码 | exceptionType | 含义 |
|---|---|---|
| 400 | `UNSUPPORTED_SITE` | siteName 不支持 |
| 409 | `SESSION_ALREADY_EXISTS` | 该站点会话已存在 |
| 404 | `SESSION_NOT_FOUND` | 该站点会话不存在 |
| 409 | `SESSION_NOT_READY` | 会话尚未就绪 |

```json
{ "message": "该站点会话已存在", "exceptionType": "SESSION_ALREADY_EXISTS" }
```

---

### 3. Plan Creation API

#### `POST /plans/new`
创建计划管理器。

**Request Body** — CreatePlanRequest:
```json
{ "sites": ["liru"] }
```

**Response** `200` — PlanGeneralResponse

#### `POST /plans/new/courses`
开始收集所有站点的课程列表。

**Response** `200` — PlanGeneralResponse

#### `GET /plans/new`
获取计划创建状态。轮询此接口。

**Response** `200` — PlanGeneralResponse (多种状态):
```
// 处理中（Idle / FetchingCourses / FetchingVideos / AwaitingPlanSave）
{ "type": "api.PlanGeneralResponse.Processing", "message": "正在收集课程 (1/2)" }

// 等待课程选择 — data 为 Map<siteName, List<FetchedCourse>>
{
  "type": "api.PlanGeneralResponse.Ready",
  "message": "等待课程选择",
  "data": {
    "liru": [
      { "name": "课程A", "url": "https://..." },
      { "name": "课程B", "url": "https://..." }
    ]
  }
}

// 完成 — data 为 planName
{
  "type": "api.PlanGeneralResponse.Ready",
  "message": "已完成",
  "data": "my-plan"
}

// 失败
{ "type": "api.PlanGeneralResponse.Failed", "message": "课程收集失败" }
```

#### `POST /plans/new/videos`
用户选择课程后，收集选中课程的视频。selection 的 key 是站点名，value 是课程索引列表（对应 courses 数组下标）。

**Request Body** — FetchVideosRequest:
```json
{ "selection": { "liru": [0, 2] } }
```

**Response** `200` — PlanGeneralResponse

#### `PUT /plans/new`
保存计划到本地文件。

**Request Body** — SavePlanRequest:
```json
{ "planName": "my-plan" }
```

**Response** `200` — PlanGeneralResponse

#### `DELETE /plans/new`
关闭计划创建管理器。

**Response** `200`

**错误响应** — PlanExceptionResponse:

| HTTP 状态码 | exceptionType | 含义 |
|---|---|---|
| 400 | `UNSUPPORTED_SITE` | 站点不支持 |
| 400 | `INDEX_OUT_OF_BOUNDS` | 课程索引越界 |
| 409 | `MANAGER_ALREADY_EXISTS` | 计划管理器已存在 |
| 404 | `MANAGER_NOT_FOUND` | 计划管理器不存在 |
| 409 | `SESSIONS_NOT_READY` | 会话未就绪（data 含未就绪站点列表） |
| 409 | `INVALID_STATE` | 当前状态不允许此操作 |
| 500 | `PLAN_SAVE_FAILED` | 保存失败 |
| 500 | `COURSE_FETCH_FAILED` | 课程收集失败 |
| 500 | `VIDEO_FETCH_FAILED` | 视频收集失败 |

```json
{ "message": "会话未就绪", "exceptionType": "SESSIONS_NOT_READY", "data": ["liru"] }
```

---

### 4. Plans Management API

#### `GET /plans`
获取所有已保存的计划名称。

**Response** `200`:
```json
["my-plan", "plan-2"]
```

#### `DELETE /plans`
删除指定计划。

**Request Body** — DeletePlanRequest:
```json
{ "planName": "my-plan" }
```

**Response** `200` 或 `404`（PLAN_NOT_FOUND）

---

### 5. Investigation API

收集视频元数据（duration / watched），更新 Plan 中的视频信息。

#### `POST /investigation`
创建并自动启动调查。

**Request Body** — CreateInvestigationRequest:
```json
{ "planName": "my-plan" }
```

**Response** `200` — InvestigationGeneralResponse

#### `GET /investigation`
获取调查状态。轮询此接口。

**Response** `200` — InvestigationGeneralResponse:
```
// 处理中
{ "type": "api.InvestigationGeneralResponse.Processing", "message": "正在收集视频信息 (3/10)" }
// 完成
{ "type": "api.InvestigationGeneralResponse.Ready", "message": "收集完成" }
// 失败
{ "type": "api.InvestigationGeneralResponse.Failed", "message": "..." }
```

#### `DELETE /investigation`
关闭调查管理器。

**Response** `200`

**错误响应** — InvestigationExceptionResponse:

| HTTP 状态码 | exceptionType | 含义 |
|---|---|---|
| 409 | `ALL_VIDEOS_COLLECTED` | 所有视频已收集完毕 |
| 409 | `MANAGER_ALREADY_EXISTS` | 调查管理器已存在 |
| 404 | `MANAGER_NOT_FOUND` | 调查管理器不存在 |
| 500 | `PLAN_SAVE_FAILED` | 计划保存失败 |
| 409 | `INVALID_STATE` | 状态不匹配 |
| 409 | `SESSIONS_NOT_READY` | 会话未就绪 |
| 404 | `PLAN_NOT_FOUND` | 计划不存在 |

---

### 6. Execution API

自动播放视频，跟踪播放进度。

#### `POST /execution`
创建并自动启动播放。

**Request Body** — CreateExecutionRequest:
```json
{ "planName": "my-plan" }
```

**Response** `200` — ExecutionGeneralResponse

#### `GET /execution`
获取播放状态。轮询此接口监控进度。

**Response** `200` — ExecutionGeneralResponse (Processing/Ready/Failed)

#### `DELETE /execution`
关闭播放管理器。

**Response** `200`

---

### 7. Shutdown API

优雅关闭服务，释放所有资源。

#### `POST /break`
关闭所有会话、Manager 工厂，并退出进程。

**Response** `200` — BreakGeneralResponse:
```json
{ "type": "api.BreakGeneralResponse.Success", "message": "服务已关闭" }
```

---

### 通用响应格式

**成功响应** — GeneralResponse 基础结构:
```typescript
interface GeneralResponse<T> {
  type: string       // kotlinx.serialization sealed class 判别字段
  message: string    // 中文状态描述
  data?: T           // 可选附加数据
}
```

**错误响应** — ExceptionResponse 基础结构:
```typescript
interface ExceptionResponse<T> extends GeneralResponse<T> {
  exceptionType: string   // 枚举值，标识错误类型
}
```

**轮询建议**: 对于 Processing 状态，建议每 1-2 秒轮询一次 GET 接口。