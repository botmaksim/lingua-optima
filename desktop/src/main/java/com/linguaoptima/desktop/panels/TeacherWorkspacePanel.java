/**
 * @file TeacherWorkspacePanel.java
 * @brief Full Java Swing Educator workspace supporting cohorts, roster, task studio, grading overrides, reports, and curriculum.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.AuthModels.UserProfile;
import com.linguaoptima.client.dto.EducatorModels.*;
import com.linguaoptima.client.dto.SubmissionModels.*;
import com.linguaoptima.client.dto.TaskModels.*;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.DashboardAnalyticsHelper;
import com.linguaoptima.client.logic.TextMetricsHelper;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.CurriculumFileType;
import com.linguaoptima.client.model.enums.ClientEnums.DifficultyLevel;
import com.linguaoptima.client.model.enums.ClientEnums.TaskType;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

/**
 * @brief Multi-tab Java Swing Educator Portal powered by shared-client REST and analytics APIs.
 */
public class TeacherWorkspacePanel extends JPanel {
    private final AppSessionController sessionController;
    private final BackgroundTaskRunner runner;
    private final DialogService dialogs;

    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel statsGroupsLbl = new JLabel("0");
    private final JLabel statsStudentsLbl = new JLabel("0");
    private final JLabel statsSubmissionsLbl = new JLabel("0");
    private final JLabel statsAvgScoreLbl = new JLabel("0%");

    // Cohorts & Roster state
    private List<GroupSummary> groups = Collections.emptyList();
    private GroupSummary activeGroup;
    private final JComboBox<GroupSummary> groupSelector = new JComboBox<>();
    private final JTextField newGroupField = new JTextField(16);
    private final JButton createGroupBtn = ThemePalette.createPrimaryButton("Create Cohort");
    private final JButton deleteGroupBtn = ThemePalette.createSecondaryButton("Delete Cohort");
    private final JTextField studentEmailField = new JTextField(16);
    private final JButton addStudentBtn = ThemePalette.createPrimaryButton("Invite / Add Student");
    private final JButton removeStudentBtn = ThemePalette.createSecondaryButton("Remove Selected");
    private final JButton previewReportBtn = ThemePalette.createSecondaryButton("Preview Report");
    private final JButton exportCsvBtn = ThemePalette.createSecondaryButton("Export CSV");
    private final JButton exportPdfBtn = ThemePalette.createSecondaryButton("Export PDF");
    private final JButton refreshBtn = ThemePalette.createSecondaryButton("Refresh Data");

    private final DefaultTableModel rosterModel = readOnlyModel("ID", "Name / Alias", "Email", "CEFR", "Status");
    private final JTable rosterTable = new JTable(rosterModel);
    private final DefaultTableModel gradebookModel = readOnlyModel("Student", "Assignment", "Points", "%", "Status", "Comment", "Submission ID");
    private final JTable gradebookTable = new JTable(gradebookModel);
    private final JButton openGradebookSubBtn = ThemePalette.createPrimaryButton("Open & Edit Answer");
    private final DefaultTableModel groupProgressModel = readOnlyModel("Grammar Topic", "Attempts", "Errors", "Mastery %");
    private final JTable groupProgressTable = new JTable(groupProgressModel);
    private final DefaultTableModel groupLeaderboardModel = readOnlyModel("Rank", "Student Alias", "CEFR", "Tasks", "Avg %", "Weekly Pts");

    // Task Library & Assignment
    private List<TaskItem> loadedTasks = Collections.emptyList();
    private final DefaultTableModel libraryModel = readOnlyModel("Title / Topic", "Type", "CEFR", "Template", "Teacher Task");
    private final JTable libraryTable = new JTable(libraryModel);
    private final JComboBox<TaskType> customTypeBox = new JComboBox<>(TaskType.values());
    private final JComboBox<CefrLevel> customCefrBox = new JComboBox<>(CefrLevel.values());
    private final JTextField customTopicField = new JTextField("Mixed Conditionals");
    private final JTextArea customContentArea = new JTextArea(4, 30);
    private final JTextField previewTopicField = new JTextField("Academic Transitions");
    private final JButton previewAiBtn = ThemePalette.createSecondaryButton("AI Preview & Save Template");
    private final JButton createCustomBtn = ThemePalette.createPrimaryButton("Publish Custom Task");
    private final JButton assignTaskBtn = ThemePalette.createPrimaryButton("Assign to Cohort");
    private final JComboBox<GroupSummary> transferTargetBox = new JComboBox<>();
    private final JButton transferTaskBtn = ThemePalette.createSecondaryButton("Transfer Task");
    private final JButton cloneTemplateBtn = ThemePalette.createSecondaryButton("Clone Template");

