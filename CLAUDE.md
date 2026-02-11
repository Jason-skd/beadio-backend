# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

NEVER TRY TO MODIFY "git" REPOSITORY!! SUCH AS COMMIT OR REVERT

you can read its history, however

## Project Overview

**beadio_backend** is a Kotlin/Ktor application that automates watching online course videos. It uses Playwright for browser automation and follows a layered architecture (Domain → Infrastructure → Service → API).

**CRITICAL**: `DevDoc.md` is the authoritative source for all design decisions, domain models, architecture layers, and business processes. When reference code conflicts with DevDoc, DevDoc takes precedence.

## Build & Development Commands

**Tech Stack**: Kotlin 2.3, Ktor 3.1, Playwright 1.58, Koin 4.0, kotlinx.serialization, kotlin-logging

```bash
./gradlew run                              # Run the server (port 8080)
./gradlew test                             # Run all tests
./gradlew test --tests "*SessionStateMachine*"  # Run specific test pattern
./gradlew buildFatJar                      # Create executable JAR
./gradlew buildImage                       # Build Docker image
```

## Architecture Layers

The project follows strict layered architecture (DevDoc Section 2):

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

## Current Implementation Status

**✅ Implemented**:
```
src/main/kotlin/
├── domain/
│   ├── Plan.kt, Course.kt, Video.kt
│   ├── SupportedSite.kt             # Sealed class; fromName() returns Result<SupportedSite>; factory methods: sessionHostFactory, authenticatorFactory, courseFetcherFactory, videoFetcherFactory, investigatorFactory
│   └── InvalidStateException.kt     # Generic state mismatch exception
├── infrastructure/
│   ├── session/                     # Browser session lifecycle
│   │   ├── SessionHost.kt           # Interface with CoroutineDispatcher
│   │   ├── AbstractSessionHost.kt   # Template implementation
│   │   ├── LiruSessionHost.kt       # Liru-specific (checks "我的课程")
│   │   ├── Authenticator.kt         # Auth interface → Result<String>
│   │   ├── LiruAuthenticator.kt     # Non-headless, 5-min timeout
│   │   ├── BrowserConfig.kt         # headless + channel
│   │   ├── SessionCreatingException.kt  # Sealed: auth/token errors
│   │   └── SessionRunningException.kt   # Sealed: runtime errors
│   ├── fetcher/                     # Course/video scraping
│   │   ├── CourseFetcher.kt         # fun interface: fetch(Page) → Result<List<FetchedCourse>>
│   │   ├── VideoFetcher.kt          # fun interface: fetch(Page) → Result<List<Video>>
│   │   ├── FetchedCourse.kt         # data class: name, url
│   │   ├── FetcherException.kt      # Sealed: CourseFetchFailed, VideoFetchFailed
│   │   ├── LiruCourseFetcher.kt     # Scrapes "我的课程" dropdown
│   │   └── LiruVideoFetcher.kt      # Scrapes course index sidebar for .mp4 links
│   ├── investigator/                # Video metadata collection
│   │   ├── VideoInvestigator.kt     # Interface: investigate video duration/progress
│   │   ├── LiruVideoInvestigator.kt # Liru-specific implementation
│   │   ├── VideoData.kt             # Data class for investigation results
│   │   └── InvestigatorException.kt # Sealed: investigation errors
│   ├── player/                      # Video playback automation
│   │   ├── VideoPlayer.kt           # Interface: play video on page
│   │   ├── LiruVideoPlayer.kt       # Liru-specific playback
│   │   └── PlaybackException.kt     # Sealed: playback errors
│   └── persistent/
│       ├── Persistent.kt            # Generic CRUD interface
│       ├── JsonPersistent.kt        # JSON file persistence
│       ├── TokenFile.kt, PlanFile.kt        # Domain-specific interfaces
│       └── JsonTokenFile.kt, JsonPlanFile.kt # JSON implementations
├── service/
│   ├── session/
│   │   ├── SessionState.kt              # Sealed: Idle→CheckingToken→Ready/Failed
│   │   ├── SessionStateMachine.kt       # Interface: state: StateFlow
│   │   ├── SessionStateMachineImpl.kt   # Full state machine implementation
│   │   ├── SessionsManager.kt           # Interface: create/getState/retry/getSessionHost
│   │   ├── SessionsManagerImpl.kt       # ConcurrentHashMap-based manager
│   │   └── SessionManagerException.kt   # Sealed hierarchy (AlreadyExists/NotFound/NotReady)
│   ├── plan/
│   │   ├── SitePlanCreationState.kt     # Sealed: Idle→FetchingCourses→CoursesReady→FetchingVideos→VideosReady/Failed
│   │   ├── SitePlanCreator.kt           # Interface: fetchCourses(), fetchVideos(indices), state
│   │   ├── SitePlanCreatorImpl.kt       # State machine implementation
│   │   ├── SitePlanCreationException.kt # Sealed: CourseFetchFailed, VideoFetchFailed
│   │   ├── PlanCreationState.kt         # Sealed: Idle→FetchingCourses→AwaitingCourseSelection→...
│   │   ├── PlanCreationManager.kt       # Interface: multi-site coordinator
│   │   ├── PlanCreationManagerImpl.kt   # Full state machine implementation
│   │   ├── PlanCreationManagerFactory.kt     # Interface: create(siteNames) → Result<Manager>
│   │   ├── PlanCreationManagerFactoryImpl.kt # Validates sessions, creates Manager
│   │   ├── PlanCreationException.kt     # Sealed: IndexOutOfBounds/PlanSaveFailed/SiteFetchFailed/SessionsNotReady
│   │   ├── PlansManager.kt             # Interface: saved plan CRUD (list/get/delete)
│   │   ├── PlansManagerImpl.kt          # Implementation using PlanFile
│   │   └── PlanNotFoundException.kt     # Exception for missing plans
│   ├── investigation/
│   │   ├── SiteInvestigationState.kt        # Sealed: Idle→Investigating→Completed/Failed
│   │   ├── SiteInvestigator.kt              # Interface: start(), state
│   │   ├── SiteInvestigatorImpl.kt          # Concurrent coroutine-based video investigation
│   │   ├── SiteInvestigationException.kt    # Sealed: VideoInvestigationFailed
│   │   ├── InvestigationState.kt            # Sealed: Idle→Investigating→Completed/Failed
│   │   ├── InvestigateManager.kt            # Interface: start(), state
│   │   ├── InvestigateManagerImpl.kt        # Aggregates progress, periodic save, plan updates
│   │   ├── InvestigateManagerFactory.kt     # Interface: create(plan) → Result<Manager>
│   │   ├── InvestigateManagerFactoryImpl.kt # Validates sessions, filters videos, creates Manager
│   │   └── InvestigationException.kt        # Sealed: SessionsNotReady/AllCollected/AlreadyExists/NotFound/PlanSaveFailed
│   └── execution/
│       ├── SiteExecutionState.kt            # Sealed: Idle→Executing(progress)→Completed/Failed
│       ├── SiteExecutor.kt                  # Interface: start(), state: StateFlow
│       ├── SiteExecutorImpl.kt              # Plays videos sequentially on site dispatcher
│       ├── SiteExecutionException.kt        # Sealed: per-site execution errors
│       ├── ExecutionState.kt                # Sealed: Idle→Executing(siteStates)→Completed/Failed
│       ├── ExecuteManager.kt                # Interface: start(), state: StateFlow
│       ├── ExecuteManagerImpl.kt            # Aggregates site executors, tracks progress
│       ├── ExecuteManagerFactory.kt         # Interface: create(plan) → Result<Manager>
│       ├── ExecuteManagerFactoryImpl.kt     # Validates sessions, creates Manager
│       └── ExecutionException.kt            # Sealed: manager-level execution errors
├── api/
│   ├── GeneralResponse.kt           # Base sealed interface: message + data
│   ├── ExceptionResponse.kt         # Extends GeneralResponse with exceptionType
│   ├── ExceptionType.kt             # Marker interface for exception types
│   ├── Session*                      # SessionGeneralResponse, SessionExceptionResponse, SessionExceptionType
│   ├── Plan*                         # PlanGeneralResponse, PlanExceptionResponse, PlanExceptionType, PlanRequest
│   ├── Investigation*                # InvestigationGeneralResponse, InvestigationExceptionResponse, InvestigationExceptionType, InvestigationRequest
│   ├── Execution*                    # ExecutionGeneralResponse, ExecutionExceptionResponse, ExecutionExceptionType, ExecutionRequest
│   ├── UnsupportedSite*              # UnsupportedSiteException, UnsupportedSiteResponse, UnsupportedSiteExceptionType
│   └── routes/
│       ├── SessionRoutes.kt          # Session API endpoints (POST/GET/PUT)
│       ├── PlanRoutes.kt             # Plan creation + plans management endpoints
│       ├── InvestigationRoutes.kt    # Investigation API endpoints
│       ├── ExecutionRoutes.kt        # Execution API endpoints
│       └── SitesRoutes.kt            # Supported sites listing
├── di/
│   ├── SessionModule.kt             # Koin module for session components
│   ├── PlanModule.kt                # Koin module for plan components
│   ├── InvestigationModule.kt       # Koin module for investigation components
│   └── ExecutionModule.kt           # Koin module for execution components
└── util/
    ├── logger/                      # CustomException + LogLevel + log()
    ├── deformatDuration/            # "HH:MM:SS" → seconds parser
    ├── sessionsCheck/               # sessionsCheck() + SessionsNotReadyException
    └── state/
        ├── State.kt                 # State + FailedState marker interfaces
        └── AbstractStateMachine.kt  # Base class: transitionTo, requireState, getOrTransitionFailed
```

