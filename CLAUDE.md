# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**beadio_backend** is a Kotlin/Ktor application that automates watching online course videos. It uses Playwright for browser automation and follows a layered architecture (Domain → Infrastructure → Service → API).

**CRITICAL**: `DevDoc.md` is the authoritative source for all design decisions, domain models, architecture layers, and business processes. When reference code conflicts with DevDoc, DevDoc takes precedence.

## Build & Development Commands

```bash
# Run the application
./gradlew run

# Run tests
./gradlew test

# Build fat JAR
./gradlew buildFatJar

# Build everything
./gradlew build
```

**Tech Stack**: Kotlin 21, Ktor, Playwright, Koin (DI), kotlinx.serialization, kotlin-logging

## Architecture Layers

The project follows strict layered architecture (DevDoc Section 2):

```
api (Ktor routes + DTOs)
  ↓
service (business logic, logging, screenshots)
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
│   ├── Plan.kt                      # Top-level plan entity
│   ├── Course.kt                    # Course entity
│   └── Video.kt                     # Video entity
├── infrastructure/session/
│   ├── SessionHost.kt               # Interface with CoroutineDispatcher
│   ├── AbstractSessionHost.kt       # Template implementation
│   ├── LiruSessionHost.kt          # Liru-specific implementation
│   ├── Authenticator.kt            # Auth interface
│   ├── LiruAuthenticator.kt        # Liru auth with popup browser
│   ├── BrowserConfig.kt            # Browser config (headless, channel)
│   └── SessionException.kt         # Session error hierarchy
└── util/
    ├── logger/                      # Error handling (DevDoc 8)
    │   ├── CustomException.kt       # Base exception with LogLevel
    │   ├── LogLevel.kt              # DEBUG/INFO/WARN/ERROR
    │   └── log.kt                   # KLogger.log(CustomException)
    └── deformatDuration/
        └── DeformatDuration.kt      # "HH:MM:SS" → seconds parser
```

**⏳ To Implement**:
```
domain/
├── SupportedSite.kt                 # sealed class (currently: Liru)
└── Config.kt                        # browserChannel + lastPlanName

infrastructure/
├── videoFetcher/                    # CourseFetcher, VideoFetcher
├── videoInvestigator/              # VideoInvestigator, VideoData
└── persistence/                     # Persistent<T>, JsonPersistent<T>

service/                             # Business logic layer
├── SessionService.kt                # Session creation/management
├── PlanService.kt                   # Plan create/resume
└── ExecutionService.kt              # Video playback/progress tracking

api/                                 # RESTful API layer
├── dto/                             # SessionDto, PlanDto (sealed classes)
└── routes/                          # SessionRoutes, PlanRoutes
```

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