/**
 * @file EnumAndModelTest.java
 * @brief Unit tests covering shared enums, DTO contracts, and JSON serialization round-trips.
 */
package com.linguaoptima.client;

import com.linguaoptima.client.dto.AuthModels.*;
import com.linguaoptima.client.dto.EducatorModels.*;
import com.linguaoptima.client.dto.SubmissionModels.*;
import com.linguaoptima.client.dto.TaskModels.*;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.*;
import com.linguaoptima.client.net.ApiException;
import com.linguaoptima.client.net.JsonCodec;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EnumAndModelTest {

    @Test
    void enumsExposeMetadataAndProgressionCorrectly() {
        assertEquals(CefrLevel.A2, CefrLevel.A1.getNextLevel());
        assertEquals(CefrLevel.B1, CefrLevel.A2.getNextLevel());
        assertEquals(CefrLevel.B2, CefrLevel.B1.getNextLevel());
        assertEquals(CefrLevel.C1, CefrLevel.B2.getNextLevel());
        assertEquals(CefrLevel.C2, CefrLevel.C1.getNextLevel());
        assertEquals(CefrLevel.C2, CefrLevel.C2.getNextLevel());

        assertEquals(100, CefrLevel.C2.getLadderPercent());
        assertEquals("Upper-Intermediate", CefrLevel.B2.getTitle());
        assertNotEquals(0, CefrLevel.B2.getBadgeBgArgb());
        assertNotEquals(0, CefrLevel.B2.getBadgeFgArgb());
        assertNotEquals(0, CefrLevel.B2.getBadgeBorderArgb());

        assertEquals("OpenRouter (Platform Default)", AIProvider.OPENROUTER.getDisplayName());
        assertEquals("nvidia/nemotron-3.5-lightning:free", AIProvider.OPENROUTER.getDefaultModel());
        assertEquals(9, AIProvider.values().length);

        assertEquals("Multiple Choice", TaskType.MCQ.getDisplayLabel());
        assertTrue(TaskType.MCQ.isQuestionDriven());
        assertTrue(TaskType.READING.isQuestionDriven());
        assertFalse(TaskType.ESSAY.isQuestionDriven());
        assertFalse(TaskType.SPEAKING.isQuestionDriven());

        assertEquals(1, DifficultyLevel.EASY.getLevel());
        assertEquals(DifficultyLevel.HARD, DifficultyLevel.fromLevel(3));
        assertEquals(DifficultyLevel.MEDIUM, DifficultyLevel.fromLevel(99));

        assertEquals(3, Role.values().length);
        assertEquals(4, AssignmentStatus.values().length);
        assertEquals(2, SubmissionType.values().length);
        assertEquals(3, SubscriptionTier.values().length);
        assertEquals(7, NotificationType.values().length);
        assertEquals(2, SessionStatus.values().length);
        assertEquals(2, CurriculumFileType.values().length);
        assertEquals(3, EnrollmentStatus.values().length);
        assertEquals(2, SpeakingMode.values().length);
    }

    @Test
    void dtoJsonAliasesAndUserDisplayNameResolveCleanly() {
        UserProfile p = new UserProfile();
        assertEquals("Learner", p.bestDisplayName());
        p.email = "student@test.com";
        assertEquals("student@test.com", p.bestDisplayName());
        p.displayAlias = "Alex V.";
        assertEquals("Alex V.", p.bestDisplayName());
        p.fullName = "Alexander Volkov";
        assertEquals("Alexander Volkov", p.bestDisplayName());

        String taskJson = """
            {
              "id": "t-1",
              "type": "MCQ",
              "cefrLevel": "B2",
              "template": true,
              "isTeacherTask": true,
              "questions": [{"id":"q1","questionText":"Pick","correctAnswer":"had"}]
            }
            """;
        TaskItem task = JsonCodec.fromJson(taskJson, TaskItem.class);
        assertTrue(task.isTemplate);
        assertTrue(task.isTeacherTask);
        assertEquals("had", task.questions.get(0).correctAnswer);

        String statusJson = """
            {"generating":true,"activeDeviceId":"dev-1","currentDevice":false}
            """;
        GenerationStatus st = JsonCodec.fromJson(statusJson, GenerationStatus.class);
        assertTrue(st.isGenerating);
        assertFalse(st.isCurrentDevice);

        String itemJson = """
            {"questionNumber":1,"correct":true,"skipped":false}
            """;
        SubmissionItem subItem = JsonCodec.fromJson(itemJson, SubmissionItem.class);
        assertTrue(subItem.isCorrect);
        assertFalse(subItem.isSkipped);

        assertNull(JsonCodec.fromJson("   ", TaskItem.class));
        assertNull(JsonCodec.fromJson((String) null, new com.fasterxml.jackson.core.type.TypeReference<TaskItem>() {}));
        assertTrue(JsonCodec.fromJsonList("", TaskItem.class).isEmpty());
        assertNotNull(JsonCodec.mapper());
        assertEquals(1, JsonCodec.fromJson("{\"k\":\"v\"}", new com.fasterxml.jackson.core.type.TypeReference<java.util.Map<String, String>>() {}).size());
        assertThrows(IllegalStateException.class, () -> JsonCodec.fromJson("{bad", TaskItem.class));
        assertThrows(IllegalStateException.class, () -> JsonCodec.fromJson("{bad", new com.fasterxml.jackson.core.type.TypeReference<TaskItem>() {}));
        assertThrows(IllegalStateException.class, () -> JsonCodec.fromJsonList("{bad", TaskItem.class));
        assertThrows(IllegalStateException.class, () -> JsonCodec.toJson(new Object() {
            @SuppressWarnings("unused")
            public Object getSelf() { throw new RuntimeException("boom"); }
        }));

        // Instantiate request & response DTOs cleanly
        assertEquals("e", new EmailRequest("e").email);
        assertNull(new EmailRequest().email);
        assertEquals("s", new UpdateStudentNameRequest("s").fullName);
        assertNull(new UpdateStudentNameRequest().fullName);
        assertEquals("c", new CreateGroupPayload("c").name);
        assertNull(new CreateGroupPayload().name);
        assertEquals("a", new AddStudentPayload("a").email);
        assertNull(new AddStudentPayload().email);
        assertEquals("s", new ExplainSentenceRequest("s", "c", CefrLevel.B1).sentence);
        assertNull(new ExplainSentenceRequest().sentence);
        assertEquals("t", new TextSubmissionPayload("a", "t", "txt", "GRAMMAR").taskId);
        assertEquals("q", new AnswerRequestPayload("q", "ans").questionId);
        assertNull(new AnswerRequestPayload().questionId);
        assertNotNull(new PronunciationPack());
        assertNotNull(new MinimalPair());
        assertNotNull(new LeaderboardEntry());
        assertNotNull(new GroupTaskSummary());
        assertNotNull(new GroupInvitation());
        assertNotNull(new SentenceCorrection());
        assertNotNull(new AiAnalysis());
        assertNotNull(new LoginRequest());
        assertNotNull(new RegisterRequest());
        assertNotNull(new CreateCustomTaskPayload());
        assertNotNull(new CustomQuestionPayload());
        assertNotNull(new AssignTaskPayload());
        assertNotNull(new TaskGenerateParams());
        assertNotNull(new CreateCustomCurriculumPayload());
        assertNotNull(new UpgradePayload());
        assertNotNull(new TransferTaskPayload());
        assertNotNull(new OverridePayload());
        assertNotNull(new CreateApiKeyPayload());
        assertNotNull(new ChangePasswordRequest());
        assertNotNull(new ResetPasswordRequest());
        assertNotNull(new GoogleAuthRequest());
        assertNotNull(new GroupReport());
        assertNotNull(new HomeworkReport());
        assertNotNull(new StudentSummary());
        assertNotNull(new StudentHomeworkResult());

        ApiException netErr = new ApiException(0, "NET", "offline", new RuntimeException("io"));
        assertTrue(netErr.isNetworkError());
        assertFalse(netErr.isUnauthorized());
        assertEquals(0, netErr.getStatusCode());
        assertEquals("NET", netErr.getErrorCode());
        assertTrue(new ApiException(524, "T", "timeout").isNetworkError());
        assertTrue(new ApiException(401, "U", "unauth").isUnauthorized());
        assertFalse(new ApiException(400, "B", "bad").isNetworkError());
    }
}
