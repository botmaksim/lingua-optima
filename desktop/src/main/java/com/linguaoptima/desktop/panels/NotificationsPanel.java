/**
 * @file NotificationsPanel.java
 * @brief Java Swing real-time notifications inbox bound to shared REST + SSE events.
 */
package com.linguaoptima.desktop.panels;

import com.linguaoptima.client.dto.EducatorModels.NotificationItem;
import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * @brief Displays server-pushed and polled notifications with read-state controls.
 */
public class NotificationsPanel extends JPanel {
    private final AppSessionController sessionController;
    private final BackgroundTaskRunner runner;
    private final DialogService dialogs;
    private final Runnable onBadgeUpdated;

    private final List<NotificationItem> displayedItems = new ArrayList<>();
    private final DefaultTableModel model = new DefaultTableModel(
        new Object[]{"Status", "Type", "Reference", "Message", "Timestamp"}, 0
    ) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(model);
    private final JButton refreshBtn = ThemePalette.createSecondaryButton("Refresh Inbox");
    private final JButton markReadBtn = ThemePalette.createSecondaryButton("Mark Selected Read");
    private final JButton markAllReadBtn = ThemePalette.createPrimaryButton("Mark All Read");

    /**
     * @brief Constructs a NotificationsPanel synchronized with AppSessionController.
     * @param sessionController Shared session state coordinator.
     * @param runner Background task runner.
     * @param dialogs UI dialog helper.
     * @param onBadgeUpdated Callback fired after read-state mutations to update top bar badge.
     */
    public NotificationsPanel(
        AppSessionController sessionController,
        BackgroundTaskRunner runner,
        DialogService dialogs,
        Runnable onBadgeUpdated
    ) {
        this.sessionController = sessionController;
        this.runner = runner;
        this.dialogs = dialogs;
        this.onBadgeUpdated = onBadgeUpdated;

        setLayout(new BorderLayout(10, 10));
        setBackground(ThemePalette.BG_SURFACE);
        setBorder(new EmptyBorder(14, 16, 14, 16));

        JPanel header = ThemePalette.createCard(new BorderLayout(10, 0));
        JLabel title = new JLabel("Real-Time Notifications Inbox (SSE + REST)");
        title.setFont(ThemePalette.FONT_TITLE);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(refreshBtn);
        actions.add(markReadBtn);
        actions.add(markAllReadBtn);

        header.add(title, BorderLayout.WEST);
        header.add(actions, BorderLayout.EAST);

        add(header, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);

        refreshBtn.addActionListener(e -> reloadFromServer());
        markReadBtn.addActionListener(e -> markSelectedRead());
        markAllReadBtn.addActionListener(e -> markAllRead());
    }

    /**
     * @brief Syncs displayed rows from current controller notification snapshot.
     */
    public void renderFromSession() {
        List<NotificationItem> list = sessionController.getNotifications();
        displayedItems.clear();
        model.setRowCount(0);
        if (list != null) {
            displayedItems.addAll(list);
            for (NotificationItem item : list) {
                model.addRow(new Object[]{
                    item.isRead ? "Read" : "NEW",
                    item.type != null ? item.type.name() : "INFO",
                    item.referenceId != null ? item.referenceId : "—",
                    item.message,
                    item.createdAt != null ? item.createdAt : ""
                });
            }
        }
    }

    /**
     * @brief Appends a live SSE-delivered notification item to the top of the table.
     * @param liveItem Live NotificationItem received from SseNotificationClient.
     */
    public void prependLiveNotification(NotificationItem liveItem) {
        if (liveItem == null) {
            return;
        }
        displayedItems.add(0, liveItem);
        model.insertRow(0, new Object[]{
            liveItem.isRead ? "Read" : "LIVE",
            liveItem.type != null ? liveItem.type.name() : "INFO",
            liveItem.referenceId != null ? liveItem.referenceId : "SSE",
            liveItem.message,
            liveItem.createdAt != null ? liveItem.createdAt : "Now"
        });
        onBadgeUpdated.run();
    }

    private void reloadFromServer() {
        runner.runAsync(() -> {
            sessionController.refreshDashboardMeta();
            return Collections.emptyList();
        }, v -> {
            renderFromSession();
            onBadgeUpdated.run();
        }, err -> dialogs.showError(this, "Inbox Sync Failed", err.getMessage()));
    }

    private void markSelectedRead() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= displayedItems.size()) {
            dialogs.showError(this, "Selection Required", "Select a notification row first.");
            return;
        }
        String id = displayedItems.get(row).id;
        runner.runAsync(() -> {
            sessionController.getApiClient().markNotificationRead(id);
            sessionController.refreshDashboardMeta();
            return null;
        }, v -> {
            renderFromSession();
            onBadgeUpdated.run();
        }, err -> dialogs.showError(this, "Update Failed", err.getMessage()));
    }

    private void markAllRead() {
        runner.runAsync(() -> {
            sessionController.markAllNotificationsRead();
            return null;
        }, v -> {
            renderFromSession();
            onBadgeUpdated.run();
        }, err -> dialogs.showError(this, "Update Failed", err.getMessage()));
    }

    JTable getTable() { return table; }
    JButton getRefreshBtn() { return refreshBtn; }
    JButton getMarkReadBtn() { return markReadBtn; }
    JButton getMarkAllReadBtn() { return markAllReadBtn; }
}
