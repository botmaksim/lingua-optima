/**
 * @file LoginPanel.java
 * @brief Java Swing authentication screen supporting Sign In, 2-step Registration, Password Reset, and server endpoint config.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.AuthModels.RegisterRequest;
import com.linguaoptima.client.dto.AuthModels.ResetPasswordRequest;
import com.linguaoptima.client.dto.AuthModels.UserProfile;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.TextMetricsHelper;
import com.linguaoptima.client.model.enums.CefrLevel;
import com.linguaoptima.client.model.enums.ClientEnums.Role;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;

/**
 * @brief Swing authentication view bound cleanly to shared AppSessionController.
 */
public class LoginPanel extends JPanel {
    private final AppSessionController sessionController;
    private final BackgroundTaskRunner runner;
    private final Runnable onAuthSuccess;

    private final JTextField serverUrlField;
    private final JTabbedPane authTabs = new JTabbedPane();

    // Sign In fields
    private final JTextField loginEmailField = styledField("name@example.com");
    private final JPasswordField loginPasswordField = new JPasswordField();
    private final JButton signInBtn = ThemePalette.createPrimaryButton("Sign In with Email");

    // Register fields
    private final JTextField regEmailField = styledField("student@example.com");
    private final JTextField regNameField = styledField("Alexander Volkov");
    private final JPasswordField regPasswordField = new JPasswordField();
    private final JComboBox<Role> regRoleBox = new JComboBox<>(new Role[]{Role.STUDENT, Role.TEACHER});
    private final JComboBox<CefrLevel> regLevelBox = new JComboBox<>(CefrLevel.values());
    private final JTextField regCodeField = styledField("6-digit verification code");
    private final JButton sendCodeBtn = ThemePalette.createSecondaryButton("Send Code");
    private final JButton registerBtn = ThemePalette.createPrimaryButton("Create Account");

    // Reset Password fields
    private final JTextField resetEmailField = styledField("account@example.com");
    private final JTextField resetCodeField = styledField("6-digit code");
    private final JPasswordField resetPasswordField = new JPasswordField();
    private final JButton requestResetBtn = ThemePalette.createSecondaryButton("Request Reset Email");
    private final JButton confirmResetBtn = ThemePalette.createPrimaryButton("Reset Password");

    private final JLabel statusLabel = new JLabel(" ");

    /**
     * @brief Constructs a LoginPanel bound to shared session controller and async task runner.
     * @param sessionController Shared session controller.
     * @param runner Background task runner (SwingWorker in prod, synchronous in tests).
     * @param onAuthSuccess Callback invoked after successful login or registration.
     */
    public LoginPanel(
        AppSessionController sessionController,
        BackgroundTaskRunner runner,
        Runnable onAuthSuccess
    ) {
        this.sessionController = sessionController;
        this.runner = runner;
        this.onAuthSuccess = onAuthSuccess;
        this.serverUrlField = styledField("");
        this.serverUrlField.setText(sessionController.getApiClient().getApiBaseUrl().replaceAll("/api$", ""));

        setLayout(new GridBagLayout());
        setBackground(ThemePalette.BG_SURFACE);

        JPanel card = ThemePalette.createCard(new BorderLayout(0, 12));
        card.setPreferredSize(new Dimension(470, 560));

        // Top branding header
        JPanel brandHeader = new JPanel();
        brandHeader.setLayout(new BoxLayout(brandHeader, BoxLayout.Y_AXIS));
        brandHeader.setOpaque(false);

        JLabel badge = new JLabel("LO · Lingua Optima Desktop");
        badge.setFont(new Font("SansSerif", Font.BOLD, 16));
        badge.setForeground(ThemePalette.PRIMARY);
        badge.setAlignmentX(Component.LEFT_ALIGNMENT);

        JLabel subtitle = new JLabel("Academic English Platform · Java Swing Edition");
        subtitle.setFont(ThemePalette.FONT_SMALL);
        subtitle.setForeground(ThemePalette.TEXT_MUTED);
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);