**⏳ To Implement**:
```
domain/
└── Config.kt                        # browserChannel + lastPlanName
```

## Testing

Tests use **Fake implementations** to demonstrate interface contracts (TDD approach):

```
src/test/kotlin/
├── domain/
│   └── SupportedSiteTest.kt              # fromName() returns Result; serialization
├── infrastructure/
│   ├── session/
│   │   ├── SessionHostContractTest.kt    # Dispatcher serialization, close idempotency
│   │   └── AuthenticatorContractTest.kt  # Success/timeout/cancel scenarios
│   ├── fetcher/
│   │   ├── CourseFetcherContractTest.kt  # Fetching logic
│   │   └── VideoFetcherContractTest.kt   # Video extraction
│   ├── player/
│   │   └── VideoPlayerContractTest.kt    # Video playback contract
│   └── persistent/
│       └── JsonPersistentConcurrencyTest.kt  # Concurrent file access
├── service/
│   ├── session/
│   │   ├── SessionStateMachineContractTest.kt  # State transitions
│   │   └── SessionsManagerContractTest.kt      # CRUD, concurrent access
│   ├── plan/
│   │   ├── SitePlanCreatorContractTest.kt      # Plan creation state machine
│   │   └── PlanCreationManagerContractTest.kt  # Multi-site coordinator
│   ├── investigation/
│   │   ├── SiteInvestigatorContractTest.kt     # Video investigation state machine
│   │   └── InvestigateManagerContractTest.kt   # Manager + Factory tests
│   └── execution/
│       ├── SiteExecutorContractTest.kt         # Per-site execution state machine
│       └── ExecuteManagerContractTest.kt       # Manager + Factory tests
└── api/routes/
    ├── SessionRoutesContractTest.kt      # HTTP status codes, response DTOs
    ├── PlanRoutesContractTest.kt         # Plan API endpoints
    ├── InvestigationRoutesContractTest.kt # Investigation API endpoints
    └── ExecutionRoutesContractTest.kt     # Execution API endpoints
```

