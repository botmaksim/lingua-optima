/**
 * @file ClientEnums.java
 * @brief Core shared domain enums matching the Lingua Optima REST API contracts.
 */
package com.linguaoptima.client.model.enums;

/**
 * @brief Container file providing core REST contract enumerations for shared desktop and mobile clients.
 */
public final class ClientEnums {
    private ClientEnums() {
    }

    /** @brief User authorization role within the platform. */
    public enum Role {
        STUDENT,
        TEACHER,
        ADMIN
    }

    /** @brief Supported pedagogical task formats for AI generation and evaluation. */
    public enum TaskType {
        MCQ("Multiple Choice"),
        GAP_FILL("Gap Fill"),
        OPEN_BRACKETS("Open Brackets"),
        REWRITE("Sentence Rewrite"),
        ESSAY("Essay Writing"),
        SHORT_ANSWER("Short Answer"),
        READING("Reading Comprehension"),
        SPEAKING("Speaking Practice");

        private final String displayLabel;

        TaskType(String displayLabel) {
            this.displayLabel = displayLabel;
        }

        /**
         * @brief Returns human-readable format title.
         * @return Task format display label.
         */
        public String getDisplayLabel() {
            return displayLabel;
        }

        /**
         * @brief Indicates whether this task type expects discrete interactive question items.
         * @return True for question-based tasks rather than free-form essay or speaking modes.
         */
        public boolean isQuestionDriven() {
            return this != ESSAY && this != SPEAKING;
        }
    }

    /** @brief Difficulty levels used for exercise tuning and CAT sessions. */
    public enum DifficultyLevel {
        EASY(1),
        MEDIUM(2),
        HARD(3),
        EXPERT(4);

        private final int level;

        DifficultyLevel(int level) {
            this.level = level;
        }

        /**
         * @brief Returns numeric difficulty value (1-4).
         * @return Integer difficulty tier.
         */
        public int getLevel() {
            return level;
        }

        /**
         * @brief Resolves a DifficultyLevel constant from its numeric level.
         * @param level Numeric level (1-4).
         * @return Matching DifficultyLevel constant, defaulting to MEDIUM.
         */
        public static DifficultyLevel fromLevel(int level) {
            for (DifficultyLevel value : values()) {
                if (value.level == level) {
                    return value;
                }
            }
            return MEDIUM;
        }
    }

    /** @brief Lifecycle status values for a student task assignment. */
    public enum AssignmentStatus {
        PENDING,
        IN_PROGRESS,
        SUBMITTED,
        GRADED
    }

    /** @brief Medium types for student homework submissions. */
    public enum SubmissionType {
        TEXT,
        IMAGE
    }

    /** @brief Platform subscription tiers. */
    public enum SubscriptionTier {
        FREE,
        PREMIUM,
        EDUCATOR
    }

    /** @brief Categories of real-time and persisted user notifications. */
    public enum NotificationType {
        TASK,
        GRADE,
        SYSTEM,
        CONTEXTUAL,
        STREAK,
        LEVEL_UP,
        GROUP_INVITATION
    }

    /** @brief Execution status of a Computerized Adaptive Testing (CAT) session. */
    public enum SessionStatus {
        IN_PROGRESS,
        COMPLETED,
        ABANDONED
    }

    /** @brief Curriculum attachment material discriminator. */
    public enum CurriculumFileType {
        RULE,
        VOCABULARY
    }

    /** @brief Enrollment status values for cohort membership invitations. */
    public enum EnrollmentStatus {
        PENDING,
        ACCEPTED,
        DECLINED
    }

    /** @brief Speaking practice modality (passage reading vs communicative role-play). */
    public enum SpeakingMode {
        TEXT,
        SITUATION
    }
}
