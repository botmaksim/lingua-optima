# Lingua Optima: Android / Kotlin Mobile App (`mobile/`)

> **Documentation Navigation**: [Main Overview (README.md)](./README.md) | [Shared Client (SHARED_CLIENT.md)](./SHARED_CLIENT.md) | [Backend (BACKEND.md)](./BACKEND.md) | [Frontend (FRONTEND.md)](./FRONTEND.md) | [Desktop Swing (DESKTOP.md)](./DESKTOP.md) | [Mobile Android (MOBILE.md)](./MOBILE.md) | [AI & OCR (AI_INTEGRATION.md)](./AI_INTEGRATION.md) | [DevOps (DEVOPS.md)](./DEVOPS.md) | **[Open Presentation (presentation.html)](./presentation.html)** | [Doxygen HTML](index.html)

The `mobile` module implements the native **Android / Kotlin + Jetpack Compose (Material 3)** client fulfilling the **Advanced** tier of the Lingua Optima multi-platform architecture while compiling directly against the shared Java 17 domain/network library (`:shared-client`).

---

## Tech Stack & SDK Targets
- **Kotlin** (compiled natively via **Android Gradle Plugin 9.5.3**)
- **Jetpack Compose + Material 3** (`androidx.compose:compose-bom:2026.06.00`, `activity-compose`)
- **Coroutines + ViewModel (`StateFlow`)** (`lifecycle-viewmodel-compose`, `kotlinx-coroutines-android`)
- **Shared Core Dependency**: `implementation(project(":shared-client"))`
- **Target Configuration**: `minSdk = 26` (Android 8.0), `targetSdk = 35`, `compileSdk = 36`, Java 17 bytecode compatibility

---

## Module Structure & Native Android Capabilities

```text
mobile/
├── settings.gradle.kts                      — Links :app with ../shared-client
├── build.gradle.kts                         — AGP 9.5.3 + Compose Compiler 2.2.10
└── app/
    ├── build.gradle.kts                     — Dependencies + JaCoCo 99% verification gate
    └── src/main/
        ├── AndroidManifest.xml              — INTERNET & RECORD_AUDIO permissions + MainActivity
        └── java/com/linguaoptima/mobile/
            ├── MainActivity.kt              — Photo OCR picker (OpenMultipleDocuments), mic permission, Activity root
            ├── AndroidSpeechManager.kt      — OS SpeechRecognizer integration feeding PhoneticAlignmentEngine
            ├── SharedPreferencesTokenPersistence.kt — SharedPreferences-backed TokenPersistence for persistent deviceId & JWT
            └── ui/
                ├── LinguaMobileViewModel.kt — Single-source reactive StateFlow driving 11 Compose routes
                ├── theme/LinguaTheme.kt     — Material 3 Indigo/Slate theme + CEFR ARGB badges + SectionCard
                └── screens/
                    ├── AuthAndDashboardScreens.kt       — AuthScreen (Sign In/Register/Reset) + StudentHomeScreen
                    ├── PracticeAndSolverScreens.kt      — AI Studio, Task Solver, Essay & OCR, Speaking Lab, Adaptive CAT
                    ├── AnalyticsEducatorProfileScreens.kt — Mastery & Leaderboard, Diagnostic Review + Inline Teacher Answer/Comment Editor, Teacher Portal + Cohort Gradebook (Points by Task) drill-down, Profile/SSE
                    └── LinguaMobileApp.kt               — Material 3 Scaffold, TopAppBar alerts/CEFR, NavigationBar
```

---

## Hardware & OS Integrations

| Feature | Android API | Shared Engine Integration |
| :--- | :--- | :--- |
| **Voice Speaking Practice** | `android.speech.SpeechRecognizer` (`RECORD_AUDIO`) | Live spoken transcript & recording seconds pass into `PhoneticAlignmentEngine.evaluate()` and submit via `TaskSolverEngine.buildSpeakingSubmissionPayload()`. |
| **Zero-Retention Homework OCR** | `ActivityResultContracts.OpenMultipleDocuments` | Selected image URI byte streams are read in memory and uploaded directly to `/api/submissions/image` via `LinguaOptimaApiClient.submitImages()`. |
| **Offline-First Resilience** | `SharedPreferences` + App `filesDir` | Auth session state persists via `SharedPreferencesTokenPersistence`; essays and failed uploads persist in `OfflineDraftStore` (`offline_drafts.json`) for 1-tap retry. |
| **Real-Time Grade & Invite Alerts** | Coroutine `Dispatchers.IO` SSE collector | Streams `/api/notifications/stream` through `SseNotificationClient.consumeStream()` directly into `LinguaUiState.notifications` and badge counters. |

---

## Verification, Coverage & Build Commands

Unit tests execute locally on JVM using **Robolectric**, **Jetpack Compose UI Test (`createComposeRule`)**, `kotlinx-coroutines-test`, and an embedded loopback `HttpServer`:

```bash
cd mobile
./gradlew :app:testDebugUnitTest :app:jacocoDebugUnitTestReport :app:jacocoTestCoverageVerification :app:jacocoCoreCoverageVerification :app:assembleDebug
```
- **Output Debug APK**: `mobile/app/build/outputs/apk/debug/app-debug.apk`
- **Coverage Gates**: `jacocoTestCoverageVerification` enforces **99% minimum App Line coverage**, and `jacocoCoreCoverageVerification` enforces **99% minimum Core/ViewModel Instruction coverage**.
