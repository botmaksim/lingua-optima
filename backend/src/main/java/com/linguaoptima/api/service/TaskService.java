/**
 * @file TaskService.java
 * @brief Service responsible for AI-powered educational task generation, template management, and task assignments.
 */
package com.linguaoptima.api.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.linguaoptima.api.config.PricingProperties;
import com.linguaoptima.api.domain.*;
import com.linguaoptima.api.domain.enums.AssignmentStatus;
import com.linguaoptima.api.domain.enums.CefrLevel;
import com.linguaoptima.api.domain.enums.DifficultyLevel;
import com.linguaoptima.api.domain.enums.NotificationType;
import com.linguaoptima.api.domain.enums.Role;
import com.linguaoptima.api.domain.enums.SubscriptionTier;
import com.linguaoptima.api.domain.enums.TaskType;
import com.linguaoptima.api.dto.request.AssignTaskRequest;
import com.linguaoptima.api.dto.request.CreateCustomTaskRequest;
import com.linguaoptima.api.dto.request.CustomQuestionRequest;
import com.linguaoptima.api.dto.request.ExplainSentenceRequest;
import com.linguaoptima.api.dto.request.TaskParamsRequest;
import com.linguaoptima.api.dto.request.TransferTaskRequest;
import com.linguaoptima.api.dto.response.ExplainSentenceResponse;
import com.linguaoptima.api.dto.response.GenerationStatusResponse;
import com.linguaoptima.api.dto.response.GroupTaskResponse;
import com.linguaoptima.api.dto.response.PronunciationPackResponse;
import com.linguaoptima.api.dto.response.QuestionResponse;
import com.linguaoptima.api.dto.response.TaskResponse;
import com.linguaoptima.api.dto.response.TopicsCatalogResponse;
import com.linguaoptima.api.exception.ForbiddenException;
import com.linguaoptima.api.exception.ResourceNotFoundException;
import com.linguaoptima.api.repository.*;
import com.linguaoptima.api.service.ai.AIBrokerService;
import com.linguaoptima.api.util.CefrTopicRegistry;
import com.linguaoptima.api.util.PromptTemplates;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * @brief Service responsible for AI-powered educational task generation, template management, and task assignments.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TaskService {

    private final TaskRepository taskRepository;
    private final TaskAssignmentRepository taskAssignmentRepository;
    private final GroupRepository groupRepository;
    private final GroupStudentRepository groupStudentRepository;
    private final AIBrokerService aiBrokerService;
    private final SubscriptionService subscriptionService;
    private final UsageService usageService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;
    private final CurriculumStorageService curriculumStorageService;
    private final PronunciationPackService pronunciationPackService;
    private final SubmissionRepository submissionRepository;
    /** @brief Field enforcing single device and concurrency protection during generation. */
    private final GenerationProtectionService generationProtectionService;
    /** @brief Pricing properties for tiered quota validation. */
    private final PricingProperties pricingProperties;
    /** @brief Repository managing cohort-level task assignments. */
    private final GroupTaskRepository groupTaskRepository;

    /**
     * @brief Generates an educational task with AI, persists it, and creates an automatic assignment for students.
     * @param params Generation parameters including CEFR level, grammar topic, task type, and question count.
     * @param user User initiating the generation request.
     * @return TaskResponse DTO containing task questions and metadata.
     * @throws ForbiddenException if user tier does not allow requested CEFR level.
     * @throws com.linguaoptima.api.exception.QuotaExceededException if free weekly quota is exhausted.
     */
    @Transactional
    public TaskResponse generateTask(TaskParamsRequest params, User user) {
        return generateTask(params, user, null);
    }

    /**
     * @brief Generates an educational task with AI with explicit client device tracking.
     * @param params Generation parameters.
     * @param user User initiating the generation request.
     * @param deviceId Client device identifier.
     * @return TaskResponse DTO.
     */
    @Transactional
    public TaskResponse generateTask(TaskParamsRequest params, User user, String deviceId) {
        subscriptionService.validateCefrLevelAccess(user, params.getCefrLevel());
        String leaseId = null;
        if (generationProtectionService != null && user != null) {
            generationProtectionService.verifyDevice(user.getId(), deviceId);
            leaseId = generationProtectionService.acquireGenerationLock(user.getId(), deviceId);
        }
        try {
            usageService.incrementEvaluation(user);

            String prompt = buildPromptFromParams(params);
            user.setPreferredProvider(params.getProvider());
            user.setPreferredModel(params.getModelName());

            String rawJson = aiBrokerService.generateTaskContent(prompt, user);
            long estimatedTokens = UsageService.estimateTokens(prompt) + UsageService.estimateTokens(rawJson);
            usageService.consumeTokens(user, estimatedTokens);

            Task task = parseAndBuildTask(rawJson, params, user, false);
            Task savedTask = taskRepository.save(task);

            if (user.getRole() == Role.STUDENT) {
                TaskAssignment selfAssignment = TaskAssignment.builder()
                    .task(savedTask)
                    .student(user)
                    .assignedBy(user)
                    .status(AssignmentStatus.IN_PROGRESS)
                    .maxAttempts(0)
                    .attemptsUsed(0)
                    .createdAt(LocalDateTime.now())
                    .build();
                taskAssignmentRepository.save(selfAssignment);
                log.info("Created self-service assignment for student {}", user.getEmail());
            } else if ((user.getRole() == Role.TEACHER || user.getRole() == Role.ADMIN) &&
                       params.getGroupIds() != null && !params.getGroupIds().isEmpty()) {
                AssignTaskRequest assignReq = AssignTaskRequest.builder()
                    .groupIds(params.getGroupIds())
                    .dueDate(params.getDueDate())
                    .maxAttempts(params.getMaxAttempts())
                    .build();
                assignTask(savedTask.getId(), assignReq, user);
                log.info("Directly assigned generated task {} to cohorts {}", savedTask.getId(), params.getGroupIds());
            }

            return TaskResponse.fromEntity(savedTask);
        } finally {
            if (generationProtectionService != null && user != null) {
                generationProtectionService.releaseGenerationLock(user.getId(), leaseId);
            }
        }
    }

    /**
     * @brief Generates a transient task preview without persisting records in the database.
     * @param params Generation parameters.
     * @param user User requesting the preview.
     * @return TaskResponse DTO containing preview questions.
     */
    public TaskResponse previewTask(TaskParamsRequest params, User user) {
        return previewTask(params, user, null);
    }

    /**
     * @brief Generates a transient task preview with explicit client device tracking.
     * @param params Generation parameters.
     * @param user User requesting the preview.
     * @param deviceId Client device identifier.
     * @return TaskResponse DTO containing preview questions.
     */
    public TaskResponse previewTask(TaskParamsRequest params, User user, String deviceId) {
        subscriptionService.validateCefrLevelAccess(user, params.getCefrLevel());
        if (usageService != null && user != null) {
            usageService.incrementEvaluation(user);
        }
        String leaseId = null;
        if (generationProtectionService != null && user != null) {
            generationProtectionService.verifyDevice(user.getId(), deviceId);
            leaseId = generationProtectionService.acquireGenerationLock(user.getId(), deviceId);
        }
        try {
            String prompt = buildPromptFromParams(params);
            user.setPreferredProvider(params.getProvider());
            user.setPreferredModel(params.getModelName());

            String rawJson = aiBrokerService.generateTaskContent(prompt, user);
            long estimatedTokens = UsageService.estimateTokens(prompt) + UsageService.estimateTokens(rawJson);
            if (usageService != null && user != null) {
                usageService.consumeTokens(user, estimatedTokens);
            }
            Task task = parseAndBuildTask(rawJson, params, user, false);
            task.setId(UUID.randomUUID());
            return TaskResponse.fromEntity(task);
        } finally {
            if (generationProtectionService != null && user != null) {
                generationProtectionService.releaseGenerationLock(user.getId(), leaseId);
            }
        }
    }

    /**
     * @brief Generates and persists a task marked as a reusable educator template.
     * @param params Generation parameters.
     * @param teacher Educator creating the template.
     * @return TaskResponse DTO of the saved template task.
     * @throws ForbiddenException if caller does not possess educator or administrator privileges.
     */
    @Transactional
    public TaskResponse saveAsTemplate(TaskParamsRequest params, User teacher) {
        if (teacher.getRole() != Role.TEACHER && teacher.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only educators can save tasks as templates.");
        }
        if (usageService != null && teacher != null) {
            usageService.incrementEvaluation(teacher);
        }

        String prompt = buildPromptFromParams(params);
        teacher.setPreferredProvider(params.getProvider());
        teacher.setPreferredModel(params.getModelName());

        String rawJson = aiBrokerService.generateTaskContent(prompt, teacher);
        long estimatedTokens = UsageService.estimateTokens(prompt) + UsageService.estimateTokens(rawJson);
        if (usageService != null && teacher != null) {
            usageService.consumeTokens(teacher, estimatedTokens);
        }
        Task task = parseAndBuildTask(rawJson, params, teacher, true);
        Task saved = taskRepository.save(task);
        return TaskResponse.fromEntity(saved);
    }

    /**
     * @brief Creates and persists a custom educator-configured task with explicit questions and optional cohort assignment.
     * @param request Custom task specification payload.
     * @param teacher Authenticated educator principal.
     * @return TaskResponse DTO of the persisted task.
     * @throws ForbiddenException if user is not an educator or administrator.
     */
    @Transactional
    @lombok.SneakyThrows
    public TaskResponse createCustomTask(CreateCustomTaskRequest request, User teacher) {
        if (teacher.getRole() != Role.TEACHER && teacher.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only educators can create custom tasks.");
        }

        subscriptionService.validateCefrLevelAccess(teacher, request.getCefrLevel());

        String topic = (request.getGrammarTopic() != null && !request.getGrammarTopic().isBlank())
            ? request.getGrammarTopic().trim()
            : "Custom Topic";
        String domain = (request.getDomain() != null && !request.getDomain().isBlank())
            ? request.getDomain().trim()
            : "General";
        DifficultyLevel diff = request.getDifficulty() != null
            ? request.getDifficulty()
            : DifficultyLevel.MEDIUM;

        int sumPoints = 0;
        for (CustomQuestionRequest qReq : request.getQuestions()) {
            sumPoints += qReq.getPoints() > 0 ? qReq.getPoints() : 10;
        }
        int effectiveTotal = (request.getTotalPoints() != null && request.getTotalPoints() > 0)
            ? request.getTotalPoints()
            : (sumPoints > 0 ? sumPoints : 100);

        Task task = Task.builder()
            .type(request.getTaskType())
            .cefrLevel(request.getCefrLevel())
            .grammarTopic(topic)
            .domain(domain)
            .difficulty(diff)
            .totalPoints(effectiveTotal)
            .content(request.getContent() != null ? request.getContent().trim() : "")
            .createdBy(teacher)
            .isTemplate(request.isTemplate())
            .createdAt(LocalDateTime.now())
            .build();

        List<Map<String, Object>> answerKeyList = new ArrayList<>();
        List<TaskQuestion> questions = new ArrayList<>();
        int order = 1;

        for (CustomQuestionRequest qReq : request.getQuestions()) {
            int currentOrder = qReq.getQuestionOrder() > 0 ? qReq.getQuestionOrder() : order++;
            String optionsJson = "[]";
            if (qReq.getOptions() != null && !qReq.getOptions().isEmpty() &&
                request.getTaskType() != TaskType.REWRITE && request.getTaskType() != TaskType.OPEN_BRACKETS) {
                optionsJson = objectMapper.writeValueAsString(qReq.getOptions());
            }

            int diffVal = qReq.getDifficulty() > 0 ? qReq.getDifficulty() : 2;
            int qPoints = qReq.getPoints() > 0 ? qReq.getPoints() : Math.max(1, effectiveTotal / Math.max(1, request.getQuestions().size()));
            String ruleVal = (qReq.getGrammarRule() != null && !qReq.getGrammarRule().isBlank())
                ? qReq.getGrammarRule().trim()
                : task.getGrammarTopic();

            TaskQuestion tq = TaskQuestion.builder()
                .task(task)
                .questionOrder(currentOrder)
                .questionText(qReq.getQuestionText().trim())
                .correctAnswer(qReq.getCorrectAnswer().trim())
                .optionsJson(optionsJson)
                .difficulty(diffVal)
                .points(qPoints)
                .grammarRule(ruleVal)
                .build();
            questions.add(tq);

            Map<String, Object> akItem = new HashMap<>();
            akItem.put("questionOrder", currentOrder);
            akItem.put("correctOption", qReq.getCorrectAnswer().trim());
            akItem.put("correctAnswer", qReq.getCorrectAnswer().trim());
            answerKeyList.add(akItem);
        }

        if (request.getTaskType() == TaskType.ESSAY) {
            Map<String, String> essayMeta = new LinkedHashMap<>();
            essayMeta.put("topic", topic);
            if (request.getCustomRule() != null && !request.getCustomRule().isBlank()) {
                essayMeta.put("targetRule", request.getCustomRule().trim());
            }
            if (request.getCustomVocabulary() != null && !request.getCustomVocabulary().isBlank()) {
                essayMeta.put("targetVocabulary", request.getCustomVocabulary().trim());
            }
            task.setAnswerKey(objectMapper.writeValueAsString(essayMeta));
        } else {
            boolean hasExtraMeta = (request.getCustomVocabulary() != null && !request.getCustomVocabulary().isBlank())
                || (request.getCustomRule() != null && !request.getCustomRule().isBlank());
            if (hasExtraMeta) {
                Map<String, Object> wrapper = new LinkedHashMap<>();
                wrapper.put("answers", answerKeyList);
                if (request.getCustomVocabulary() != null && !request.getCustomVocabulary().isBlank()) {
                    wrapper.put("targetVocabulary", request.getCustomVocabulary().trim());
                }
                if (request.getCustomRule() != null && !request.getCustomRule().isBlank()) {
                    wrapper.put("targetRule", request.getCustomRule().trim());
                }
                task.setAnswerKey(objectMapper.writeValueAsString(wrapper));
            } else {
                task.setAnswerKey(objectMapper.writeValueAsString(answerKeyList));
            }
        }
        task.setQuestions(questions);
        Task saved = taskRepository.save(task);

        if (request.getGroupIds() != null && !request.getGroupIds().isEmpty()) {
            AssignTaskRequest assignReq = AssignTaskRequest.builder()
                .groupIds(request.getGroupIds())
                .dueDate(request.getDueDate())
                .maxAttempts(request.getMaxAttempts())
                .build();
            assignTask(saved.getId(), assignReq, teacher);
        }

        return TaskResponse.fromEntity(saved);
    }

    /**
     * @brief Clones an existing task as an educator template in the teacher's personal library.
     * @param taskId Unique identifier of the task to clone.
     * @param teacher Authenticated educator.
     * @return Persisted template TaskResponse.
     * @throws ForbiddenException if user is not an educator or admin.
     * @throws ResourceNotFoundException if task does not exist.
     */
    @Transactional
    public TaskResponse cloneTaskAsTemplate(UUID taskId, User teacher) {
        if (teacher.getRole() != Role.TEACHER && teacher.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only educators can save tasks as templates.");
        }
        Task original = taskRepository.findById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));

        Task template = Task.builder()
            .type(original.getType())
            .cefrLevel(original.getCefrLevel())
            .grammarTopic(original.getGrammarTopic())
            .domain(original.getDomain())
            .difficulty(original.getDifficulty())
            .totalPoints(original.getTotalPoints())
            .content(original.getContent())
            .answerKey(original.getAnswerKey())
            .createdBy(teacher)
            .isTemplate(true)
            .createdAt(LocalDateTime.now())
            .build();

        List<TaskQuestion> clonedQuestions = new ArrayList<>();
        if (original.getQuestions() != null) {
            for (TaskQuestion q : original.getQuestions()) {
                clonedQuestions.add(TaskQuestion.builder()
                    .task(template)
                    .questionOrder(q.getQuestionOrder())
                    .questionText(q.getQuestionText())
                    .correctAnswer(q.getCorrectAnswer())
                    .optionsJson(q.getOptionsJson())
                    .difficulty(q.getDifficulty())
                    .points(q.getPoints())
                    .grammarRule(q.getGrammarRule())
                    .build());
            }
        }
        template.setQuestions(clonedQuestions);
        Task saved = taskRepository.save(template);
        return TaskResponse.fromEntity(saved);
    }

    /**
     * @brief Updates an existing task's questions, content, and metadata without re-deploying.
     * @param taskId Unique identifier of the task to update.
     * @param request Updated task configuration payload.
     * @param teacher Authenticated educator.
     * @return Updated TaskResponse.
     * @throws ForbiddenException if user is not an educator or admin.
     * @throws ResourceNotFoundException if task does not exist.
     */
    @Transactional
    @lombok.SneakyThrows
    public TaskResponse updateTask(UUID taskId, CreateCustomTaskRequest request, User teacher) {
        if (teacher.getRole() != Role.TEACHER && teacher.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only educators can update tasks.");
        }
        Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
        if (teacher.getRole() != Role.ADMIN && task.getCreatedBy() != null && !task.getCreatedBy().getId().equals(teacher.getId())) {
            throw new ForbiddenException("Access denied: You can only edit tasks you created.");
        }

        if (request.getCefrLevel() != null) {
            subscriptionService.validateCefrLevelAccess(teacher, request.getCefrLevel());
            task.setCefrLevel(request.getCefrLevel());
        }
        if (request.getGrammarTopic() != null && !request.getGrammarTopic().isBlank()) {
            task.setGrammarTopic(request.getGrammarTopic().trim());
        }
        if (request.getDomain() != null && !request.getDomain().isBlank()) {
            task.setDomain(request.getDomain().trim());
        }
        if (request.getDifficulty() != null) {
            task.setDifficulty(request.getDifficulty());
        }
        if (request.getContent() != null) {
            task.setContent(request.getContent().trim());
        }

        int sumPoints = 0;
        if (request.getQuestions() != null) {
            for (CustomQuestionRequest qReq : request.getQuestions()) {
                sumPoints += qReq.getPoints() > 0 ? qReq.getPoints() : 10;
            }
        }
        int effectiveTotal = (request.getTotalPoints() != null && request.getTotalPoints() > 0)
            ? request.getTotalPoints()
            : (sumPoints > 0 ? sumPoints : (task.getTotalPoints() != null ? task.getTotalPoints() : 100));
        task.setTotalPoints(effectiveTotal);

        if (request.getQuestions() != null && !request.getQuestions().isEmpty()) {
            List<Map<String, Object>> answerKeyList = new ArrayList<>();
            task.getQuestions().clear();
            int order = 1;
            for (CustomQuestionRequest qReq : request.getQuestions()) {
                int currentOrder = qReq.getQuestionOrder() > 0 ? qReq.getQuestionOrder() : order++;
                String optionsJson = "[]";
                if (qReq.getOptions() != null && !qReq.getOptions().isEmpty() &&
                    task.getType() != TaskType.REWRITE && task.getType() != TaskType.OPEN_BRACKETS) {
                    optionsJson = objectMapper.writeValueAsString(qReq.getOptions());
                }

                int diffVal = qReq.getDifficulty() > 0 ? qReq.getDifficulty() : 2;
                int qPoints = qReq.getPoints() > 0 ? qReq.getPoints() : Math.max(1, effectiveTotal / Math.max(1, request.getQuestions().size()));
                String ruleVal = (qReq.getGrammarRule() != null && !qReq.getGrammarRule().isBlank())
                    ? qReq.getGrammarRule().trim()
                    : task.getGrammarTopic();

                TaskQuestion tq = TaskQuestion.builder()
                    .task(task)
                    .questionOrder(currentOrder)
                    .questionText(qReq.getQuestionText().trim())
                    .correctAnswer(qReq.getCorrectAnswer().trim())
                    .optionsJson(optionsJson)
                    .difficulty(diffVal)
                    .points(qPoints)
                    .grammarRule(ruleVal)
                    .build();
                task.getQuestions().add(tq);

                Map<String, Object> akItem = new HashMap<>();
                akItem.put("questionOrder", currentOrder);
                akItem.put("correctOption", qReq.getCorrectAnswer().trim());
                akItem.put("correctAnswer", qReq.getCorrectAnswer().trim());
                answerKeyList.add(akItem);
            }

            if (task.getType() == TaskType.ESSAY) {
                Map<String, String> essayMeta = new LinkedHashMap<>();
                essayMeta.put("topic", task.getGrammarTopic());
                if (request.getCustomRule() != null && !request.getCustomRule().isBlank()) {
                    essayMeta.put("targetRule", request.getCustomRule().trim());
                }
                if (request.getCustomVocabulary() != null && !request.getCustomVocabulary().isBlank()) {
                    essayMeta.put("targetVocabulary", request.getCustomVocabulary().trim());
                }
                task.setAnswerKey(objectMapper.writeValueAsString(essayMeta));
            } else {
                boolean hasExtraMeta = (request.getCustomVocabulary() != null && !request.getCustomVocabulary().isBlank())
                    || (request.getCustomRule() != null && !request.getCustomRule().isBlank());
                if (hasExtraMeta) {
                    Map<String, Object> wrapper = new LinkedHashMap<>();
                    wrapper.put("answers", answerKeyList);
                    if (request.getCustomVocabulary() != null && !request.getCustomVocabulary().isBlank()) {
                        wrapper.put("targetVocabulary", request.getCustomVocabulary().trim());
                    }
                    if (request.getCustomRule() != null && !request.getCustomRule().isBlank()) {
                        wrapper.put("targetRule", request.getCustomRule().trim());
                    }
                    task.setAnswerKey(objectMapper.writeValueAsString(wrapper));
                } else {
                    task.setAnswerKey(objectMapper.writeValueAsString(answerKeyList));
                }
            }
        }

        Task saved = taskRepository.save(task);
        return TaskResponse.fromEntity(saved);
    }

    /**
     * @brief Constructs an AI task generation prompt applying safe defaults for optional parameters.
     * @param params Task generation parameters.
     * @return Formatted prompt string for the AI provider.
     */
    private String buildPromptFromParams(TaskParamsRequest params) {
        String targetRule = params.getCustomRule();
        String targetVocab = params.getCustomVocabulary();

        if (Boolean.TRUE.equals(params.getEcoMode())) {
            targetRule = null;
            targetVocab = null;
        } else if (curriculumStorageService != null) {
            String[] resolvedContext = curriculumStorageService.resolvePromptCurriculumContext(
                params.getCefrLevel(),
                params.getGrammarTopic(),
                params.getCustomRule(),
                params.getCustomVocabulary()
            );
            if (resolvedContext != null) {
                targetRule = resolvedContext[0];
                targetVocab = resolvedContext[1];
            }
        }

        if (params.getTaskType() == TaskType.READING) {
            return PromptTemplates.buildReadingGenerationPrompt(params, targetRule, targetVocab);
        }

        if (params.getTaskType() == TaskType.SPEAKING) {
            PronunciationPackResponse pack = null;
            if (!Boolean.TRUE.equals(params.getEcoMode()) && pronunciationPackService != null) {
                pack = pronunciationPackService.resolvePack(
                    params.getCefrLevel(),
                    params.getPronunciationPackId(),
                    params.getTargetSounds()
                );
            }
            return PromptTemplates.buildSpeakingGenerationPrompt(params, targetRule, targetVocab, pack);
        }

        return PromptTemplates.buildTaskGenerationPrompt(
            params.getCefrLevel().name(),
            params.getGrammarTopic() != null ? params.getGrammarTopic() : "General",
            params.getDomain() != null ? params.getDomain() : "Daily Life",
            params.getTaskType().name(),
            params.getDifficulty() != null ? params.getDifficulty().name() : DifficultyLevel.MEDIUM.name(),
            params.getNumberOfQuestions() > 0 ? params.getNumberOfQuestions() : 5,
            targetRule,
            targetVocab
        );
    }


    /**
     * @brief Assigns a task to all active students across one or more teacher groups.
     * @param taskId Unique identifier of the task.
     * @param request Assignment details including group IDs and optional due date.
     * @param teacher Educator assigning the task.
     * @throws ForbiddenException if caller is not an educator or does not own the target group.
     * @throws ResourceNotFoundException if task or target group does not exist.
     */
    @Transactional
    public void assignTask(UUID taskId, AssignTaskRequest request, User teacher) {
        if (teacher.getRole() != Role.TEACHER && teacher.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only educators can assign tasks.");
        }

        Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));

        int effectiveMaxAttempts = (request.getMaxAttempts() == null || request.getMaxAttempts() < 0)
            ? 1
            : request.getMaxAttempts();

        SubscriptionTier teacherTier = usageService != null ? usageService.getUserTier(teacher) : SubscriptionTier.FREE;
        int maxAllowedGroups = pricingProperties != null ? pricingProperties.getTierConfig(teacherTier).getMaxGroups() : 1;
        List<Group> teacherGroups = groupRepository.findByTeacher(teacher);

        for (UUID groupId : request.getGroupIds()) {
            Group group = groupRepository.findById(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));

            if (!group.getTeacher().getId().equals(teacher.getId())) {
                throw new ForbiddenException("You are not the owner of group: " + group.getName());
            }

            int groupIdx = -1;
            for (int i = 0; i < teacherGroups.size(); i++) {
                if (teacherGroups.get(i).getId().equals(groupId)) {
                    groupIdx = i;
                    break;
                }
            }
            if (groupIdx >= maxAllowedGroups) {
                throw new com.linguaoptima.api.exception.QuotaExceededException("Group '" + group.getName() + "' is in read-only mode because your " +
                    (teacherTier != null ? teacherTier.name() : "FREE") +
                    " plan allows up to " + maxAllowedGroups + " active group(s). Upgrade to Educator Pro to assign tasks to this cohort.");
            }

            // Persist cohort-level group task mapping
            Optional<GroupTask> existingGroupTask = groupTaskRepository.findByGroupIdAndTaskId(groupId, taskId);
            if (existingGroupTask.isEmpty()) {
                GroupTask gt = GroupTask.builder()
                    .group(group)
                    .task(task)
                    .assignedBy(teacher)
                    .dueDate(request.getDueDate())
                    .maxAttempts(effectiveMaxAttempts)
                    .createdAt(LocalDateTime.now())
                    .build();
                groupTaskRepository.save(gt);
            } else {
                GroupTask gt = existingGroupTask.get();
                gt.setDueDate(request.getDueDate());
                gt.setMaxAttempts(effectiveMaxAttempts);
                groupTaskRepository.save(gt);
            }

            List<GroupStudent> students = groupStudentRepository.findByGroupIdAndIsActiveTrue(groupId);
            for (GroupStudent gs : students) {
                User student = gs.getStudent();
                Optional<TaskAssignment> existingOpt = taskAssignmentRepository.findByStudentIdAndTaskId(student.getId(), taskId);
                if (existingOpt.isEmpty()) {
                    TaskAssignment assignment = TaskAssignment.builder()
                        .task(task)
                        .student(student)
                        .assignedBy(teacher)
                        .dueDate(request.getDueDate())
                        .status(AssignmentStatus.PENDING)
                        .maxAttempts(effectiveMaxAttempts)
                        .attemptsUsed(0)
                        .createdAt(LocalDateTime.now())
                        .build();
                    taskAssignmentRepository.save(assignment);

                    notificationService.send(student,
                        "📝 New task assigned: " + task.getType() + " (" + task.getCefrLevel() + ") by " + teacher.getFullName(),
                        NotificationType.TASK);
                }
            }
        }
    }

    /**
     * @brief Retrieves all educational tasks currently assigned to students of a specific cohort.
     * @param groupId Identifier of the cohort group.
     * @param teacher Authenticated educator.
     * @return List of GroupTaskResponse DTOs ordered by creation date descending.
     * @throws ForbiddenException if caller is not the owner of the cohort.
     * @throws ResourceNotFoundException if cohort does not exist.
     */
    @Transactional(readOnly = true)
    public List<GroupTaskResponse> getTasksForGroup(UUID groupId, User teacher) {
        if (teacher.getRole() != Role.TEACHER && teacher.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only educators can view group tasks.");
        }

        Group group = groupRepository.findById(groupId)
            .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        if (!group.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You are not the owner of group: " + group.getName());
        }

        List<GroupTask> groupTasks = groupTaskRepository.findByGroupIdWithTask(groupId);
        List<GroupStudent> students = groupStudentRepository.findByGroupIdAndIsActiveTrue(groupId);
        List<UUID> studentIds = students.stream().map(gs -> gs.getStudent().getId()).toList();

        List<TaskAssignment> assignments = studentIds.isEmpty()
            ? Collections.emptyList()
            : taskAssignmentRepository.findByStudentIdsWithTaskAndStudent(studentIds);

        Map<UUID, List<TaskAssignment>> assignmentsByTask = assignments.stream()
            .collect(Collectors.groupingBy(ta -> ta.getTask().getId(), LinkedHashMap::new, Collectors.toList()));

        List<GroupTask> allTasks = new ArrayList<>(groupTasks);
        if (allTasks.isEmpty()) {
            for (Map.Entry<UUID, List<TaskAssignment>> entry : assignmentsByTask.entrySet()) {
                List<TaskAssignment> legacyAssignments = entry.getValue().stream()
                    .filter(ta -> ta.getAssignedBy() != null && ta.getAssignedBy().getId().equals(teacher.getId()))
                    .toList();
                if (legacyAssignments.isEmpty()) {
                    continue;
                }
                Task task = legacyAssignments.get(0).getTask();
                LocalDateTime earliestDue = legacyAssignments.stream()
                    .map(TaskAssignment::getDueDate)
                    .filter(Objects::nonNull)
                    .min(LocalDateTime::compareTo)
                    .orElse(null);
                Integer maxAttempts = legacyAssignments.stream()
                    .map(TaskAssignment::getMaxAttempts)
                    .filter(Objects::nonNull)
                    .findFirst()
                    .orElse(1);
                allTasks.add(GroupTask.builder()
                    .group(group)
                    .task(task)
                    .assignedBy(teacher)
                    .dueDate(earliestDue)
                    .maxAttempts(maxAttempts)
                    .createdAt(task.getCreatedAt())
                    .build());
            }
        }

        List<GroupTaskResponse> result = new ArrayList<>();
        for (GroupTask gt : allTasks) {
            Task task = gt.getTask();
            List<TaskAssignment> taskAssignments = assignmentsByTask.getOrDefault(task.getId(), Collections.emptyList());

            LocalDateTime dueDate = gt.getDueDate();
            Integer maxAttempts = gt.getMaxAttempts() != null ? gt.getMaxAttempts() : 1;

            int assignedCount = taskAssignments.size();
            long completedCount = taskAssignments.stream()
                .filter(ta -> ta.getStatus() == AssignmentStatus.GRADED || ta.getStatus() == AssignmentStatus.SUBMITTED)
                .count();

            Double avgScore = null;
            if (!taskAssignments.isEmpty()) {
                List<UUID> assignmentIds = taskAssignments.stream().map(TaskAssignment::getId).toList();
                List<Submission> submissions = submissionRepository.findByAssignmentIdIn(assignmentIds);
                if (submissions != null && !submissions.isEmpty()) {
                    double sum = 0.0;
                    int scoredCount = 0;
                    for (Submission s : submissions) {
                        Double score = s.getOverrideScore() != null ? s.getOverrideScore() : s.getAiScore();
                        if (score != null) {
                            sum += Math.max(0.0, Math.min(100.0, score));
                            scoredCount++;
                        }
                    }
                    if (scoredCount > 0) {
                        avgScore = Math.round((sum / scoredCount) * 10.0) / 10.0;
                    }
                }
            }

            result.add(GroupTaskResponse.builder()
                .taskId(task.getId())
                .type(task.getType())
                .cefrLevel(task.getCefrLevel())
                .grammarTopic(task.getGrammarTopic())
                .domain(task.getDomain())
                .totalPoints(task.getTotalPoints())
                .dueDate(dueDate)
                .maxAttempts(maxAttempts)
                .assignedStudentCount(assignedCount)
                .completedStudentCount((int) completedCount)
                .avgScore(avgScore)
                .createdAt(gt.getCreatedAt() != null ? gt.getCreatedAt() : task.getCreatedAt())
                .build());
        }

        result.sort(Comparator.comparing(GroupTaskResponse::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())));

        return result;
    }

    /**
     * @brief Transfers or copies an assigned task from one cohort to another, managing student assignment states.
     * @param sourceGroupId Source cohort identifier.
     * @param taskId Unique identifier of the task being transferred.
     * @param request Transfer parameters including targetGroupId and keepInSource mode.
     * @param teacher Authenticated educator.
     * @throws ForbiddenException if educator does not own both cohorts.
     * @throws ResourceNotFoundException if cohort or task does not exist.
     * @throws IllegalArgumentException if source and target cohorts are identical.
     * @throws com.linguaoptima.api.exception.QuotaExceededException if target cohort is in read-only subscription mode.
     */
    @Transactional
    public void transferTask(UUID sourceGroupId, UUID taskId, TransferTaskRequest request, User teacher) {
        if (teacher.getRole() != Role.TEACHER && teacher.getRole() != Role.ADMIN) {
            throw new ForbiddenException("Only educators can transfer tasks between groups.");
        }

        if (sourceGroupId.equals(request.getTargetGroupId())) {
            throw new IllegalArgumentException("Source and target group cannot be the same.");
        }

        Group sourceGroup = groupRepository.findById(sourceGroupId)
            .orElseThrow(() -> new ResourceNotFoundException("Source group not found: " + sourceGroupId));
        if (!sourceGroup.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You are not the owner of source group: " + sourceGroup.getName());
        }

        Group targetGroup = groupRepository.findById(request.getTargetGroupId())
            .orElseThrow(() -> new ResourceNotFoundException("Target group not found: " + request.getTargetGroupId()));
        if (!targetGroup.getTeacher().getId().equals(teacher.getId())) {
            throw new ForbiddenException("You are not the owner of target group: " + targetGroup.getName());
        }

        SubscriptionTier teacherTier = usageService != null ? usageService.getUserTier(teacher) : SubscriptionTier.FREE;
        int maxAllowedGroups = pricingProperties != null ? pricingProperties.getTierConfig(teacherTier).getMaxGroups() : 1;
        List<Group> teacherGroups = groupRepository.findByTeacher(teacher);
        int targetGroupIdx = -1;
        for (int i = 0; i < teacherGroups.size(); i++) {
            if (teacherGroups.get(i).getId().equals(request.getTargetGroupId())) {
                targetGroupIdx = i;
                break;
            }
        }
        if (targetGroupIdx >= maxAllowedGroups) {
            throw new com.linguaoptima.api.exception.QuotaExceededException("Target group '" + targetGroup.getName() + "' is in read-only mode on your " +
                (teacherTier != null ? teacherTier.name() : "FREE") + " plan.");
        }

        Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));

        List<GroupStudent> sourceStudents = groupStudentRepository.findByGroupIdAndIsActiveTrue(sourceGroupId);
        List<UUID> sourceStudentIds = sourceStudents.stream().map(gs -> gs.getStudent().getId()).toList();

        LocalDateTime effectiveDueDate = request.getDueDate();
        Integer effectiveMaxAttempts = request.getMaxAttempts();

        if (!sourceStudentIds.isEmpty()) {
            for (UUID sId : sourceStudentIds) {
                Optional<TaskAssignment> existingOpt = taskAssignmentRepository.findByStudentIdAndTaskId(sId, taskId);
                if (existingOpt.isPresent()) {
                    TaskAssignment existing = existingOpt.get();
                    if (effectiveDueDate == null) effectiveDueDate = existing.getDueDate();
                    if (effectiveMaxAttempts == null) effectiveMaxAttempts = existing.getMaxAttempts();
                    break;
                }
            }
        }
        if (effectiveMaxAttempts == null) effectiveMaxAttempts = 1;

        List<GroupStudent> targetStudents = groupStudentRepository.findByGroupIdAndIsActiveTrue(request.getTargetGroupId());
        for (GroupStudent gs : targetStudents) {
            User student = gs.getStudent();
            Optional<TaskAssignment> existingTargetAssignment = taskAssignmentRepository.findByStudentIdAndTaskId(student.getId(), taskId);
            if (existingTargetAssignment.isEmpty()) {
                TaskAssignment newAssignment = TaskAssignment.builder()
                    .task(task)
                    .student(student)
                    .assignedBy(teacher)
                    .dueDate(effectiveDueDate)
                    .status(AssignmentStatus.PENDING)
                    .maxAttempts(effectiveMaxAttempts)
                    .attemptsUsed(0)
                    .createdAt(LocalDateTime.now())
                    .build();
                taskAssignmentRepository.save(newAssignment);

                notificationService.send(student,
                    "📝 Task transferred to your cohort: " + task.getType() + " (" + task.getCefrLevel() + ") by " + teacher.getFullName(),
                    NotificationType.TASK);
            }
        }

        Optional<GroupTask> targetGroupTask = groupTaskRepository.findByGroupIdAndTaskId(request.getTargetGroupId(), taskId);
        if (targetGroupTask.isEmpty()) {
            GroupTask newGt = GroupTask.builder()
                .group(targetGroup)
                .task(task)
                .assignedBy(teacher)
                .dueDate(effectiveDueDate)
                .maxAttempts(effectiveMaxAttempts)
                .createdAt(LocalDateTime.now())
                .build();
            groupTaskRepository.save(newGt);
        } else {
            GroupTask tgt = targetGroupTask.get();
            tgt.setDueDate(effectiveDueDate);
            tgt.setMaxAttempts(effectiveMaxAttempts);
            groupTaskRepository.save(tgt);
        }

        if (!request.isKeepInSource()) {
            groupTaskRepository.deleteByGroupIdAndTaskId(sourceGroupId, taskId);
            if (!sourceStudentIds.isEmpty()) {
                for (UUID sId : sourceStudentIds) {
                    Optional<TaskAssignment> existingOpt = taskAssignmentRepository.findByStudentIdAndTaskId(sId, taskId);
                    if (existingOpt.isPresent()) {
                        TaskAssignment existing = existingOpt.get();
                        if (existing.getStatus() == AssignmentStatus.PENDING && existing.getAttemptsUsed() == 0) {
                            taskAssignmentRepository.delete(existing);
                        }
                    }
                }
            }
        }
    }

    /**
     * @brief Retrieves all tasks accessible to the specified user with assignment and attempt metadata.
     * @param user User requesting accessible tasks.
     * @return List of TaskResponse DTOs.
     */
    @Transactional(readOnly = true)
    public List<TaskResponse> getTasksForUser(User user) {
        return taskRepository.findAllAccessibleForUser(user.getId()).stream()
            .map(task -> enrichTaskForUser(task, user))
            .collect(Collectors.toList());
    }

    /**
     * @brief Assembles and returns comprehensive syllabus topics catalog including mixed challenges and domains.
     * @return TopicsCatalogResponse populated with level topics, mixed topics, and domains.
     */
    public TopicsCatalogResponse getTopicsCatalog() {
        Map<com.linguaoptima.api.domain.enums.CefrLevel, List<String>> core = new LinkedHashMap<>();
        Map<com.linguaoptima.api.domain.enums.CefrLevel, List<String>> mixed = new LinkedHashMap<>();
        for (com.linguaoptima.api.domain.enums.CefrLevel level : com.linguaoptima.api.domain.enums.CefrLevel.values()) {
            core.put(level, CefrTopicRegistry.getTopicsForLevel(level));
            mixed.put(level, CefrTopicRegistry.getMixedTopicsForLevel(level));
        }

        return TopicsCatalogResponse.builder()
            .topicsByLevel(core)
            .mixedTopicsByLevel(mixed)
            .crossLevelTopics(CefrTopicRegistry.getThematicMixedTopics())
            .domains(CefrTopicRegistry.getCommonDomains())
            .build();
    }

    /**
     * @brief Retrieves a specific task by its unique identifier.
     * @param taskId Unique identifier of the task.
     * @return TaskResponse DTO containing full task details and questions.
     * @throws ResourceNotFoundException if task cannot be found.
     */
    @Transactional(readOnly = true)
    public TaskResponse getTaskById(UUID taskId) {
        return getTaskById(taskId, null);
    }

    /**
     * @brief Retrieves a specific task by its unique identifier enriched with student assignment metadata.
     * @param taskId Unique identifier of the task.
     * @param user Optional user requesting the task to resolve assignment status and attempt limits.
     * @return TaskResponse DTO containing full task details, questions, and assignment state.
     * @throws ResourceNotFoundException if task cannot be found.
     */
    @Transactional(readOnly = true)
    public TaskResponse getTaskById(UUID taskId, User user) {
        Task task = taskRepository.findById(taskId)
            .orElseThrow(() -> new ResourceNotFoundException("Task not found: " + taskId));
        return enrichTaskForUser(task, user);
    }

    /**
     * @brief Enriches a TaskResponse with student-specific assignment status, attempt limits, and latest submission ID.
     * @param task The domain Task entity.
     * @param user The student user (optional).
     * @return Enriched TaskResponse DTO.
     */
    private TaskResponse enrichTaskForUser(Task task, User user) {
        TaskResponse response = TaskResponse.fromEntity(task);
        if (user != null) {
            taskAssignmentRepository.findByStudentIdAndTaskId(user.getId(), task.getId())
                .ifPresent(assignment -> {
                    response.setAssignmentId(assignment.getId());
                    boolean isTeacherTask = assignment.getAssignedBy() != null && !assignment.getAssignedBy().getId().equals(user.getId());
                    response.setIsTeacherTask(isTeacherTask);
                    if (isTeacherTask) {
                        response.setAssignedByName(assignment.getAssignedBy().getFullName());
                    }
                    response.setDueDate(assignment.getDueDate());
                    AssignmentStatus st = assignment.getStatus() != null ? assignment.getStatus() : AssignmentStatus.PENDING;
                    response.setAssignmentStatus(st.name());
                    int maxAtt = assignment.getMaxAttempts() != null ? assignment.getMaxAttempts() : 1;
                    int usedAtt = assignment.getAttemptsUsed();
                    if (usedAtt == 0 && (st == AssignmentStatus.SUBMITTED || st == AssignmentStatus.GRADED)) {
                        usedAtt = 1;
                    }
                    response.setMaxAttempts(maxAtt);
                    response.setAttemptsUsed(usedAtt);
                    response.setCanSubmit(maxAtt <= 0 || usedAtt < maxAtt);
                    if (submissionRepository != null) {
                        submissionRepository.findByAssignmentId(assignment.getId()).stream()
                            .max(Comparator.comparing(Submission::getSubmittedAt, Comparator.nullsFirst(Comparator.naturalOrder())))
                            .ifPresent(sub -> response.setLatestSubmissionId(sub.getId()));
                    }

                    // Academic Integrity & Anti-Cheating:
                    // If task is assigned by an educator and student has not yet submitted it,
                    // strictly redact correct answers and grammar rules from the client payload.
                    boolean isCompleted = (st == AssignmentStatus.SUBMITTED || st == AssignmentStatus.GRADED);
                    if (isTeacherTask && !isCompleted && user.getRole() == Role.STUDENT) {
                        if (task.getQuestions() != null) {
                            List<QuestionResponse> sanitized = task.getQuestions().stream()
                                .map(QuestionResponse::fromEntityWithoutAnswer)
                                .collect(Collectors.toList());
                            response.setQuestions(sanitized);
                        }
                    }
                });
        }
        return response;
    }

    /**
     * @brief Parses AI-generated JSON into structured Task and TaskQuestion entities.
     * @param rawJson Raw JSON string returned from AI model.
     * @param params Generation request parameters.
     * @param user User initiating the generation.
     * @param isTemplate Flag indicating if the task is an educator template.
     * @return Populated Task entity.
     */
    private Task parseAndBuildTask(String rawJson, TaskParamsRequest params, User user, boolean isTemplate) {
        int reqTotal = (params.getTotalPoints() != null && params.getTotalPoints() > 0)
            ? params.getTotalPoints()
            : 100;

        String effectiveTopic = params.getGrammarTopic();
        if (params.getTaskType() == TaskType.SPEAKING) {
            if (params.getSpeakingTitle() != null && !params.getSpeakingTitle().isBlank()) {
                effectiveTopic = params.getSpeakingTitle();
            } else if (params.getTargetSounds() != null && !params.getTargetSounds().isBlank()) {
                effectiveTopic = params.getTargetSounds();
            } else if (effectiveTopic == null || effectiveTopic.isBlank() ||
                       effectiveTopic.toLowerCase().contains("passive") ||
                       effectiveTopic.toLowerCase().contains("voice") ||
                       effectiveTopic.toLowerCase().contains("tense") ||
                       effectiveTopic.toLowerCase().contains("conditional")) {
                effectiveTopic = "SITUATION".equalsIgnoreCase(params.getSpeakingMode())
                    ? "Communicative Role-Play & Situation"
                    : "Speech & Pronunciation Practice";
            }
        }

        Task task = Task.builder()
            .type(params.getTaskType())
            .cefrLevel(params.getCefrLevel())
            .grammarTopic(effectiveTopic)
            .domain(params.getDomain())
            .difficulty(params.getDifficulty() != null ? params.getDifficulty() : DifficultyLevel.MEDIUM)
            .totalPoints(reqTotal)
            .createdBy(user)
            .isTemplate(isTemplate)
            .createdAt(LocalDateTime.now())
            .build();

        try {
            String cleanedJson = cleanJson(rawJson);
            JsonNode root = objectMapper.readTree(cleanedJson);
            String rawContent = root.path("content").asText("");
            task.setContent(sanitizeTaskContent(rawContent, params));
            JsonNode answerKeyNode = root.path("answerKey");

            if (params.getTaskType() == TaskType.SPEAKING) {
                Map<String, Object> speakingMeta = new LinkedHashMap<>();
                String mode = root.path("speakingMode").asText(params.getSpeakingMode() != null ? params.getSpeakingMode() : "TEXT");
                speakingMeta.put("speakingMode", mode);
                speakingMeta.put("speakingTitle", root.path("title").asText(params.getSpeakingTitle() != null ? params.getSpeakingTitle() : effectiveTopic));
                speakingMeta.put("targetSounds", root.path("targetSounds").asText(params.getTargetSounds() != null ? params.getTargetSounds() : ""));
                if (root.has("situation")) {
                    speakingMeta.put("situation", root.path("situation"));
                }
                speakingMeta.put("answerKey", answerKeyNode);
                task.setAnswerKey(objectMapper.writeValueAsString(speakingMeta));
            } else {
                task.setAnswerKey(answerKeyNode.toString());
            }

            java.util.Map<Integer, String> answerKeyMap = new java.util.HashMap<>();
            if (answerKeyNode.isArray()) {
                int idx = 1;
                for (JsonNode ak : answerKeyNode) {
                    int qOrder = ak.path("questionOrder").asInt(ak.path("questionId").asInt(idx++));
                    String opt = ak.path("correctOption").asText(ak.path("correctAnswer").asText(""));
                    if (!opt.isBlank()) {
                        answerKeyMap.put(qOrder, opt);
                    }
                }
            }

            JsonNode questionsNode = root.path("questions");
            List<TaskQuestion> questions = new ArrayList<>();
            if (questionsNode.isArray()) {
                int qCount = Math.max(1, questionsNode.size());
                int basePoints = reqTotal / qCount;
                int remainder = reqTotal % qCount;
                int order = 1;
                for (JsonNode qNode : questionsNode) {
                    int currentOrder = order++;
                    JsonNode optionsNode = qNode.path("options");
                    String optionsJson = optionsNode.isMissingNode() ? "[]" : optionsNode.toString();
                    if (params.getTaskType() == TaskType.REWRITE || params.getTaskType() == TaskType.OPEN_BRACKETS) {
                        optionsJson = "[]";
                    }

                    String resolvedAnswer = qNode.path("correctAnswer").asText(
                        qNode.path("correctOption").asText(
                            answerKeyMap.getOrDefault(currentOrder, "Answer")
                        )
                    );

                    int parsedPoints = qNode.path("points").asInt(0);
                    int qPoints = parsedPoints > 0 ? parsedPoints : (basePoints + (currentOrder == 1 ? remainder : 0));

                    int parsedDiff = Math.max(1, Math.min(4, qNode.path("difficulty").asInt(2)));
                    TaskQuestion tq = TaskQuestion.builder()
                        .task(task)
                        .questionOrder(currentOrder)
                        .questionText(qNode.path("text").asText("Question text"))
                        .correctAnswer(resolvedAnswer)
                        .optionsJson(optionsJson)
                        .difficulty(parsedDiff)
                        .points(qPoints > 0 ? qPoints : 10)
                        .grammarRule(qNode.path("grammarRule").asText(params.getGrammarTopic()))
                        .build();
                    questions.add(tq);
                }
                calibrateUniformQuestionDifficulties(questions, params.getTaskType());
            }
            if (params.getTaskType() == TaskType.SPEAKING && questions.isEmpty()) {
                boolean isSituation = "SITUATION".equalsIgnoreCase(params.getSpeakingMode()) ||
                    (task.getContent() != null && task.getContent().contains("Role:"));
                String rule = isSituation
                    ? "Communicative Role-Play & Situational Fluency"
                    : (params.getTargetSounds() != null && !params.getTargetSounds().isBlank()
                        ? "Pronunciation: " + params.getTargetSounds()
                        : "Pronunciation & Intonation");
                TaskQuestion tq = TaskQuestion.builder()
                    .task(task)
                    .questionOrder(1)
                    .questionText(task.getContent())
                    .correctAnswer(task.getContent())
                    .optionsJson("[]")
                    .difficulty(2)
                    .points(reqTotal)
                    .grammarRule(rule)
                    .build();
                questions.add(tq);
            }
            if (params.getTaskType() == TaskType.READING && !questions.isEmpty()) {
                int sumPoints = questions.stream().mapToInt(TaskQuestion::getPoints).sum();
                if (sumPoints > 0) {
                    task.setTotalPoints(sumPoints);
                }
            }
            if (params.getTaskType() == TaskType.ESSAY) {
                Map<String, String> essayMeta = new LinkedHashMap<>();
                essayMeta.put("topic", params.getGrammarTopic() != null ? params.getGrammarTopic() : "");
                String rule = (params.getCustomRule() != null && !params.getCustomRule().isBlank()) ? params.getCustomRule().trim() : "";
                String vocab = (params.getCustomVocabulary() != null && !params.getCustomVocabulary().isBlank()) ? params.getCustomVocabulary().trim() : "";
                if (rule.isBlank() && vocab.isBlank() && curriculumStorageService != null && !Boolean.TRUE.equals(params.getEcoMode())) {
                    String[] resolved = curriculumStorageService.resolvePromptCurriculumContext(
                        params.getCefrLevel(),
                        params.getGrammarTopic(),
                        params.getCustomRule(),
                        params.getCustomVocabulary()
                    );
                    if (resolved != null) {
                        if (resolved[0] != null) rule = resolved[0].trim();
                        if (resolved[1] != null) vocab = resolved[1].trim();
                    }
                }
                if (!rule.isBlank()) {
                    essayMeta.put("targetRule", rule);
                }
                if (!vocab.isBlank()) {
                    essayMeta.put("targetVocabulary", vocab);
                }
                task.setAnswerKey(objectMapper.writeValueAsString(essayMeta));
            }
            task.setQuestions(questions);
        } catch (Exception e) {
            log.warn("Error parsing task JSON, using defaults: {}", e.getMessage());
            task.setContent("Practice exercise for " + params.getCefrLevel());
            task.setAnswerKey("[]");
            task.setTotalPoints(reqTotal);
        }

        return task;
    }

    private static final List<String> PROMPT_LEAK_MARKERS = List.of(
        "generate an english",
        "cefr level:",
        "grammar topic:",
        "domain/context:",
        "task type:",
        "return only a valid json",
        "critical: do not echo",
        "number of questions:",
        "system parameters",
        "overall instructions or context passage"
    );

    private static final List<String> ESSAY_INAPPROPRIATE_MARKERS = List.of(
        "numbered blank",
        "choose the correct",
        "fill in the blank",
        "fill in the blanks",
        "multiple choice",
        "select the correct"
    );

    /**
     * @brief Ensures objective multi-question tasks (>=4 items) span IRT difficulty tiers 1..4 when LLM outputs uniform values.
     * @param questions Mutable list of parsed TaskQuestion entities.
     * @param taskType Task format discriminator.
     */
    private void calibrateUniformQuestionDifficulties(List<TaskQuestion> questions, TaskType taskType) {
        if (questions == null || questions.size() < 4 || taskType == TaskType.ESSAY || taskType == TaskType.SPEAKING) {
            return;
        }
        int firstDiff = questions.get(0).getDifficulty();
        boolean allUniform = questions.stream().allMatch(q -> q.getDifficulty() == firstDiff);
        if (!allUniform) {
            return;
        }
        int[] balancedTiers = {2, 1, 3, 4};
        for (int i = 0; i < questions.size(); i++) {
            questions.get(i).setDifficulty(balancedTiers[i % balancedTiers.length]);
        }
    }

    /**
     * @brief Strips markdown code fence blocks from AI response strings.
     * @param rawJson Raw AI response string.
     * @return Clean JSON string.
     */
    private String cleanJson(String rawJson) {
        if (rawJson == null) {
            return "{}";
        }
        return rawJson.trim()
            .replaceFirst("^```(?:json)?\\s*", "")
            .replaceFirst("\\s*```$", "")
            .trim();
    }

    /**
     * @brief Inspects and sanitizes task content to prevent leaking AI meta-prompts or instructions.
     * @param rawContent Raw content returned from the AI model.
     * @param params Generation parameters used to construct contextual fallback content.
     * @return Sanitized student-facing task instructions or topic.
     */
    private String sanitizeTaskContent(String rawContent, TaskParamsRequest params) {
        if (rawContent.isBlank() || containsPromptLeak(rawContent)) {
            return generateDefaultTaskContent(params);
        }
        if (params.getTaskType() == TaskType.ESSAY && isExerciseLikeForEssay(rawContent)) {
            return generateDefaultTaskContent(params);
        }
        return rawContent.trim();
    }

    /**
     * @brief Checks if essay instructions mistakenly contain gap-fill or multiple-choice exercise phrases.
     * @param text Text to evaluate.
     * @return True if exercise markers are detected.
     */
    private boolean isExerciseLikeForEssay(String text) {
        String lower = text.toLowerCase();
        for (String marker : ESSAY_INAPPROPRIATE_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @brief Checks if a string contains known system prompt leak keywords.
     * @param text Text to evaluate.
     * @return True if prompt leak keyword is present.
     */
    private boolean containsPromptLeak(String text) {
        String lower = text.toLowerCase();
        for (String marker : PROMPT_LEAK_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @brief Builds clean student-facing default task instructions based on task type.
     * @param params Task generation parameters.
     * @return Human-readable assignment instructions.
     */
    private String generateDefaultTaskContent(TaskParamsRequest params) {
        if (params.getTaskType() == TaskType.ESSAY) {
            String topic = (params.getGrammarTopic() != null && !params.getGrammarTopic().isBlank())
                ? params.getGrammarTopic() : "General Topic";
            String domain = (params.getDomain() != null && !params.getDomain().isBlank())
                ? params.getDomain() : "Daily Life";
            return "Write an essay discussing " + topic + " in relation to " + domain
                + ". Present clear arguments and relevant examples to support your viewpoint.";
        }
        if (params.getTaskType() == TaskType.READING) {
            String topic = (params.getGrammarTopic() != null && !params.getGrammarTopic().isBlank())
                ? params.getGrammarTopic() : "Contemporary Global Trends";
            return "Read the following passage about " + topic + " carefully. Answer all comprehension questions, verify the factual statements, and complete the sentences based on the reading text.";
        }
        if (params.getTaskType() == TaskType.SPEAKING) {
            String topic = (params.getGrammarTopic() != null && !params.getGrammarTopic().isBlank())
                ? params.getGrammarTopic()
                : ("SITUATION".equalsIgnoreCase(params.getSpeakingMode()) ? "Contemporary English Communication" : "Pronunciation and Natural Flow");
            if ("SITUATION".equalsIgnoreCase(params.getSpeakingMode())) {
                return "Role: Customer / Participant\nSetting: Everyday Social Context\nGoal: Discuss " + topic + " clearly and naturally.\n\nTalking Points:\n• Introduce your perspective\n• Explain key details or requirements\n• Conclude with a polite summary\n\nUseful Expressions:\n• I'd like to discuss...\n• Would it be possible to...\n• Thank you for your assistance.";
            }
            return "Read the speech practice passage about " + topic + " aloud into the microphone. Focus on clear articulation, accurate pronunciation, and natural rhythm.";
        }
        String topic = (params.getGrammarTopic() != null && !params.getGrammarTopic().isBlank())
            ? params.getGrammarTopic() : "English grammar";
        return "Complete the following exercises focusing on " + topic + ". Read each question carefully and select the best answer.";
    }

    /**
     * @brief Transfers active generation lease control to caller's device.
     * @param user Authenticated user.
     * @param deviceId Target device ID.
     */
    public void takeoverGeneration(User user, String deviceId) {
        if (generationProtectionService != null && user != null) {
            generationProtectionService.takeoverGeneration(user.getId(), deviceId);
        }
    }

    /**
     * @brief Retrieves active generation status for caller's user and device.
     * @param user Authenticated user.
     * @param deviceId Caller device ID.
     * @return GenerationStatusResponse containing lock status.
     */
    public GenerationStatusResponse getGenerationStatus(User user, String deviceId) {
        if (generationProtectionService != null && user != null) {
            return generationProtectionService.getStatus(user.getId(), deviceId);
        }
        return GenerationStatusResponse.builder().isGenerating(false).isCurrentDevice(true).build();
    }

    /**
     * @brief Generates pedagogical breakdown, translation, and grammar explanation for an English sentence.
     * @param request Target sentence and context payload.
     * @param user Authenticated user requesting the explanation.
     * @return ExplainSentenceResponse containing structured translation and commentary.
     */
    public ExplainSentenceResponse explainSentence(ExplainSentenceRequest request, User user) {
        if (request == null || request.getSentence() == null || request.getSentence().isBlank()) {
            throw new IllegalArgumentException("Target sentence must not be blank.");
        }

        CefrLevel level = request.getCefrLevel() != null
            ? request.getCefrLevel()
            : (user != null && user.getCefrLevel() != null ? user.getCefrLevel() : CefrLevel.B1);

        String prompt = PromptTemplates.buildSentenceExplanationPrompt(
            request.getSentence(),
            request.getContext(),
            level.name()
        );

        if (usageService != null && user != null) {
            usageService.incrementEvaluation(user);
        }

        String rawJson = aiBrokerService.generateTaskContent(prompt, user);
        long estimatedTokens = UsageService.estimateTokens(prompt) + UsageService.estimateTokens(rawJson);
        if (usageService != null && user != null) {
            usageService.consumeTokens(user, estimatedTokens);
        }
        try {
            JsonNode root = objectMapper.readTree(rawJson);
            String orig = root.path("originalSentence").asText(request.getSentence());
            String translation = root.path("translation").asText("Plain-English paraphrase unavailable");
            String grammar = root.path("grammarBreakdown").asText("Core grammatical structure");
            String explanation = root.path("explanation").asText("Sentence structure explanation");
            List<String> vocab = new ArrayList<>();
            if (root.path("keyVocabulary").isArray()) {
                root.path("keyVocabulary").forEach(v -> vocab.add(v.asText()));
            }

            return ExplainSentenceResponse.builder()
                .originalSentence(orig)
                .translation(translation)
                .grammarBreakdown(grammar)
                .keyVocabulary(vocab)
                .explanation(explanation)
                .build();
        } catch (Exception e) {
            log.warn("Failed to parse sentence explanation AI JSON: {}. Using fallback.", e.getMessage());
            return ExplainSentenceResponse.builder()
                .originalSentence(request.getSentence())
                .translation("Contextual meaning of the sentence")
                .grammarBreakdown("Clause and tense structure breakdown")
                .keyVocabulary(Collections.emptyList())
                .explanation("Examine how the core verb phrase connects with the subject and modifiers.")
                .build();
        }
    }
}
