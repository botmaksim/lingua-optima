# Lingua Optima: Shared Client Core (`shared-client/`)

> **Documentation Navigation**: [Main Overview (README.md)](./README.md) | [Shared Client (SHARED_CLIENT.md)](./SHARED_CLIENT.md) | [Backend (BACKEND.md)](./BACKEND.md) | [Frontend (FRONTEND.md)](./FRONTEND.md) | [Desktop Swing (DESKTOP.md)](./DESKTOP.md) | [Mobile Android (MOBILE.md)](./MOBILE.md) | [AI & OCR (AI_INTEGRATION.md)](./AI_INTEGRATION.md) | [DevOps (DEVOPS.md)](./DEVOPS.md) | **[Open Presentation (presentation.html)](./presentation.html)** | [Doxygen HTML](index.html)

The `shared-client` module is a pure **Java 17 Gradle library** engineered to eliminate duplicated domain logic across native **Java Swing Desktop (`desktop/`)** and **Android Kotlin + Jetpack Compose (`mobile/`)** clients while keeping the **Spring Boot Backend (`backend/`)** Docker build context completely standalone.

---

## Architecture & Maximum Code Reuse Design

Both native clients consume the exact same compiled `:shared-client` artifact via Gradle (`implementation project(':shared-client')`):

```
          shared-client/ (Java 17 · Zero AWT/Swing · Zero Android Framework Imports)
          ├── model/enums/    → AIProvider, CefrLevel (ARGB badge colors), ClientEnums (10 enums)
          ├── dto/            → AuthModels, TaskModels, SubmissionModels, EducatorModels
          ├── net/            → OkHttpTransport, LinguaOptimaApiClient, JsonCodec, TokenPersistence, SseNotificationClient
          └── logic/          → AppSessionController, TaskSolverEngine, PhoneticAlignmentEngine,
                                DashboardAnalyticsHelper, OfflineDraftStore, AiModelCatalog, TextMetricsHelper
                 ▲                                      ▲
                 │ implementation(':shared-client')     │ implementation(':shared-client')
       desktop/ (Java 21 Swing)               mobile/ (Android / Kotlin + Jetpack Compose)
```

### Key Architectural Principles

1. **Zero UI-Toolkit Leakage:** `shared-client` depends solely on `OkHttp 4.12.0` and `Jackson 2.17.2`. CEFR badge palette tokens are exposed as portable 32-bit `ARGB` integers (`getBadgeBgArgb()`, `getBadgeFgArgb()`, `getBadgeBorderArgb()`) converted cleanly into `java.awt.Color` on Desktop and `androidx.compose.ui.graphics.Color` on Android.
2. **Thread-Safe Token Rotation & Device Leasing:** `LinguaOptimaApiClient` injects `X-Device-Id`, `X-Request-Id`, Bearer JWT headers, and executes single-flight `/api/auth/refresh` recovery on HTTP `401` across both REST JSON calls and multipart image uploads.
3. **Full Backend API Parity:** Covers 45+ endpoints across Authentication (login, 2-step email verification registration, reset, Google OAuth, logout-all), User Profile & Password, AI Task Generation/Preview/Templates/Explain-Sentence, Handwritten OCR Image Upload (`/api/submissions/image`), Adaptive CAT Sessions (`/api/sessions/*`), Cohorts, Invitations, Privacy-Scoped Leaderboards, Teacher Overrides, PDF/CSV Cohort Report Export, Custom Curriculum Notes/Uploads, BYOK Key Management, and Server-Sent Events (`/api/notifications/stream`).
4. **Shared Offline Persistence & Retry Queue:** `OfflineDraftStore` stores per-task drafts and failed text/speaking/grammar submissions in UTF-8 JSON so flaky mobile connectivity never loses student work.
5. **Cross-Platform Pronunciation & Alignment Engine:** `PhoneticAlignmentEngine` implements greedy lookahead word alignment (`CORRECT`, `SUBSTITUTED`, `OMITTED`), completeness, accuracy, speech rate (WPM), and pacing bands identical to the React Web SPA.

---

## Package Structure

| Package | Primary Classes | Responsibility |
| :--- | :--- | :--- |
| `com.linguaoptima.client.model.enums` | `AIProvider`, `CefrLevel`, `ClientEnums` | 9 AI providers + model defaults, 6 CEFR levels with ladder percents and colors, 10 domain enums. |
| `com.linguaoptima.client.dto` | `AuthModels`, `TaskModels`, `SubmissionModels`, `EducatorModels` | Jackson DTO records matching every Spring Boot controller JSON contract (including `@JsonProperty`/`@JsonAlias` boolean mappings, `StudentHomeworkResult.submissionId`/`overrideScore`/`isLate`, and `OverridePayload.originalText`). |
| `com.linguaoptima.client.net` | `LinguaOptimaApiClient`, `OkHttpTransport`, `HttpTransport`, `JsonCodec`, `TokenPersistence`, `SseNotificationClient`, `ApiException` | OkHttp HTTP client supporting `PATCH` + `DELETE`-with-body, SSE parser, cookie/token persistence (`InMemory`, `PropertiesFile`), and typed API errors (recognizing `504`/`524` gateway timeouts). |
| `com.linguaoptima.client.logic` | `AppSessionController`, `TaskSolverEngine`, `PhoneticAlignmentEngine`, `DashboardAnalyticsHelper`, `OfflineDraftStore`, `AiModelCatalog`, `TextMetricsHelper` | Session/role observer, card-focus state machine with teacher homework locking, phonetic alignment, KPI aggregation, draft queue, curated/live AI model catalog, points/word/email/password helpers (`TextMetricsHelper.formatPointsOutOf`). |

---

## Test Verification & Coverage Gate

`shared-client/build.gradle` strictly enforces **99% minimum Line and Instruction coverage** via JaCoCo `0.8.12`:

- `EnumAndModelTest`: Validates all enum progressions, ARGB colors, Jackson boolean aliases (`template`, `isTeacherTask`, `generating`, `currentDevice`, `correct`, `skipped`), error DTOs, and JSON codecs.
- `LogicEnginesTest`: Covers all branches of `TextMetricsHelper`, `AiModelCatalog` (curated + live HTTP fetch + fallback), `TaskSolverEngine` (homework lock, instant feedback lock, True/False correction payload, Speaking payload), `PhoneticAlignmentEngine` (exact, fast, slow, omitted, lookahead), `DashboardAnalyticsHelper`, and `OfflineDraftStore` (drafts, queue, corrupt JSON recovery).
- `NetworkAndSessionTest`: Spins up an embedded `com.sun.net.httpserver.HttpServer` over loopback TCP testing real `OkHttpTransport` calls (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `multipart/form-data`, `text/event-stream`), HTTP `401` single-flight JWT refresh, file-backed `PropertiesFile` reload, SSE multiline frames, and `AppSessionController` role toggling.

```bash
cd shared-client
./gradlew test jacocoTestReport jacocoTestCoverageVerification
```
