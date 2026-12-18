/**
 * @file PanelTestSupport.java
 * @brief Package-bridge helpers exposing panel controls strictly to cross-package Swing integration tests.
 */
package com.linguaoptima.desktop.panels;

import javax.swing.*;

public final class PanelTestSupport {
    private PanelTestSupport() {}

    public static void signIn(LoginPanel p, String url, String email, String pwd) {
        p.getServerUrlField().setText(url);
        p.getLoginEmailField().setText(email);
        p.getLoginPasswordField().setText(pwd);
        p.getSignInBtn().doClick();
    }

    public static void exerciseStudentWorkspace(
        StudentWorkspacePanel st,
        com.linguaoptima.client.logic.OfflineDraftStore drafts,
        java.util.concurrent.atomic.AtomicBoolean failFlag,
        java.util.function.Consumer<Boolean> setConfirm,
        java.util.function.Consumer<java.io.File[]> setOpenFiles
    ) {
        // Check read-only table models
        if (st.getTasksTable().getModel().isCellEditable(0, 0)) {
            throw new AssertionError("Expected non-editable tasks cell");
        }
        st.getTasksTable().clearSelection();
        st.getOpenTaskBtn().doClick();
        st.getViewSubmissionBtn().doClick();

        // Empty offline queue notice + empty selection CAT check
        drafts.replacePendingQueue(java.util.List.of());
        st.getRetryOfflineBtn().doClick();
        st.getCatSubmitAnsBtn().doClick();

        st.getTasksTable().setRowSelectionInterval(0, 0);
        st.getOpenTaskBtn().doClick();
        // Submit via embedded TaskSolverPanel to hit onSubmitted callback in StudentWorkspacePanel
        setConfirm.accept(true);
        if (st.getSolverPanel().getAnswerContainer().getComponentCount() > 0
            && st.getSolverPanel().getAnswerContainer().getComponent(0) instanceof javax.swing.JRadioButton rb) {
            rb.doClick();
        }
        st.getSolverPanel().getSubmitBtn().doClick();

        st.getTasksTable().setRowSelectionInterval(0, 0);
        st.getViewSubmissionBtn().doClick();
        st.getAcceptInviteBtn().doClick();
        st.getDeclineInviteBtn().doClick();
        st.getLevelUpBtn().doClick();
        st.getGenerateBtn().doClick();
        st.getCustomRuleArea().setText("Focus on mixed conditionals.");
        st.getGapPracticeBtn().doClick();

        // Essay + Offline Queue + OCR upload
        st.getEssayArea().setText("");
        st.getSubmitEssayBtn().doClick();
        st.getEssayArea().setText("Digital fluency transforms university research.");
        st.getSaveEssayDraftBtn().doClick();
        st.getSubmitEssayBtn().doClick();
        st.getUploadOcrBtn().doClick();
        setOpenFiles.accept(new java.io.File[0]);
        st.getUploadOcrBtn().doClick();

        drafts.enqueueSubmission(new com.linguaoptima.client.dto.SubmissionModels.TextSubmissionPayload("a1", "t1", "queued", "GRAMMAR"));
        st.getRetryOfflineBtn().doClick();

        st.getCatStartBtn().doClick();
        st.getCatAnswerField().setText("");
        st.getCatSubmitAnsBtn().doClick();
        st.getCatAnswerField().setText("A");
        st.getCatSubmitAnsBtn().doClick();
        // Complete manually BEFORE step 2 auto-completes so handleCatComplete() runs while activeSession != null
        st.getCatCompleteBtn().doClick();

        // Start a 2nd CAT session and trigger completed=true auto-completion on 2nd answer
        st.getCatStartBtn().doClick();
        st.getCatAnswerField().setText("B");
        st.getCatSubmitAnsBtn().doClick();

        // Start 3rd CAT session and leave active BEFORE triggering failFlag so submit & complete fail cleanly
        st.getCatStartBtn().doClick();
        failFlag.set(true);
        st.getCatAnswerField().setText("A");
        st.getCatSubmitAnsBtn().doClick();
        st.getCatCompleteBtn().doClick();

        // Failure branches with simulated HTTP 500
        drafts.enqueueSubmission(new com.linguaoptima.client.dto.SubmissionModels.TextSubmissionPayload("a1", "t1", "q2", "GRAMMAR"));
        st.getTasksTable().setRowSelectionInterval(0, 0);
        st.getOpenTaskBtn().doClick();
        st.getViewSubmissionBtn().doClick();
        st.getAcceptInviteBtn().doClick();
        st.getLevelUpBtn().doClick();
        st.getGenerateBtn().doClick();
        st.getEssayArea().setText("Offline fallback test text");
        st.getSubmitEssayBtn().doClick();
        setOpenFiles.accept(new java.io.File[]{new java.io.File("missing.jpg")});
        st.getUploadOcrBtn().doClick();
        st.getRetryOfflineBtn().doClick(); // partial retry fails on first and keeps remaining tail (hits else branch)
        st.getCatStartBtn().doClick();
        st.getRefreshAllBtn().doClick();
        failFlag.set(false);
        st.getCatCompleteBtn().doClick();
        // Also complete without auto-complete first, then click when activeSession == null
        st.getCatCompleteBtn().doClick();
    }

