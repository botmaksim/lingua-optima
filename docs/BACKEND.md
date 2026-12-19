# Lingua Optima: Backend Documentation

> **Documentation Navigation**: [Main Overview (README.md)](./README.md) | [Shared Client (SHARED_CLIENT.md)](./SHARED_CLIENT.md) | [Backend (BACKEND.md)](./BACKEND.md) | [Frontend (FRONTEND.md)](./FRONTEND.md) | [Desktop Swing (DESKTOP.md)](./DESKTOP.md) | [Mobile Android (MOBILE.md)](./MOBILE.md) | [AI & OCR (AI_INTEGRATION.md)](./AI_INTEGRATION.md) | [DevOps (DEVOPS.md)](./DEVOPS.md) | **[Open Presentation (presentation.html)](./presentation.html)** | [Doxygen HTML](index.html)

This is a comprehensive guide to the server-side (Backend) architecture of the Lingua Optima platform — an AI-powered English language mastery service.

## Tech Stack
- **Java 21**
- **Spring Boot 3**
- **Spring Security (JWT)**
- **Spring Data JPA (Hibernate)**
- **PostgreSQL 16**
- **Redis 7**

---

## Key Design Decisions

> **IMPORTANT:** The following architectural decisions are strictly enforced across the system.

1. **NO global leaderboard.** Only an intra-group leaderboard within a specific teacher's student group is provided.
2. **Soft delete from group.** When a student is removed from a group, the teacher can NO LONGER view their historical submissions (they are hidden from group queries). However, if the student is later re-added to the same group, their submission history is RESTORED and becomes visible again. Soft deletion is implemented via the `group_students` table columns `is_active` and `removed_at`.
3. **Payment is a MOCK STUB.** All surrounding billing logic operates end-to-end (error handling infrastructure, subscription tiers, upgrades/downgrades), while the actual payment processor (`PaymentService` stub) always returns a successful status (`success`). This is designed for testing. Error codes (`PAYMENT_FAILED`, `CARD_DECLINED`, `INSUFFICIENT_FUNDS`, `EXPIRED_CARD`, `NETWORK_ERROR`, `PROVIDER_ERROR`) are fully supported by the exception and response pipeline, though the stub never returns them in normal execution.
4. **Subscription tiers & Token Quotas (`app.pricing`):**
    - `FREE`: 50,000 AI tokens/week, 10 evaluations/week, 3 OCR uploads/week, CEFR levels A1–B2.
    - `PREMIUM`: 1,000,000 AI tokens/week, unlimited evaluations and OCR uploads, all CEFR levels (A1–C2), priority queue.
    - `EDUCATOR` ($29.99/mo): 10,000,000 AI tokens/week, unlimited evaluations/OCR, cohorts up to 200 members, task deployment, manual grade overrides, date-range academic report exports, and BYOK access.
    - All pricing parameters, token caps, and quota limits are centralized in `PricingProperties.java` (`@ConfigurationProperties(prefix = "app.pricing")`) in `application.yml` without hardcoded constants.
    - **Authorization & Anti-IDOR Guardrails:** `SubmissionService.getMySubmissions` strictly returns the caller's own submissions for all roles; `SubmissionService.overrideScore` / `getSubmissionById`, `ProgressController`, and `TaskService.updateTask` enforce teacher/cohort/creator ownership; `UserService`/`AuthService` block `ADMIN` self-elevation; `GroupService.getGroupsForTeacher` hides student PII when invoked by `STUDENT`.
5. **Self-service tasks:** When a student independently generates a task for themselves, the system automatically creates a `TaskAssignment` entity with the `assigned_by` field pointing to the student themselves (self-assignment).
6. **Session resume:** `GET /api/sessions/active` returns the user's current unfinished adaptive testing session (if one exists).
7. **OCR error handling:** `OcrException` is translated into an HTTP 422 response with a clear, user-friendly diagnostic message.
8. **Zero-Retention OCR:** Uploaded image bytes are processed exclusively in volatile memory (RAM) and are never persisted to disk.
9. **AI keys encryption:** User-supplied BYOK AI provider keys are encrypted using AES-256-GCM before being persisted to the database.
10. **JWT configuration:** The access token is valid for 15 minutes. The refresh token is valid for 30 days (stored in an `HttpOnly` cookie), and its SHA-256 hash is stored in Redis to support immediate server-side revocation.
11. **Email Verification on Registration:** Traditional email/password registration mandates a 2-step confirmation workflow. A 6-digit verification code is generated with `SecureRandom` and emailed via Gmail SMTP (`EmailService`). Codes are protected with a 60-second rate-limiting cooldown and 10-minute expiry in Redis. Google OAuth2 registration remains streamlined and bypasses manual code entry.
12. **Sentence-by-Sentence Evaluation & AI Gap Analysis:** Every submission across all task formats (MCQ, Gap-Fill, Rewrite, Short-Answer, Essay, OCR Image, and Adaptive CAT) is enriched with structured sentence-by-sentence comparisons (student answer vs. correct answer, status badge, grammar rule, and detailed pedagogical explanation). An AI diagnostic summary provides strengths, weaknesses, personalized tips, and 1-click suggested next practice topics.
13. **Task Repeatability for Mastery:** In line with deliberate practice pedagogy, tasks remain permanently replayable in the catalog. After submission, historical scores are recorded, but students can retry any task at any time to turn weaknesses into strengths.
14. **Teacher Override Mastery Integrity (`adjustFromOverride`):** When an educator reviews and overrides a student's homework grade in `SubmissionService.overrideScore`, the student's attempt counter in `ProgressRecord` is preserved (not doubled). The error counter is adjusted by the delta $\Delta = \text{newErrors} - \text{oldErrors}$, correctly recalculating topic mastery without artificial attempt inflation.
15. **Sentence AI Explainer Endpoint (`POST /api/tasks/explain-sentence`):** Provides pedagogical, real-time sentence explanations containing natural Russian translation, grammatical tense and syntactic breakdown, key vocabulary, and focused explanations without AI filler.
16. **Cohort Task Library Cloning (`POST /api/tasks/{id}/save-template`):** Allows educators to clone any active or cohort-assigned task into their personal curriculum catalog as a reusable template (`isTemplate = true`), deep-copying all questions, choices, rules, and answer keys.
17. **Task Studio Live In-Place Editing (`PUT /api/tasks/{id}`):** Allows educators to customize and update existing assignments in place without redeploying. Reconstructs questions and answer keys directly while preserving existing student progress relationships.

---

## Complete File Structure

