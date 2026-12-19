/**
 * @file SessionService.java
 * @brief Manages interactive Computerized Adaptive Testing (CAT) sessions for students.
 */
package com.linguaoptima.api.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linguaoptima.api.domain.*;
import com.linguaoptima.api.domain.enums.AssignmentStatus;
import com.linguaoptima.api.domain.enums.SessionStatus;
import com.linguaoptima.api.domain.enums.SubmissionType;
import com.linguaoptima.api.domain.enums.TaskType;
import com.linguaoptima.api.dto.request.AnswerRequest;
import com.linguaoptima.api.dto.response.AnswerFeedbackResponse;
import com.linguaoptima.api.dto.response.QuestionResponse;
import com.linguaoptima.api.dto.response.SubmissionResultResponse;
import com.linguaoptima.api.exception.ForbiddenException;
import com.linguaoptima.api.exception.ResourceNotFoundException;
import com.linguaoptima.api.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * @brief Manages interactive Computerized Adaptive Testing (CAT) sessions for students.
 *
 * Implements Item Response Theory / CAT logic where question difficulty dynamically adjusts
 * between levels 1 and 4 based on student performance, tracking answers and computing
 * weighted mastery upon completion.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SessionService {

    private static final int MAX_CAT_QUESTIONS = 10;

    private final SessionStateRepository sessionStateRepository;
    private final TaskAssignmentRepository taskAssignmentRepository;
    private final TaskRepository taskRepository;
    private final TaskQuestionRepository taskQuestionRepository;
    private final SubmissionRepository submissionRepository;
    private final ProgressService progressService;
    private final GamificationService gamificationService;
    private final ObjectMapper objectMapper;
    /** @brief Optional reference to SubmissionService for rich diagnostic enrichment upon completion. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private SubmissionService submissionService;

    /**
     * @brief Initiates a new adaptive testing session for a student's task assignment or direct task.
     * @param assignmentOrTaskId Unique identifier of the task assignment or task.
     * @param student The student initiating the session.
     * @return Newly initialized SessionState entity.
     * @throws ResourceNotFoundException if assignment or task does not exist.
     * @throws ForbiddenException if assignment does not belong to the requesting student.
     */
    @Transactional
    public SessionState startSession(UUID assignmentOrTaskId, User student) {
        TaskAssignment assignment = taskAssignmentRepository.findById(assignmentOrTaskId)
            .orElseGet(() -> {
                Task task = taskRepository.findById(assignmentOrTaskId)
                    .orElseThrow(() -> new ResourceNotFoundException("Assignment not found: " + assignmentOrTaskId));
                return taskAssignmentRepository.findByStudentIdAndTaskId(student.getId(), task.getId())
                    .orElseGet(() -> taskAssignmentRepository.save(TaskAssignment.builder()
                        .student(student)
                        .task(task)
                        .assignedBy(task.getCreatedBy() != null ? task.getCreatedBy() : student)
                        .status(AssignmentStatus.PENDING)
                        .createdAt(LocalDateTime.now())
                        .build()));
            });

        if (!assignment.getStudent().getId().equals(student.getId())) {
            throw new ForbiddenException("Assignment does not belong to student.");
        }

        Task assignedTask = assignment.getTask();
        if (assignedTask != null && (assignedTask.getType() == TaskType.ESSAY || assignedTask.getType() == TaskType.SPEAKING)) {
            throw new IllegalArgumentException("Adaptive CAT supports question-based formats only (not ESSAY or SPEAKING).");
        }

        List<SessionState> staleSessions = sessionStateRepository.findAllByStudentIdAndStatus(
            student.getId(), SessionStatus.IN_PROGRESS);
        if (staleSessions != null && !staleSessions.isEmpty()) {
            LocalDateTime now = LocalDateTime.now();
            for (SessionState stale : staleSessions) {
                stale.setStatus(SessionStatus.ABANDONED);
                stale.setLastActiveAt(now);
            }
            sessionStateRepository.saveAll(staleSessions);
        }

        assignment.setStatus(AssignmentStatus.IN_PROGRESS);
        taskAssignmentRepository.save(assignment);

        SessionState state = SessionState.builder()
            .assignment(assignment)
            .student(student)
            .currentQuestionIndex(0)
            .currentDifficulty(2)
            .answersJson("[]")
            .status(SessionStatus.IN_PROGRESS)
            .startedAt(LocalDateTime.now())
            .lastActiveAt(LocalDateTime.now())
            .build();

        SessionState saved = sessionStateRepository.save(state);
        if (saved != null) {
            saved.setTotalQuestions(resolveTargetQuestionCount(extractTaskId(saved)));
        }
        return saved;
    }

    /**
     * @brief Retrieves the current active adaptive session for a student if one exists.
     * @param student The student whose active session is queried.
     * @return Optional containing the active SessionState, or empty if none.
     */
    @Transactional(readOnly = true)
    public Optional<SessionState> getActiveSession(User student) {
        Optional<SessionState> active = sessionStateRepository.findFirstByStudentIdAndStatusOrderByStartedAtDesc(
            student.getId(), SessionStatus.IN_PROGRESS);
        active.ifPresent(s -> s.setTotalQuestions(resolveTargetQuestionCount(extractTaskId(s))));
        return active;
    }

    /**
     * @brief Determines and returns the next adaptive question matched to current session difficulty.
     * @param sessionId Unique identifier of the adaptive session.
     * @param student The student requesting the question.
     * @return QuestionResponse DTO containing the question and available options.
     * @throws ResourceNotFoundException if session or questions cannot be found.
     */
    @Transactional(readOnly = true)
    public QuestionResponse getNextQuestion(UUID sessionId, User student) {
        SessionState session = getSessionAndVerify(sessionId, student);
        UUID taskId = session.getAssignment().getTask().getId();
        int targetDifficulty = session.getCurrentDifficulty();
        Set<UUID> answeredIds = extractAnsweredQuestionIds(session);

        List<TaskQuestion> matchingQuestions = taskQuestionRepository.findByTaskIdAndDifficulty(
            taskId, targetDifficulty);
        Optional<TaskQuestion> exactMatch = matchingQuestions.stream()
            .filter(q -> !answeredIds.contains(q.getId()))
            .findFirst();
        if (exactMatch.isPresent()) {
            return QuestionResponse.fromEntityWithoutAnswer(exactMatch.get());
        }

        List<TaskQuestion> allQuestions = taskQuestionRepository.findByTaskIdOrderByQuestionOrder(taskId);
        if (allQuestions.isEmpty() && matchingQuestions.isEmpty()) {
            throw new ResourceNotFoundException("No questions available for this task.");
        }

        TaskQuestion nextQ = allQuestions.stream()
            .filter(q -> !answeredIds.contains(q.getId()))
            .min(Comparator.comparingInt((TaskQuestion q) -> Math.abs(q.getDifficulty() - targetDifficulty))
                .thenComparingInt(TaskQuestion::getQuestionOrder))
            .orElseGet(() -> !allQuestions.isEmpty() ? allQuestions.get(0) : matchingQuestions.get(0));

        return QuestionResponse.fromEntityWithoutAnswer(nextQ);
    }

    /**
     * @brief Extracts the set of question UUIDs already recorded in the session's answer history.
     * @param session Adaptive session state entity.
     * @return Set of answered TaskQuestion UUIDs.
     */
    private Set<UUID> extractAnsweredQuestionIds(SessionState session) {
        List<Map<String, Object>> recordedAnswers = parseAnswers(session.getAnswersJson());
        Set<UUID> answeredIds = new HashSet<>();
        for (Map<String, Object> ans : recordedAnswers) {
            Object qid = ans.get("questionId");
            if (qid != null) {
                answeredIds.add(UUID.fromString(qid.toString()));
            }
        }
        return answeredIds;
    }

    /**
     * @brief Evaluates an answer submission, adjusts CAT difficulty level, updates progress, and records state.
     * @param sessionId Unique identifier of the active session.
     * @param request Student's submitted answer payload.
     * @param student Authenticated student answering the question.
     * @return AnswerFeedbackResponse DTO indicating correctness, next difficulty, and completion status.
     * @throws ResourceNotFoundException if session or question cannot be found.
     */
    @Transactional
    public AnswerFeedbackResponse submitAnswer(UUID sessionId, AnswerRequest request, User student) {
        SessionState session = getSessionAndVerify(sessionId, student);

        TaskQuestion question = taskQuestionRepository.findById(request.getQuestionId())
            .orElseThrow(() -> new ResourceNotFoundException("Question not found: " + request.getQuestionId()));

        String givenAnswer = request.getAnswer() != null ? request.getAnswer() : "";
        boolean isCorrect = question.getCorrectAnswer() != null
            && SubmissionService.matchesNormalizedAnswer(givenAnswer, question.getCorrectAnswer());

        int oldDiff = session.getCurrentDifficulty();
        int newDiff = isCorrect ? Math.min(oldDiff + 1, 4) : Math.max(oldDiff - 1, 1);
        session.setCurrentDifficulty(newDiff);
        session.setCurrentQuestionIndex(session.getCurrentQuestionIndex() + 1);
        session.setLastActiveAt(LocalDateTime.now());

        progressService.updateFromSubmission(student, question.getGrammarRule(), isCorrect);

        List<Map<String, Object>> answers = parseAnswers(session.getAnswersJson());
        Map<String, Object> ansMap = new HashMap<>();
        ansMap.put("questionId", question.getId().toString());
        ansMap.put("questionText", question.getQuestionText() != null ? question.getQuestionText() : "");
        ansMap.put("givenAnswer", givenAnswer);
        ansMap.put("correctAnswer", question.getCorrectAnswer());
        ansMap.put("isCorrect", isCorrect);
        ansMap.put("difficulty", oldDiff);
        String resolvedRule = (question.getGrammarRule() != null && !question.getGrammarRule().isBlank())
            ? question.getGrammarRule()
            : (question.getTask() != null && question.getTask().getGrammarTopic() != null ? question.getTask().getGrammarTopic() : "Adaptive grammar assessment");
        ansMap.put("grammarRule", resolvedRule);
        if (question.getOptionsJson() != null && !question.getOptionsJson().isBlank()) {
            ansMap.put("optionsJson", question.getOptionsJson());
        }
        answers.add(ansMap);
        session.setAnswersJson(writeAnswers(answers));

        UUID taskId = question.getTask() != null ? question.getTask().getId() : extractTaskId(session);
        int targetQuestions = resolveTargetQuestionCount(taskId);
        boolean completed = session.getCurrentQuestionIndex() >= targetQuestions;
        Double finalMastery = null;

        if (completed) {
            session.setStatus(SessionStatus.COMPLETED);
            finalMastery = completeSessionInternal(session, student, answers);
        }

        sessionStateRepository.save(session);

        return AnswerFeedbackResponse.builder()
            .correct(isCorrect)
            .correctAnswer(question.getCorrectAnswer())
            .explanation(isCorrect ? "Correct!" : "Incorrect. Correct answer is: " + question.getCorrectAnswer())
            .newDifficulty(newDiff)
            .currentQuestionIndex(session.getCurrentQuestionIndex())
            .totalQuestions(targetQuestions)
            .completed(completed)
            .masteryScore(finalMastery)
            .build();
    }

    /**
     * @brief Abandons an active adaptive session so the student is not locked into resuming it.
     * @param sessionId Unique identifier of the adaptive session.
     * @param student Authenticated student owning the session.
     * @return Updated SessionState marked ABANDONED (or COMPLETED if already finished).
     */
    @Transactional
    public SessionState abandonSession(UUID sessionId, User student) {
        SessionState session = getSessionAndVerify(sessionId, student);
        if (session.getStatus() == SessionStatus.IN_PROGRESS) {
            session.setStatus(SessionStatus.ABANDONED);
            session.setLastActiveAt(LocalDateTime.now());
            sessionStateRepository.save(session);
        }
        session.setTotalQuestions(resolveTargetQuestionCount(extractTaskId(session)));
        return session;
    }

    /**
     * @brief Resolves the target question count for a CAT session (up to MAX_CAT_QUESTIONS or distinct pool size).
     * @param taskId Task UUID associated with the session (nullable).
     * @return Positive question target count capped at 10.
     */
    private int resolveTargetQuestionCount(UUID taskId) {
        if (taskId == null) {
            return MAX_CAT_QUESTIONS;
        }
        int poolSize = taskQuestionRepository.findByTaskIdOrderByQuestionOrder(taskId).size();
        return poolSize > 0 ? Math.min(MAX_CAT_QUESTIONS, poolSize) : MAX_CAT_QUESTIONS;
    }

    /**
     * @brief Safely extracts the parent Task UUID from a SessionState assignment graph.
     * @param session Adaptive session state entity.
     * @return Task UUID or null when absent.
     */
    private UUID extractTaskId(SessionState session) {
        if (session == null || session.getAssignment() == null || session.getAssignment().getTask() == null) {
            return null;
        }
        return session.getAssignment().getTask().getId();
    }

    /**
     * @brief Concludes an active session manually, computing final score and saving submission record.
     * @param sessionId Unique identifier of the adaptive session.
     * @param student Authenticated student completing the session.
     * @return SubmissionResultResponse DTO reflecting the final graded result.
     */
    @Transactional
    public SubmissionResultResponse completeSession(UUID sessionId, User student) {
        SessionState session = getSessionAndVerify(sessionId, student);
        boolean alreadyCompleted = session.getStatus() == SessionStatus.COMPLETED;
        session.setStatus(SessionStatus.COMPLETED);
        session.setLastActiveAt(LocalDateTime.now());

        List<Map<String, Object>> answers = parseAnswers(session.getAnswersJson());
        double mastery = alreadyCompleted
            ? computeWeightedMastery(answers)
            : completeSessionInternal(session, student, answers);
        sessionStateRepository.save(session);

        Submission sub = submissionRepository.findByAssignmentId(session.getAssignment().getId()).stream()
            .max(Comparator.comparing(Submission::getSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder())))
            .orElseGet(() -> submissionRepository.save(Submission.builder()
                .assignment(session.getAssignment())
                .student(student)
                .submissionType(SubmissionType.TEXT)
                .studentText("Adaptive CAT Session Completed. Mastery: " + mastery)
                .aiScore(mastery * 100.0)
                .aiFeedback("Adaptive CAT evaluation completed.")
                .providerUsed("CAT_ALGORITHM")
                .submittedAt(LocalDateTime.now())
                .build()));

        SubmissionResultResponse response = SubmissionResultResponse.fromEntity(sub);
        if (submissionService != null) {
            submissionService.enrichSubmissionResult(response, sub, null);
        }
        return response;
    }

    /**
     * @brief Internal helper to compute difficulty-weighted mastery score from recorded answers.
     * @param answers Parsed list of all recorded answers in the session.
     * @return Rounded mastery score between 0.0 and 1.0.
     */
    private double computeWeightedMastery(List<Map<String, Object>> answers) {
        int correctDiffSum = 0;
        int totalDiffSum = 0;

        for (Map<String, Object> ans : answers) {
            int diff = ((Number) ans.getOrDefault("difficulty", 2)).intValue();
            totalDiffSum += diff;
            if (Boolean.TRUE.equals(ans.get("isCorrect"))) {
                correctDiffSum += diff;
            }
        }

        double score = totalDiffSum > 0 ? (double) correctDiffSum / totalDiffSum : 0.0;
        return Math.round(score * 100.0) / 100.0;
    }

    private double completeSessionInternal(SessionState session, User student, List<Map<String, Object>> answers) {
        double roundedScore = computeWeightedMastery(answers);

        TaskAssignment assignment = session.getAssignment();
        assignment.setStatus(AssignmentStatus.SUBMITTED);
        taskAssignmentRepository.save(assignment);

        Submission submission = Submission.builder()
            .assignment(assignment)
            .student(student)
            .submissionType(SubmissionType.TEXT)
            .studentText("CAT session with " + answers.size() + " questions answered.")
            .aiScore(roundedScore * 100.0)
            .aiFeedback("CAT Session completed. Accuracy weighted by difficulty: " + (roundedScore * 100.0) + "%")
            .providerUsed("CAT_ALGORITHM")
            .submittedAt(LocalDateTime.now())
            .build();
        submissionRepository.save(submission);

        gamificationService.onSubmissionCompleted(student);
        return roundedScore;
    }

    /**
     * @brief Validates session existence and verifies that it belongs to the authenticated student.
     * @param sessionId Unique identifier of the session.
     * @param student The student requesting session access.
     * @return Validated SessionState entity.
     * @throws ResourceNotFoundException if session is not found.
     * @throws ForbiddenException if session belongs to another user.
     */
    private SessionState getSessionAndVerify(UUID sessionId, User student) {
        SessionState session = sessionStateRepository.findById(sessionId)
            .orElseThrow(() -> new ResourceNotFoundException("Session not found: " + sessionId));
        if (!session.getStudent().getId().equals(student.getId())) {
            throw new ForbiddenException("Access denied to session.");
        }
        return session;
    }

    /**
     * @brief Deserializes session answers JSON string into structured answer maps.
     * @param json Serialized JSON array of answer maps.
     * @return List of answer maps.
     */
    private List<Map<String, Object>> parseAnswers(String json) {
        if (json == null || json.isBlank()) return new ArrayList<>();
        try {
            return objectMapper.readValue(json, new TypeReference<List<Map<String, Object>>>() {});
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /**
     * @brief Serializes a list of answer maps into JSON string.
     * @param answers List of answer maps to serialize.
     * @return JSON array string representation.
     */
    private String writeAnswers(List<Map<String, Object>> answers) {
        try {
            return objectMapper.writeValueAsString(answers);
        } catch (Exception e) {
            return "[]";
        }
    }
}
