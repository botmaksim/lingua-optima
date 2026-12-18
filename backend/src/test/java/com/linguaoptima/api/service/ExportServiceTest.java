/**
 * @file ExportServiceTest.java
 * @brief Unit and slice test suite for ExportService.
 */
package com.linguaoptima.api.service;

import com.linguaoptima.api.domain.Group;
import com.linguaoptima.api.domain.GroupStudent;
import com.linguaoptima.api.domain.ProgressRecord;
import com.linguaoptima.api.domain.Submission;
import com.linguaoptima.api.domain.Task;
import com.linguaoptima.api.domain.TaskAssignment;
import com.linguaoptima.api.domain.User;
import com.linguaoptima.api.domain.enums.AssignmentStatus;
import com.linguaoptima.api.domain.enums.CefrLevel;
import com.linguaoptima.api.domain.enums.Role;
import com.linguaoptima.api.domain.enums.SubmissionType;
import com.linguaoptima.api.domain.enums.TaskType;
import com.linguaoptima.api.dto.response.GroupReportResponse;
import com.linguaoptima.api.domain.TeacherStudentAlias;
import com.linguaoptima.api.exception.ForbiddenException;
import com.linguaoptima.api.repository.GroupRepository;
import com.linguaoptima.api.repository.GroupStudentRepository;
import com.linguaoptima.api.repository.GroupTaskRepository;
import com.linguaoptima.api.repository.ProgressRecordRepository;
import com.linguaoptima.api.repository.SubmissionRepository;
import com.linguaoptima.api.repository.TaskAssignmentRepository;
import com.linguaoptima.api.repository.TeacherStudentAliasRepository;
import com.linguaoptima.api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * @brief Unit and slice test suite for ExportService.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ExportServiceTest {

    @Mock
    private GroupRepository groupRepository;
    @Mock
    private GroupStudentRepository groupStudentRepository;
    @Mock
    private GroupTaskRepository groupTaskRepository;
    @Mock
    private SubmissionRepository submissionRepository;
    @Mock
    private ProgressRecordRepository progressRecordRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private TaskAssignmentRepository taskAssignmentRepository;
    @Mock
    private TeacherStudentAliasRepository teacherStudentAliasRepository;

    @InjectMocks
    private ExportService exportService;

    private User teacher;
    private User otherTeacher;
    private User student;
    private Group group;

    @BeforeEach
    void setUp() {
        teacher = User.builder().id(UUID.randomUUID()).fullName("Professor Smith").role(Role.TEACHER).build();
        otherTeacher = User.builder().id(UUID.randomUUID()).role(Role.TEACHER).build();
        student = User.builder().id(UUID.randomUUID()).fullName("Student Sam").email("sam@lingua.com").cefrLevel(CefrLevel.B1).build();
        group = Group.builder().id(UUID.randomUUID()).name("Group 1").teacher(teacher).build();
    }

    /**
     * @brief Verifies unit test scenario: generate group report csv and pdf with homework assignments and submissions.
     */
    @Test
    void testGenerateGroupReportCsvAndPdf() {
        GroupStudent gs = GroupStudent.builder().group(group).student(student).isActive(true).build();
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(groupStudentRepository.findByGroupIdAndIsActiveTrue(group.getId())).thenReturn(List.of(gs));

        Task task = Task.builder()
            .id(UUID.randomUUID())
            .grammarTopic("Past Simple")
            .type(TaskType.MCQ)
            .cefrLevel(CefrLevel.B1)
            .totalPoints(100)
            .createdAt(LocalDateTime.now())
            .build();

        TaskAssignment a1 = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(task)
            .student(student)
            .assignedBy(teacher)
            .status(AssignmentStatus.SUBMITTED)
            .attemptsUsed(1)
            .maxAttempts(1)
            .dueDate(LocalDateTime.now().plusDays(2))
            .createdAt(LocalDateTime.now())
            .build();

        Submission sub = Submission.builder()
            .assignment(a1)
            .student(student)
            .submissionType(SubmissionType.TEXT)
            .aiScore(85.0)
            .overrideScore(90.0)
            .teacherComment("Well done! Excellent comprehension of irregular past forms and very thorough syntactic accuracy throughout the whole task.")
            .aiFeedback("Good effort. 9 out of 10 correct.")
            .submittedAt(LocalDateTime.now())
            .build();

        when(submissionRepository.findActiveGroupSubmissions(group.getId())).thenReturn(List.of(sub));
        when(taskAssignmentRepository.findByStudentIdsWithTaskAndStudent(List.of(student.getId()))).thenReturn(List.of(a1));

        byte[] csv = exportService.generateGroupReport(group.getId(), "csv", teacher);
        assertNotNull(csv);
        assertTrue(csv.length > 0);

        byte[] pdf = exportService.generateGroupReport(group.getId(), "pdf", teacher);
        assertNotNull(pdf);
        assertTrue(pdf.length > 0);

        GroupReportResponse preview = exportService.getGroupReportData(group.getId(), teacher);
        assertNotNull(preview);
        assertEquals(group.getName(), preview.getGroupName());
        assertEquals(1, preview.getHomeworkReports().size());
        assertEquals("Past Simple", preview.getHomeworkReports().get(0).getGrammarTopic());
    }

    /**
     * @brief Verifies unit test scenario: generate group report with overdue and pending homework assignments without submissions.
     */
    @Test
    void testGenerateGroupReportWithOverdueAndPendingAssignments() {
        User student2 = User.builder().id(UUID.randomUUID()).fullName("Student Alice").email("alice@lingua.com").cefrLevel(CefrLevel.B2).build();
        GroupStudent gs1 = GroupStudent.builder().group(group).student(student).isActive(true).build();
        GroupStudent gs2 = GroupStudent.builder().group(group).student(student2).isActive(true).build();

        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(groupStudentRepository.findByGroupIdAndIsActiveTrue(group.getId())).thenReturn(List.of(gs1, gs2));

        Task task1 = Task.builder()
            .id(UUID.randomUUID())
            .grammarTopic("Conditionals")
            .type(TaskType.GAP_FILL)
            .cefrLevel(CefrLevel.B2)
            .totalPoints(50)
            .build();

        TaskAssignment aOverdue = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(task1)
            .student(student)
            .assignedBy(teacher)
            .status(AssignmentStatus.PENDING)
            .attemptsUsed(0)
            .maxAttempts(1)
            .dueDate(LocalDateTime.now().minusDays(1)) // Overdue!
            .build();

        TaskAssignment aPending = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(task1)
            .student(student2)
            .assignedBy(teacher)
            .status(AssignmentStatus.PENDING)
            .attemptsUsed(0)
            .maxAttempts(0) // Unlimited
            .dueDate(LocalDateTime.now().plusDays(3)) // Future
            .build();

        Task task2 = Task.builder()
            .id(UUID.randomUUID())
            .grammarTopic("Relative Clauses")
            .type(TaskType.MCQ)
            .cefrLevel(CefrLevel.B1)
            .totalPoints(100)
            .build();

        TaskAssignment aOnlyStudent1 = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(task2)
            .student(student)
            .assignedBy(teacher)
            .status(AssignmentStatus.PENDING)
            .build();

        when(submissionRepository.findActiveGroupSubmissions(group.getId())).thenReturn(List.of());
        when(taskAssignmentRepository.findByStudentIdsWithTaskAndStudent(List.of(student.getId(), student2.getId())))
            .thenReturn(List.of(aOverdue, aPending, aOnlyStudent1));

        byte[] pdf = exportService.generateGroupReport(group.getId(), "pdf", teacher);
        assertNotNull(pdf);
        assertTrue(pdf.length > 0);

        byte[] csv = exportService.generateGroupReport(group.getId(), "csv", teacher);
        assertNotNull(csv);
        assertTrue(csv.length > 0);
    }

    /**
     * @brief Verifies unit test scenario: generate group report with null teacher and empty assignments.
     */
    @Test
    void testGenerateGroupReportWithNullTeacherAndEmptyAssignments() {
        Group nullTeacherGroup = Group.builder().id(UUID.randomUUID()).name("No Teacher Group").teacher(null).build();
        User student2 = User.builder().id(UUID.randomUUID()).fullName("Student Bob").email("bob@lingua.com").cefrLevel(CefrLevel.A2).build();
        GroupStudent gs = GroupStudent.builder().group(nullTeacherGroup).student(student2).isActive(true).build();

        when(groupRepository.findById(nullTeacherGroup.getId())).thenReturn(Optional.of(nullTeacherGroup));
        when(groupStudentRepository.findByGroupIdAndIsActiveTrue(nullTeacherGroup.getId())).thenReturn(List.of(gs));
        when(submissionRepository.findActiveGroupSubmissions(nullTeacherGroup.getId())).thenReturn(List.of());
        when(taskAssignmentRepository.findByStudentIdsWithTaskAndStudent(List.of(student2.getId()))).thenReturn(List.of());

        User admin = User.builder().id(UUID.randomUUID()).role(Role.ADMIN).build();
        byte[] csv = exportService.generateGroupReport(nullTeacherGroup.getId(), "csv", admin);
        assertNotNull(csv);
        byte[] pdf = exportService.generateGroupReport(nullTeacherGroup.getId(), "pdf", admin);
        assertNotNull(pdf);
    }

    /**
     * @brief Verifies unit test scenario: generate group report forbidden.
     */
    @Test
    void testGenerateGroupReportForbidden() {
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        assertThrows(ForbiddenException.class, () -> exportService.generateGroupReport(group.getId(), "csv", otherTeacher));
    }

    /**
     * @brief Verifies unit test scenario: generate student report csv and pdf with topic mastery and submissions.
     */
    @Test
    void testGenerateStudentReportCsvAndPdf() {
        ProgressRecord pr = ProgressRecord.builder().student(student).grammarTopic("Passive").totalAttempts(5).masteryScore(0.8).build();
        when(groupRepository.findByTeacher(teacher)).thenReturn(List.of(group));
        when(groupStudentRepository.existsByGroupIdAndStudentIdAndIsActiveTrue(group.getId(), student.getId())).thenReturn(true);
        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(progressRecordRepository.findByStudent(student)).thenReturn(List.of(pr));

        Task task = Task.builder()
            .id(UUID.randomUUID())
            .grammarTopic("Passive Voice")
            .type(TaskType.REWRITE)
            .totalPoints(100)
            .build();
        TaskAssignment assignment = TaskAssignment.builder()
            .task(task)
            .student(student)
            .build();

        Submission sub = Submission.builder()
            .assignment(assignment)
            .student(student)
            .submissionType(SubmissionType.TEXT)
            .aiScore(88.0)
            .teacherComment("Good syntax")
            .submittedAt(LocalDateTime.now())
            .build();

        when(submissionRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId())).thenReturn(List.of(sub));

        byte[] csv = exportService.generateStudentReport(student.getId(), "csv", teacher);
        assertNotNull(csv);
        assertTrue(csv.length > 0);

        byte[] pdf = exportService.generateStudentReport(student.getId(), "pdf", teacher);
        assertNotNull(pdf);
        assertTrue(pdf.length > 0);

        User admin = User.builder().id(UUID.randomUUID()).role(Role.ADMIN).build();
        byte[] adminPdf = exportService.generateStudentReport(student.getId(), "pdf", admin);
        assertNotNull(adminPdf);

        byte[] selfPdf = exportService.generateStudentReport(student.getId(), "pdf", student);
        assertNotNull(selfPdf);
    }

    /**
     * @brief Verifies unit test scenario: generate student report with empty records and empty submissions.
     */
    @Test
    void testGenerateStudentReportWithEmptyRecordsAndSubmissions() {
        when(groupRepository.findByTeacher(teacher)).thenReturn(List.of(group));
        when(groupStudentRepository.existsByGroupIdAndStudentIdAndIsActiveTrue(group.getId(), student.getId())).thenReturn(true);
        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(progressRecordRepository.findByStudent(student)).thenReturn(List.of());
        when(submissionRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId())).thenReturn(List.of());

        byte[] pdf = exportService.generateStudentReport(student.getId(), "pdf", teacher);
        assertNotNull(pdf);
        byte[] csv = exportService.generateStudentReport(student.getId(), "csv", teacher);
        assertNotNull(csv);
    }

    /**
     * @brief Verifies unit test scenario: generate student report forbidden when teacher does not teach student.
     */
    @Test
    void testGenerateStudentReportForbidden() {
        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(groupRepository.findByTeacher(otherTeacher)).thenReturn(List.of());
        assertThrows(ForbiddenException.class,
            () -> exportService.generateStudentReport(student.getId(), "csv", otherTeacher));
    }

    /**
     * @brief Verifies unit test scenario: group not found throws.
     */
    @Test
    void testGroupNotFoundThrows() {
        UUID id = UUID.randomUUID();
        when(groupRepository.findById(id)).thenReturn(Optional.empty());
        assertThrows(com.linguaoptima.api.exception.ResourceNotFoundException.class,
            () -> exportService.generateGroupReport(id, "csv", teacher));
    }

    /**
     * @brief Verifies unit test scenario: student not found throws.
     */
    @Test
    void testStudentNotFoundThrows() {
        UUID id = UUID.randomUUID();
        when(userRepository.findById(id)).thenReturn(Optional.empty());
        assertThrows(com.linguaoptima.api.exception.ResourceNotFoundException.class,
            () -> exportService.generateStudentReport(id, "csv", teacher));
    }

    /**
     * @brief Verifies unit test scenario: CSV and PDF generation failure handling when repository throws during iteration.
     */
    @Test
    void testExportExceptionHandling() {
        GroupStudent brokenGs = GroupStudent.builder().group(group).student(null).isActive(true).build();
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(groupStudentRepository.findByGroupIdAndIsActiveTrue(group.getId())).thenReturn(List.of(brokenGs));

        assertThrows(RuntimeException.class, () -> exportService.generateGroupReport(group.getId(), "csv", teacher));
        assertThrows(RuntimeException.class, () -> exportService.generateGroupReport(group.getId(), "pdf", teacher));
        assertThrows(RuntimeException.class, () -> exportService.generateGroupCsv(GroupReportResponse.builder().build()));
        assertThrows(RuntimeException.class, () -> exportService.generateGroupPdf(GroupReportResponse.builder().build()));

        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(groupRepository.findByTeacher(teacher)).thenReturn(List.of(group));
        when(groupStudentRepository.existsByGroupIdAndStudentIdAndIsActiveTrue(group.getId(), student.getId())).thenReturn(true);
        when(progressRecordRepository.findByStudent(student)).thenReturn(java.util.Collections.singletonList(null));
        when(submissionRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId())).thenReturn(List.of());
        assertThrows(RuntimeException.class, () -> exportService.generateStudentReport(student.getId(), "csv", teacher));
        assertThrows(RuntimeException.class, () -> exportService.generateStudentReport(student.getId(), "pdf", teacher));
    }

    /**
     * @brief Verifies date filtering (from, to, since, until), long feedback truncation, and null attribute fallbacks.
     */
    @Test
    void testExportService_DateFilteringAndLongFeedback() {
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime from = now.minusDays(5);
        LocalDateTime to = now.plusDays(5);

        Task customTask = Task.builder()
            .id(UUID.randomUUID())
            .grammarTopic("Reported Speech")
            .type(TaskType.MCQ)
            .cefrLevel(null)
            .totalPoints(null)
            .build();

        TaskAssignment customAssignment = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(customTask)
            .student(student)
            .assignedBy(teacher)
            .dueDate(now.plusDays(1))
            .status(AssignmentStatus.SUBMITTED)
            .createdAt(now)
            .build();

        Submission longFeedbackSub = Submission.builder()
            .id(UUID.randomUUID())
            .assignment(customAssignment)
            .student(student)
            .submissionType(null)
            .aiScore(80.0)
            .submittedAt(now)
            .teacherComment(null)
            .aiFeedback("This is an exceptionally comprehensive diagnostic review designed specifically to exceed ninety characters in length to verify ellipsis truncation.")
            .build();

        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        GroupStudent activeGs = GroupStudent.builder().group(group).student(student).isActive(true).build();
        when(groupStudentRepository.findByGroupIdAndIsActiveTrue(group.getId())).thenReturn(List.of(activeGs));
        when(taskAssignmentRepository.findByStudentIdsWithTaskAndStudent(List.of(student.getId()))).thenReturn(List.of(customAssignment));
        when(submissionRepository.findActiveGroupSubmissions(group.getId())).thenReturn(List.of(longFeedbackSub));
        when(submissionRepository.findByAssignmentId(customAssignment.getId())).thenReturn(List.of(longFeedbackSub));

        // 1. Both from and to
        GroupReportResponse repBoth = exportService.getGroupReportData(group.getId(), from, to, teacher);
        assertNotNull(repBoth);
        byte[] csvBoth = exportService.generateGroupCsv(repBoth);
        assertNotNull(csvBoth);
        byte[] pdfBoth = exportService.generateGroupPdf(repBoth);
        assertNotNull(pdfBoth);

        // 2. Only from
        GroupReportResponse repFrom = exportService.getGroupReportData(group.getId(), from, null, teacher);
        assertNotNull(repFrom);
        assertNotNull(exportService.generateGroupPdf(repFrom));

        // 3. Only to
        GroupReportResponse repTo = exportService.getGroupReportData(group.getId(), null, to, teacher);
        assertNotNull(repTo);
        assertNotNull(exportService.generateGroupPdf(repTo));

        // 4. Student report with long feedback and nulls
        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(groupRepository.findByTeacher(teacher)).thenReturn(List.of(group));
        when(groupStudentRepository.existsByGroupIdAndStudentIdAndIsActiveTrue(group.getId(), student.getId())).thenReturn(true);
        when(progressRecordRepository.findByStudent(student)).thenReturn(List.of());
        when(submissionRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId())).thenReturn(List.of(longFeedbackSub));

        byte[] studentCsv = exportService.generateStudentReport(student.getId(), "csv", teacher);
        assertNotNull(studentCsv);
        byte[] studentPdf = exportService.generateStudentReport(student.getId(), "pdf", teacher);
        assertNotNull(studentPdf);
    }

    @Test
    void testGroupAndStudentReports_WithCustomAliases() {
        TeacherStudentAlias alias = TeacherStudentAlias.builder()
            .teacher(teacher)
            .student(student)
            .customName("Alias Alice")
            .build();
        when(teacherStudentAliasRepository.findByTeacherId(teacher.getId())).thenReturn(List.of(alias));
        when(teacherStudentAliasRepository.findByTeacherIdAndStudentId(teacher.getId(), student.getId()))
            .thenReturn(Optional.of(alias));

        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        GroupStudent activeGs = GroupStudent.builder().group(group).student(student).isActive(true).build();
        when(groupStudentRepository.findByGroupIdAndIsActiveTrue(group.getId())).thenReturn(List.of(activeGs));
        when(taskAssignmentRepository.findByStudentIdsWithTaskAndStudent(List.of(student.getId()))).thenReturn(List.of());
        when(submissionRepository.findActiveGroupSubmissions(group.getId())).thenReturn(List.of());

        GroupReportResponse rep = exportService.getGroupReportData(group.getId(), null, null, teacher);
        assertNotNull(rep);
        assertEquals(1, rep.getStudentSummaries().size());
        assertEquals("Alias Alice", rep.getStudentSummaries().get(0).getStudentName());

        byte[] csv = exportService.generateGroupCsv(rep);
        assertNotNull(csv);
        assertTrue(new String(csv).contains("Alias Alice"));

        byte[] pdf = exportService.generateGroupPdf(rep);
        assertNotNull(pdf);

        when(userRepository.findById(student.getId())).thenReturn(Optional.of(student));
        when(groupRepository.findByTeacher(teacher)).thenReturn(List.of(group));
        when(groupStudentRepository.existsByGroupIdAndStudentIdAndIsActiveTrue(group.getId(), student.getId())).thenReturn(true);
        when(progressRecordRepository.findByStudent(student)).thenReturn(List.of());
        when(submissionRepository.findByStudentIdOrderBySubmittedAtDesc(student.getId())).thenReturn(List.of());

        byte[] studentCsv = exportService.generateStudentReport(student.getId(), "csv", teacher);
        assertNotNull(studentCsv);
        assertTrue(new String(studentCsv).contains(student.getFullName()));
    }

    @Test
    void testGroupReportFiltersNonCohortTasksAndComputesScaledPoints() {
        GroupStudent gs = GroupStudent.builder().group(group).student(student).isActive(true).build();
        when(groupRepository.findById(group.getId())).thenReturn(Optional.of(group));
        when(groupStudentRepository.findByGroupIdAndIsActiveTrue(group.getId())).thenReturn(List.of(gs));

        Task cohortTask = Task.builder()
            .id(UUID.randomUUID())
            .grammarTopic("Conditionals")
            .type(TaskType.MCQ)
            .cefrLevel(CefrLevel.B2)
            .totalPoints(50)
            .build();
        Task outsideTask = Task.builder().id(UUID.randomUUID()).grammarTopic("Outside Practice").build();

        com.linguaoptima.api.domain.GroupTask gt = com.linguaoptima.api.domain.GroupTask.builder()
            .group(group)
            .task(cohortTask)
            .build();
        when(groupTaskRepository.findByGroupIdWithTask(group.getId())).thenReturn(List.of(gt));

        TaskAssignment cohortAssign = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(cohortTask)
            .student(student)
            .assignedBy(teacher)
            .status(AssignmentStatus.SUBMITTED)
            .attemptsUsed(1)
            .maxAttempts(1)
            .build();
        TaskAssignment outsideAssign = TaskAssignment.builder()
            .id(UUID.randomUUID())
            .task(outsideTask)
            .student(student)
            .build();

        Submission cohortSub = Submission.builder()
            .id(UUID.randomUUID())
            .assignment(cohortAssign)
            .student(student)
            .aiScore(80.0)
            .overrideScore(80.0)
            .isLate(true)
            .submittedAt(LocalDateTime.now())
            .build();
        Submission outsideSub = Submission.builder()
            .id(UUID.randomUUID())
            .assignment(outsideAssign)
            .student(student)
            .aiScore(10.0)
            .submittedAt(LocalDateTime.now())
            .build();

        when(submissionRepository.findActiveGroupSubmissions(group.getId())).thenReturn(List.of(cohortSub, outsideSub));
        when(taskAssignmentRepository.findByStudentIdsWithTaskAndStudent(List.of(student.getId()))).thenReturn(List.of(cohortAssign));

        GroupReportResponse report = exportService.getGroupReportData(group.getId(), teacher);
        assertEquals(1, report.getTotalSubmissionsCount());
        assertEquals(80.0, report.getGroupAverageScore());
        GroupReportResponse.StudentHomeworkResultDto res = report.getHomeworkReports().get(0).getStudentResults().get(0);
        assertEquals(40.0, res.getScore());
        assertEquals(50, res.getTotalPoints());
        assertEquals(80.0, res.getPercentage());
        assertEquals(cohortSub.getId(), res.getSubmissionId());
        assertEquals(80.0, res.getOverrideScore());
        assertTrue(Boolean.TRUE.equals(res.getIsLate()));
    }
}
