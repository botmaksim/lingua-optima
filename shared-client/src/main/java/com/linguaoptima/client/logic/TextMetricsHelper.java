/**
 * @file TextMetricsHelper.java
 * @brief Shared text, validation, formatting, and reading metrics utilities across clients.
 */
package com.linguaoptima.client.logic;

import java.util.regex.Pattern;

/**
 * @brief Stateless text metrics and form validation helpers mirroring the web frontend utilities.
 */
public final class TextMetricsHelper {
    private static final Pattern EMAIL_PATTERN =
        Pattern.compile("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private TextMetricsHelper() {
    }

    /**
     * @brief Counts whitespace-delimited words in a string (matching frontend wordCount.ts).
     * @param text Input text.
     * @return Non-negative word count.
     */
    public static int countWords(String text) {
        if (text == null) {
            return 0;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return 0;
        }
        return trimmed.split("\\s+").length;
    }

    /**
     * @brief Truncates long labels safely appending an ellipsis when exceeding maxLength.
     * @param text Source string.
     * @param maxLength Maximum retained characters (>= 4 recommended).
     * @return Truncated string.
     */
    public static String truncate(String text, int maxLength) {
        if (text == null) {
            return "";
        }
        if (maxLength <= 0 || text.length() <= maxLength) {
            return text;
        }
        if (maxLength <= 3) {
            return text.substring(0, maxLength);
        }
        return text.substring(0, maxLength - 3) + "...";
    }

    /**
     * @brief Validates standard email syntax before registration or login submission.
     * @param email Candidate email string.
     * @return True if valid non-blank email format.
     */
    public static boolean isValidEmail(String email) {
        return email != null && EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    /**
     * @brief Validates password minimum complexity (at least 6 non-blank characters matching backend).
     * @param password Candidate password string.
     * @return Validation error string, or null when valid.
     */
    public static String validatePassword(String password) {
        if (password == null || password.isBlank()) {
            return "Password is required";
        }
        if (password.length() < 6) {
            return "Password must be at least 6 characters";
        }
        return null;
    }

    /**
     * @brief Resolves effective score percentage rounded to one decimal or integer display string.
     * @param score Primary AI score.
     * @param effectiveScore Effective score after optional override.
     * @return Formatted percentage text (e.g. 88%).
     */
    public static String formatScorePercent(Double score, Double effectiveScore) {
        double value = effectiveScore != null ? effectiveScore : (score != null ? score : 0.0);
        long rounded = Math.round(value);
        return Math.abs(value - rounded) < 0.05 ? rounded + "%" : String.format(java.util.Locale.US, "%.1f%%", value);
    }

    /**
     * @brief Formats earned points out of max assignment points (e.g. "8.5 / 10 pts").
     * @param earnedPoints Points earned by the student.
     * @param totalPoints Maximum possible points (defaults to 100 when null or non-positive).
     * @return Concise formatted points fraction string, or "-" when not graded.
     */
    public static String formatPointsOutOf(Double earnedPoints, Integer totalPoints) {
        if (earnedPoints == null) {
            return "-";
        }
        int max = (totalPoints != null && totalPoints > 0) ? totalPoints : 100;
        long rounded = Math.round(earnedPoints);
        String ptsStr = Math.abs(earnedPoints - rounded) < 0.05
            ? String.valueOf(rounded)
            : String.format(java.util.Locale.US, "%.1f", earnedPoints);
        return ptsStr + " / " + max + " pts";
    }

    /**
     * @brief Estimates reading duration in minutes at ~180 words per minute.
     * @param text Passage content.
     * @return Minimum 1 minute when non-empty, 0 when blank.
     */
    public static int estimateReadingMinutes(String text) {
        int words = countWords(text);
        if (words == 0) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(words / 180.0));
    }
}
