/**
 * @file NetworkAndSessionTest.java
 * @brief Full integration & unit tests over embedded HttpServer covering OkHttpTransport, TokenPersistence, SSE, ApiClient refresh, and AppSessionController.
 */
package com.linguaoptima.client;

import com.linguaoptima.client.dto.AuthModels.*;
import com.linguaoptima.client.dto.EducatorModels.*;
import com.linguaoptima.client.dto.SubmissionModels.*;
import com.linguaoptima.client.dto.TaskModels.*;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.Role;
import com.linguaoptima.client.net.*;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class NetworkAndSessionTest {

    private HttpServer server;
    private String baseUrl;
    private final AtomicInteger unreadMode = new AtomicInteger(0);
    private final AtomicInteger expireOnceFlag = new AtomicInteger(1);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/", this::handleRequest);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void handleRequest(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();
        String auth = ex.getRequestHeaders().getFirst("Authorization");

        if ("/api/auth/login".equals(path)) {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (body.contains("fail@b.com")) {
                send(ex, 401, "application/json", "{\"status\":401,\"errorCode\":\"BAD_CREDS\",\"message\":\"Bad creds\"}");
                return;
            }
            ex.getResponseHeaders().add("Set-Cookie", "refreshToken=rt-123; Path=/api/auth; HttpOnly");
            send(ex, 200, "application/json", """
                {"accessToken":"jwt-1","tokenType":"Bearer","expiresIn":900,"user":{"id":"u1","email":"a@b.com","fullName":"Alex","role":"STUDENT","cefrLevel":"B2"}}
                """);
            return;
        }
        if ("/api/auth/register".equals(path) || "/api/auth/google".equals(path)) {
            ex.getResponseHeaders().add("Set-Cookie", "refreshToken=rt-reg; Path=/api/auth; HttpOnly");
            send(ex, 200, "application/json", """
                {"accessToken":"jwt-reg","user":{"id":"u1","email":"a@b.com","fullName":"Alex","role":"STUDENT","cefrLevel":"B1"}}
                """);
            return;
        }
        if ("/api/auth/refresh".equals(path)) {
            String rt = ex.getRequestHeaders().getFirst("X-Refresh-Token");
            if (!"rt-123".equals(rt) && !"rt-reg".equals(rt)) {
                send(ex, 401, "application/json", "{\"status\":401,\"message\":\"Invalid refresh\"}");
                return;
            }
            send(ex, 200, "application/json", """
                {"accessToken":"jwt-refreshed","user":{"id":"u1","email":"a@b.com","fullName":"Alex","role":"STUDENT","cefrLevel":"B2"}}
                """);
            return;
        }
        if ("/api/auth/send-verification-code".equals(path) || "/api/auth/reset-password".equals(path)) {
            String reqBody = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (reqBody.contains("fail-public")) {
                send(ex, 429, "text/plain", "Rate limited");
                return;
            }
            send(ex, 200, "application/json", "{\"message\":\"ok\",\"email\":\"a@b.com\"}");
            return;
        }
        if ("/api/auth/forgot-password".equals(path) || "/api/auth/logout".equals(path) || "/api/auth/logout-all".equals(path)) {
            send(ex, 200, "application/json", "{}");
            return;
        }
        if ("/api/tasks".equals(path) && "GET".equals(method)) {
            if (expireOnceFlag.getAndDecrement() == 1 && "Bearer jwt-1".equals(auth)) {
                send(ex, 401, "application/json", "{\"status\":401,\"errorCode\":\"TOKEN_EXPIRED\",\"message\":\"Expired\"}");
                return;
            }
            send(ex, 200, "application/json", "[{\"id\":\"t1\",\"type\":\"MCQ\",\"cefrLevel\":\"B2\",\"grammarTopic\":\"Conditionals\"}]");
            return;
        }
        if ("/api/notifications/stream".equals(path)) {
            if ("Bearer bad".equals(auth)) {
                send(ex, 401, "text/plain", "Unauthorized");
                return;
            }
            send(ex, 200, "text/event-stream", ": keepalive\n\nevent: notification\ndata: {\"id\":\"n-sse\",\"message\":\"New Grade\",\"type\":\"GRADE\"}\n\n");
            return;
        }
        if ("/api/notifications/unread-count".equals(path)) {
            int mode = unreadMode.getAndIncrement() % 4;
            String body = mode == 0 ? "5" : (mode == 1 ? "{\"unreadCount\":2}" : (mode == 2 ? "{}" : "   "));
            send(ex, 200, "application/json", body);
            return;
        }
        if ("/api/sessions/active".equals(path)) {
            if ("GET".equals(method) && "Bearer active-ses".equals(auth)) {
                send(ex, 200, "application/json", "{\"id\":\"ses-active\",\"status\":\"IN_PROGRESS\"}");
                return;
            }
            send(ex, 204, "application/json", "");
            return;
        }
        if ("/api/users/me".equals(path)) {
            if ("DELETE".equals(method)) {
                send(ex, 204, "application/json", "");
                return;
            }
            String role = "PUT".equals(method) ? "TEACHER" : "STUDENT";
            send(ex, 200, "application/json", "{\"id\":\"u1\",\"email\":\"a@b.com\",\"fullName\":\"Alex\",\"role\":\"" + role + "\",\"cefrLevel\":\"B2\"}");
            return;
        }
        if ("/api/users/me/password".equals(path) || path.endsWith("/assign") || path.endsWith("/read") || path.endsWith("/read-all") || path.endsWith("/decline") || path.endsWith("/transfer") || path.endsWith("/students") || path.contains("/students/") || "/api/tasks/takeover".equals(path) || "/api/subscriptions/downgrade".equals(path)) {
            send(ex, 200, "application/json", "");
            return;
        }
        if ("DELETE".equals(method)) {
            send(ex, 204, "application/json", "");
            return;
        }
        if (path.startsWith("/api/export/group/") && !path.endsWith("/preview")) {
            send(ex, 200, "text/csv", "student,score\nAlex,90\n");
            return;
        }
        if (path.endsWith("/preview")) {
            send(ex, 200, "application/json", "{\"groupId\":\"g1\",\"groupName\":\"B2\",\"homeworkReports\":[{\"taskId\":\"t1\",\"grammarTopic\":\"Modals\",\"totalPoints\":20,\"studentResults\":[{\"studentName\":\"Alex\",\"status\":\"GRADED\",\"score\":18.0,\"totalPoints\":20,\"percentage\":90.0,\"submissionId\":\"sub1\",\"overrideScore\":90.0,\"isLate\":false}]}]}");
            return;
        }
        if ("/api/tasks/topics".equals(path)) {
            send(ex, 200, "application/json", "{\"domains\":[\"Academic\"]}");
            return;
        }
        if ("/api/tasks/generation-status".equals(path)) {
            send(ex, 200, "application/json", "{\"generating\":false,\"currentDevice\":true}");
            return;
        }
        if ("/api/submissions/image".equals(path) || "/api/tasks/curriculum/upload".equals(path)) {
            if ("Bearer expired-img".equals(auth)) {
                send(ex, 401, "application/json", "{\"status\":401,\"message\":\"Expired\"}");
                return;
            }
            if ("Bearer force-400".equals(auth)) {
                send(ex, 400, "application/json", "{\"status\":400,\"message\":\"Bad image\"}");
                return;
            }
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(body.contains("filename=\""));
            String out = path.contains("image") ? "{\"id\":\"sub-img\",\"score\":92}" : "{\"fileName\":\"rules.txt\",\"fileType\":\"RULE\"}";
            send(ex, 200, "application/json", out);
            return;
        }
        if ("/api/error-json".equals(path)) {
            send(ex, 400, "application/json", "{\"status\":400,\"errorCode\":\"BAD_INPUT\",\"message\":\"Invalid\",\"errors\":[\"field missing\"]}");
            return;
        }
        if ("/api/error-braced".equals(path)) {
            send(ex, 400, "application/json", "{not-json");
            return;
        }
        if ("/api/error-empty".equals(path)) {
            send(ex, 500, "text/plain", "");
            return;
        }
        if ("/api/error-524".equals(path)) {
            send(ex, 524, "text/html", "timeout");
            return;
        }
        if ("/api/notifications".equals(path)) {
            if ("Bearer fail-meta".equals(auth)) {
                send(ex, 500, "text/plain", "meta-err");
                return;
            }
            if ("Bearer non-empty".equals(auth)) {
                send(ex, 200, "application/json", "[{\"id\":\"n1\",\"isRead\":false},{\"id\":\"n2\",\"isRead\":true}]");
                return;
            }
        }
        if ("/api/subscriptions/me".equals(path) || "/api/subscriptions/usage".equals(path)) {
            if ("Bearer fail-meta".equals(auth)) {
                send(ex, 500, "text/plain", "sub-err");
                return;
            }
        }
        if ((path.equals("/api/groups") && "GET".equals(method)) || path.equals("/api/groups/invitations/pending") || path.endsWith("/tasks") && path.contains("/groups/") || path.startsWith("/api/leaderboard/") || path.startsWith("/api/progress/") && !path.contains("level-up") || path.equals("/api/notifications") || (path.equals("/api/api-keys") && "GET".equals(method)) || path.startsWith("/api/submissions/me") || path.startsWith("/api/submissions/teacher") || path.startsWith("/api/submissions/group/") || path.startsWith("/api/curriculum/custom") && "GET".equals(method) || path.contains("pronunciation-packs")) {
            send(ex, 200, "application/json", "[]");
            return;
        }
        send(ex, 200, "application/json", "{\"id\":\"gen-1\",\"success\":true}");
    }

    private static void send(HttpExchange ex, int code, String ct, String body) throws IOException {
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
    void fullClientWorkflowPersistenceRefreshMultipartSseAndSessionController(@TempDir Path tempDir) throws Exception {
        File propFile = tempDir.resolve("session/client.properties").toFile();
        TokenPersistence persistence = new TokenPersistence.PropertiesFile(propFile);
        LinguaOptimaApiClient client = new LinguaOptimaApiClient(new OkHttpTransport(), persistence);
        client.setBaseUrl(baseUrl + "/api/");
        assertEquals(baseUrl + "/api", client.getApiBaseUrl());
        assertEquals(TokenPersistence.DEFAULT_BASE_URL, LinguaOptimaApiClient.normalizeRootUrl("   "));

        AppSessionController controller = new AppSessionController(client);
        AtomicInteger notificationsFired = new AtomicInteger();
        controller.addListener(c -> notificationsFired.incrementAndGet());
        assertFalse(controller.bootstrapSession());

        UserProfile user = controller.login("a@b.com", "secret123");
        assertEquals("Alex", user.fullName);
        assertTrue(controller.isAuthenticated());
        assertFalse(controller.isEducator());
        assertTrue(notificationsFired.get() > 0);

        // Reload from file-backed persistence to exercise PropertiesFile load + bootstrapSession refresh
        LinguaOptimaApiClient client2 = new LinguaOptimaApiClient(new OkHttpTransport(), new TokenPersistence.PropertiesFile(propFile));
        TokenPersistence.SessionSnapshot snap = client2.getSessionSnapshot();
        snap.accessToken = null;
        persistence.save(snap);
        AppSessionController controller2 = new AppSessionController(new LinguaOptimaApiClient(new OkHttpTransport(), persistence));
        assertTrue(controller2.bootstrapSession());

        // Trigger 401 -> single-flight automatic refresh -> 200 on getTasks()
        List<TaskItem> tasks = client.getTasks();
        assertEquals("t1", tasks.get(0).id);
        assertEquals("jwt-refreshed", client.getSessionSnapshot().accessToken);

        // Exercise SSE live stream parsing
        List<NotificationItem> sseItems = new ArrayList<>();
        try (HttpTransport.StreamHandle handle = client.openNotificationStream()) {
            SseNotificationClient.consumeStream(handle.inputStream(), sseItems::add);
        }
        assertEquals(1, sseItems.size());
        assertEquals("n-sse", sseItems.get(0).id);

        // Test PATCH, multipart uploads, exports, groups, progress, keys
        client.markNotificationRead("n1");
        controller.markAllNotificationsRead();
        assertEquals(5, client.getUnreadCount());
        assertEquals(2, client.getUnreadCount());
        assertEquals(0, client.getUnreadCount());
        assertEquals(0, client.getUnreadCount());
        assertSame(client, controller.getApiClient());
        assertNotNull(controller.getCurrentUser());
        assertEquals(0, controller.getUnreadCount());

        var imgSub = client.submitImages(
            List.of(HttpTransport.MultipartPart.file("files", "hw.jpg", "image/jpeg", new byte[]{1, 2, 3})),
            "a1"
        );
        assertEquals("sub-img", imgSub.id);
        assertEquals("rules.txt", client.uploadCurriculumFile("rules.txt", "text/plain", new byte[]{4, 5}, "RULE", "Modals").fileName);

        byte[] csv = client.downloadGroupReport("g1", "CSV", "2026-01-01", "2026-12-01");
        assertTrue(new String(csv, StandardCharsets.UTF_8).contains("Alex,90"));
        var preview = client.getGroupReportPreview("g1", null, null);
        assertEquals("B2", preview.groupName);
        var cell = preview.homeworkReports.get(0).studentResults.get(0);
        assertEquals("sub1", cell.submissionId);
        assertEquals(90.0, cell.overrideScore);
        assertFalse(Boolean.TRUE.equals(cell.isLate));

        client.sendVerificationCode("a@b.com");
        client.register(new RegisterRequest());
        client.googleLogin("tok", Role.STUDENT);
        client.forgotPassword("a@b.com");
        client.resetPassword(new ResetPasswordRequest());
        client.changePassword(new ChangePasswordRequest());
        client.updateStudentName("u1", "Alex Updated");
        client.getTopicsCatalog();
        client.getTaskById("t1");
        client.generateTask(new TaskGenerateParams());
        client.previewTask(new TaskGenerateParams());
        client.saveTemplate(new TaskGenerateParams());
        client.cloneTemplate("t1");
        client.createCustomTask(new CreateCustomTaskPayload());
        client.updateTask("t1", new CreateCustomTaskPayload());
        client.assignTask("t1", new AssignTaskPayload());
        client.getGenerationStatus();
        client.takeoverGeneration();
        client.explainSentence(new ExplainSentenceRequest("Hi", "Ctx", CefrLevel.A2));
        client.getPronunciationPacks("B2");
        client.getPronunciationPacks(null);
        client.getCurriculumReference("B2", "Modals");
        client.getCustomCurriculum("RULE");
        client.getCustomCurriculum(null);
        client.createCustomCurriculum(new CreateCustomCurriculumPayload());
        client.deleteCustomCurriculum("c1");
        client.startAdaptiveSession("a1");
        assertNull(client.getActiveAdaptiveSession());
        client.getNextQuestion("s1");
        client.submitAdaptiveAnswer("s1", new AnswerRequestPayload("q1", "a"));
        client.completeAdaptiveSession("s1");
        client.abandonAdaptiveSession("s1");
        client.submitText(new TextSubmissionPayload("a1", "t1", "hi", "GRAMMAR"));
        client.getMySubmissions();
        client.getTeacherSubmissions();
        client.getGroupSubmissions("g1");
        client.getSubmissionById("sub1");
        var overrideReq = new OverridePayload();
        overrideReq.overrideScore = 92.0;
        overrideReq.originalText = "Corrected essay text";
        client.overrideScore("sub1", overrideReq);
        client.getGroups();
        client.createGroup("Cohort");
        client.getGroup("g1");
        client.addStudentToGroup("g1", "x@y.com");
        client.removeStudentFromGroup("g1", "s1");
        client.deleteGroup("g1");
        client.getPendingInvitations();
        client.acceptInvitation("g1");
        client.declineInvitation("g1");
        client.getGroupTasks("g1");
        client.transferTask("g1", "t1", new TransferTaskPayload());
        client.getGroupLeaderboard("g1");
        client.getMyProgress();
        client.getMyGaps();
        client.getGroupProgress("g1");
        client.confirmLevelUp();
        client.upgradeSubscription(new UpgradePayload());
        client.downgradeSubscription();
        client.addApiKey(new CreateApiKeyPayload());
        client.getApiKeys();
        client.deleteApiKey("k1");

        UserProfile switched = controller.toggleRole();
        assertEquals(Role.TEACHER, switched.role);
        assertTrue(controller.isEducator());
        assertNotNull(controller.getSubscription());
        assertNotNull(controller.getUsage());
        assertTrue(controller.getNotifications().isEmpty());

        controller.logout();
        assertFalse(controller.isAuthenticated());
        client.logoutAllDevices();
        client.deleteAccount();
    }

    @Test
    void inMemoryPersistenceCookiesErrorsAndSseEdgeCases() throws Exception {
        TokenPersistence.InMemory mem = new TokenPersistence.InMemory();
        var s = mem.load();
        s.accessToken = "tok";
        s.refreshToken = "bad-rt";
        mem.save(s);
        LinguaOptimaApiClient client = new LinguaOptimaApiClient(new OkHttpTransport(), mem);
        client.setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());

        assertThrows(ApiException.class, client::refreshSession);
        assertThrows(ApiException.class, client::refreshSession);

        AppSessionController ctrl = new AppSessionController(client);
        assertThrows(IllegalStateException.class, ctrl::toggleRole);

        // Bad server URL yields typed network ApiException
        LinguaOptimaApiClient offlineClient = new LinguaOptimaApiClient(new OkHttpTransport(), new TokenPersistence.InMemory());
        offlineClient.setBaseUrl("http://127.0.0.1:1");
        ApiException netEx = assertThrows(ApiException.class, () -> offlineClient.login("a@b.com", "pw"));
        assertTrue(netEx.isNetworkError());

        // Error parsing branches (524 + ApiError JSON) + bad SSE + session register
        HttpResponseCheckHelper.verifyErrors(baseUrl, mem);

        // Notification list branch + AppSessionController.register & bootstrap failure
        NotificationItem unread = new NotificationItem();
        unread.id = "n-u";
        unread.isRead = false;
        AppSessionController ctrlReg = new AppSessionController(client);
        ctrlReg.register(new RegisterRequest());
        ctrlReg.removeListener(c -> {});

        // Bad SSE HTTP 401
        TokenPersistence.SessionSnapshot badSnap = new TokenPersistence.SessionSnapshot();
        badSnap.baseUrl = baseUrl;
        badSnap.accessToken = "bad";
        TokenPersistence.InMemory badMem = new TokenPersistence.InMemory();
        badMem.save(badSnap);
        LinguaOptimaApiClient badSseClient = new LinguaOptimaApiClient(new OkHttpTransport(), badMem);
        assertThrows(IOException.class, badSseClient::openNotificationStream);
        assertTrue(new AppSessionController(badSseClient).bootstrapSession()); // /users/me returns 200 on mock
        badSseClient.setBaseUrl("http://127.0.0.1:1");
        assertFalse(new AppSessionController(badSseClient).bootstrapSession());

        // Cookie parser edge cases
        List<String> cookiesWithNull = new ArrayList<>();
        cookiesWithNull.add(null);
        cookiesWithNull.add("refreshToken=abc; HttpOnly");
        assertNull(LinguaOptimaApiClient.extractRefreshTokenCookie(null));
        assertNull(LinguaOptimaApiClient.extractRefreshTokenCookie(List.of("foo=bar; Path=/")));
        assertEquals("abc", LinguaOptimaApiClient.extractRefreshTokenCookie(cookiesWithNull));
        assertTrue(LinguaOptimaApiClient.orEmpty(null).isEmpty());
        assertEquals(AIProvider.GEMINI.getDisplayName(), "Google Gemini");

        // SSE parser standalone checks including multiline data block
        List<NotificationItem> out = new ArrayList<>();
        String sseRaw = "event: connected\ndata: {}\n\ndata: {invalid-json}\n\nevent: notification\ndata: {\"id\":\"n9\",\ndata: \"message\":\"Hi\"}\n";
        SseNotificationClient.consumeStream(new ByteArrayInputStream(sseRaw.getBytes(StandardCharsets.UTF_8)), out::add);
        assertEquals(1, out.size());
        SseNotificationClient.consumeStream(null, out::add);

        // Additional edge coverage: single-arg constructor, OkHttp DELETE with body & empty headers, multipart 401 refresh + network failure, PropertiesFile I/O error
        LinguaOptimaApiClient singleArgClient = new LinguaOptimaApiClient(new TokenPersistence.InMemory());
        assertNotNull(singleArgClient.getSessionSnapshot());

        OkHttpTransport rawTransport = new OkHttpTransport();
        var delResp = rawTransport.execute("DELETE", baseUrl + "/api/tasks/custom", java.util.Map.of(), "{}".getBytes(StandardCharsets.UTF_8), null);
        assertEquals(204, delResp.statusCode);
        assertTrue(delResp.headersIgnoreCase(null).isEmpty());

        TokenPersistence.InMemory imgMem = new TokenPersistence.InMemory();
        TokenPersistence.SessionSnapshot imgSnap = new TokenPersistence.SessionSnapshot();
        imgSnap.baseUrl = baseUrl;
        imgSnap.accessToken = "expired-img";
        imgSnap.refreshToken = "rt-123";
        imgMem.save(imgSnap);
        LinguaOptimaApiClient imgClient = new LinguaOptimaApiClient(rawTransport, imgMem);
        assertEquals("sub-img", imgClient.submitImages(List.of(HttpTransport.MultipartPart.file("files", "a.png", null, new byte[]{1})), "a1").id);

        imgSnap.accessToken = "force-400";
        imgSnap.refreshToken = null;
        imgMem.save(imgSnap);
        LinguaOptimaApiClient errImgClient = new LinguaOptimaApiClient(rawTransport, imgMem);
        assertThrows(ApiException.class, () -> errImgClient.submitImages(List.of(HttpTransport.MultipartPart.field("meta", "v")), null));
        errImgClient.setBaseUrl("http://127.0.0.1:1");
        assertThrows(ApiException.class, () -> errImgClient.submitImages(List.of(HttpTransport.MultipartPart.field("meta", "v")), null));
        errImgClient.logout(); // Swallows ApiException gracefully and clears session

        // AppSessionController non-empty notifications & meta errors + unauthenticated refreshDashboardMeta
        AppSessionController unauthCtrl = new AppSessionController(new LinguaOptimaApiClient(rawTransport, new TokenPersistence.InMemory()));
        unauthCtrl.refreshDashboardMeta();

        TokenPersistence.InMemory metaMem = new TokenPersistence.InMemory();
        TokenPersistence.SessionSnapshot metaSnap = new TokenPersistence.SessionSnapshot();
        metaSnap.baseUrl = baseUrl;
        metaSnap.accessToken = "non-empty";
        metaMem.save(metaSnap);
        AppSessionController nonEmptyCtrl = new AppSessionController(new LinguaOptimaApiClient(rawTransport, metaMem));
        assertTrue(nonEmptyCtrl.bootstrapSession());
        assertEquals(1, nonEmptyCtrl.getUnreadCount());
        nonEmptyCtrl.markAllNotificationsRead();
        assertEquals(0, nonEmptyCtrl.getUnreadCount());

        metaSnap.accessToken = "fail-meta";
        metaMem.save(metaSnap);
        AppSessionController failMetaCtrl = new AppSessionController(new LinguaOptimaApiClient(rawTransport, metaMem));
        assertTrue(failMetaCtrl.bootstrapSession());

        // PropertiesFile I/O failure when target path is an existing directory
        File dirProp = java.nio.file.Files.createTempDirectory("prop-dir-test").toFile();
        TokenPersistence.PropertiesFile brokenProp = new TokenPersistence.PropertiesFile(dirProp);
        assertThrows(IllegalStateException.class, brokenProp::load);
    }

    private static final class HttpResponseCheckHelper {
        static void verifyErrors(String baseUrl, TokenPersistence.InMemory mem) throws IOException {
            LinguaOptimaApiClient c = new LinguaOptimaApiClient(new OkHttpTransport(), mem);
            c.setBaseUrl(baseUrl);
            ApiException ex400 = assertThrows(ApiException.class, () -> c.getTaskById("../error-json"));
            assertTrue(ex400.getMessage().contains("field missing"));
            ApiException exBraced = assertThrows(ApiException.class, () -> c.getTaskById("../error-braced"));
            assertEquals("HTTP_400", exBraced.getErrorCode());
            ApiException exEmpty = assertThrows(ApiException.class, () -> c.getTaskById("../error-empty"));
            assertEquals("HTTP 500", exEmpty.getMessage());
            ApiException ex524 = assertThrows(ApiException.class, () -> c.getTaskById("../error-524"));
            assertTrue(ex524.isNetworkError());
            assertEquals("GATEWAY_TIMEOUT", ex524.getErrorCode());
            assertThrows(ApiException.class, () -> c.sendVerificationCode("fail-public"));
            assertThrows(ApiException.class, () -> c.login("fail@b.com", "wrong"));

            TokenPersistence.InMemory actMem = new TokenPersistence.InMemory();
            TokenPersistence.SessionSnapshot actSnap = new TokenPersistence.SessionSnapshot();
            actSnap.baseUrl = baseUrl;
            actSnap.accessToken = "active-ses";
            actMem.save(actSnap);
            LinguaOptimaApiClient actClient = new LinguaOptimaApiClient(new OkHttpTransport(), actMem);
            assertEquals("ses-active", actClient.getActiveAdaptiveSession().id);
        }
    }
}