    public static void exerciseNotifications(NotificationsPanel np, java.util.concurrent.atomic.AtomicBoolean failFlag) {
        np.getTable().getModel().isCellEditable(0, 0);
        np.prependLiveNotification(null);
        np.getTable().clearSelection();
        np.getMarkReadBtn().doClick();

        np.getTable().setRowSelectionInterval(0, 0);
        np.getMarkReadBtn().doClick();
        np.getMarkAllReadBtn().doClick();
        np.getRefreshBtn().doClick();

        failFlag.set(true);
        if (np.getTable().getRowCount() > 0) {
            np.getTable().setRowSelectionInterval(0, 0);
            np.getMarkReadBtn().doClick();
        }
        np.getMarkAllReadBtn().doClick();
        np.getRefreshBtn().doClick();
        failFlag.set(false);
    }

    public static void exerciseTeacherWorkspace(
        TeacherWorkspacePanel tr,
        java.util.concurrent.atomic.AtomicBoolean failFlag,
        java.util.function.Consumer<Boolean> setConfirm,
        java.util.function.Consumer<java.io.File> setSaveFile,
        java.util.function.Consumer<java.io.File[]> setOpenFiles,
        java.io.File saveTarget,
        java.io.File openTarget
    ) {
        if (tr.getRosterTable().getModel().isCellEditable(0, 0)) {
            throw new AssertionError("Expected read-only roster");
        }
        // Empty/validation guards
        tr.getNewGroupField().setText("");
        tr.getCreateGroupBtn().doClick();
        tr.getStudentEmailField().setText("bad-email");
        tr.getAddStudentBtn().doClick();
        tr.getRosterTable().clearSelection();
        tr.getRemoveStudentBtn().doClick();
        tr.getLibraryTable().clearSelection();
        tr.getAssignTaskBtn().doClick();
        tr.getTransferTaskBtn().doClick();
        tr.getCloneTemplateBtn().doClick();
        tr.getSubmissionsTable().clearSelection();
        tr.getSaveOverrideBtn().doClick();
        tr.getGradebookTable().clearSelection();
        tr.getOpenGradebookSubBtn().doClick();
        if (tr.getGradebookTable().getRowCount() > 0) {
            tr.getGradebookTable().getModel().isCellEditable(0, 0);
        }
        if (tr.getGradebookTable().getRowCount() > 2) {
            tr.getGradebookTable().setRowSelectionInterval(2, 2);
            tr.getOpenGradebookSubBtn().doClick();
        }
        if (tr.getGradebookTable().getRowCount() > 1) {
            tr.getGradebookTable().setRowSelectionInterval(1, 1);
            tr.getOpenGradebookSubBtn().doClick();
        }
        if (tr.getGradebookTable().getRowCount() > 0) {
            tr.getGradebookTable().setRowSelectionInterval(0, 0);
            tr.getOpenGradebookSubBtn().doClick();
            tr.getSaveOverrideBtn().doClick();
        }
        tr.getCurriculumTable().clearSelection();
        tr.getDeleteCurriculumBtn().doClick();
        setOpenFiles.accept(new java.io.File[0]);
        tr.getUploadCurriculumBtn().doClick();
        setSaveFile.accept(null);
        tr.getExportCsvBtn().doClick();

        setSaveFile.accept(saveTarget);
        setOpenFiles.accept(new java.io.File[]{openTarget});

        tr.getNewGroupField().setText("C1 Seminar");
        tr.getCreateGroupBtn().doClick();
        tr.getStudentEmailField().setText("student@b.com");
        tr.getAddStudentBtn().doClick();
        tr.getRosterTable().setRowSelectionInterval(0, 0);
        tr.getRemoveStudentBtn().doClick();
        tr.getPreviewReportBtn().doClick();
        tr.getExportCsvBtn().doClick();

        tr.getCreateCustomBtn().doClick();
        tr.getPreviewAiBtn().doClick();
        tr.getLibraryTable().setRowSelectionInterval(0, 0);
        tr.getAssignTaskBtn().doClick();
        tr.getTransferTaskBtn().doClick();
        tr.getCloneTemplateBtn().doClick();
        tr.getSubmissionsTable().setRowSelectionInterval(0, 0);
        if (tr.getSubmissionsTable().getRowCount() > 1) {
            tr.getSubmissionsTable().setRowSelectionInterval(1, 1);
            tr.getSubmissionsTable().setRowSelectionInterval(0, 0);
        }
        tr.getSaveOverrideBtn().doClick();

        tr.getStatsGroupsLbl();
        tr.getCurrTopicField().setText("");
        tr.getAddCurriculumBtn().doClick();
        tr.getCurrTopicField().setText("Connectors");
        tr.getAddCurriculumBtn().doClick();
        tr.getUploadCurriculumBtn().doClick();
        tr.getCurriculumTable().setRowSelectionInterval(0, 0);
        tr.getDeleteCurriculumBtn().doClick();

        setConfirm.accept(false);
        tr.getDeleteGroupBtn().doClick();
        setConfirm.accept(true);

        // API failure paths
        failFlag.set(true);
        tr.getNewGroupField().setText("Fail");
        tr.getCreateGroupBtn().doClick();
        tr.getStudentEmailField().setText("s@b.com");
        tr.getAddStudentBtn().doClick();
        tr.getRosterTable().setRowSelectionInterval(0, 0);
        tr.getRemoveStudentBtn().doClick();
        tr.getPreviewReportBtn().doClick();
        tr.getExportCsvBtn().doClick();
        tr.getCreateCustomBtn().doClick();
        tr.getPreviewAiBtn().doClick();
        tr.getLibraryTable().setRowSelectionInterval(0, 0);
        tr.getAssignTaskBtn().doClick();
        tr.getTransferTaskBtn().doClick();
        tr.getCloneTemplateBtn().doClick();
        tr.getSubmissionsTable().setRowSelectionInterval(0, 0);
        if (tr.getSubmissionsTable().getRowCount() > 1) {
            tr.getSubmissionsTable().setRowSelectionInterval(1, 1);
            tr.getSubmissionsTable().setRowSelectionInterval(0, 0);
        }
        tr.getSaveOverrideBtn().doClick();
        if (tr.getGradebookTable().getRowCount() > 0) {
            tr.getGradebookTable().setRowSelectionInterval(0, 0);
            tr.getOpenGradebookSubBtn().doClick();
        }
        tr.getStatsGroupsLbl();
        tr.getCurrTopicField().setText("");
        tr.getAddCurriculumBtn().doClick();
        tr.getCurrTopicField().setText("Connectors");
        tr.getAddCurriculumBtn().doClick();
        tr.getUploadCurriculumBtn().doClick();
        tr.getCurriculumTable().setRowSelectionInterval(0, 0);
        tr.getDeleteCurriculumBtn().doClick();
        tr.getDeleteGroupBtn().doClick();
        failFlag.set(false);
        tr.getDeleteGroupBtn().doClick();
    }

