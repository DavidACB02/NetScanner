package com.netscanner.service;

import javafx.application.Platform;
import javafx.concurrent.Task;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.file.*;
import java.util.function.Consumer;

public class NmapInstaller {

    private static final String NMAP_INSTALLER_URL =
            "https://nmap.org/dist/nmap-7.95-setup.exe";
    private static final String NMAP_DEFAULT_PATH_64 =
            "C:\\Program Files (x86)\\Nmap\\nmap.exe";
    private static final String NMAP_DEFAULT_PATH =
            "C:\\Program Files\\Nmap\\nmap.exe";

    public static boolean isNmapAvailable() {
        // Check PATH
        try {
            Process p = new ProcessBuilder("nmap", "--version")
                    .redirectErrorStream(true).start();
            int exit = p.waitFor();
            if (exit == 0) return true;
        } catch (Exception ignored) {}

        // Check default install paths
        return Files.exists(Paths.get(NMAP_DEFAULT_PATH_64)) ||
               Files.exists(Paths.get(NMAP_DEFAULT_PATH));
    }

    public static String getNmapPath() {
        // Check PATH first
        try {
            Process p = new ProcessBuilder("nmap", "--version")
                    .redirectErrorStream(true).start();
            if (p.waitFor() == 0) return "nmap";
        } catch (Exception ignored) {}

        if (Files.exists(Paths.get(NMAP_DEFAULT_PATH_64)))
            return NMAP_DEFAULT_PATH_64;
        if (Files.exists(Paths.get(NMAP_DEFAULT_PATH)))
            return NMAP_DEFAULT_PATH;
        return "nmap";
    }

    /**
     * Downloads and silently installs nmap.
     * Progress 0.0-1.0 reported via progressCallback.
     * Status messages via statusCallback.
     */
    public static Task<Boolean> createInstallTask(
            Consumer<String> statusCallback,
            Consumer<Double> progressCallback) {

        return new Task<>() {
            @Override
            protected Boolean call() throws Exception {

                Platform.runLater(() -> {
                    statusCallback.accept("Descargando instalador de nmap...");
                    progressCallback.accept(0.05);
                });

                Path tempDir = Files.createTempDirectory("nmap_install_");
                Path installerPath = tempDir.resolve("nmap-setup.exe");

                // --- Download ---
                URL url = new URL(NMAP_INSTALLER_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(15_000);
                conn.setReadTimeout(60_000);
                conn.setRequestProperty("User-Agent", "NetScanner/1.0");

                long totalBytes = conn.getContentLengthLong();
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(installerPath.toFile())) {

                    byte[] buffer = new byte[8192];
                    long downloaded = 0;
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        out.write(buffer, 0, read);
                        downloaded += read;
                        if (totalBytes > 0) {
                            final double progress = 0.05 + (0.70 * downloaded / totalBytes);
                            final long dl = downloaded;
                            Platform.runLater(() -> {
                                progressCallback.accept(progress);
                                statusCallback.accept(String.format(
                                    "Descargando nmap... %.1f MB / %.1f MB",
                                    dl / 1_048_576.0, totalBytes / 1_048_576.0));
                            });
                        }
                    }
                }

                Platform.runLater(() -> {
                    statusCallback.accept("Instalando nmap (modo silencioso)...");
                    progressCallback.accept(0.78);
                });

                // --- Silent install ---
                // /S = silent, /D can specify directory but we use default
                Process installProcess = new ProcessBuilder(
                        installerPath.toString(), "/S")
                        .redirectErrorStream(true)
                        .start();

                // Read output so buffer doesn't block
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(installProcess.getInputStream()))) {
                    br.lines().forEach(line -> Platform.runLater(() ->
                            statusCallback.accept("nmap: " + line)));
                }

                int exitCode = installProcess.waitFor();

                // Cleanup installer
                try { Files.deleteIfExists(installerPath); } catch (Exception ignored) {}
                try { Files.deleteIfExists(tempDir); } catch (Exception ignored) {}

                Platform.runLater(() -> progressCallback.accept(1.0));

                if (exitCode != 0) {
                    Platform.runLater(() ->
                        statusCallback.accept("⚠ El instalador terminó con código: " + exitCode));
                    return false;
                }

                Platform.runLater(() ->
                    statusCallback.accept("✓ nmap instalado correctamente."));
                return isNmapAvailable();
            }
        };
    }
}
