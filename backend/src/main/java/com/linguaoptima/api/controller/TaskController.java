/**
 * @file TaskController.java
 * @brief REST controller for AI task generation, catalog previews, and cohort assignments.
 */
package com.linguaoptima.api.controller;

import com.linguaoptima.api.domain.User;
import com.linguaoptima.api.dto.request.AssignTaskRequest;
import com.linguaoptima.api.dto.request.CreateCustomTaskRequest;
import com.linguaoptima.api.dto.request.ExplainSentenceRequest;
import com.linguaoptima.api.dto.request.TaskParamsRequest;
import com.linguaoptima.api.dto.response.ExplainSentenceResponse;
import com.linguaoptima.api.dto.response.GenerationStatusResponse;
import com.linguaoptima.api.dto.response.TaskResponse;
import com.linguaoptima.api.dto.response.TopicsCatalogResponse;
import com.linguaoptima.api.service.TaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * @brief REST controller for AI task generation, catalog previews, and cohort assignments.
 *
 * Implements self-service practice task creation and educator assignment distribution.
 */
@RestController
@RequestMapping("/api/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;

    /**
     * @brief Retrieves canonical CEFR syllabus topics, dedicated mixed challenges, and common domains.
     *
     * @return HTTP 200 with TopicsCatalogResponse.
     */
    @GetMapping("/topics")
    public ResponseEntity<TopicsCatalogResponse> getTopicsCatalog() {
        return ResponseEntity.ok(taskService.getTopicsCatalog());
    }

    /**
     * @brief Lists available tasks and assignments assigned to the user.
     *
     * @param user Authenticated user principal.
     * @return HTTP 200 with list of TaskResponse items.
     */
    @GetMapping
    public ResponseEntity<List<TaskResponse>> getTasks(@AuthenticationPrincipal User user) {
        return ResponseEntity.ok(taskService.getTasksForUser(user));
    }

    /**
     * @brief Fetches full task metadata and questions by unique identifier.
     *
     * @param taskId Unique identifier of the task.
     * @param user Authenticated user principal (optional).
     * @return HTTP 200 with TaskResponse.
     */
    @GetMapping("/{id}")
    public ResponseEntity<TaskResponse> getTaskById(
        @PathVariable("id") UUID taskId,
        @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(taskService.getTaskById(taskId, user));
    }

    /**
     * @brief Generates and persists a customized practice task using AI pipeline.
     *
     * @param request Generation parameters (CEFR level, topic, domain, task type).
     * @param deviceId Optional client device identifier header (`X-Device-Id`) for generation lock enforcement.
     * @param user Authenticated user principal.
     * @return HTTP 200 with generated TaskResponse.
     */
    @PostMapping("/generate")
    public ResponseEntity<TaskResponse> generateTask(
        @Valid @RequestBody TaskParamsRequest request,
        @RequestHeader(value = "X-Device-Id", required = false) String deviceId,
        @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(taskService.generateTask(request, user, deviceId));
    }

    /**
     * @brief Generates an ephemeral preview of a task without persisting to database.
     *
     * @param request Generation parameters.
     * @param deviceId Client device identifier header.
     * @param user Authenticated user principal.
     * @return HTTP 200 with preview TaskResponse.
     */
    @PostMapping("/preview")
    public ResponseEntity<TaskResponse> previewTask(
        @Valid @RequestBody TaskParamsRequest request,
        @RequestHeader(value = "X-Device-Id", required = false) String deviceId,
        @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(taskService.previewTask(request, user, deviceId));
    }

    /**
     * @brief Saves a configured task configuration as a curriculum template.
     *
     * @param request Generation parameters.
     * @param teacher Authenticated educator principal.
     * @return HTTP 200 with saved template TaskResponse.
     */
    @PostMapping("/template")
    public ResponseEntity<TaskResponse> saveAsTemplate(
        @Valid @RequestBody TaskParamsRequest request,
        @AuthenticationPrincipal User teacher
    ) {
        return ResponseEntity.ok(taskService.saveAsTemplate(request, teacher));
    }

    /**
     * @brief Creates a customized task with explicit questions and optionally assigns it to student cohorts.
     *
     * @param request Custom task payload with questions and optional assignment targets.
     * @param teacher Authenticated educator principal.
     * @return HTTP 200 with persisted TaskResponse.
     */
    @PostMapping("/custom")
    public ResponseEntity<TaskResponse> createCustomTask(
        @Valid @RequestBody CreateCustomTaskRequest request,
        @AuthenticationPrincipal User teacher
    ) {
        return ResponseEntity.ok(taskService.createCustomTask(request, teacher));
    }

    /**
     * @brief Clones an existing task as an educator template in the teacher's personal library.
     *
     * @param taskId Identifier of task to clone as template.
     * @param teacher Authenticated educator principal.
     * @return HTTP 200 with saved template TaskResponse.
     */
    @PostMapping("/{id}/save-template")
    public ResponseEntity<TaskResponse> cloneTaskAsTemplate(
        @PathVariable("id") UUID taskId,
        @AuthenticationPrincipal User teacher
    ) {
        return ResponseEntity.ok(taskService.cloneTaskAsTemplate(taskId, teacher));
    }

    /**
     * @brief Updates questions, content, and scoring of an existing task.
     *
     * @param taskId Identifier of task to update.
     * @param request Update specification with questions.
     * @param teacher Authenticated educator principal.
     * @return HTTP 200 with updated TaskResponse.
     */
    @PutMapping("/{id}")
    public ResponseEntity<TaskResponse> updateTask(
        @PathVariable("id") UUID taskId,
        @Valid @RequestBody CreateCustomTaskRequest request,
        @AuthenticationPrincipal User teacher
    ) {
        return ResponseEntity.ok(taskService.updateTask(taskId, request, teacher));
    }

    /**
     * @brief Deploys and assigns an existing task to designated student cohorts.
     *
     * @param taskId Identifier of task to assign.
     * @param request Assignment payload containing groupIds and due dates.
     * @param teacher Authenticated educator principal.
     * @return HTTP 200 OK.
     */
    @PostMapping("/{id}/assign")
    public ResponseEntity<Void> assignTask(
        @PathVariable("id") UUID taskId,
        @Valid @RequestBody AssignTaskRequest request,
        @AuthenticationPrincipal User teacher
    ) {
        taskService.assignTask(taskId, request, teacher);
        return ResponseEntity.ok().build();
    }

    /**
     * @brief Transfers active generation lease control to caller's device.
     *
     * @param deviceId Caller device identifier.
     * @param user Authenticated user principal.
     * @return HTTP 200 with success status payload.
     */
    @PostMapping("/takeover")
    public ResponseEntity<Map<String, Object>> takeoverGeneration(
        @RequestHeader(value = "X-Device-Id", required = false) String deviceId,
        @AuthenticationPrincipal User user
    ) {
        taskService.takeoverGeneration(user, deviceId);
        return ResponseEntity.ok(Map.of(
            "success", true,
            "message", "Generation control successfully transferred to this device."
        ));
    }

    /**
     * @brief Checks current AI task generation lock status for user and device.
     *
     * @param deviceId Caller device identifier.
     * @param user Authenticated user principal.
     * @return HTTP 200 with GenerationStatusResponse.
     */
    @GetMapping("/generation-status")
    public ResponseEntity<GenerationStatusResponse> getGenerationStatus(
        @RequestHeader(value = "X-Device-Id", required = false) String deviceId,
        @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(taskService.getGenerationStatus(user, deviceId));
    }

    /**
     * @brief Explains grammatical structures, vocabulary, and provides context translation for an English sentence.
     *
     * @param request Payload containing the target sentence, optional context, and CEFR level.
     * @param user Authenticated user principal.
     * @return HTTP 200 with ExplainSentenceResponse.
     */
    @PostMapping("/explain-sentence")
    public ResponseEntity<ExplainSentenceResponse> explainSentence(
        @Valid @RequestBody ExplainSentenceRequest request,
        @AuthenticationPrincipal User user
    ) {
        return ResponseEntity.ok(taskService.explainSentence(request, user));
    }
}
