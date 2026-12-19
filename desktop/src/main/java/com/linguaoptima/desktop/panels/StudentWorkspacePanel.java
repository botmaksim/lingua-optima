/**
 * @file StudentWorkspacePanel.java
 * @brief Complete Java Swing Student workspace covering Dashboard, AI Generator, Task Solver, Essay/OCR, CAT, Progress, Leaderboard, and Review.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.AuthModels.UserProfile;
import com.linguaoptima.client.dto.EducatorModels.*;
import com.linguaoptima.client.dto.SubmissionModels.*;
import com.linguaoptima.client.dto.TaskModels.*;
import com.linguaoptima.client.logic.*;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.DifficultyLevel;
import com.linguaoptima.client.model.enums.ClientEnums.TaskType;
import com.linguaoptima.client.net.HttpTransport.MultipartPart;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * @brief Multi-tab Java Swing Student Workspace tightly powered by shared-client logic engines.
 */
public class StudentWorkspacePanel extends JPanel {
    private final AppSessionController sessionController;
    private final OfflineDraftStore draftStore;
    private final BackgroundTaskRunner runner;
    private final DialogService dialogs;

    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel heroTitle = new JLabel("Hello, Learner!");
    private final JLabel heroFocus = new JLabel("Focus: Sync your exercises below.");
    private final JLabel pendingStat = new JLabel("0");
    private final JLabel gradedStat = new JLabel("0");
    private final JLabel masteryStat = new JLabel("0%");
    private final JButton levelUpBtn = ThemePalette.createPrimaryButton("Confirm CEFR Level Up");

    // Tasks & Dashboard
    private List<TaskItem> loadedTasks = Collections.emptyList();
    private List<GroupInvitation> loadedInvitations = Collections.emptyList();
    private final DefaultTableModel tasksModel = readOnlyModel(
        "Topic", "Type", "CEFR", "Status", "Due / Attempts", "Assigned By"
    );
    private final JTable tasksTable = new JTable(tasksModel);
    private final JComboBox<GroupInvitation> invitationBox = new JComboBox<>();
    private final JPanel invitationBanner = ThemePalette.createCard(new BorderLayout(8, 0));
    private final JButton acceptInviteBtn = ThemePalette.createPrimaryButton("Accept Invite");
    private final JButton declineInviteBtn = ThemePalette.createSecondaryButton("Decline");
    private final JButton openTaskBtn = ThemePalette.createPrimaryButton("Open Selected Task");
    private final JButton viewSubmissionBtn = ThemePalette.createSecondaryButton("View Review");
    private final JButton refreshAllBtn = ThemePalette.createSecondaryButton("Refresh");

    // Generator controls
    private final JComboBox<CefrLevel> genCefrBox = new JComboBox<>(CefrLevel.values());
    private final JComboBox<TaskType> genTypeBox = new JComboBox<>(TaskType.values());
    private final JComboBox<DifficultyLevel> genDiffBox = new JComboBox<>(DifficultyLevel.values());
    private final JSpinner genCountSpinner = new JSpinner(new SpinnerNumberModel(5, 1, 20, 1));
    private final JComboBox<String> genTopicBox = new JComboBox<>(new String[]{"Conditionals & Mixed Hypotheticals", "Passive Voice & Modals", "Reported Speech", "Academic Vocabulary"});
    private final JComboBox<String> genDomainBox = new JComboBox<>(new String[]{"General", "Academic", "Business", "Technology", "Everyday Life"});
    private final JComboBox<AIProvider> genProviderBox = new JComboBox<>(AIProvider.values());
    private final JComboBox<String> genModelBox = new JComboBox<>();
    private final JCheckBox ecoModeBox = new JCheckBox("Eco Mode (Fast Token-Saver)", true);
    private final JTextArea customRuleArea = new JTextArea(3, 30);
    private final JButton generateBtn = ThemePalette.createPrimaryButton("Generate AI Exercise");
    private final JButton gapPracticeBtn = ThemePalette.createSecondaryButton("Target Weakest Gap");

    // Embedded Solver & Review
    private final TaskSolverPanel solverPanel;
    private final SubmissionReviewPanel reviewPanel = new SubmissionReviewPanel();

    // Essay & OCR & Speaking
    private final JTextField essayTopicField = new JTextField("Technology and Academic Focus");
    private final JTextArea essayArea = new JTextArea(12, 45);
    private final JLabel essayWordLabel = new JLabel("Words: 0");
    private final JButton saveEssayDraftBtn = ThemePalette.createSecondaryButton("Save Offline Draft");
    private final JButton submitEssayBtn = ThemePalette.createPrimaryButton("Evaluate Essay");
    private final JButton uploadOcrBtn = ThemePalette.createSecondaryButton("Upload Homework Photos (Zero-Retention OCR)");
    private final JButton retryOfflineBtn = ThemePalette.createSecondaryButton("Retry Queued (0)");

