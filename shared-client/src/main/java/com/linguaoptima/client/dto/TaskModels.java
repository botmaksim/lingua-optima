/**
 * @file TaskModels.java
 * @brief Shared DTOs for tasks, questions, generation parameters, sentence explanations, and curriculum catalogs.
 */
package com.linguaoptima.client.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.CurriculumFileType;
import com.linguaoptima.client.model.enums.ClientEnums.DifficultyLevel;
import com.linguaoptima.client.model.enums.ClientEnums.TaskType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * @brief Container class holding task generation, question, curriculum, and phonetics transfer objects.
 */
public final class TaskModels {
    private TaskModels() {
    }

    /** @brief Individual question item inside a task or adaptive CAT session. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class QuestionItem {
        public String id;
        public int questionOrder;
        public String questionText;
        public List<String> options = new ArrayList<>();
        public String correctAnswer;
        public int difficulty;
        public int points;
        public String grammarRule;
    }

    /** @brief Generated or teacher-assigned pedagogical task. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TaskItem {
        public String id;
        public TaskType type;
        public CefrLevel cefrLevel;
        public String grammarTopic;
        public String domain;
        public String content;
        public DifficultyLevel difficulty;
        public Integer totalPoints;
        @JsonProperty("template")
        @JsonAlias("isTemplate")
        public boolean isTemplate;
        public String createdAt;
        public String assignmentId;
        public String assignedByName;
        public String dueDate;
        public String assignmentStatus;
        public Integer maxAttempts;
        public Integer attemptsUsed;
        public String latestSubmissionId;
        public Boolean canSubmit;
        @JsonProperty("isTeacherTask")
        @JsonAlias("teacherTask")
        public Boolean isTeacherTask;
        public String speakingMode;
        public String targetSounds;
        public String speakingTitle;
        public List<QuestionItem> questions = new ArrayList<>();
    }

    /** @brief Parameters submitted to POST /api/tasks/generate, /preview, or /template. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TaskGenerateParams {
        public CefrLevel cefrLevel = CefrLevel.B1;
        public String grammarTopic;
        public String domain = "General";
        public TaskType taskType = TaskType.MCQ;
        public DifficultyLevel difficulty = DifficultyLevel.MEDIUM;
        public int numberOfQuestions = 5;
        public Integer totalPoints = 100;
        public AIProvider provider;
        public String modelName;
        public String customRule;
        public String customVocabulary;
        public String ruleFilePath;
        public String vocabularyFilePath;
        public Boolean ecoMode = Boolean.TRUE;
        public List<String> groupIds;
        public String dueDate;
        public Integer maxAttempts = 1;
        public String readingTitle;
        public String readingLength;
        public String readingParagraphs;
        public Integer mcqQuestionsCount;
        public Integer mcqPoints;
        public Integer trueFalseQuestionsCount;
        public Integer trueFalsePoints;
        public Integer openQuestionsCount;
        public Integer openPoints;
        public String speakingTitle;
        public String targetSounds;
        public String speakingLength;
        public String pronunciationPackId;
        public String speakingMode;
    }

    /** @brief Educator custom question definition matching CustomQuestionRequest. */
    public static class CustomQuestionPayload {
        public int questionOrder;
        public String questionText;
        public String correctAnswer;
        public List<String> options = new ArrayList<>();
        public int difficulty = 2;
        public int points = 20;
        public String grammarRule;
    }

    /** @brief Payload for creating or updating custom tasks via POST/PUT /api/tasks. */
    public static class CreateCustomTaskPayload {
        public CefrLevel cefrLevel = CefrLevel.B1;
        public String grammarTopic;
        public String domain = "General";
        public TaskType taskType = TaskType.MCQ;
        public DifficultyLevel difficulty = DifficultyLevel.MEDIUM;
        public String content;
        public List<CustomQuestionPayload> questions = new ArrayList<>();
        public Integer totalPoints = 100;
        public boolean isTemplate;
        public List<String> groupIds;
        public String dueDate;
        public Integer maxAttempts = 1;
        public String customRule;
        public String customVocabulary;
    }

