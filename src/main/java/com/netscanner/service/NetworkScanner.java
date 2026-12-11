package com.netscanner.service;

import com.netscanner.model.Device;
import javafx.application.Platform;
import javafx.concurrent.Task;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NetworkScanner {

    private static final int PING_TIMEOUT_MS = 1000;
    private static final int THREAD_POOL_SIZE = 50;

    // -----------------------------------------------------------------------
    //  ARP TABLE (raw arp -a output)
    // -----------------------------------------------------------------------
    public static String getArpTable() {
        StringBuilder sb = new StringBuilder();
        try {
            Process p = new ProcessBuilder("arp", "-a")
                    .redirectErrorStream(true).start();
            try (BufferedReader br = new BufferedReader(
                    new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append("\n");
                }
            }
            p.waitFor();
        } catch (Exception e) {
            sb.append("Error ejecutando arp -a: ").append(e.getMessage());
        }
        return sb.toString();
    }

    // -----------------------------------------------------------------------
    //  PARSE ARP TABLE → Device list
    // -----------------------------------------------------------------------
    public static List<Device> parseArpTable(String arpOutput) {
        List<Device> devices = new ArrayList<>();
        // Pattern: IP (x.x.x.x)   MAC (xx-xx-xx-xx-xx-xx)   type
        Pattern p = Pattern.compile(
            "(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})\\s+" +
            "([0-9a-fA-F]{2}[:-][0-9a-fA-F]{2}[:-][0-9a-fA-F]{2}" +
            "[:-][0-9a-fA-F]{2}[:-][0-9a-fA-F]{2}[:-][0-9a-fA-F]{2})");
        Matcher m = p.matcher(arpOutput);
        while (m.find()) {
            String ip = m.group(1);
            String mac = m.group(2).replace("-", ":").toUpperCase();
            devices.add(new Device(ip, mac, "", "-", "ARP", ""));
        }
        return devices;
    }

    // -----------------------------------------------------------------------
    //  SUBNET SCAN TASK (ping sweep, then resolve hostnames + latency)
    // -----------------------------------------------------------------------
    public static Task<List<Device>> createSubnetScanTask(
            String subnet,
            boolean useNmap,
            Consumer<String> statusCallback,
            BiConsumer<Integer, Integer> progressCallback) {

        return new Task<>() {
            @Override
            protected List<Device> call() throws Exception {
                if (useNmap && NmapInstaller.isNmapAvailable()) {
                    return scanWithNmap(subnet, statusCallback, progressCallback);
                } else {
                    return scanWithPing(subnet, statusCallback, progressCallback);
                }
            }
        };
    }

    // -----------------------------------------------------------------------
    //  NMAP SCAN
    // -----------------------------------------------------------------------
    private static List<Device> scanWithNmap(
            String subnet,
            Consumer<String> statusCallback,
            BiConsumer<Integer, Integer> progressCallback) throws Exception {

        List<Device> devices = new ArrayList<>();
        Platform.runLater(() -> statusCallback.accept("Escaneando con nmap: " + subnet));

        String nmapPath = NmapInstaller.getNmapPath();
        // -sn = ping scan (no port scan), -T4 = aggressive timing
        Process p = new ProcessBuilder(nmapPath, "-sn", "-T4", "--host-timeout", "2s", subnet)
                .redirectErrorStream(true).start();

        String currentIp = null;
        String currentMac = null;
        String currentVendor = null;
        String currentHostname = null;

        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(p.getInputStream()))) {
            String line;
            Pattern ipPattern = Pattern.compile("Nmap scan report for (.+?)(?:\\s+\\((.+?)\\))?$");
            Pattern macPattern = Pattern.compile("MAC Address: ([0-9A-F:]{17})(?:\\s+\\((.+?)\\))?");

            while ((line = br.readLine()) != null) {
                final String statusLine = line;
                Platform.runLater(() -> statusCallback.accept(statusLine));

                Matcher ipM = ipPattern.matcher(line);
                if (ipM.find()) {
                    if (currentIp != null) {
                        devices.add(new Device(currentIp, currentMac, currentHostname,
                                "nmap", "Online", currentVendor != null ? currentVendor : ""));
                    }
                    String first = ipM.group(1);
                    String second = ipM.group(2);
                    if (second != null) {
                        currentHostname = first;
                        currentIp = second;
                    } else {
                        currentHostname = null;
                        currentIp = first;
                    }
                    currentMac = null;
                    currentVendor = null;
                }

                Matcher macM = macPattern.matcher(line);
                if (macM.find()) {
                    currentMac = macM.group(1);
                    currentVendor = macM.group(2);
                }
            }
        }

        // Save last device
        if (currentIp != null) {
            devices.add(new Device(currentIp, currentMac, currentHostname,
                    "nmap", "Online", currentVendor != null ? currentVendor : ""));
        }

        p.waitFor();

        // Resolve hostnames for those without
        resolveHostnames(devices, statusCallback, progressCallback);
        return devices;
    }

    // -----------------------------------------------------------------------
    //  PING SWEEP SCAN
    // -----------------------------------------------------------------------
    private static List<Device> scanWithPing(
            String subnet,
            Consumer<String> statusCallback,
            BiConsumer<Integer, Integer> progressCallback) throws Exception {

        // Parse subnet to get base IP (e.g. "192.168.1.0/24" → 192.168.1)
        String baseIp = extractBaseIp(subnet);
        int cidr = extractCidr(subnet);
        int totalHosts = (int) Math.pow(2, 32 - cidr) - 2;
        if (totalHosts <= 0) totalHosts = 254;
        if (totalHosts > 1022) totalHosts = 1022; // safety cap

        Platform.runLater(() -> statusCallback.accept(
            "Iniciando ping sweep en " + subnet + " (" + totalHosts + " hosts)..."));

        List<Device> found = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(THREAD_POOL_SIZE);
        List<Future<?>> futures = new ArrayList<>();
        final int[] scanned = {0};

        int startHost = 1;
        int endHost = startHost + totalHosts - 1;

        for (int i = startHost; i <= endHost; i++) {
            final String ip = baseIp + "." + i;
            futures.add(pool.submit(() -> {
                try {
                    long start = System.currentTimeMillis();
                    boolean reachable = pingWindows(ip);
                    long elapsed = System.currentTimeMillis() - start;

                    if (reachable) {
                        Device d = new Device(ip, null, null,
                                elapsed + "ms", "Online", "");
                        found.add(d);
                        Platform.runLater(() -> statusCallback.accept("✓ Encontrado: " + ip));
                    }
                } catch (Exception ignored) {}

                synchronized (scanned) {
                    scanned[0]++;
                    final int current = scanned[0];
                    final int total = totalHosts;
                    Platform.runLater(() -> progressCallback.accept(current, total));
                }
            }));
        }

        pool.shutdown();
        pool.awaitTermination(5, TimeUnit.MINUTES);

        Platform.runLater(() -> statusCallback.accept(
            "Ping sweep completo. Resolviendo MACs y hostnames..."));

        // Enrich with ARP data
        enrichWithArp(found);

        // Resolve hostnames
        resolveHostnames(found, statusCallback, progressCallback);

        // Sort by IP
        found.sort(Comparator.comparing(d -> ipToLong(d.getIp())));

        return found;
    }

    // -----------------------------------------------------------------------
    //  PING via Windows 'ping' command (more reliable than InetAddress on Windows)
    // -----------------------------------------------------------------------
    private static boolean pingWindows(String ip) {
        try {
            Process p = new ProcessBuilder("ping", "-n", "1", "-w",
                    String.valueOf(PING_TIMEOUT_MS), ip)
                    .redirectErrorStream(true).start();
            // Drain output to avoid buffer block
            byte[] buf = new byte[1024];
            try (java.io.InputStream is = p.getInputStream()) {
                while (is.read(buf) != -1) { /* discard */ }
            }
            return p.waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    // -----------------------------------------------------------------------
    //  ENRICH WITH ARP
    // -----------------------------------------------------------------------
    private static void enrichWithArp(List<Device> devices) {
        String arp = getArpTable();
        Map<String, String> arpMap = new HashMap<>();
        Pattern p = Pattern.compile(
            "(\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3})\\s+" +
            "([0-9a-fA-F]{2}[:-][0-9a-fA-F]{2}[:-][0-9a-fA-F]{2}" +
            "[:-][0-9a-fA-F]{2}[:-][0-9a-fA-F]{2}[:-][0-9a-fA-F]{2})");
        Matcher m = p.matcher(arp);
        while (m.find()) {
            arpMap.put(m.group(1), m.group(2).replace("-", ":").toUpperCase());
        }
        for (Device d : devices) {
            String mac = arpMap.get(d.getIp());
            if (mac != null) d.setMac(mac);
        }
    }

    // -----------------------------------------------------------------------
    //  HOSTNAME RESOLUTION
    // -----------------------------------------------------------------------
    private static void resolveHostnames(
            List<Device> devices,
            Consumer<String> statusCallback,
            BiConsumer<Integer, Integer> progressCallback) throws Exception {

        ExecutorService pool = Executors.newFixedThreadPool(20);
        int total = devices.size();
        final int[] done = {0};

        for (Device d : devices) {
            pool.submit(() -> {
                try {
                    if (d.getHostname() == null || d.getHostname().isEmpty()
                            || d.getHostname().equals("Unknown")) {
                        InetAddress addr = InetAddress.getByName(d.getIp());
                        String host = addr.getCanonicalHostName();
                        if (!host.equals(d.getIp())) {
                            d.setHostname(host);
                        }
                    }
                } catch (Exception ignored) {}

                synchronized (done) {
                    done[0]++;
                    final int cur = done[0];
                    Platform.runLater(() -> {
                        statusCallback.accept("Resolviendo hostnames: " + cur + "/" + total);
                        progressCallback.accept(cur, total);
                    });
                }
            });
        }

        pool.shutdown();
        pool.awaitTermination(2, TimeUnit.MINUTES);
    }

    // -----------------------------------------------------------------------
    //  MAC SEARCH ACROSS SUBNET
    // -----------------------------------------------------------------------
    public static Task<Device> createMacSearchTask(
            String targetMac,
            String subnet,
            boolean useNmap,
            Consumer<String> statusCallback,
            BiConsumer<Integer, Integer> progressCallback) {

        return new Task<>() {
            @Override
            protected Device call() throws Exception {
                // First check current ARP table
                Platform.runLater(() -> statusCallback.accept("Buscando en tabla ARP local..."));
                String arp = getArpTable();
                List<Device> arpDevices = parseArpTable(arp);
                String normalizedTarget = targetMac.replace("-", ":").toUpperCase();
                for (Device d : arpDevices) {
                    if (d.getMac().equalsIgnoreCase(normalizedTarget)) {
                        Platform.runLater(() -> statusCallback.accept(
                            "✓ MAC encontrada en tabla ARP: " + d.getIp()));
                        return d;
                    }
                }

                // Full subnet scan
                Platform.runLater(() -> statusCallback.accept(
                    "No encontrada en ARP local. Iniciando escaneo completo de " + subnet + "..."));

                List<Device> allDevices = scanWithPing(subnet, statusCallback, progressCallback);

                for (Device d : allDevices) {
                    if (d.getMac().equalsIgnoreCase(normalizedTarget)) {
                        return d;
                    }
                }
                return null;
            }
        };
    }

    // -----------------------------------------------------------------------
    //  HELPERS
    // -----------------------------------------------------------------------
    public static String extractBaseIp(String subnet) {
        String ip = subnet.contains("/") ? subnet.split("/")[0] : subnet;
        String[] parts = ip.split("\\.");
        if (parts.length >= 3) {
            return parts[0] + "." + parts[1] + "." + parts[2];
        }
        return ip;
    }

    public static int extractCidr(String subnet) {
        if (subnet.contains("/")) {
            try { return Integer.parseInt(subnet.split("/")[1]); }
            catch (Exception e) { return 24; }
        }
        return 24;
    }

    public static long ipToLong(String ip) {
        try {
            String[] parts = ip.split("\\.");
            long result = 0;
            for (String part : parts) {
                result = result * 256 + Long.parseLong(part);
            }
            return result;
        } catch (Exception e) { return 0; }
    }

    public static boolean isValidSubnet(String subnet) {
        return subnet.matches(
            "\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}/\\d{1,2}");
    }

    public static boolean isValidMac(String mac) {
        return mac.matches(
            "([0-9a-fA-F]{2}[:-]){5}[0-9a-fA-F]{2}");
    }

}
