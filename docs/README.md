# Lingua Optima — Complete Documentation

> AI-powered platform for English language mastery. Task generation, essay evaluation, homework OCR, and computerized adaptive testing.  
> **Interactive Project Presentation**: [Open Presentation (presentation.html)](presentation.html)


### Documentation Files

| Documentation Section | Link | Description |
|---|---|---|
| **Main Overview (README)** | [README.md](./README.md) | Architecture, tech stack, database, REST API, and security |
| **Shared Client Core** | [SHARED_CLIENT.md](./SHARED_CLIENT.md) | Shared Java 17 domain DTOs, OkHttp REST/SSE client, phonetics, solver, and analytics |
| **Backend Specification** | [BACKEND.md](./BACKEND.md) | All controllers, services, repositories, DTOs, migrations, and exceptions |
| **Frontend Specification** | [FRONTEND.md](./FRONTEND.md) | React components, Zustand stores, hooks, routing, and design system |
| **Desktop Swing Client** | [DESKTOP.md](./DESKTOP.md) | Java 21 Swing desktop workstation, panels, fat JAR build, and test verification |
| **Mobile Android Client** | [MOBILE.md](./MOBILE.md) | Native Android / Kotlin Jetpack Compose Material 3 app, offline queue, and APK build |
| **Action Audit & Tracing** | [AUDIT_LOGGING.md](./AUDIT_LOGGING.md) | Structured JSON action audit logging, SLF4J MDC correlation tracing, and security events |
| **AI & OCR Integration** | [AI_INTEGRATION.md](./AI_INTEGRATION.md) | Fallback chain (Groq, Gemini, BYOK), prompts, Zero-Retention OCR, and CAT |
| **DevOps & Deployment** | [DEVOPS.md](./DEVOPS.md) | Docker Compose, Nginx, CI/CD, `.env` environment variables, and monitoring |
| **Interactive Presentation** | [presentation.html](presentation.html) | Full interactive project presentation (Pitch Deck & Architecture) |
| **Doxygen API Reference** | [index.html](index.html) | Compiled Doxygen documentation covering all modules and classes |

---

## Table of Contents