    // Adaptive CAT session
    private AdaptiveSession activeSession;
    private QuestionItem currentCatQuestion;
    private final JLabel catStatusLabel = new JLabel("No active CAT session.");
    private final JLabel catDifficultyLabel = new JLabel("Adaptive Tier: 2 / 4");
    private final JTextArea catQuestionArea = new JTextArea(4, 40);
    private final JTextField catAnswerField = new JTextField();
    private final JButton catStartBtn = ThemePalette.createPrimaryButton("Start / Resume CAT");
    private final JButton catSubmitAnsBtn = ThemePalette.createPrimaryButton("Submit Answer");
    private final JButton catCompleteBtn = ThemePalette.createSecondaryButton("Finish & Score");

    // Progress & Leaderboard
    private List<GroupSummary> studentGroups = Collections.emptyList();
    private final DefaultTableModel progressModel = readOnlyModel("Grammar Topic", "Attempts", "Errors", "Mastery %");
    private final DefaultTableModel leaderboardModel = readOnlyModel("Rank", "Student Alias", "CEFR", "Tasks", "Avg %", "Weekly Pts");
    private final JComboBox<String> groupSelectBox = new JComboBox<>();
    private ProgressEntry weakestGap;

    /**
     * @brief Constructs a full StudentWorkspacePanel bound to shared client engines.
     * @param sessionController Shared session state coordinator.
     * @param draftStore Shared local offline draft persistence.
     * @param runner Background task runner.
     * @param dialogs UI dialog helper.
     */
    public StudentWorkspacePanel(
        AppSessionController sessionController,
        OfflineDraftStore draftStore,
        BackgroundTaskRunner runner,
        DialogService dialogs
    ) {
        this.sessionController = sessionController;
        this.draftStore = draftStore;
        this.runner = runner;
        this.dialogs = dialogs;

        this.solverPanel = new TaskSolverPanel(
            sessionController,
            draftStore,
            runner,
            dialogs,
            result -> {
                reviewPanel.displaySubmission(result);
                tabs.setSelectedComponent(reviewPanel);
                refreshAllData();
            }
        );

        setLayout(new BorderLayout(10, 10));
        setBackground(ThemePalette.BG_SURFACE);
        setBorder(new EmptyBorder(10, 12, 10, 12));

        add(buildHeroHeader(), BorderLayout.NORTH);

        tabs.addTab("Dashboard & Tasks", buildDashboardTab());
        tabs.addTab("AI Generator", buildGeneratorTab());
        tabs.addTab("Task Solver", solverPanel);
        tabs.addTab("Essay & Photo OCR", buildEssayAndOcrTab());
        tabs.addTab("Adaptive CAT", buildAdaptiveTab());
        tabs.addTab("Progress & Leaderboard", buildProgressTab());
        tabs.addTab("AI Review", reviewPanel);
        add(tabs, BorderLayout.CENTER);

        wireEvents();
        syncProviderModels();
        restoreEssayDraft();
    }