```text
backend/
├── build.gradle
├── settings.gradle
├── Dockerfile
├── src/main/java/com/linguaoptima/api/
│   ├── LinguaOptimaApplication.java
│   │
│   ├── config/
│   │   ├── SecurityConfig.java        — Spring Security filter chain, permits ASYNC & ERROR dispatchers for SSE, CORS, JWT filter
│   │   ├── ActionAuditFilter.java     — High-precedence audit JSON logger & MDC trace filter (falls back to MDC identity)
│   │   ├── JwtAuthenticationFilter.java — OncePerRequestFilter: extracts Bearer token, validates, populates SecurityContext & MDC
│   │   ├── PricingProperties.java     — @ConfigurationProperties(prefix = "app.pricing") externalized tier caps, $29.99 Educator rate, and token quotas
│   │   ├── RedisConfig.java           — RedisTemplate, connection factory, serializers
│   │   ├── CorsConfig.java            — Allowed origins (localhost:5173 dev, production domain)
│   │   ├── SchedulingConfig.java      — @EnableScheduling
│   │   └── WebConfig.java             — Multipart file size limit (10MB)
│   │
│   ├── controller/
│   │   ├── AuthController.java        — POST /register, /login, /google, /refresh, /logout, /logout-all, /forgot-password, /send-verification-code
│   │   ├── UserController.java        — GET /me, PUT /me, PUT /me/password, DELETE /me (GDPR)
│   │   ├── TaskController.java        — POST /generate, /preview, /{id}/assign, /{id}/save-template, /template, /custom, /takeover, /explain-sentence; GET /, /{id}, /generation-status; PUT /{id}
│   │   ├── CurriculumController.java  — GET /curriculum/catalog, /curriculum/pronunciation-packs (CEFR pronunciation packs with minimal pairs)
│   │   ├── SessionController.java     — POST /start; GET /active, /{id}/next-question; POST /{id}/answer, /{id}/complete
│   │   ├── SubmissionController.java  — POST /text, /image; GET /{id}, /my, /teacher; PUT /{id}/override
│   │   ├── GroupController.java       — GET /, /{id}, /invitations/pending, /{id}/tasks; POST /, /{id}/students, /{id}/invitation/{accept,decline}, /{id}/tasks/{taskId}/transfer; DELETE /{id}/students/{uid}, /{id}
│   │   ├── ProgressController.java    — GET /me, /student/{id}, /group/{id}
│   │   ├── NotificationController.java — GET /stream (SSE), /unread-count, /; PATCH /{id}/read, PATCH /read-all
│   │   ├── SubscriptionController.java — GET /me; POST /upgrade, /downgrade; GET /usage
│   │   ├── CustomCurriculumController.java — GET /, POST /, DELETE /{id} (teacher custom rules and vocabulary sets)
│   │   ├── ApiKeyController.java      — GET /, POST /, DELETE /{id}
│   │   ├── LeaderboardController.java — GET /group/{groupId} (group-only leaderboard, NO global)
│   │   └── ExportController.java      — GET /report/group/{id} (?format, ?from, ?to), /report/student/{id}, /report/group/{id}/preview (?from, ?to)
│   │
│   ├── dto/
│   │   ├── request/
│   │   │   ├── RegisterRequest.java    — email, password, fullName, role
│   │   │   ├── LoginRequest.java       — email, password
│   │   │   ├── GoogleAuthRequest.java  — credential, role
│   │   │   ├── TaskParamsRequest.java  — cefrLevel, grammarTopic, domain, taskType, difficulty, ecoMode, groupIds[], dueDate, maxAttempts, readingTitle, readingLength, readingParagraphs, mcqQuestionsCount, mcqPoints, trueFalseQuestionsCount, trueFalsePoints, openQuestionsCount, openPoints, speakingTitle, targetSounds, speakingLength, pronunciationPackId, speakingMode (TEXT | SITUATION)
│   │   │   ├── AssignTaskRequest.java  — groupIds[], dueDate, maxAttempts
│   │   │   ├── TransferTaskRequest.java — targetGroupId, keepInSource, dueDate, maxAttempts
│   │   │   ├── TextSubmissionRequest.java — text, assignmentId, type (GRAMMAR/ESSAY)
│   │   │   ├── OverrideRequest.java    — overrideScore, teacherComment, feedback, corrections[], items[]
│   │   │   ├── AnswerRequest.java      — questionId, answer
│   │   │   ├── CreateGroupRequest.java — name
│   │   │   ├── AddStudentRequest.java  — email
│   │   │   ├── CreateApiKeyRequest.java — provider, rawKey
│   │   │   ├── UpgradeRequest.java     — targetTier, paymentToken (stub)
│   │   │   ├── ChangePasswordRequest.java — oldPassword, newPassword
│   │   │   └── ForgotPasswordRequest.java — email
│   │   │
│   │   └── response/
│   │       ├── TokenResponse.java     — accessToken, user info
│   │       ├── UserResponse.java      — id, email, fullName, role, cefrLevel, displayAlias, streakCount
│   │       ├── TaskResponse.java      — id, type, cefrLevel, content, questions
│   │       ├── GroupTaskResponse.java — taskId, type, cefrLevel, grammarTopic, domain, totalPoints, dueDate, maxAttempts, assignedStudentCount, completedStudentCount, avgScore, createdAt
│   │       ├── QuestionResponse.java  — id, questionText, options (for MCQ), difficulty
│   │       ├── AnswerFeedbackResponse.java — isCorrect, correctAnswer, explanation, newDifficulty
│   │       ├── PronunciationPackResponse.java — packId, name, cefrLevel, targetSounds, description, drillWords, minimalPairs
│   │       ├── MinimalPairDto.java    — word1, word2, sound1, sound2, explanation
│   │       ├── CustomCurriculumResponse.java — id, type, title, content, cefrLevel, isSharedByTeacher, authorName, createdAt
│   │       ├── SubmissionResultResponse.java — originalText, items, corrections, score, feedback, rubric breakdown, aiAnalysis
│   │       ├── SubmissionItemResponse.java — questionNumber, sentence, studentAnswer, correctAnswer, isCorrect, isSkipped, explanation, grammarRule, points, options
│   │       ├── SentenceCorrectionResponse.java — original, corrected, explanation, grammarRule
│   │       ├── AiAnalysisResponse.java — summary, weaknesses[], strengths[], recommendations, suggestedTopics[], attemptedCount, correctCount, totalQuestions, skippedCount, attemptAccuracy
│   │       ├── ProgressResponse.java  — grammarTopic, totalAttempts, errorCount, masteryScore
│   │       ├── GroupResponse.java     — id, name, studentCount, avgScore
│   │       ├── LeaderboardEntryResponse.java — rank, displayAlias, weeklyScore, cefrLevel
│   │       ├── SubscriptionResponse.java — tier, expiresAt, usageRemaining
│   │       ├── UsageResponse.java     — weekEvaluations (used), weekOcrUploads (used), limits
│   │       ├── NotificationResponse.java — id, message, type, isRead, createdAt
│   │       ├── PaymentResultResponse.java — success, transactionId, errorCode, errorMessage
│   │       └── ErrorResponse.java     — status, message, timestamp, errors[]
│   │
│   ├── domain/
│   │   ├── User.java                  — id, email, passwordHash, fullName, role, cefrLevel, displayAlias, streakCount, lastActiveDate, freezeTokens, levelUpSuggestedAt, createdAt
│   │   ├── ApiKey.java                — id, user, provider (enum), encryptedKey, createdAt
│   │   ├── Task.java                  — id, type, cefrLevel, grammarTopic, domain, content, answerKey, difficulty, createdBy, isTemplate, createdAt
│   │   ├── TaskQuestion.java          — id, task, questionOrder, questionText, correctAnswer, difficulty (1-4), grammarRule
│   │   ├── TaskAssignment.java        — id, task, student, assignedBy, dueDate, status (PENDING/IN_PROGRESS/SUBMITTED/GRADED), createdAt
│   │   ├── SessionState.java          — id, assignment, student, currentQuestionIndex, currentDifficulty, answersJson, status (IN_PROGRESS/COMPLETED), startedAt, lastActiveAt
│   │   ├── Submission.java            — id, assignment, student, submissionType (TEXT/IMAGE), studentText, aiScore, aiFeedback, overrideScore, teacherComment, providerUsed, submittedAt
│   │   ├── ProgressRecord.java        — id, student, grammarTopic, totalAttempts, errorCount, masteryScore, updatedAt
│   │   ├── Group.java                 — id, name, teacher, createdAt, groupStudents
│   │   ├── Notification.java          — id, user, message, type (TASK/GRADE/SYSTEM/CONTEXTUAL), isRead, createdAt
│   │   ├── Subscription.java          — id, user, tier (FREE/PREMIUM/EDUCATOR), expiresAt, createdAt
│   │   ├── CustomCurriculumEntry.java — id, user, curriculumType (RULE/VOCABULARY), title, content, cefrLevel, topic, createdAt
│   │   ├── UsageCounter.java          — id, user, weekEvaluations, weekOcrUploads, weekResetAt
│   │   └── enums/
│   │       ├── Role.java              — STUDENT, TEACHER, ADMIN
│   │       ├── CefrLevel.java         — A1, A2, B1, B2, C1, C2 (Complete 6-level CEFR scale)
│   │       ├── TaskType.java          — MCQ, GAP_FILL, ESSAY, REWRITE, OPEN_BRACKETS, SHORT_ANSWER, READING, SPEAKING
│   │       ├── DifficultyLevel.java   — EASY, MEDIUM, HARD, EXPERT
│   │       ├── SubmissionType.java    — TEXT, IMAGE
│   │       ├── AssignmentStatus.java  — PENDING, IN_PROGRESS, SUBMITTED, GRADED
│   │       ├── SubscriptionTier.java  — FREE, PREMIUM, EDUCATOR
│   │       ├── AIProvider.java        — OPENROUTER, ZAI, GROQ, GEMINI, OPENAI, ANTHROPIC, DEEPSEEK, QWEN, KIMI
│   │       ├── NotificationType.java  — TASK, GRADE, SYSTEM, CONTEXTUAL
│   │       └── PaymentErrorCode.java  — PAYMENT_FAILED, CARD_DECLINED, INSUFFICIENT_FUNDS, EXPIRED_CARD, NETWORK_ERROR, PROVIDER_ERROR
│   │
│   ├── repository/
│   │   ├── UserRepository.java        — findByEmail(), existsByEmail()
│   │   ├── ApiKeyRepository.java      — findByUserAndProvider(), findAllByUser()
│   │   ├── TaskRepository.java        — findByCreatedBy(), findTemplates()
│   │   ├── TaskQuestionRepository.java — findByTaskIdOrderByQuestionOrder()
│   │   ├── TaskAssignmentRepository.java — findByStudentAndStatus(), findByTaskId(), findByStudentAndTask()
│   │   ├── SessionStateRepository.java — findByStudentAndStatus(IN_PROGRESS)
│   │   ├── SubmissionRepository.java  — findByStudent(), findByAssignment(), findByAssignmentStudentInAndAssignmentTaskIn()
│   │   ├── ProgressRecordRepository.java — findByStudent(), findByStudentAndGrammarTopic(), findByStudentAndMasteryScoreLessThan()
│   │   ├── GroupRepository.java       — findByTeacher(), findByTeacherAndStudentsContaining()
│   │   ├── CustomCurriculumRepository.java — findByUserAndCurriculumTypeOrderByCreatedAtDesc()
│   │   ├── NotificationRepository.java — findByUserAndIsReadFalse(), countByUserAndIsReadFalse()
│   │   ├── SubscriptionRepository.java — findByUser()
│   │   └── UsageCounterRepository.java — findByUser()
│   │
│   ├── service/
│   │   ├── AuthService.java           — register() (verifies 6-digit code), login(), googleLogin(), refreshToken(), logout(), logoutAll(), forgotPassword(), sendRegistrationVerificationCode()
│   │   ├── EmailService.java          — sendVerificationCodeEmail(to, code) — HTML email dispatch via Spring Boot Starter Mail & SMTP
│   │   ├── JwtService.java            — generateToken(15min), generateRefreshToken(30d), extractEmail(), isTokenValid()
│   │   ├── UserService.java           — getCurrentUser(), updateUser(), changePassword(), deleteAccount() (GDPR cascade)
│   │   ├── TaskService.java           — generateTask() (calls AIBroker), previewTask() (no save), assignTask() (creates TaskAssignments + notifications), saveAsTemplate(), getTasksForUser()
│   │   ├── SessionService.java        — startSession() (abandons stale IN_PROGRESS sessions, blocks ESSAY/SPEAKING, resolves totalQuestions), getNextQuestion() (closest-difficulty non-repeating IRT selection across tiers 1–4), submitAnswer() (bounded by pool size up to 10), completeSession() (idempotent, creates Submission), abandonSession(), getActiveSession()
│   │   ├── SubmissionService.java     — submitText() (supports taskId), submitImage() (calls OCR then Scoring), overrideScore()
│   │   ├── ScoringService.java        — scoreGrammarTask() (compares with answerKey via AI), scoreEssay() (rubric: TA, Coherence, LR, GR)
│   │   ├── OCRService.java            — extractText(byte[]) via Tesseract (tess4j), zero-retention RAM wipe. Throws OcrException on failure.
│   │   ├── ProgressService.java       — updateFromSubmission(), updateFromOverride(), getGapsForStudent(), getGroupProgress(), checkCefrLevelUp(), confirmLevelUp()
│   │   ├── GroupService.java          — createGroup(), addStudent(), removeStudent() (soft-delete), getGroupsForTeacher() (marks surplus locked groups on downgrade), deleteGroup()
│   │   ├── NotificationService.java   — send(), sendToGroup(), getUnreadCount(), markAsRead(), markAllAsRead(), SSE emitter management
│   │   ├── CustomCurriculumService.java — getCustomEntries(), saveCustomEntry() (enforces tier quotas for custom rules/vocab), deleteCustomEntry(), shared teacher curriculum resolution for enrolled students
│   │   ├── PronunciationPackService.java — getPacksByCefrLevel(), getAllPacks(), getPackById(). Loads structured phonetics/pronunciation_packs.json resource with drill words and minimal pair contrasts
│   │   ├── GenerationProtectionService.java — validateDeviceBinding() (12h device TTL), acquireExclusiveGenerationLease() (90s concurrency=1 lock)
│   │   ├── GamificationService.java   — onSubmissionCompleted() (streak +1, freeze token every 7 days), applyDailyStreakCheck() (called by scheduler)
│   │   ├── SubscriptionService.java   — getSubscription(), upgrade() (calls PaymentService), downgrade() (locks surplus cohorts without data deletion), checkQuota(), isFeatureAllowed()
│   │   ├── PaymentService.java        — processPayment() — STUB: always returns success. Has full PaymentResult with transactionId and error handling infrastructure.
│   │   ├── UsageService.java          — incrementEvaluation(), incrementOcr(), getRemainingUsage(), resetWeeklyCounters() (called by scheduler)
│   │   ├── ExportService.java         — generateGroupReport(format), generateStudentReport(format) — PDF via OpenPDF, CSV via OpenCSV with strict IDOR protection. Streamed, not persisted.
│   │   ├── ApiKeyService.java         — saveKey(encrypt + modelName), getDecryptedKey(), deleteKey()
│   │   ├── EncryptionService.java     — encrypt(AES-256-GCM), decrypt(). Key from env variable.
│   │   ├── LeaderboardService.java    — getGroupLeaderboard(groupId) — queries submissions within group for current week, returns ranked list
│   │   └── ai/
│   │       ├── AIBrokerService.java    — generateTaskContent(), scoreEssay(), checkGrammar() via unified executeAiCall(). Platform default OpenRouter (`nvidia/nemotron-3.5-lightning:free`, 25s retry guard) with Groq/Gemini fallback; BYOK exact-provider isolation + automatic geo-block US edge proxy retry (`app.ai.proxy-base-url`).
│   │       ├── AIProvider.java        — Interface: complete(prompt) → String, isConfigured(), getProviderName()
│   │       ├── AbstractOpenAICompatibleProvider.java — Shared OpenAI-compatible HTTP/JSON/auth/blank-content-guard base for 7 providers
│   │       ├── OpenRouterProvider.java — Platform default hub with reasoning minimization (`effort: "none"`), `google/gemma-4-26b-a4b-it:free` fallback & per-request model override
│   │       ├── ZaiProvider.java        — Z.ai GLM-5 OpenAI-compatible implementation
│   │       ├── GroqProvider.java       — Implements OpenAI-compatible REST client for Groq API (fallback & BYOK)
│   │       ├── GeminiProvider.java     — Secondary fallback & BYOK REST client for Google Gemini (`gemini-3.5-flash` & model override)
│   │       ├── OpenAIProvider.java     — OpenAI GPT-6 / o4-mini BYOK provider
│   │       ├── AnthropicProvider.java  — Anthropic Claude 5.x REST client (BYOK)
│   │       ├── DeepSeekProvider.java   — DeepSeek V4.1 Flash / V4 Pro BYOK provider
│   │       ├── QwenProvider.java       — Alibaba Qwen 3.8 Max / Flash BYOK provider
│   │       └── KimiProvider.java       — Moonshot Kimi K3 / K2.7 BYOK provider
│   │
│   ├── scheduler/
│   │   ├── StreakScheduler.java        — @Scheduled(cron='0 0 1 * * *') daily: check last_active_date, apply freeze or reset streak
│   │   ├── UsageResetScheduler.java   — @Scheduled(cron='0 0 0 * * MON') weekly Monday: reset usage_counters
│   │   └── NotificationScheduler.java — @Scheduled(cron='0 0 9 * * *') daily 9AM: contextual notifications for weak topics (mastery < 0.6)
│   │
│   ├── exception/
│   │   ├── GlobalExceptionHandler.java — @ControllerAdvice, handles all exceptions, returns ErrorResponse
│   │   ├── OcrException.java          — 422: 'Image is unclear, please try again'
│   │   ├── AIServiceException.java    — 503: 'AI service temporarily unavailable'
│   │   ├── QuotaExceededException.java — 429: 'Weekly evaluation limit reached'
│   │   ├── PaymentException.java      — 402: payment-related errors (CARD_DECLINED etc.)
│   │   ├── ResourceNotFoundException.java — 404
│   │   ├── UnauthorizedException.java — 401
│   │   └── ForbiddenException.java    — 403: wrong role or not group member
│   │
│   └── util/
│       ├── PromptTemplates.java       — Anti-echo hardened prompt templates for task generation, essay scoring, and grammar checking
│       └── CefrTopicRegistry.java     — Static map of CEFR levels to grammar topics and domains
│
├── src/main/resources/
│   ├── application.yml                — DB, Redis, JWT secret, AI keys config
│   ├── application-dev.yml
│   └── application-prod.yml
│
└── src/test/java/com/linguaoptima/api/
    ├── controller/                    — Controller unit tests
    ├── scheduler/                     — Scheduler unit tests
    └── service/                       — Service unit tests with 100% coverage
```

