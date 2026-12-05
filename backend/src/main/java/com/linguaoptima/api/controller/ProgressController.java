/**
 * @file ProgressController.java
 * @brief REST controller for tracking CEFR mastery, grammar gaps, and advancement level-ups.
 */
package com.linguaoptima.api.controller;

import com.linguaoptima.api.domain.User;
import com.linguaoptima.api.dto.response.ProgressResponse;
import com.linguaoptima.api.dto.response.UserResponse;
import com.linguaoptima.api.service.ProgressService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/**
 * @brief REST controller for tracking CEFR mastery, grammar gaps, and advancement level-ups.
 *
 * Exposes endpoints for student self-analytics, educator diagnostics, and CEFR level promotion.
 */
@RestController
@RequestMapping("/api/progress")
@RequiredArgsConstructor
public class ProgressController {

    private final ProgressService progressService;

    /**
     * @brief Fetches grammar topic mastery breakdown for authenticated student.
     *
     * @param student Authenticated student principal.
     * @return HTTP 200 with list of progress metrics across CEFR topics.
     */
    @GetMapping("/me")
    public ResponseEntity<List<ProgressResponse>> getMyProgress(@AuthenticationPrincipal User student) {
        return ResponseEntity.ok(progressService.getProgressForStudent(student.getId()));
    }

    /**
     * @brief Retrieves student progress history for educator review after verifying access.
     *
     * @param studentId Unique identifier of student.
     * @param requester Authenticated educator or administrator principal.
     * @return HTTP 200 with list of progress records.
     */
    @GetMapping("/student/{id}")
    public ResponseEntity<List<ProgressResponse>> getStudentProgress(
        @PathVariable("id") UUID studentId,
        @AuthenticationPrincipal User requester
    ) {
        return ResponseEntity.ok(progressService.getProgressForStudent(studentId, requester));
    }

    /**
     * @brief Aggregates progress metrics across all students in a cohort group after verifying ownership.
     *
     * @param groupId Unique identifier of group.
     * @param requester Authenticated educator or administrator principal.
     * @return HTTP 200 with aggregated topic mastery scores.
     */
    @GetMapping("/group/{id}")
    public ResponseEntity<List<ProgressResponse>> getGroupProgress(
        @PathVariable("id") UUID groupId,
        @AuthenticationPrincipal User requester
    ) {
        return ResponseEntity.ok(progressService.getGroupProgress(groupId, requester));
    }

    /**
     * @brief Fetches grammar topics with mastery below threshold (<60%) for the authenticated student.
     *
     * @param student Authenticated student principal.
     * @return HTTP 200 with list of knowledge gap progress records.
     */
    @GetMapping("/gaps")
    public ResponseEntity<List<ProgressResponse>> getMyGaps(@AuthenticationPrincipal User student) {
        return ResponseEntity.ok(progressService.getGapsForStudent(student.getId()));
    }

    /**
     * @brief Confirms promotion to the next suggested CEFR proficiency level.
     *
     * @param student Authenticated student principal.
     * @return HTTP 200 OK with the updated UserResponse DTO.
     */
    @PostMapping({"/level-up", "/level-up/confirm"})
    public ResponseEntity<UserResponse> confirmLevelUp(@AuthenticationPrincipal User student) {
        User updated = progressService.confirmLevelUp(student);
        return ResponseEntity.ok(UserResponse.fromEntity(updated));
    }
}
