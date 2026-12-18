/**
 * @file LogicEnginesTest.java
 * @brief Comprehensive unit tests for shared logic engines: TextMetrics, AiModelCatalog, TaskSolver, Phonetics, DashboardAnalytics, OfflineDraftStore.
 */
package com.linguaoptima.client;

import com.linguaoptima.client.dto.EducatorModels.GroupSummary;
import com.linguaoptima.client.dto.EducatorModels.ProgressEntry;
import com.linguaoptima.client.dto.SubmissionModels.SubmissionResult;
import com.linguaoptima.client.dto.SubmissionModels.TextSubmissionPayload;
import com.linguaoptima.client.dto.TaskModels.QuestionItem;
import com.linguaoptima.client.dto.TaskModels.TaskItem;
import com.linguaoptima.client.logic.AiModelCatalog;
import com.linguaoptima.client.logic.DashboardAnalyticsHelper;
import com.linguaoptima.client.logic.OfflineDraftStore;
import com.linguaoptima.client.logic.PhoneticAlignmentEngine;
import com.linguaoptima.client.logic.TaskSolverEngine;
import com.linguaoptima.client.logic.TextMetricsHelper;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.net.HttpTransport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LogicEnginesTest {

    @Test
    void textMetricsAndValidationCoverAllBranches() {
        assertEquals(0, TextMetricsHelper.countWords(null));
        assertEquals(0, TextMetricsHelper.countWords("   "));
        assertEquals(4, TextMetricsHelper.countWords("one two\nthree  four"));

        assertEquals("", TextMetricsHelper.truncate(null, 5));
        assertEquals("abc", TextMetricsHelper.truncate("abc", 5));
        assertEquals("ab", TextMetricsHelper.truncate("abcdef", 2));
        assertEquals("ab...", TextMetricsHelper.truncate("abcdef", 5));

        assertFalse(TextMetricsHelper.isValidEmail(null));
        assertFalse(TextMetricsHelper.isValidEmail("bad-email"));
        assertTrue(TextMetricsHelper.isValidEmail("alex.volkov@lingua.com"));

        assertNotNull(TextMetricsHelper.validatePassword(null));
        assertNotNull(TextMetricsHelper.validatePassword("   "));
        assertNotNull(TextMetricsHelper.validatePassword("12345"));
        assertNull(TextMetricsHelper.validatePassword("secret123"));

        assertEquals("88%", TextMetricsHelper.formatScorePercent(80.0, 88.0));
        assertEquals("82.5%", TextMetricsHelper.formatScorePercent(82.5, null));
        assertEquals("0%", TextMetricsHelper.formatScorePercent(null, null));

        assertEquals(0, TextMetricsHelper.estimateReadingMinutes(""));
        assertEquals(1, TextMetricsHelper.estimateReadingMinutes("short text"));
        assertEquals(2, TextMetricsHelper.estimateReadingMinutes("word ".repeat(220)));
    }

    @Test
    void aiModelCatalogReturnsCuratedAndLiveModelsWithFallback() {
        assertFalse(AiModelCatalog.curatedModels(null).isEmpty());
        assertFalse(AiModelCatalog.curatedModels(AIProvider.OPENROUTER).isEmpty());
        AiModelCatalog.ModelOption opt = AiModelCatalog.curatedModels(AIProvider.GEMINI).get(0);
        assertEquals(opt.label, opt.toString());
        assertEquals("slug", new AiModelCatalog.ModelOption("slug", null, null).toString());

        HttpTransport okTransport = new StubTransport(
            200,
            "{\"provider\":\"GEMINI\",\"defaultModel\":\"gemini-3.8-flash\",\"models\":[{\"id\":\"gemini-3.8-flash\",\"label\":\"Gemini 3.8\",\"badge\":\"Live\"}]}"
        );
        var live = AiModelCatalog.fetchLiveModels(okTransport, AIProvider.GEMINI);
        assertEquals("gemini-3.8-flash", live.get(0).id);

        HttpTransport failTransport = new StubTransport(500, "err");
        var fallback = AiModelCatalog.fetchLiveModels(failTransport, AIProvider.OPENROUTER);
        assertEquals("nvidia/nemotron-3.5-lightning:free", fallback.get(0).id);
        assertEquals(fallback.get(0).id, AiModelCatalog.fetchLiveModels(null, null).get(0).id);

        HttpTransport throwingTransport = new StubTransport(true);
        assertEquals(
            AiModelCatalog.curatedModels(AIProvider.GROQ).size(),
            AiModelCatalog.fetchLiveModels(throwingTransport, AIProvider.GROQ).size()
        );
    }

    @Test
    void taskSolverEnforcesTeacherLockInstantFeedbackAndPayloadFormatting() {
        assertThrows(IllegalArgumentException.class, () -> new TaskSolverEngine(null));

        TaskItem homework = new TaskItem();
        homework.id = "t-hw";
        homework.assignmentId = "a-hw";
        homework.isTeacherTask = true;
        QuestionItem q1 = new QuestionItem();
        q1.id = "q1";
        q1.questionText = "Earth orbits Mars.";
        q1.correctAnswer = "False";
        QuestionItem q2 = new QuestionItem();
        q2.id = "q2";
        q2.questionText = "Second item";
        q2.correctAnswer = "had";
        homework.questions = List.of(q1, q2);

        TaskSolverEngine hwSolver = new TaskSolverEngine(homework);
        assertTrue(hwSolver.isTeacherHomework());
        assertFalse(hwSolver.canUseExplainHints());
        assertFalse(hwSolver.setInstantFeedbackEnabled(true));
        assertFalse(hwSolver.isInstantFeedbackEnabled());

        hwSolver.goToQuestion(10);
        assertEquals(1, hwSolver.getCurrentIndex());
        hwSolver.previousQuestion();
        assertEquals(0, hwSolver.getCurrentIndex());
        hwSolver.nextQuestion();
        assertEquals(1, hwSolver.getCurrentIndex());
        hwSolver.goToQuestion(-2);
        assertEquals(0, hwSolver.getCurrentIndex());

        hwSolver.setAnswer("q1", "False");
        hwSolver.setTrueFalseCorrection("q1", "Earth orbits the Sun");
        hwSolver.setAnswer("q2", " ");
        hwSolver.setAnswer(null, "ignored");
        hwSolver.setTrueFalseCorrection(null, "ignored");

        assertEquals(1, hwSolver.getAnsweredCount());
        assertEquals(1, hwSolver.getUnansweredCount());

        TextSubmissionPayload grammarPayload = hwSolver.buildGrammarSubmissionPayload();
        assertEquals("GRAMMAR", grammarPayload.type);
        assertEquals("a-hw", grammarPayload.assignmentId);
        assertEquals("Q1: False | Correction: Earth orbits the Sun\nQ2: No answer", grammarPayload.text);

        // Self-practice mode locks selection once answered in instant feedback mode
        homework.isTeacherTask = false;
        TaskSolverEngine practice = new TaskSolverEngine(homework);
        assertTrue(practice.canUseExplainHints());
        assertTrue(practice.setInstantFeedbackEnabled(true));
        practice.setAnswer("q1", "False");
        assertTrue(practice.isQuestionLocked("q1"));
        assertTrue(practice.isSelectionCorrect(q1));
        practice.setAnswer("q1", "True");
        assertEquals("False", practice.getAnswer("q1"));
        practice.setTrueFalseCorrection("q1", "");
        assertEquals("", practice.getTrueFalseCorrection("q1"));
        assertFalse(practice.isSelectionCorrect(null));

        TaskItem emptyTask = new TaskItem();
        emptyTask.id = "t-empty";
        emptyTask.questions = null;
        TaskSolverEngine emptySolver = new TaskSolverEngine(emptyTask);
        assertSame(emptyTask, emptySolver.getTask());
        emptySolver.goToQuestion(3);
        assertEquals(0, emptySolver.getCurrentIndex());
        var report = PhoneticAlignmentEngine.evaluate("Think through the world", "Think through the world", 2);
        TextSubmissionPayload spk = emptySolver.buildSpeakingSubmissionPayload(report);
        assertEquals("SPEAKING", spk.type);
        assertTrue(spk.text.contains("Spoken Transcript: Think through the world"));

        TaskItem qDrivenSpeaking = new TaskItem();
        qDrivenSpeaking.id = "t-spk-q";
        qDrivenSpeaking.questions = List.of(q1);
        assertTrue(new TaskSolverEngine(qDrivenSpeaking).buildSpeakingSubmissionPayload(report).text.contains("Earth orbits Mars."));

        qDrivenSpeaking.content = "Custom speaking passage";
        assertTrue(new TaskSolverEngine(qDrivenSpeaking).buildSpeakingSubmissionPayload(report).text.contains("Custom speaking passage"));
    }

    @Test
    void phoneticAlignmentComputesAccuracyWpmAndDiagnostics() {
        var exact = PhoneticAlignmentEngine.evaluate("Think through the weather", "think through the weather", 3);
        assertEquals(100, exact.accuracyScore);
        assertEquals(100, exact.completenessScore);

        var fast = PhoneticAlignmentEngine.evaluate("very fast speech here", "very fast extra words spoken quickly right now in sentence", 1);
        assertTrue(fast.wpm > 165);
        assertEquals(80, fast.pacingScore);

        var missed = PhoneticAlignmentEngine.evaluate("think water world", "sank", 10);
        assertTrue(missed.wpm < 80);
        assertEquals(70, missed.pacingScore);
        assertTrue(missed.words.stream().anyMatch(w -> w.status == PhoneticAlignmentEngine.WordStatus.OMITTED));

        var lookahead = PhoneticAlignmentEngine.evaluate("hello world", "um hello world", 2);
        assertEquals(PhoneticAlignmentEngine.WordStatus.CORRECT, lookahead.words.get(0).status);

        var empty = PhoneticAlignmentEngine.evaluate("", "", 0);
        assertEquals(0, empty.pacingScore);
        assertEquals(0, empty.accuracyScore);
    }

    @Test
    void dashboardAnalyticsAndOfflineDraftStoreWorkReliably(@TempDir Path tmpDir) throws IOException {
        TaskItem t1 = new TaskItem(); t1.assignmentStatus = "GRADED";
        TaskItem t2 = new TaskItem(); t2.assignmentStatus = "PENDING";
        ProgressEntry p1 = new ProgressEntry(); p1.grammarTopic = "Conditionals"; p1.masteryScore = 0.52;
        ProgressEntry p2 = new ProgressEntry(); p2.grammarTopic = "Modals"; p2.masteryScore = 0.88;
        ProgressEntry p3 = new ProgressEntry(); p3.grammarTopic = "Passives"; p3.masteryScore = 0.94;

        var summary = DashboardAnalyticsHelper.summarizeStudent(List.of(t1, t2), List.of(p1, p2, p3));
        assertEquals(1, summary.pendingCount);
        assertEquals(1, summary.gradedCount);
        assertEquals(1, summary.weakTopicsCount);
        assertEquals("Conditionals", summary.focusGap.grammarTopic);
        assertFalse(summary.levelUpReady);

        ProgressEntry pHigh = new ProgressEntry(); pHigh.grammarTopic = "Tense"; pHigh.masteryScore = 92.0;
        var promoted = DashboardAnalyticsHelper.summarizeStudent(null, List.of(pHigh, p2, p3));
        assertTrue(promoted.levelUpReady);
        assertNull(promoted.focusGap);
        assertEquals(0, DashboardAnalyticsHelper.summarizeStudent(null, null).overallMasteryPercent);

        GroupSummary g = new GroupSummary(); g.studentCount = 12;
        SubmissionResult s1 = new SubmissionResult(); s1.effectiveScore = 90.0;
        SubmissionResult s2 = new SubmissionResult(); s2.score = 80.0;
        var edu = DashboardAnalyticsHelper.summarizeEducator(List.of(g), List.of(s1, s2));
        assertEquals(1, edu.groupCount);
        assertEquals(12, edu.totalStudents);
        assertEquals(2, edu.totalSubmissions);
        assertEquals(85, edu.avgScorePercent);
        assertEquals(0, DashboardAnalyticsHelper.summarizeEducator(null, null).avgScorePercent);

        assertEquals("-", TextMetricsHelper.formatPointsOutOf(null, 10));
        assertEquals("10 / 20 pts", TextMetricsHelper.formatPointsOutOf(10.0, 20));
        assertEquals("8.5 / 10 pts", TextMetricsHelper.formatPointsOutOf(8.5, 10));
        assertEquals("75 / 100 pts", TextMetricsHelper.formatPointsOutOf(75.0, null));
        assertEquals("50 / 100 pts", TextMetricsHelper.formatPointsOutOf(50.0, 0));

        File storeFile = tmpDir.resolve("nested/drafts.json").toFile();
        OfflineDraftStore store = new OfflineDraftStore(storeFile);
        assertEquals("", store.getDraft("essay"));
        store.saveDraft("essay", "My academic argument draft");
        assertEquals("My academic argument draft", store.getDraft("essay"));
        store.saveDraft("essay", "");
        assertEquals("", store.getDraft("essay"));
        store.saveDraft(null, "ignored");
        assertEquals("", store.getDraft(null));

        store.enqueueSubmission(new TextSubmissionPayload(null, "t1", "ans", "GRAMMAR"));
        store.enqueueSubmission(null);
        assertEquals(1, store.listPendingSubmissions().size());
        store.replacePendingQueue(List.of());
        assertTrue(store.listPendingSubmissions().isEmpty());

        // Corrupt JSON, null JSON literal, explicit null nested collections, and directory target paths
        Files.writeString(storeFile.toPath(), "{\"textDrafts\":null,\"pendingQueue\":null}", StandardCharsets.UTF_8);
        assertEquals("", store.getDraft("essay"));
        Files.writeString(storeFile.toPath(), "null", StandardCharsets.UTF_8);
        assertTrue(store.listPendingSubmissions().isEmpty());
        Files.writeString(storeFile.toPath(), "corrupt-json", StandardCharsets.UTF_8);
        assertTrue(store.listPendingSubmissions().isEmpty());

        File dirTarget = tmpDir.resolve("dir-as-file").toFile();
        assertTrue(dirTarget.mkdirs());
        OfflineDraftStore brokenStore = new OfflineDraftStore(dirTarget);
        assertThrows(IllegalStateException.class, () -> brokenStore.saveDraft("k", "val"));
    }

    private static final class StubTransport implements HttpTransport {
        private final int status;
        private final String body;
        private final boolean throwErr;

        StubTransport(int status, String body) {
            this.status = status;
            this.body = body;
            this.throwErr = false;
        }

        StubTransport(boolean throwErr) {
            this.status = 500;
            this.body = "";
            this.throwErr = throwErr;
        }

        @Override
        public HttpResponseData execute(String m, String u, Map<String, String> h, byte[] b, String ct) throws IOException {
            if (throwErr) throw new IOException("offline");
            return new HttpResponseData(status, Map.of(), body.getBytes(StandardCharsets.UTF_8));
        }

        @Override
        public HttpResponseData uploadMultipart(String u, Map<String, String> h, List<MultipartPart> parts) {
            return new HttpResponseData(200, Map.of(), new byte[0]);
        }

        @Override
        public StreamHandle openEventStream(String u, Map<String, String> h) {
            return new StreamHandle() {
                @Override public java.io.InputStream inputStream() { return new ByteArrayInputStream(new byte[0]); }
                @Override public void close() {}
            };
        }
    }
}
