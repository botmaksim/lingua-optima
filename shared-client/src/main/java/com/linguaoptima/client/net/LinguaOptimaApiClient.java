/**
 * @file LinguaOptimaApiClient.java
 * @brief Complete thread-safe REST API client shared by Java Swing Desktop and Android Kotlin apps.
 */
package com.linguaoptima.client.net;

import com.fasterxml.jackson.databind.JsonNode;
import com.linguaoptima.client.dto.AuthModels.*;
import com.linguaoptima.client.dto.EducatorModels.*;
import com.linguaoptima.client.dto.SubmissionModels.*;
import com.linguaoptima.client.dto.TaskModels.*;
import com.linguaoptima.client.net.HttpTransport.HttpResponseData;
import com.linguaoptima.client.net.HttpTransport.MultipartPart;
import com.linguaoptima.client.net.HttpTransport.StreamHandle;
import com.linguaoptima.client.net.TokenPersistence.SessionSnapshot;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * @brief Unified client facade wrapping authentication, silent JWT refresh, tasks, OCR, CAT sessions, cohorts, and analytics.
 */
public class LinguaOptimaApiClient {
    private final HttpTransport transport;
    private final TokenPersistence persistence;
    private final Object refreshLock = new Object();
    private SessionSnapshot session;

    /**
     * @brief Constructs an API client backed by default OkHttpTransport.
     * @param persistence Session storage backend.
     */
    public LinguaOptimaApiClient(TokenPersistence persistence) {
        this(new OkHttpTransport(), persistence);
    }

    /**
     * @brief Constructs an API client with explicit transport and persistence dependencies.
     * @param transport Concrete HTTP transport.
     * @param persistence Session storage backend.
     */
    public LinguaOptimaApiClient(HttpTransport transport, TokenPersistence persistence) {
        this.transport = transport;
        this.persistence = persistence;
        this.session = persistence.load();
    }

