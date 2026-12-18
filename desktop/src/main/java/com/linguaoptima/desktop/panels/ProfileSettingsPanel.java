/**
 * @file ProfileSettingsPanel.java
 * @brief Java Swing account settings panel covering profile details, role toggle, password update, subscription tier, and BYOK API keys.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.AuthModels.*;
import com.linguaoptima.client.dto.EducatorModels.*;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.TextMetricsHelper;
import com.linguaoptima.client.model.enums.AIProvider;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.Role;
import com.linguaoptima.client.model.enums.ClientEnums.SubscriptionTier;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.Collections;
import java.util.List;

/**
 * @brief User account, subscription billing, and encrypted BYOK key management panel.
 */
public class ProfileSettingsPanel extends JPanel {
    private final AppSessionController sessionController;
    private final BackgroundTaskRunner runner;
    private final DialogService dialogs;
    private final Runnable onSessionChanged;

    // Profile form
    private final JTextField fullNameField = new JTextField(20);
    private final JTextField aliasField = new JTextField(20);
    private final JComboBox<CefrLevel> cefrBox = new JComboBox<>(CefrLevel.values());
    private final JComboBox<Role> roleBox = new JComboBox<>(new Role[]{Role.STUDENT, Role.TEACHER});
    private final JButton saveProfileBtn = ThemePalette.createPrimaryButton("Save Profile Changes");
    private final JButton quickSwitchRoleBtn = ThemePalette.createSecondaryButton("Toggle Student / Teacher Role");

    // Password change
    private final JPasswordField currentPwdField = new JPasswordField(14);
    private final JPasswordField newPwdField = new JPasswordField(14);
    private final JButton changePwdBtn = ThemePalette.createSecondaryButton("Update Password");

    // Subscription & usage
    private final JLabel tierStatusLabel = new JLabel("Tier: FREE · Weekly Tasks: 0 / 3");
    private final JComboBox<SubscriptionTier> targetTierBox = new JComboBox<>(new SubscriptionTier[]{SubscriptionTier.PREMIUM, SubscriptionTier.EDUCATOR});
    private final JButton upgradeBtn = ThemePalette.createPrimaryButton("Upgrade Subscription");
    private final JButton downgradeBtn = ThemePalette.createSecondaryButton("Downgrade to Free");

