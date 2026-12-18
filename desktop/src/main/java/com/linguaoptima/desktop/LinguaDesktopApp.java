/**
 * @file LinguaDesktopApp.java
 * @brief Main application entry point launching the Lingua Optima Java Swing Desktop client.
 */
package com.linguaoptima.desktop;

import com.linguaoptima.client.logic.AppSessionController;
import com.linguaoptima.client.logic.OfflineDraftStore;
import com.linguaoptima.client.net.LinguaOptimaApiClient;
import com.linguaoptima.client.net.OkHttpTransport;
import com.linguaoptima.client.net.TokenPersistence;
import com.linguaoptima.desktop.ui.BackgroundTaskRunner;
import com.linguaoptima.desktop.ui.DialogService;
import com.linguaoptima.desktop.ui.ThemePalette;

import javax.swing.*;
import java.io.File;

/**
 * @brief Desktop launcher configuring local session/draft storage and starting MainFrame on the Swing EDT.
 */
public final class LinguaDesktopApp {
    private LinguaDesktopApp() {
    }

    /**
     * @brief Launches the Lingua Optima Java Swing Desktop GUI.
     * @param args Command-line arguments (optional server base URL as first argument).
     */
    public static void main(String[] args) {
        ThemePalette.installDefaults();
        File appDir = new File(System.getProperty("user.home"), ".lingua-optima");
        TokenPersistence persistence = new TokenPersistence.PropertiesFile(new File(appDir, "session.properties"));
        OfflineDraftStore draftStore = new OfflineDraftStore(new File(appDir, "drafts.json"));
        LinguaOptimaApiClient apiClient = new LinguaOptimaApiClient(new OkHttpTransport(), persistence);
        if (args != null && args.length > 0 && args[0] != null && !args[0].isBlank()) {
            apiClient.setBaseUrl(args[0]);
        }
        AppSessionController controller = new AppSessionController(apiClient);

        SwingUtilities.invokeLater(() -> {
            MainFrame frame = new MainFrame(
                controller,
                draftStore,
                BackgroundTaskRunner.SWING_WORKER,
                new DialogService.SwingDialogs()
            );
            frame.setVisible(true);
            frame.bootstrapAndRoute();
        });
    }
}