    public static void exerciseProfileSettings(
        ProfileSettingsPanel pr,
        java.util.concurrent.atomic.AtomicBoolean failFlag,
        java.util.function.Consumer<Boolean> setConfirm
    ) {
        if (pr.getKeysTable().getRowCount() > 0) {
            pr.getKeysTable().getModel().isCellEditable(0, 0);
        }
        // Validation checks
        pr.getCurrentPwdField().setText("");
        pr.getNewPwdField().setText("12");
        pr.getChangePwdBtn().doClick();
        pr.getKeySecretField().setText("");
        pr.getAddKeyBtn().doClick();
        pr.getKeysTable().clearSelection();
        pr.getDeleteKeyBtn().doClick();

        pr.getSaveProfileBtn().doClick();
        pr.getTierStatusLabel();
        pr.getCurrentPwdField().setText("oldpass1");
        pr.getNewPwdField().setText("newpass1");
        pr.getChangePwdBtn().doClick();
        pr.getUpgradeBtn().doClick();
        pr.getDowngradeBtn().doClick();
        pr.getKeySecretField().setText("sk-or-secret");
        pr.getAddKeyBtn().doClick();
        pr.getKeysTable().setRowSelectionInterval(0, 0);
        pr.getDeleteKeyBtn().doClick();

        setConfirm.accept(false);
        pr.getDeleteAccountBtn().doClick();
        setConfirm.accept(true);

        failFlag.set(true);
        pr.getSaveProfileBtn().doClick();
        pr.getTierStatusLabel();
        pr.getCurrentPwdField().setText("oldpass1");
        pr.getNewPwdField().setText("newpass1");
        pr.getChangePwdBtn().doClick();
        pr.getUpgradeBtn().doClick();
        pr.getDowngradeBtn().doClick();
        pr.getKeySecretField().setText("sk-or-secret");
        pr.getAddKeyBtn().doClick();
        if (pr.getKeysTable().getRowCount() > 0) {
            pr.getKeysTable().setRowSelectionInterval(0, 0);
            pr.getDeleteKeyBtn().doClick();
        }
        pr.getQuickSwitchRoleBtn().doClick();
        failFlag.set(false);

        pr.getQuickSwitchRoleBtn().doClick();
    }