    // Submissions & Overrides
    private List<SubmissionResult> loadedSubmissions = Collections.emptyList();
    private SubmissionResult activeInspectedSub;
    private final DefaultTableModel submissionsModel = readOnlyModel("ID", "Student", "Topic", "Type", "Score", "Overridden");
    private final JTable submissionsTable = new JTable(submissionsModel);
    private final SubmissionReviewPanel reviewInspector = new SubmissionReviewPanel();
    private final JSpinner overrideScoreSpinner = new JSpinner(new SpinnerNumberModel(85.0, 0.0, 100.0, 1.0));
    private final JTextField overrideFeedbackField = new JTextField(24);
    private final JButton saveOverrideBtn = ThemePalette.createPrimaryButton("Save Score Override");

    // Custom Curriculum
    private List<CustomCurriculumItem> curriculumItems = Collections.emptyList();
    private final DefaultTableModel curriculumModel = readOnlyModel("ID", "Topic / Category", "Type", "Content Preview");
    private final JTable curriculumTable = new JTable(curriculumModel);
    private final JTextField currTopicField = new JTextField("Formal Essay Connectors");
    private final JComboBox<CurriculumFileType> currTypeBox = new JComboBox<>(CurriculumFileType.values());
    private final JTextArea currContentArea = new JTextArea(3, 30);
    private final JButton addCurriculumBtn = ThemePalette.createPrimaryButton("Add Curriculum Note");
    private final JButton deleteCurriculumBtn = ThemePalette.createSecondaryButton("Delete Note");
    private final JButton uploadCurriculumBtn = ThemePalette.createSecondaryButton("Upload TXT / PDF");

    /**
     * @brief Constructs the Educator workspace bound to shared AppSessionController.
     * @param sessionController Shared session state coordinator.
     * @param runner Background task runner.
     * @param dialogs UI dialog helper.
     */
    public TeacherWorkspacePanel(
        AppSessionController sessionController,
        BackgroundTaskRunner runner,
        DialogService dialogs
    ) {
        this.sessionController = sessionController;
        this.runner = runner;
        this.dialogs = dialogs;

        setLayout(new BorderLayout(0, 10));
        setBackground(ThemePalette.BG_SURFACE);
        setBorder(new EmptyBorder(12, 14, 12, 14));
        reviewInspector.setTeacherEditable(true);

        add(buildHeaderStrip(), BorderLayout.NORTH);

        tabs.addTab("Cohorts & Roster", buildCohortsTab());
        tabs.addTab("Task Studio & Library", buildTaskStudioTab());
        tabs.addTab("Submissions & Grading", buildSubmissionsTab());
        tabs.addTab("Curriculum & Corpus", buildCurriculumTab());
        add(tabs, BorderLayout.CENTER);

        wireListeners();
    }

    private JPanel buildHeaderStrip() {
        JPanel card = ThemePalette.createCard(new BorderLayout(12, 8));
        JPanel titleBox = new JPanel(new GridLayout(2, 1));
        titleBox.setOpaque(false);
        JLabel title = new JLabel("Educator Studio · Cohort Management & Grading");
        title.setFont(ThemePalette.FONT_TITLE);
        title.setForeground(ThemePalette.TEXT_MAIN);
        JLabel sub = new JLabel("Create study groups, author or AI-generate exercises, inspect OCR essays, and export analytics.");
        sub.setFont(ThemePalette.FONT_SMALL);
        sub.setForeground(ThemePalette.TEXT_MUTED);
        titleBox.add(title);
        titleBox.add(sub);

        JPanel kpis = new JPanel(new GridLayout(1, 4, 8, 0));
        kpis.setOpaque(false);
        kpis.add(statPill("Cohorts", statsGroupsLbl));
        kpis.add(statPill("Students", statsStudentsLbl));
        kpis.add(statPill("Submissions", statsSubmissionsLbl));
        kpis.add(statPill("Avg Score", statsAvgScoreLbl));

        card.add(titleBox, BorderLayout.WEST);
        card.add(kpis, BorderLayout.CENTER);
        card.add(refreshBtn, BorderLayout.EAST);
        return card;
    }

    private static JPanel statPill(String label, JLabel value) {
        JPanel p = new JPanel(new GridLayout(2, 1));
        p.setBackground(ThemePalette.BG_SUBTLE);
        p.setBorder(new EmptyBorder(6, 10, 6, 10));
        JLabel l = new JLabel(label);
        l.setFont(ThemePalette.FONT_SMALL);
        l.setForeground(ThemePalette.TEXT_MUTED);
        value.setFont(ThemePalette.FONT_SUBTITLE);
        value.setForeground(ThemePalette.TEXT_MAIN);
        p.add(l);
        p.add(value);
        return p;
    }

    private JPanel buildCohortsTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(ThemePalette.BG_SURFACE);
        panel.setBorder(new EmptyBorder(8, 4, 4, 4));

        // Top controls bar
        JPanel controlsCard = ThemePalette.createCard(new GridLayout(2, 1, 0, 8));
        JPanel row1 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        row1.setOpaque(false);
        row1.add(new JLabel("Active Cohort:"));
        groupSelector.setPreferredSize(new Dimension(210, 28));
        row1.add(groupSelector);
        row1.add(previewReportBtn);
        row1.add(exportCsvBtn);
        row1.add(exportPdfBtn);
        row1.add(deleteGroupBtn);

