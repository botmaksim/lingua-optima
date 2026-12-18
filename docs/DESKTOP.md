# Lingua Optima: Java Swing Desktop Client (`desktop/`)

> **Documentation Navigation**: [Main Overview (README.md)](./README.md) | [Shared Client (SHARED_CLIENT.md)](./SHARED_CLIENT.md) | [Backend (BACKEND.md)](./BACKEND.md) | [Frontend (FRONTEND.md)](./FRONTEND.md) | [Desktop Swing (DESKTOP.md)](./DESKTOP.md) | [Mobile Android (MOBILE.md)](./MOBILE.md) | [AI & OCR (AI_INTEGRATION.md)](./AI_INTEGRATION.md) | [DevOps (DEVOPS.md)](./DEVOPS.md) | **[Open Presentation (presentation.html)](./presentation.html)** | [Doxygen HTML](index.html)

The `desktop` module delivers a cross-platform **Java 21 Swing Desktop** application fulfilling the **Standard** and **Advanced** project tiers while reusing 100% of API networking, domain DTOs, phonetics, and analytics from `shared-client`.

---

## Tech Stack & Packaging
- **Java 21** + **Java Swing / AWT** (`CardLayout`, `JTabbedPane`, `JTable`, `SwingWorker`, `JFileChooser`)
- **Shared Core Dependency**: `implementation project(':shared-client')`
- **Packaging**: Fat runnable JAR via Gradle `fatJar` task (`build/libs/lingua-optima-desktop-1.0.0-all.jar`)
- **Storage**: Persists session tokens in `~/.lingua-optima/session.properties` and local offline retry queue in `~/.lingua-optima/drafts.json`

---

## Desktop Capabilities

| Workspace Panel | Features Implemented |
| :--- | :--- |
| **`LoginPanel`** | Tabbed Email Sign In, 2-step Registration (`Send Code` + CEFR + Student/Teacher role), Password Reset (`Request Reset Email` + confirm), and configurable Backend URL (`DEFAULT_BASE_URL` or local Docker/API). |
| **`MainContentPane` & `MainFrame`** | Persistent top navigation bar with live user role summary, shared CEFR pill badge, real-time unread alerts button, 1-click Role Switch (`STUDENT <-> TEACHER`), `CardLayout` switcher, and background SSE daemon notification stream (`SseNotificationClient`). |
| **`StudentWorkspacePanel`** | 7-tab workspace: (1) Dashboard Hero & Pending Cohort Invitations + Tasks table; (2) AI Generator (`AIProvider` + live/curated model selector, Eco mode, custom rule, Target Weakest Gap); (3) Embedded `TaskSolverPanel`; (4) Essay Studio + local draft restore + Zero-Retention Photo OCR multi-file upload + Offline Retry Queue sync; (5) Computerized Adaptive Testing (`Adaptive CAT`); (6) Personal Grammar Mastery & Cohort Leaderboard; (7) Embedded `SubmissionReviewPanel`. |
| **`TaskSolverPanel`** | Step-by-step Card Focus navigation, Instant Feedback toggle (strictly locked when `isTeacherHomework()`), conditional True/False evidence prompt, `Explain Sentence` AI modal, MCQ / Gap-Fill / Essay / Speaking Phonetics submission with automatic offline enqueueing on network errors. |
| **`TeacherWorkspacePanel`** | 5-tab Educator Studio: (1) Cohorts, Roster invite/soft-remove, Weak Topics, Cohort Leaderboard, PDF/CSV Report Export via `JFileChooser`; (2) **Cohort Gradebook (Points)** displaying `score / totalPoints` per student and task with 1-click drill-down (`Open Selected Submission`) directly into the submission inspector; (3) Custom Task Composer, AI Preview & Save Template, Cohort Assignment, Task Transfer & Template Cloning; (4) Editable Student Submission Inspector (`SubmissionReviewPanel` with inline `Student Answer`, `Correct/Incorrect/Skipped`, and `Explanation` cells + `AI Feedback` + `Teacher Score Override` & commentary); (5) Custom Curriculum Notes & `.txt`/`.pdf` Knowledge Upload. |
| **`ProfileSettingsPanel` & `NotificationsPanel`** | Academic profile editor, CEFR level update, password change, Subscription tier upgrade/downgrade (`FREE`, `PREMIUM`, `EDUCATOR`), BYOK API Key management, Sign Out All Devices, Account Deletion confirmation, and real-time SSE + REST Notifications Inbox. |

---

## Testability Architecture & 99% Coverage

Desktop Swing views decouple threading and OS dialogs cleanly behind two lightweight interfaces so full end-to-end UI workflows execute deterministically under **JUnit 5 in headless CI** (`-Djava.awt.headless=true`):

- **`BackgroundTaskRunner`**: Uses `SwingWorker` (`SWING_WORKER`) in production to keep HTTP calls off the Event Dispatch Thread, and swaps in `SYNCHRONOUS` during unit testing.
- **`DialogService`**: Delegates `JOptionPane` and `JFileChooser` calls (`SwingDialogs`) to mockable test recorders for verification without display windows.

```bash
cd desktop
./gradlew test jacocoTestReport jacocoTestCoverageVerification fatJar
java -jar build/libs/lingua-optima-desktop-1.0.0-all.jar
```
