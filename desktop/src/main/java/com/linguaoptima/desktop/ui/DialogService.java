/**
 * @file DialogService.java
 * @brief UI dialog and file chooser abstraction enabling clean headless testing of Swing panels.
 */
package com.linguaoptima.desktop.ui;

import javax.swing.*;
import java.awt.*;
import java.io.File;

/**
 * @brief Abstraction over modal Swing dialogs and file pickers.
 */
public interface DialogService {

    /**
     * @brief Displays an informational message dialog.
     * @param parent Parent AWT component.
     * @param title Dialog title.
     * @param message Message text.
     */
    void showInfo(Component parent, String title, String message);

    /**
     * @brief Displays an error message dialog.
     * @param parent Parent AWT component.
     * @param title Dialog title.
     * @param message Error text.
     */
    void showError(Component parent, String title, String message);

    /**
     * @brief Prompts user for Yes/No confirmation.
     * @param parent Parent AWT component.
     * @param title Dialog title.
     * @param message Confirmation question.
     * @return True if confirmed.
     */
    boolean confirm(Component parent, String title, String message);

    /**
     * @brief Opens a multi-file selection dialog for homework photos or curriculum files.
     * @param parent Parent AWT component.
     * @param title Chooser dialog title.
     * @return Selected files array (empty if cancelled).
     */
    File[] chooseOpenFiles(Component parent, String title);

    /**
     * @brief Opens a save-as dialog for PDF/CSV cohort reports.
     * @param parent Parent AWT component.
     * @param defaultFileName Suggested filename.
     * @return Chosen File target or null if cancelled.
     */
    File chooseSaveFile(Component parent, String defaultFileName);

    /** @brief Standard Swing implementation backed by JOptionPane and JFileChooser. */
    final class SwingDialogs implements DialogService {
        @Override
        public void showInfo(Component parent, String title, String message) {
            JOptionPane.showMessageDialog(parent, message, title, JOptionPane.INFORMATION_MESSAGE);
        }

        @Override
        public void showError(Component parent, String title, String message) {
            JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
        }

        @Override
        public boolean confirm(Component parent, String title, String message) {
            return JOptionPane.showConfirmDialog(parent, message, title, JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
        }

        @Override
        public File[] chooseOpenFiles(Component parent, String title) {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(title);
            chooser.setMultiSelectionEnabled(true);
            return chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION
                ? chooser.getSelectedFiles()
                : new File[0];
        }

        @Override
        public File chooseSaveFile(Component parent, String defaultFileName) {
            JFileChooser chooser = new JFileChooser();
            chooser.setSelectedFile(new File(defaultFileName));
            return chooser.showSaveDialog(parent) == JFileChooser.APPROVE_OPTION
                ? chooser.getSelectedFile()
                : null;
        }
    }
}
