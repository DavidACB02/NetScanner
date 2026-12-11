package com.netscanner.util;

import javafx.scene.Scene;

public class ThemeManager {

    public enum Theme { DARK, LIGHT }

    private Theme current = Theme.DARK;

    public void applyTheme(Scene scene) {
        scene.getStylesheets().clear();
        if (current == Theme.DARK) {
            scene.getStylesheets().add(
                ThemeManager.class.getResource("/com/netscanner/css/dark.css").toExternalForm());
        } else {
            scene.getStylesheets().add(
                ThemeManager.class.getResource("/com/netscanner/css/light.css").toExternalForm());
        }
    }

    public void toggle(Scene scene) {
        current = (current == Theme.DARK) ? Theme.LIGHT : Theme.DARK;
        applyTheme(scene);
    }

    public Theme getCurrent() { return current; }
    public boolean isDark() { return current == Theme.DARK; }
}
