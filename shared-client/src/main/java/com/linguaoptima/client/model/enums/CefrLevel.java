/**
 * @file CefrLevel.java
 * @brief Complete CEFR proficiency scale (A1-C2) with progression helpers and consistent badge colors.
 */
package com.linguaoptima.client.model.enums;

/**
 * @brief Complete Common European Framework of Reference (CEFR) ladder from Beginner (A1) to Mastery (C2).
 */
public enum CefrLevel {
    A1("Beginner", 0xFFCCFBF1, 0xFF115E59, 0xFF5EEAD4),
    A2("Elementary", 0xFFCFFAFE, 0xFF155E75, 0xFF67E8F9),
    B1("Intermediate", 0xFFD1FAE5, 0xFF065F46, 0xFF6EE7B7),
    B2("Upper-Intermediate", 0xFFE0F2FE, 0xFF075985, 0xFF7DD3FC),
    C1("Advanced", 0xFFF3E8FF, 0xFF6B21A8, 0xFFD8B4FE),
    C2("Mastery", 0xFFFEF3C7, 0xFF92400E, 0xFFFCD34D);

    private final String title;
    private final int badgeBgArgb;
    private final int badgeFgArgb;
    private final int badgeBorderArgb;

    CefrLevel(String title, int badgeBgArgb, int badgeFgArgb, int badgeBorderArgb) {
        this.title = title;
        this.badgeBgArgb = badgeBgArgb;
        this.badgeFgArgb = badgeFgArgb;
        this.badgeBorderArgb = badgeBorderArgb;
    }

    /**
     * @brief Returns descriptive CEFR proficiency label.
     * @return Level label such as Upper-Intermediate.
     */
    public String getTitle() {
        return title;
    }

    /**
     * @brief Returns ARGB background color shared between Swing and Jetpack Compose badges.
     * @return ARGB integer color.
     */
    public int getBadgeBgArgb() {
        return badgeBgArgb;
    }

    /**
     * @brief Returns ARGB foreground text color shared between Swing and Jetpack Compose badges.
     * @return ARGB integer color.
     */
    public int getBadgeFgArgb() {
        return badgeFgArgb;
    }

    /**
     * @brief Returns ARGB border color shared between Swing and Jetpack Compose badges.
     * @return ARGB integer color.
     */
    public int getBadgeBorderArgb() {
        return badgeBorderArgb;
    }

    /**
     * @brief Returns the next proficiency level in the CEFR progression sequence.
     * @return Next CefrLevel constant, or C2 when already at maximum.
     */
    public CefrLevel getNextLevel() {
        return switch (this) {
            case A1 -> A2;
            case A2 -> B1;
            case B1 -> B2;
            case B2 -> C1;
            case C1, C2 -> C2;
        };
    }

    /**
     * @brief Computes normalized ladder progress percentage (0 to 100).
     * @return Percentage along the A1-C2 ladder.
     */
    public int getLadderPercent() {
        return (int) Math.round(((ordinal() + 1.0) / values().length) * 100.0);
    }
}
