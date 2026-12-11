package com.netscanner;

/**
 * Plain launcher wrapper.
 * JavaFX fat JARs requieren que el punto de entrada NO extienda Application
 * directamente. Esta clase actúa de puente y evita el error:
 * "JavaFX runtime components are missing".
 */
public class Launcher {
    public static void main(String[] args) {
        MainApp.main(args);
    }
}
