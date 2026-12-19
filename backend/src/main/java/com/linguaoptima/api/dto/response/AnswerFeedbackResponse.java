/**
 * @file AnswerFeedbackResponse.java
 * @brief Response DTO containing immediate feedback and updated CAT difficulty after an answer.
 */
package com.linguaoptima.api.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @brief Response DTO containing immediate feedback and updated CAT difficulty after an answer.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AnswerFeedbackResponse {

    private boolean correct;
    private String correctAnswer;
    private String explanation;
    private int newDifficulty;
    private int currentQuestionIndex;
    /** @brief Total question count targeted for this CAT session (up to 10). */
    @Builder.Default
    private int totalQuestions = 10;
    private boolean completed;
    private Double masteryScore;
}
