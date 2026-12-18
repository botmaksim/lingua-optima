/**
 * @file TaskSolverEngine.java
 * @brief Shared interactive exercise runner enforcing anti-cheating redaction and consistent submission formatting.
 */
package com.linguaoptima.client.logic;

import com.linguaoptima.client.dto.SubmissionModels.TextSubmissionPayload;
import com.linguaoptima.client.dto.TaskModels.QuestionItem;
import com.linguaoptima.client.dto.TaskModels.TaskItem;
import com.linguaoptima.client.logic.PhoneticAlignmentEngine.PronunciationReport;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * @brief Platform-independent state engine powering Task solving screens in Java Swing and Android Kotlin.
 */
public class TaskSolverEngine {
    private final TaskItem task;
    private final Map<String, String> answers = new HashMap<>();
    private final Map<String, String> tfCorrections = new HashMap<>();
    private final Set<String> lockedInstantFeedbackIds = new HashSet<>();
    private boolean instantFeedbackEnabled;
    private int currentIndex;

    /**
     * @brief Initializes a solver engine bound to a loaded TaskItem.
     * @param task Target pedagogical task (must not be null).
     */
    public TaskSolverEngine(TaskItem task) {
        if (task == null) {
            throw new IllegalArgumentException("task must not be null");
        }
        this.task = task;
    }

    /**
     * @brief Returns wrapped task metadata and questions.
     * @return Bound TaskItem.
     */
    public TaskItem getTask() {
        return task;
    }

    /**
     * @brief Returns immutable list of ordered questions (empty list if essay/speaking without questions).
     * @return Question list.
     */
    public List<QuestionItem> getQuestions() {
        return task.questions != null ? Collections.unmodifiableList(task.questions) : Collections.emptyList();
    }

    /**
     * @brief Returns true when task is teacher-assigned homework, locking instant hints and answer keys.
     * @return True if assigned by an educator.
     */
    public boolean isTeacherHomework() {
        return Boolean.TRUE.equals(task.isTeacherTask);
    }

    /**
     * @brief Enables or disables self-practice instant feedback (blocked cleanly for teacher homework).
     * @param enabled Desired toggle state.
     * @return Resulting enabled state.
     */
    public boolean setInstantFeedbackEnabled(boolean enabled) {
        if (isTeacherHomework()) {
            this.instantFeedbackEnabled = false;
            return false;
        }
        this.instantFeedbackEnabled = enabled;
        return this.instantFeedbackEnabled;
    }

    /**
     * @brief Checks whether instant feedback mode is active.
     * @return True if active in self-practice.
     */
    public boolean isInstantFeedbackEnabled() {
        return !isTeacherHomework() && instantFeedbackEnabled;
    }

    /**
     * @brief Checks whether sentence/rule explanations are permitted before final submission.
     * @return False on teacher homework to preserve academic integrity.
     */
    public boolean canUseExplainHints() {
        return !isTeacherHomework();
    }

    /**
     * @brief Returns zero-based card step index.
     * @return Current question index.
     */
    public int getCurrentIndex() {
        return currentIndex;
    }

    /**
     * @brief Navigates safely to a specific question index clamped within bounds.
     * @param index Target question index.
     */
    public void goToQuestion(int index) {
        List<QuestionItem> list = getQuestions();
        if (list.isEmpty()) {
            this.currentIndex = 0;
            return;
        }
        this.currentIndex = Math.max(0, Math.min(index, list.size() - 1));
    }

    /** @brief Advances to next question card if available. */
    public void nextQuestion() {
        goToQuestion(currentIndex + 1);
    }

    /** @brief Moves back to previous question card if available. */
    public void previousQuestion() {
        goToQuestion(currentIndex - 1);
    }

    /**
     * @brief Records student answer; locks selection when instant feedback mode is active and options exist.
     * @param questionId Target question ID.
     * @param answer Selected option or typed answer text.
     */
    public void setAnswer(String questionId, String answer) {
        if (questionId == null) {
            return;
        }
        if (isInstantFeedbackEnabled() && lockedInstantFeedbackIds.contains(questionId)) {
            return;
        }
        if (answer == null || answer.isBlank()) {
            answers.remove(questionId);
        } else {
            answers.put(questionId, answer);
            if (isInstantFeedbackEnabled()) {
                lockedInstantFeedbackIds.add(questionId);
            }
        }
    }

