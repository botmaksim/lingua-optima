/**
 * @file SessionServiceTest.java
 * @brief Unit and slice test suite for SessionService.
 */
package com.linguaoptima.api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.linguaoptima.api.domain.*;
import com.linguaoptima.api.domain.enums.AssignmentStatus;
import com.linguaoptima.api.domain.enums.Role;
import com.linguaoptima.api.domain.enums.SessionStatus;
import com.linguaoptima.api.domain.enums.TaskType;
import com.linguaoptima.api.dto.request.AnswerRequest;
import com.linguaoptima.api.dto.response.AnswerFeedbackResponse;
import com.linguaoptima.api.dto.response.QuestionResponse;
import com.linguaoptima.api.dto.response.SubmissionResultResponse;
import com.linguaoptima.api.exception.ForbiddenException;
import com.linguaoptima.api.exception.ResourceNotFoundException;
import com.linguaoptima.api.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * @brief Unit and slice test suite for SessionService.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SessionServiceTest {

    @Mock
    private SessionStateRepository sessionStateRepository;
    @Mock
    private TaskAssignmentRepository taskAssignmentRepository;
    @Mock
    private TaskRepository taskRepository;
    @Mock
    private TaskQuestionRepository taskQuestionRepository;
    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private SubmissionService submissionService;
    @Mock
    private ProgressService progressService;
    @Mock
    private GamificationService gamificationService;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private SessionService sessionService;

    private User student;
    private Task task;
    private TaskAssignment assignment;
    private SessionState sessionState;

    @BeforeEach
    void setUp() {
        student = User.builder()
            .id(UUID.randomUUID())
            .email("cat@lingua.com")
            .role(Role.STUDENT)
            .build();

        task = Task.builder()
            .id(UUID.randomUUID())
            .type(TaskType.MCQ)
            .build();

        assignment = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(task)
            .student(student)
            .status(AssignmentStatus.PENDING)
            .build();

        sessionState = SessionState.builder()
            .id(UUID.randomUUID())
            .assignment(assignment)
            .student(student)
            .currentDifficulty(2)
            .currentQuestionIndex(0)
            .answersJson("[]")
            .status(SessionStatus.IN_PROGRESS)
            .startedAt(LocalDateTime.now())
            .build();

        org.springframework.test.util.ReflectionTestUtils.setField(sessionService, "submissionService", submissionService);
    }

    /**
     * @brief Verifies unit test scenario: start session success.
     */
    @Test
    void testStartSessionSuccess() {
        when(taskAssignmentRepository.findById(assignment.getId())).thenReturn(Optional.of(assignment));
        when(sessionStateRepository.save(any(SessionState.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionState state = sessionService.startSession(assignment.getId(), student);
        assertNotNull(state);
        assertEquals(2, state.getCurrentDifficulty());
        assertEquals(AssignmentStatus.IN_PROGRESS, assignment.getStatus());
    }

    /**
     * @brief Verifies unit test scenario: start session other student throws.
     */
    @Test
    void testStartSessionOtherStudentThrows() {
        User other = User.builder().id(UUID.randomUUID()).build();
        when(taskAssignmentRepository.findById(assignment.getId())).thenReturn(Optional.of(assignment));
        assertThrows(ForbiddenException.class, () -> sessionService.startSession(assignment.getId(), other));
    }

    /**
     * @brief Verifies unit test scenario: start session with taskId creates self-assignment.
     */
    @Test
    void testStartSessionWithTaskIdSuccess() {
        task.setCreatedBy(student);
        UUID taskId = task.getId();
        when(taskAssignmentRepository.findById(taskId)).thenReturn(Optional.empty());
        when(taskRepository.findById(taskId)).thenReturn(Optional.of(task));
        when(taskAssignmentRepository.findByStudentIdAndTaskId(student.getId(), taskId)).thenReturn(Optional.empty());
        when(taskAssignmentRepository.save(any(TaskAssignment.class))).thenReturn(assignment);
        when(sessionStateRepository.save(any(SessionState.class))).thenAnswer(inv -> inv.getArgument(0));

        SessionState state = sessionService.startSession(taskId, student);
        assertNotNull(state);
        assertEquals(AssignmentStatus.IN_PROGRESS, assignment.getStatus());

        task.setCreatedBy(null);
        SessionState state2 = sessionService.startSession(taskId, student);
        assertNotNull(state2);
    }

    /**
     * @brief Verifies unit test scenario: start session when neither assignment nor task is found.
     */
    @Test
    void testStartSessionNotFoundThrows() {
        UUID unknownId = UUID.randomUUID();
        when(taskAssignmentRepository.findById(unknownId)).thenReturn(Optional.empty());
        when(taskRepository.findById(unknownId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> sessionService.startSession(unknownId, student));
    }

    /**
     * @brief Verifies unit test scenario: get active session.
     */
    @Test
    void testGetActiveSession() {
        when(sessionStateRepository.findFirstByStudentIdAndStatusOrderByStartedAtDesc(student.getId(), SessionStatus.IN_PROGRESS))
            .thenReturn(Optional.of(sessionState));

        Optional<SessionState> active = sessionService.getActiveSession(student);
        assertTrue(active.isPresent());
        assertEquals(sessionState.getId(), active.get().getId());
    }

    /**
     * @brief Verifies unit test scenario: get next question.
     */
    @Test
    void testGetNextQuestion() {
        TaskQuestion tq = TaskQuestion.builder()
            .id(UUID.randomUUID())
            .task(task)
            .questionText("Sample question?")
            .correctAnswer("Ans")
            .difficulty(2)
            .build();

        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(taskQuestionRepository.findByTaskIdAndDifficulty(task.getId(), 2)).thenReturn(List.of(tq));

        QuestionResponse qResp = sessionService.getNextQuestion(sessionState.getId(), student);
        assertNotNull(qResp);
        assertEquals("Sample question?", qResp.getQuestionText());
    }

    /**
     * @brief Verifies unit test scenario: submit answer correct difficulty increases.
     */
    @Test
    void testSubmitAnswerCorrectDifficultyIncreases() {
        TaskQuestion tq = TaskQuestion.builder()
            .id(UUID.randomUUID())
            .task(task)
            .correctAnswer("correct_opt")
            .difficulty(2)
            .grammarRule("Past Simple")
            .build();

        AnswerRequest req = AnswerRequest.builder()
            .questionId(tq.getId())
            .answer("correct_opt")
            .build();

        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(taskQuestionRepository.findById(tq.getId())).thenReturn(Optional.of(tq));

        AnswerFeedbackResponse res = sessionService.submitAnswer(sessionState.getId(), req, student);

        assertTrue(res.isCorrect());
        assertEquals(3, res.getNewDifficulty());
        assertEquals(1, res.getCurrentQuestionIndex());
        assertFalse(res.isCompleted());
        verify(progressService).updateFromSubmission(student, "Past Simple", true);
    }

    /**
     * @brief Verifies unit test scenario: submit answer wrong difficulty decreases.
     */
    @Test
    void testSubmitAnswerWrongDifficultyDecreases() {
        TaskQuestion tq = TaskQuestion.builder()
            .id(UUID.randomUUID())
            .task(task)
            .correctAnswer("correct_opt")
            .difficulty(2)
            .grammarRule("Past Simple")
            .build();

        AnswerRequest req = AnswerRequest.builder()
            .questionId(tq.getId())
            .answer("wrong_opt")
            .build();

        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(taskQuestionRepository.findById(tq.getId())).thenReturn(Optional.of(tq));

        AnswerFeedbackResponse res = sessionService.submitAnswer(sessionState.getId(), req, student);

        assertFalse(res.isCorrect());
        assertEquals(1, res.getNewDifficulty());
        verify(progressService).updateFromSubmission(student, "Past Simple", false);
    }

    /**
     * @brief Verifies unit test scenario: submit10th answer completes session.
     */
    @Test
    void testSubmit10thAnswerCompletesSession() {
        sessionState.setCurrentQuestionIndex(9);
        TaskQuestion tq = TaskQuestion.builder()
            .id(UUID.randomUUID())
            .task(task)
            .correctAnswer("ans")
            .difficulty(4)
            .grammarRule("Conditionals")
            .build();

        AnswerRequest req = AnswerRequest.builder().questionId(tq.getId()).answer("ans").build();

        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(taskQuestionRepository.findById(tq.getId())).thenReturn(Optional.of(tq));

        AnswerFeedbackResponse res = sessionService.submitAnswer(sessionState.getId(), req, student);

        assertTrue(res.isCompleted());
        assertEquals(SessionStatus.COMPLETED, sessionState.getStatus());
        verify(submissionRepository).save(any(Submission.class));
        verify(gamificationService).onSubmissionCompleted(student);
    }

    /**
     * @brief Verifies unit test scenario: complete session.
     */
    @Test
    void testCompleteSession() {
        sessionState.setAnswersJson("[{\"difficulty\":4,\"isCorrect\":true},{\"difficulty\":1,\"isCorrect\":false}]");
        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(submissionRepository.findByAssignmentId(assignment.getId())).thenReturn(List.of());
        when(submissionRepository.save(any(Submission.class))).thenAnswer(inv -> {
            Submission s = inv.getArgument(0);
            s.setId(UUID.randomUUID());
            return s;
        });

        SubmissionResultResponse res = sessionService.completeSession(sessionState.getId(), student);
        assertNotNull(res);
        assertEquals(80.0, res.getScore(), "Difficulty-weighted CAT score for +4 correct and +1 wrong must equal 80.0%");
        assertEquals(SessionStatus.COMPLETED, sessionState.getStatus());
        verify(gamificationService).onSubmissionCompleted(student);

        sessionState.setStatus(SessionStatus.IN_PROGRESS);
        sessionState.setAnswersJson(null);
        SubmissionResultResponse emptyRes = sessionService.completeSession(sessionState.getId(), student);
        assertEquals(0.0, emptyRes.getScore());
    }

    /**
     * @brief Verifies unit test scenario: session not found throws.
     */
    @Test
    void testSessionNotFoundThrows() {
        UUID unknown = UUID.randomUUID();
        when(sessionStateRepository.findById(unknown)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> sessionService.getNextQuestion(unknown, student));
    }

    /**
     * @brief Verifies unit test scenario: get next question no questions throws.
     */
    @Test
    void testGetNextQuestionNoQuestionsThrows() {
        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(taskQuestionRepository.findByTaskIdAndDifficulty(task.getId(), 2)).thenReturn(List.of());
        when(taskQuestionRepository.findByTaskIdOrderByQuestionOrder(task.getId())).thenReturn(List.of());

        assertThrows(ResourceNotFoundException.class, () -> sessionService.getNextQuestion(sessionState.getId(), student));
    }

    /**
     * @brief Verifies unit test scenario: submit answer question not found throws.
     */
    @Test
    void testSubmitAnswerQuestionNotFoundThrows() {
        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        UUID unknownQ = UUID.randomUUID();
        when(taskQuestionRepository.findById(unknownQ)).thenReturn(Optional.empty());

        AnswerRequest req = AnswerRequest.builder().questionId(unknownQ).answer("ans").build();
        assertThrows(ResourceNotFoundException.class, () -> sessionService.submitAnswer(sessionState.getId(), req, student));
    }

    /**
     * @brief Verifies unit test scenario: submit answer clamps difficulty boundaries.
     */
    @Test
    void testSubmitAnswerClampsDifficultyBoundaries() {
        sessionState.setCurrentDifficulty(4);
        TaskQuestion tq = TaskQuestion.builder().id(UUID.randomUUID()).correctAnswer("ans").difficulty(4).grammarRule("Rule").build();
        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(taskQuestionRepository.findById(tq.getId())).thenReturn(Optional.of(tq));

        AnswerRequest req = AnswerRequest.builder().questionId(tq.getId()).answer("ans").build();
        AnswerFeedbackResponse res = sessionService.submitAnswer(sessionState.getId(), req, student);
        assertEquals(4, res.getNewDifficulty());

        sessionState.setCurrentDifficulty(1);
        req.setAnswer("wrong");
        AnswerFeedbackResponse res2 = sessionService.submitAnswer(sessionState.getId(), req, student);
        assertEquals(1, res2.getNewDifficulty());
    }

    /**
     * @brief Verifies unit test scenario: additional branches for missing assignment, forbidden access, and JSON fallbacks.
     */
    @Test
    void testAdditionalSessionBranchesAndFallbacks() throws Exception {
        UUID missingAssign = UUID.randomUUID();
        when(taskAssignmentRepository.findById(missingAssign)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> sessionService.startSession(missingAssign, student));

        User otherStudent = User.builder().id(UUID.randomUUID()).role(Role.STUDENT).build();
        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        assertThrows(ForbiddenException.class, () -> sessionService.getNextQuestion(sessionState.getId(), otherStudent));

        TaskQuestion tq1 = TaskQuestion.builder().id(UUID.randomUUID()).task(task).questionText("Q1").correctAnswer("A").difficulty(2).build();
        TaskQuestion tq2 = TaskQuestion.builder().id(UUID.randomUUID()).task(task).questionText("Q2").correctAnswer("B").difficulty(2).build();
        sessionState.setAnswersJson("[{\"questionId\":\"" + tq1.getId() + "\"},{\"other\":\"val\"}]");
        when(taskQuestionRepository.findByTaskIdAndDifficulty(task.getId(), 2)).thenReturn(List.of());
        when(taskQuestionRepository.findByTaskIdOrderByQuestionOrder(task.getId())).thenReturn(List.of(tq1, tq2));

        QuestionResponse nextQ = sessionService.getNextQuestion(sessionState.getId(), student);
        assertEquals(tq2.getId(), nextQ.getId());

        sessionState.setAnswersJson("");
        assertNotNull(sessionService.getNextQuestion(sessionState.getId(), student));

        sessionState.setAnswersJson("invalid-json");
        assertNotNull(sessionService.getNextQuestion(sessionState.getId(), student));

        sessionState.setStatus(SessionStatus.COMPLETED);
        Submission existingSub = Submission.builder().id(UUID.randomUUID()).assignment(assignment).student(student).aiScore(85.0).build();
        when(submissionRepository.findByAssignmentId(assignment.getId())).thenReturn(List.of(existingSub));
        SubmissionResultResponse completedRes = sessionService.completeSession(sessionState.getId(), student);
        assertEquals(85.0, completedRes.getScore());


        sessionState.setStatus(SessionStatus.IN_PROGRESS);
        sessionState.setCurrentQuestionIndex(0);
        when(taskQuestionRepository.findById(tq1.getId())).thenReturn(Optional.of(tq1));
        doThrow(new com.fasterxml.jackson.core.JsonProcessingException("Write fail") {}).when(objectMapper).writeValueAsString(any());
        AnswerFeedbackResponse fb = sessionService.submitAnswer(
            sessionState.getId(),
            AnswerRequest.builder().questionId(tq1.getId()).answer("A").build(),
            student
        );
        assertTrue(fb.isCorrect());
        assertEquals("[]", sessionState.getAnswersJson());
    }

    /**
     * @brief Verifies optionsJson inclusion, grammar rule fallbacks, and submission service enrichment.
     */
    @Test
    void testSubmitAnswer_WithOptionsJson_AndGrammarFallbacks() {
        Task taskWithTopic = Task.builder()
            .id(UUID.randomUUID())
            .type(TaskType.MCQ)
            .grammarTopic("Present Perfect")
            .build();

        TaskQuestion questionWithOptions = TaskQuestion.builder()
            .id(UUID.randomUUID())
            .task(taskWithTopic)
            .questionText("Choose the correct option")
            .optionsJson("[\"A\", \"B\", \"C\"]")
            .correctAnswer("A")
            .difficulty(2)
            .grammarRule(null) // test fallback to task grammarTopic
            .build();

        when(taskQuestionRepository.findById(questionWithOptions.getId())).thenReturn(Optional.of(questionWithOptions));
        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));

        AnswerFeedbackResponse fb = sessionService.submitAnswer(
            sessionState.getId(),
            AnswerRequest.builder().questionId(questionWithOptions.getId()).answer("A").build(),
            student
        );
        assertTrue(fb.isCorrect());
        assertTrue(sessionState.getAnswersJson().contains("optionsJson"));
        assertTrue(sessionState.getAnswersJson().contains("Present Perfect"));

        // Now test fallback when question.getTask() is null or task grammarTopic is null
        TaskQuestion questionNoTopic = TaskQuestion.builder()
            .id(UUID.randomUUID())
            .task(null)
            .questionText("Fill in blank")
            .correctAnswer("went")
            .difficulty(1)
            .grammarRule(null)
            .build();
        when(taskQuestionRepository.findById(questionNoTopic.getId())).thenReturn(Optional.of(questionNoTopic));

        AnswerFeedbackResponse fb2 = sessionService.submitAnswer(
            sessionState.getId(),
            AnswerRequest.builder().questionId(questionNoTopic.getId()).answer("went").build(),
            student
        );
        assertTrue(fb2.isCorrect());
        assertTrue(sessionState.getAnswersJson().contains("Adaptive grammar assessment"));

        // Verify completeSession triggers submissionService.enrichSubmissionResult
        Submission sub = Submission.builder().id(UUID.randomUUID()).assignment(assignment).student(student).aiScore(90.0).build();
        when(submissionRepository.findByAssignmentId(assignment.getId())).thenReturn(List.of(sub));
        SubmissionResultResponse enriched = sessionService.completeSession(sessionState.getId(), student);
        assertNotNull(enriched);
        verify(submissionService, atLeastOnce()).enrichSubmissionResult(any(), any(), isNull());
    }

    /**
     * @brief Verifies non-question tasks are rejected for CAT, stale sessions are abandoned on start,
     * and abandonSession / closest-difficulty fallback / pool-bounded completion work cleanly.
     */
    @Test
    void testAdaptiveCatMultiTierSelectionPoolLimitAndAbandon() {
        Task essayTask = Task.builder().id(UUID.randomUUID()).type(TaskType.ESSAY).build();
        Task speakingTask = Task.builder().id(UUID.randomUUID()).type(TaskType.SPEAKING).build();
        when(taskAssignmentRepository.findById(essayTask.getId())).thenReturn(Optional.empty());
        when(taskRepository.findById(essayTask.getId())).thenReturn(Optional.of(essayTask));
        when(taskAssignmentRepository.findByStudentIdAndTaskId(student.getId(), essayTask.getId())).thenReturn(Optional.empty());
        when(taskAssignmentRepository.save(any(TaskAssignment.class))).thenAnswer(inv -> inv.getArgument(0));
        assertThrows(IllegalArgumentException.class, () -> sessionService.startSession(essayTask.getId(), student));

        when(taskAssignmentRepository.findById(speakingTask.getId())).thenReturn(Optional.empty());
        when(taskRepository.findById(speakingTask.getId())).thenReturn(Optional.of(speakingTask));
        when(taskAssignmentRepository.findByStudentIdAndTaskId(student.getId(), speakingTask.getId())).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> sessionService.startSession(speakingTask.getId(), student));

        SessionState stale = SessionState.builder().id(UUID.randomUUID()).status(SessionStatus.IN_PROGRESS).student(student).build();
        when(taskAssignmentRepository.findById(assignment.getId())).thenReturn(Optional.of(assignment));
        when(sessionStateRepository.findAllByStudentIdAndStatus(student.getId(), SessionStatus.IN_PROGRESS))
            .thenReturn(List.of(stale));
        when(sessionStateRepository.save(any(SessionState.class))).thenAnswer(inv -> inv.getArgument(0));

        TaskQuestion q1 = TaskQuestion.builder().id(UUID.randomUUID()).task(task).questionOrder(1).difficulty(1).correctAnswer("A").build();
        TaskQuestion q2 = TaskQuestion.builder().id(UUID.randomUUID()).task(task).questionOrder(2).difficulty(2).correctAnswer("B").build();
        TaskQuestion q3 = TaskQuestion.builder().id(UUID.randomUUID()).task(task).questionOrder(3).difficulty(3).correctAnswer("C").build();
        TaskQuestion q4 = TaskQuestion.builder().id(UUID.randomUUID()).task(task).questionOrder(4).difficulty(4).correctAnswer("D").build();
        when(taskQuestionRepository.findByTaskIdOrderByQuestionOrder(task.getId())).thenReturn(List.of(q1, q2, q3, q4));

        SessionState started = sessionService.startSession(assignment.getId(), student);
        assertEquals(SessionStatus.ABANDONED, stale.getStatus());
        assertEquals(4, started.getTotalQuestions());

        // When difficulty=4 exact list is already answered, pick closest unanswered tier (3 before 1)
        sessionState.setCurrentDifficulty(4);
        sessionState.setAnswersJson("[{\"questionId\":\"" + q4.getId() + "\"}]");
        when(sessionStateRepository.findById(sessionState.getId())).thenReturn(Optional.of(sessionState));
        when(taskQuestionRepository.findByTaskIdAndDifficulty(task.getId(), 4)).thenReturn(List.of(q4));
        QuestionResponse nextClosest = sessionService.getNextQuestion(sessionState.getId(), student);
        assertEquals(q3.getId(), nextClosest.getId());

        // When all questions are already answered, fall back cleanly to first question
        sessionState.setAnswersJson(
            "[{\"questionId\":\"" + q1.getId() + "\"},{\"questionId\":\"" + q2.getId() + "\"},"
                + "{\"questionId\":\"" + q3.getId() + "\"},{\"questionId\":\"" + q4.getId() + "\"}]"
        );
        QuestionResponse exhausted = sessionService.getNextQuestion(sessionState.getId(), student);
        assertEquals(q1.getId(), exhausted.getId());

        // Smaller pool (4 questions) completes cleanly on 4th answer instead of repeating to 10
        sessionState.setCurrentQuestionIndex(3);
        sessionState.setAnswersJson("[]");
        when(taskQuestionRepository.findById(q3.getId())).thenReturn(Optional.of(q3));
        AnswerFeedbackResponse poolComplete = sessionService.submitAnswer(
            sessionState.getId(),
            AnswerRequest.builder().questionId(q3.getId()).answer("C").build(),
            student
        );
        assertTrue(poolComplete.isCompleted());
        assertEquals(4, poolComplete.getTotalQuestions());

        // abandonSession transitions IN_PROGRESS -> ABANDONED and leaves COMPLETED intact
        SessionState inProg = SessionState.builder()
            .id(UUID.randomUUID())
            .assignment(assignment)
            .student(student)
            .status(SessionStatus.IN_PROGRESS)
            .build();
        when(sessionStateRepository.findById(inProg.getId())).thenReturn(Optional.of(inProg));
        SessionState abandoned = sessionService.abandonSession(inProg.getId(), student);
        assertEquals(SessionStatus.ABANDONED, abandoned.getStatus());
        assertEquals(4, abandoned.getTotalQuestions());
        SessionState alreadyDone = sessionService.abandonSession(sessionState.getId(), student);
        assertEquals(SessionStatus.COMPLETED, alreadyDone.getStatus());
    }
}