    private JPanel buildHeroHeader() {
        JPanel hero = new JPanel(new BorderLayout(12, 8));
        hero.setBackground(ThemePalette.BG_HERO);
        hero.setBorder(new EmptyBorder(14, 18, 14, 18));

        JPanel left = new JPanel();
        left.setLayout(new BoxLayout(left, BoxLayout.Y_AXIS));
        left.setOpaque(false);
        heroTitle.setFont(ThemePalette.FONT_TITLE);
        heroTitle.setForeground(Color.WHITE);
        heroFocus.setFont(ThemePalette.FONT_BODY);
        heroFocus.setForeground(new Color(0xCBD5E1));
        left.add(heroTitle);
        left.add(Box.createVerticalStrut(4));
        left.add(heroFocus);

        JPanel stats = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 0));
        stats.setOpaque(false);
        stats.add(metricPill("Pending", pendingStat));
        stats.add(metricPill("Graded", gradedStat));
        stats.add(metricPill("Mastery", masteryStat));
        levelUpBtn.setVisible(false);
        stats.add(levelUpBtn);

        hero.add(left, BorderLayout.CENTER);
        hero.add(stats, BorderLayout.EAST);
        return hero;
    }

    private JPanel buildDashboardTab() {
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBackground(ThemePalette.BG_SURFACE);
        root.setBorder(new EmptyBorder(8, 0, 0, 0));

        // Invitations banner (shown only when pending group invites exist)
        invitationBanner.setVisible(false);
        JPanel invRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        invRight.setOpaque(false);
        invRight.add(acceptInviteBtn);
        invRight.add(declineInviteBtn);
        invitationBanner.add(new JLabel("Pending Cohort Invitation:"), BorderLayout.WEST);
        invitationBanner.add(invitationBox, BorderLayout.CENTER);
        invitationBanner.add(invRight, BorderLayout.EAST);
        root.add(invitationBanner, BorderLayout.NORTH);

        tasksTable.setRowHeight(25);
        tasksTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        root.add(new JScrollPane(tasksTable), BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        actions.setOpaque(false);
        actions.add(openTaskBtn);
        actions.add(viewSubmissionBtn);
        actions.add(refreshAllBtn);
        root.add(actions, BorderLayout.SOUTH);
        return root;
    }

    private JPanel buildGeneratorTab() {
        JPanel card = ThemePalette.createCard(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(6, 6, 6, 6);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 0.5;

        genCefrBox.setSelectedItem(CefrLevel.B2);
        genDiffBox.setSelectedItem(DifficultyLevel.MEDIUM);
        genTopicBox.setEditable(true);
        genModelBox.setEditable(true);
        genProviderBox.setSelectedItem(AIProvider.OPENROUTER);

        addPair(card, c, 0, "CEFR Level", genCefrBox, "Task Format", genTypeBox);
        addPair(card, c, 1, "Difficulty", genDiffBox, "Question Count", genCountSpinner);
        addPair(card, c, 2, "Grammar / Topic", genTopicBox, "Domain Context", genDomainBox);
        addPair(card, c, 3, "AI Engine", genProviderBox, "Model Slug", genModelBox);

        c.gridy = 8; c.gridx = 0; c.gridwidth = 2;
        ecoModeBox.setBackground(ThemePalette.BG_CARD);
        card.add(ecoModeBox, c);

        c.gridy = 9;
        card.add(new JLabel("Custom Grammar Rule or Target Instructions (Optional)"), c);
        c.gridy = 10;
        customRuleArea.setLineWrap(true);
        customRuleArea.setWrapStyleWord(true);
        card.add(new JScrollPane(customRuleArea), c);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        btns.setOpaque(false);
        btns.add(generateBtn);
        btns.add(gapPracticeBtn);
        c.gridy = 11;
        card.add(btns, c);

        JPanel outer = new JPanel(new BorderLayout());
        outer.setOpaque(false);
        outer.setBorder(new EmptyBorder(8, 0, 0, 0));
        outer.add(card, BorderLayout.NORTH);
        return outer;
    }

    private JPanel buildEssayAndOcrTab() {
        JPanel root = new JPanel(new BorderLayout(10, 10));
        root.setBackground(ThemePalette.BG_SURFACE);
        root.setBorder(new EmptyBorder(8, 0, 0, 0));

        JPanel essayCard = ThemePalette.createCard(new BorderLayout(8, 8));
        JPanel topRow = new JPanel(new BorderLayout(8, 0));
        topRow.setOpaque(false);
        topRow.add(new JLabel("Essay Prompt / Title:"), BorderLayout.WEST);
        essayTopicField.setBorder(ThemePalette.inputBorder());
        topRow.add(essayTopicField, BorderLayout.CENTER);
        topRow.add(essayWordLabel, BorderLayout.EAST);
        essayCard.add(topRow, BorderLayout.NORTH);

        essayArea.setLineWrap(true);
        essayArea.setWrapStyleWord(true);
        essayArea.setFont(ThemePalette.FONT_BODY);
        essayCard.add(new JScrollPane(essayArea), BorderLayout.CENTER);

        JPanel bottomBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        bottomBar.setOpaque(false);
        bottomBar.add(submitEssayBtn);
        bottomBar.add(saveEssayDraftBtn);
        bottomBar.add(uploadOcrBtn);
        bottomBar.add(retryOfflineBtn);
        essayCard.add(bottomBar, BorderLayout.SOUTH);

        root.add(essayCard, BorderLayout.CENTER);
        return root;
    }

    private JPanel buildAdaptiveTab() {
        JPanel card = ThemePalette.createCard(new BorderLayout(10, 10));
        JPanel hdr = new JPanel(new BorderLayout());
        hdr.setOpaque(false);
        catStatusLabel.setFont(ThemePalette.FONT_SUBTITLE);
        catDifficultyLabel.setForeground(ThemePalette.PRIMARY);
        hdr.add(catStatusLabel, BorderLayout.WEST);
        hdr.add(catDifficultyLabel, BorderLayout.EAST);
        card.add(hdr, BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(8, 8));
        center.setOpaque(false);
        catQuestionArea.setEditable(false);
        catQuestionArea.setLineWrap(true);
        catQuestionArea.setWrapStyleWord(true);
        catQuestionArea.setFont(ThemePalette.FONT_BODY);
        catAnswerField.setBorder(ThemePalette.inputBorder());
        center.add(new JScrollPane(catQuestionArea), BorderLayout.CENTER);
        center.add(catAnswerField, BorderLayout.SOUTH);
        card.add(center, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        footer.setOpaque(false);
        footer.add(catStartBtn);
        footer.add(catSubmitAnsBtn);
        footer.add(catCompleteBtn);
        card.add(footer, BorderLayout.SOUTH);
        updateCatButtons();

        JPanel wrap = new JPanel(new BorderLayout());
        wrap.setOpaque(false);
        wrap.setBorder(new EmptyBorder(8, 0, 0, 0));
        wrap.add(card, BorderLayout.NORTH);
        return wrap;
    }

    private JPanel buildProgressTab() {
        JTable progTable = new JTable(progressModel);
        progTable.setRowHeight(24);
        JTable lbTable = new JTable(leaderboardModel);
        lbTable.setRowHeight(24);

        JPanel progCard = ThemePalette.createCard(new BorderLayout(6, 6));
        progCard.add(new JLabel("Grammar Topic Mastery Breakdown"), BorderLayout.NORTH);
        progCard.add(new JScrollPane(progTable), BorderLayout.CENTER);

        JPanel lbCard = ThemePalette.createCard(new BorderLayout(6, 6));
        JPanel lbHdr = new JPanel(new BorderLayout(8, 0));
        lbHdr.setOpaque(false);
        lbHdr.add(new JLabel("Privacy-Scoped Cohort Leaderboard:"), BorderLayout.WEST);
        lbHdr.add(groupSelectBox, BorderLayout.CENTER);
        lbCard.add(lbHdr, BorderLayout.NORTH);
        lbCard.add(new JScrollPane(lbTable), BorderLayout.CENTER);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, progCard, lbCard);
        split.setResizeWeight(0.52);
        split.setBorder(new EmptyBorder(8, 0, 0, 0));

        JPanel root = new JPanel(new BorderLayout());
        root.setOpaque(false);
        root.add(split, BorderLayout.CENTER);
        return root;
    }

    private void wireEvents() {
        refreshAllBtn.addActionListener(e -> refreshAllData());
        openTaskBtn.addActionListener(e -> openSelectedTask());
        viewSubmissionBtn.addActionListener(e -> viewSelectedSubmission());
        acceptInviteBtn.addActionListener(e -> handleInviteAction(true));
        declineInviteBtn.addActionListener(e -> handleInviteAction(false));
        levelUpBtn.addActionListener(e -> handleLevelUpConfirm());

        genProviderBox.addActionListener(e -> syncProviderModels());
        generateBtn.addActionListener(e -> handleGenerateTask(false));
        gapPracticeBtn.addActionListener(e -> handleGenerateTask(true));

        essayArea.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { updateEssayWordCount(); }
            @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { updateEssayWordCount(); }
            @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { updateEssayWordCount(); }
        });
        saveEssayDraftBtn.addActionListener(e -> {
            if (draftStore != null) {
                draftStore.saveDraft("essay", essayArea.getText());
                dialogs.showInfo(this, "Draft Saved", "Essay draft stored locally in offline cache.");
            }
        });
        submitEssayBtn.addActionListener(e -> handleEssaySubmit());
        uploadOcrBtn.addActionListener(e -> handleOcrUpload());
        retryOfflineBtn.addActionListener(e -> retryQueuedSubmissions());

        catStartBtn.addActionListener(e -> handleStartOrResumeCat());
        catSubmitAnsBtn.addActionListener(e -> handleCatSubmitAnswer());
        catCompleteBtn.addActionListener(e -> handleCatComplete());
        groupSelectBox.addActionListener(e -> loadLeaderboardForSelection());
    }

    /**
     * @brief Refreshes student tasks, progress, groups, invitations, and topic catalogs from backend.
     */
    public void refreshAllData() {
        UserProfile u = sessionController.getCurrentUser();
        if (u != null) {
            heroTitle.setText("Hello, " + u.bestDisplayName() + " · " + (u.cefrLevel != null ? u.cefrLevel.name() : "B1") + " · " + u.streakCount + "d streak");
        }
        updateRetryButtonCount();

        runner.<LoadedStudentSnapshot>runAsync(
            () -> {
                var api = sessionController.getApiClient();
                LoadedStudentSnapshot snap = new LoadedStudentSnapshot();
                snap.tasks = api.getTasks();
                snap.progress = api.getMyProgress();
                snap.invitations = api.getPendingInvitations();
                snap.groups = api.getGroups();
                try {
                    snap.topics = api.getTopicsCatalog();
                } catch (Exception ignored) {
                }
                return snap;
            },
            snap -> applyStudentSnapshot(snap),
            err -> heroFocus.setText("Sync warning: " + err.getMessage())
        );
    }

    private void applyStudentSnapshot(LoadedStudentSnapshot snap) {
        this.loadedTasks = snap.tasks != null ? snap.tasks : Collections.emptyList();
        this.loadedInvitations = snap.invitations != null ? snap.invitations : Collections.emptyList();
        this.studentGroups = snap.groups != null ? snap.groups : Collections.emptyList();

        tasksModel.setRowCount(0);
        for (TaskItem t : loadedTasks) {
            String attempts = (t.attemptsUsed != null ? t.attemptsUsed : 0) + "/" + (t.maxAttempts == null || t.maxAttempts == 0 ? "∞" : t.maxAttempts);
            tasksModel.addRow(new Object[]{
                t.grammarTopic,
                t.type != null ? t.type.name() : "",
                t.cefrLevel != null ? t.cefrLevel.name() : "",
                t.assignmentStatus != null ? t.assignmentStatus : "PENDING",
                attempts,
                t.assignedByName != null ? t.assignedByName : "Self-Practice"
            });
        }

        invitationBox.removeAllItems();
        for (GroupInvitation inv : loadedInvitations) {
            invitationBox.addItem(inv);
        }
        invitationBanner.setVisible(!loadedInvitations.isEmpty());

        progressModel.setRowCount(0);
        List<ProgressEntry> progList = snap.progress != null ? snap.progress : Collections.emptyList();
        for (ProgressEntry p : progList) {
            int pct = (int) Math.round(DashboardAnalyticsHelper.normalizeScore(p.masteryScore));
            progressModel.addRow(new Object[]{p.grammarTopic, p.totalAttempts, p.errorCount, pct + "%"});
        }

        var summary = DashboardAnalyticsHelper.summarizeStudent(loadedTasks, progList);
        pendingStat.setText(String.valueOf(summary.pendingCount));
        gradedStat.setText(String.valueOf(summary.gradedCount));
        masteryStat.setText(summary.overallMasteryPercent + "%");
        this.weakestGap = summary.focusGap;
        heroFocus.setText(summary.focusGap != null
            ? "Focus: " + summary.focusGap.grammarTopic + " · " + (int) Math.round(DashboardAnalyticsHelper.normalizeScore(summary.focusGap.masteryScore)) + "% mastered"
            : "All tracked topics on track!");
        levelUpBtn.setVisible(summary.levelUpReady);

        groupSelectBox.removeAllItems();
        for (GroupSummary g : studentGroups) {
            groupSelectBox.addItem(g.name + " [" + g.id + "]");
        }
        if (snap.topics != null && snap.topics.domains != null && !snap.topics.domains.isEmpty()) {
            genDomainBox.setModel(new DefaultComboBoxModel<>(snap.topics.domains.toArray(new String[0])));
        }
    }

    private void openSelectedTask() {
        int row = tasksTable.getSelectedRow();
        if (row < 0 || row >= loadedTasks.size()) {
            dialogs.showInfo(this, "Select Task", "Highlight a task row first.");
            return;
        }
        TaskItem selected = loadedTasks.get(row);
        runner.<TaskItem>runAsync(
            () -> sessionController.getApiClient().getTaskById(selected.id),
            full -> {
                solverPanel.loadTask(full);
                tabs.setSelectedComponent(solverPanel);
            },
            err -> dialogs.showError(this, "Load Error", err.getMessage())
        );
    }

    private void viewSelectedSubmission() {
        int row = tasksTable.getSelectedRow();
        if (row < 0 || row >= loadedTasks.size() || loadedTasks.get(row).latestSubmissionId == null) {
            dialogs.showInfo(this, "No Submission", "Select a completed/graded task with an existing submission.");
            return;
        }
        String subId = loadedTasks.get(row).latestSubmissionId;
        runner.<SubmissionResult>runAsync(
            () -> sessionController.getApiClient().getSubmissionById(subId),
            res -> {
                reviewPanel.displaySubmission(res);
                tabs.setSelectedComponent(reviewPanel);
            },
            err -> dialogs.showError(this, "Review Error", err.getMessage())
        );
    }

    private void handleInviteAction(boolean accept) {
        GroupInvitation inv = (GroupInvitation) invitationBox.getSelectedItem();
        if (inv == null) {
            return;
        }
        runner.<Boolean>runAsync(
            () -> {
                if (accept) {
                    sessionController.getApiClient().acceptInvitation(inv.groupId);
                } else {
                    sessionController.getApiClient().declineInvitation(inv.groupId);
                }
                return true;
            },
            ok -> {
                dialogs.showInfo(this, "Invitation Updated", accept ? "Joined cohort: " + inv.groupName : "Declined invitation.");
                refreshAllData();
            },
            err -> dialogs.showError(this, "Invitation Error", err.getMessage())
        );
    }

    private void handleLevelUpConfirm() {
        runner.<UserProfile>runAsync(
            () -> sessionController.getApiClient().confirmLevelUp(),
            updated -> {
                dialogs.showInfo(this, "Level Up!", "Promoted to CEFR " + updated.cefrLevel);
                sessionController.bootstrapSession();
                refreshAllData();
            },
            err -> dialogs.showError(this, "Level-Up Error", err.getMessage())
        );
    }

    private void syncProviderModels() {
        AIProvider provider = (AIProvider) genProviderBox.getSelectedItem();
        List<AiModelCatalog.ModelOption> models = AiModelCatalog.curatedModels(provider);
        List<String> ids = new ArrayList<>();
        for (AiModelCatalog.ModelOption m : models) {
            ids.add(m.id);
        }
        genModelBox.setModel(new DefaultComboBoxModel<>(ids.toArray(new String[0])));
    }

    private void handleGenerateTask(boolean targetWeakestGap) {
        TaskGenerateParams params = new TaskGenerateParams();
        params.cefrLevel = (CefrLevel) genCefrBox.getSelectedItem();
        params.taskType = (TaskType) genTypeBox.getSelectedItem();
        params.difficulty = (DifficultyLevel) genDiffBox.getSelectedItem();
        params.numberOfQuestions = ((Number) genCountSpinner.getValue()).intValue();
        Object topicVal = genTopicBox.getSelectedItem();
        params.grammarTopic = targetWeakestGap && weakestGap != null
            ? weakestGap.grammarTopic
            : (topicVal != null ? topicVal.toString() : "Conditionals");
        params.domain = genDomainBox.getSelectedItem() != null ? genDomainBox.getSelectedItem().toString() : "General";
        params.provider = (AIProvider) genProviderBox.getSelectedItem();
        params.modelName = genModelBox.getSelectedItem() != null ? genModelBox.getSelectedItem().toString() : null;
        params.ecoMode = ecoModeBox.isSelected();
        if (!customRuleArea.getText().isBlank()) {
            params.customRule = customRuleArea.getText().trim();
        }

        generateBtn.setEnabled(false);
        gapPracticeBtn.setEnabled(false);
        runner.<TaskItem>runAsync(
            () -> sessionController.getApiClient().generateTask(params),
            task -> {
                generateBtn.setEnabled(true);
                gapPracticeBtn.setEnabled(true);
                solverPanel.loadTask(task);
                tabs.setSelectedComponent(solverPanel);
                refreshAllData();
            },
            err -> {
                generateBtn.setEnabled(true);
                gapPracticeBtn.setEnabled(true);
                dialogs.showError(this, "Generation Error", err.getMessage());
            }
        );
    }

    private void handleEssaySubmit() {
        String text = essayArea.getText().trim();
        if (text.isBlank()) {
            dialogs.showError(this, "Empty Essay", "Write an essay response before submitting.");
            return;
        }
        submitEssayBtn.setEnabled(false);
        TextSubmissionPayload payload = new TextSubmissionPayload(
            null, null,
            "Topic: " + essayTopicField.getText().trim() + "\n\n" + text,
            "ESSAY"
        );
        runner.<SubmissionResult>runAsync(
            () -> sessionController.getApiClient().submitText(payload),
            result -> {
                submitEssayBtn.setEnabled(true);
                if (draftStore != null) {
                    draftStore.saveDraft("essay", "");
                }
                reviewPanel.displaySubmission(result);
                tabs.setSelectedComponent(reviewPanel);
            },
            err -> {
                submitEssayBtn.setEnabled(true);
                if (draftStore != null) {
                    draftStore.enqueueSubmission(payload);
                    updateRetryButtonCount();
                }
                dialogs.showError(this, "Essay Submission Error", "Saved in offline retry queue: " + err.getMessage());
            }
        );
    }

    private void handleOcrUpload() {
        File[] files = dialogs.chooseOpenFiles(this, "Select Homework Photo(s) for Zero-Retention OCR");
        if (files == null || files.length == 0) {
            return;
        }
        runner.<SubmissionResult>runAsync(
            () -> {
                List<MultipartPart> parts = new ArrayList<>();
                for (File f : files) {
                    parts.add(MultipartPart.file("files", f.getName(), "image/jpeg", Files.readAllBytes(f.toPath())));
                }
                return sessionController.getApiClient().submitImages(parts, null);
            },
            result -> {
                reviewPanel.displaySubmission(result);
                tabs.setSelectedComponent(reviewPanel);
            },
            err -> dialogs.showError(this, "OCR Evaluation Error", err.getMessage())
        );
    }

    private void retryQueuedSubmissions() {
        if (draftStore == null) {
            return;
        }
        List<TextSubmissionPayload> queued = draftStore.listPendingSubmissions();
        if (queued.isEmpty()) {
            dialogs.showInfo(this, "Queue Empty", "No pending offline submissions.");
            return;
        }
        runner.<Integer>runAsync(
            () -> {
                int delivered = 0;
                List<TextSubmissionPayload> remaining = new ArrayList<>();
                for (TextSubmissionPayload p : queued) {
                    if (remaining.isEmpty()) {
                        try {
                            sessionController.getApiClient().submitText(p);
                            delivered++;
                        } catch (Exception ex) {
                            remaining.add(p);
                        }
                    } else {
                        remaining.add(p);
                    }
                }
                draftStore.replacePendingQueue(remaining);
                return delivered;
            },
            count -> {
                updateRetryButtonCount();
                dialogs.showInfo(this, "Offline Queue Synced", "Delivered " + count + " queued submission(s).");
                refreshAllData();
            },
            err -> dialogs.showError(this, "Sync Error", err.getMessage())
        );
    }

    private void handleStartOrResumeCat() {
        runner.<AdaptiveQuestionBundle>runAsync(
            () -> {
                var api = sessionController.getApiClient();
                AdaptiveSession s = api.getActiveAdaptiveSession();
                if (s == null) {
                    String assignmentId = findOrCreateCatAssignmentId();
                    s = api.startAdaptiveSession(assignmentId);
                }
                QuestionItem nextQ = api.getNextQuestion(s.id);
                AdaptiveQuestionBundle b = new AdaptiveQuestionBundle();
                b.session = s;
                b.question = nextQ;
                return b;
            },
            b -> {
                this.activeSession = b.session;
                this.currentCatQuestion = b.question;
                catStatusLabel.setText("Session #" + b.session.id + " · Question " + (b.session.currentQuestionIndex + 1));
                catDifficultyLabel.setText("Adaptive Tier: " + b.session.currentDifficulty + " / 4");
                catQuestionArea.setText(b.question != null ? b.question.questionText : "No question returned.");
                updateCatButtons();
            },
            err -> dialogs.showError(this, "Adaptive CAT Error", err.getMessage())
        );
    }

    private String findOrCreateCatAssignmentId() {
        for (TaskItem t : loadedTasks) {
            if (t.assignmentId != null
                    && !"GRADED".equalsIgnoreCase(t.assignmentStatus)
                    && t.type != null
                    && t.type.isQuestionDriven()) {
                return t.assignmentId;
            }
        }
        TaskGenerateParams p = new TaskGenerateParams();
        p.cefrLevel = sessionController.getCurrentUser() != null && sessionController.getCurrentUser().cefrLevel != null
            ? sessionController.getCurrentUser().cefrLevel
            : CefrLevel.B1;
        p.taskType = TaskType.MCQ;
        p.grammarTopic = "Adaptive Mixed Grammar";
        p.numberOfQuestions = 10;
        p.ecoMode = true;
        TaskItem created = sessionController.getApiClient().generateTask(p);
        return created.assignmentId != null ? created.assignmentId : created.id;
    }

    private void handleCatSubmitAnswer() {
        if (activeSession == null || currentCatQuestion == null) {
            return;
        }
        String ans = catAnswerField.getText().trim();
        if (ans.isEmpty()) {
            dialogs.showError(this, "Answer Required", "Type an answer before submitting.");
            return;
        }
        runner.<CatStepResult>runAsync(
            () -> {
                var api = sessionController.getApiClient();
                AnswerFeedback fb = api.submitAdaptiveAnswer(activeSession.id, new AnswerRequestPayload(currentCatQuestion.id, ans));
                QuestionItem nextQ = fb.completed ? null : api.getNextQuestion(activeSession.id);
                CatStepResult step = new CatStepResult();
                step.feedback = fb;
                step.nextQuestion = nextQ;
                return step;
            },
            step -> {
                catAnswerField.setText("");
                activeSession.currentDifficulty = step.feedback.newDifficulty;
                activeSession.currentQuestionIndex = step.feedback.currentQuestionIndex;
                catDifficultyLabel.setText("Adaptive Tier: " + step.feedback.newDifficulty + " / 4");
                dialogs.showInfo(
                    this,
                    step.feedback.correct ? "Correct!" : "Review",
                    (step.feedback.correct ? "Great! " : "Expected: " + step.feedback.correctAnswer + "\n")
                        + (step.feedback.explanation != null ? step.feedback.explanation : "")
                );
                if (step.feedback.completed) {
                    handleCatComplete();
                } else {
                    currentCatQuestion = step.nextQuestion;
                    catStatusLabel.setText("Session · Question " + (step.feedback.currentQuestionIndex + 1));
                    catQuestionArea.setText(step.nextQuestion != null ? step.nextQuestion.questionText : "");
                }
            },
            err -> dialogs.showError(this, "CAT Answer Error", err.getMessage())
        );
    }

    private void handleCatComplete() {
        if (activeSession == null) {
            return;
        }
        String sid = activeSession.id;
        runner.<SubmissionResult>runAsync(
            () -> sessionController.getApiClient().completeAdaptiveSession(sid),
            res -> {
                activeSession = null;
                currentCatQuestion = null;
                catStatusLabel.setText("Session completed!");
                updateCatButtons();
                reviewPanel.displaySubmission(res);
                tabs.setSelectedComponent(reviewPanel);
                refreshAllData();
            },
            err -> dialogs.showError(this, "CAT Complete Error", err.getMessage())
        );
    }

    private void loadLeaderboardForSelection() {
        int idx = groupSelectBox.getSelectedIndex();
        if (idx < 0 || idx >= studentGroups.size()) {
            return;
        }
        String gid = studentGroups.get(idx).id;
        runner.<List<LeaderboardEntry>>runAsync(
            () -> sessionController.getApiClient().getGroupLeaderboard(gid),
            entries -> {
                leaderboardModel.setRowCount(0);
                for (LeaderboardEntry e : entries) {
                    leaderboardModel.addRow(new Object[]{
                        e.rank,
                        e.displayAlias != null ? e.displayAlias : e.fullName,
                        e.cefrLevel != null ? e.cefrLevel.name() : "",
                        e.completedTasks + "/" + e.totalTasks,
                        String.format(java.util.Locale.US, "%.1f%%", e.averageScore),
                        Math.round(e.weeklyScore)
                    });
                }
            },
            err -> {}
        );
    }

    private void updateCatButtons() {
        boolean active = activeSession != null;
        catSubmitAnsBtn.setEnabled(active && currentCatQuestion != null);
        catCompleteBtn.setEnabled(active);
    }

    private void updateEssayWordCount() {
        essayWordLabel.setText("Words: " + TextMetricsHelper.countWords(essayArea.getText()));
    }

    private void restoreEssayDraft() {
        if (draftStore != null) {
            String draft = draftStore.getDraft("essay");
            if (!draft.isEmpty()) {
                essayArea.setText(draft);
                updateEssayWordCount();
            }
        }
    }

    private void updateRetryButtonCount() {
        int count = draftStore != null ? draftStore.listPendingSubmissions().size() : 0;
        retryOfflineBtn.setText("Retry Queued (" + count + ")");
    }

    private static JPanel metricPill(String title, JLabel valLabel) {
        JPanel p = new JPanel(new GridLayout(2, 1));
        p.setBackground(new Color(0x1E293B));
        p.setBorder(new EmptyBorder(6, 12, 6, 12));
        JLabel t = new JLabel(title);
        t.setFont(ThemePalette.FONT_SMALL);
        t.setForeground(new Color(0x94A3B8));
        valLabel.setFont(ThemePalette.FONT_SUBTITLE);
        valLabel.setForeground(Color.WHITE);
        p.add(t);
        p.add(valLabel);
        return p;
    }

    private static void addPair(JPanel card, GridBagConstraints c, int row, String l1, JComponent f1, String l2, JComponent f2) {
        c.gridwidth = 1;
        c.gridy = row * 2;
        c.gridx = 0;
        card.add(new JLabel(l1), c);
        c.gridx = 1;
        card.add(new JLabel(l2), c);
        c.gridy = row * 2 + 1;
        c.gridx = 0;
        card.add(f1, c);
        c.gridx = 1;
        card.add(f2, c);
    }

    private static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private static final class LoadedStudentSnapshot {
        List<TaskItem> tasks;
        List<ProgressEntry> progress;
        List<GroupInvitation> invitations;
        List<GroupSummary> groups;
        TopicsCatalog topics;
    }

    private static final class AdaptiveQuestionBundle {
        AdaptiveSession session;
        QuestionItem question;
    }

    private static final class CatStepResult {
        AnswerFeedback feedback;
        QuestionItem nextQuestion;
    }

    // ---- Package-visible accessors for JUnit coverage tests ----
    JTabbedPane getTabs() { return tabs; }
    JTable getTasksTable() { return tasksTable; }
    JButton getOpenTaskBtn() { return openTaskBtn; }
    JButton getViewSubmissionBtn() { return viewSubmissionBtn; }
    JButton getRefreshAllBtn() { return refreshAllBtn; }
    JButton getAcceptInviteBtn() { return acceptInviteBtn; }
    JButton getDeclineInviteBtn() { return declineInviteBtn; }
    JButton getLevelUpBtn() { return levelUpBtn; }
    JButton getGenerateBtn() { return generateBtn; }
    JButton getGapPracticeBtn() { return gapPracticeBtn; }
    JTextArea getCustomRuleArea() { return customRuleArea; }
    JTextArea getEssayArea() { return essayArea; }
    JButton getSaveEssayDraftBtn() { return saveEssayDraftBtn; }
    JButton getSubmitEssayBtn() { return submitEssayBtn; }
    JButton getUploadOcrBtn() { return uploadOcrBtn; }
    JButton getRetryOfflineBtn() { return retryOfflineBtn; }
    JButton getCatStartBtn() { return catStartBtn; }
    JTextField getCatAnswerField() { return catAnswerField; }
    JButton getCatSubmitAnsBtn() { return catSubmitAnsBtn; }
    JButton getCatCompleteBtn() { return catCompleteBtn; }
    TaskSolverPanel getSolverPanel() { return solverPanel; }
    SubmissionReviewPanel getReviewPanel() { return reviewPanel; }
}
