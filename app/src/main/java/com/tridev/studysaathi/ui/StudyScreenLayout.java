package com.tridev.studysaathi.ui;

/** Size decisions shared by the student form and floating assistant. */
public final class StudyScreenLayout {
    private StudyScreenLayout() {}

    public static boolean stackProfileFields(int widthDp, float fontScale) {
        return widthDp < 360 || fontScale > 1.2f;
    }

    public static int remainingImeInset(int imeBottom, int parentBottomPadding) {
        return Math.max(0, imeBottom - parentBottomPadding);
    }

    public static int availableCompanionHeight(int viewport, int imeInset, int spacing) {
        return Math.max(1, viewport - imeInset - spacing);
    }
}