    // BYOK AI keys
    private List<ApiKeyEntry> loadedKeys = Collections.emptyList();
    private final DefaultTableModel keysModel = new DefaultTableModel(new Object[]{"ID", "Provider", "Model", "Created"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable keysTable = new JTable(keysModel);
    private final JComboBox<AIProvider> keyProviderBox = new JComboBox<>(AIProvider.values());
    private final JTextField keySecretField = new JTextField(16);
    private final JButton addKeyBtn = ThemePalette.createPrimaryButton("Encrypt & Save Key");
    private final JButton deleteKeyBtn = ThemePalette.createSecondaryButton("Delete Key");

    // Security / danger actions
    private final JButton logoutAllBtn = ThemePalette.createSecondaryButton("Sign Out All Devices");
    private final JButton deleteAccountBtn = ThemePalette.createSecondaryButton("Delete Account");

    /**
     * @brief Constructs a ProfileSettingsPanel bound to shared AppSessionController.
     * @param sessionController Shared session state coordinator.
     * @param runner Background task runner.
     * @param dialogs UI dialog helper.
     * @param onSessionChanged Callback notified when role changes or account signs out/deletes.
     */
    public ProfileSettingsPanel(
        AppSessionController sessionController,
        BackgroundTaskRunner runner,
        DialogService dialogs,
        Runnable onSessionChanged
    ) {
        this.sessionController = sessionController;
        this.runner = runner;
        this.dialogs = dialogs;
        this.onSessionChanged = onSessionChanged;

        setLayout(new BorderLayout(12, 12));
        setBackground(ThemePalette.BG_SURFACE);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel topGrid = new JPanel(new GridLayout(1, 2, 12, 0));
        topGrid.setOpaque(false);
        topGrid.add(buildProfileCard());
        topGrid.add(buildSecurityAndPlanCard());

        add(topGrid, BorderLayout.NORTH);
        add(buildByokCard(), BorderLayout.CENTER);

        wireActions();
    }

    private JPanel buildProfileCard() {
        JPanel card = ThemePalette.createCard(new BorderLayout(0, 10));
        JLabel hdr = new JLabel("Academic Profile & CEFR Target");
        hdr.setFont(ThemePalette.FONT_SUBTITLE);

        JPanel form = new JPanel(new GridLayout(4, 2, 8, 8));
        form.setOpaque(false);
        form.add(new JLabel("Full Name:"));
        form.add(fullNameField);
        form.add(new JLabel("Leaderboard Alias:"));
        form.add(aliasField);
        form.add(new JLabel("Target CEFR Level:"));
        form.add(cefrBox);
        form.add(new JLabel("Workspace Role:"));
        form.add(roleBox);

        JPanel btns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        btns.setOpaque(false);
        btns.add(saveProfileBtn);
        btns.add(quickSwitchRoleBtn);

        card.add(hdr, BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        card.add(btns, BorderLayout.SOUTH);
        return card;
    }

    private JPanel buildSecurityAndPlanCard() {
        JPanel card = ThemePalette.createCard(new BorderLayout(0, 10));
        JLabel hdr = new JLabel("Subscription Plan & Account Security");
        hdr.setFont(ThemePalette.FONT_SUBTITLE);

        JPanel center = new JPanel();
        center.setLayout(new BoxLayout(center, BoxLayout.Y_AXIS));
        center.setOpaque(false);

        tierStatusLabel.setFont(ThemePalette.FONT_BOLD);
        tierStatusLabel.setForeground(ThemePalette.PRIMARY);
        JPanel planRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        planRow.setOpaque(false);
        planRow.add(tierStatusLabel);
        JPanel planActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        planActions.setOpaque(false);
        planActions.add(targetTierBox);
        planActions.add(upgradeBtn);
        planActions.add(downgradeBtn);

        JPanel pwdRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        pwdRow.setOpaque(false);
        pwdRow.add(new JLabel("Current:"));
        pwdRow.add(currentPwdField);
        pwdRow.add(new JLabel("New:"));
        pwdRow.add(newPwdField);
        pwdRow.add(changePwdBtn);

        JPanel dangerRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));
        dangerRow.setOpaque(false);
        deleteAccountBtn.setForeground(ThemePalette.ROSE);
        dangerRow.add(logoutAllBtn);
        dangerRow.add(deleteAccountBtn);

        center.add(planRow);
        center.add(planActions);
        center.add(pwdRow);
        center.add(dangerRow);

        card.add(hdr, BorderLayout.NORTH);
        card.add(center, BorderLayout.CENTER);
        return card;
    }

    private JPanel buildByokCard() {
        JPanel card = ThemePalette.createCard(new BorderLayout(0, 8));
        JLabel hdr = new JLabel("BYOK AI Provider Keys (AES-GCM Server Encrypted)");
        hdr.setFont(ThemePalette.FONT_SUBTITLE);

        JPanel addRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        addRow.setOpaque(false);
        addRow.add(new JLabel("Provider:"));
        addRow.add(keyProviderBox);
        addRow.add(new JLabel("API Secret:"));
        addRow.add(keySecretField);
        addRow.add(addKeyBtn);
        addRow.add(deleteKeyBtn);

        card.add(hdr, BorderLayout.NORTH);
        card.add(new JScrollPane(keysTable), BorderLayout.CENTER);
        card.add(addRow, BorderLayout.SOUTH);
        return card;
    }

    private void wireActions() {
        saveProfileBtn.addActionListener(e -> handleSaveProfile());
        quickSwitchRoleBtn.addActionListener(e -> handleToggleRole());
        changePwdBtn.addActionListener(e -> handleChangePassword());
        upgradeBtn.addActionListener(e -> handleUpgrade());
        downgradeBtn.addActionListener(e -> handleDowngrade());
        addKeyBtn.addActionListener(e -> handleAddKey());
        deleteKeyBtn.addActionListener(e -> handleDeleteKey());
        logoutAllBtn.addActionListener(e -> handleLogoutAll());
        deleteAccountBtn.addActionListener(e -> handleDeleteAccount());
    }

    /**
     * @brief Loads current profile fields, subscription usage, and BYOK API keys from shared controller.
     */
    public void refreshData() {
        UserProfile u = sessionController.getCurrentUser();
        if (u != null) {
            fullNameField.setText(u.fullName != null ? u.fullName : "");
            aliasField.setText(u.displayAlias != null ? u.displayAlias : "");
            cefrBox.setSelectedItem(u.cefrLevel != null ? u.cefrLevel : CefrLevel.B1);
            roleBox.setSelectedItem(u.role == Role.TEACHER ? Role.TEACHER : Role.STUDENT);
        }

        SubscriptionInfo sub = sessionController.getSubscription();
        UsageInfo usage = sessionController.getUsage();
        String tierName = sub != null && sub.tier != null ? sub.tier.name() : "FREE";
        int used = usage != null ? usage.weekEvaluations : 0;
        Integer limit = usage != null ? usage.evaluationLimit : Integer.valueOf(3);
        tierStatusLabel.setText("Tier: " + tierName + " · Weekly Evaluations: " + used + " / " + (limit == null || limit < 0 ? "Unlimited" : limit));

        runner.runAsync(() -> sessionController.getApiClient().getApiKeys(), keys -> {
            this.loadedKeys = keys != null ? keys : Collections.emptyList();
            keysModel.setRowCount(0);
            for (ApiKeyEntry k : loadedKeys) {
                keysModel.addRow(new Object[]{k.id, k.provider, k.modelName, k.createdAt});
            }
        }, err -> dialogs.showError(this, "API Keys Error", err.getMessage()));
    }

    private void handleSaveProfile() {
        UpdateUserRequest req = new UpdateUserRequest();
        req.fullName = fullNameField.getText().trim();
        req.displayAlias = aliasField.getText().trim();
        req.cefrLevel = (CefrLevel) cefrBox.getSelectedItem();
        req.role = (Role) roleBox.getSelectedItem();
        runner.runAsync(() -> sessionController.updateProfile(req), updated -> {
            dialogs.showInfo(this, "Profile Updated", "Saved settings for " + updated.bestDisplayName() + ".");
            onSessionChanged.run();
        }, err -> dialogs.showError(this, "Update Failed", err.getMessage()));
    }

    private void handleToggleRole() {
        runner.runAsync(sessionController::toggleRole, updated -> {
            dialogs.showInfo(this, "Workspace Switched", "Switched role to " + updated.role.name() + ".");
            onSessionChanged.run();
        }, err -> dialogs.showError(this, "Role Switch Failed", err.getMessage()));
    }

    private void handleChangePassword() {
        String curr = new String(currentPwdField.getPassword());
        String next = new String(newPwdField.getPassword());
        String errMsg = TextMetricsHelper.validatePassword(next);
        if (errMsg != null || curr.isBlank()) {
            dialogs.showError(this, "Validation", errMsg != null ? errMsg : "Enter current password.");
            return;
        }
        ChangePasswordRequest req = new ChangePasswordRequest();
        req.oldPassword = curr;
        req.newPassword = next;
        runner.runAsync(() -> {
            sessionController.getApiClient().changePassword(req);
            return null;
        }, v -> {
            currentPwdField.setText("");
            newPwdField.setText("");
            dialogs.showInfo(this, "Password Changed", "Password updated cleanly.");
        }, err -> dialogs.showError(this, "Password Error", err.getMessage()));
    }

    private void handleUpgrade() {
        UpgradePayload payload = new UpgradePayload();
        payload.targetTier = (SubscriptionTier) targetTierBox.getSelectedItem();
        runner.runAsync(() -> {
            var res = sessionController.getApiClient().upgradeSubscription(payload);
            sessionController.refreshDashboardMeta();
            return res;
        }, info -> {
            refreshData();
            dialogs.showInfo(this, "Subscribed", "Upgrade processed (" + (info != null ? info.transactionId : "OK") + ").");
        }, err -> dialogs.showError(this, "Upgrade Failed", err.getMessage()));
    }

    private void handleDowngrade() {
        runner.runAsync(() -> {
            sessionController.getApiClient().downgradeSubscription();
            sessionController.refreshDashboardMeta();
            return null;
        }, v -> {
            refreshData();
            dialogs.showInfo(this, "Downgraded", "Plan reverted to FREE tier.");
        }, err -> dialogs.showError(this, "Downgrade Failed", err.getMessage()));
    }

    private void handleAddKey() {
        String secret = keySecretField.getText().trim();
        if (secret.isEmpty()) {
            dialogs.showError(this, "Validation", "Enter an API key secret.");
            return;
        }
        CreateApiKeyPayload payload = new CreateApiKeyPayload();
        AIProvider prov = (AIProvider) keyProviderBox.getSelectedItem();
        payload.provider = prov;
        payload.rawKey = secret;
        payload.modelName = prov.getDefaultModel();
        runner.runAsync(() -> sessionController.getApiClient().addApiKey(payload), saved -> {
            keySecretField.setText("");
            dialogs.showInfo(this, "Key Added", "Encrypted and stored " + saved.provider + " key.");
            refreshData();
        }, err -> dialogs.showError(this, "Save Key Failed", err.getMessage()));
    }

    private void handleDeleteKey() {
        int row = keysTable.getSelectedRow();
        if (row < 0 || row >= loadedKeys.size()) {
            dialogs.showError(this, "Selection Required", "Select an API key row to remove.");
            return;
        }
        String keyId = loadedKeys.get(row).id;
        runner.runAsync(() -> {
            sessionController.getApiClient().deleteApiKey(keyId);
            return null;
        }, v -> refreshData(), err -> dialogs.showError(this, "Delete Key Failed", err.getMessage()));
    }

    private void handleLogoutAll() {
        runner.runAsync(() -> {
            sessionController.getApiClient().logoutAllDevices();
            return null;
        }, v -> {
            dialogs.showInfo(this, "Signed Out Everywhere", "Revoked all refresh tokens across all devices.");
            onSessionChanged.run();
        }, err -> dialogs.showError(this, "Logout Failed", err.getMessage()));
    }

    private void handleDeleteAccount() {
        if (!dialogs.confirm(this, "Delete Account", "Permanently delete your account and all data?")) {
            return;
        }
        runner.runAsync(() -> {
            sessionController.getApiClient().deleteAccount();
            sessionController.logout();
            return null;
        }, v -> {
            dialogs.showInfo(this, "Account Deleted", "Your account has been permanently removed.");
            onSessionChanged.run();
        }, err -> dialogs.showError(this, "Delete Account Failed", err.getMessage()));
    }

    // Package-private accessors for deterministic headless Swing tests
    JButton getSaveProfileBtn() { return saveProfileBtn; }
    JButton getQuickSwitchRoleBtn() { return quickSwitchRoleBtn; }
    JButton getChangePwdBtn() { return changePwdBtn; }
    JPasswordField getCurrentPwdField() { return currentPwdField; }
    JPasswordField getNewPwdField() { return newPwdField; }
    JButton getUpgradeBtn() { return upgradeBtn; }
    JButton getDowngradeBtn() { return downgradeBtn; }
    JTextField getKeySecretField() { return keySecretField; }
    JButton getAddKeyBtn() { return addKeyBtn; }
    JButton getDeleteKeyBtn() { return deleteKeyBtn; }
    JTable getKeysTable() { return keysTable; }
    JButton getLogoutAllBtn() { return logoutAllBtn; }
    JButton getDeleteAccountBtn() { return deleteAccountBtn; }
    JLabel getTierStatusLabel() { return tierStatusLabel; }
}
