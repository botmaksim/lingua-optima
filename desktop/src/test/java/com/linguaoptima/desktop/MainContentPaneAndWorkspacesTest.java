/**
 * @file MainContentPaneAndWorkspacesTest.java
 * @brief End-to-end headless JUnit 5 suite exercising MainContentPane, StudentWorkspacePanel, TeacherWorkspacePanel, ProfileSettingsPanel, and NotificationsPanel.
 */
package com.linguaoptima.desktop;

import com.linguaoptima.client.dto.AuthModels.UserProfile;
import com.linguaoptima.client.dto.EducatorModels.NotificationItem;
import com.linguaoptima.client.dto.TaskModels.TaskItem;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.OfflineDraftStore;
import com.linguaoptima.client.model.enums.ClientEnums.NotificationType;
import com.linguaoptima.client.net.LinguaOptimaApiClient;
import com.linguaoptima.client.net.OkHttpTransport;
import com.linguaoptima.client.net.TokenPersistence;
import com.linguaoptima.desktop.panels.PanelTestSupport;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class MainContentPaneAndWorkspacesTest {
    private HttpServer server;
    private String baseUrl;
    private String currentRole = "STUDENT";
    private final AtomicInteger catStep = new AtomicInteger(0);
    private final AtomicBoolean forceApiFailure = new AtomicBoolean(false);
    private final AtomicBoolean noPendingTasksMode = new AtomicBoolean(false);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", this::handle);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();

        if ("/api/notifications/stream".equals(path)) {
            sendRaw(ex, 200, "text/event-stream", "event: notification\ndata: {\"id\":\"sse-1\",\"type\":\"TASK\",\"message\":\"Assigned\"}\n\n");
            return;
        }
        if ("/api/auth/login".equals(path)) {
            ex.getResponseHeaders().add("Set-Cookie", "refreshToken=rt-1; HttpOnly");
            sendJson(ex, 200, "{\"accessToken\":\"jwt-1\",\"user\":{\"id\":\"u1\",\"email\":\"a@b.com\",\"fullName\":\"Alex\",\"displayAlias\":\"AlexV\",\"role\":\"" + currentRole + "\",\"cefrLevel\":\"B2\"}}");
            return;
        }
        if ("/api/auth/logout".equals(path)) {
            sendJson(ex, 200, "{}");
            return;
        }
        if (forceApiFailure.get() && !"/api/auth/logout".equals(path)) {
            sendJson(ex, 500, "{\"status\":500,\"message\":\"Simulated Error\"}");
            return;
        }
        if ("/api/auth/logout-all".equals(path)) {
            sendJson(ex, 200, "{}");
            return;
        }
        if ("/api/users/me".equals(path)) {
            if ("PUT".equals(method)) {
                String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                currentRole = body.contains("\"TEACHER\"") ? "TEACHER" : (body.contains("\"STUDENT\"") ? "STUDENT" : currentRole);
            }
            if ("DELETE".equals(method)) {
                sendJson(ex, 204, "");
                return;
            }
            String lvl = noPendingTasksMode.get() ? "null" : "\"B2\"";
            sendJson(ex, 200, "{\"id\":\"u1\",\"email\":\"a@b.com\",\"fullName\":\"Alex\",\"displayAlias\":\"AlexV\",\"role\":\"" + currentRole + "\",\"cefrLevel\":" + lvl + "}");
            return;
        }
        if ("/api/subscriptions/me".equals(path)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 200, "{}");
                return;
            }
            sendJson(ex, 200, "{\"tier\":\"FREE\",\"unlimited\":false}");
            return;
        }
        if ("/api/subscriptions/usage".equals(path)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 200, "{\"weekEvaluations\":5,\"evaluationLimit\":-1}");
                return;
            }
            sendJson(ex, 200, "{\"weekEvaluations\":1,\"evaluationLimit\":3}");
            return;
        }
        if ("/api/subscriptions/upgrade".equals(path)) {
            sendJson(ex, 200, "{\"success\":true,\"transactionId\":\"tx-99\"}");
            return;
        }
        if ("/api/notifications".equals(path)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 200, "[{\"id\":\"n2\",\"isRead\":true}]");
                return;
            }
            sendJson(ex, 200, "[{\"id\":\"n1\",\"message\":\"Grade Ready\",\"type\":\"GRADE\",\"isRead\":false,\"referenceId\":\"sub-1\",\"createdAt\":\"Today\"},{\"id\":\"n-min\",\"isRead\":true}]");
            return;
        }
        if ("/api/tasks/topics".equals(path)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 500, "{\"status\":500}");
                return;
            }
            sendJson(ex, 200, "{\"topicsByLevel\":{\"B2\":[\"Conditionals\",\"Passives\"]},\"domains\":[\"Academic\",\"Technology\"]}");
            return;
        }
        if ("/api/tasks".equals(path) && "GET".equals(method)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 200, "[]");
                return;
            }
            sendJson(ex, 200, "[{\"id\":\"t1\",\"assignmentId\":\"a1\",\"type\":\"MCQ\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Conditionals\",\"assignmentStatus\":\"GRADED\",\"latestSubmissionId\":\"sub-1\",\"isTeacherTask\":true,\"template\":true,\"questions\":[{\"id\":\"q1\",\"questionText\":\"Pick\",\"options\":[\"A\",\"B\"],\"correctAnswer\":\"A\"}]},{\"id\":\"t-essay\",\"assignmentId\":\"a-essay\",\"type\":\"ESSAY\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Essay Draft\",\"assignmentStatus\":\"PENDING\"},{\"id\":\"t2\",\"assignmentId\":\"a2\",\"type\":\"MCQ\",\"cefrLevel\":\"B1\",\"grammarTopic\":\"Modals\",\"assignmentStatus\":\"PENDING\",\"isTeacherTask\":false},{\"id\":\"t3\",\"content\":\"Minimal task item without topic or enums\"}]");
            return;
        }
        if ("/api/tasks/t1".equals(path) && "GET".equals(method)) {
            sendJson(ex, 200, "{\"id\":\"t1\",\"assignmentId\":\"a1\",\"type\":\"MCQ\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Conditionals\",\"assignmentStatus\":\"PENDING\",\"isTeacherTask\":false,\"questions\":[{\"id\":\"q1\",\"questionText\":\"Pick\",\"options\":[\"A\",\"B\"],\"correctAnswer\":\"A\"}]}");
            return;
        }
        if ("/api/tasks/generate".equals(path) || "/api/tasks/preview".equals(path) || "/api/tasks/template".equals(path) || "/api/tasks/custom".equals(path) || path.endsWith("/save-template") || path.endsWith("/clone")) {
            sendJson(ex, 200, "{\"id\":\"t-new\",\"assignmentId\":\"a-new\",\"type\":\"MCQ\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Inversion\",\"questions\":[{\"id\":\"qn1\",\"questionText\":\"Q\",\"options\":[\"A\"],\"correctAnswer\":\"A\"}]}");
            return;
        }
        if ("/api/groups/invitations/pending".equals(path)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 200, "[]");
                return;
            }
            sendJson(ex, 200, "[{\"id\":\"inv-1\",\"groupId\":\"g1\",\"groupName\":\"Academic B2\",\"teacherName\":\"Dr. Smith\"}]");
            return;
        }
        if ("/api/groups".equals(path) && "GET".equals(method)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 200, "[{\"id\":\"g2\",\"name\":\"Alternate Cohort\",\"studentCount\":0}]");
                return;
            }
            sendJson(ex, 200, "[{\"id\":\"g1\",\"name\":\"Academic B2\",\"studentCount\":1,\"students\":[{\"id\":\"s1\",\"email\":\"s@b.com\",\"fullName\":\"Sam\",\"cefrLevel\":\"B2\"}],\"pendingStudents\":[{\"id\":\"s2\",\"email\":\"p@b.com\",\"cefrLevel\":\"B1\"}]}]");
            return;
        }
        if ("/api/groups".equals(path) && "POST".equals(method) || "/api/groups/g1".equals(path) && "GET".equals(method) || path.endsWith("/accept")) {
            sendJson(ex, 200, "{\"id\":\"g1\",\"name\":\"Academic B2\",\"studentCount\":1,\"students\":[{\"id\":\"s1\",\"email\":\"s@b.com\",\"fullName\":\"Sam\",\"cefrLevel\":\"B2\"}],\"pendingStudents\":[{\"id\":\"s2\",\"email\":\"p@b.com\",\"cefrLevel\":\"B1\"}]}");
            return;
        }
        if ("/api/progress/me".equals(path) || "/api/progress/group/g1".equals(path)) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 200, "[{\"id\":\"p1\",\"grammarTopic\":\"Conditionals\",\"totalAttempts\":10,\"errorCount\":0,\"masteryScore\":96.0},{\"id\":\"p2\",\"grammarTopic\":\"Modals\",\"totalAttempts\":10,\"errorCount\":0,\"masteryScore\":0.92}]");
                return;
            }
            sendJson(ex, 200, "[{\"id\":\"p1\",\"grammarTopic\":\"Conditionals\",\"totalAttempts\":10,\"errorCount\":4,\"masteryScore\":0.60},{\"id\":\"p2\",\"grammarTopic\":\"Modals\",\"totalAttempts\":10,\"errorCount\":1,\"masteryScore\":0.92}]");
            return;
        }
        if ("/api/progress/level-up/confirm".equals(path)) {
            sendJson(ex, 200, "{\"id\":\"u1\",\"cefrLevel\":\"C1\",\"role\":\"STUDENT\"}");
            return;
        }
        if (path.startsWith("/api/leaderboard/group/")) {
            if (noPendingTasksMode.get()) {
                sendJson(ex, 500, "{\"status\":500}");
                return;
            }
            sendJson(ex, 200, "[{\"rank\":1,\"displayAlias\":\"AlexV\",\"cefrLevel\":\"B2\",\"completedTasks\":12,\"averageScore\":91.0,\"weeklyScore\":450},{\"rank\":2,\"fullName\":\"Anon\",\"weeklyScore\":100}]");
            return;
        }
        if (path.startsWith("/api/export/group/") && !path.endsWith("/preview")) {
            sendRaw(ex, 200, "text/csv", "student,avg\nAlexV,91\n");
            return;
        }
        if (path.endsWith("/preview")) {
            sendJson(ex, 200, "{\"groupId\":\"g1\",\"groupName\":\"Academic B2\",\"activeStudentCount\":1,\"homeworkReports\":[{\"taskId\":\"t1\",\"grammarTopic\":\"Conditionals\",\"totalPoints\":20,\"studentResults\":[{\"studentId\":\"s1\",\"studentName\":\"Sam\",\"email\":\"s@b.com\",\"submissionId\":\"sub-1\",\"status\":\"GRADED\",\"score\":18.0,\"totalPoints\":20,\"percentage\":90.0,\"teacherComment\":\"Strong\"},{\"studentId\":\"s2\",\"status\":\"PENDING\",\"totalPoints\":20},{\"studentId\":\"s3\",\"studentName\":\"Mia\",\"submissionId\":\"sub-remote-99\",\"status\":\"GRADED\",\"totalPoints\":20,\"percentage\":85.0}]}]}");
            return;
        }
        if ("/api/submissions/teacher".equals(path)) {
            sendJson(ex, 200, "[{\"id\":\"sub-1\",\"studentName\":\"Sam\",\"grammarTopic\":\"Conditionals\",\"submissionType\":\"TEXT\",\"score\":82.0,\"effectiveScore\":82.0,\"teacherComment\":\"Good\"},{\"id\":\"sub-min\",\"score\":70.0,\"overrideScore\":75.0}]");
            return;
        }
        if (path.startsWith("/api/submissions/") && !path.contains("text") && !path.contains("image")) {
            sendJson(ex, 200, "{\"id\":\"sub-1\",\"studentName\":\"Sam\",\"grammarTopic\":\"Conditionals\",\"submissionType\":\"TEXT\",\"score\":88.0,\"effectiveScore\":92.0,\"overrideScore\":92.0,\"teacherComment\":\"Updated\",\"items\":[{\"questionNumber\":1,\"sentence\":\"Q1\",\"studentAnswer\":\"go\",\"correctAnswer\":\"went\",\"isCorrect\":false,\"explanation\":\"Past tense\"}]}");
            return;
        }
        if ("/api/submissions/text".equals(path) || "/api/submissions/image".equals(path)) {
            sendJson(ex, 200, "{\"id\":\"sub-2\",\"grammarTopic\":\"Essay\",\"score\":89.0,\"effectiveScore\":89.0,\"feedback\":\"Clear argument\"}");
            return;
        }
        if ("/api/sessions/active".equals(path)) {
            sendJson(ex, 204, "");
            return;
        }
        if ("/api/sessions/start".equals(path)) {
            sendJson(ex, 200, "{\"id\":\"ses-1\",\"currentQuestionIndex\":0,\"currentDifficulty\":2,\"status\":\"IN_PROGRESS\"}");
            return;
        }
        if ("/api/sessions/ses-1/next-question".equals(path)) {
            sendJson(ex, 200, "{\"id\":\"cq-1\",\"questionText\":\"Adaptive question?\"}");
            return;
        }
        if ("/api/sessions/ses-1/answer".equals(path)) {
            boolean done = catStep.incrementAndGet() >= 2;
            sendJson(ex, 200, "{\"correct\":true,\"correctAnswer\":\"A\",\"explanation\":\"Rule\",\"newDifficulty\":3,\"currentQuestionIndex\":1,\"completed\":" + done + "}");
            return;
        }
        if ("/api/sessions/ses-1/complete".equals(path)) {
            sendJson(ex, 200, "{\"id\":\"sub-cat\",\"grammarTopic\":\"CAT\",\"score\":95.0,\"effectiveScore\":95.0}");
            return;
        }
        if ("/api/api-keys".equals(path) && "GET".equals(method)) {
            sendJson(ex, 200, "[{\"id\":\"k1\",\"provider\":\"OPENROUTER\",\"modelName\":\"nvidia/nemotron\",\"createdAt\":\"Today\"}]");
            return;
        }
        if ("/api/api-keys".equals(path) && "POST".equals(method)) {
            sendJson(ex, 200, "{\"id\":\"k2\",\"provider\":\"GEMINI\",\"modelName\":\"gemini\"}");
            return;
        }
        if ("/api/curriculum/custom".equals(path) && "GET".equals(method)) {
            sendJson(ex, 200, "[{\"id\":\"c1\",\"title\":\"Connectors\",\"curriculumType\":\"RULE\",\"content\":\"Use However.\"}]");
            return;
        }
        if ("/api/curriculum/custom".equals(path) && "POST".equals(method)) {
            sendJson(ex, 200, "{\"id\":\"c2\",\"title\":\"Cohesion\",\"curriculumType\":\"RULE\",\"content\":\"Use Therefore.\"}");
            return;
        }
        if ("/api/tasks/curriculum/upload".equals(path)) {
            sendJson(ex, 200, "{\"fileName\":\"rules.txt\",\"fileType\":\"RULE\"}");
            return;
        }
        sendJson(ex, 200, "");
    }

    private static void sendJson(HttpExchange ex, int code, String body) throws IOException {
        sendRaw(ex, code, "application/json", body);
    }

    private static void sendRaw(HttpExchange ex, int code, String ct, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", ct);
        ex.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
        if (bytes.length > 0) {
            try (OutputStream os = ex.getResponseBody()) {
                os.write(bytes);
            }
        } else {
            ex.close();
        }
    }

    @Test
    void endToEndStudentEducatorProfileAndNotificationFlowsPassHeadless(@TempDir Path tmpDir) throws Exception {
        LinguaOptimaApiClient client = new LinguaOptimaApiClient(new OkHttpTransport(), new TokenPersistence.InMemory());
        client.setBaseUrl(baseUrl);
        AppSessionController controller = new AppSessionController(client);
        OfflineDraftStore drafts = new OfflineDraftStore(tmpDir.resolve("drafts.json").toFile());
        File dummyImg = tmpDir.resolve("essay.jpg").toFile();
        Files.write(dummyImg.toPath(), new byte[]{1, 2, 3, 4});
        File reportOut = tmpDir.resolve("cohort.csv").toFile();
        File rulesFile = tmpDir.resolve("rules.txt").toFile();
        Files.writeString(rulesFile.toPath(), "Rule 1", StandardCharsets.UTF_8);

        MockDialogs dialogs = new MockDialogs();
        dialogs.openFiles = new File[]{dummyImg};
        dialogs.saveFile = reportOut;

        MainContentPane root = new MainContentPane(controller, drafts, BackgroundTaskRunner.SYNCHRONOUS, dialogs);
        root.bootstrapAndRoute();
        assertEquals(MainContentPane.CARD_LOGIN, root.getCurrentCard());

        // Sign in cleanly via LoginPanel
        PanelTestSupport.signIn(root.getLoginPanel(), baseUrl, "a@b.com", "secret123");
        assertEquals(MainContentPane.CARD_STUDENT, root.getCurrentCard());

        // Student Workspace flows + error fallbacks
        PanelTestSupport.exerciseStudentWorkspace(
            root.getStudentPanel(),
            drafts,
            forceApiFailure,
            c -> dialogs.confirmAnswer = c,
            files -> dialogs.openFiles = files
        );

        // Notifications panel & SSE live prepend (unread + read-minimal + failure)
        root.getNotificationsBtn().doClick();
        assertEquals(MainContentPane.CARD_NOTIFICATIONS, root.getCurrentCard());
        NotificationItem live = new NotificationItem();
        live.id = "n-live"; live.type = NotificationType.GRADE; live.message = "Graded";
        root.handleIncomingLiveEvent(live);
        NotificationItem liveReadMin = new NotificationItem();
        liveReadMin.id = "n-read-min"; liveReadMin.isRead = true; liveReadMin.message = "Info";
        root.handleIncomingLiveEvent(liveReadMin);
        javax.swing.SwingUtilities.invokeAndWait(() -> root.handleIncomingLiveEvent(live));
        PanelTestSupport.exerciseNotifications(root.getNotificationsPanel(), forceApiFailure);

        // Switch role to Teacher & exercise all Educator workflows
        root.getSwitchRoleBtn().doClick();
        assertEquals(MainContentPane.CARD_TEACHER, root.getCurrentCard());
        PanelTestSupport.exerciseTeacherWorkspace(
            root.getTeacherPanel(),
            forceApiFailure,
            c -> dialogs.confirmAnswer = c,
            f -> dialogs.saveFile = f,
            files -> dialogs.openFiles = files,
            reportOut,
            rulesFile
        );
        assertTrue(reportOut.exists());

        // Profile, Plan, BYOK, Security, Bootstrap restore & Logout
        root.getProfileBtn().doClick();
        assertEquals(MainContentPane.CARD_PROFILE, root.getCurrentCard());
        PanelTestSupport.exerciseProfileSettings(root.getProfilePanel(), forceApiFailure, c -> dialogs.confirmAnswer = c);
        root.getWorkspaceBtn().doClick();

        // MainContentPane unauthenticated + error switchRole + double startNotificationStream
        root.startNotificationStream();
        MainContentPane restored = new MainContentPane(controller, drafts, BackgroundTaskRunner.SYNCHRONOUS, dialogs);
        restored.bootstrapAndRoute();
        assertEquals(MainContentPane.CARD_STUDENT, restored.getCurrentCard());

        forceApiFailure.set(true);
        restored.getSwitchRoleBtn().doClick();
        restored.getTeacherPanel().refreshAllData();
        forceApiFailure.set(false);

        root.getLogoutBtn().doClick();
        assertEquals(MainContentPane.CARD_LOGIN, root.getCurrentCard());
        root.startNotificationStream(); // unauthenticated early return
        restored.navigateToActiveWorkspace();

        // Cover restoreEssayDraft when persisted draft exists, high mastery levelUpReady, and emptyTeacher groups
        drafts.saveDraft("essay", "Preloaded essay draft");
        noPendingTasksMode.set(true);
        MainContentPane withDraft = new MainContentPane(controller, drafts, BackgroundTaskRunner.SYNCHRONOUS, dialogs);
        PanelTestSupport.signIn(withDraft.getLoginPanel(), baseUrl, "a@b.com", "secret123");
        withDraft.getProfilePanel().refreshData();
        withDraft.getTeacherPanel().refreshAllData();
        forceApiFailure.set(true);
        withDraft.getProfilePanel().refreshData(); // apiKeys fetch failure
        forceApiFailure.set(false);
        withDraft.getNotificationsBtn().doClick();
        PanelTestSupport.exerciseNotifications(withDraft.getNotificationsPanel(), forceApiFailure);
        com.linguaoptima.desktop.panels.StudentWorkspacePanel noDraftPanel =
            new com.linguaoptima.desktop.panels.StudentWorkspacePanel(controller, null, BackgroundTaskRunner.SYNCHRONOUS, dialogs);
        PanelTestSupport.exerciseNullDraftAndAccessors(withDraft.getStudentPanel(), noDraftPanel);
        com.linguaoptima.desktop.panels.StudentWorkspacePanel badDraftPanel =
            new com.linguaoptima.desktop.panels.StudentWorkspacePanel(controller, new OfflineDraftStore(tmpDir.toFile()), BackgroundTaskRunner.SYNCHRONOUS, dialogs);
        PanelTestSupport.exerciseBadDraftRetry(badDraftPanel);
        noPendingTasksMode.set(false);
        client.setBaseUrl("http://127.0.0.1:1");
        restored.stopNotificationStream();
        Thread.sleep(100);
        restored.startNotificationStream();
        Thread.sleep(120);
        client.setBaseUrl(baseUrl);
        PanelTestSupport.exerciseSecurityExit(root.getProfilePanel(), forceApiFailure);
        root.getLogoutBtn().doClick();
        withDraft.getProfilePanel().refreshData(); // unauthenticated null user branch
    }

    static final class MockDialogs implements DialogService {
        File[] openFiles = new File[0];
        File saveFile;
        boolean confirmAnswer = true;

        @Override public void showInfo(Component p, String t, String m) {}
        @Override public void showError(Component p, String t, String m) {}
        @Override public boolean confirm(Component p, String t, String m) { return confirmAnswer; }
        @Override public File[] chooseOpenFiles(Component p, String t) { return openFiles; }
        @Override public File chooseSaveFile(Component p, String n) { return saveFile; }
    }
}
