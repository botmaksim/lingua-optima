/**
 * @file TaskSolverPanel.java
 * @brief Interactive Java Swing task solver reusing TaskSolverEngine with Card Focus navigation and Instant Feedback.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.SubmissionModels.SubmissionResult;
import com.linguaoptima.client.dto.TaskModels.ExplainSentenceRequest;
import com.linguaoptima.client.dto.TaskModels.ExplainSentenceResult;
import com.linguaoptima.client.dto.TaskModels.QuestionItem;
import com.linguaoptima.client.dto.TaskModels.TaskItem;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.OfflineDraftStore;
import com.linguaoptima.client.logic.PhoneticAlignmentEngine;
import com.linguaoptima.client.logic.TaskSolverEngine;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.TaskType;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * @brief Step-by-step Swing exercise solver supporting MCQ, Gap-Fill, True/False justification, Reading, and Speaking text drills.
 */
public class TaskSolverPanel extends JPanel {
    private final AppSessionController sessionController;
    private final OfflineDraftStore draftStore;
    private final BackgroundTaskRunner runner;
    private final DialogService dialogs;
    private final Consumer<SubmissionResult> onSubmitted;

    private TaskSolverEngine solver;

    private final JLabel titleLabel = new JLabel("No Task Selected");
    private final JPanel badgeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
    private final JTextArea passageArea = new JTextArea(8, 36);
    private final JCheckBox instantFeedbackBox = new JCheckBox("Instant Feedback");
    private final JLabel progressLabel = new JLabel("0 / 0 answered");
    private final JLabel questionPromptLabel = new JLabel("Select a task from Dashboard or generate a new exercise.");
    private final JPanel answerContainer = new JPanel();
    private final JTextField textAnswerField = new JTextField();
    private final JTextField tfCorrectionField = new JTextField();
    private final JPanel tfCorrectionRow = new JPanel(new BorderLayout(0, 4));
    private final JLabel instantResultLabel = new JLabel(" ");
    private final JButton prevBtn = ThemePalette.createSecondaryButton("< Previous");
    private final JButton nextBtn = ThemePalette.createSecondaryButton("Next >");
    private final JButton explainBtn = ThemePalette.createSecondaryButton("Explain Sentence");
    private final JButton submitBtn = ThemePalette.createPrimaryButton("Submit for AI Evaluation");
    private final JLabel statusLabel = new JLabel(" ");