        brandHeader.add(badge);
        brandHeader.add(Box.createVerticalStrut(4));
        brandHeader.add(subtitle);
        card.add(brandHeader, BorderLayout.NORTH);

        // Tabs
        loginPasswordField.setBorder(ThemePalette.inputBorder());
        regPasswordField.setBorder(ThemePalette.inputBorder());
        resetPasswordField.setBorder(ThemePalette.inputBorder());
        regLevelBox.setSelectedItem(CefrLevel.B1);

        authTabs.addTab("Sign In", buildLoginTab());
        authTabs.addTab("Create Account", buildRegisterTab());
        authTabs.addTab("Reset Password", buildResetTab());
        card.add(authTabs, BorderLayout.CENTER);

        // Server URL + Status bar footer
        JPanel footer = new JPanel(new BorderLayout(6, 6));
        footer.setOpaque(false);
        footer.setBorder(new EmptyBorder(6, 0, 0, 0));

        JPanel serverRow = new JPanel(new BorderLayout(6, 0));
        serverRow.setOpaque(false);
        JLabel srvLbl = new JLabel("API Server:");
        srvLbl.setFont(ThemePalette.FONT_SMALL);
        srvLbl.setForeground(ThemePalette.TEXT_MUTED);
        serverRow.add(srvLbl, BorderLayout.WEST);
        serverRow.add(serverUrlField, BorderLayout.CENTER);

        statusLabel.setFont(ThemePalette.FONT_SMALL);
        statusLabel.setForeground(ThemePalette.TEXT_MUTED);
        footer.add(serverRow, BorderLayout.NORTH);
        footer.add(statusLabel, BorderLayout.SOUTH);
        card.add(footer, BorderLayout.SOUTH);

