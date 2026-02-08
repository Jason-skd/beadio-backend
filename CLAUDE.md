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
│   ├── session/
│   │   ├── SessionHost.kt           # Interface with CoroutineDispatcher
│   │   ├── AbstractSessionHost.kt   # Template implementation
│   │   ├── LiruSessionHost.kt       # Liru-specific (checks "我的课程")
│   │   ├── Authenticator.kt         # Auth interface → Result<String>
│   │   ├── LiruAuthenticator.kt     # Non-headless, 5-min timeout
│   │   ├── BrowserConfig.kt         # headless + channel
│   │   ├── SessionCreatingException.kt  # Sealed: auth/token errors
│   │   └── SessionRunningException.kt   # Sealed: runtime errors
│   ├── fetcher/
│   │   ├── CourseFetcher.kt         # fun interface: fetch(Page) → Result<List<FetchedCourse>>
│   │   ├── VideoFetcher.kt          # fun interface: fetch(Page) → Result<List<Video>>
│   │   ├── FetchedCourse.kt         # data class: name, url
│   │   ├── FetcherException.kt      # Sealed: CourseFetchFailed, VideoFetchFailed
│   │   ├── LiruCourseFetcher.kt     # Scrapes "我的课程" dropdown
│   │   └── LiruVideoFetcher.kt      # Scrapes course index sidebar for .mp4 links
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
│   │   └── PlanCreationException.kt     # Sealed: IndexOutOfBounds/PlanSaveFailed/SiteFetchFailed/SessionsNotReady
│   └── investigation/
│       ├── SiteInvestigationState.kt        # Sealed: Idle→Investigating→Completed/Failed
│       ├── SiteInvestigator.kt              # Interface: start(), state
│       ├── SiteInvestigatorImpl.kt          # Concurrent coroutine-based video investigation
│       ├── SiteInvestigationException.kt    # Sealed: VideoInvestigationFailed
│       ├── InvestigationState.kt            # Sealed: Idle→Investigating→Completed/Failed
│       ├── InvestigateManager.kt            # Interface: start(), state
│       ├── InvestigateManagerImpl.kt        # Aggregates progress, periodic save, plan updates
│       ├── InvestigateManagerFactory.kt     # Interface: create(plan) → Result<Manager>
│       ├── InvestigateManagerFactoryImpl.kt # Validates sessions, filters videos, creates Manager
│       └── InvestigationException.kt        # Sealed: SessionsNotReady/AllCollected/AlreadyExists/NotFound/PlanSaveFailed
├── api/
│   ├── GeneralResponse.kt           # Base sealed interface: message + data
│   ├── ExceptionResponse.kt         # Extends GeneralResponse with exceptionType
│   ├── ExceptionType.kt             # Marker interface for exception types
│   ├── SessionGeneralResponse.kt    # Sealed: Ready/Processing/Failed + from(SessionState)
│   ├── SessionExceptionResponse.kt  # Maps SessionManagerException → DTO
│   ├── SessionExceptionType.kt      # Enum: ALREADY_EXISTS/NOT_FOUND/NOT_READY
│   ├── SessionRouteException.kt     # API layer: UnsupportedSiteException
│   ├── SessionRouteExceptionResponse.kt  # Maps SessionRouteException → DTO
│   ├── SessionRouteExceptionType.kt # Enum: UNSUPPORTED_SITE
│   └── routes/
│       └── SessionRoutes.kt         # Session API endpoints (POST/GET/PUT)
├── di/
│   └── SessionModule.kt             # Koin module for session components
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

service/
└── ExecutionService.kt              # Video playback/progress tracking

api/
├── PlanGeneralResponse.kt           # Plan-related DTOs (sealed class)
├── PlanExceptionResponse.kt         # Plan exception mapping
└── routes/
    └── PlanRoutes.kt                # Plan API endpoints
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
│   └── fetcher/
│       ├── CourseFetcherContractTest.kt  # Fetching logic
│       └── VideoFetcherContractTest.kt   # Video extraction
├── service/
│   ├── session/
│   │   ├── SessionStateMachineContractTest.kt  # State transitions
│   │   └── SessionsManagerContractTest.kt      # CRUD, concurrent access
│   └── plan/
│       ├── SitePlanCreatorContractTest.kt      # Plan creation state machine
│       └── PlanCreationManagerContractTest.kt  # Multi-site coordinator
│   └── investigation/
│       ├── SiteInvestigatorContractTest.kt     # Video investigation state machine
│       └── InvestigateManagerContractTest.kt   # Manager + Factory tests
└── api/routes/
    └── SessionRoutesContractTest.kt      # HTTP status codes, response DTOs
```

## API Layer Design (DevDoc Section 6)

**Per-module sealed class pattern** for DTOs:

```
GeneralResponse<T>                    # Base: message + data
  └─ ExceptionResponse<T>             # Adds exceptionType: ExceptionType

SessionGeneralResponse                # Sealed: Ready | Processing | Failed
SessionExceptionResponse              # Maps SessionManagerException → DTO
SessionExceptionType                  # Enum implements ExceptionType
```

**Key patterns**:
- Each module (Session, Plan) has its own `*GeneralResponse` sealed class and `*ExceptionResponse`
- Use `from()` companion factory methods to convert domain objects → DTOs
- `ExceptionType` marker interface allows per-module exception enums
- All responses share consistent `message` field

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
  ├─ SessionsNotReadyException            # Util: shared sessions validation (DEBUG)
  ├─ InvalidStateException                # Domain: generic state mismatch
  └─ SessionRouteException (sealed)       # API: route parameter validation
      └─ UnsupportedSiteException            (DEBUG)
```

**Key patterns**:
- Each `CustomException` declares its own `logLevel` — the exception itself knows its severity
- `KLogger.log(e: CustomException)` extension routes to the correct log method based on `logLevel`; only ERROR includes stack trace
- `displayName` provides user-facing Chinese text (used by API DTOs and `SessionState.Failed`)
- Per-layer sealed class: infrastructure exceptions vs service exceptions are separate hierarchies
- Using `Exception` instead of `Error`, unify style

**`displayName` flow across layers**:
```
SessionCreatingException.displayName → SessionState.Failed.displayName → SessionGeneralResponse.from() → API
SessionManagerException.displayName → SessionExceptionResponse.from() → API
SessionRouteException.displayName → SessionRouteExceptionResponse.from() → API
```

**State machine error handling pattern**:
- `transitionTo()` automatically logs errors based on `CustomException.logLevel`
- `AbstractStateMachine<S>` provides `requireState<T>()`, `getOrTransitionFailed()`, and `runOrTransitionFailed()` to eliminate repetitive boilerplate
- State/FailedState marker interfaces in `util.state` for consistent state definitions

## State Machine Infrastructure (util/state/)

**AbstractStateMachine<S : State>** base class provides:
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

`reference/` contains old code with **poor practices**. Use interfaces as reference, but implement with best practices. See `reference/README.md` for detailed analysis. When DevDoc logic conflicts with reference code, follow DevDoc.

## Data Persistence (DevDoc Section 9)

All persistent data stored in `/data` directory as JSON:
- Plans: `/data/plans/{planName}.json`
- Tokens: `/data/tokens/{siteName}.json` (storage state from Playwright)
- Config: `/data/config.json`

Use `JsonPersistent<T>` with pretty-print enabled.