/**
 * @file DesktopPanelsTest.java
 * @brief Headless JUnit 5 suite verifying ThemePalette, LoginPanel, SubmissionReviewPanel, TaskSolverPanel, and SwingWorker runners.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.AuthModels.*;
import com.linguaoptima.client.dto.SubmissionModels.*;
import com.linguaoptima.client.dto.TaskModels.*;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.OfflineDraftStore;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.SubmissionType;
import com.linguaoptima.client.model.enums.ClientEnums.TaskType;
import com.linguaoptima.client.net.LinguaOptimaApiClient;
import com.linguaoptima.client.net.OkHttpTransport;
import com.linguaoptima.client.net.TokenPersistence;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class DesktopPanelsTest {
    private HttpServer server;
    private String baseUrl;
    private final AtomicBoolean failNextSubmission = new AtomicBoolean(false);
    private final AtomicBoolean failNextExplain = new AtomicBoolean(false);
    private final AtomicBoolean failAuth = new AtomicBoolean(false);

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
        if (failAuth.get() && path.startsWith("/api/auth/")) {
            send(ex, 400, "{\"status\":400,\"message\":\"Auth rejected\"}");
            return;
        }
        if ("/api/auth/login".equals(path) || "/api/auth/register".equals(path)) {
            send(ex, 200, "{\"accessToken\":\"jwt-1\",\"user\":{\"id\":\"u1\",\"email\":\"a@b.com\",\"fullName\":\"Alex\",\"role\":\"STUDENT\",\"cefrLevel\":\"B2\"}}");
            return;
        }
        if ("/api/auth/send-verification-code".equals(path) || "/api/auth/reset-password".equals(path)) {
            send(ex, 200, "{\"message\":\"ok\",\"email\":\"a@b.com\"}");
            return;
        }
        if ("/api/auth/forgot-password".equals(path)) {
            send(ex, 200, "{}");
            return;
        }
        if ("/api/notifications".equals(path)) {
            send(ex, 200, "[]");
            return;
        }
        if ("/api/subscriptions/me".equals(path)) {
            send(ex, 200, "{\"tier\":\"FREE\",\"unlimited\":false}");
            return;
        }
        if ("/api/subscriptions/usage".equals(path)) {
            send(ex, 200, "{\"weekEvaluations\":1,\"evaluationLimit\":3}");
            return;
        }
        if ("/api/tasks/explain-sentence".equals(path)) {
            if (failNextExplain.getAndSet(false)) {
                send(ex, 500, "{\"status\":500,\"message\":\"Explain down\"}");
                return;
            }
            send(ex, 200, "{\"originalSentence\":\"If I knew\",\"translation\":\"Hint\",\"grammarBreakdown\":\"2nd conditional\",\"explanation\":\"Past simple + would\"}");
            return;
        }
        if ("/api/submissions/text".equals(path)) {
            if (failNextSubmission.getAndSet(false)) {
                send(ex, 503, "{\"status\":503,\"message\":\"Offline\"}");
                return;
            }
            send(ex, 200, "{\"id\":\"sub-1\",\"grammarTopic\":\"Conditionals\",\"score\":90,\"effectiveScore\":90,\"feedback\":\"Strong control\",\"submissionType\":\"TEXT\",\"items\":[{\"questionNumber\":1,\"sentence\":\"Q1\",\"studentAnswer\":\"knew\",\"correctAnswer\":\"knew\",\"correct\":true,\"explanation\":\"Valid\"}]}");
            return;
        }
        send(ex, 200, "{}");
    }

    private static void send(HttpExchange ex, int code, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json");
        ex.sendResponseHeaders(code, bytes.length == 0 ? -1 : bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    @Test
    void themePaletteAndSwingWorkerAndReviewPanelRenderProperly() throws Exception {
        ThemePalette.installDefaults();
        assertNotNull(ThemePalette.createCard(new BorderLayout()));
        assertEquals("Go", ThemePalette.createPrimaryButton("Go").getText());
        assertEquals("Back", ThemePalette.createSecondaryButton("Back").getText());
        assertTrue(ThemePalette.createCefrBadge(null).getText().contains("B1"));
        assertTrue(ThemePalette.createCefrBadge(CefrLevel.C1).getText().contains("C1"));

        // Verify BackgroundTaskRunner.SWING_WORKER marshals success and exception cleanly
        CountDownLatch okLatch = new CountDownLatch(1);
        AtomicReference<String> okVal = new AtomicReference<>();
        BackgroundTaskRunner.SWING_WORKER.runAsync(() -> "done", val -> {
            okVal.set(val);
            okLatch.countDown();
        }, null);
        assertTrue(okLatch.await(3, TimeUnit.SECONDS));
        assertEquals("done", okVal.get());

        CountDownLatch errLatch = new CountDownLatch(1);
        AtomicReference<Throwable> errVal = new AtomicReference<>();
        BackgroundTaskRunner.SWING_WORKER.runAsync(() -> {
            throw new IllegalStateException("worker-fail");
        }, null, err -> {
            errVal.set(err);
            errLatch.countDown();
        });
        assertTrue(errLatch.await(3, TimeUnit.SECONDS));
        assertEquals("worker-fail", errVal.get().getMessage());

        SubmissionReviewPanel review = new SubmissionReviewPanel();
        review.displaySubmission(null);
        assertEquals("—", review.getScoreBadge().getText());

        SubmissionResult full = new SubmissionResult();
        full.grammarTopic = "Mixed Conditionals";
        full.taskType = "ESSAY";
        full.cefrLevel = "B2";
        full.providerUsed = "OPENROUTER";
        full.submittedAt = "2026-12-18T10:00:00Z";
        full.score = 68.0;
        full.effectiveScore = 72.0;
        full.feedback = "Needs clearer thesis.";
        full.teacherComment = "Good effort.";
        full.rubric = Map.of("Grammar", 18, "Cohesion", 17);
        full.aiAnalysis = new AiAnalysis();
        full.aiAnalysis.summary = "Consistent structure";
        full.aiAnalysis.strengths = List.of("Vocabulary");
        full.aiAnalysis.weaknesses = List.of("Articles");
        full.aiAnalysis.recommendations = "Review determiners.";
        full.aiAnalysis.suggestedTopics = List.of("Articles", "Conditionals");

        SubmissionItem i1 = new SubmissionItem();
        i1.questionNumber = 1; i1.sentence = "S1"; i1.isCorrect = true;
        SubmissionItem i2 = new SubmissionItem();
        i2.questionNumber = 2; i2.sentence = "S2"; i2.isSkipped = true;
        SubmissionItem i3 = new SubmissionItem();
        i3.questionNumber = 3; i3.sentence = "S3"; i3.isCorrect = false;
        full.items = List.of(i1, i2, i3);

        SentenceCorrection c1 = new SentenceCorrection();
        c1.original = "he go"; c1.corrected = "he goes"; c1.grammarRule = "SVA"; c1.explanation = "3rd person singular";
        full.corrections = List.of(c1);

        review.displaySubmission(full);
        assertEquals("72%", review.getScoreBadge().getText());
        assertEquals(3, review.getItemsModel().getRowCount());
        assertEquals(1, review.getCorrectionsModel().getRowCount());
        assertFalse(review.getItemsModel().isCellEditable(0, 0));
        assertFalse(review.getCorrectionsModel().isCellEditable(0, 0));

        review.setTeacherEditable(true);
        assertFalse(review.getItemsModel().isCellEditable(0, 0));
        assertFalse(review.getItemsModel().isCellEditable(0, 1));
        assertTrue(review.getItemsModel().isCellEditable(0, 2));
        assertTrue(review.getItemsModel().isCellEditable(0, 4));
        assertTrue(review.getItemsModel().isCellEditable(0, 5));
        review.getItemsModel().setValueAt("edited answer", 0, 2);
        review.getItemsModel().setValueAt("true", 0, 4);
        review.getItemsModel().setValueAt("edited explanation", 0, 5);
        review.getItemsModel().setValueAt("CORRECT", 1, 4);
        review.getItemsModel().setValueAt("SKIPPED", 2, 4);
        List<SubmissionItem> exported = review.exportEditedItems();
        assertEquals(3, exported.size());
        assertEquals("edited answer", exported.get(0).studentAnswer);
        assertTrue(exported.get(0).isCorrect);
        assertTrue(exported.get(2).isSkipped);
        review.getItemsModel().setValueAt(null, 0, 2);
        review.getItemsModel().setValueAt(null, 0, 4);
        review.getItemsModel().setValueAt(null, 0, 5);
        review.exportEditedItems();
        review.setTeacherEditable(false);

        SubmissionResult minimal = new SubmissionResult();
        minimal.feedback = "";
        minimal.rubric = Map.of();
        minimal.aiAnalysis = new AiAnalysis();
        minimal.items = null;
        minimal.corrections = null;
        review.displaySubmission(minimal);
        assertEquals("0%", review.getScoreBadge().getText());
    }

    @Test
    void loginPanelCoversValidationSuccessAndFailureBranches() {
        LinguaOptimaApiClient client = new LinguaOptimaApiClient(new OkHttpTransport(), new TokenPersistence.InMemory());
        client.setBaseUrl(baseUrl);
        AppSessionController ctrl = new AppSessionController(client);
        AtomicBoolean authCallbackFired = new AtomicBoolean(false);

        LoginPanel panel = new LoginPanel(ctrl, BackgroundTaskRunner.SYNCHRONOUS, () -> authCallbackFired.set(true));
        panel.getServerUrlField().setText(baseUrl);

        // Sign In validation & failure & success
        panel.getLoginEmailField().setText("bad-email");
        panel.getSignInBtn().doClick();
        assertTrue(panel.getStatusLabel().getText().contains("valid email"));

        panel.getLoginEmailField().setText("alex@b.com");
        panel.getLoginPasswordField().setText("");
        panel.getSignInBtn().doClick();
        assertTrue(panel.getStatusLabel().getText().toLowerCase().contains("password"));

        failAuth.set(true);
        panel.getLoginPasswordField().setText("secret123");
        panel.getSignInBtn().doClick();
        assertTrue(panel.getStatusLabel().getText().contains("Sign-in failed"));

        failAuth.set(false);
        panel.getSignInBtn().doClick();
        assertTrue(authCallbackFired.get());

        // Registration validation, send code, and confirm
        panel.getRegEmailField().setText("invalid");
        panel.getSendCodeBtn().doClick();
        panel.getRegEmailField().setText("new@b.com");
        failAuth.set(true);
        panel.getSendCodeBtn().doClick();
        failAuth.set(false);
        panel.getSendCodeBtn().doClick();

        panel.getRegNameField().setText("");
        panel.getRegisterBtn().doClick();
        panel.getRegNameField().setText("Alex");
        panel.getRegPasswordField().setText("123");
        panel.getRegisterBtn().doClick();
        panel.getRegPasswordField().setText("secret123");
        panel.getRegCodeField().setText("");
        panel.getRegisterBtn().doClick();
        panel.getRegCodeField().setText("123456");
        failAuth.set(true);
        panel.getRegisterBtn().doClick();
        failAuth.set(false);
        authCallbackFired.set(false);
        panel.getRegisterBtn().doClick();
        assertTrue(authCallbackFired.get());

        // Reset Password validation & requests
        panel.getResetEmailField().setText("invalid");
        panel.getRequestResetBtn().doClick();
        panel.getConfirmResetBtn().doClick();
        panel.getResetEmailField().setText("new@b.com");
        failAuth.set(true);
        panel.getRequestResetBtn().doClick();
        failAuth.set(false);
        panel.getRequestResetBtn().doClick();

        panel.getResetCodeField().setText("123456");
        panel.getResetPasswordField().setText("12");
        panel.getConfirmResetBtn().doClick();
        panel.getResetPasswordField().setText("newsecret1");
        failAuth.set(true);
        panel.getConfirmResetBtn().doClick();
        failAuth.set(false);
        panel.getConfirmResetBtn().doClick();
        assertTrue(panel.getStatusLabel().getText().contains("Password reset complete"));
        panel.getRegPasswordField().setText("12");
        panel.getRegisterBtn().doClick();
    }

    @Test
    void taskSolverCoversMcqTrueFalseEssaySpeakingExplainAndOfflineQueue(@TempDir Path tmpDir) {
        LinguaOptimaApiClient client = new LinguaOptimaApiClient(new OkHttpTransport(), new TokenPersistence.InMemory());
        client.setBaseUrl(baseUrl);
        AppSessionController ctrl = new AppSessionController(client);
        OfflineDraftStore drafts = new OfflineDraftStore(tmpDir.resolve("drafts.json").toFile());
        RecordingDialogs dialogs = new RecordingDialogs();
        AtomicReference<SubmissionResult> lastSub = new AtomicReference<>();

        TaskSolverPanel solverPanel = new TaskSolverPanel(ctrl, drafts, BackgroundTaskRunner.SYNCHRONOUS, dialogs, lastSub::set);
        solverPanel.loadTask(null);
        assertNull(solverPanel.getSolver());
        assertNotNull(solverPanel.getInstantResultLabel());
        solverPanel.getPrevBtn().setEnabled(true);
        solverPanel.getNextBtn().setEnabled(true);
        solverPanel.getExplainBtn().setEnabled(true);
        solverPanel.getSubmitBtn().setEnabled(true);
        solverPanel.getPrevBtn().doClick();
        solverPanel.getNextBtn().doClick();
        solverPanel.getExplainBtn().doClick();
        solverPanel.getSubmitBtn().doClick();

        // Null draftStore & non-instant answer toggling + correct answer instant feedback
        TaskSolverPanel noDraftSolver = new TaskSolverPanel(ctrl, null, BackgroundTaskRunner.SYNCHRONOUS, dialogs, null);
        TaskItem mini = new TaskItem();
        mini.id = "t-mini"; mini.type = TaskType.GAP_FILL; mini.questions = List.of();
        noDraftSolver.loadTask(mini);
        noDraftSolver.getTextAnswerField().setText("hello");
        noDraftSolver.getExplainBtn().doClick(); // Explain on empty-questions task (uses content/topic)
        noDraftSolver.getNextBtn().doClick();
        noDraftSolver.getSubmitBtn().doClick();

        // Exercise non-instant MCQ radio selection + instantFeedback correct answer + null task
        TaskItem practiceMcq = new TaskItem();
        practiceMcq.id = "t-prac"; practiceMcq.type = TaskType.MCQ; practiceMcq.isTeacherTask = false;
        QuestionItem pq = new QuestionItem();
        pq.id = "pq1"; pq.questionText = "Pick A"; pq.options = List.of("A", "B"); pq.correctAnswer = "A";
        practiceMcq.questions = List.of(pq);
        noDraftSolver.loadTask(practiceMcq);
        JRadioButton optA = (JRadioButton) noDraftSolver.getAnswerContainer().getComponent(0);
        optA.doClick(); // non-instant feedback radio path
        noDraftSolver.getInstantFeedbackBox().setSelected(true);
        noDraftSolver.getInstantFeedbackBox().getActionListeners()[0].actionPerformed(null); // green Correct! label path

        // MCQ + True/False + Open question task (self-practice)
        TaskItem mcqTask = new TaskItem();
        mcqTask.id = "t-mcq";
        mcqTask.type = TaskType.READING;
        mcqTask.cefrLevel = CefrLevel.B2;
        mcqTask.grammarTopic = "Conditionals";
        mcqTask.content = "Short academic passage here.";
        mcqTask.isTeacherTask = false;

        QuestionItem q1 = new QuestionItem();
        q1.id = "q1"; q1.questionText = "Earth orbits Mars."; q1.options = List.of("True", "False"); q1.correctAnswer = "False"; q1.grammarRule = "Fact check";
        QuestionItem q2 = new QuestionItem();
        q2.id = "q2"; q2.questionText = "Fill the verb"; q2.correctAnswer = "had";
        mcqTask.questions = List.of(q1, q2);

        solverPanel.loadTask(mcqTask);
        solverPanel.getInstantFeedbackBox().setSelected(true);
        solverPanel.getInstantFeedbackBox().getActionListeners()[0].actionPerformed(null);
        assertEquals(4, solverPanel.getAnswerContainer().getComponentCount());

        // Click False radio button -> shows True/False justification box; also verify wrong instant feedback on opt 0 ("True")
        JRadioButton trueBtn = (JRadioButton) solverPanel.getAnswerContainer().getComponent(0);
        trueBtn.doClick();
        assertTrue(solverPanel.getInstantResultLabel().getText().contains("Expected:"));

        mcqTask.questions.get(0).correctAnswer = "False";
        solverPanel.loadTask(mcqTask);
        solverPanel.getInstantFeedbackBox().setSelected(true);
        solverPanel.getInstantFeedbackBox().getActionListeners()[0].actionPerformed(null);
        JRadioButton falseBtn = (JRadioButton) solverPanel.getAnswerContainer().getComponent(2);
        falseBtn.doClick();
        solverPanel.getTfCorrectionField().setText("Earth orbits the Sun");

        // Explain sentence success + failure
        solverPanel.getExplainBtn().doClick();
        assertFalse(dialogs.infos.isEmpty());
        failNextExplain.set(true);
        solverPanel.getExplainBtn().doClick();
        assertFalse(dialogs.errors.isEmpty());

        // Navigate Next -> fill open field -> Previous -> Cancel unanswered -> Proceed
        solverPanel.getNextBtn().doClick();
        dialogs.confirmAnswer = false;
        solverPanel.getSubmitBtn().doClick();
        assertNull(lastSub.get());

        solverPanel.getTextAnswerField().setText("had");
        solverPanel.getPrevBtn().doClick();
        solverPanel.getSubmitBtn().doClick();
        assertNotNull(lastSub.get());
        assertEquals("sub-1", lastSub.get().id);

        // Teacher-assigned task hides instant feedback / explain hints
        mcqTask.isTeacherTask = true;
        solverPanel.loadTask(mcqTask);
        assertFalse(solverPanel.getExplainBtn().isEnabled());
        solverPanel.getExplainBtn().setEnabled(true);
        solverPanel.getExplainBtn().doClick();

        // Essay freeform task with restored draft + offline enqueue on error
        drafts.saveDraft("t-essay", "Saved essay draft text");
        TaskItem essayTask = new TaskItem();
        essayTask.id = "t-essay";
        essayTask.type = TaskType.ESSAY;
        essayTask.grammarTopic = "AI Ethics";
        essayTask.questions = List.of();
        solverPanel.loadTask(essayTask);
        assertEquals("Saved essay draft text", solverPanel.getTextAnswerField().getText());
        solverPanel.getTextAnswerField().setText("AI impacts scholarship.");
        failNextSubmission.set(true);
        solverPanel.getSubmitBtn().doClick();
        assertEquals(1, drafts.listPendingSubmissions().size());

        // Speaking fluency drill task
        TaskItem speakingTask = new TaskItem();
        speakingTask.id = "t-spk";
        speakingTask.type = TaskType.SPEAKING;
        speakingTask.content = "Think through the weather";
        speakingTask.questions = List.of();
        solverPanel.loadTask(speakingTask);
        solverPanel.getTextAnswerField().setText("Think through the weather");
        solverPanel.getSubmitBtn().doClick();
        assertEquals("sub-1", lastSub.get().id);
    }

    static final class RecordingDialogs implements DialogService {
        final List<String> infos = new ArrayList<>();
        final List<String> errors = new ArrayList<>();
        boolean confirmAnswer = true;
        File[] openFiles = new File[0];
        File saveFile;

        @Override public void showInfo(Component p, String t, String m) { infos.add(t + ": " + m); }
        @Override public void showError(Component p, String t, String m) { errors.add(t + ": " + m); }
        @Override public boolean confirm(Component p, String t, String m) { return confirmAnswer; }
        @Override public File[] chooseOpenFiles(Component p, String t) { return openFiles; }
        @Override public File chooseSaveFile(Component p, String n) { return saveFile; }
    }
}