---

## 1. Layer Architecture

Diagram illustrating the interaction between core backend layers and external services.

```mermaid
flowchart TD
    Client["Client\n(Web/Mobile)"] --> Controller["Controller Layer\n(REST APIs)"]
    Controller --> Security["Security Filter Chain\n(JwtAuthenticationFilter)"]
    Security --> Controller
    
    Controller --> Service["Service Layer"]
    
    Service --> AuthService
    Service --> TaskService
    Service --> SessionService
    Service --> SubmissionService
    Service --> GroupService
    Service --> AIBrokerService
    Service --> PaymentService
    
    AuthService --> JwtService
    TaskService --> AIBrokerService
    TaskService --> NotificationService
    SessionService --> ScoringService
    SubmissionService --> OCRService
    SubmissionService --> ScoringService
    
    Service --> Repository["Repository Layer\n(Spring Data JPA)"]
    Service --> Cache["Redis\n(Cache & Tokens)"]
    
    Repository --> DB[("PostgreSQL 16")]
    
    AIBrokerService --> Providers["AI Providers\n(OpenRouter, Z.ai, Groq, Gemini, OpenAI, Anthropic, DeepSeek, Qwen, Kimi)"]
    OCRService --> Tesseract["Tesseract\n(tess4j)"]
```

---