    public static void exerciseNullDraftAndAccessors(StudentWorkspacePanel st, StudentWorkspacePanel noDraftPanel) {
        if (st.getTabs() == null || st.getReviewPanel() == null) {
            throw new AssertionError("Expected non-null tabs and review panel");
        }
        st.getTabs().setSelectedIndex(0);
        st.getRefreshAllBtn().doClick();
        st.getAcceptInviteBtn().doClick();
        st.getCatSubmitAnsBtn().setEnabled(true);
        st.getCatSubmitAnsBtn().doClick();
        st.getCatCompleteBtn().setEnabled(true);
        st.getCatCompleteBtn().doClick();
        st.getCatStartBtn().doClick(); // hits generate-new CAT assignment branch when no pending task exists
        noDraftPanel.getRetryOfflineBtn().doClick();
        noDraftPanel.getCatCompleteBtn().doClick();
        TeacherWorkspacePanel emptyTeacher =
            new TeacherWorkspacePanel(
                new com.linguaoptima.client.logic.AppSessionController(
                    new com.linguaoptima.client.net.LinguaOptimaApiClient(new com.linguaoptima.client.net.TokenPersistence.InMemory())
                ),
                com.linguaoptima.desktop.ui.BackgroundTaskRunner.SYNCHRONOUS,
                new com.linguaoptima.desktop.ui.DialogService.SwingDialogs()
            );
        emptyTeacher.getDeleteGroupBtn().doClick();
        emptyTeacher.getPreviewReportBtn().doClick();
        emptyTeacher.getExportCsvBtn().doClick();
    }

    public static void exerciseSecurityExit(ProfileSettingsPanel pr, java.util.concurrent.atomic.AtomicBoolean failFlag) {
        failFlag.set(true);
        pr.getLogoutAllBtn().doClick();
        pr.getDeleteAccountBtn().doClick();
        failFlag.set(false);
        pr.getLogoutAllBtn().doClick();
        pr.getDeleteAccountBtn().doClick();
    }

    public static void exerciseBadDraftRetry(StudentWorkspacePanel badDraftPanel) {
        badDraftPanel.getRetryOfflineBtn().doClick();
    }
}