    /**
     * @brief Returns recorded answer text for a question ID.
     * @param questionId Question identifier.
     * @return Answer string or empty string if unattempted.
     */
    public String getAnswer(String questionId) {
        return answers.getOrDefault(questionId, "");
    }

    /**
     * @brief Stores optional True/False justification correction text when False is selected.
     * @param questionId Question identifier.
     * @param correction Justification text.
     */
    public void setTrueFalseCorrection(String questionId, String correction) {
        if (questionId == null) {
            return;
        }
        if (correction == null || correction.isBlank()) {
            tfCorrections.remove(questionId);
        } else {
            tfCorrections.put(questionId, correction.trim());
        }
    }

    /**
     * @brief Retrieves recorded True/False justification text.
     * @param questionId Question identifier.
     * @return Justification string or empty string.
     */
    public String getTrueFalseCorrection(String questionId) {
        return tfCorrections.getOrDefault(questionId, "");
    }

    /**
     * @brief Checks whether a question answer is locked due to instant feedback validation.
     * @param questionId Question identifier.
     * @return True if locked against retry guessing.
     */
    public boolean isQuestionLocked(String questionId) {
        return isInstantFeedbackEnabled() && lockedInstantFeedbackIds.contains(questionId);
    }

    /**
     * @brief Evaluates whether the selected answer matches expected answer case-insensitively in self-practice.
     * @param question Target question.
     * @return True if answered and matching expected answer.
     */
    public boolean isSelectionCorrect(QuestionItem question) {
        if (question == null || question.correctAnswer == null) {
            return false;
        }
        String given = getAnswer(question.id).trim();
        return !given.isEmpty() && given.equalsIgnoreCase(question.correctAnswer.trim());
    }

    /**
     * @brief Counts how many questions have a non-blank student answer.
     * @return Answered question count.
     */
    public int getAnsweredCount() {
        int count = 0;
        for (QuestionItem q : getQuestions()) {
            if (!getAnswer(q.id).trim().isEmpty()) {
                count++;
            }
        }
        return count;
    }

    /**
     * @brief Counts unanswered questions remaining in the exercise.
     * @return Unanswered question count.
     */
    public int getUnansweredCount() {
        return Math.max(0, getQuestions().size() - getAnsweredCount());
    }

    /**
     * @brief Formats answers into the exact backend submission contract used by Web TaskView.tsx.
     * @return TextSubmissionPayload targeting /api/submissions/text.
     */
    public TextSubmissionPayload buildGrammarSubmissionPayload() {
        List<QuestionItem> list = getQuestions();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            QuestionItem q = list.get(i);
            String raw = getAnswer(q.id).trim();
            String corr = getTrueFalseCorrection(q.id);
            if ("false".equalsIgnoreCase(raw) && !corr.isEmpty()) {
                sb.append("Q").append(i + 1).append(": False | Correction: ").append(corr);
            } else {
                sb.append("Q").append(i + 1).append(": ").append(raw.isEmpty() ? "No answer" : raw);
            }
        }
        return new TextSubmissionPayload(task.assignmentId, task.id, sb.toString(), "GRAMMAR");
    }

    /**
     * @brief Builds an evaluated speaking submission payload from transcript and PhoneticAlignmentEngine metrics.
     * @param report Computed PronunciationReport.
     * @return TextSubmissionPayload ready for POST /api/submissions/text.
     */
    public TextSubmissionPayload buildSpeakingSubmissionPayload(PronunciationReport report) {
        String mode = task.speakingMode != null && !task.speakingMode.isBlank() ? task.speakingMode : "TEXT";
        String refPassage = task.content != null && !task.content.isBlank()
            ? task.content
            : (getQuestions().isEmpty() ? "" : getQuestions().get(0).questionText);

        String formatted = String.join("\n\n",
            "Task Mode: " + mode,
            "Pronunciation Accuracy: " + report.accuracyScore + "%",
            "Overall Speaking Score: " + report.overallScore + "%",
            "Speech Rate: " + report.wpm + " WPM (Pacing Score: " + report.pacingScore + "%)",
            "Speaking Duration: " + report.durationSeconds + "s",
            "Pacing Diagnostics: " + report.pacingFeedback,
            "Spoken Transcript: " + report.transcript,
            "Reference Passage: " + refPassage
        );
        return new TextSubmissionPayload(task.assignmentId, task.id, formatted, "SPEAKING");
    }
}
