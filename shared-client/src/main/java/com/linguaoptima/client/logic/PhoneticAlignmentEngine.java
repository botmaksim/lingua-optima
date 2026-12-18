/**
 * @file PhoneticAlignmentEngine.java
 * @brief Zero-cost client-side Levenshtein speech alignment, IPA tip lookup, and WPM cadence evaluator.
 */
package com.linguaoptima.client.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * @brief Shared phonetic alignment engine shared cleanly by Android SpeechRecognizer and Desktop Swing review.
 */
public final class PhoneticAlignmentEngine {
    private PhoneticAlignmentEngine() {
    }

    /** @brief Pronunciation diagnostic status for an aligned target word. */
    public enum WordStatus {
        CORRECT,
        MISPRONOUNCED,
        OMITTED
    }

    /** @brief Diagnostic record for a single aligned target word. */
    public static final class AlignedWord {
        public final String expected;
        public final String heard;
        public final String ipa;
        public final WordStatus status;
        public final String tip;

        /**
         * @brief Constructs an AlignedWord diagnostic.
         * @param expected Expected reference token.
         * @param heard Matched transcript token (nullable).
         * @param ipa IPA transcription string.
         * @param status Diagnostic classification.
         * @param tip Short articulatory guidance hint.
         */
        public AlignedWord(String expected, String heard, String ipa, WordStatus status, String tip) {
            this.expected = expected;
            this.heard = heard;
            this.ipa = ipa;
            this.status = status;
            this.tip = tip;
        }
    }

    /** @brief Aggregate pronunciation assessment summary. */
    public static final class PronunciationReport {
        public final int accuracyScore;
        public final int completenessScore;
        public final int pacingScore;
        public final int overallScore;
        public final int wpm;
        public final int durationSeconds;
        public final String pacingFeedback;
        public final String transcript;
        public final List<AlignedWord> words;

        /**
         * @brief Constructs a full PronunciationReport.
         * @param accuracyScore Phonetic word accuracy (0-100).
         * @param completenessScore Target passage completeness (0-100).
         * @param pacingScore WPM cadence score (0-100).
         * @param overallScore Weighted composite score (0-100).
         * @param wpm Words per minute.
         * @param durationSeconds Spoken duration in seconds.
         * @param pacingFeedback Qualitative cadence hint.
         * @param transcript Raw spoken transcript.
         * @param words Word-level diagnostic alignment list.
         */
        public PronunciationReport(
            int accuracyScore,
            int completenessScore,
            int pacingScore,
            int overallScore,
            int wpm,
            int durationSeconds,
            String pacingFeedback,
            String transcript,
            List<AlignedWord> words
        ) {
            this.accuracyScore = accuracyScore;
            this.completenessScore = completenessScore;
            this.pacingScore = pacingScore;
            this.overallScore = overallScore;
            this.wpm = wpm;
            this.durationSeconds = durationSeconds;
            this.pacingFeedback = pacingFeedback;
            this.transcript = transcript;
            this.words = words;
        }
    }

    private static final Map<String, String> CORE_IPA = Map.ofEntries(
        Map.entry("think", "/θɪŋk/"),
        Map.entry("though", "/ðoʊ/"),
        Map.entry("through", "/θruː/"),
        Map.entry("thorough", "/ˈθɜːroʊ/"),
        Map.entry("weather", "/ˈwɛðər/"),
        Map.entry("whether", "/ˈwɛðər/"),
        Map.entry("breath", "/brɛθ/"),
        Map.entry("breathe", "/briːð/"),
        Map.entry("world", "/wɜːrld/"),
        Map.entry("water", "/ˈwɔːtər/")
    );