## 2. Complete REST API

Reference table of all backend endpoints, required roles, request payloads, and response types.

| Controller | Method | Path | Auth | Role | Request Body | Response | Description |
|---|---|---|---|---|---|---|---|
| **Auth** | POST | `/api/auth/send-verification-code` | No | ALL | `SendVerificationCodeRequest` | 200 OK | Send 6-digit confirmation code to email (60s cooldown rate-limit) |
| **Auth** | POST | `/api/auth/register` | No | ALL | `RegisterRequest` | `TokenResponse` | Register a new user with verified 6-digit email code and password |
| **Auth** | POST | `/api/auth/login` | No | ALL | `LoginRequest` | `TokenResponse` | Authenticate with email and password and issue tokens |
| **Auth** | POST | `/api/auth/google` | No | ALL | `GoogleAuthRequest` | `TokenResponse` | Authenticate or auto-register via Google OAuth2 ID Token |
| **Auth** | POST | `/api/auth/refresh` | No | ALL | (Refresh Cookie) | `TokenResponse` | Refresh the short-lived access token |
| **Auth** | POST | `/api/auth/logout` | Yes | ALL | — | 200 OK | Log out from the current device |
| **Auth** | DELETE | `/api/auth/logout-all` | Yes | ALL | — | 204 No Content | Log out from all active devices |
| **Auth** | POST | `/api/auth/forgot-password` | No | ALL | `ForgotPasswordRequest` | 200 OK | Request a password reset link |
| **User** | GET | `/api/users/me` | Yes | ALL | — | `UserResponse` | Retrieve the current authenticated user's profile |
| **User** | PUT | `/api/users/me` | Yes | ALL | `UpdateProfileRequest` | `UserResponse` | Update user profile (name, avatar, role switch: STUDENT ↔ TEACHER) |
| **User** | PUT | `/api/users/me/password` | Yes | ALL | `ChangePasswordRequest` | 200 OK | Change account password |
| **User** | PUT | `/api/users/{id}/name` | Yes | TEACHER | `UpdateStudentNameRequest` (`fullName`) | `UserResponse` | Update displayed roster name/alias of an enrolled student |
| **User** | DELETE | `/api/users/me` | Yes | ALL | — | 204 No Content | Delete account and cascade assignments/submissions (GDPR) |
| **Task** | GET | `/api/tasks` | Yes | ALL | — | `List<TaskResponse>` | List accessible tasks (templates, self-created, assigned) |
| **Task** | GET | `/api/tasks/{id}` | Yes | ALL | — | `TaskResponse` | Retrieve task details by ID |
| **Task** | POST | `/api/tasks/generate` | Yes | ALL | `TaskParamsRequest` | `TaskResponse` | Generate and persist a new AI task (supports reading comprehension, speaking drills, multi-group direct deployment via `groupIds`, Eco Mode, topic catalog, custom topics) |
| **Task** | POST | `/api/tasks/preview` | Yes | ALL | `TaskParamsRequest` | `TaskResponse` | Preview an AI-generated task without persisting (including reading comprehension passages and questions) |
| **Task** | POST | `/api/tasks/custom` | Yes | ALL | `CreateCustomTaskRequest` | `TaskResponse` | Create a manually authored custom task/assignment |
| **Task** | GET | `/api/tasks/generation-status` | Yes | ALL | — | Status JSON | Check active generation lease status for concurrent request protection |
| **Task** | POST | `/api/tasks/takeover` | Yes | ALL | — | 200 OK | Take over an active task generation lock from another device session |
| **Task** | POST | `/api/tasks/explain-sentence` | Yes | ALL | `ExplainSentenceRequest` | Explanation JSON | AI pedagogical breakdown (translation, grammar tense/syntax, vocabulary) |
| **Task** | POST | `/api/tasks/template` | Yes | TEACHER | `TaskParamsRequest` | `TaskResponse` | Save a task as a reusable template |
| **Task** | POST | `/api/tasks/{id}/save-template` | Yes | TEACHER | — | `TaskResponse` | Clone an existing cohort task into the teacher's personal curriculum template catalog |
| **Task** | PUT | `/api/tasks/{id}` | Yes | TEACHER | `CreateCustomTaskRequest` | `TaskResponse` | Update an existing task's configuration, metadata, questions, and points in place without redeploying |
| **Task** | POST | `/api/tasks/{id}/assign` | Yes | TEACHER | `AssignTaskRequest` | 200 OK | Assign a task to student groups with custom point budgets and attempt limits |
| **Session** | POST | `/api/sessions/start` | Yes | STUDENT, TEACHER | `StartSessionRequest` (`assignmentId` or `taskId`) | `SessionStateResponse` | Start an adaptive test session (auto-creates assignment if needed) |
| **Session** | GET | `/api/sessions/active` | Yes | STUDENT, TEACHER | — | `SessionStateResponse` | Retrieve the active unfinished session (resume) |
| **Session** | GET | `/api/sessions/{id}/next-question` | Yes | STUDENT, TEACHER | — | `QuestionResponse` | Fetch the next question via the CAT algorithm |
| **Session** | POST | `/api/sessions/{id}/answer` | Yes | STUDENT, TEACHER | `AnswerRequest` | `AnswerFeedbackResponse` | Submit an answer to the current question |
| **Session** | POST | `/api/sessions/{id}/complete` | Yes | STUDENT, TEACHER | — | `SubmissionResultResponse` | Complete the adaptive session (idempotent, streak +1) |
| **Session** | POST | `/api/sessions/{id}/abandon` | Yes | STUDENT, TEACHER | — | `SessionStateResponse` | Mark an active CAT session `ABANDONED` so a student can exit or restart cleanly |
| **Submissions** | POST | `/api/submissions/text` | Yes | STUDENT, TEACHER | `TextSubmissionRequest` (`text`, `taskId`?) | `SubmissionResultResponse` | Submit text, reading open-ended answers, or essay for AI grading (links or creates assignment) |
| **Submissions** | POST | `/api/submissions/image` | Yes | STUDENT, TEACHER | `MultipartFile` | `SubmissionResultResponse` | Upload a handwritten response image (Zero-Retention OCR) |
| **Submissions** | GET | `/api/submissions/{id}` | Yes | ALL | — | `SubmissionResultResponse` | Retrieve submission evaluation details |
| **Submissions** | GET | `/api/submissions/my`, `/me` | Yes | ALL | — | `List<SubmissionResultResponse>` | List current user's personal student practice submissions |
| **Submissions** | GET | `/api/submissions/teacher` | Yes | TEACHER | — | `List<SubmissionResultResponse>` | Educator review queue: returns submissions of taught students (strictly excludes teacher's own practice) |
| **Submissions** | POST/PUT | `/api/submissions/{id}/override` | Yes | TEACHER | `OverrideRequest` (`overrideScore`, `comment`, `feedback`, `corrections`, `items`) | `SubmissionResultResponse` | Override AI score, persist adjusted error highlights/corrections and question item statuses, update diagnostic feedback, and attach teacher comment |
| **Group** | GET | `/api/groups` | Yes | TEACHER | — | `List<GroupResponse>` | List the teacher's student cohorts |
| **Group** | GET | `/api/groups/{id}` | Yes | TEACHER | — | `GroupResponse` | Retrieve group details and student roster |
| **Group** | POST | `/api/groups` | Yes | TEACHER | `CreateGroupRequest` (`name`) | `GroupResponse` | Create a new student cohort |
| **Group** | POST | `/api/groups/{id}/students` | Yes | TEACHER | `AddStudentRequest` (`email`) | 200 OK | Enroll student into group (reactivates if previously removed) |
| **Group** | DELETE | `/api/groups/{id}/students/{uid}` | Yes | TEACHER | — | 204 No Content | Remove a student from a group (soft delete, hides submissions) |
| **Group** | DELETE | `/api/groups/{id}` | Yes | TEACHER | — | 204 No Content | Delete a group |
| **Group** | GET | `/api/groups/invitations/pending` | Yes | STUDENT | — | `List<GroupResponse>` | List pending cohort invitations awaiting student confirmation |
| **Group** | POST | `/api/groups/{id}/invitation/accept` | Yes | STUDENT | — | 200 OK | Accept a cohort invitation |
| **Group** | POST | `/api/groups/{id}/invitation/decline` | Yes | STUDENT | — | 200 OK | Decline a cohort invitation |
| **Group** | GET | `/api/groups/{id}/tasks` | Yes | TEACHER | — | `List<GroupTaskResponse>` | List educational tasks assigned to this cohort group with completion stats and avg score |
| **Group** | POST | `/api/groups/{id}/tasks/{taskId}/transfer` | Yes | TEACHER | `TransferTaskRequest` (`targetGroupId`, `keepInSource`, `dueDate`, `maxAttempts`) | 200 OK | Move or copy an assigned task to another cohort group owned by teacher |
| **Progress** | GET | `/api/progress/me` | Yes | STUDENT | — | `List<ProgressResponse>` | Retrieve personal grammar mastery progress across A1–C2 |
| **Progress** | GET | `/api/progress/student/{id}` | Yes | TEACHER, ADMIN | — | `List<ProgressResponse>` | Retrieve progress for a specific taught student (cohort-checked) |
| **Progress** | GET | `/api/progress/group/{id}` | Yes | TEACHER, ADMIN | — | `List<ProgressResponse>` | Retrieve aggregated progress for an owned group |
| **Progress** | POST | `/api/progress/level-up/confirm` | Yes | STUDENT | — | `UserResponse` | Confirm CEFR level promotion (returns updated UserResponse DTO) |
| **Notifications** | GET | `/api/notifications/stream` | Yes | ALL | — | SSE Stream | Subscribe to real-time notifications (Server-Sent Events) |
| **Notifications** | GET | `/api/notifications/unread-count` | Yes | ALL | — | `Integer` | Retrieve unread notification count |
| **Notifications** | PATCH | `/api/notifications/{id}/read` | Yes | ALL | — | 200 OK | Mark a notification as read |
| **Subscriptions** | GET | `/api/subscriptions/me` | Yes | ALL | — | `SubscriptionResponse` | Retrieve the user's current subscription |
| **Subscriptions** | POST | `/api/subscriptions/upgrade` | Yes | ALL | `UpgradeRequest` | `PaymentResultResponse` | Upgrade subscription tier |
| **Subscriptions** | POST | `/api/subscriptions/downgrade` | Yes | ALL | — | 200 OK | Downgrade subscription tier |
| **Subscriptions** | GET | `/api/subscriptions/usage` | Yes | ALL | — | `UsageResponse` | Retrieve weekly quota usage (evaluations, OCR) |
| **API Keys** | GET | `/api/api-keys` | Yes | ALL | — | `List<ApiKey>` | List saved BYOK API keys (masked) |
| **API Keys** | POST | `/api/api-keys` | Yes | ALL | `CreateApiKeyRequest` (`provider`, `rawKey`, `modelName`) | `ApiKey` | Save and encrypt a new API key (returns created ApiKey) |
| **API Keys** | DELETE | `/api/api-keys/{id}` | Yes | ALL | — | 204 No Content | Delete a saved API key |
| **Leaderboard** | GET | `/api/leaderboard/group/{id}` | Yes | ALL | — | `List<LeaderboardEntryResponse>` | Intra-group weekly leaderboard (anonymized aliases, NO global) |
| **Export** | GET | `/api/export/group/{id}`, `/report/group/{id}` | Yes | TEACHER | `?format=pdf\|csv` | File (PDF/CSV) | Export a group performance report |
| **Export** | GET | `/api/export/student/{id}`, `/report/student/{id}` | Yes | ALL | `?format=pdf\|csv` | File (PDF/CSV) | Export student academic report (IDOR protected: student/admin/teacher) |

---

## 3. Entity Relationship Diagram (Database Schema)

Schema of all database entities, their attributes, and relationships.

```mermaid
erDiagram
    User {
        UUID id PK
        String email
        String passwordHash
        String fullName
        Enum role
        Enum cefrLevel
        String displayAlias
        Int streakCount
        DateTime lastActiveDate
        Int freezeTokens
        DateTime levelUpSuggestedAt
        DateTime createdAt
    }
    
    ApiKey {
        UUID id PK
        UUID userId FK
        Enum provider
        String encryptedKey
        DateTime createdAt
    }
    
    Task {
        UUID id PK
        Enum type
        Enum cefrLevel
        String grammarTopic
        String domain
        Text content
        Text answerKey
        Enum difficulty
        UUID createdById FK
        Boolean isTemplate
        DateTime createdAt
    }
    
    TaskQuestion {
        UUID id PK
        UUID taskId FK
        Int questionOrder
        Text questionText
        Text correctAnswer
        Int difficulty
        String grammarRule
    }
    
    TaskAssignment {
        UUID id PK
        UUID taskId FK
        UUID studentId FK
        UUID assignedById FK
        DateTime dueDate
        Enum status
        DateTime createdAt
    }
    
    SessionState {
        UUID id PK
        UUID assignmentId FK
        UUID studentId FK
        Int currentQuestionIndex
        Enum currentDifficulty
        JSONB answersJson
        Enum status
        DateTime startedAt
        DateTime lastActiveAt
    }
    
    Submission {
        UUID id PK
        UUID assignmentId FK
        UUID studentId FK
        Enum submissionType
        Text studentText
        Int aiScore
        Text aiFeedback
        Int overrideScore
        Text teacherComment
        Enum providerUsed
        DateTime submittedAt
    }
    
    ProgressRecord {
        UUID id PK
        UUID studentId FK
        String grammarTopic
        Int totalAttempts
        Int errorCount
        Float masteryScore
        DateTime updatedAt
    }
    
    Group {
        UUID id PK
        String name
        UUID teacherId FK
        DateTime createdAt
    }
    
    Notification {
        UUID id PK
        UUID userId FK
        Text message
        Enum type
        Boolean isRead
        DateTime createdAt
    }
    
    Subscription {
        UUID id PK
        UUID userId FK
        Enum tier
        DateTime expiresAt
        DateTime createdAt
    }
    
    UsageCounter {
        UUID id PK
        UUID userId FK
        Int weekEvaluations
        Int weekOcrUploads
        DateTime weekResetAt
    }

    GroupStudent {
        UUID groupId FK
        UUID studentId FK
        Boolean is_active
        DateTime removed_at
    }

    TeacherStudentAlias {
        UUID id PK
        UUID teacherId FK
        UUID studentId FK
        String customAlias
        DateTime createdAt
        DateTime updatedAt
    }

    User ||--o{ ApiKey : "owns"
    User ||--o{ Task : "creates"
    User ||--o{ ProgressRecord : "tracks"
    User ||--o{ Notification : "receives"
    User ||--o| Subscription : "holds"
    User ||--o| UsageCounter : "has"
    User ||--o{ Group : "teaches (if TEACHER)"
    User ||--o{ GroupStudent : "belongs to"
    User ||--o{ TeacherStudentAlias : "teacher creates / student target"
    
    Group ||--o{ GroupStudent : "contains students (group_students)"
    
    Task ||--o{ TaskQuestion : "contains"
    Task ||--o{ TaskAssignment : "is assigned as"
    
    TaskAssignment }o--|| User : "assigned to"
    TaskAssignment }o--|| User : "assigned by"
    TaskAssignment ||--o| SessionState : "tracks progress"
    TaskAssignment ||--o{ Submission : "results in"
    
    Submission }o--|| User : "submitted by"
```

---

## 4. Redis Key Schema (Caching & Tokens)

Data structures stored in Redis along with their Time-To-Live (TTL) policies.

| Pattern | Type | TTL | Description |
|---|---|---|---|
| `refresh_token:<hash>` | String | 30 days | SHA-256 hash used to validate refresh tokens and reject revoked sessions. |
| `ai:prompt_cache:<hash>` | String | 1 hour | Cached LLM responses to save API calls for identical task generation prompts. |
| `rate_limit:user:<id>` | Counter | 1 minute | Per-user request rate limiting counter. |

---

## 5. Payment Stub Flow

Sequence diagram for the subscription upgrade workflow. Note that the error handling pipeline is fully implemented, while `PaymentService` (stub) always approves the transaction.

```mermaid
sequenceDiagram
    participant C as Client
    participant Controller as SubscriptionController
    participant Service as SubscriptionService
    participant PayStub as PaymentService (STUB)
    participant DB as PostgreSQL
    
    C->>Controller: POST /upgrade (targetTier, paymentToken)
    Controller->>Service: upgrade(user, targetTier, paymentToken)
    
    Service->>PayStub: processPayment(amount, token)
    Note over PayStub: Stub Logic:<br/>Validates parameters, simulates delay,<br/>always returns SUCCESS
    
    PayStub-->>Service: PaymentResult(success=true, transactionId="trx_123", errorCode=null)
    
    alt If Payment Failed (Not applicable in stub)
        Service-->>Controller: throw PaymentException(errorCode)
    else If Success
        Service->>DB: Update Subscription (tier = targetTier, expiresAt)
        Service-->>Controller: SubscriptionResponse(...)
        Controller-->>C: 200 OK (SubscriptionResponse)
    end
```

---

## 6. Group Soft-Delete Flow

System behavior when a teacher removes a student from a group (historical submissions are hidden from group views but preserved and restorable upon re-adding).

```mermaid
sequenceDiagram
    participant T as Teacher
    participant Controller as GroupController
    participant Service as GroupService
    participant DB as PostgreSQL
    
    T->>Controller: DELETE /groups/{groupId}/students/{studentId}
    Controller->>Service: removeStudent(groupId, studentId)
    
    Service->>DB: Update group_students SET is_active = false, removed_at = now()<br/>WHERE group_id = groupId AND student_id = studentId
    Note over Service,DB: SOFT DELETE - Submissions are kept but filtered out in queries
    
    Service-->>Controller: Void
    Controller-->>T: 204 No Content
```

---

## 7. Scheduler CRON Table (Background Jobs)

The system registers 3 scheduled background jobs (`@Scheduled`).

| Scheduler Class | CRON Expression | Schedule | Action |
|---|---|---|---|
| `StreakScheduler` | `0 0 1 * * *` | Daily (01:00) | Inspects `last_active_date`. If the user missed a day, consumes 1 `freeze_token` or resets `streak_count` to 0. |
| `UsageResetScheduler` | `0 0 0 * * MON` | Weekly (Monday, 00:00) | Resets the `week_evaluations` and `week_ocr_uploads` counters in `UsageCounter`. |
| `NotificationScheduler` | `0 0 9 * * *` | Daily (09:00) | Analyzes `ProgressRecord` entries and dispatches contextual notifications (SSE) when `masteryScore < 0.6` to recommend targeted practice. |

---

## 8. Exception Handling Table

`GlobalExceptionHandler` maps custom domain exceptions into standardized HTTP error responses.

| Exception | HTTP Status | Description / Typical Message |
|---|---|---|
| `MethodArgumentNotValidException` | `400 Bad Request` | Bean validation failure (`VALIDATION_ERROR` with itemized field messages) |
| `IllegalArgumentException` | `400 Bad Request` | Invalid argument or unsupported parameter (`INVALID_ARGUMENT`) |
| `HttpMessageNotReadableException` | `400 Bad Request` | Malformed request payload or invalid JSON format (`MALFORMED_REQUEST`) |
| `MethodArgumentTypeMismatchException` | `400 Bad Request` | Query parameter or path variable type mismatch (`TYPE_MISMATCH`) |
| `UnauthorizedException` | `401 Unauthorized` | Missing, expired, or invalid JWT / OAuth2 token (`UNAUTHORIZED`) |
| `BadCredentialsException` | `401 Unauthorized` | Invalid email or password (`BAD_CREDENTIALS`) |
| `PaymentException` | `402 Payment Required` | Payment processing errors (`CARD_DECLINED`, `INSUFFICIENT_FUNDS`, etc.) |
| `ForbiddenException` / `AccessDeniedException` | `403 Forbidden` | Insufficient permissions (e.g., modifying another teacher's group) (`FORBIDDEN`) |
| `ResourceNotFoundException` | `404 Not Found` | Requested entity (`Task`, `Group`, `User`, etc.) does not exist (`RESOURCE_NOT_FOUND`) |
| `ConcurrentGenerationException` | `409 Conflict` | AI generation currently active on another device with takeover offer (`CONCURRENT_GENERATION`) |
| `MaxUploadSizeExceededException` | `413 Payload Too Large` | Uploaded image or multipart exceeds 10MB limit (`FILE_TOO_LARGE`) |
| `OcrException` | `422 Unprocessable Entity` | "Image is unclear, please try again." (Failed to extract legible text from image) |
| `QuotaExceededException` | `429 Too Many Requests` | "Weekly evaluation limit reached." (Free-tier weekly quota exhausted) |
| `AIServiceException` | `503 Service Unavailable` | "AI service temporarily unavailable." (All providers in the fallback chain failed) |
| `AsyncRequestTimeoutException` | `204 No Content` | Graceful completion for timed-out SSE emitter streams (`text/event-stream`) without write errors |
| `Exception` (catch-all) | `500 Internal Server Error` | Unexpected server runtime exception (`INTERNAL_SERVER_ERROR`) |

## 9. Diagnostic Rule Segregation & Submission Analytics Engine

The submission evaluation engine (`SubmissionService.enrichSubmissionResult`) executes a deterministic diagnostic analysis pipeline ensuring mathematical transparency, strict mutual exclusivity between mastered concepts and identified gaps, and granular attempt metrics:

### 9.1 Rule Accumulation & Statistics
For every item evaluated (from CAT session, task questions, or synthesized answers), performance is tracked per grammar rule via an internal accumulator (`RuleStat`):
* **`total`**: Total questions testing the rule in this assignment.
* **`attempted`**: Questions where the student provided an active answer.
* **`correct`**: Questions answered correctly.
* **`incorrect`**: Questions answered with grammatical/syntactic errors.
* **`skipped`**: Questions left blank or submitted as `"No answer"`.

### 9.2 Strict Mutual Exclusivity Invariant
* **Weaknesses (`weaknesses`)**: Rules where active mistakes occurred (`incorrect > 0`), ranked in descending order of error count and error rate, supplemented by sentence-level corrections.
* **Mastered Concepts (`strengths`)**: Rules where the student demonstrated complete mastery (`correct > 0`, `incorrect == 0`, and `skipped == 0`). If any question for a rule is skipped or failed, it is disqualified from Mastered Concepts.
* **Disjoint Invariant**: $\text{strengths} \cap \text{weaknesses} = \emptyset$. The engine strictly purges any weakness from strengths (`dedupStrengths.removeIf(s -> weaknesses.contains(s))`), preventing the contradictory display of the same concept in both categories.

### 9.3 Actionable Recommendations & Next Step Engine
* **`suggestedTopics[0]`**: Targets the rule with the highest error count strictly chosen from `weaknesses`. If no errors occurred but questions were skipped, it targets `skippedRules`. If 100% mastery was achieved, it recommends advanced practice modules. Mastered concepts are never recommended for remediation.
* **`summary` & Metrics**: Emits `attemptedCount`, `correctCount`, `totalQuestions`, `skippedCount`, and `attemptAccuracy` alongside overall score, eliminating ambiguity when students submit partially completed tasks.

---

## 10. Database Schema Migrations (Flyway)

The PostgreSQL relational database is version-controlled using an enterprise baseline schema migration (`backend/src/main/resources/db/migration/`):

| Version | File | Description |
|---|---|---|
| `V1` | `V1__initial_schema.sql` | Complete baseline schema: users, encrypted API keys, subscriptions, usage quotas, notifications, cohorts (`groups`, `group_students`), custom curriculum, tasks (MCQ, GAP_FILL, ESSAY, REWRITE, SHORT_ANSWER, OPEN_BRACKETS, READING, SPEAKING), adaptive CAT session states, submissions with item diagnostics, and CEFR mastery progress |
| `V2` | `V2__teacher_student_aliases.sql` | Educator custom student aliases and roster annotations (`teacher_student_aliases`) |
| `V3` | `V3__group_tasks.sql` | Cohort task mapping (`group_tasks`), ensuring tasks assigned to groups persist and display independently of active student count, and automatically backfill assignments when new students enroll |

---

## 11. Reading Comprehension & Diagnostic Override Engine

### 11.1 Reading Task Architecture
- **TaskType.READING**: Combines a coherent passage with a heterogeneous question set: Multiple Choice (`MCQ`), True/False/Not Given (`True / False`), and Open-Ended / Sentence Completion questions.
- **Passage Generation**: Governed by `PromptTemplates.buildReadingGenerationPrompt(...)` supporting parameters `readingTitle`, `readingLength` (Short: 150-250w, Medium: 300-450w, Long: 500-700w, Custom), `readingParagraphs`, and CEFR lexical constraints.
- **Point Budgets**: Independent point weighting per category (`mcqPoints`, `trueFalsePoints`, `openPoints`). Aggregate total points are computed automatically during task generation.

### 11.2 Semantic AI Evaluation of Open Questions
- In `SubmissionService.enrichFromTaskQuestions`, open-ended reading answers are not scored via brittle verbatim string matching.
- Instead, answers are semantically parsed: if an open answer captures the required facts and meaning indicated by the answer key and passage citations, the student is awarded full question points.

### 11.3 Granular Teacher Diagnostic Overrides
- `POST/PUT /api/submissions/{id}/override`: Accepts `OverrideRequest` containing:
  - `overrideScore`: Adjusted overall score.
  - `teacherComment`: Feedback note displayed to the student.
  - `corrections`: List of `SentenceCorrectionResponse` objects (teachers can edit explanations, delete unnecessary error highlights, or add new highlighted errors).
  - `items`: List of `SubmissionItemResponse` objects with toggled `isCorrect` status and adjusted point awards.
- Serialized into `ai_feedback` JSON without destroying original AI telemetry.

---

## 12. Speaking & Pronunciation Practice Engine

### 12.1 Speaking Task Architecture
- **TaskType.SPEAKING**: Designed for oral speech practice, pronunciation assessment, and connected speech training.
- **TaskParamsRequest Fields**:
  - `speakingMode`: Speaking exercise format: `TEXT` (Oral Reading) or `SITUATION` (Communicative Role-Play Situation). Defaults to `TEXT`.
  - `speakingTitle`: Custom title or thematic focus for the speech drill / communicative scenario.
  - `targetSounds`: Target phoneme contrasts or articulatory focus for `TEXT` mode (e.g., `/θ/` vs `/ð/`, `/r/` vs `/l/`, `/v/` vs `/w/`, `/iː/` vs `/ɪ/`), or communicative goals, roles, and target expressions for `SITUATION` mode.
  - `speakingLength`: Passage length presets (`SHORT` 30–50 words, `MEDIUM` 60–90 words, `LONG` 120–180 words, or `CUSTOM`).
- **Passage Generation Modes**:
  - **`TEXT` Mode (Oral Reading)**: Governed by `PromptTemplates.buildSpeakingGenerationPrompt(...)`. Directs the LLM to construct a connected text packed with target phonemes while enforcing CEFR vocabulary and natural rhythm.
  - **`SITUATION` Mode (Communicative Situation)**: Prompts the LLM to generate an authentic real-world role-play simulation containing `Role`, `Setting`, `Goal`, `Talking Points`, `Useful Expressions` (with click-to-hear audio TTS preview), and an exemplar `Sample Response`.
- **Teacher Review & Editability**: In `ConfigureTask.tsx`, educators can review generated passages or scenarios, edit content in a live auto-expanding textarea, test pronunciation, and deploy to cohorts.
- **Student Self-Service Generation**: In `GenerateTask.tsx` and `QuickModePanel.tsx`, students can toggle between Oral Reading and Communicative Situation formats with 1-click preset pools.

### 12.2 Speaking Evaluation & Speed Rate Pacing Analysis
- **ScoringService.scoreSpeakingTask**:
  - Parses formatted oral practice submissions tagged with `[SPEAKING_PRACTICE]`.
  - Extracts core articulation metrics: `Overall Score`, `Pronunciation Accuracy`, `Fluency Score`, `Completeness`, `Speech Rate (WPM)`, `Pacing Score`, `Pacing Diagnostics`, `Spoken Transcript`, and `Reference Passage`.
  - Automatically synthesizes question items with the student's spoken transcript, reference key, and granular feedback summary.
- **Speech Rate & Cadence Integration**:
  - Normalizes speech speed (WPM) against natural conversational cadence benchmarks (100–160 WPM).
  - Blends pronunciation accuracy (55%), fluency and pacing (30%), and completeness (15%) into a unified pedagogical score.
- **SubmissionService Persistence**:
  - Preserves objective oral speech scores and avoids overwriting speaking evaluation with discrete question weights.
  - Automatically enriches question breakdown with the actual spoken transcript and teacher grade override support.

### 12.3 CEFR Pronunciation Packs Repository (`PronunciationPackService`)
- **JSON Resource Repository (`backend/src/main/resources/phonetics/pronunciation_packs.json`)**:
  - Stores 36 comprehensive, calibrated phonetics packs spanning all CEFR levels (A1 through C2).
  - Each pack provides: `packId`, `name`, `cefrLevel`, `targetSounds`, `description`, `drillWords` (high-frequency exemplar vocabulary), and `minimalPairs` (`word1`, `word2`, `sound1`, `sound2`, `explanation`).
  - Loaded once into an immutable in-memory cache during bean construction (`@PostConstruct`), eliminating filesystem overhead on subsequent queries.
- **API Endpoint (`GET /api/tasks/curriculum/pronunciation-packs?cefrLevel=...`)**:
  - Exposes pack metadata and minimal pairs to student and teacher interfaces.
  - Supports optional CEFR filtering or returns the full structured catalog.

### 12.4 Speaking Eco Mode & Dynamic Prompt Compiling
- **Eco Mode Mechanics (`PromptTemplates.buildSpeakingGenerationPrompt`)**:
  - **Eco Mode OFF (Default / Detailed)**: The LLM prompt is enriched with target phonetics guidance, explicit drill word requirements, and minimal pair contrasts from the selected pronunciation pack. The model weaves these exact contrasts into natural, cohesive oral reading passages.
  - **Eco Mode ON**: All verbose word lists, phonetics drill vocabulary, and instructional overhead are stripped from the prompt. The model generates a concise oral reading passage adhering strictly to the topic and CEFR level, reducing input tokens by up to 70% and minimizing generation latency.
- **Prompt Compiling Invariant**:
  - Governed by `ecoMode` in `TaskParamsRequest`. When set to `true`, `PromptTemplates` bypasses `pronunciationGuidance` and `phoneticsDrillWords`, outputting a lightweight token-saving generation contract.

---

## 13. Cross-Interface Custom Curriculum Synchronization

### 13.1 Teacher-to-Student Curriculum Sharing
- In previous versions, custom grammar rules and vocabulary sets created by teachers in the Curriculum Studio (`CustomCurriculumController`) were private to the authoring educator.
- With cross-interface curriculum sharing, students enrolled in an active teacher group (`group_students.is_active = true`) automatically inherit access to that teacher's custom rules and vocabulary sets.

### 13.2 Resolution Pipeline (`CustomCurriculumService.getCustomEntries`)
1. Fetches personal custom curriculum entries authored by the authenticated user (`customCurriculumRepository.findByUserAndCurriculumTypeOrderByCreatedAtDesc`).
2. If the user has role `STUDENT`, queries all active groups the student belongs to via `groupStudentRepository.findActiveGroupIdsByStudentId(student.getId())`.
3. Resolves all distinct teachers managing those cohorts and retrieves their published custom rules and vocabulary sets.
4. Maps entries into `CustomCurriculumResponse` DTOs:
   - Sets `isSharedByTeacher = true` and `authorName = teacher.getFullName()` for teacher-provided items.
   - Sets `isSharedByTeacher = false` for student-created personal entries.
5. De-duplicates entries by title and CEFR level, prioritizing the student's personal notes if conflicts arise.
6. The resulting unified curriculum is available in both Student Self-Service (`GenerateTask.tsx`) and Educator Homework Configurator (`ConfigureTask.tsx`), ensuring seamless pedagogical alignment between classroom teaching and independent practice.

---

## 14. Academic Integrity & Educator Custom Student Aliases

### 14.1 Academic Integrity & Server-Side Redaction (`TaskService.java`)
- **Threat Vector**: In traditional client-side applications, full question models (including `correctAnswer` and `grammarRule`) are delivered to the browser, allowing students to inspect HTTP network responses or devtools to discover answers prior to submission.
- **Server-Side Enforcement**: In `TaskService.getTaskById`, when an unsubmitted task assignment is accessed by a student (`assignment.getStatus() == AssignmentStatus.PENDING || IN_PROGRESS`), the server actively strips `correctAnswer` and `grammarRule` (setting them to `null`).
- **Post-Submission Revelation**: Once the student submits their attempt (`AssignmentStatus.SUBMITTED`), subsequent queries reveal full answer keys and pedagogical grammar explanations for comprehensive review.

### 14.2 Educator Custom Student Aliases (`TeacherStudentAlias`)
- **Privacy Isolation Requirement**: Educators often assign internal tracking names, student numbers, or cohort tags to members (e.g. `Ivanov Ivan (Group 3)` or `Dmitry (Honor Scholar)`). Modifying the student's global user record (`users.full_name`) violates student privacy and corrupts their cross-platform account.
- **Dedicated Schema (`teacher_student_aliases`)**:
  - Flyway migration `V2__teacher_student_aliases.sql` establishes a dedicated join table with unique constraint `(teacher_id, student_id)`.
- **Context-Aware Display Resolution**:
  - When an educator queries `/api/groups/{id}`, `/api/submissions/group/{id}`, or exports group reports, `GroupService` and `SubmissionService` join with `teacher_student_aliases` to display `custom_alias` as `fullName` while retaining `originalFullName`.
  - When the student views `/api/users/me` or interacts with other teachers, their personal profile remains completely untouched and private.

---

## 15. True/False Justification Evaluation Rubric & Communicative Speaking Contracts

### 15.1 True/False Factual Correction Rubric (`PromptTemplates.buildGrammarCheckingPrompt`)
- **Dual Verification Contract**:
  - When a student answers `False` on any True/False statement and provides an explanatory correction (formatted as `False | Correction: <student text>`), downstream AI evaluation assesses both the boolean choice and the factual accuracy of the justification against the passage or grammar rule.
  - **Grading Rubric**:
    - **False Choice + Accurate Factual Correction**: Full credit awarded (`isCorrect: true`).
    - **False Choice + Missing or Inaccurate Correction**: Partial credit awarded (50% score for the question, `isCorrect: false` or partial), and the AI explicitly explains the correct factual sentence from the passage.
    - **Statement Was Actually True**: 0 credit awarded (`isCorrect: false`), with an explanation of why the passage confirms the statement.
- **Reading Generator Enforcement (`PromptTemplates.buildReadingGenerationPrompt`)**:
  - Requires the AI generator to include explicit factual justifications in the answer key for all `False` statements, citing the exact contradicting sentence from the reading passage.

### 15.2 Communicative Speaking Model Speech Contract (`PromptTemplates.buildSpeakingGenerationPrompt`)
- Generates structured scenario metadata (`Role`, `Setting`, `Goal`, `Talking Points`, `Useful Expressions`) alongside an explicit model response calibrated to the target CEFR level.
- Stored directly in `content` and `questions[0].correctAnswer`, enabling instant client parsing (`parseSituationContent`) and interactive rendering of an audible example model response with active playback feedback.

---

## 16. Cohort Gradebook Drill-Down & Persistent Answer/Text Editing

- **1-Click Gradebook Linking (`GroupReportResponse` & `ExportService`)**:
  - `StudentHomeworkResultDto` includes `submissionId`, `overrideScore`, and `isLate` alongside `score` (`earnedPoints`), `totalPoints`, and `percentage`.
  - When `groupTaskIds` is non-empty, `ExportService.getGroupReportData` scopes the cohort matrix to active cohort assignments so teachers immediately see exact `score / totalPoints` results and can open any submitted attempt directly.
- **Persistent Educator Edits (`OverrideRequest` & `SubmissionService`)**:
  - `OverrideRequest` accepts optional `originalText`, `teacherComment`, `feedback`, `corrections`, and per-question `items` (`studentAnswer`, `isCorrect`, `explanation`).
  - `SubmissionService.overrideScore` persists updated `originalText` and stamps `"teacherEditedItems": true` inside the stored `aiFeedback` JSON envelope so subsequent `GET /api/submissions/{id}` reloads preserve teacher-edited answers, correctness toggles, and explanations without being overwritten by `enrichFromTaskQuestions`.

---

## License and Copyright

Copyright (c) 2026 **Maksim Manastyrski**. All rights reserved.  
Licensed under the **[MIT License](../LICENSE)**.


