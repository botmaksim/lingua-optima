/**
 * @file MainFrame.java
 * @brief Top-level Swing JFrame host wrapping the testable MainContentPane.
 */
package com.linguaoptima.desktop;

import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.OfflineDraftStore;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;

/**
 * @brief Desktop JFrame window hosting MainContentPane and clean SSE shutdown on window close.
 */
public class MainFrame extends JFrame {
    private final MainContentPane contentPane;

    /**
     * @brief Constructs the desktop application frame around MainContentPane.
     * @param sessionController Shared session state coordinator.
     * @param draftStore Local offline draft storage.
     * @param runner Background task runner.
     * @param dialogs UI dialog helper.
     */
    public MainFrame(
        AppSessionController sessionController,
        OfflineDraftStore draftStore,
        BackgroundTaskRunner runner,
        DialogService dialogs
    ) {
        super("Lingua Optima · Academic English Desktop");
        this.contentPane = new MainContentPane(sessionController, draftStore, runner, dialogs);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(1240, 820);
        setLocationRelativeTo(null);
        setLayout(new BorderLayout());
        add(contentPane, BorderLayout.CENTER);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                contentPane.stopNotificationStream();
            }
        });
    }

    /**
     * @brief Triggers initial session bootstrap and routing inside MainContentPane.
     */
    public void bootstrapAndRoute() {
        contentPane.bootstrapAndRoute();
    }
}