    /**
     * @brief Evaluates spoken transcript against a reference passage using greedy lookahead Levenshtein alignment.
     *
     * @param referenceText Expected passage text.
     * @param spokenTranscript Recognized speech text.
     * @param durationSeconds Elapsed speech recording seconds (minimum 1).
     * @return Computed PronunciationReport with WPM and word diagnostics.
     */
    public static PronunciationReport evaluate(String referenceText, String spokenTranscript, int durationSeconds) {
        List<String> refTokens = tokenize(referenceText);
        List<String> spkTokens = tokenize(spokenTranscript);
        int safeSeconds = Math.max(1, durationSeconds);

        List<AlignedWord> aligned = new ArrayList<>();
        int spkIdx = 0;
        int correct = 0;
        int attempted = 0;

        for (String expected : refTokens) {
            String cleanExp = normalize(expected);
            String ipa = CORE_IPA.getOrDefault(cleanExp, "/" + cleanExp + "/");

            if (spkIdx >= spkTokens.size()) {
                aligned.add(new AlignedWord(expected, null, ipa, WordStatus.OMITTED, buildTip(cleanExp)));
                continue;
            }

            String heardRaw = spkTokens.get(spkIdx);
            String cleanHeard = normalize(heardRaw);
            if (cleanExp.equals(cleanHeard) || isNearMatch(cleanExp, cleanHeard)) {
                correct++;
                attempted++;
                aligned.add(new AlignedWord(expected, heardRaw, ipa, WordStatus.CORRECT, "Clear articulation."));
                spkIdx++;
            } else if (spkIdx + 1 < spkTokens.size() && normalize(spkTokens.get(spkIdx + 1)).equals(cleanExp)) {
                correct++;
                attempted++;
                aligned.add(new AlignedWord(expected, spkTokens.get(spkIdx + 1), ipa, WordStatus.CORRECT, "Clear articulation."));
                spkIdx += 2;
            } else {
                attempted++;
                aligned.add(new AlignedWord(expected, heardRaw, ipa, WordStatus.MISPRONOUNCED, buildTip(cleanExp)));
                spkIdx++;
            }
        }

        int total = Math.max(1, refTokens.size());
        int accuracy = refTokens.isEmpty() ? 0 : (int) Math.round((correct * 100.0) / Math.max(1, attempted));
        int completeness = refTokens.isEmpty() ? 0 : (int) Math.round((attempted * 100.0) / total);
        int wpm = spkTokens.isEmpty() ? 0 : (int) Math.round((spkTokens.size() * 60.0) / safeSeconds);

        int pacingScore;
        String pacingFeedback;
        if (wpm == 0) {
            pacingScore = 0;
            pacingFeedback = "No spoken audio captured";
        } else if (wpm < 80) {
            pacingScore = 70;
            pacingFeedback = "Deliberate / slow cadence (" + wpm + " WPM)";
        } else if (wpm <= 165) {
            pacingScore = 100;
            pacingFeedback = "Natural conversational pace (" + wpm + " WPM)";
        } else {
            pacingScore = 80;
            pacingFeedback = "Fast delivery — slow slightly for clarity (" + wpm + " WPM)";
        }

        int overall = (int) Math.round(accuracy * 0.60 + completeness * 0.25 + pacingScore * 0.15);
        return new PronunciationReport(
            accuracy,
            completeness,
            pacingScore,
            overall,
            wpm,
            safeSeconds,
            pacingFeedback,
            spokenTranscript != null ? spokenTranscript : "",
            aligned
        );
    }

    /**
     * @brief Computes Levenshtein edit distance between two lowercase strings.
     * @param a First string.
     * @param b Second string.
     * @return Minimum single-character edit count.
     */
    public static int levenshtein(String a, String b) {
        int[] prev = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            prev[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            int[] curr = new int[b.length() + 1];
            curr[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
            }
            prev = curr;
        }
        return prev[b.length()];
    }

    private static boolean isNearMatch(String a, String b) {
        if (a.length() <= 3 || b.length() <= 3) {
            return a.equals(b);
        }
        return levenshtein(a, b) <= 1;
    }

    private static List<String> tokenize(String text) {
        List<String> list = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return list;
        }
        for (String token : text.trim().split("\\s+")) {
            if (!normalize(token).isEmpty()) {
                list.add(token);
            }
        }
        return list;
    }

    private static String normalize(String token) {
        return token.toLowerCase(Locale.US).replaceAll("[^a-z0-9']", "");
    }

    private static String buildTip(String word) {
        if (word.contains("th")) {
            return "Place tongue tip lightly between upper and lower teeth for /θ/ or /ð/.";
        }
        if (word.contains("v") || word.contains("w")) {
            return "Contrast upper teeth on lower lip (/v/) vs rounded lips (/w/).";
        }
        return "Emphasize stressed syllable clearly and articulate final consonants.";
    }
}
