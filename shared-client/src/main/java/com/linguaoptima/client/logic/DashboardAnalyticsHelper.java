/**
 * @file DashboardAnalyticsHelper.java
 * @brief Shared student and educator analytics aggregation helpers across Desktop Swing and Android Kotlin.
 */
package com.linguaoptima.client.logic;

import com.linguaoptima.client.dto.EducatorModels.GroupSummary;
import com.linguaoptima.client.dto.EducatorModels.ProgressEntry;
import com.linguaoptima.client.dto.SubmissionModels.SubmissionResult;
import com.linguaoptima.client.dto.TaskModels.TaskItem;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * @brief Computes student dashboard KPIs, weak topic recommendations, and cohort summaries consistently.
 */
public final class DashboardAnalyticsHelper {
    private DashboardAnalyticsHelper() {
    }

    /** @brief Aggregated summary snapshot displayed on Student Dashboard headers. */
    public static final class StudentSummary {
        public final int pendingCount;
        public final int gradedCount;
        public final int weakTopicsCount;
        public final int overallMasteryPercent;
        public final ProgressEntry focusGap;
        public final boolean levelUpReady;

        /**
         * @brief Constructs an immutable StudentSummary snapshot.
         * @param pendingCount Pending/in-progress task count.
         * @param gradedCount Completed/graded task count.
         * @param weakTopicsCount Topics below 60% mastery.
         * @param overallMasteryPercent Average mastery across tracked topics (0-100).
         * @param focusGap Weakest topic needing immediate review (nullable).
         * @param levelUpReady True if >= 80% of topics meet >= 85% mastery threshold.
         */
        public StudentSummary(
            int pendingCount,
            int gradedCount,
            int weakTopicsCount,
            int overallMasteryPercent,
            ProgressEntry focusGap,
            boolean levelUpReady
        ) {
            this.pendingCount = pendingCount;
            this.gradedCount = gradedCount;
            this.weakTopicsCount = weakTopicsCount;
            this.overallMasteryPercent = overallMasteryPercent;
            this.focusGap = focusGap;
            this.levelUpReady = levelUpReady;
        }
    }

    /** @brief Aggregated educator overview across cohorts and pending review submissions. */
    public static final class EducatorSummary {
        public final int groupCount;
        public final int totalStudents;
        public final int totalSubmissions;
        public final int avgScorePercent;

        /**
         * @brief Constructs an immutable EducatorSummary snapshot.
         * @param groupCount Active cohort count.
         * @param totalStudents Total enrolled students across cohorts.
         * @param totalSubmissions Total submissions received from cohorts.
         * @param avgScorePercent Mean submission percentage (0-100).
         */
        public EducatorSummary(int groupCount, int totalStudents, int totalSubmissions, int avgScorePercent) {
            this.groupCount = groupCount;
            this.totalStudents = totalStudents;
            this.totalSubmissions = totalSubmissions;
            this.avgScorePercent = avgScorePercent;
        }
    }

    /**
     * @brief Aggregates student task statuses and grammar mastery progress into dashboard metrics.
     *
     * @param tasks Student task list (nullable).
     * @param progress Topic mastery records (nullable).
     * @return Computed StudentSummary snapshot.
     */
    public static StudentSummary summarizeStudent(List<TaskItem> tasks, List<ProgressEntry> progress) {
        int pending = 0;
        int graded = 0;
        if (tasks != null) {
            for (TaskItem task : tasks) {
                if ("GRADED".equalsIgnoreCase(task.assignmentStatus)) {
                    graded++;
                } else {
                    pending++;
                }
            }
        }

        if (progress == null || progress.isEmpty()) {
            return new StudentSummary(pending, graded, 0, 0, null, false);
        }

        double sum = 0.0;
        int weakBelow60 = 0;
        int mastered85 = 0;
        List<ProgressEntry> sorted = new ArrayList<>(progress);
        sorted.sort(Comparator.comparingDouble(p -> normalizeScore(p.masteryScore)));

        for (ProgressEntry entry : sorted) {
            double pct = normalizeScore(entry.masteryScore);
            sum += pct;
            if (pct < 60.0) {
                weakBelow60++;
            }
            if (pct >= 85.0) {
                mastered85++;
            }
        }

        int overallPct = clampPercent((int) Math.round(sum / sorted.size()));
        ProgressEntry weakest = normalizeScore(sorted.get(0).masteryScore) < 85.0 ? sorted.get(0) : null;
        boolean levelUp = sorted.size() >= 3 && (mastered85 * 100.0 / sorted.size()) >= 80.0;
        return new StudentSummary(pending, graded, weakBelow60, overallPct, weakest, levelUp);
    }

    /**
     * @brief Summarizes educator cohorts and student submissions into Teacher Dashboard cards.
     *
     * @param groups Educator cohorts (nullable).
     * @param submissions Student submissions (nullable).
     * @return Computed EducatorSummary snapshot.
     */
    public static EducatorSummary summarizeEducator(List<GroupSummary> groups, List<SubmissionResult> submissions) {
        int groupCount = groups != null ? groups.size() : 0;
        int totalStudents = 0;
        if (groups != null) {
            for (GroupSummary g : groups) {
                totalStudents += Math.max(0, g.studentCount);
            }
        }
        int totalSubs = submissions != null ? submissions.size() : 0;
        double sum = 0.0;
        int scoredCount = 0;
        if (submissions != null) {
            for (SubmissionResult sub : submissions) {
                Double val = sub.effectiveScore != null ? sub.effectiveScore : sub.score;
                if (val != null) {
                    sum += val;
                    scoredCount++;
                }
            }
        }
        int avg = scoredCount > 0 ? clampPercent((int) Math.round(sum / scoredCount)) : 0;
        return new EducatorSummary(groupCount, totalStudents, totalSubs, avg);
    }

    /**
     * @brief Converts either 0.0-1.0 fraction or 0-100 scale masteryScore cleanly into a 0-100 percentage.
     * @param rawScore Backend masteryScore value.
     * @return Clamped 0.0-100.0 percentage.
     */
    public static double normalizeScore(double rawScore) {
        double pct = rawScore <= 1.0 && rawScore >= 0.0 ? rawScore * 100.0 : rawScore;
        return Math.max(0.0, Math.min(100.0, pct));
    }

    /**
     * @brief Clamps an integer progress percentage cleanly between 0 and 100.
     * @param raw Input integer.
     * @return Clamped 0..100 integer.
     */
    public static int clampPercent(int raw) {
        return Math.max(0, Math.min(100, raw));
    }
}