    /**
     * @brief Constructs an interactive TaskSolverPanel wired to shared client engines.
     * @param sessionController Shared session controller.
     * @param draftStore Shared local offline draft store.
     * @param runner Background task runner.
     * @param dialogs UI dialog service.
     * @param onSubmitted Callback invoked when backend returns evaluated SubmissionResult.
     */
    public TaskSolverPanel(
        AppSessionController sessionController,
        OfflineDraftStore draftStore,
        BackgroundTaskRunner runner,
        DialogService dialogs,
        Consumer<SubmissionResult> onSubmitted
    ) {
        this.sessionController = sessionController;
        this.draftStore = draftStore;
        this.runner = runner;
        this.dialogs = dialogs;
        this.onSubmitted = onSubmitted;

        setLayout(new BorderLayout(10, 10));
        setBackground(ThemePalette.BG_SURFACE);
        setBorder(new EmptyBorder(10, 10, 10, 10));

        // Top task header
        JPanel topCard = ThemePalette.createCard(new BorderLayout(8, 6));
        titleLabel.setFont(ThemePalette.FONT_TITLE);
        titleLabel.setForeground(ThemePalette.TEXT_MAIN);

        badgeRow.setOpaque(false);
        JPanel headerLeft = new JPanel(new BorderLayout(0, 6));
        headerLeft.setOpaque(false);
        headerLeft.add(badgeRow, BorderLayout.NORTH);
        headerLeft.add(titleLabel, BorderLayout.CENTER);

        JPanel controlsRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        controlsRight.setOpaque(false);
        instantFeedbackBox.setBackground(ThemePalette.BG_CARD);
        controlsRight.add(instantFeedbackBox);
        controlsRight.add(progressLabel);

        topCard.add(headerLeft, BorderLayout.CENTER);
        topCard.add(controlsRight, BorderLayout.EAST);
        add(topCard, BorderLayout.NORTH);

        // Center: optional passage + active question card
        passageArea.setEditable(false);
        passageArea.setLineWrap(true);
        passageArea.setWrapStyleWord(true);
        passageArea.setFont(ThemePalette.FONT_BODY);
        JScrollPane passageScroll = new JScrollPane(passageArea);

        JPanel questionCard = ThemePalette.createCard(new BorderLayout(10, 10));
        questionPromptLabel.setFont(ThemePalette.FONT_SUBTITLE);
        questionPromptLabel.setForeground(ThemePalette.TEXT_MAIN);
        questionCard.add(questionPromptLabel, BorderLayout.NORTH);

        answerContainer.setLayout(new BoxLayout(answerContainer, BoxLayout.Y_AXIS));
        answerContainer.setOpaque(false);

        textAnswerField.setFont(ThemePalette.FONT_BODY);
        textAnswerField.setBorder(ThemePalette.inputBorder());
        textAnswerField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 36));

        tfCorrectionField.setFont(ThemePalette.FONT_BODY);
        tfCorrectionField.setBorder(ThemePalette.inputBorder());
        tfCorrectionRow.setOpaque(false);
        tfCorrectionRow.add(new JLabel("Why is it False? (Correction / Justification):"), BorderLayout.NORTH);
        tfCorrectionRow.add(tfCorrectionField, BorderLayout.CENTER);
        tfCorrectionRow.setVisible(false);

        JPanel bodyWrap = new JPanel(new BorderLayout(0, 8));
        bodyWrap.setOpaque(false);
        bodyWrap.add(answerContainer, BorderLayout.NORTH);
        bodyWrap.add(tfCorrectionRow, BorderLayout.CENTER);
        bodyWrap.add(instantResultLabel, BorderLayout.SOUTH);
        questionCard.add(new JScrollPane(bodyWrap), BorderLayout.CENTER);

        JPanel navFooter = new JPanel(new BorderLayout(8, 0));
        navFooter.setOpaque(false);
        JPanel navLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        navLeft.setOpaque(false);
        navLeft.add(prevBtn);
        navLeft.add(nextBtn);
        navLeft.add(explainBtn);

        JPanel navRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        navRight.setOpaque(false);
        statusLabel.setForeground(ThemePalette.TEXT_MUTED);
        navRight.add(statusLabel);
        navRight.add(submitBtn);

        navFooter.add(navLeft, BorderLayout.WEST);
        navFooter.add(navRight, BorderLayout.EAST);
        questionCard.add(navFooter, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, passageScroll, questionCard);
        split.setResizeWeight(0.38);
        split.setBorder(null);
        add(split, BorderLayout.CENTER);

        wireEvents();
        updateControlStates();
    }

    /**
     * @brief Binds a TaskItem into TaskSolverEngine and refreshes the question UI.
     * @param task Target exercise task (nullable resets view).
     */
    public void loadTask(TaskItem task) {
        if (task == null) {
            this.solver = null;
            titleLabel.setText("No Task Selected");
            passageArea.setText("");
            badgeRow.removeAll();
            answerContainer.removeAll();
            questionPromptLabel.setText("Select a task from Dashboard or generate a new exercise.");
            updateControlStates();
            return;
        }
        this.solver = new TaskSolverEngine(task);
        badgeRow.removeAll();
        badgeRow.add(ThemePalette.createCefrBadge(task.cefrLevel));
        if (task.type != null) {
            JLabel typeLbl = new JLabel(" " + task.type.getDisplayLabel() + " ");
            typeLbl.setFont(ThemePalette.FONT_SMALL);
            badgeRow.add(typeLbl);
        }
        if (solver.isTeacherHomework()) {
            JLabel hwLbl = new JLabel("[Teacher Homework · Hints Locked]");
            hwLbl.setFont(ThemePalette.FONT_SMALL);
            hwLbl.setForeground(ThemePalette.AMBER);
            badgeRow.add(hwLbl);
        }
        badgeRow.revalidate();
        badgeRow.repaint();

        titleLabel.setText(task.grammarTopic != null ? task.grammarTopic : "Practice Exercise");
        passageArea.setText(task.content != null && !task.content.isBlank()
            ? task.content
            : "No background reading passage for this exercise.");
        passageArea.setCaretPosition(0);

        instantFeedbackBox.setSelected(false);
        instantFeedbackBox.setVisible(!solver.isTeacherHomework() && !solver.getQuestions().isEmpty());
        explainBtn.setVisible(solver.canUseExplainHints());

        // Restore any offline draft if single text task
        String draft = draftStore != null && task.id != null ? draftStore.getDraft(task.id) : "";
        if (!draft.isEmpty() && solver.getQuestions().isEmpty()) {
            textAnswerField.setText(draft);
        } else {
            textAnswerField.setText("");
        }

        renderCurrentQuestion();
    }

    private void renderCurrentQuestion() {
        answerContainer.removeAll();
        tfCorrectionRow.setVisible(false);
        instantResultLabel.setText(" ");

        if (solver == null) {
            updateControlStates();
            return;
        }

        List<QuestionItem> questions = solver.getQuestions();
        if (questions.isEmpty()) {
            TaskItem t = solver.getTask();
            boolean isSpeaking = t.type == TaskType.SPEAKING;
            questionPromptLabel.setText(isSpeaking
                ? "Speaking Drill — Enter your spoken transcript or practice summary to evaluate:"
                : "Free-Form Response — Write your response below:");
            textAnswerField.setEnabled(true);
            answerContainer.add(textAnswerField);
            progressLabel.setText("Free Response");
            updateControlStates();
            answerContainer.revalidate();
            answerContainer.repaint();
            return;
        }

        QuestionItem q = questions.get(solver.getCurrentIndex());
        questionPromptLabel.setText("Question " + (solver.getCurrentIndex() + 1) + " of " + questions.size() + ": " + q.questionText);
        String saved = solver.getAnswer(q.id);
        boolean locked = solver.isQuestionLocked(q.id);

        if (q.options != null && !q.options.isEmpty()) {
            ButtonGroup grp = new ButtonGroup();
            List<JRadioButton> radios = new ArrayList<>();
            for (String opt : q.options) {
                JRadioButton rb = new JRadioButton(opt, opt.equals(saved));
                rb.setFont(ThemePalette.FONT_BODY);
                rb.setBackground(ThemePalette.BG_CARD);
                rb.setEnabled(!locked);
                rb.addActionListener(ev -> {
                    solver.setAnswer(q.id, opt);
                    if (solver.isInstantFeedbackEnabled()) {
                        renderCurrentQuestion();
                    } else {
                        updateTfAndProgress(q);
                    }
                });
                grp.add(rb);
                radios.add(rb);
                answerContainer.add(rb);
                answerContainer.add(Box.createVerticalStrut(4));
            }
        } else {
            textAnswerField.setText(saved);
            textAnswerField.setEnabled(!locked);
            answerContainer.add(textAnswerField);
        }

        updateTfAndProgress(q);

        if (solver.isInstantFeedbackEnabled() && !solver.getAnswer(q.id).isBlank()) {
            boolean ok = solver.isSelectionCorrect(q);
            instantResultLabel.setText(ok
                ? "Correct! Rule: " + (q.grammarRule != null ? q.grammarRule : "Verified")
                : "Expected: " + q.correctAnswer + (q.grammarRule != null ? " (" + q.grammarRule + ")" : ""));
            instantResultLabel.setForeground(ok ? ThemePalette.EMERALD : ThemePalette.ROSE);
        }

        updateControlStates();
        answerContainer.revalidate();
        answerContainer.repaint();
    }

    private void updateTfAndProgress(QuestionItem q) {
        if (solver == null) {
            return;
        }
        String ans = solver.getAnswer(q.id);
        boolean showTf = "false".equalsIgnoreCase(ans.trim());
        tfCorrectionRow.setVisible(showTf);
        tfCorrectionField.setText(solver.getTrueFalseCorrection(q.id));
        progressLabel.setText(solver.getAnsweredCount() + " / " + solver.getQuestions().size() + " answered");
    }

    private void wireEvents() {
        instantFeedbackBox.addActionListener(e -> {
            if (solver != null) {
                solver.setInstantFeedbackEnabled(instantFeedbackBox.isSelected());
                renderCurrentQuestion();
            }
        });

        prevBtn.addActionListener(e -> {
            commitCurrentTextInputs();
            if (solver != null) {
                solver.previousQuestion();
                renderCurrentQuestion();
            }
        });

        nextBtn.addActionListener(e -> {
            commitCurrentTextInputs();
            if (solver != null) {
                solver.nextQuestion();
                renderCurrentQuestion();
            }
        });

        explainBtn.addActionListener(e -> handleExplainSentence());
        submitBtn.addActionListener(e -> handleSubmit());
    }

    private void commitCurrentTextInputs() {
        if (solver == null) {
            return;
        }
        List<QuestionItem> qs = solver.getQuestions();
        if (qs.isEmpty()) {
            if (draftStore != null && solver.getTask().id != null) {
                draftStore.saveDraft(solver.getTask().id, textAnswerField.getText());
            }
            return;
        }
        QuestionItem cur = qs.get(solver.getCurrentIndex());
        if (cur.options == null || cur.options.isEmpty()) {
            solver.setAnswer(cur.id, textAnswerField.getText());
        }
        if (tfCorrectionRow.isVisible()) {
            solver.setTrueFalseCorrection(cur.id, tfCorrectionField.getText());
        }
    }

    private void handleExplainSentence() {
        if (solver == null || !solver.canUseExplainHints()) {
            return;
        }
        TaskItem t = solver.getTask();
        String targetSentence = solver.getQuestions().isEmpty()
            ? (t.content != null ? t.content : t.grammarTopic)
            : solver.getQuestions().get(solver.getCurrentIndex()).questionText;
        explainBtn.setEnabled(false);
        statusLabel.setText("Explaining sentence...");
        runner.<ExplainSentenceResult>runAsync(
            () -> sessionController.getApiClient().explainSentence(
                new ExplainSentenceRequest(targetSentence, t.content, t.cefrLevel != null ? t.cefrLevel : CefrLevel.B1)
            ),
            res -> {
                explainBtn.setEnabled(true);
                statusLabel.setText(" ");
                String msg = String.join("\n\n",
                    "Sentence: " + (res.originalSentence != null ? res.originalSentence : targetSentence),
                    "Meaning: " + (res.translation != null ? res.translation : "—"),
                    "Grammar: " + (res.grammarBreakdown != null ? res.grammarBreakdown : "—"),
                    "Explanation: " + (res.explanation != null ? res.explanation : "—")
                );
                dialogs.showInfo(this, "AI Sentence Breakdown", msg);
            },
            err -> {
                explainBtn.setEnabled(true);
                statusLabel.setText("Explain failed");
                dialogs.showError(this, "Explain Error", err.getMessage());
            }
        );
    }

    private void handleSubmit() {
        if (solver == null) {
            return;
        }
        commitCurrentTextInputs();
        int unanswered = solver.getUnansweredCount();
        if (!solver.getQuestions().isEmpty() && unanswered > 0) {
            boolean proceed = dialogs.confirm(
                this,
                "Unanswered Questions",
                unanswered + " question(s) are still unanswered. Submit anyway?"
            );
            if (!proceed) {
                return;
            }
        }

        TaskItem task = solver.getTask();
        com.linguaoptima.client.dto.SubmissionModels.TextSubmissionPayload payload;
        if (task.type == TaskType.SPEAKING) {
            String transcript = textAnswerField.getText().trim();
            String ref = task.content != null ? task.content : "";
            var report = PhoneticAlignmentEngine.evaluate(ref, transcript, Math.max(5, transcript.split("\\s+").length / 2));
            payload = solver.buildSpeakingSubmissionPayload(report);
        } else if (solver.getQuestions().isEmpty()) {
            payload = new com.linguaoptima.client.dto.SubmissionModels.TextSubmissionPayload(
                task.assignmentId, task.id, textAnswerField.getText().trim(),
                task.type != null ? task.type.name() : "ESSAY"
            );
        } else {
            payload = solver.buildGrammarSubmissionPayload();
        }

        submitBtn.setEnabled(false);
        statusLabel.setText("Evaluating submission...");
        runner.<SubmissionResult>runAsync(
            () -> sessionController.getApiClient().submitText(payload),
            result -> {
                submitBtn.setEnabled(true);
                statusLabel.setText("Evaluated!");
                if (draftStore != null && task.id != null) {
                    draftStore.saveDraft(task.id, "");
                }
                if (onSubmitted != null) {
                    onSubmitted.accept(result);
                }
            },
            err -> {
                submitBtn.setEnabled(true);
                statusLabel.setText("Saved draft locally");
                if (draftStore != null) {
                    draftStore.enqueueSubmission(payload);
                }
                dialogs.showError(this, "Submission Error", "Queued offline / error: " + err.getMessage());
            }
        );
    }

    private void updateControlStates() {
        boolean hasTask = solver != null;
        boolean hasQuestions = hasTask && !solver.getQuestions().isEmpty();
        prevBtn.setEnabled(hasQuestions && solver.getCurrentIndex() > 0);
        nextBtn.setEnabled(hasQuestions && solver.getCurrentIndex() < solver.getQuestions().size() - 1);
        explainBtn.setEnabled(hasTask && solver.canUseExplainHints());
        submitBtn.setEnabled(hasTask);
    }

    // ---- Package-visible helpers for unit tests ----
    TaskSolverEngine getSolver() { return solver; }
    JCheckBox getInstantFeedbackBox() { return instantFeedbackBox; }
    JTextField getTextAnswerField() { return textAnswerField; }
    JTextField getTfCorrectionField() { return tfCorrectionField; }
    JButton getPrevBtn() { return prevBtn; }
    JButton getNextBtn() { return nextBtn; }
    JButton getExplainBtn() { return explainBtn; }
    JButton getSubmitBtn() { return submitBtn; }
    JPanel getAnswerContainer() { return answerContainer; }
    JLabel getInstantResultLabel() { return instantResultLabel; }
}
