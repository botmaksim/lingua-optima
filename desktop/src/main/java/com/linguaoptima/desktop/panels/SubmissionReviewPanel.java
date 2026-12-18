/**
 * @file SubmissionReviewPanel.java
 * @brief Reusable evaluation report viewer showing AI/override score, rubric bars, sentence corrections, and Q/A items.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.SubmissionModels.*;
import com.linguaoptima.client.logic.TextMetricsHelper;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * @brief Detailed diagnostic report panel shared across Student Submission Review and Teacher Submission Inspector.
 */
public class SubmissionReviewPanel extends JPanel {
    private boolean teacherEditable = false;
    private List<SubmissionItem> currentItems = Collections.emptyList();
    private final JLabel titleLabel = new JLabel("Submission Diagnostic Report");
    private final JLabel scoreBadge = new JLabel("—");
    private final JLabel metaLabel = new JLabel("Select or complete an exercise to inspect feedback.");
    private final JTextArea feedbackArea = new JTextArea(4, 40);
    private final JTextArea aiInsightsArea = new JTextArea(5, 40);
    private final DefaultTableModel itemsModel = new DefaultTableModel(
        new Object[]{"#", "Question / Sentence", "Your Answer", "Expected", "Status", "Explanation"},
        0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return teacherEditable && (column == 2 || column == 4 || column == 5);
        }
    };
    private final DefaultTableModel correctionsModel = new DefaultTableModel(
        new Object[]{"Original", "Suggested Correction", "Rule", "Explanation"},
        0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };

    /** @brief Constructs an empty SubmissionReviewPanel ready to bind SubmissionResult objects. */
    public SubmissionReviewPanel() {
        setLayout(new BorderLayout(10, 10));
        setBackground(ThemePalette.BG_SURFACE);
        setBorder(new EmptyBorder(12, 12, 12, 12));

        // Top score summary card
        JPanel headerCard = ThemePalette.createCard(new BorderLayout(12, 6));
        titleLabel.setFont(ThemePalette.FONT_TITLE);
        titleLabel.setForeground(ThemePalette.TEXT_MAIN);

        metaLabel.setFont(ThemePalette.FONT_SMALL);
        metaLabel.setForeground(ThemePalette.TEXT_MUTED);

        JPanel leftHdr = new JPanel(new GridLayout(2, 1, 0, 4));
        leftHdr.setOpaque(false);
        leftHdr.add(titleLabel);
        leftHdr.add(metaLabel);

        scoreBadge.setFont(new Font("SansSerif", Font.BOLD, 22));
        scoreBadge.setForeground(ThemePalette.PRIMARY);
        scoreBadge.setBorder(new EmptyBorder(4, 12, 4, 12));

        headerCard.add(leftHdr, BorderLayout.CENTER);
        headerCard.add(scoreBadge, BorderLayout.EAST);
        add(headerCard, BorderLayout.NORTH);

        // Center split: narrative feedback & AI insights + itemized/corrections tabs
        JSplitPane centerSplit = new JSplitPane(JSplitPane.VERTICAL_SPLIT);
        centerSplit.setResizeWeight(0.36);
        centerSplit.setBorder(null);

        JPanel textGrid = new JPanel(new GridLayout(1, 2, 10, 0));
        textGrid.setOpaque(false);

        feedbackArea.setEditable(false);
        feedbackArea.setLineWrap(true);
        feedbackArea.setWrapStyleWord(true);
        feedbackArea.setFont(ThemePalette.FONT_BODY);

        aiInsightsArea.setEditable(false);
        aiInsightsArea.setLineWrap(true);
        aiInsightsArea.setWrapStyleWord(true);
        aiInsightsArea.setFont(ThemePalette.FONT_BODY);

        JPanel fbCard = ThemePalette.createCard(new BorderLayout(0, 6));
        fbCard.add(new JLabel("Evaluation Feedback & Rubric"), BorderLayout.NORTH);
        fbCard.add(new JScrollPane(feedbackArea), BorderLayout.CENTER);

        JPanel aiCard = ThemePalette.createCard(new BorderLayout(0, 6));
        aiCard.add(new JLabel("AI Strengths, Gaps & Recommendations"), BorderLayout.NORTH);
        aiCard.add(new JScrollPane(aiInsightsArea), BorderLayout.CENTER);

        textGrid.add(fbCard);
        textGrid.add(aiCard);
        centerSplit.setTopComponent(textGrid);

        JTabbedPane tablesTabs = new JTabbedPane();
        JTable itemsTable = new JTable(itemsModel);
        itemsTable.setRowHeight(24);
        tablesTabs.addTab("Question Breakdown", new JScrollPane(itemsTable));

        JTable corrTable = new JTable(correctionsModel);
        corrTable.setRowHeight(24);
        tablesTabs.addTab("Grammar & Writing Corrections", new JScrollPane(corrTable));

        centerSplit.setBottomComponent(tablesTabs);
        add(centerSplit, BorderLayout.CENTER);
    }

    /**
     * @brief Populates every diagnostic panel section from a backend SubmissionResult DTO.
     * @param result Submission result to render (clears panels when null).
     */
    public void displaySubmission(SubmissionResult result) {
        itemsModel.setRowCount(0);
        correctionsModel.setRowCount(0);

        if (result == null) {
            currentItems = Collections.emptyList();
            titleLabel.setText("Submission Diagnostic Report");
            scoreBadge.setText("—");
            metaLabel.setText("No submission loaded.");
            feedbackArea.setText("");
            aiInsightsArea.setText("");
            return;
        }

        String topic = result.grammarTopic != null ? result.grammarTopic : "Evaluation Result";
        titleLabel.setText(topic);
        String scoreTxt = TextMetricsHelper.formatScorePercent(result.score, result.effectiveScore);
        scoreBadge.setText(scoreTxt);
        scoreBadge.setForeground((result.effectiveScore != null ? result.effectiveScore : (result.score != null ? result.score : 0)) >= 75
            ? ThemePalette.EMERALD
            : ThemePalette.AMBER);

        StringBuilder meta = new StringBuilder();
        if (result.taskType != null) meta.append("Format: ").append(result.taskType).append("  |  ");
        if (result.cefrLevel != null) meta.append("CEFR: ").append(result.cefrLevel).append("  |  ");
        if (result.providerUsed != null) meta.append("Engine: ").append(result.providerUsed).append("  |  ");
        if (result.submittedAt != null) meta.append("Submitted: ").append(result.submittedAt);
        metaLabel.setText(meta.length() > 0 ? meta.toString() : "Diagnostic Summary");

        StringBuilder fb = new StringBuilder();
        if (result.feedback != null && !result.feedback.isBlank()) {
            fb.append(result.feedback).append("\n\n");
        }
        if (result.teacherComment != null && !result.teacherComment.isBlank()) {
            fb.append("Teacher Commentary: ").append(result.teacherComment).append("\n\n");
        }
        if (result.rubric != null && !result.rubric.isEmpty()) {
            fb.append("Rubric Breakdown:\n");
            for (Map.Entry<String, Object> entry : result.rubric.entrySet()) {
                fb.append(" - ").append(entry.getKey()).append(": ").append(entry.getValue()).append("\n");
            }
        }
        feedbackArea.setText(fb.toString().trim());

        StringBuilder aiTxt = new StringBuilder();
        AiAnalysis analysis = result.aiAnalysis;
        if (analysis != null) {
            if (analysis.summary != null) aiTxt.append(analysis.summary).append("\n\n");
            if (analysis.strengths != null && !analysis.strengths.isEmpty()) {
                aiTxt.append("Strengths: ").append(String.join(", ", analysis.strengths)).append("\n");
            }
            if (analysis.weaknesses != null && !analysis.weaknesses.isEmpty()) {
                aiTxt.append("Focus Areas: ").append(String.join(", ", analysis.weaknesses)).append("\n");
            }
            if (analysis.recommendations != null && !analysis.recommendations.isBlank()) {
                aiTxt.append("Recommendations: ").append(analysis.recommendations).append("\n");
            }
            if (analysis.suggestedTopics != null && !analysis.suggestedTopics.isEmpty()) {
                aiTxt.append("Next Topics: ").append(String.join(", ", analysis.suggestedTopics));
            }
        }
        aiInsightsArea.setText(aiTxt.toString().trim());

        currentItems = result.items != null ? new ArrayList<>(result.items) : Collections.emptyList();
        if (result.items != null) {
            for (SubmissionItem item : result.items) {
                String status = item.isSkipped ? "SKIPPED" : (item.isCorrect ? "CORRECT" : "INCORRECT");
                itemsModel.addRow(new Object[]{
                    item.questionNumber,
                    item.sentence,
                    item.studentAnswer,
                    item.correctAnswer,
                    status,
                    item.explanation
                });
            }
        }
        if (result.corrections != null) {
            for (SentenceCorrection corr : result.corrections) {
                correctionsModel.addRow(new Object[]{
                    corr.original,
                    corr.corrected,
                    corr.grammarRule,
                    corr.explanation
                });
            }
        }
    }

    /**
     * @brief Enables or disables inline editing of student answers, statuses, explanations, and AI feedback text.
     * @param editable True to unlock educator inline editing cells.
     */
    public void setTeacherEditable(boolean editable) {
        this.teacherEditable = editable;
        feedbackArea.setEditable(editable);
    }

    /**
     * @brief Exports the current table-edited question items preserving points, options, and grammar rules.
     * @return List of edited SubmissionItem DTOs ready for OverridePayload persistence.
     */
    public List<SubmissionItem> exportEditedItems() {
        List<SubmissionItem> out = new ArrayList<>();
        int count = Math.min(itemsModel.getRowCount(), currentItems.size());
        for (int i = 0; i < count; i++) {
            SubmissionItem src = currentItems.get(i);
            SubmissionItem copy = new SubmissionItem();
            copy.questionNumber = src.questionNumber;
            copy.sentence = src.sentence;
            copy.correctAnswer = src.correctAnswer;
            copy.grammarRule = src.grammarRule;
            copy.points = src.points;
            copy.options = src.options;
            Object ansObj = itemsModel.getValueAt(i, 2);
            Object statusObj = itemsModel.getValueAt(i, 4);
            Object explObj = itemsModel.getValueAt(i, 5);
            copy.studentAnswer = ansObj != null ? String.valueOf(ansObj) : src.studentAnswer;
            String stStr = statusObj != null ? String.valueOf(statusObj).trim() : "";
            copy.isCorrect = "CORRECT".equalsIgnoreCase(stStr) || "true".equalsIgnoreCase(stStr);
            copy.isSkipped = "SKIPPED".equalsIgnoreCase(stStr);
            copy.explanation = explObj != null ? String.valueOf(explObj) : src.explanation;
            out.add(copy);
        }
        return out;
    }

    JLabel getScoreBadge() { return scoreBadge; }
    DefaultTableModel getItemsModel() { return itemsModel; }
    DefaultTableModel getCorrectionsModel() { return correctionsModel; }
}
