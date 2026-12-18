/**
 * @file ThemePalette.java
 * @brief Shared Swing visual design tokens and reusable styled UI factory helpers matching the Web SPA.
 */
package com.linguaoptima.desktop.ui;

import com.linguaoptima.client.model.enums.CefrLevel;

import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;
import javax.swing.border.EmptyBorder;
import javax.swing.border.LineBorder;
import java.awt.*;

/**
 * @brief Centralized palette and component styling utilities for Lingua Optima Java Swing Desktop.
 */
public final class ThemePalette {
    public static final Color BG_SURFACE = new Color(0xF8FAFC);
    public static final Color BG_CARD = Color.WHITE;
    public static final Color BG_HERO = new Color(0x0F172A);
    public static final Color BG_SUBTLE = new Color(0xF1F5F9);
    public static final Color BORDER_SUBTLE = new Color(0xE2E8F0);
    public static final Color PRIMARY = new Color(0x4F46E5);
    public static final Color PRIMARY_LIGHT = new Color(0xEEF2FF);
    public static final Color EMERALD = new Color(0x059669);
    public static final Color EMERALD_BG = new Color(0xECFDF5);
    public static final Color AMBER = new Color(0xD97706);
    public static final Color AMBER_BG = new Color(0xFFFBEB);
    public static final Color ROSE = new Color(0xE11D48);
    public static final Color ROSE_BG = new Color(0xFFF1F2);
    public static final Color TEXT_MAIN = new Color(0x0F172A);
    public static final Color TEXT_MUTED = new Color(0x64748B);

    public static final Font FONT_TITLE = new Font("SansSerif", Font.BOLD, 20);
    public static final Font FONT_SUBTITLE = new Font("SansSerif", Font.BOLD, 14);
    public static final Font FONT_BODY = new Font("SansSerif", Font.PLAIN, 13);
    public static final Font FONT_BOLD = new Font("SansSerif", Font.BOLD, 13);
    public static final Font FONT_SMALL = new Font("SansSerif", Font.PLAIN, 11);

    private ThemePalette() {
    }

    /**
     * @brief Applies crisp cross-platform UI defaults safely for Swing controls.
     */
    public static void installDefaults() {
        UIManager.put("Panel.background", BG_SURFACE);
        UIManager.put("OptionPane.background", BG_CARD);
        UIManager.put("TabbedPane.contentOpaque", Boolean.FALSE);
        UIManager.put("Table.gridColor", BORDER_SUBTLE);
        UIManager.put("Table.background", BG_CARD);
        UIManager.put("Table.selectionBackground", PRIMARY_LIGHT);
        UIManager.put("Table.selectionForeground", TEXT_MAIN);
    }

    /**
     * @brief Creates a white card JPanel with subtle slate border and internal padding.
     * @param layout Layout manager for the card.
     * @return Styled JPanel card container.
     */
    public static JPanel createCard(LayoutManager layout) {
        JPanel panel = new JPanel(layout);
        panel.setBackground(BG_CARD);
        panel.setBorder(new CompoundBorder(
            new LineBorder(BORDER_SUBTLE, 1, true),
            new EmptyBorder(14, 16, 14, 16)
        ));
        return panel;
    }

    /**
     * @brief Creates a styled primary indigo JButton with white text.
     * @param text Button label.
     * @return Configured JButton.
     */
    public static JButton createPrimaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(PRIMARY);
        btn.setForeground(Color.WHITE);
        btn.setFocusPainted(false);
        btn.setOpaque(true);
        btn.setBorder(new EmptyBorder(8, 16, 8, 16));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    /**
     * @brief Creates a subtle bordered secondary JButton.
     * @param text Button label.
     * @return Configured JButton.
     */
    public static JButton createSecondaryButton(String text) {
        JButton btn = new JButton(text);
        btn.setFont(FONT_BOLD);
        btn.setBackground(BG_CARD);
        btn.setForeground(TEXT_MAIN);
        btn.setFocusPainted(false);
        btn.setOpaque(true);
        btn.setBorder(new CompoundBorder(
            new LineBorder(BORDER_SUBTLE, 1, true),
            new EmptyBorder(7, 14, 7, 14)
        ));
        btn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return btn;
    }

    /**
     * @brief Creates a pill badge JLabel styled with CEFR ARGB colors shared from shared-client.
     * @param level CEFR level (nullable, defaults to B1 styling).
     * @return Styled badge JLabel.
     */
    public static JLabel createCefrBadge(CefrLevel level) {
        CefrLevel resolved = level != null ? level : CefrLevel.B1;
        JLabel badge = new JLabel(" " + resolved.name() + " · " + resolved.getTitle() + " ");
        badge.setFont(new Font("SansSerif", Font.BOLD, 11));
        badge.setOpaque(true);
        badge.setBackground(new Color(resolved.getBadgeBgArgb(), true));
        badge.setForeground(new Color(resolved.getBadgeFgArgb(), true));
        Border border = new LineBorder(new Color(resolved.getBadgeBorderArgb(), true), 1, true);
        badge.setBorder(new CompoundBorder(border, new EmptyBorder(3, 8, 3, 8)));
        return badge;
    }

    /**
     * @brief Builds an input field border with consistent horizontal padding.
     * @return Compound border.
     */
    public static Border inputBorder() {
        return new CompoundBorder(
            new LineBorder(BORDER_SUBTLE, 1, true),
            new EmptyBorder(6, 10, 6, 10)
        );
    }
}
