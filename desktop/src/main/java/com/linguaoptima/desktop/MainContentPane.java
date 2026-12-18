/**
 * @file MainContentPane.java
 * @brief Root Java Swing panel coordinating CardLayout navigation, role switcher, top navbar, and live SSE notification delivery.
 */
package com.linguaoptima.desktop;

import com.linguaoptima.client.dto.AuthModels.UserProfile;
import com.linguaoptima.client.dto.EducatorModels.NotificationItem;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.OfflineDraftStore;
import com.linguaoptima.client.net.HttpTransport.StreamHandle;
import com.linguaoptima.client.net.SseNotificationClient;
import com.linguaoptima.desktop.panels.*;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * @brief Headless-testable root panel housing Login, Student, Teacher, Profile, and Notifications views.
 */
public class MainContentPane extends JPanel implements AppSessionController.SessionListener {
    public static final String CARD_LOGIN = "LOGIN";
    public static final String CARD_STUDENT = "STUDENT";
    public static final String CARD_TEACHER = "TEACHER";
    public static final String CARD_PROFILE = "PROFILE";
    public static final String CARD_NOTIFICATIONS = "NOTIFICATIONS";

    private final AppSessionController sessionController;
    private final BackgroundTaskRunner runner;
    private final DialogService dialogs;

    private final CardLayout cards = new CardLayout();
    private final JPanel cardContainer = new JPanel(cards);
    private final JPanel topNav = ThemePalette.createCard(new BorderLayout(12, 0));

    private final JLabel brandLabel = new JLabel("LO · Lingua Optima");
    private final JLabel userSummaryLabel = new JLabel("Guest");
    private final JPanel cefrBadgeHolder = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
    private final JButton workspaceBtn = ThemePalette.createSecondaryButton("Workspace");
    private final JButton notificationsBtn = ThemePalette.createSecondaryButton("Alerts (0)");
    private final JButton switchRoleBtn = ThemePalette.createSecondaryButton("Switch Role");
    private final JButton profileBtn = ThemePalette.createSecondaryButton("Profile & Keys");
    private final JButton logoutBtn = ThemePalette.createSecondaryButton("Sign Out");

    private final LoginPanel loginPanel;
    private final StudentWorkspacePanel studentPanel;
    private final TeacherWorkspacePanel teacherPanel;
    private final ProfileSettingsPanel profilePanel;
    private final NotificationsPanel notificationsPanel;

    private String currentCard = CARD_LOGIN;
    private final AtomicBoolean sseRunning = new AtomicBoolean(false);
    private Thread sseThread;

    /**
     * @brief Constructs the root application content pane bound to shared client controllers.
     * @param sessionController Shared session coordinator.
     * @param draftStore Local offline draft storage.
     * @param runner Background task execution abstraction.
     * @param dialogs Modal dialog and file chooser abstraction.
     */
    public MainContentPane(
        AppSessionController sessionController,
        OfflineDraftStore draftStore,
        BackgroundTaskRunner runner,
        DialogService dialogs
    ) {
        this.sessionController = sessionController;
        this.runner = runner;
        this.dialogs = dialogs;

        setLayout(new BorderLayout());
        setBackground(ThemePalette.BG_SURFACE);

        this.loginPanel = new LoginPanel(sessionController, runner, this::onAuthenticated);
        this.studentPanel = new StudentWorkspacePanel(sessionController, draftStore, runner, dialogs);
        this.teacherPanel = new TeacherWorkspacePanel(sessionController, runner, dialogs);
        this.profilePanel = new ProfileSettingsPanel(sessionController, runner, dialogs, this::handleProfileOrLogoutChanged);
        this.notificationsPanel = new NotificationsPanel(sessionController, runner, dialogs, this::updateNavHeader);

        cardContainer.add(loginPanel, CARD_LOGIN);
        cardContainer.add(studentPanel, CARD_STUDENT);
        cardContainer.add(teacherPanel, CARD_TEACHER);
        cardContainer.add(profilePanel, CARD_PROFILE);
        cardContainer.add(notificationsPanel, CARD_NOTIFICATIONS);

        buildTopNav();
        add(topNav, BorderLayout.NORTH);
        add(cardContainer, BorderLayout.CENTER);

        sessionController.addListener(this);
        showLogin();
    }

    private void buildTopNav() {
        topNav.setBorder(new EmptyBorder(8, 16, 8, 16));

        JPanel left = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        left.setOpaque(false);
        brandLabel.setFont(ThemePalette.FONT_SUBTITLE);
        brandLabel.setForeground(ThemePalette.PRIMARY);
        userSummaryLabel.setFont(ThemePalette.FONT_BOLD);
        userSummaryLabel.setForeground(ThemePalette.TEXT_MAIN);
        cefrBadgeHolder.setOpaque(false);

        left.add(brandLabel);
        left.add(userSummaryLabel);
        left.add(cefrBadgeHolder);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        right.add(workspaceBtn);
        right.add(notificationsBtn);
        right.add(switchRoleBtn);
        right.add(profileBtn);
        right.add(logoutBtn);

        topNav.add(left, BorderLayout.WEST);
        topNav.add(right, BorderLayout.EAST);

        workspaceBtn.addActionListener(e -> navigateToActiveWorkspace());
        notificationsBtn.addActionListener(e -> {
            notificationsPanel.renderFromSession();
            showCard(CARD_NOTIFICATIONS);
        });
        switchRoleBtn.addActionListener(e -> runner.runAsync(
            sessionController::toggleRole,
            u -> navigateToActiveWorkspace(),
            err -> dialogs.showError(this, "Role Switch Error", err.getMessage())
        ));
        profileBtn.addActionListener(e -> {
            profilePanel.refreshData();
            showCard(CARD_PROFILE);
        });
        logoutBtn.addActionListener(e -> {
            stopNotificationStream();
            sessionController.logout();
            showLogin();
        });
    }