        add(card);
        wireEvents();
    }

    private JPanel buildLoginTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(ThemePalette.BG_CARD);
        p.setBorder(new EmptyBorder(12, 6, 12, 6));
        GridBagConstraints c = gbc();

        addLabeledRow(p, c, 0, "Email Address", loginEmailField);
        addLabeledRow(p, c, 1, "Password", loginPasswordField);

        c.gridy = 4;
        c.insets = new Insets(14, 0, 4, 0);
        p.add(signInBtn, c);

        c.gridy = 5;
        c.weighty = 1.0;
        p.add(Box.createGlue(), c);
        return p;
    }

    private JPanel buildRegisterTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(ThemePalette.BG_CARD);
        p.setBorder(new EmptyBorder(10, 6, 10, 6));
        GridBagConstraints c = gbc();

        addLabeledRow(p, c, 0, "Full Name", regNameField);
        addLabeledRow(p, c, 1, "Email Address", regEmailField);
        addLabeledRow(p, c, 2, "Password (min 6 chars)", regPasswordField);

        JPanel metaRow = new JPanel(new GridLayout(1, 2, 8, 0));
        metaRow.setOpaque(false);
        metaRow.add(regRoleBox);
        metaRow.add(regLevelBox);
        c.gridy = 6;
        c.insets = new Insets(6, 0, 4, 0);
        p.add(metaRow, c);

        JPanel codeRow = new JPanel(new BorderLayout(6, 0));
        codeRow.setOpaque(false);
        codeRow.add(regCodeField, BorderLayout.CENTER);
        codeRow.add(sendCodeBtn, BorderLayout.EAST);
        c.gridy = 7;
        p.add(codeRow, c);

        c.gridy = 8;
        c.insets = new Insets(10, 0, 4, 0);
        p.add(registerBtn, c);
        return p;
    }

    private JPanel buildResetTab() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(ThemePalette.BG_CARD);
        p.setBorder(new EmptyBorder(12, 6, 12, 6));
        GridBagConstraints c = gbc();

        addLabeledRow(p, c, 0, "Account Email", resetEmailField);
        c.gridy = 2;
        c.insets = new Insets(6, 0, 10, 0);
        p.add(requestResetBtn, c);

        addLabeledRow(p, c, 2, "6-Digit Code", resetCodeField);
        addLabeledRow(p, c, 3, "New Password", resetPasswordField);
        c.gridy = 8;
        c.insets = new Insets(10, 0, 4, 0);
        p.add(confirmResetBtn, c);
        return p;
    }

    private void wireEvents() {
        signInBtn.addActionListener(e -> handleSignIn());
        sendCodeBtn.addActionListener(e -> handleSendVerificationCode());
        registerBtn.addActionListener(e -> handleRegister());
        requestResetBtn.addActionListener(e -> handleRequestReset());
        confirmResetBtn.addActionListener(e -> handleConfirmReset());
    }

    private void syncServerUrl() {
        sessionController.getApiClient().setBaseUrl(serverUrlField.getText());
    }

    private void setStatus(String text, Color color) {
        statusLabel.setText(text);
        statusLabel.setForeground(color);
    }

    private void handleSignIn() {
        syncServerUrl();
        String email = loginEmailField.getText().trim();
        String password = new String(loginPasswordField.getPassword());
        if (!TextMetricsHelper.isValidEmail(email)) {
            setStatus("Please enter a valid email address.", ThemePalette.ROSE);
            return;
        }
        String pwErr = TextMetricsHelper.validatePassword(password);
        if (pwErr != null) {
            setStatus(pwErr, ThemePalette.ROSE);
            return;
        }

        signInBtn.setEnabled(false);
        setStatus("Signing in...", ThemePalette.TEXT_MUTED);
        runner.<UserProfile>runAsync(
            () -> sessionController.login(email, password),
            user -> {
                signInBtn.setEnabled(true);
                setStatus("Signed in as " + user.bestDisplayName(), ThemePalette.EMERALD);
                if (onAuthSuccess != null) {
                    onAuthSuccess.run();
                }
            },
            err -> {
                signInBtn.setEnabled(true);
                setStatus("Sign-in failed: " + err.getMessage(), ThemePalette.ROSE);
            }
        );
    }

    private void handleSendVerificationCode() {
        syncServerUrl();
        String email = regEmailField.getText().trim();
        if (!TextMetricsHelper.isValidEmail(email)) {
            setStatus("Enter a valid registration email first.", ThemePalette.ROSE);
            return;
        }
        sendCodeBtn.setEnabled(false);
        setStatus("Sending 6-digit verification code...", ThemePalette.TEXT_MUTED);
        runner.runAsync(
            () -> sessionController.getApiClient().sendVerificationCode(email),
            res -> {
                sendCodeBtn.setEnabled(true);
                setStatus("Verification code dispatched to " + email, ThemePalette.EMERALD);
            },
            err -> {
                sendCodeBtn.setEnabled(true);
                setStatus("Failed to send code: " + err.getMessage(), ThemePalette.ROSE);
            }
        );
    }

    private void handleRegister() {
        syncServerUrl();
        String email = regEmailField.getText().trim();
        String fullName = regNameField.getText().trim();
        String password = new String(regPasswordField.getPassword());
        String code = regCodeField.getText().trim();
        if (fullName.isBlank() || !TextMetricsHelper.isValidEmail(email) || code.isBlank()) {
            setStatus("Name, valid email, and verification code are required.", ThemePalette.ROSE);
            return;
        }
        String pwErr = TextMetricsHelper.validatePassword(password);
        if (pwErr != null) {
            setStatus(pwErr, ThemePalette.ROSE);
            return;
        }

        RegisterRequest req = new RegisterRequest();
        req.fullName = fullName;
        req.email = email;
        req.password = password;
        req.role = (Role) regRoleBox.getSelectedItem();
        req.cefrLevel = (CefrLevel) regLevelBox.getSelectedItem();
        req.verificationCode = code;

        registerBtn.setEnabled(false);
        setStatus("Creating account...", ThemePalette.TEXT_MUTED);
        runner.<UserProfile>runAsync(
            () -> sessionController.register(req),
            user -> {
                registerBtn.setEnabled(true);
                setStatus("Welcome, " + user.bestDisplayName() + "!", ThemePalette.EMERALD);
                if (onAuthSuccess != null) {
                    onAuthSuccess.run();
                }
            },
            err -> {
                registerBtn.setEnabled(true);
                setStatus("Registration failed: " + err.getMessage(), ThemePalette.ROSE);
            }
        );
    }

    private void handleRequestReset() {
        syncServerUrl();
        String email = resetEmailField.getText().trim();
        if (!TextMetricsHelper.isValidEmail(email)) {
            setStatus("Enter a valid account email.", ThemePalette.ROSE);
            return;
        }
        requestResetBtn.setEnabled(false);
        runner.<Boolean>runAsync(
            () -> {
                sessionController.getApiClient().forgotPassword(email);
                return true;
            },
            ok -> {
                requestResetBtn.setEnabled(true);
                setStatus("Password reset instructions sent if account exists.", ThemePalette.EMERALD);
            },
            err -> {
                requestResetBtn.setEnabled(true);
                setStatus("Reset request failed: " + err.getMessage(), ThemePalette.ROSE);
            }
        );
    }

    private void handleConfirmReset() {
        syncServerUrl();
        ResetPasswordRequest req = new ResetPasswordRequest();
        req.email = resetEmailField.getText().trim();
        req.code = resetCodeField.getText().trim();
        req.newPassword = new String(resetPasswordField.getPassword());
        if (!TextMetricsHelper.isValidEmail(req.email) || req.code.isBlank()) {
            setStatus("Email and verification code are required.", ThemePalette.ROSE);
            return;
        }
        String pwErr = TextMetricsHelper.validatePassword(req.newPassword);
        if (pwErr != null) {
            setStatus(pwErr, ThemePalette.ROSE);
            return;
        }
        confirmResetBtn.setEnabled(false);
        runner.runAsync(
            () -> sessionController.getApiClient().resetPassword(req),
            res -> {
                confirmResetBtn.setEnabled(true);
                setStatus("Password reset complete. Sign in on the first tab.", ThemePalette.EMERALD);
                authTabs.setSelectedIndex(0);
            },
            err -> {
                confirmResetBtn.setEnabled(true);
                setStatus("Password reset failed: " + err.getMessage(), ThemePalette.ROSE);
            }
        );
    }

    // ---- Package-visible accessors for clean headless JUnit verification ----
    JTextField getServerUrlField() { return serverUrlField; }
    JTextField getLoginEmailField() { return loginEmailField; }
    JPasswordField getLoginPasswordField() { return loginPasswordField; }
    JButton getSignInBtn() { return signInBtn; }
    JTextField getRegEmailField() { return regEmailField; }
    JTextField getRegNameField() { return regNameField; }
    JPasswordField getRegPasswordField() { return regPasswordField; }
    JTextField getRegCodeField() { return regCodeField; }
    JButton getSendCodeBtn() { return sendCodeBtn; }
    JButton getRegisterBtn() { return registerBtn; }
    JTextField getResetEmailField() { return resetEmailField; }
    JTextField getResetCodeField() { return resetCodeField; }
    JPasswordField getResetPasswordField() { return resetPasswordField; }
    JButton getRequestResetBtn() { return requestResetBtn; }
    JButton getConfirmResetBtn() { return confirmResetBtn; }
    JLabel getStatusLabel() { return statusLabel; }

    private static JTextField styledField(String toolTip) {
        JTextField f = new JTextField();
        f.setFont(ThemePalette.FONT_BODY);
        f.setBorder(ThemePalette.inputBorder());
        if (!toolTip.isEmpty()) {
            f.setToolTipText(toolTip);
        }
        return f;
    }

    private static GridBagConstraints gbc() {
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1.0;
        return c;
    }

    private static void addLabeledRow(JPanel p, GridBagConstraints c, int rowIdx, String title, JComponent field) {
        JLabel lbl = new JLabel(title);
        lbl.setFont(ThemePalette.FONT_SMALL);
        lbl.setForeground(ThemePalette.TEXT_MUTED);
        c.gridy = rowIdx * 2;
        c.insets = new Insets(6, 0, 2, 0);
        p.add(lbl, c);

        c.gridy = rowIdx * 2 + 1;
        c.insets = new Insets(0, 0, 4, 0);
        p.add(field, c);
    }
}
