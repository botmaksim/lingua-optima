/**
 * @file EducatorModels.java
 * @brief Shared DTOs for cohorts, invitations, progress analytics, notifications, subscriptions, BYOK keys, and reports.
 */
package com.linguaoptima.client.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.linguaoptima.client.dto.AuthModels.UserProfile;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.NotificationType;
import com.linguaoptima.client.model.enums.ClientEnums.SubscriptionTier;
import com.linguaoptima.client.model.enums.ClientEnums.TaskType;

import java.util.ArrayList;
import java.util.List;

/**
 * @brief Container class holding educator cohorts, analytics, notifications, billing, and API key DTOs.
 */
public final class EducatorModels {
    private EducatorModels() {
    }

    /** @brief Study group cohort representation returned by /api/groups. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GroupSummary {
        public String id;
        public String name;
        public int studentCount;
        public Double avgScore;
        public String createdAt;
        public List<UserProfile> students = new ArrayList<>();
        public List<UserProfile> pendingStudents = new ArrayList<>();
        @JsonProperty("locked")
        @JsonAlias("isLocked")
        public boolean isLocked;
    }

    /** @brief Pending cohort invitation for a student. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GroupInvitation {
        public String id;
        public String groupId;
        public String groupName;
        public String teacherName;
        public String teacherEmail;
        public String createdAt;
    }

    /** @brief Task summary deployed to a cohort group. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GroupTaskSummary {
        public String taskId;
        public TaskType type;
        public CefrLevel cefrLevel;
        public String grammarTopic;
        public String domain;
        public Integer totalPoints;
        public String dueDate;
        public Integer maxAttempts;
        public int assignedStudentCount;
        public int completedStudentCount;
        public Double avgScore;
        public String createdAt;
    }

    /** @brief Request payload to create a cohort group. */
    public static class CreateGroupPayload {
        public String name;

        /** @brief Default constructor for serialization. */
        public CreateGroupPayload() {
        }

        /**
         * @brief Constructs a create-group payload.
         * @param name Cohort title.
         */
        public CreateGroupPayload(String name) {
            this.name = name;
        }
    }

    /** @brief Request payload to enroll a student by email. */
    public static class AddStudentPayload {
        public String email;

        /** @brief Default constructor for serialization. */
        public AddStudentPayload() {
        }

        /**
         * @brief Constructs an add-student payload.
         * @param email Student account email.
         */
        public AddStudentPayload(String email) {
            this.email = email;
        }
    }

    /** @brief Request payload for cohort-to-cohort task transfer. */
    public static class TransferTaskPayload {
        public String targetGroupId;
        public boolean keepInSource = true;
        public String dueDate;
        public Integer maxAttempts = 1;
    }

    /** @brief Privacy-scoped cohort leaderboard row. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class LeaderboardEntry {
        public int rank;
        public String studentId;
        public String displayAlias;
        public double weeklyScore;
        public int completedTasks;
        public int totalTasks;
        public int completionRate;
        public double averageScore;
        public String fullName;
        public CefrLevel cefrLevel;
        public int streakCount;
    }

    /** @brief Student grammar topic mastery record from /api/progress. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ProgressEntry {
        public String id;
        public String grammarTopic;
        public int totalAttempts;
        public int errorCount;
        public double masteryScore;
        public String updatedAt;
    }

    /** @brief Real-time or persisted user notification item. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class NotificationItem {
        public String id;
        public String message;
        public NotificationType type;
        public String referenceId;
        @JsonProperty("isRead")
        @JsonAlias("read")
        public boolean isRead;
        public String createdAt;
    }

    /** @brief User subscription status and remaining quota info. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class SubscriptionInfo {
        public SubscriptionTier tier;
        public String expiresAt;
        public Integer evaluationsRemaining;
        public Integer ocrRemaining;
        public boolean unlimited;
    }

    /** @brief Weekly usage metrics returned by GET /api/subscriptions/usage. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class UsageInfo {
        public int weekEvaluations;
        public int weekOcrUploads;
        public long weekTokensUsed;
        public Long tokenLimit;
        public Long tokensRemaining;
        public Integer evaluationLimit;
        public Integer ocrLimit;
        public Integer evaluationsRemaining;
        public Integer ocrRemaining;
        public String weekResetAt;
    }

    /** @brief Upgrade payload for POST /api/subscriptions/upgrade. */
    public static class UpgradePayload {
        public SubscriptionTier targetTier;
        public String paymentToken = "demo-card-token";
    }

    /** @brief Result returned by billing stub upgrade endpoint. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PaymentResult {
        public boolean success;
        public String transactionId;
        public String errorCode;
        public String errorMessage;
    }

    /** @brief Masked BYOK provider API key record returned by /api/api-keys. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ApiKeyEntry {
        public String id;
        public AIProvider provider;
        public String modelName;
        public String createdAt;
    }

    /** @brief Request payload to register a BYOK key on the backend. */
    public static class CreateApiKeyPayload {
        public AIProvider provider;
        public String rawKey;
        public String modelName;
    }

    /** @brief Student summary row inside GroupReport. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class StudentSummary {
        public String studentId;
        public String studentName;
        public String email;
        public String cefrLevel;
        public int completedTasks;
        public int totalTasks;
        public Double averageScore;
        public int submissionCount;
        public String joinedDate;
    }

    /** @brief Per-student result row within a HomeworkReport. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class StudentHomeworkResult {
        public String studentId;
        public String studentName;
        public String email;
        public String submissionId;
        public String status;
        public Double score;
        public Integer totalPoints;
        public Double percentage;
        public Double overrideScore;
        @JsonProperty("isLate")
        @JsonAlias("late")
        public Boolean isLate;
        public int attemptsUsed;
        public Integer maxAttempts;
        public String submittedAt;
        public String teacherComment;
        public String aiFeedback;
    }

    /** @brief Homework breakdown section inside a GroupReport preview. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class HomeworkReport {
        public String taskId;
        public String grammarTopic;
        public TaskType taskType;
        public CefrLevel cefrLevel;
        public Integer totalPoints;
        public String dueDate;
        public String assignedAt;
        public List<StudentHomeworkResult> studentResults = new ArrayList<>();
    }

    /** @brief Comprehensive cohort report preview from GET /api/export/group/{id}/preview. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GroupReport {
        public String groupId;
        public String groupName;
        public String teacherName;
        public String generatedAt;
        public int activeStudentCount;
        public int assignedHomeworkCount;
        public int totalSubmissionsCount;
        public Double groupAverageScore;
        public String fromDate;
        public String toDate;
        public String periodLabel;
        public List<StudentSummary> studentSummaries = new ArrayList<>();
        public List<HomeworkReport> homeworkReports = new ArrayList<>();
    }
}