    /**
     * @brief Restores any persisted user session on launch or routes cleanly to login.
     */
    public void bootstrapAndRoute() {
        runner.runAsync(sessionController::bootstrapSession, restored -> {
            if (Boolean.TRUE.equals(restored)) {
                onAuthenticated();
            } else {
                showLogin();
            }
        }, err -> showLogin());
    }

    private void onAuthenticated() {
        navigateToActiveWorkspace();
        startNotificationStream();
    }

    private void handleProfileOrLogoutChanged() {
        if (!sessionController.isAuthenticated()) {
            stopNotificationStream();
            showLogin();
        } else {
            navigateToActiveWorkspace();
        }
    }

    /**
     * @brief Routes to Student or Teacher workspace matching authenticated user role.
     */
    public void navigateToActiveWorkspace() {
        updateNavHeader();
        if (!sessionController.isAuthenticated()) {
            showLogin();
            return;
        }
        if (sessionController.isEducator()) {
            teacherPanel.refreshAllData();
            showCard(CARD_TEACHER);
        } else {
            studentPanel.refreshAllData();
            showCard(CARD_STUDENT);
        }
    }

    /**
     * @brief Displays Login screen and hides top bar.
     */
    public void showLogin() {
        topNav.setVisible(false);
        showCard(CARD_LOGIN);
    }

    /**
     * @brief Switches active CardLayout panel safely.
     * @param cardName Card identifier constant.
     */
    public void showCard(String cardName) {
        this.currentCard = cardName;
        if (!CARD_LOGIN.equals(cardName)) {
            topNav.setVisible(true);
        }
        cards.show(cardContainer, cardName);
    }

    /**
     * @brief Starts daemon SSE listener delivering real-time alerts into the Swing inbox.
     */
    public void startNotificationStream() {
        if (!sessionController.isAuthenticated() || !sseRunning.compareAndSet(false, true)) {
            return;
        }
        sseThread = new Thread(() -> {
            try (StreamHandle handle = sessionController.getApiClient().openNotificationStream()) {
                SseNotificationClient.consumeStream(handle.inputStream(), this::handleIncomingLiveEvent);
            } catch (Exception ignored) {
                // Stream terminates naturally on logout or server disconnect
            } finally {
                sseRunning.set(false);
            }
        }, "lingua-sse-notifications");
        sseThread.setDaemon(true);
        sseThread.start();
    }

    /**
     * @brief Stops active SSE listener background thread cleanly.
     */
    public void stopNotificationStream() {
        sseRunning.set(false);
        if (sseThread != null) {
            sseThread.interrupt();
        }
    }

    void handleIncomingLiveEvent(NotificationItem item) {
        Runnable apply = () -> notificationsPanel.prependLiveNotification(item);
        if (SwingUtilities.isEventDispatchThread()) {
            apply.run();
        } else {
            SwingUtilities.invokeLater(apply);
        }
    }

    private void updateNavHeader() {
        UserProfile u = sessionController.getCurrentUser();
        cefrBadgeHolder.removeAll();
        if (u != null) {
            userSummaryLabel.setText(u.bestDisplayName() + " (" + u.role.name() + ")");
            cefrBadgeHolder.add(ThemePalette.createCefrBadge(u.cefrLevel));
            switchRoleBtn.setText(sessionController.isEducator() ? "Switch to Student" : "Switch to Teacher");
        } else {
            userSummaryLabel.setText("Guest");
        }
        notificationsBtn.setText("Alerts (" + sessionController.getUnreadCount() + ")");
        cefrBadgeHolder.revalidate();
        cefrBadgeHolder.repaint();
    }

    @Override
    public void onSessionChanged(AppSessionController controller) {
        updateNavHeader();
    }

    public String getCurrentCard() { return currentCard; }
    LoginPanel getLoginPanel() { return loginPanel; }
    StudentWorkspacePanel getStudentPanel() { return studentPanel; }
    TeacherWorkspacePanel getTeacherPanel() { return teacherPanel; }
    ProfileSettingsPanel getProfilePanel() { return profilePanel; }
    NotificationsPanel getNotificationsPanel() { return notificationsPanel; }
    JButton getWorkspaceBtn() { return workspaceBtn; }
    JButton getNotificationsBtn() { return notificationsBtn; }
    JButton getSwitchRoleBtn() { return switchRoleBtn; }
    JButton getProfileBtn() { return profileBtn; }
    JButton getLogoutBtn() { return logoutBtn; }
}