1. [Project Overview](#sec1)
2. [Key Architectural Decisions](#sec2)
3. [Technology Stack](#sec3)
4. [System Architecture](#sec4)
5. [Project File Structure](#sec5)
6. [Database (ERD)](#sec6)
7. [REST API — Complete Reference Table](#sec7)
8. [Frontend — Pages & Navigation](#sec8)
9. [Backend — Layers & Classes](#sec9)
10. [AI — Providers & Prompts](#sec10)
11. [Subscriptions & Billing (Stub)](#sec11)
12. [Security](#sec12)
13. [DevOps & Deployment](#sec13)
14. [Background Workers & Schedulers](#sec14)
15. [Role Switching & Cohort Management](#sec15)
16. [CEFR Progression Ladder & Placement](#sec16)

---

## 1. Project Overview {#sec1}

**Lingua Optima** is an English language learning platform (full CEFR scale: A1, A2, B1, B2, C1, C2) where:

- **Students** independently generate exercises via AI, upload photos of handwritten homework (OCR), write essays, and receive instant diagnostic feedback
- **Teachers** create and deploy assignments to student groups, inspect analytics, override AI grades, and export progress reports

### 7 Core Components (from the Presentation)

| # | Component | Description |
|---|---|---|
| 1 | Self-Service Task Generator | Exercise generation via Groq Qwen 3.8 / GPT-OSS 120B / Llama 4 & multi-model selector |
| 2 | Homework OCR Check | Photo upload → Tesseract OCR → AI grammar evaluation |
| 3 | AI Essay Scoring | Rubric-based grading: Task Achievement, Coherence, Lexical Resource, Grammatical Range via Gemini 3.8 Flash |
| 4 | Adaptive Tests | CAT algorithm: question difficulty adapts in real time |
| 5 | Progress Dashboard | Grammar gap tracking and mastery radar chart across A1–C2 |
| 6 | Educator Portal | Task deployment, grade overrides, and report exports |
| 7 | Speaking & Pronunciation Practice | Oral reading drills, Web Speech API phonetic alignment, IPA transcription, and zero-cost acoustic assessment |

---

## 2. Key Architectural Decisions {#sec2}

| Topic | Decision | Rationale |
|---|---|---|
| Leaderboard | **Group-only** (no global leaderboard) | Protects student privacy and focuses on the teacher's classroom group |
| Removing a student from a group | **Soft delete** (`is_active=false`). Submissions are hidden. When re-added, history is **restored** | Teachers do not lose historical records if a student returns to the group |
| Billing / Payments | **Stub** — full error handling infrastructure, while the stub always approves | Designed for testing; real payment processing requires legal and PCI compliance setup |
| AI Provider Strategy | **Combo:** Groq (tasks) + Gemini (essays) + Tesseract (OCR). 100% free tier + BYOK for 7 vendors | $0 operational budget |
| Self-service tasks | Automatic self-assignment (`assigned_by = student`) | Unifies the execution and grading flow for both student-created and teacher-assigned tasks |
| Image Storage | **Zero-Retention OCR** — photos exist strictly in RAM and are never written to disk | GDPR compliance and handwriting biometric privacy |
| Level Progression | **Full CEFR scale (A1–C2)** starting from A1 Beginner with automatic promotion recommendations | Accommodates learners of all proficiencies from foundational to native-like mastery |
| Task vs Essay Prompts | **Dedicated prompt contracts:** Essays use open-ended topics (250+ words, guiding discussion questions, zero blanks) | Prevents LLMs from generating gap-fill brackets or multiple-choice questions for writing essays |
| AI Resilience & Queue UX | **Multi-tier fallback + In-flight status & Queue banners:** Fallback cascade (Groq ↔ Gemini Lite ↔ DB queue) with real-time UI status | Eliminates confusion during 5–25s inference latency and guides students during upstream provider rate limits |
| Email Verification | **2-step registration with Gmail SMTP** | Requires 6-digit confirmation code with 60s cooldown rate-limiting and 10-minute expiry in Redis. Verifies email ownership and prevents bot signups, while Google OAuth2 provides seamless 1-click onboarding. |
| Pronunciation Assessment | **Web Speech API + Client-side Levenshtein Alignment** ($0 operational cost, enterprise-upgrade ready) | Real-time speech recognition and phonetic alignment without proprietary speech API fees. Decoupled engine enables seamless plug-and-play migration to cloud acoustic models (Azure, Whisper). |

---

## 3. Technology Stack {#sec3}

```mermaid
flowchart LR
    subgraph CLIENTS ["Multi-Platform Clients"]
        React["Web: React 18 + TS PWA"]
        Swing["Desktop: Java 21 Swing"]
        Android["Mobile: Android Kotlin + Compose"]
        Shared["Shared Client Core (Java 17)"]
        Swing --> Shared
        Android --> Shared
    end

    subgraph BE ["Backend"]
        Java["Java 21"]
        Spring["Spring Boot 3"]
        JPA["Spring Data JPA"]
        Sec["Spring Security (JWT)"]
    end

    subgraph AI ["AI Layer"]
        Groq["Groq API (Llama 3.3 / Qwen 3.8)"]
        Gemini["Gemini 3.8 Flash / Extended Thinking"]
        Tess["Tesseract OCR (tess4j)"]
    end

    subgraph DB ["Data"]
        PG["PostgreSQL 16"]
        RD["Redis 7"]
    end

    React <-->|"REST + SSE"| BE
    Shared <-->|"OkHttp REST + SSE"| BE
    BE <-->|"JPA"| PG
    BE <-->|"Lettuce"| RD
    BE <-->|"REST"| Groq
    BE <-->|"REST"| Gemini
    BE -->|"tess4j"| Tess
```

---

## 4. System Architecture {#sec4}

```mermaid
flowchart TD
    WebClient["Web Browser (React PWA)"]
    DesktopClient["Desktop App (Java Swing)"]
    MobileClient["Mobile App (Android Kotlin)"]
    SharedCore["Shared Client Core (Java 17)\nDTOs · REST/SSE · Solver · Phonetics"]
    DesktopClient --> SharedCore
    MobileClient --> SharedCore
    
    subgraph Backend ["Java Spring Boot"]
        Controllers["12 REST Controllers"]
        Services["20 Services"]
        Repos["12 Repositories"]
        Schedulers["3 @Scheduled CRON"]
    end

    subgraph External ["External AI"]
        GROQ["Groq (Llama 3.3)"]
        GEM["Gemini 2.5 Flash"]
        OWN["User's own key"]
    end

    subgraph Infra ["Infrastructure"]
        PG[("PostgreSQL\n14 tables")]
        RD[("Redis\n5 key spaces")]
        TESS["Tesseract OCR\n(in Docker)"]
    end

    WebClient <-->|HTTPS| Controllers
    SharedCore <-->|HTTPS| Controllers
    Controllers --> Services
    Services --> Repos
    Repos --> PG
    Services --> RD
    Services --> GROQ
    Services --> GEM
    Services --> OWN
    Services --> TESS
    Schedulers --> Services
```

---

## 5. Project File Structure {#sec5}

```text
lingua_optima/
├── docker-compose.yml                 — PostgreSQL + Redis + Backend + Frontend
├── .env.example                       — Environment variables template
├── .github/workflows/ci.yml           — CI/CD pipeline (all 5 modules)
│
├── docs/                              — Documentation
│   ├── presentation.html              — Interactive project presentation
│   ├── README.md                      — Master document (THIS FILE)
│   ├── SHARED_CLIENT.md               — Shared Java 17 core specification
│   ├── BACKEND.md                     — Backend specification
│   ├── FRONTEND.md                    — Frontend specification
│   ├── DESKTOP.md                     — Java Swing Desktop specification
│   ├── MOBILE.md                      — Android Kotlin Mobile specification
│   ├── AI_INTEGRATION.md              — AI providers, prompts, OCR, and CAT
│   └── DEVOPS.md                      — Docker, CI/CD, and deployment
│
├── shared-client/                     — Shared Java 17 Core Library
├── desktop/                           — Java 21 Swing Desktop Client
├── mobile/                            — Android / Kotlin Jetpack Compose App
│
├── backend/                           — Java Spring Boot 3
│   ├── build.gradle
│   ├── Dockerfile
│   ├── src/main/java/com/linguaoptima/api/
│   │   ├── LinguaOptimaApplication.java
│   │   │
│   │   ├── config/                          ── Configuration
│   │   │   ├── SecurityConfig.java          — Filter chain (permits ASYNC/ERROR for SSE), CORS, JWT filter
│   │   │   ├── ActionAuditFilter.java       — Structured JSON audit logging & MDC trace filter (with MDC fallback)
│   │   │   ├── JwtAuthenticationFilter.java — Bearer token extraction → SecurityContext & MDC
│   │   │   ├── RedisConfig.java             — RedisTemplate and serializers
│   │   │   ├── CorsConfig.java              — Allowed origins configuration
│   │   │   ├── SchedulingConfig.java        — @EnableScheduling
│   │   │   └── WebConfig.java               — Multipart upload limit (10MB)
│   │   │
│   │   ├── controller/                      ── REST API
│   │   │   ├── AuthController.java          — /register, /login, /google, /refresh, /logout, /logout-all, /forgot-password, /send-verification-code
│   │   │   ├── UserController.java          — /me (GET, PUT, DELETE), /me/password, /{id}/name
│   │   │   ├── TaskController.java          — /generate, /preview, /{id}/assign, /{id}/save-template, /template, /custom, /{id}, /takeover, /generation-status, /explain-sentence
│   │   │   ├── SessionController.java       — /start, /active, /{id}/next-question, /{id}/answer, /{id}/complete
│   │   │   ├── SubmissionController.java    — /text, /image, /{id}, /my, /me, /teacher, /{id}/override
│   │   │   ├── GroupController.java         — Group CRUD, invitations, cohort tasks & transfer
│   │   │   ├── ProgressController.java      — /me, /student/{id}, /group/{id}
│   │   │   ├── NotificationController.java  — /stream (SSE), /unread-count, /{id}/read
│   │   │   ├── SubscriptionController.java  — /me, /upgrade, /downgrade, /usage
│   │   │   ├── ApiKeyController.java        — User AI key CRUD
│   │   │   ├── LeaderboardController.java   — /group/{groupId} (Group-only!)
│   │   │   └── ExportController.java        — /report/group/{id}, /report/student/{id}
│   │   │
│   │   ├── dto/
│   │   │   ├── request/                     ── 12 Request DTOs
│   │   │   │   ├── RegisterRequest.java     — email, password, fullName, role
│   │   │   │   ├── LoginRequest.java        — email, password
│   │   │   │   ├── TaskParamsRequest.java   — cefrLevel, grammarTopic, domain, taskType, difficulty
│   │   │   │   ├── AssignTaskRequest.java   — groupIds[], dueDate
│   │   │   │   ├── TextSubmissionRequest.java — text, assignmentId, type
│   │   │   │   ├── OverrideRequest.java     — overrideScore, teacherComment
│   │   │   │   ├── AnswerRequest.java       — questionId, answer
│   │   │   │   ├── CreateGroupRequest.java  — name
│   │   │   │   ├── AddStudentRequest.java   — email
│   │   │   │   ├── CreateApiKeyRequest.java — provider, rawKey
│   │   │   │   ├── UpgradeRequest.java      — targetTier, paymentToken (stub)
│   │   │   │   └── ChangePasswordRequest.java — oldPassword, newPassword
│   │   │   │
│   │   │   └── response/                    ── 14 Response DTOs
│   │   │       ├── TokenResponse.java       — accessToken, user info
│   │   │       ├── UserResponse.java        — id, email, fullName, role, cefrLevel, displayAlias, streakCount
│   │   │       ├── TaskResponse.java        — id, type, cefrLevel, content, questions
│   │   │       ├── QuestionResponse.java    — id, text, options, difficulty
│   │   │       ├── AnswerFeedbackResponse.java — isCorrect, correctAnswer, explanation
│   │   │       ├── SubmissionResultResponse.java — originalText, corrections, score, rubric
│   │   │       ├── ProgressResponse.java    — grammarTopic, attempts, errors, mastery
│   │   │       ├── GroupResponse.java       — id, name, studentCount, avgScore
│   │   │       ├── LeaderboardEntryResponse.java — rank, displayAlias, weeklyScore
│   │   │       ├── SubscriptionResponse.java — tier, expiresAt
│   │   │       ├── UsageResponse.java       — weekEvals, weekOcr, limits
│   │   │       ├── PaymentResultResponse.java — success, transactionId, errorCode
│   │   │       ├── NotificationResponse.java — id, message, type, isRead
│   │   │       └── ErrorResponse.java       — status, message, timestamp, errors[]
│   │   │
│   │   ├── domain/                          ── JPA Entities
│   │   │   ├── User.java                    — Roles, CEFR level, streaks, displayAlias
│   │   │   ├── ApiKey.java                  — Encrypted BYOK AI keys
│   │   │   ├── Task.java                    — Tasks (type, content, answer key)
│   │   │   ├── TaskQuestion.java            — Questions for CAT sessions
│   │   │   ├── TaskAssignment.java          — Assignment of a task to a student
│   │   │   ├── SessionState.java            — Adaptive testing session state
│   │   │   ├── Submission.java              — Submission result (AI score + teacher override)
│   │   │   ├── ProgressRecord.java          — Topic mastery tracking
│   │   │   ├── Group.java                   — Student groups (with soft delete)
│   │   │   ├── Notification.java            — User notifications
│   │   │   ├── Subscription.java            — FREE / PREMIUM / EDUCATOR tiers
│   │   │   ├── UsageCounter.java            — Weekly quota counters
│   │   │   └── enums/                       — 10 domain enumeration types
│   │   │
│   │   ├── repository/                      ── 12 Spring Data JPA Repositories
│   │   │
│   │   ├── service/                         ── Business Logic Layer
│   │   │   ├── AuthService.java             — Registration, login, Google OAuth2, JWT refresh
│   │   │   ├── JwtService.java              — JWT generation and validation
│   │   │   ├── UserService.java             — Profile management, password change, GDPR deletion
│   │   │   ├── TaskService.java             — AI task generation and group deployment
│   │   │   ├── SessionService.java          — CAT adaptive testing algorithm
│   │   │   ├── SubmissionService.java       — Text and OCR image submission processing
│   │   │   ├── ScoringService.java          — Grammar and essay rubric evaluation
│   │   │   ├── OCRService.java              — Tesseract OCR with Zero-Retention RAM wiping
│   │   │   ├── ProgressService.java         — Mastery calculation and CEFR auto-leveling
│   │   │   ├── GroupService.java            — Group management and student soft deletion
│   │   │   ├── NotificationService.java     — Real-time SSE push notifications
│   │   │   ├── GamificationService.java     — Daily streaks and freeze tokens
│   │   │   ├── SubscriptionService.java     — Subscription tiers and quota enforcement
│   │   │   ├── PaymentService.java          — Payment STUB (always approves)
│   │   │   ├── UsageService.java            — Weekly usage counters and limits
│   │   │   ├── ExportService.java           — PDF and CSV report generation
│   │   │   ├── ApiKeyService.java           — User AI key & model management
│   │   │   ├── EncryptionService.java       — AES-256-GCM authenticated encryption
│   │   │   ├── LeaderboardService.java      — Privacy-preserving intra-group leaderboard
│   │   │   └── ai/
│   │   │       ├── AIBrokerService.java     — OpenRouter default + Groq/Gemini fallback chain & isolated BYOK routing
│   │   │       ├── AIProvider.java          — Provider interface: complete(prompt) → String, isConfigured()
│   │   │       ├── AbstractOpenAICompatibleProvider.java — Shared OpenAI chat-completions base (7 providers)
│   │   │       ├── OpenRouterProvider.java  — OpenRouter primary platform hub (`nvidia/nemotron-3.5-lightning:free`, reasoning minimization & Gemma 4 fallback)
│   │   │       ├── ZaiProvider.java         — Z.ai GLM-5 (BYOK & system fallback)
│   │   │       ├── GroqProvider.java        — Llama 3.3 70B / Llama 4 (fallback & BYOK)
│   │   │       ├── GeminiProvider.java      — Google Gemini Flash / Pro (secondary fallback & BYOK)
│   │   │       ├── OpenAIProvider.java      — GPT-6 / GPT-5 / o4-mini (BYOK)
│   │   │       ├── AnthropicProvider.java   — Claude 5.x / Sonnet 4.6 (BYOK)
│   │   │       ├── DeepSeekProvider.java    — DeepSeek V4.1 / Pro (BYOK, no geo-block)
│   │   │       ├── QwenProvider.java        — Alibaba Qwen 3.8 Max / Flash (BYOK, no geo-block)
│   │   │       └── KimiProvider.java        — Moonshot Kimi K3 / K2.7 (BYOK, no geo-block)
│   │   │
│   │   ├── scheduler/                       ── Scheduled CRON Jobs
│   │   │   ├── StreakScheduler.java          — 01:00 daily: streak verification
│   │   │   ├── UsageResetScheduler.java     — 00:00 Monday: weekly quota counter reset
│   │   │   └── NotificationScheduler.java   — 09:00 daily: contextual grammar notifications
│   │   │
│   │   ├── exception/                       ── Exception Handling
│   │   │   ├── GlobalExceptionHandler.java  — @ControllerAdvice global handler
│   │   │   ├── OcrException.java            — 422: "Image is blurry or unreadable"
│   │   │   ├── AIServiceException.java      — 503: "AI provider unavailable"
│   │   │   ├── QuotaExceededException.java  — 429: "Weekly quota exceeded"
│   │   │   ├── PaymentException.java        — 402: Payment processing errors
│   │   │   ├── ResourceNotFoundException.java — 404: Resource not found
│   │   │   ├── UnauthorizedException.java   — 401: Unauthorized
│   │   │   └── ForbiddenException.java      — 403: Forbidden
│   │   │
│   │   └── util/
│   │       ├── PromptTemplates.java         — Structured AI prompt templates (anti-echo hardened)
│   │       └── CefrTopicRegistry.java       — CEFR level to grammar topic mapping
│   │
│   └── src/main/resources/
│       ├── application.yml
│       ├── application-dev.yml
│       └── application-prod.yml
│
└── frontend/                           — React + TypeScript + PWA
    ├── package.json
    ├── Dockerfile
    ├── vite.config.ts
    ├── tailwind.config.ts              — Color palette and typography
    ├── public/
    │   ├── manifest.json               — PWA manifest
    │   └── sw.js                       — Service Worker (`lingua-optima-v3`: Network-First HTML, Cache-First `/assets/*`)
    └── src/
        ├── main.tsx
        ├── App.tsx                     — Router and application layout
        ├── constants/
        │   └── aiModels.ts             — AI provider & live-synced model catalog (9 providers)
        ├── api/                        — 12 Axios API client modules
        │   ├── axiosInstance.ts        — Interceptors and silent JWT refresh
        │   ├── authApi.ts
        │   ├── taskApi.ts
        │   ├── sessionApi.ts
        │   ├── submissionApi.ts
        │   ├── progressApi.ts
        │   ├── groupApi.ts
        │   ├── notificationApi.ts
        │   ├── subscriptionApi.ts
        │   ├── apiKeyApi.ts
        │   ├── exportApi.ts
        │   └── leaderboardApi.ts
        ├── components/
        │   ├── common/                 — 12 shared UI components
        │   │   ├── Navbar.tsx          — Logo, navigation, notifications, avatar, remaining evals
        │   │   ├── Footer.tsx          — Privacy, Terms, Help
        │   │   ├── ProtectedRoute.tsx
        │   │   ├── RoleGuard.tsx
        │   │   ├── UpgradeWall.tsx     — Modal displayed when weekly quota is reached
        │   │   ├── OfflineBanner.tsx
        │   │   ├── CefrBadge.tsx
        │   │   ├── LoadingSpinner.tsx
        │   │   ├── Toast.tsx
        │   │   ├── ConfirmDialog.tsx
        │   │   ├── AnnotatedTextReview.tsx — Inline error highlighting and teacher diagnostic review
        │   │   └── SpeakingPracticeView.tsx — Interactive speech recorder, phonetic alignment chips, and IPA player
        │   ├── student/                — 11 student components
        │   │   ├── Dashboard.tsx
        │   │   ├── GenerateTask.tsx    — Task generator with AI Provider & Model selector
        │   │   ├── TaskView.tsx        — Split reading layout, speaking practice view, and standard question solving
        │   │   ├── AdaptiveSession.tsx — CAT session + interrupted session resume
        │   │   ├── OcrSubmit.tsx
        │   │   ├── EssayEditor.tsx
        │   │   ├── AIReview.tsx        — Feedback breakdown and inline red mistake highlighting
        │   │   ├── MyUnits.tsx
        │   │   ├── Progress.tsx
        │   │   ├── GroupLeaderboard.tsx — Intra-group leaderboard only!
        │   │   └── LevelUpModal.tsx
        │   ├── teacher/                — 7 educator components
        │   │   ├── TeacherDashboard.tsx
        │   │   ├── StudentGroups.tsx
        │   │   ├── ConfigureTask.tsx   — Multi-cohort designer, reading studio, and speaking practice editor
        │   │   ├── ReadingConfigPanel.tsx — Dedicated reading menu and point weighting
        │   │   ├── SpeakingConfigPanel.tsx — Target phoneme presets, length presets, and TTS audio tester
        │   │   ├── SubmissionsReview.tsx — Educator review with interactive diagnostic edits & oral speech audio player
        │   │   └── ExportReports.tsx
        │   └── auth/
        │       ├── LoginPage.tsx
        │       └── ForgotPassword.tsx
        ├── hooks/                      — 6 custom React hooks
        ├── store/                      — 4 Zustand state stores
        ├── types/                      — 8 TypeScript type definition modules
        ├── utils/                      — Helper utilities (textSanitizer.ts, phonetics.ts)
        └── pages/                      — 6 route-level page wrappers
```

---

## 6. Database (ERD) {#sec6}

```mermaid
erDiagram
    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar role "STUDENT|TEACHER|ADMIN"
        varchar cefr_level "A1|A2|B1|B2|C1|C2"
        varchar display_alias "nullable, auto: Linguist #ID"
        int streak_count
        date last_active_date
        int freeze_tokens
        timestamp level_up_suggested_at
        timestamp created_at
    }

    API_KEYS {
        bigint id PK
        bigint user_id FK
        varchar provider "GROQ|GEMINI|OPENAI|ANTHROPIC|DEEPSEEK|QWEN|KIMI"
        varchar model_name "Selected AI model ID"
        varchar encrypted_key "AES-256-GCM"
        timestamp created_at
    }

    GROUPS {
        bigint id PK
        varchar name
        bigint teacher_id FK
        timestamp created_at
    }

    GROUP_STUDENTS {
        bigint group_id FK
        bigint student_id FK
        boolean is_active "DEFAULT TRUE (soft delete)"
        timestamp removed_at "nullable"
    }

    TASKS {
        bigint id PK
        varchar type "MCQ|GAP_FILL|ESSAY|REWRITE|OPEN_BRACKETS|SHORT_ANSWER|READING|SPEAKING"
        varchar cefr_level
        varchar grammar_topic
        varchar domain
        text content
        text answer_key
        varchar difficulty "EASY|MEDIUM|HARD|EXPERT"
        bigint created_by FK
        boolean is_template
        timestamp created_at
    }

    TASK_QUESTIONS {
        bigint id PK
        bigint task_id FK
        int question_order
        text question_text
        text correct_answer
        int difficulty "1-4"
        varchar grammar_rule
    }

    TASK_ASSIGNMENTS {
        bigint id PK
        bigint task_id FK
        bigint student_id FK
        bigint assigned_by FK "= student for self-service"
        timestamp due_date
        varchar status "PENDING|IN_PROGRESS|SUBMITTED|GRADED"
        timestamp created_at
    }

    SESSION_STATES {
        bigint id PK
        bigint assignment_id FK
        bigint student_id FK
        int current_question_index
        int current_difficulty "1-4"
        text answers_json
        varchar status "IN_PROGRESS|COMPLETED"
        timestamp started_at
        timestamp last_active_at
    }

    SUBMISSIONS {
        bigint id PK
        bigint assignment_id FK
        bigint student_id FK
        varchar submission_type "TEXT|IMAGE"
        text student_text "extracted text only, NEVER image bytes"
        float ai_score
        text ai_feedback
        float override_score "nullable"
        text teacher_comment "nullable"
        varchar provider_used
        timestamp submitted_at
    }

    PROGRESS_RECORDS {
        bigint id PK
        bigint student_id FK
        varchar grammar_topic
        int total_attempts
        int error_count
        float mastery_score
        timestamp updated_at
    }

    NOTIFICATIONS {
        bigint id PK
        bigint user_id FK
        varchar message
        varchar type "TASK|GRADE|SYSTEM|CONTEXTUAL"
        boolean is_read
        timestamp created_at
    }

    SUBSCRIPTIONS {
        bigint id PK
        bigint user_id FK
        varchar tier "FREE|PREMIUM|EDUCATOR"
        timestamp expires_at
        timestamp created_at
    }

    USAGE_COUNTERS {
        bigint id PK
        bigint user_id FK
        int week_evaluations
        int week_ocr_uploads
        timestamp week_reset_at
    }

    USERS ||--o{ API_KEYS : "has"
    USERS ||--o{ TASKS : "creates"
    USERS ||--o{ GROUPS : "teaches"
    GROUPS ||--o{ GROUP_STUDENTS : "contains"
    USERS ||--o{ GROUP_STUDENTS : "member of"
    TASKS ||--o{ TASK_QUESTIONS : "has"
    TASKS ||--o{ TASK_ASSIGNMENTS : "assigned via"
    USERS ||--o{ TASK_ASSIGNMENTS : "receives"
    TASK_ASSIGNMENTS ||--o| SESSION_STATES : "session"
    TASK_ASSIGNMENTS ||--o| SUBMISSIONS : "result"
    USERS ||--o{ SUBMISSIONS : "submits"
    USERS ||--o{ PROGRESS_RECORDS : "tracked"
    USERS ||--o{ NOTIFICATIONS : "receives"
    USERS ||--o| SUBSCRIPTIONS : "has"
    USERS ||--o| USAGE_COUNTERS : "tracked"
```

---

## 7. REST API {#sec7}

| Method | Path | Role | Description |
|---|---|---|---|
| **Auth** | | | |
| POST | `/api/auth/send-verification-code` | Public | Send 6-digit confirmation code via Gmail SMTP (60s rate-limit cooldown) |
| POST | `/api/auth/register` | Public | Register a new account with verified 6-digit email code and password |
| POST | `/api/auth/login` | Public | Authenticate with email and password → returns JWT |
| POST | `/api/auth/google` | Public | Sign in or register via Google OAuth2 ID Token → returns JWT |
| POST | `/api/auth/refresh` | Cookie | Rotate and refresh the short-lived access token |
| POST | `/api/auth/logout` | Any | Log out and revoke the refresh token in Redis |
| DELETE | `/api/auth/logout-all` | Any | Log out from all active devices |
| POST | `/api/auth/forgot-password` | Public | Request a password reset link |
| **User** | | | |
| GET | `/api/users/me` | Any | Retrieve the current authenticated user's profile |
| PUT | `/api/users/me` | Any | Update user profile details |
| PUT | `/api/users/me/password` | Any | Change account password |
| PUT | `/api/users/{id}/name` | TEACHER | Update displayed roster name/alias for an enrolled student |
| DELETE | `/api/users/me` | Any | Delete account and anonymize data (GDPR Right to Erasure) |
| **Tasks** | | | |
| POST | `/api/tasks/generate` | Any | Generate a new exercise, reading comprehension, essay, or speaking practice task via AI (supports `groupIds` direct assignment, Eco Mode, topic catalog, custom topics) |
| POST | `/api/tasks/preview` | Any | Preview an AI-generated task, reading comprehension passage, or speaking practice text without saving |
| POST | `/api/tasks/custom` | Any | Create a custom manually authored task |
| GET | `/api/tasks` | Any | List accessible tasks and assignments |
| GET | `/api/tasks/{id}` | Any | Retrieve a specific task by ID |
| PUT | `/api/tasks/{id}` | TEACHER | Update an existing task's configuration, questions, and points (creator/admin protected) |
| POST | `/api/tasks/{id}/assign` | TEACHER | Assign a task to one or more student groups with custom points |
| POST | `/api/tasks/template` | TEACHER | Save a task as a reusable template |
| POST | `/api/tasks/{id}/save-template` | TEACHER | Clone an existing task into teacher's reusable template catalog |
| GET | `/api/tasks/generation-status` | Any | Check active generation lease status for concurrent request protection |
| POST | `/api/tasks/takeover` | Any | Take over an active task generation lock from another device session |
| POST | `/api/tasks/explain-sentence` | Any | Request contextual AI grammar breakdown & translation for a sentence |
| **Sessions (CAT)** | | | |
| POST | `/api/sessions/start` | STUDENT | Start a new Computerized Adaptive Test session |
| GET | `/api/sessions/active` | STUDENT | Resume an interrupted adaptive session |
| GET | `/api/sessions/{id}/next-question` | STUDENT | Fetch the next adaptive question |
| POST | `/api/sessions/{id}/answer` | STUDENT | Submit an answer and adjust difficulty |
| POST | `/api/sessions/{id}/complete` | STUDENT | Complete the adaptive test and compute mastery |
| **Submissions** | | | |
| POST | `/api/submissions/text` | STUDENT | Submit text, reading open-ended answers, oral speech transcript diagnostics, or an essay for AI evaluation |
| POST | `/api/submissions/image` | STUDENT | Upload a handwritten homework photo for OCR + AI grading |
| GET | `/api/submissions/my` | STUDENT | List the current student's submissions |
| GET | `/api/submissions/teacher` | TEACHER | Review queue for educator's students (excludes self-practice) |
| GET | `/api/submissions/{id}` | Any | Retrieve detailed grading results for a submission |
| PUT | `/api/submissions/{id}/override` | TEACHER | Override AI score, persist adjusted error highlights/corrections and question item statuses, update diagnostic feedback, and attach teacher comment |
| **Groups** | | | |
| GET | `/api/groups` | TEACHER | List the teacher's student groups |
| GET | `/api/groups/invitations/pending` | STUDENT | List pending cohort invitations awaiting student confirmation |
| POST | `/api/groups/{id}/invitation/accept` | STUDENT | Accept a cohort invitation |
| POST | `/api/groups/{id}/invitation/decline` | STUDENT | Decline a cohort invitation |
| GET | `/api/groups/{id}/tasks` | TEACHER | List tasks assigned to a cohort with completion metrics |
| POST | `/api/groups/{id}/tasks/{taskId}/transfer` | TEACHER | Move or copy an assigned task to another owned cohort |
| POST | `/api/groups` | TEACHER | Create a new student group |
| POST | `/api/groups/{id}/students` | TEACHER | Add a student to a group (or reactivate a soft-deleted student) |
| DELETE | `/api/groups/{id}/students/{uid}` | TEACHER | Remove a student from a group (soft delete) |
| DELETE | `/api/groups/{id}` | TEACHER | Delete a student group |
| **Progress** | | | |
| GET | `/api/progress/me` | STUDENT | Retrieve the current student's grammar mastery analytics |
| GET | `/api/progress/student/{id}` | TEACHER | Retrieve a specific student's progress analytics |
| GET | `/api/progress/group/{id}` | TEACHER | Retrieve aggregated progress analytics for a group |
| **Leaderboard** | | | |
| GET | `/api/leaderboard/group/{id}` | Any (in group) | Retrieve the weekly anonymized ranking within a group |
| **Notifications** | | | |
| GET | `/api/notifications/stream` | Any | Establish a real-time Server-Sent Events (SSE) stream |
| GET | `/api/notifications/unread-count` | Any | Retrieve the count of unread notifications |
| PATCH | `/api/notifications/{id}/read` | Any | Mark a notification as read |
| **Subscriptions** | | | |
| GET | `/api/subscriptions/me` | Any | Retrieve the current subscription tier and status |
| POST | `/api/subscriptions/upgrade` | Any | Upgrade subscription tier (via payment stub) |
| POST | `/api/subscriptions/downgrade` | Any | Downgrade subscription tier |
| GET | `/api/subscriptions/usage` | Any | Retrieve remaining weekly evaluations and OCR uploads |
| **API Keys** | | | |
| GET | `/api/api-keys` | Any | List configured BYOK AI provider keys (masked) |
| POST | `/api/api-keys` | Any | Store and encrypt a new BYOK AI provider key |
| DELETE | `/api/api-keys/{id}` | Any | Delete a stored API key |
| **Export** | | | |
| GET | `/api/export/report/group/{id}` | TEACHER | Export a group performance report (PDF/CSV) |
| GET | `/api/export/report/student/{id}` | TEACHER | Export an individual student performance report (PDF/CSV) |


---

## 8. Frontend — Pages & Navigation {#sec8}

### Routing

| Path | Component | Role | Description |
|---|---|---|---|
| `/` | Landing | Public | Landing page |
| `/login` | LoginPage | Public | Sign In / Registration (Email + Google OAuth2) |
| `/forgot-password` | ForgotPassword | Public | Password reset request page |
| `/privacy` | PrivacyPolicy | Public | Privacy Policy (Zero-Retention OCR RAM-only, AI data security, GDPR/CCPA) |
| `/terms` | TermsOfService | Public | Terms of Service (Academic integrity, educator rights, fair use quotas) |
| `/help` | HelpCenter | Public | Help Center & FAQ with searchable knowledge base and interactive accordions |
| `/student` | Dashboard | STUDENT | Student dashboard with Learning Modules & Practice Modes grid |
| `/student/generate` | GenerateTask | STUDENT | Self-service AI task generator (A1–C2, 9 AI providers + Platform OpenRouter) |
| `/student/task/:taskId` | TaskView | STUDENT | Interactive task completion view |
| `/student/session/:assignmentId?` | AdaptiveSession | STUDENT | Computerized Adaptive Test (CAT) runner & Diagnostic Hub |
| `/student/ocr` | OcrSubmit | STUDENT | Handwritten homework photo upload (Zero-Retention RAM OCR) |
| `/student/essay/:taskId?` | EssayEditor | STUDENT | Essay writing studio with live word count & auto-drafting |
| `/student/review/:submissionId` | AIReview | STUDENT | Detailed AI grading and feedback view |
| `/student/my-units` | MyUnits | STUDENT | Personal task and assignment library |
| `/student/progress` | Progress | STUDENT | Grammar mastery, CEFR matrix, and radar chart analytics |
| `/student/leaderboard` | GroupLeaderboard | STUDENT | Intra-cohort weekly leaderboard |
| `/teacher` | TeacherDashboard | TEACHER | Educator portal overview with Educator Toolkit & Modules |
| `/teacher/groups` | StudentGroups | TEACHER | Student group management, search, CEFR filters, hide toggles, and alias renaming |
| `/teacher/configure` | ConfigureTask | TEACHER | AI task configuration, curriculum & custom topics, point budgeting, and interactive preview editor |
| `/teacher/submissions` | SubmissionsReview | TEACHER | Educator review queue, question-by-question breakdown, inline feedback/advice editor, and score overrides |
| `/teacher/export` | ExportReports | TEACHER | PDF and CSV report exports with comprehensive assigned homework breakdown |
| `/profile` | ProfilePage | Any | User profile, 1-click Role Switcher, CEFR ladder, and BYOK API keys |
| `/subscription` | SubscriptionPage | Any | Subscription plan and quota management |

### Navigation & Real-Time Automated Translation

- **Streamlined Navigation Bar**: Retains key primary links on the top bar while bundling secondary practice modes and educator actions into a clean `More ▾` dropdown menu to prevent visual clutter across screen sizes.
- **Automated External Translation (` Translate ▾`)**: Rather than maintaining fragile, custom translation dictionaries, the platform provides a global translator dropdown directly in the Navbar integrating:
  1. **Google Translate**: In-page automated translation across Russian, Spanish, German, French, Chinese, Arabic, and Turkish.
  2. **Show Original (English)**: Single-click instant reversion restoring the default English interface.

---

## 9. Backend — Layers & Classes {#sec9}

### Layers & Dependencies

```mermaid
flowchart TD
    subgraph Controllers ["Controllers (12)"]
        AC[AuthController]
        UC[UserController]
        TC[TaskController]
        SC[SessionController]
        SUB[SubmissionController]
        GC[GroupController]
        PC[ProgressController]
        NC[NotificationController]
        SUC[SubscriptionController]
        LC[LeaderboardController]
        AKC[ApiKeyController]
        EC[ExportController]
    end

    subgraph Services ["Services (19)"]
        AS[AuthService] --> JS[JwtService]
        US[UserService]
        TS[TaskService] --> AIB[AIBrokerService]
        SS[SessionService]
        SUBS[SubmissionService] --> OCRS[OCRService]
        SUBS --> SCOR[ScoringService]
        SCOR --> AIB
        SUBS --> PS[ProgressService]
        SUBS --> GS_2[GamificationService]
        GroupS[GroupService]
        NS[NotificationService]
        GS_2 --> NS
        SUSC[SubscriptionService] --> PAYS[PaymentService]
        SUSC --> USGS[UsageService]
        EXPS[ExportService]
        AKYS[ApiKeyService] --> ENCS[EncryptionService]
        AIB --> AKYS
        LBS[LeaderboardService]
    end

    Controllers --> Services
```

### Scheduled CRON Jobs

| Class | Cron Expression | Description |
|---|---|---|
| `StreakScheduler` | `0 0 1 * * *` (01:00 daily) | Checks `last_active_date`; consumes a freeze token or resets the streak |
| `UsageResetScheduler` | `0 0 0 * * MON` (00:00 Monday) | Resets `week_evaluations` and `week_ocr_uploads` counters |
| `NotificationScheduler` | `0 0 9 * * *` (09:00 daily) | Sends contextual study reminders (e.g., "Practice recommended for Passive Voice") |

---

## 10. AI — Providers & Prompts {#sec10}

### Providers

| Task | Primary Provider | Free-Tier Strategy | Fallback Chain |
|---|---|---|---|
| Task Generation & Evaluation | **OpenRouter** (`nvidia/nemotron-3.5-lightning:free` with reasoning off, honoring `preferredModel`) | Platform free-tier routing + Gemma 4 fallback | → Groq → Gemini → queue |
| Homework OCR | Tesseract (`tess4j`, local in-memory Zero-Retention) | Unlimited local execution | `OcrException` → HTTP 422 |
| User's Own Key (BYOK & Live Model Selector) | **9 Providers + Live Vendor Model Sync (`/models/:provider`)**:<br/>• OpenRouter (`nvidia/nemotron-3.5-lightning:free` & catalog)<br/>• Z.ai GLM-5 (`glm-5`)<br/>• Google Gemini (`gemini-3.5-flash`, `gemini-3.8-flash`, `gemini-flash-latest`)<br/>• OpenAI (`gpt-6-astra`, `gpt-6.1-sol`, `gpt-6-luna`, `gpt-5.6-sol`, `o4-mini`)<br/>• Anthropic (`claude-fable-5-1`, `claude-opus-5-5`, `claude-sonnet-5-5`, `claude-haiku-5-5`)<br/>• DeepSeek (`deepseek-flash` V4.1, `deepseek-v4-pro` - no geo-block)<br/>• Alibaba Qwen (`qwen3.8-max`, `qwen3.8-flash`, `qwen3.8-27b` - no geo-block)<br/>• Moonshot Kimi (`kimi-k3`, `kimi-k2.7-code` - no geo-block)<br/>• Groq (`qwen/qwen3.8-27b`, `openai/gpt-oss-120b`, `llama-4-maverick`) | Per user's plan | Key failure → HTTP 402 |

> **Cloudflare Edge AI Proxy & Live Model Sync**: To bypass regional IP restrictions and keep model lists up to date with official vendor documentation, outgoing AI requests and model catalog lookups (`/models/:provider`) route through our Cloudflare Worker (`https://ai-proxy.mybsu.online`, `cloudflare-proxy/worker.js`) covering Western providers as well as Z.ai (`/zai/*`). Chinese providers (DeepSeek, Qwen, Kimi) also work directly without geo-restrictions.

### Fallback Chain

```mermaid
flowchart TD
    REQ["AI Request"] --> OWN{"BYOK Key for Selected Provider?"}
    OWN -->|Yes| USER_PROV["User's Selected Provider"]
    USER_PROV -->|OK| DONE["Result Returned"]
    USER_PROV -->|Error| ERR402["402: Check API Key"]

    OWN -->|No / Platform OpenRouter| P1["1. OpenRouter (Default, Reasoning Off)"]
    P1 -->|OK| DONE
    P1 -->|Error| P2["2. Groq"]
    P2 -->|OK| DONE
    P2 -->|Error| P3["3. Google Gemini"]
    P3 -->|OK| DONE
    P3 -->|Fail| QUEUE["503 / Queued"]
```

---

## 11. Subscriptions & Billing (Stub) {#sec11}

### Plans

| Feature | FREE | PREMIUM | EDUCATOR |
|---|---|---|---|
| AI evaluations | 10 / week | Unlimited | Unlimited |
| OCR image uploads | 3 / week | Unlimited | Unlimited |
| CEFR levels | A1, A2, B1, B2 | All (A1–C2) | All (A1–C2) |
| Full progress analytics | No | Yes | Yes |
| Student groups | — | — | Up to 200 students |
| Task deployment | — | — | Yes |
| Grade overrides | — | — | Yes |
| Report exports | — | — | Yes |
| API key integration | — | — | Yes |

### Payment Stub

`PaymentService.processPayment(...)` **always** returns `{success: true, transactionId: "STUB-xxx"}`. (Educator tier configured at `$29.99/mo` via `PricingProperties`).

The error-handling infrastructure is fully implemented:

| Error Code | HTTP Status | Trigger Condition |
|---|---|---|
| `PAYMENT_FAILED` | 402 | Generic payment failure |
| `CARD_DECLINED` | 402 | Card declined by issuer |
| `INSUFFICIENT_FUNDS` | 402 | Insufficient funds |
| `EXPIRED_CARD` | 402 | Payment card has expired |
| `NETWORK_ERROR` | 503 | Payment gateway network timeout |
| `PROVIDER_ERROR` | 503 | Upstream payment provider error |

While the stub never throws these errors during normal operation, both the frontend and `GlobalExceptionHandler` are fully equipped to handle them.

---

## 12. Security {#sec12}

| Threat | Mitigation |
|---|---|
| XSS | Access JWT stored exclusively in JS memory (never in `localStorage`). React auto-escaping and strict CSP headers |
| CSRF | `SameSite=Strict` attribute enforced on the HttpOnly refresh cookie |
| API Key Leakage | AES-256-GCM authenticated encryption; keys are decrypted strictly in RAM for the duration of the outbound request |
| Biometric Privacy | Zero-Retention OCR: `byte[]` processed in RAM → explicitly zeroed (`0x00`) in `finally` → garbage collected |
| Brute-Force Attacks | BCrypt(12) password hashing and Redis rate limiting (10 attempts / 15 minutes) |
| Fake Registration / Bot Spam | 2-step registration with Gmail SMTP: 6-digit confirmation code with 60s cooldown rate-limit and 10-minute expiry |
| Multi-Tenant Data Isolation | Role-Based Access Control (RBAC): teachers can only view active students (`is_active = true`) in their own groups |
| GDPR Compliance | `DELETE /api/users/me`: full erasure of personal data (PII) and anonymization of historical submissions |

### Redis Key Space

| Key Pattern | Type | TTL | Purpose |
|---|---|---|---|
| `refresh_tokens:{userId}:{device}` | STRING | 30 days | SHA-256 hash of the active refresh token |
| `rate_limit:{userId}:ai` | STRING | 24 hours | Daily per-user AI request counter |
| `rate_limit:{userId}:auth` | STRING | 15 minutes | Authentication attempt rate limiter |
| `verification_code:{email}` | STRING | 10 minutes | 6-digit registration confirmation code |
| `verification_cooldown:{email}` | STRING | 60 seconds | Cooldown timer between verification code dispatches |
| `notifications:{userId}` | LIST | 7 days | Pending notification queue for SSE delivery |

---

## 13. DevOps & Deployment {#sec13}

### Local Development Startup

```bash
# 1. Start PostgreSQL and Redis containers
docker compose up -d db redis

# 2. Start Backend API
cd backend && ./gradlew bootRun

# 3. Start Frontend dev server
cd frontend && npm install && npm run dev

# Endpoints: http://localhost:5173 (Frontend), http://localhost:8080 (Backend API)
```

### Docker Compose (Production)

```bash
docker compose up --build
```

Services: `backend` (Java 21 + Tesseract OCR), `frontend` (Nginx PWA), `db` (PostgreSQL 16), `redis` (Redis 7).

---

## 14. Background Workers & Schedulers {#sec14}

Lingua Optima maintains three automated Spring Boot CRON schedulers along with an asynchronous Cloudflare Edge Worker for distributed tasks:

1. **Streak Validation Worker (`StreakScheduler.java`)**:
   - **CRON**: `@Scheduled(cron = "0 0 1 * * *")` (Daily at 01:00 UTC).
   - **Logic**: Inspects all active students via `GamificationService.applyDailyStreakCheck()`. If a student did not complete any learning task or test yesterday:
     - Automatically spends one freeze token (`freezeTokens - 1`) to protect their study streak.
     - If no freeze tokens remain, resets their streak counter (`streakCount = 0`).

2. **Weekly Quota Reset Worker (`UsageResetScheduler.java`)**:
   - **CRON**: `@Scheduled(cron = "0 0 0 * * MON")` (Weekly Mondays at 00:00 UTC).
   - **Logic**: Calls `UsageService.resetWeeklyCounters()`. Resets all free-tier evaluation (`weekEvaluations`) and handwriting OCR (`weekOcrUploads`) counters to zero.

3. **Contextual Diagnostic Reminder Worker (`NotificationScheduler.java`)**:
   - **CRON**: `@Scheduled(cron = "0 0 9 * * *")` (Daily at 09:00 UTC).
   - **Logic**: Scans `ProgressRecord` entries across all registered students. Identifies grammar topics where mastery is below 60% (`masteryScore < 0.6`) and dispatches tailored contextual notifications via SSE encouraging students to generate focused practice exercises.

4. **Cloudflare Edge Background Worker (`cloudflare-proxy/worker.js`)**:
   - Deployed at `https://ai-proxy.mybsu.online`.
   - **Live Vendor Documentation Scraping (`GET /models/:provider`)**: Automatically scrapes public documentation pages of major AI providers (Google, OpenAI, Anthropic, Groq, DeepSeek, Alibaba, Moonshot) with 1-hour Cloudflare edge caching, dynamically injecting newly released models into the frontend selector.
   - **Transparent Reverse-Proxying**: Routes requests through Cloudflare's US/EU edge IPs, strips identifying client headers, and prevents regional GeoIP blocking.

---

## 15. Role Switching & Cohort Management {#sec15}

### Workspace Overlay Architecture (Student Mode vs. Educator Mode)
Rather than treating Student and Teacher as mutually exclusive, locking database identities, Lingua Optima employs a **dual-persona workspace overlay architecture**:
- **Instant Workspace Switching**: Users can switch between **Student Mode** and **Educator Mode** on demand via `PUT /api/users/me` with `{"role": "TEACHER"}` or `{"role": "STUDENT"}`.
- **Cross-Persona Access Without Friction**: Educators retain full permissions to generate personal tasks, complete self-practice essays (`/api/submissions/text`), upload handwriting scans (`/api/submissions/image`), and take Computerized Adaptive Tests (`/api/sessions/**`) without facing 403 Forbidden errors.
- **Strict Submission Queue Isolation**:
  - **Personal Practice Queue (`GET /api/submissions/me`)**: Contains only the user's personal learning submissions created while solving tasks as a student.
  - **Educator Review Queue (`GET /api/submissions/teacher`)**: Strictly queries homework submitted by students enrolled in the teacher's cohorts or assigned tasks (`s.student.id != :teacherId`). An educator's own student practice submissions are completely prevented from leaking into their review queue, ensuring an educator can never grade or override their own practice attempts.

### Intra-Group Leaderboards & Nicknames
- **Cohort Privacy Enforcement**: Global leaderboards across unaffiliated users are disabled. Leaderboards (`GET /api/leaderboard/group/{id}`) are strictly computed within individual teacher-led study groups.
- **Customizable Nicknames**: Students can set a custom display pseudonym (`displayAlias`) in their profile settings. If unset, it gracefully defaults to their actual legal full name (`fullName`), completely replacing generic masked IDs (such as `Linguist #...`).
- **Progress Tracking Metrics**: Leaderboard rankings compute:
  - **Weekly Points**: Sum of evaluation scores earned Monday 00:00 through Sunday 23:59.
  - **Cohort Task Completion**: Number of teacher-assigned tasks submitted (`completedTasks / totalTasks`) alongside visual percentage progress bars (`completionRate`).
  - **Average Score**: Mean percentage score across all cohort submissions.
  - **Study Streak**: Consecutive active learning days protected by freeze tokens.

### Study Cohort (Group) Lifecycle
1. **Cohort Creation**: Educators create a group via `POST /api/groups` (`{"name": "Upper-Intermediate Group A"}`). The system generates a unique invite code.
2. **Student Enrollment**: Educators enroll students by email (`POST /api/groups/{id}/students` with `{"email": "student@domain.com"}`).
   - When added, the student receives an interactive notification with Accept/Decline actions (`/api/groups/invitations/{id}/accept`).
   - If the student was previously enrolled and removed, the system restores their membership and unhides their historical submissions.
3. **Soft Deletion**: Removing a student (`DELETE /api/groups/{id}/students/{studentId}`) sets `is_active = false`. The student's past submissions are safely hidden from the teacher's group view while protecting student privacy.
4. **Task Deployment**: Educators deploy AI-customized tasks to their cohorts via `POST /api/tasks/{id}/assign` with target group IDs and optional due dates. Students receive instant in-app notifications.
5. **Teacher Score Overrides**: Educators review AI assessments and adjust grades via `POST/PUT /api/submissions/{id}/override` (`{"overrideScore": 95.0, "teacherComment": "..."}`).
   - The response preserves the initial AI evaluation (`score`) while updating `effectiveScore: 95.0`, allowing the UI to display clear teacher feedback.
6. **Academic Export**: Educators can download individual student or cohort performance reports in PDF or CSV formats (`GET /api/export/student/{id}?format=csv|pdf`). Strict authorization checks verify that the requester is the student, an admin, or the teacher of an active group containing that student, completely preventing IDOR access.

---

## 16. CEFR Progression Ladder & Placement {#sec16}

Lingua Optima supports the complete 6-level Common European Framework of Reference for Languages (**CEFR**) scale:

| Level | CEFR Designation | Target Competency & Grammar Scope |
|---|---|---|
| **A1** | Beginner | Present Simple, to be, basic pronouns, daily routines, foundational vocabulary |
| **A2** | Elementary | Past Simple, Present Continuous, comparative adjectives, modal verbs for permission |
| **B1** | Intermediate | Present Perfect, conditionals (0 & 1), passive voice basics, relative clauses |
| **B2** | Upper-Intermediate | Mixed conditionals, indirect questions, passive forms, advanced phrasal verbs |
| **C1** | Advanced | Inversion, subjunctive mood, cleft sentences, nuanced idiom and discourse markers |
| **C2** | Mastery | Native-like stylistic variations, subtle irony, archaic structures, complex rhetoric |

### Placement & Progression Mechanics
- **Default Starting Level**: Every new account starts at **A1 Beginner** by default, ensuring all foundational grammar skills are systematically covered. Users can also select their starting proficiency upon registration.
- **Adaptive CAT Testing**: Computerized Adaptive Testing dynamically adjusts question difficulty between scale 1 (EASY) and 5 (EXPERT) based on student performance in real time. Sessions can be started either with an assignment ID or directly with a task ID.
- **Automated Level-Up Recommendations**: When a student demonstrates mastery (`masteryScore >= 85%`) across at least 80% of the grammar topics for their current level, the system triggers a level-up prompt.
- **Confirmation Endpoint**: The student confirms promotion via `POST /api/progress/level-up/confirm`, which advances their level (e.g. A1 → A2) and returns the updated `User` profile directly to update the UI without delay.

---

## Project Documentation and Materials

| Document | Format | Description |
|---|---|---|
| [Interactive Project Presentation (Pitch Deck)](presentation.html) | HTML | Interactive presentation of the concept, business model, UI/UX, and system architecture |
| [README.md (Main Document)](./README.md) | Markdown | Master index, general guide, and consolidated system specification |
| [SHARED_CLIENT.md](./SHARED_CLIENT.md) | Markdown | Shared Java 17 domain DTOs, OkHttp REST/SSE transport, phonetics, and analytics |
| [BACKEND.md](./BACKEND.md) | Markdown | Detailed breakdown of all Java classes, complete REST API table, ERD, Redis, CRON jobs, and exceptions |
| [FRONTEND.md](./FRONTEND.md) | Markdown | React components, custom hooks, Zustand stores, routing, PWA, and design system |
| [DESKTOP.md](./DESKTOP.md) | Markdown | Java 21 Swing desktop workstation, panels, fat JAR build, and headless verification |
| [MOBILE.md](./MOBILE.md) | Markdown | Native Android / Kotlin Jetpack Compose Material 3 app, offline queue, and APK build |
| [AUDIT_LOGGING.md](./AUDIT_LOGGING.md) | Markdown | Structured JSON action audit logging, SLF4J MDC request tracing, and security events |
| [AI_INTEGRATION.md](./AI_INTEGRATION.md) | Markdown | AI providers, prompt templates, fallback chain, caching, OCR pipeline, and CAT algorithm |
| [DEVOPS.md](./DEVOPS.md) | Markdown | Docker Compose, Dockerfiles, CI/CD, Flyway migrations, monitoring, and security checklist |
| [Doxygen Generated API Reference](index.html) | HTML (Doxygen) | Automatically compiled Doxygen reference for all modules, classes, and functions |

---

## License and Copyright

Copyright (c) 2026 Maksim Manastyrski. All rights reserved.
Licensed under the **[MIT License](../LICENSE)**.
See the [LICENSE](../LICENSE) file in the project root for full terms and conditions.