    /**
     * @brief Normalizes server root URL stripping trailing slashes and redundant /api suffix for clean display.
     * @param rawUrl User-supplied server URL.
     * @return Root server URL without trailing /api.
     */
    public static String normalizeRootUrl(String rawUrl) {
        String trimmed = rawUrl == null || rawUrl.isBlank()
            ? TokenPersistence.DEFAULT_BASE_URL
            : rawUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.endsWith("/api")) {
            trimmed = trimmed.substring(0, trimmed.length() - 4);
        }
        return trimmed.isEmpty() ? TokenPersistence.DEFAULT_BASE_URL : trimmed;
    }

    /**
     * @brief Normalizes server base URL to always terminate cleanly at /api without trailing slash.
     * @param rawBaseUrl User-supplied server URL (e.g. https://linguaoptima.mybsu.online).
     * @return Normalized URL ending with /api.
     */
    public static String normalizeApiBaseUrl(String rawBaseUrl) {
        return normalizeRootUrl(rawBaseUrl) + "/api";
    }

    /**
     * @brief Updates configured backend server root URL and persists it.
     * @param baseUrl Root server URL or API base URL.
     */
    public synchronized void setBaseUrl(String baseUrl) {
        session.baseUrl = normalizeRootUrl(baseUrl);
        persistence.save(session);
    }

    /**
     * @brief Returns normalized API base URL ending with /api.
     * @return Normalized API endpoint root.
     */
    public synchronized String getApiBaseUrl() {
        return normalizeApiBaseUrl(session.baseUrl);
    }

    /**
     * @brief Returns active session snapshot containing tokens and cached user JSON.
     * @return Copy of current session snapshot.
     */
    public synchronized SessionSnapshot getSessionSnapshot() {
        SessionSnapshot copy = new SessionSnapshot();
        copy.baseUrl = session.baseUrl;
        copy.deviceId = session.deviceId;
        copy.accessToken = session.accessToken;
        copy.refreshToken = session.refreshToken;
        copy.cachedUserJson = session.cachedUserJson;
        return copy;
    }

    /**
     * @brief Opens authenticated SSE stream on /api/notifications/stream.
     * @return Live StreamHandle ready for SseNotificationClient.
     * @throws IOException if stream connection fails.
     */
    public StreamHandle openNotificationStream() throws IOException {
        Map<String, String> headers = buildHeaders(true, false);
        return transport.openEventStream(getApiBaseUrl() + "/notifications/stream", headers);
    }

    // ---- Authentication & User Endpoints ----

    /**
     * @brief Authenticates credentials with POST /api/auth/login and persists session tokens.
     * @param email User email.
     * @param password Plaintext password.
     * @return Authenticated TokenBundle.
     */
    public TokenBundle login(String email, String password) {
        return authenticatePost("/auth/login", new LoginRequest(email, password));
    }

    /**
     * @brief Dispatches a 6-digit verification code for registration.
     * @param email Recipient email address.
     * @return Confirmation response.
     */
    public AuthMessageResponse sendVerificationCode(String email) {
        return requestJson("POST", "/auth/send-verification-code", new EmailRequest(email), AuthMessageResponse.class, false);
    }

    /**
     * @brief Registers a new user account and stores issued session tokens.
     * @param request Registration payload.
     * @return Authenticated TokenBundle.
     */
    public TokenBundle register(RegisterRequest request) {
        return authenticatePost("/auth/register", request);
    }

    /**
     * @brief Authenticates or registers using a Google ID token.
     * @param idToken Signed Google ID token.
     * @param role Optional role for new registrations.
     * @return Authenticated TokenBundle.
     */
    public TokenBundle googleLogin(String idToken, com.linguaoptima.client.model.enums.ClientEnums.Role role) {
        GoogleAuthRequest req = new GoogleAuthRequest();
        req.idToken = idToken;
        req.role = role;
        return authenticatePost("/auth/google", req);
    }

    /**
     * @brief Exchanges saved refresh token for a fresh short-lived JWT access token.
     * @return Refreshed TokenBundle.
     */
    public TokenBundle refreshSession() {
        synchronized (refreshLock) {
            String rt;
            synchronized (this) {
                rt = session.refreshToken;
            }
            if (rt == null || rt.isBlank()) {
                throw new ApiException(401, "NO_REFRESH_TOKEN", "No saved refresh token available");
            }
            Map<String, String> headers = buildHeaders(false, true);
            HttpResponseData res = executeRaw("POST", getApiBaseUrl() + "/auth/refresh", headers, "{}".getBytes(StandardCharsets.UTF_8), "application/json");
            if (res.statusCode < 200 || res.statusCode >= 300) {
                clearSession();
                throw toApiException(res);
            }
            TokenBundle bundle = JsonCodec.fromJson(res.bodyText(), TokenBundle.class);
            persistAuthBundle(bundle, res);
            return bundle;
        }
    }

    /**
     * @brief Revokes current refresh token server-side and clears local session state.
     */
    public void logout() {
        try {
            Map<String, String> headers = buildHeaders(true, true);
            executeRaw("POST", getApiBaseUrl() + "/auth/logout", headers, new byte[0], "application/json");
        } catch (ApiException ignored) {
            // Best-effort remote revoke; local clear still proceeds
        } finally {
            clearSession();
        }
    }

    /**
     * @brief Revokes all refresh tokens across every device for the authenticated user.
     */
    public void logoutAllDevices() {
        try {
            requestVoid("DELETE", "/auth/logout-all", null);
        } finally {
            clearSession();
        }
    }

    /**
     * @brief Requests password reset verification email.
     * @param email Account email.
     */
    public void forgotPassword(String email) {
        requestVoid("POST", "/auth/forgot-password", new EmailRequest(email));
    }

    /**
     * @brief Resets password using 6-digit confirmation code.
     * @param request Reset payload.
     * @return Status confirmation message.
     */
    public AuthMessageResponse resetPassword(ResetPasswordRequest request) {
        return requestJson("POST", "/auth/reset-password", request, AuthMessageResponse.class, false);
    }

    /**
     * @brief Clears cached access and refresh tokens locally.
     */
    public synchronized void clearSession() {
        persistence.clearAuth();
        session = persistence.load();
    }

    /**
     * @brief Fetches the authenticated user's profile and updates cached profile JSON.
     * @return Current UserProfile.
     */
    public UserProfile getMe() {
        UserProfile profile = requestJson("GET", "/users/me", null, UserProfile.class, true);
        synchronized (this) {
            session.cachedUserJson = JsonCodec.toJson(profile);
            persistence.save(session);
        }
        return profile;
    }

    /**
     * @brief Updates user profile metadata, CEFR tier, or active role.
     * @param request Partial update payload.
     * @return Updated UserProfile.
     */
    public UserProfile updateProfile(UpdateUserRequest request) {
        UserProfile updated = requestJson("PUT", "/users/me", request, UserProfile.class, true);
        synchronized (this) {
            session.cachedUserJson = JsonCodec.toJson(updated);
            persistence.save(session);
        }
        return updated;
    }

    /**
     * @brief Changes account password verifying old password.
     * @param request Old and new passwords.
     */
    public void changePassword(ChangePasswordRequest request) {
        requestVoid("PUT", "/users/me/password", request);
    }

    /**
     * @brief Permanently deletes the authenticated user account and clears local credentials.
     */
    public void deleteAccount() {
        requestVoid("DELETE", "/users/me", null);
        clearSession();
    }

    /**
     * @brief Updates a student's educator-visible display name.
     * @param studentId Target student UUID.
     * @param fullName New name.
     * @return Updated UserProfile.
     */
    public UserProfile updateStudentName(String studentId, String fullName) {
        return requestJson("PUT", "/users/" + studentId + "/name", new UpdateStudentNameRequest(fullName), UserProfile.class, true);
    }

    // ---- Tasks & Curriculum Endpoints ----

    /**
     * @brief Retrieves CEFR syllabus grammar topics and domains catalog.
     * @return TopicsCatalog payload.
     */
    public TopicsCatalog getTopicsCatalog() {
        return requestJson("GET", "/tasks/topics", null, TopicsCatalog.class, true);
    }

    /**
     * @brief Lists tasks assigned to or created by the authenticated user.
     * @return List of TaskItem objects.
     */
    public List<TaskItem> getTasks() {
        return requestList("GET", "/tasks", TaskItem.class);
    }

    /**
     * @brief Fetches full task details by UUID.
     * @param taskId Task UUID.
     * @return TaskItem payload.
     */
    public TaskItem getTaskById(String taskId) {
        return requestJson("GET", "/tasks/" + taskId, null, TaskItem.class, true);
    }

    /**
     * @brief Generates and persists a new AI exercise.
     * @param params Generation configuration payload.
     * @return Newly created TaskItem.
     */
    public TaskItem generateTask(TaskGenerateParams params) {
        return requestJson("POST", "/tasks/generate", params, TaskItem.class, true);
    }

    /**
     * @brief Generates a transient educator preview without persisting or assigning.
     * @param params Generation configuration payload.
     * @return Preview TaskItem.
     */
    public TaskItem previewTask(TaskGenerateParams params) {
        return requestJson("POST", "/tasks/preview", params, TaskItem.class, true);
    }

    /**
     * @brief Generates and saves an educator reusable template task.
     * @param params Generation configuration payload.
     * @return Template TaskItem.
     */
    public TaskItem saveTemplate(TaskGenerateParams params) {
        return requestJson("POST", "/tasks/template", params, TaskItem.class, true);
    }

    /**
     * @brief Clones an existing task into educator personal templates.
     * @param taskId Source task UUID.
     * @return Cloned template TaskItem.
     */
    public TaskItem cloneTemplate(String taskId) {
        return requestJson("POST", "/tasks/" + taskId + "/save-template", new HashMap<>(), TaskItem.class, true);
    }

    /**
     * @brief Creates a manually authored custom task.
     * @param payload Custom task definition.
     * @return Saved TaskItem.
     */
    public TaskItem createCustomTask(CreateCustomTaskPayload payload) {
        return requestJson("POST", "/tasks/custom", payload, TaskItem.class, true);
    }

    /**
     * @brief Updates an existing task in-place.
     * @param taskId Task UUID.
     * @param payload Updated task definition.
     * @return Updated TaskItem.
     */
    public TaskItem updateTask(String taskId, CreateCustomTaskPayload payload) {
        return requestJson("PUT", "/tasks/" + taskId, payload, TaskItem.class, true);
    }

    /**
     * @brief Deploys an existing task to cohort groups.
     * @param taskId Task UUID.
     * @param payload Target groups, optional due date, and attempt cap.
     */
    public void assignTask(String taskId, AssignTaskPayload payload) {
        requestVoid("POST", "/tasks/" + taskId + "/assign", payload);
    }

    /**
     * @brief Checks multi-device AI generation lease lock status.
     * @return GenerationStatus DTO.
     */
    public GenerationStatus getGenerationStatus() {
        return requestJson("GET", "/tasks/generation-status", null, GenerationStatus.class, true);
    }

    /**
     * @brief Forces takeover of active AI generation lock to the current device.
     */
    public void takeoverGeneration() {
        requestVoid("POST", "/tasks/takeover", new HashMap<>());
    }

    /**
     * @brief Explains grammatical structures and vocabulary for a selected English sentence.
     * @param req Sentence explanation payload.
     * @return ExplainSentenceResult diagnostic.
     */
    public ExplainSentenceResult explainSentence(ExplainSentenceRequest req) {
        return requestJson("POST", "/tasks/explain-sentence", req, ExplainSentenceResult.class, true);
    }

    /**
     * @brief Fetches calibrated CEFR pronunciation packs (all or filtered by level).
     * @param level Optional CEFR level filter (nullable).
     * @return List of PronunciationPack items.
     */
    public List<PronunciationPack> getPronunciationPacks(String level) {
        String path = level != null && !level.isBlank()
            ? "/tasks/curriculum/pronunciation-packs?level=" + encode(level)
            : "/tasks/curriculum/pronunciation-packs";
        return requestList("GET", path, PronunciationPack.class);
    }

    /**
     * @brief Retrieves built-in reference curriculum notes for a level and grammar topic.
     * @param level CEFR level string.
     * @param topic Grammar topic.
     * @return CurriculumReference response.
     */
    public CurriculumReference getCurriculumReference(String level, String topic) {
        return requestJson(
            "GET",
            "/tasks/curriculum/reference?level=" + encode(level) + "&topic=" + encode(topic),
            null,
            CurriculumReference.class,
            true
        );
    }

    /**
     * @brief Uploads a custom curriculum file (.txt, .md, .json, .csv).
     * @param filename Filename.
     * @param mimeType MIME content type.
     * @param fileBytes File bytes.
     * @param type RULE or VOCABULARY.
     * @param topic Optional grammar topic tag.
     * @return CurriculumUploadResult summary.
     */
    public CurriculumUploadResult uploadCurriculumFile(
        String filename,
        String mimeType,
        byte[] fileBytes,
        String type,
        String topic
    ) {
        List<MultipartPart> parts = new ArrayList<>();
        parts.add(MultipartPart.file("file", filename, mimeType, fileBytes));
        parts.add(MultipartPart.field("type", type));
        if (topic != null && !topic.isBlank()) {
            parts.add(MultipartPart.field("topic", topic));
        }
        return uploadMultipartJson("/tasks/curriculum/upload", parts, CurriculumUploadResult.class);
    }

    /**
     * @brief Retrieves saved custom curriculum rules/vocabulary (optionally filtered by type).
     * @param type Optional RULE or VOCABULARY filter.
     * @return List of CustomCurriculumItem records.
     */
    public List<CustomCurriculumItem> getCustomCurriculum(String type) {
        String path = type != null && !type.isBlank()
            ? "/curriculum/custom?type=" + encode(type)
            : "/curriculum/custom";
        return requestList("GET", path, CustomCurriculumItem.class);
    }

    /**
     * @brief Saves a new custom curriculum rule or vocabulary entry.
     * @param payload Rule/vocabulary content payload.
     * @return Saved CustomCurriculumItem.
     */
    public CustomCurriculumItem createCustomCurriculum(CreateCustomCurriculumPayload payload) {
        return requestJson("POST", "/curriculum/custom", payload, CustomCurriculumItem.class, true);
    }

    /**
     * @brief Deletes a saved custom curriculum entry owned by the caller.
     * @param id Entry UUID.
     */
    public void deleteCustomCurriculum(String id) {
        requestVoid("DELETE", "/curriculum/custom/" + id, null);
    }

    // ---- Adaptive CAT Session Endpoints ----

    /**
     * @brief Starts a new Computerized Adaptive Testing (CAT) session for an assignment.
     * @param assignmentId Assignment UUID.
     * @return Started AdaptiveSession state.
     */
    public AdaptiveSession startAdaptiveSession(String assignmentId) {
        return requestJson("POST", "/sessions/start", Map.of("assignmentId", assignmentId), AdaptiveSession.class, true);
    }

    /**
     * @brief Fetches any active in-progress CAT session, returning null on HTTP 204/404.
     * @return Active AdaptiveSession or null if none active.
     */
    public AdaptiveSession getActiveAdaptiveSession() {
        HttpResponseData res = executeAuthorized("GET", "/sessions/active", null, "application/json");
        if (res.statusCode == 204 || res.statusCode == 404 || res.bodyBytes.length == 0) {
            return null;
        }
        return JsonCodec.fromJson(res.bodyText(), AdaptiveSession.class);
    }

    /**
     * @brief Requests the next difficulty-calibrated question in a CAT session.
     * @param sessionId Session UUID.
     * @return Next QuestionItem.
     */
    public QuestionItem getNextQuestion(String sessionId) {
        return requestJson("GET", "/sessions/" + sessionId + "/next-question", null, QuestionItem.class, true);
    }

    /**
     * @brief Submits an answer for the active question inside a CAT session.
     * @param sessionId Session UUID.
     * @param payload Question ID and student answer.
     * @return Immediate AnswerFeedback diagnostic.
     */
    public AnswerFeedback submitAdaptiveAnswer(String sessionId, AnswerRequestPayload payload) {
        return requestJson("POST", "/sessions/" + sessionId + "/answer", payload, AnswerFeedback.class, true);
    }

    /**
     * @brief Completes an active CAT session and records cumulative submission score.
     * @param sessionId Session UUID.
     * @return Completed SubmissionResult.
     */
    public SubmissionResult completeAdaptiveSession(String sessionId) {
        return requestJson("POST", "/sessions/" + sessionId + "/complete", new HashMap<>(), SubmissionResult.class, true);
    }

    /**
     * @brief Abandons an active CAT session cleanly without forcing completion.
     * @param sessionId Session UUID.
     * @return Updated AdaptiveSession marked ABANDONED.
     */
    public AdaptiveSession abandonAdaptiveSession(String sessionId) {
        return requestJson("POST", "/sessions/" + sessionId + "/abandon", new HashMap<>(), AdaptiveSession.class, true);
    }

    // ---- Submissions & Zero-Retention OCR Endpoints ----

    /**
     * @brief Submits text, formatted grammar answers, essay, or speaking transcript for evaluation.
     * @param payload Text submission DTO.
     * @return Evaluated SubmissionResult.
     */
    public SubmissionResult submitText(TextSubmissionPayload payload) {
        return requestJson("POST", "/submissions/text", payload, SubmissionResult.class, true);
    }

    /**
     * @brief Uploads handwritten homework images for Zero-Retention in-RAM OCR & grading.
     * @param imageParts Binary image MultipartPart entries.
     * @param assignmentId Optional assignment UUID.
     * @return Evaluated SubmissionResult.
     */
    public SubmissionResult submitImages(List<MultipartPart> imageParts, String assignmentId) {
        List<MultipartPart> allParts = new ArrayList<>();
        for (MultipartPart part : imageParts) {
            allParts.add(MultipartPart.file("files", part.filename, part.contentType, part.bytes));
        }
        if (!imageParts.isEmpty()) {
            MultipartPart first = imageParts.get(0);
            allParts.add(MultipartPart.file("file", first.filename, first.contentType, first.bytes));
        }
        if (assignmentId != null && !assignmentId.isBlank()) {
            allParts.add(MultipartPart.field("assignmentId", assignmentId));
        }
        return uploadMultipartJson("/submissions/image", allParts, SubmissionResult.class);
    }

    /**
     * @brief Lists authenticated user's personal submissions.
     * @return List of SubmissionResult items.
     */
    public List<SubmissionResult> getMySubmissions() {
        return requestList("GET", "/submissions/me", SubmissionResult.class);
    }

    /**
     * @brief Lists student submissions across cohorts owned by the authenticated teacher.
     * @return List of SubmissionResult items.
     */
    public List<SubmissionResult> getTeacherSubmissions() {
        return requestList("GET", "/submissions/teacher", SubmissionResult.class);
    }

    /**
     * @brief Retrieves submissions for a specific educator cohort.
     * @param groupId Group UUID.
     * @return List of SubmissionResult items.
     */
    public List<SubmissionResult> getGroupSubmissions(String groupId) {
        return requestList("GET", "/submissions/group/" + groupId, SubmissionResult.class);
    }

    /**
     * @brief Retrieves full submission report details by ID.
     * @param id Submission UUID.
     * @return SubmissionResult details.
     */
    public SubmissionResult getSubmissionById(String id) {
        return requestJson("GET", "/submissions/" + id, null, SubmissionResult.class, true);
    }

    /**
     * @brief Applies an educator manual grade override and qualitative comments.
     * @param id Submission UUID.
     * @param payload Override fields.
     * @return Updated SubmissionResult.
     */
    public SubmissionResult overrideScore(String id, OverridePayload payload) {
        return requestJson("POST", "/submissions/" + id + "/override", payload, SubmissionResult.class, true);
    }

    // ---- Groups, Invitations, Leaderboard & Reports ----

    /**
     * @brief Lists student or educator groups.
     * @return List of GroupSummary items.
     */
    public List<GroupSummary> getGroups() {
        return requestList("GET", "/groups", GroupSummary.class);
    }

    /**
     * @brief Creates a new educator cohort group.
     * @param name Cohort title.
     * @return Created GroupSummary.
     */
    public GroupSummary createGroup(String name) {
        return requestJson("POST", "/groups", new CreateGroupPayload(name), GroupSummary.class, true);
    }

    /**
     * @brief Retrieves detailed cohort roster and statistics.
     * @param groupId Group UUID.
     * @return GroupSummary details.
     */
    public GroupSummary getGroup(String groupId) {
        return requestJson("GET", "/groups/" + groupId, null, GroupSummary.class, true);
    }

    /**
     * @brief Sends an enrollment invitation to a student by email.
     * @param groupId Cohort UUID.
     * @param email Student account email.
     */
    public void addStudentToGroup(String groupId, String email) {
        requestVoid("POST", "/groups/" + groupId + "/students", new AddStudentPayload(email));
    }

    /**
     * @brief Soft-removes a student from an educator cohort.
     * @param groupId Cohort UUID.
     * @param studentId Student UUID.
     */
    public void removeStudentFromGroup(String groupId, String studentId) {
        requestVoid("DELETE", "/groups/" + groupId + "/students/" + studentId, null);
    }

    /**
     * @brief Deletes an educator cohort.
     * @param groupId Cohort UUID.
     */
    public void deleteGroup(String groupId) {
        requestVoid("DELETE", "/groups/" + groupId, null);
    }

    /**
     * @brief Retrieves pending group invitations for the authenticated student.
     * @return List of GroupInvitation objects.
     */
    public List<GroupInvitation> getPendingInvitations() {
        return requestList("GET", "/groups/invitations/pending", GroupInvitation.class);
    }

    /**
     * @brief Accepts a pending cohort invitation.
     * @param groupId Group UUID.
     * @return Joined GroupSummary.
     */
    public GroupSummary acceptInvitation(String groupId) {
        return requestJson("POST", "/groups/" + groupId + "/invitation/accept", new HashMap<>(), GroupSummary.class, true);
    }

    /**
     * @brief Declines a pending cohort invitation.
     * @param groupId Group UUID.
     */
    public void declineInvitation(String groupId) {
        requestVoid("POST", "/groups/" + groupId + "/invitation/decline", new HashMap<>());
    }

    /**
     * @brief Lists tasks assigned to a specific cohort.
     * @param groupId Group UUID.
     * @return List of GroupTaskSummary entries.
     */
    public List<GroupTaskSummary> getGroupTasks(String groupId) {
        return requestList("GET", "/groups/" + groupId + "/tasks", GroupTaskSummary.class);
    }

    /**
     * @brief Transfers or copies an assigned task to another cohort owned by the educator.
     * @param sourceGroupId Source group UUID.
     * @param taskId Task UUID.
     * @param payload Transfer configuration.
     */
    public void transferTask(String sourceGroupId, String taskId, TransferTaskPayload payload) {
        requestVoid("POST", "/groups/" + sourceGroupId + "/tasks/" + taskId + "/transfer", payload);
    }

    /**
     * @brief Retrieves cohort-scoped weekly anonymized leaderboard rankings.
     * @param groupId Cohort UUID.
     * @return Ranked list of LeaderboardEntry items.
     */
    public List<LeaderboardEntry> getGroupLeaderboard(String groupId) {
        return requestList("GET", "/leaderboard/group/" + groupId, LeaderboardEntry.class);
    }

    /**
     * @brief Fetches JSON preview of cohort academic progress report.
     * @param groupId Cohort UUID.
     * @param fromDate Optional ISO date range start.
     * @param toDate Optional ISO date range end.
     * @return GroupReport analytics preview.
     */
    public GroupReport getGroupReportPreview(String groupId, String fromDate, String toDate) {
        StringBuilder path = new StringBuilder("/export/group/").append(groupId).append("/preview");
        appendDateRange(path, null, fromDate, toDate);
        return requestJson("GET", path.toString(), null, GroupReport.class, true);
    }

    /**
     * @brief Downloads raw binary PDF or CSV cohort report bytes.
     * @param groupId Cohort UUID.
     * @param format Format string (PDF or CSV).
     * @param fromDate Optional ISO date range start.
     * @param toDate Optional ISO date range end.
     * @return Raw PDF/CSV file bytes.
     */
    public byte[] downloadGroupReport(String groupId, String format, String fromDate, String toDate) {
        StringBuilder path = new StringBuilder("/export/group/").append(groupId)
            .append("?format=").append(encode(format != null ? format : "CSV"));
        appendDateRange(path, "&", fromDate, toDate);
        return executeAuthorized("GET", path.toString(), null, null).bodyBytes;
    }

    // ---- Progress, Notifications, Subscriptions & BYOK Keys ----

    /**
     * @brief Retrieves personal grammar topic mastery records.
     * @return List of ProgressEntry items.
     */
    public List<ProgressEntry> getMyProgress() {
        return requestList("GET", "/progress/me", ProgressEntry.class);
    }

    /**
     * @brief Retrieves weakest CEFR grammar gap recommendations.
     * @return List of ProgressEntry items sorted by weakest mastery.
     */
    public List<ProgressEntry> getMyGaps() {
        return requestList("GET", "/progress/gaps", ProgressEntry.class);
    }

    /**
     * @brief Retrieves aggregated topic mastery analytics for a cohort.
     * @param groupId Group UUID.
     * @return List of ProgressEntry items.
     */
    public List<ProgressEntry> getGroupProgress(String groupId) {
        return requestList("GET", "/progress/group/" + groupId, ProgressEntry.class);
    }

    /**
     * @brief Confirms CEFR level promotion and returns updated UserProfile.
     * @return Updated UserProfile at the promoted CEFR tier.
     */
    public UserProfile confirmLevelUp() {
        UserProfile updated = requestJson("POST", "/progress/level-up/confirm", new HashMap<>(), UserProfile.class, true);
        synchronized (this) {
            session.cachedUserJson = JsonCodec.toJson(updated);
            persistence.save(session);
        }
        return updated;
    }

    /**
     * @brief Fetches persisted notification items.
     * @return List of NotificationItem records.
     */
    public List<NotificationItem> getNotifications() {
        return requestList("GET", "/notifications", NotificationItem.class);
    }

    /**
     * @brief Fetches unread notification badge counter.
     * @return Integer count (>= 0).
     */
    public int getUnreadCount() {
        HttpResponseData res = executeAuthorized("GET", "/notifications/unread-count", null, null);
        String body = res.bodyText().trim();
        if (body.isEmpty()) {
            return 0;
        }
        JsonNode node = JsonCodec.fromJson(body, JsonNode.class);
        if (node.isNumber()) {
            return Math.max(0, node.asInt());
        }
        if (node.has("unreadCount")) {
            return Math.max(0, node.get("unreadCount").asInt(0));
        }
        return 0;
    }

    /**
     * @brief Marks a specific notification as read via PATCH.
     * @param id Notification UUID.
     */
    public void markNotificationRead(String id) {
        requestVoid("PATCH", "/notifications/" + id + "/read", null);
    }

    /**
     * @brief Marks all notifications as read via PATCH.
     */
    public void markAllNotificationsRead() {
        requestVoid("PATCH", "/notifications/read-all", null);
    }

    /**
     * @brief Retrieves user subscription tier and remaining daily/weekly quotas.
     * @return SubscriptionInfo DTO.
     */
    public SubscriptionInfo getSubscription() {
        return requestJson("GET", "/subscriptions/me", null, SubscriptionInfo.class, true);
    }

    /**
     * @brief Retrieves weekly token and OCR usage counter details.
     * @return UsageInfo DTO.
     */
    public UsageInfo getUsage() {
        return requestJson("GET", "/subscriptions/usage", null, UsageInfo.class, true);
    }

    /**
     * @brief Upgrades subscription tier via billing stub endpoint.
     * @param payload Target tier and payment token.
     * @return PaymentResult outcome.
     */
    public PaymentResult upgradeSubscription(UpgradePayload payload) {
        return requestJson("POST", "/subscriptions/upgrade", payload, PaymentResult.class, true);
    }

    /**
     * @brief Downgrades user subscription back to FREE tier.
     */
    public void downgradeSubscription() {
        requestVoid("POST", "/subscriptions/downgrade", new HashMap<>());
    }

    /**
     * @brief Lists configured BYOK API keys for the authenticated user.
     * @return List of ApiKeyEntry records.
     */
    public List<ApiKeyEntry> getApiKeys() {
        return requestList("GET", "/api-keys", ApiKeyEntry.class);
    }

    /**
     * @brief Saves and encrypts a BYOK provider API key on the backend.
     * @param payload Provider, plaintext key, and optional default model.
     * @return Persisted ApiKeyEntry metadata.
     */
    public ApiKeyEntry addApiKey(CreateApiKeyPayload payload) {
        return requestJson("POST", "/api-keys", payload, ApiKeyEntry.class, true);
    }

    /**
     * @brief Deletes a saved BYOK API key.
     * @param id Key UUID.
     */
    public void deleteApiKey(String id) {
        requestVoid("DELETE", "/api-keys/" + id, null);
    }

    // ---- Internal HTTP, Cookie Extraction & Single-Flight Refresh Engine ----

    private TokenBundle authenticatePost(String path, Object payload) {
        byte[] jsonBytes = JsonCodec.toJson(payload).getBytes(StandardCharsets.UTF_8);
        Map<String, String> headers = buildHeaders(false, false);
        HttpResponseData res = executeRaw("POST", getApiBaseUrl() + path, headers, jsonBytes, "application/json");
        if (res.statusCode < 200 || res.statusCode >= 300) {
            throw toApiException(res);
        }
        TokenBundle bundle = JsonCodec.fromJson(res.bodyText(), TokenBundle.class);
        persistAuthBundle(bundle, res);
        return bundle;
    }

    private <T> T requestJson(String method, String path, Object payload, Class<T> responseClass, boolean authorized) {
        byte[] bodyBytes = payload != null ? JsonCodec.toJson(payload).getBytes(StandardCharsets.UTF_8) : null;
        HttpResponseData res = authorized
            ? executeAuthorized(method, path, bodyBytes, "application/json")
            : executePublic(method, path, bodyBytes, "application/json");
        return JsonCodec.fromJson(res.bodyText(), responseClass);
    }

    private <T> List<T> requestList(String method, String path, Class<T> elementClass) {
        HttpResponseData res = executeAuthorized(method, path, null, "application/json");
        return JsonCodec.fromJsonList(res.bodyText(), elementClass);
    }

    private void requestVoid(String method, String path, Object payload) {
        byte[] bodyBytes = payload != null ? JsonCodec.toJson(payload).getBytes(StandardCharsets.UTF_8) : null;
        executeAuthorized(method, path, bodyBytes, payload != null ? "application/json" : null);
    }

    private <T> T uploadMultipartJson(String path, List<MultipartPart> parts, Class<T> responseClass) {
        String url = getApiBaseUrl() + path;
        HttpResponseData res = doUpload(url, parts);
        if (res.statusCode == 401 && hasRefreshToken()) {
            refreshSession();
            res = doUpload(url, parts);
        }
        if (res.statusCode < 200 || res.statusCode >= 300) {
            throw toApiException(res);
        }
        return JsonCodec.fromJson(res.bodyText(), responseClass);
    }

    private HttpResponseData doUpload(String url, List<MultipartPart> parts) {
        try {
            return transport.uploadMultipart(url, buildHeaders(true, false), parts);
        } catch (IOException e) {
            throw new ApiException(0, "NETWORK_ERROR", "Upload connection failed: " + e.getMessage(), e);
        }
    }

    private HttpResponseData executePublic(String method, String path, byte[] bodyBytes, String contentType) {
        HttpResponseData res = executeRaw(method, getApiBaseUrl() + path, buildHeaders(false, false), bodyBytes, contentType);
        if (res.statusCode < 200 || res.statusCode >= 300) {
            throw toApiException(res);
        }
        return res;
    }

    private HttpResponseData executeAuthorized(String method, String path, byte[] bodyBytes, String contentType) {
        String url = getApiBaseUrl() + path;
        String tokenBeforeAttempt;
        synchronized (this) {
            tokenBeforeAttempt = session.accessToken;
        }
        HttpResponseData res = executeRaw(method, url, buildHeaders(true, false), bodyBytes, contentType);
        if (res.statusCode == 401 && hasRefreshToken()) {
            synchronized (refreshLock) {
                String currentToken;
                synchronized (this) {
                    currentToken = session.accessToken;
                }
                if (tokenBeforeAttempt != null && !tokenBeforeAttempt.equals(currentToken)) {
                    // Another concurrent caller already rotated the token
                } else {
                    refreshSession();
                }
            }
            res = executeRaw(method, url, buildHeaders(true, false), bodyBytes, contentType);
        }
        if (res.statusCode < 200 || res.statusCode >= 300) {
            throw toApiException(res);
        }
        return res;
    }

    private HttpResponseData executeRaw(
        String method,
        String url,
        Map<String, String> headers,
        byte[] bodyBytes,
        String contentType
    ) {
        try {
            return transport.execute(method, url, headers, bodyBytes, contentType);
        } catch (IOException e) {
            throw new ApiException(0, "NETWORK_ERROR", "Network connection failed: " + e.getMessage(), e);
        }
    }

    private synchronized boolean hasRefreshToken() {
        return session.refreshToken != null && !session.refreshToken.isBlank();
    }

    private synchronized void persistAuthBundle(TokenBundle bundle, HttpResponseData res) {
        if (bundle != null && bundle.accessToken != null) {
            session.accessToken = bundle.accessToken;
        }
        if (bundle != null && bundle.user != null) {
            session.cachedUserJson = JsonCodec.toJson(bundle.user);
        }
        String extractedRefresh = extractRefreshTokenCookie(res.headersIgnoreCase("Set-Cookie"));
        if (extractedRefresh != null) {
            session.refreshToken = extractedRefresh;
        }
        persistence.save(session);
    }

    /**
     * @brief Extracts refreshToken cookie value from Set-Cookie response headers.
     * @param setCookies Multi-value Set-Cookie header list.
     * @return Extracted cookie token value or null.
     */
    public static String extractRefreshTokenCookie(List<String> setCookies) {
        if (setCookies == null) {
            return null;
        }
        for (String header : setCookies) {
            if (header == null) {
                continue;
            }
            for (String segment : header.split(";")) {
                String trimmed = segment.trim();
                if (trimmed.startsWith("refreshToken=")) {
                    String val = trimmed.substring("refreshToken=".length()).trim();
                    if (!val.isEmpty()) {
                        return val;
                    }
                }
            }
        }
        return null;
    }

    private synchronized Map<String, String> buildHeaders(boolean includeAuth, boolean includeRefreshCookie) {
        Map<String, String> map = new HashMap<>();
        map.put("X-Device-Id", session.deviceId);
        map.put("X-Request-Id", UUID.randomUUID().toString());
        if (includeAuth && session.accessToken != null && !session.accessToken.isBlank()) {
            map.put("Authorization", "Bearer " + session.accessToken);
        }
        if (includeRefreshCookie && session.refreshToken != null && !session.refreshToken.isBlank()) {
            map.put("Cookie", "refreshToken=" + session.refreshToken);
            map.put("X-Refresh-Token", session.refreshToken);
        }
        return map;
    }

    private static ApiException toApiException(HttpResponseData res) {
        String body = res.bodyText();
        ApiError parsed = null;
        if (body.startsWith("{")) {
            try {
                parsed = JsonCodec.fromJson(body, ApiError.class);
            } catch (RuntimeException ignored) {
            }
        }
        if (parsed != null && parsed.message != null && !parsed.message.isBlank()) {
            String detail = parsed.message;
            if (parsed.errors != null && !parsed.errors.isEmpty()) {
                detail = detail + ": " + String.join("; ", parsed.errors);
            }
            return new ApiException(res.statusCode, parsed.errorCode, detail);
        }
        if (res.statusCode == 504 || res.statusCode == 524) {
            return new ApiException(res.statusCode, "GATEWAY_TIMEOUT", "AI evaluation timed out (HTTP " + res.statusCode + ")");
        }
        String fallback = body.isBlank() ? "HTTP " + res.statusCode : body.substring(0, Math.min(200, body.length()));
        return new ApiException(res.statusCode, "HTTP_" + res.statusCode, fallback);
    }

    private static void appendDateRange(StringBuilder sb, String firstPrefix, String fromDate, String toDate) {
        boolean hasQuery = firstPrefix != null;
        if (fromDate != null && !fromDate.isBlank()) {
            sb.append(hasQuery ? "&" : "?").append("fromDate=").append(encode(fromDate));
            hasQuery = true;
        }
        if (toDate != null && !toDate.isBlank()) {
            sb.append(hasQuery ? "&" : "?").append("toDate=").append(encode(toDate));
        }
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /**
     * @brief Utility exposing direct empty-list fallback for defensive callers.
     * @param list Input nullable list.
     * @return Original list or empty unmodifiable list of the same element type.
     */
    public static <T> List<T> orEmpty(List<T> list) {
        return list != null ? list : Collections.emptyList();
    }
}
