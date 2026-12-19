/**
 * @file SubmissionModels.java
 * @brief Shared DTOs for submissions, itemized evaluations, teacher overrides, and adaptive CAT sessions.
 */
package com.linguaoptima.client.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.linguaoptima.client.model.enums.ClientEnums.SessionStatus;
import com.linguaoptima.client.model.enums.ClientEnums.SubmissionType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @brief Container class holding submission, evaluation diagnostic, and adaptive testing DTOs.
 */
public final class SubmissionModels {
    private SubmissionModels() {
    }

    /** @brief Payload for POST /api/submissions/text. */
    public static class TextSubmissionPayload {
        public String assignmentId;
        public String taskId;
        public String text;
        public String type;

        /** @brief Default constructor for serialization. */
        public TextSubmissionPayload() {
        }

        /**
         * @brief Constructs a text submission request payload.
         * @param assignmentId Optional assignment UUID.
         * @param taskId Optional task UUID.
         * @param text Formatted answers, essay text, or speaking transcript.
         * @param type Modality string such as GRAMMAR, ESSAY, READING, or SPEAKING.
         */
        public TextSubmissionPayload(String assignmentId, String taskId, String text, String type) {
            this.assignmentId = assignmentId;
            this.taskId = taskId;
            this.text = text;
            this.type = type;
        }
    }

    /** @brief Evaluated item inside a completed submission report. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SubmissionItem {
        public int questionNumber;
        public String sentence;
        public String studentAnswer;
        public String correctAnswer;
        @JsonProperty("isCorrect")
        @JsonAlias("correct")
        public boolean isCorrect;
        @JsonProperty("isSkipped")
        @JsonAlias("skipped")
        public boolean isSkipped;
        public String explanation;
        public String grammarRule;
        public Integer points;
        public List<String> options = new ArrayList<>();
    }

    /** @brief Sentence-level rewrite suggestion inside an essay or writing submission. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SentenceCorrection {
        public String original;
        public String corrected;
        public String explanation;
        public String grammarRule;
    }

    /** @brief Synthesized diagnostic strengths, weaknesses, and recommendations. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AiAnalysis {
        public String summary;
        public List<String> weaknesses = new ArrayList<>();
        public List<String> strengths = new ArrayList<>();
        public String recommendations;
        public List<String> suggestedTopics = new ArrayList<>();
        public Integer attemptedCount;
        public Integer correctCount;
        public Integer totalQuestions;
        public Integer skippedCount;
        public Double attemptAccuracy;
    }

    /** @brief Evaluated student submission returned by submission endpoints. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SubmissionResult {
        public String id;
        public String assignmentId;
        public String studentId;
        public String studentName;
        public String studentEmail;
        public SubmissionType submissionType;
        public String originalText;
        public Double score;
        public Double effectiveScore;
        public String feedback;
        public Map<String, Object> rubric;
        public Double overrideScore;
        public String teacherComment;
        public String providerUsed;
        @JsonProperty("isLate")
        @JsonAlias("late")
        public Boolean isLate;
        public String submittedAt;
        public String taskId;
        public String taskType;
        public String taskContent;
        public String grammarTopic;
        public String cefrLevel;
        public Integer totalPoints;
        public List<SubmissionItem> items = new ArrayList<>();
        public List<SentenceCorrection> corrections = new ArrayList<>();
        public AiAnalysis aiAnalysis;
    }

    /** @brief Teacher grade override payload sent to POST/PUT /api/submissions/{id}/override. */
    public static class OverridePayload {
        public Double overrideScore;
        public String teacherComment;
        public String feedback;
        public String originalText;
        public List<SentenceCorrection> corrections;
        public List<SubmissionItem> items;
    }

    /** @brief Active Computerized Adaptive Testing (CAT) session state. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AdaptiveSession {
        public String id;
        public String assignmentId;
        public int currentQuestionIndex;
        public int currentDifficulty;
        public Integer totalQuestions;
        public String answersJson;
        public SessionStatus status;
        public String startedAt;
        public String lastActiveAt;
    }

    /** @brief Request payload submitted to POST /api/sessions/{id}/answer. */
    public static class AnswerRequestPayload {
        public String questionId;
        public String answer;

        /** @brief Default constructor for serialization. */
        public AnswerRequestPayload() {
        }

        /**
         * @brief Constructs an adaptive question answer request.
         * @param questionId Question UUID.
         * @param answer Selected or typed answer string.
         */
        public AnswerRequestPayload(String questionId, String answer) {
            this.questionId = questionId;
            this.answer = answer;
        }
    }

    /** @brief Immediate adaptive evaluation response from POST /api/sessions/{id}/answer. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AnswerFeedback {
        public boolean correct;
        public String correctAnswer;
        public String explanation;
        public int newDifficulty;
        public int currentQuestionIndex;
        public Integer totalQuestions;
        public boolean completed;
        public Double masteryScore;
    }
}