## API Layer Design (DevDoc Section 6)

**Per-module sealed class pattern** for DTOs:

```
GeneralResponse<T>                    # Base: message + data
  └─ ExceptionResponse<T>             # Adds exceptionType: ExceptionType

Per module (Session, Plan, Investigation, Execution):
  {Module}GeneralResponse             # Sealed: module-specific states
  {Module}ExceptionResponse           # Maps module exceptions → DTO
  {Module}ExceptionType               # Enum implements ExceptionType

UnsupportedSiteException              # Shared: invalid site name validation
UnsupportedSiteResponse               # Maps UnsupportedSiteException → DTO
```

**Key patterns**:
- Each module has its own `*GeneralResponse` sealed class and `*ExceptionResponse`
- Use `from()` companion factory methods to convert domain objects → DTOs
- `ExceptionType` marker interface allows per-module exception enums
- All responses share consistent `message` field
- Request DTOs (`PlanRequest`, `InvestigationRequest`, `ExecutionRequest`) for POST bodies

## Exception & Logging System (DevDoc Section 8)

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
  │   ├─ CourseFetchFailed                   (WARN)
  │   └─ VideoFetchFailed                    (WARN)
  ├─ PlanCreationException (sealed)       # Service: multi-site plan creation errors
  │   ├─ PlanSaveFailedException             (WARN)
  │   ├─ ManagerAlreadyExistsException       (DEBUG)
  │   └─ ManagerNotFoundException            (DEBUG)
  ├─ SiteInvestigationException (sealed) # Service: single-site investigation errors
  │   └─ VideoInvestigationFailedException   (WARN)
  ├─ InvestigationException (sealed)     # Service: investigation manager errors
  │   ├─ AllVideosCollectedException         (DEBUG)
  │   ├─ ManagerAlreadyExistsException       (DEBUG)
  │   ├─ ManagerNotFoundException            (DEBUG)
  │   └─ PlanSaveFailedException             (ERROR)
  ├─ SiteExecutionException (sealed)     # Service: single-site execution errors
  ├─ ExecutionException (sealed)         # Service: execution manager errors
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