        JPanel row2 = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        row2.setOpaque(false);
        row2.add(new JLabel("New Cohort Name:"));
        row2.add(newGroupField);
        row2.add(createGroupBtn);
        row2.add(Box.createHorizontalStrut(12));
        row2.add(new JLabel("Student Email:"));
        row2.add(studentEmailField);
        row2.add(addStudentBtn);
        row2.add(removeStudentBtn);

        controlsCard.add(row1);
        controlsCard.add(row2);

        // Tables area
        JPanel gradebookPanel = new JPanel(new BorderLayout(0, 6));
        JPanel gbBar = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 2));
        gbBar.add(openGradebookSubBtn);
        gradebookPanel.add(gbBar, BorderLayout.NORTH);
        gradebookPanel.add(new JScrollPane(gradebookTable), BorderLayout.CENTER);

        JTabbedPane innerTabs = new JTabbedPane();
        innerTabs.addTab("Enrolled Roster", new JScrollPane(rosterTable));
        innerTabs.addTab("Cohort Gradebook (Points)", gradebookPanel);
        innerTabs.addTab("Cohort Weak Topics", new JScrollPane(groupProgressTable));
        innerTabs.addTab("Cohort Leaderboard", new JScrollPane(new JTable(groupLeaderboardModel)));

        panel.add(controlsCard, BorderLayout.NORTH);
        panel.add(innerTabs, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildTaskStudioTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(ThemePalette.BG_SURFACE);
        panel.setBorder(new EmptyBorder(8, 4, 4, 4));

        JPanel formCard = ThemePalette.createCard(new BorderLayout(10, 8));
        JPanel fields = new JPanel(new GridLayout(3, 4, 8, 6));
        fields.setOpaque(false);
        customCefrBox.setSelectedItem(CefrLevel.B2);
        fields.add(new JLabel("Task Type:"));
        fields.add(customTypeBox);
        fields.add(new JLabel("CEFR Level:"));
        fields.add(customCefrBox);
        fields.add(new JLabel("Topic Title:"));
        fields.add(customTopicField);
        fields.add(new JLabel("AI Preview Topic:"));
        fields.add(previewTopicField);
        fields.add(new JLabel("Transfer Cohort:"));
        fields.add(transferTargetBox);
        fields.add(new JLabel("Content / Prompt:"));
        fields.add(new JLabel(" "));

        customContentArea.setLineWrap(true);
        customContentArea.setWrapStyleWord(true);
        customContentArea.setText("Write an analytical paragraph on technology in classrooms.");

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        btnRow.setOpaque(false);
        btnRow.add(createCustomBtn);
        btnRow.add(previewAiBtn);
        btnRow.add(assignTaskBtn);
        btnRow.add(transferTaskBtn);
        btnRow.add(cloneTemplateBtn);

        formCard.add(fields, BorderLayout.NORTH);
        formCard.add(new JScrollPane(customContentArea), BorderLayout.CENTER);
        formCard.add(btnRow, BorderLayout.SOUTH);

        panel.add(formCard, BorderLayout.NORTH);
        panel.add(new JScrollPane(libraryTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildSubmissionsTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(ThemePalette.BG_SURFACE);
        panel.setBorder(new EmptyBorder(8, 4, 4, 4));

        JPanel overrideBar = ThemePalette.createCard(new FlowLayout(FlowLayout.LEFT, 8, 2));
        overrideBar.add(new JLabel("Teacher Override Score (%):"));
        overrideBar.add(overrideScoreSpinner);
        overrideBar.add(new JLabel("Educator Feedback:"));
        overrideBar.add(overrideFeedbackField);
        overrideBar.add(saveOverrideBtn);

        JSplitPane split = new JSplitPane(
            JSplitPane.HORIZONTAL_SPLIT,
            new JScrollPane(submissionsTable),
            reviewInspector
        );
        split.setDividerLocation(420);

        panel.add(overrideBar, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildCurriculumTab() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(ThemePalette.BG_SURFACE);
        panel.setBorder(new EmptyBorder(8, 4, 4, 4));

        JPanel formCard = ThemePalette.createCard(new BorderLayout(8, 8));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        top.setOpaque(false);
        top.add(new JLabel("Rule Topic:"));
        top.add(currTopicField);
        top.add(new JLabel("Category:"));
        top.add(currTypeBox);
        top.add(addCurriculumBtn);
        top.add(uploadCurriculumBtn);
        top.add(deleteCurriculumBtn);

        currContentArea.setLineWrap(true);
        currContentArea.setWrapStyleWord(true);
        currContentArea.setText("Use 'Furthermore' and 'Consequently' for cohesive formal essays.");

        formCard.add(top, BorderLayout.NORTH);
        formCard.add(new JScrollPane(currContentArea), BorderLayout.CENTER);

        panel.add(formCard, BorderLayout.NORTH);
        panel.add(new JScrollPane(curriculumTable), BorderLayout.CENTER);
        return panel;
    }

    private void wireListeners() {
        refreshBtn.addActionListener(e -> refreshAllData());
        groupSelector.addActionListener(e -> loadSelectedGroupDetails());
        createGroupBtn.addActionListener(e -> handleCreateGroup());
        deleteGroupBtn.addActionListener(e -> handleDeleteGroup());
        addStudentBtn.addActionListener(e -> handleAddStudent());
        removeStudentBtn.addActionListener(e -> handleRemoveStudent());
        openGradebookSubBtn.addActionListener(e -> handleOpenGradebookSubmission());
        previewReportBtn.addActionListener(e -> handlePreviewReport());
        exportCsvBtn.addActionListener(e -> handleExportReport("CSV"));
        exportPdfBtn.addActionListener(e -> handleExportReport("PDF"));

        createCustomBtn.addActionListener(e -> handleCreateCustomTask());
        previewAiBtn.addActionListener(e -> handlePreviewAndSaveTemplate());
        assignTaskBtn.addActionListener(e -> handleAssignTask());
        transferTaskBtn.addActionListener(e -> handleTransferTask());
        cloneTemplateBtn.addActionListener(e -> handleCloneTemplate());

        submissionsTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                inspectSelectedSubmission();
            }
        });
        saveOverrideBtn.addActionListener(e -> handleSaveOverride());

        addCurriculumBtn.addActionListener(e -> handleAddCurriculum());
        deleteCurriculumBtn.addActionListener(e -> handleDeleteCurriculum());
        uploadCurriculumBtn.addActionListener(e -> handleUploadCurriculum());
    }

    /**
     * @brief Reloads educator groups, tasks, submissions, and curriculum from backend APIs.
     */
    public void refreshAllData() {
        runner.runAsync(() -> {
            var api = sessionController.getApiClient();
            List<GroupSummary> fetchedGroups = api.getGroups();
            List<TaskItem> fetchedTasks = api.getTasks();
            List<SubmissionResult> fetchedSubs = api.getTeacherSubmissions();
            List<CustomCurriculumItem> fetchedCurr = api.getCustomCurriculum(null);
            return new Object[]{fetchedGroups, fetchedTasks, fetchedSubs, fetchedCurr};
        }, data -> {
            @SuppressWarnings("unchecked")
            List<GroupSummary> g = (List<GroupSummary>) data[0];
            @SuppressWarnings("unchecked")
            List<TaskItem> t = (List<TaskItem>) data[1];
            @SuppressWarnings("unchecked")
            List<SubmissionResult> s = (List<SubmissionResult>) data[2];
            @SuppressWarnings("unchecked")
            List<CustomCurriculumItem> c = (List<CustomCurriculumItem>) data[3];

            this.groups = g != null ? g : Collections.emptyList();
            this.loadedTasks = t != null ? t : Collections.emptyList();
            this.loadedSubmissions = s != null ? s : Collections.emptyList();
            this.curriculumItems = c != null ? c : Collections.emptyList();

            bindSummaryKpis();
            repopulateGroups();
            repopulateTasks();
            repopulateSubmissions();
            repopulateCurriculum();
            loadSelectedGroupDetails();
        }, err -> dialogs.showError(this, "Educator Sync Failed", err.getMessage()));
    }

    private void bindSummaryKpis() {
        DashboardAnalyticsHelper.EducatorSummary summary = DashboardAnalyticsHelper.summarizeEducator(groups, loadedSubmissions);
        statsGroupsLbl.setText(String.valueOf(summary.groupCount));
        statsStudentsLbl.setText(String.valueOf(summary.totalStudents));
        statsSubmissionsLbl.setText(String.valueOf(summary.totalSubmissions));
        statsAvgScoreLbl.setText(summary.avgScorePercent + "%");
    }

    private void repopulateGroups() {
        GroupSummary prev = (GroupSummary) groupSelector.getSelectedItem();
        groupSelector.removeAllItems();
        transferTargetBox.removeAllItems();
        for (GroupSummary g : groups) {
            groupSelector.addItem(g);
            transferTargetBox.addItem(g);
        }
        if (prev != null) {
            for (GroupSummary g : groups) {
                if (g.id != null && g.id.equals(prev.id)) {
                    groupSelector.setSelectedItem(g);
                    break;
                }
            }
        }
    }

    private void loadSelectedGroupDetails() {
        GroupSummary selected = (GroupSummary) groupSelector.getSelectedItem();
        if (selected == null || selected.id == null) {
            activeGroup = null;
            rosterModel.setRowCount(0);
            gradebookModel.setRowCount(0);
            groupProgressModel.setRowCount(0);
            groupLeaderboardModel.setRowCount(0);
            return;
        }
        runner.runAsync(() -> {
            var api = sessionController.getApiClient();
            GroupSummary detail = api.getGroup(selected.id);
            List<ProgressEntry> progress = api.getGroupProgress(selected.id);
            List<LeaderboardEntry> board = api.getGroupLeaderboard(selected.id);
            GroupReport report = api.getGroupReportPreview(selected.id, null, null);
            return new Object[]{detail, progress, board, report};
        }, data -> {
            this.activeGroup = (GroupSummary) data[0];
            @SuppressWarnings("unchecked")
            List<ProgressEntry> prog = (List<ProgressEntry>) data[1];
            @SuppressWarnings("unchecked")
            List<LeaderboardEntry> board = (List<LeaderboardEntry>) data[2];
            GroupReport report = (GroupReport) data[3];

            rosterModel.setRowCount(0);
            if (activeGroup != null && activeGroup.students != null) {
                for (UserProfile m : activeGroup.students) {
                    rosterModel.addRow(new Object[]{
                        m.id,
                        m.bestDisplayName(),
                        m.email,
                        m.cefrLevel != null ? m.cefrLevel.name() : "—",
                        "ENROLLED"
                    });
                }
            }
            if (activeGroup != null && activeGroup.pendingStudents != null) {
                for (UserProfile m : activeGroup.pendingStudents) {
                    rosterModel.addRow(new Object[]{
                        m.id,
                        m.bestDisplayName(),
                        m.email,
                        m.cefrLevel != null ? m.cefrLevel.name() : "—",
                        "PENDING"
                    });
                }
            }

            gradebookModel.setRowCount(0);
            if (report != null && report.homeworkReports != null) {
                for (HomeworkReport hw : report.homeworkReports) {
                    if (hw.studentResults == null) {
                        continue;
                    }
                    String topic = hw.grammarTopic != null ? hw.grammarTopic : "Assignment";
                    for (StudentHomeworkResult res : hw.studentResults) {
                        String pct = res.percentage != null ? Math.round(res.percentage) + "%" : "-";
                        gradebookModel.addRow(new Object[]{
                            res.studentName != null ? res.studentName : "Student",
                            topic,
                            TextMetricsHelper.formatPointsOutOf(res.score, res.totalPoints),
                            pct,
                            res.status != null ? res.status : "PENDING",
                            res.teacherComment != null ? res.teacherComment : "",
                            res.submissionId != null ? res.submissionId : ""
                        });
                    }
                }
            }

            groupProgressModel.setRowCount(0);
            if (prog != null) {
                for (ProgressEntry p : prog) {
                    int pct = (int) Math.round(p.masteryScore <= 1.0 ? p.masteryScore * 100 : p.masteryScore);
                    groupProgressModel.addRow(new Object[]{p.grammarTopic, p.totalAttempts, p.errorCount, pct + "%"});
                }
            }

            groupLeaderboardModel.setRowCount(0);
            if (board != null) {
                int rank = 1;
                for (LeaderboardEntry row : board) {
                    groupLeaderboardModel.addRow(new Object[]{
                        row.rank > 0 ? row.rank : rank++,
                        row.displayAlias,
                        row.cefrLevel != null ? row.cefrLevel.name() : "—",
                        row.completedTasks,
                        Math.round(row.averageScore) + "%",
                        Math.round(row.weeklyScore)
                    });
                }
            }
        }, err -> dialogs.showError(this, "Cohort Load Error", err.getMessage()));
    }

    private void repopulateTasks() {
        libraryModel.setRowCount(0);
        for (TaskItem t : loadedTasks) {
            libraryModel.addRow(new Object[]{
                t.grammarTopic != null ? t.grammarTopic : TextMetricsHelper.truncate(t.content, 48),
                t.type != null ? t.type.name() : "—",
                t.cefrLevel != null ? t.cefrLevel.name() : "—",
                t.isTemplate ? "Yes" : "No",
                Boolean.TRUE.equals(t.isTeacherTask) ? "Yes" : "No"
            });
        }
    }

    private void repopulateSubmissions() {
        submissionsModel.setRowCount(0);
        for (SubmissionResult s : loadedSubmissions) {
            submissionsModel.addRow(new Object[]{
                s.id,
                s.studentName != null ? s.studentName : "Student",
                s.grammarTopic != null ? s.grammarTopic : "Exercise",
                s.submissionType != null ? s.submissionType.name() : "TEXT",
                TextMetricsHelper.formatScorePercent(s.score, s.effectiveScore),
                s.overrideScore != null ? "Yes" : "No"
            });
        }
    }

    private void repopulateCurriculum() {
        curriculumModel.setRowCount(0);
        for (CustomCurriculumItem item : curriculumItems) {
            curriculumModel.addRow(new Object[]{
                item.id,
                item.title,
                item.curriculumType != null ? item.curriculumType : "RULE",
                TextMetricsHelper.truncate(item.content, 65)
            });
        }
    }

    private void handleCreateGroup() {
        String name = newGroupField.getText().trim();
        if (name.isEmpty()) {
            dialogs.showError(this, "Validation", "Enter a cohort name.");
            return;
        }
        runner.runAsync(() -> sessionController.getApiClient().createGroup(name), g -> {
            newGroupField.setText("");
            dialogs.showInfo(this, "Cohort Created", "Created cohort: " + g.name);
            refreshAllData();
        }, err -> dialogs.showError(this, "Create Failed", err.getMessage()));
    }

    private void handleDeleteGroup() {
        GroupSummary sel = (GroupSummary) groupSelector.getSelectedItem();
        if (sel == null || sel.id == null) {
            return;
        }
        if (!dialogs.confirm(this, "Delete Cohort", "Delete cohort \"" + sel.name + "\" and all enrollments?")) {
            return;
        }
        runner.runAsync(() -> {
            sessionController.getApiClient().deleteGroup(sel.id);
            return null;
        }, v -> refreshAllData(), err -> dialogs.showError(this, "Delete Failed", err.getMessage()));
    }

    private void handleAddStudent() {
        GroupSummary sel = (GroupSummary) groupSelector.getSelectedItem();
        String email = studentEmailField.getText().trim();
        if (sel == null || !TextMetricsHelper.isValidEmail(email)) {
            dialogs.showError(this, "Invalid Input", "Select a cohort and enter a valid student email.");
            return;
        }
        runner.runAsync(() -> {
            sessionController.getApiClient().addStudentToGroup(sel.id, email);
            return null;
        }, v -> {
            studentEmailField.setText("");
            dialogs.showInfo(this, "Invitation Sent", "Invited " + email + " to " + sel.name + ".");
            loadSelectedGroupDetails();
        }, err -> dialogs.showError(this, "Invite Failed", err.getMessage()));
    }

    private void handleRemoveStudent() {
        GroupSummary sel = (GroupSummary) groupSelector.getSelectedItem();
        int row = rosterTable.getSelectedRow();
        if (sel == null || row < 0) {
            dialogs.showError(this, "Selection Required", "Select a student row from the roster.");
            return;
        }
        String studentId = String.valueOf(rosterModel.getValueAt(row, 0));
        runner.runAsync(() -> {
            sessionController.getApiClient().removeStudentFromGroup(sel.id, studentId);
            return null;
        }, v -> loadSelectedGroupDetails(), err -> dialogs.showError(this, "Remove Failed", err.getMessage()));
    }

    private void handlePreviewReport() {
        GroupSummary sel = (GroupSummary) groupSelector.getSelectedItem();
        if (sel == null) {
            return;
        }
        runner.runAsync(() -> sessionController.getApiClient().getGroupReportPreview(sel.id, null, null), rep -> {
            String msg = "Cohort: " + rep.groupName + "\nStudents: " + rep.activeStudentCount
                + "\nHomeworks: " + (rep.homeworkReports != null ? rep.homeworkReports.size() : 0);
            dialogs.showInfo(this, "Report Preview", msg);
        }, err -> dialogs.showError(this, "Preview Failed", err.getMessage()));
    }

    private void handleExportReport(String format) {
        GroupSummary sel = (GroupSummary) groupSelector.getSelectedItem();
        if (sel == null) {
            return;
        }
        String ext = "PDF".equals(format) ? ".pdf" : ".csv";
        File out = dialogs.chooseSaveFile(this, "cohort-" + sel.name.replaceAll("\\s+", "_") + ext);
        if (out == null) {
            return;
        }
        runner.runAsync(() -> {
            byte[] bytes = sessionController.getApiClient().downloadGroupReport(sel.id, format, null, null);
            Files.write(out.toPath(), bytes);
            return out.getAbsolutePath();
        }, path -> dialogs.showInfo(this, "Export Complete", "Saved " + format + " report to:\n" + path),
            err -> dialogs.showError(this, "Export Failed", err.getMessage()));
    }

    private void handleCreateCustomTask() {
        CreateCustomTaskPayload payload = new CreateCustomTaskPayload();
        payload.taskType = (TaskType) customTypeBox.getSelectedItem();
        payload.cefrLevel = (CefrLevel) customCefrBox.getSelectedItem();
        payload.grammarTopic = customTopicField.getText().trim();
        payload.content = customContentArea.getText().trim();
        if (payload.taskType != null && payload.taskType.isQuestionDriven()) {
            CustomQuestionPayload q = new CustomQuestionPayload();
            q.questionText = payload.content.isEmpty() ? "Complete the academic sentence." : payload.content;
            q.options = List.of("A", "B", "C", "D");
            q.correctAnswer = "A";
            payload.questions = List.of(q);
        }
        runner.runAsync(() -> sessionController.getApiClient().createCustomTask(payload), task -> {
            dialogs.showInfo(this, "Task Published", "Created task ID: " + task.id);
            refreshAllData();
        }, err -> dialogs.showError(this, "Task Creation Failed", err.getMessage()));
    }

    private void handlePreviewAndSaveTemplate() {
        TaskGenerateParams params = new TaskGenerateParams();
        params.taskType = (TaskType) customTypeBox.getSelectedItem();
        params.cefrLevel = (CefrLevel) customCefrBox.getSelectedItem();
        params.difficulty = DifficultyLevel.MEDIUM;
        params.numberOfQuestions = 5;
        params.grammarTopic = previewTopicField.getText().trim();
        params.ecoMode = true;
        runner.runAsync(() -> {
            TaskItem preview = sessionController.getApiClient().previewTask(params);
            sessionController.getApiClient().saveTemplate(params);
            return preview;
        }, saved -> {
            dialogs.showInfo(this, "Template Saved", "Previewed and saved AI template for " + saved.grammarTopic);
            refreshAllData();
        }, err -> dialogs.showError(this, "AI Preview Failed", err.getMessage()));
    }

    private void handleAssignTask() {
        TaskItem selectedTask = selectedTask();
        GroupSummary selGroup = (GroupSummary) groupSelector.getSelectedItem();
        if (selectedTask == null || selGroup == null) {
            dialogs.showError(this, "Selection Required", "Select a cohort and a task from the library table.");
            return;
        }
        AssignTaskPayload payload = new AssignTaskPayload();
        payload.groupIds = List.of(selGroup.id);
        payload.maxAttempts = 2;
        runner.runAsync(() -> {
            sessionController.getApiClient().assignTask(selectedTask.id, payload);
            return null;
        }, v -> dialogs.showInfo(this, "Assigned", "Assigned task to " + selGroup.name + "."),
            err -> dialogs.showError(this, "Assign Failed", err.getMessage()));
    }

    private void handleTransferTask() {
        TaskItem selectedTask = selectedTask();
        GroupSummary source = (GroupSummary) groupSelector.getSelectedItem();
        GroupSummary target = (GroupSummary) transferTargetBox.getSelectedItem();
        if (selectedTask == null || source == null || target == null) {
            dialogs.showError(this, "Selection Required", "Select source cohort, target cohort, and task.");
            return;
        }
        TransferTaskPayload payload = new TransferTaskPayload();
        payload.targetGroupId = target.id;
        runner.runAsync(() -> {
            sessionController.getApiClient().transferTask(source.id, selectedTask.id, payload);
            return null;
        }, v -> dialogs.showInfo(this, "Transferred", "Transferred task to " + target.name + "."),
            err -> dialogs.showError(this, "Transfer Failed", err.getMessage()));
    }

    private void handleCloneTemplate() {
        TaskItem selectedTask = selectedTask();
        if (selectedTask == null) {
            dialogs.showError(this, "Selection Required", "Select a task row to clone.");
            return;
        }
        runner.runAsync(() -> sessionController.getApiClient().cloneTemplate(selectedTask.id), cloned -> {
            dialogs.showInfo(this, "Cloned", "Cloned task into " + cloned.id);
            refreshAllData();
        }, err -> dialogs.showError(this, "Clone Failed", err.getMessage()));
    }

    private TaskItem selectedTask() {
        int row = libraryTable.getSelectedRow();
        return row >= 0 && row < loadedTasks.size() ? loadedTasks.get(row) : null;
    }

    private void handleOpenGradebookSubmission() {
        int row = gradebookTable.getSelectedRow();
        if (row < 0) {
            dialogs.showError(this, "Selection Required", "Select a gradebook entry with a student submission.");
            return;
        }
        String subId = String.valueOf(gradebookModel.getValueAt(row, 6));
        if (subId.isBlank()) {
            dialogs.showError(this, "No Submission", "This student has not submitted this assignment yet.");
            return;
        }
        runner.runAsync(() -> sessionController.getApiClient().getSubmissionById(subId), sub -> {
            bindSubmissionInspector(sub);
            tabs.setSelectedIndex(2);
        }, err -> dialogs.showError(this, "Load Failed", err.getMessage()));
    }

    private void inspectSelectedSubmission() {
        int row = submissionsTable.getSelectedRow();
        if (row < 0 || row >= loadedSubmissions.size()) {
            return;
        }
        bindSubmissionInspector(loadedSubmissions.get(row));
    }

    private void bindSubmissionInspector(SubmissionResult sub) {
        this.activeInspectedSub = sub;
        reviewInspector.displaySubmission(sub);
        double effective = sub.effectiveScore != null ? sub.effectiveScore : (sub.score != null ? sub.score : 0.0);
        overrideScoreSpinner.setValue(Math.max(0.0, Math.min(100.0, effective)));
        overrideFeedbackField.setText(sub.teacherComment != null ? sub.teacherComment : "");
    }

    private void handleSaveOverride() {
        SubmissionResult sub = activeInspectedSub;
        if (sub == null) {
            int row = submissionsTable.getSelectedRow();
            if (row >= 0 && row < loadedSubmissions.size()) {
                sub = loadedSubmissions.get(row);
            }
        }
        if (sub == null) {
            dialogs.showError(this, "Selection Required", "Select a submission row to override.");
            return;
        }
        final String targetId = sub.id;
        OverridePayload payload = new OverridePayload();
        payload.overrideScore = ((Number) overrideScoreSpinner.getValue()).doubleValue();
        payload.feedback = overrideFeedbackField.getText().trim();
        payload.teacherComment = payload.feedback;
        List<SubmissionItem> editedItems = reviewInspector.exportEditedItems();
        if (!editedItems.isEmpty()) {
            payload.items = editedItems;
        }
        runner.runAsync(() -> sessionController.getApiClient().overrideScore(targetId, payload), updated -> {
            dialogs.showInfo(this, "Grade Overridden", "Saved teacher override score.");
            bindSubmissionInspector(updated);
            refreshAllData();
        }, err -> dialogs.showError(this, "Override Failed", err.getMessage()));
    }

    private void handleAddCurriculum() {
        CreateCustomCurriculumPayload payload = new CreateCustomCurriculumPayload();
        payload.title = currTopicField.getText().trim();
        payload.curriculumType = ((CurriculumFileType) currTypeBox.getSelectedItem()).name();
        payload.content = currContentArea.getText().trim();
        if (payload.title.isEmpty() || payload.content.isEmpty()) {
            dialogs.showError(this, "Validation", "Provide both a topic and rule content.");
            return;
        }
        runner.runAsync(() -> sessionController.getApiClient().createCustomCurriculum(payload), created -> {
            dialogs.showInfo(this, "Saved", "Added custom curriculum rule: " + created.title);
            refreshAllData();
        }, err -> dialogs.showError(this, "Save Failed", err.getMessage()));
    }

    private void handleDeleteCurriculum() {
        int row = curriculumTable.getSelectedRow();
        if (row < 0 || row >= curriculumItems.size()) {
            dialogs.showError(this, "Selection Required", "Select a curriculum row to delete.");
            return;
        }
        String id = curriculumItems.get(row).id;
        runner.runAsync(() -> {
            sessionController.getApiClient().deleteCustomCurriculum(id);
            return null;
        }, v -> refreshAllData(), err -> dialogs.showError(this, "Delete Failed", err.getMessage()));
    }

    private void handleUploadCurriculum() {
        File[] files = dialogs.chooseOpenFiles(this, "Upload Curriculum File (.txt / .pdf)");
        if (files == null || files.length == 0) {
            return;
        }
        File f = files[0];
        String type = ((CurriculumFileType) currTypeBox.getSelectedItem()).name();
        String topic = currTopicField.getText().trim();
        runner.runAsync(() -> {
            byte[] bytes = Files.readAllBytes(f.toPath());
            String mime = f.getName().toLowerCase().endsWith(".pdf") ? "application/pdf" : "text/plain";
            return sessionController.getApiClient().uploadCurriculumFile(f.getName(), mime, bytes, type, topic);
        }, uploaded -> {
            dialogs.showInfo(this, "Uploaded", "Indexed curriculum file: " + uploaded.fileName);
            refreshAllData();
        }, err -> dialogs.showError(this, "Upload Failed", err.getMessage()));
    }

    private static DefaultTableModel readOnlyModel(Object... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    // Package-private accessors for deterministic headless unit tests
    JTextField getNewGroupField() { return newGroupField; }
    JButton getCreateGroupBtn() { return createGroupBtn; }
    JButton getDeleteGroupBtn() { return deleteGroupBtn; }
    JTextField getStudentEmailField() { return studentEmailField; }
    JButton getAddStudentBtn() { return addStudentBtn; }
    JButton getRemoveStudentBtn() { return removeStudentBtn; }
    JButton getPreviewReportBtn() { return previewReportBtn; }
    JButton getExportCsvBtn() { return exportCsvBtn; }
    JButton getCreateCustomBtn() { return createCustomBtn; }
    JButton getPreviewAiBtn() { return previewAiBtn; }
    JButton getAssignTaskBtn() { return assignTaskBtn; }
    JButton getTransferTaskBtn() { return transferTaskBtn; }
    JButton getCloneTemplateBtn() { return cloneTemplateBtn; }
    JButton getSaveOverrideBtn() { return saveOverrideBtn; }
    JButton getAddCurriculumBtn() { return addCurriculumBtn; }
    JButton getDeleteCurriculumBtn() { return deleteCurriculumBtn; }
    JTextField getCurrTopicField() { return currTopicField; }
    JButton getUploadCurriculumBtn() { return uploadCurriculumBtn; }
    JTable getRosterTable() { return rosterTable; }
    JTable getGradebookTable() { return gradebookTable; }
    JButton getOpenGradebookSubBtn() { return openGradebookSubBtn; }
    SubmissionReviewPanel getReviewInspector() { return reviewInspector; }
    JTable getLibraryTable() { return libraryTable; }
    JTable getSubmissionsTable() { return submissionsTable; }
    JTable getCurriculumTable() { return curriculumTable; }
    JLabel getStatsGroupsLbl() { return statsGroupsLbl; }
}