    /** @brief Payload for assigning an existing task to cohorts via POST /api/tasks/{id}/assign. */
    public static class AssignTaskPayload {
        public List<String> groupIds = new ArrayList<>();
        public String dueDate;
        public Integer maxAttempts = 1;
    }

    /** @brief CEFR grammar topics and contextual domain catalog from GET /api/tasks/topics. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TopicsCatalog {
        public Map<CefrLevel, List<String>> topicsByLevel;
        public Map<CefrLevel, List<String>> mixedTopicsByLevel;
        public List<String> crossLevelTopics = new ArrayList<>();
        public List<String> domains = new ArrayList<>();
    }

    /** @brief Active generation lease state from GET /api/tasks/generation-status. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class GenerationStatus {
        @JsonProperty("generating")
        @JsonAlias("isGenerating")
        public boolean isGenerating;
        public String activeDeviceId;
        @JsonProperty("currentDevice")
        @JsonAlias("isCurrentDevice")
        public boolean isCurrentDevice;
    }

    /** @brief Request payload for POST /api/tasks/explain-sentence. */
    public static class ExplainSentenceRequest {
        public String sentence;
        public String context;
        public CefrLevel cefrLevel;

        /** @brief Default constructor for serialization. */
        public ExplainSentenceRequest() {
        }

        /**
         * @brief Constructs a sentence breakdown request.
         * @param sentence Target English sentence.
         * @param context Surrounding passage or context.
         * @param cefrLevel Target CEFR tier.
         */
        public ExplainSentenceRequest(String sentence, String context, CefrLevel cefrLevel) {
            this.sentence = sentence;
            this.context = context;
            this.cefrLevel = cefrLevel;
        }
    }

    /** @brief Pedagogical breakdown returned by POST /api/tasks/explain-sentence. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ExplainSentenceResult {
        public String originalSentence;
        public String translation;
        public String grammarBreakdown;
        public List<String> keyVocabulary = new ArrayList<>();
        public String explanation;
    }

    /** @brief Phonetic minimal pair contrast item. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class MinimalPair {
        public String word1;
        public String word2;
        public String phoneme1;
        public String phoneme2;
    }

    /** @brief Calibrated CEFR pronunciation drill pack from GET /api/tasks/curriculum/pronunciation-packs. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class PronunciationPack {
        public String id;
        public CefrLevel cefrLevel;
        public String category;
        public String title;
        public List<String> phonemes = new ArrayList<>();
        public List<String> drillWords = new ArrayList<>();
        public List<MinimalPair> minimalPairs = new ArrayList<>();
        public String contrastFocus;
        public String tongueTwister;
    }

    /** @brief Custom saved grammar rule or vocabulary entry from /api/curriculum/custom. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CustomCurriculumItem {
        public String id;
        public String title;
        public CefrLevel cefrLevel;
        public String curriculumType;
        public String content;
        public String createdAt;
        public String authorName;
        @JsonProperty("isSharedByTeacher")
        @JsonAlias("sharedByTeacher")
        public Boolean isSharedByTeacher;
    }

    /** @brief Request payload for creating a custom curriculum rule or vocabulary item. */
    public static class CreateCustomCurriculumPayload {
        public String title;
        public CefrLevel cefrLevel = CefrLevel.B1;
        public String curriculumType = "RULE";
        public String content;
    }

    /** @brief Curriculum upload result returned by POST /api/tasks/curriculum/upload. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CurriculumUploadResult {
        public String fileName;
        public CurriculumFileType fileType;
        public Long fileSize;
        public String contentSnippet;
        public String fullContent;
        public String serverPath;
        public String topic;
    }

    /** @brief Built-in syllabus reference returned by GET /api/tasks/curriculum/reference. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CurriculumReference {
        public String cefrLevel;
        public String grammarTopic;
        public String referenceRule;
        public List<String> referenceVocabulary = new ArrayList<>();
        public String source;
    }
}