## State Machine Infrastructure (util/state/)

**AbstractStateMachine\<S : State\>** base class provides:
```kotlin
protected fun transitionTo(newState: S)           // Logs transition, handles Failed states
protected inline fun <reified T : S> requireState(): Result<T>  // Type-safe state validation
protected fun getOrTransitionFailed(result: Result<T>, failedFactory): T?  // Handles Result failures
protected fun runOrTransitionFailed(failedFactory, block): T?  // Handles exceptions
protected abstract suspend fun cleanup()          // Subclass cleanup hook
```

**Marker interfaces**:
- `State` — requires `displayName: String`
- `FailedState` — extends State, requires `exception: Throwable`

**InvalidStateException** (domain layer) — generic state mismatch exception used by all state machines

## Domain Model Details (DevDoc Section 3)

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

## Concurrency Model (DevDoc Section 7)

**CRITICAL**: Playwright is thread-unsafe. Each `SessionHost` must:
- Own a dedicated Playwright instance
- Expose a `CoroutineDispatcher` (single-threaded) for all Playwright operations
- Parallel execution across sites = multiple Playwright instances
- Sequential execution within a site on its dedicated dispatcher

## Reference Code

`reference/` contains old code with **poor practices**. Use interfaces as reference, but implement with best practices. When DevDoc logic conflicts with reference code, follow DevDoc.

## Data Persistence (DevDoc Section 9)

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
14. DELETE /sessions                  → 关闭所有会话
```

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

**Response** `200` — ExecutionGeneralResponse:
```
// 处理中 — 包含详细进度
{
  "type": "api.ExecutionGeneralResponse.Processing",
  "message": "正在执行播放任务: liru: 视频1 (2/5)",
  "data": {
    "planProgress": { "watched": 1200, "duration": 5000 },
    "sites": {
      "liru": {
        "siteProgress": { "watched": 1200, "duration": 5000 },
        "currentVideo": {
          "name": "视频1",
          "watched": 300,
          "duration": 600
        }
      }
    }
  }
}

// 完成
{ "type": "api.ExecutionGeneralResponse.Ready", "message": "播放完成" }

// 失败
{ "type": "api.ExecutionGeneralResponse.Failed", "message": "..." }
```

**data 结构说明**:
- `planProgress` — 全局进度（watched/duration 单位为秒）
- `sites[siteName].siteProgress` — 站点级进度
- `sites[siteName].currentVideo` — 当前正在播放的视频（完成时为 null）

#### `DELETE /execution`
关闭播放管理器。

**Response** `200`

**错误响应** — ExecutionExceptionResponse:

| HTTP 状态码 | exceptionType | 含义 |
|---|---|---|
| 409 | `ALL_VIDEOS_FINISHED` | 所有视频已播放完毕 |
| 409 | `MANAGER_ALREADY_EXISTS` | 播放管理器已存在 |
| 404 | `MANAGER_NOT_FOUND` | 播放管理器不存在 |
| 500 | `PLAN_SAVE_FAILED` | 计划保存失败 |
| 500 | `SITE_EXECUTION_FAILED` | 站点播放失败（data 含站点名） |
| 409 | `INVALID_STATE` | 状态不匹配 |
| 409 | `SESSIONS_NOT_READY` | 会话未就绪 |
| 404 | `PLAN_NOT_FOUND` | 计划不存在 |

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