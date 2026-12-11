package com.netscanner.service;

import com.netscanner.model.Device;
import com.netscanner.model.NetworkEvent;
import javafx.application.Platform;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/**
 * Runs periodic subnet scans and compares results to detect:
 *  - New devices
 *  - Devices that disappeared
 *  - MAC that changed IP (potential ARP spoofing)
 */
public class MonitorService {

    public interface EventListener {
        void onEvent(NetworkEvent event);
        void onScanComplete(List<Device> devices, int scanNumber);
        void onStatusUpdate(String message);
    }

    private final ScheduledExecutorService scheduler =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "monitor-scheduler");
                t.setDaemon(true);
                return t;
            });

    private final ExecutorService scanExecutor =
            Executors.newCachedThreadPool(r -> {
                Thread t = new Thread(r, "monitor-scan");
                t.setDaemon(true);
                return t;
            });

    // Baseline: IP → Device (from the first scan or manually set)
    private final Map<String, Device> baseline = new ConcurrentHashMap<>();
    // mac → ip mapping to detect IP changes
    private final Map<String, String> macToIp  = new ConcurrentHashMap<>();

    private ScheduledFuture<?> scheduledTask;
    private volatile boolean running = false;
    private volatile boolean useNmap = false;
    private volatile String  subnet  = "192.168.1.0/24";
    private volatile int     intervalSeconds = 60;
    private volatile int     scanCount = 0;

    private EventListener listener;

    public void setListener(EventListener listener) {
        this.listener = listener;
    }

    public void start(String subnet, int intervalSeconds, boolean useNmap) {
        if (running) stop();
        this.subnet          = subnet;
        this.intervalSeconds = intervalSeconds;
        this.useNmap         = useNmap;
        this.running         = true;
        this.scanCount       = 0;
        baseline.clear();
        macToIp.clear();

        // First scan immediately, then every intervalSeconds
        scheduledTask = scheduler.scheduleAtFixedRate(
                this::runScan, 0, intervalSeconds, TimeUnit.SECONDS);
    }

    public void stop() {
        running = false;
        if (scheduledTask != null) {
            scheduledTask.cancel(false);
            scheduledTask = null;
        }
    }

    public boolean isRunning() { return running; }

    public void setBaseline(List<Device> devices) {
        baseline.clear();
        macToIp.clear();
        for (Device d : devices) {
            baseline.put(d.getIp(), d);
            if (!d.getMac().equals("N/A")) {
                macToIp.put(d.getMac(), d.getIp());
            }
        }
        notify("Baseline establecido con " + devices.size() + " dispositivos.");
    }

    // -----------------------------------------------------------------------
    //  Core scan + diff
    // -----------------------------------------------------------------------
    private void runScan() {
        if (!running) return;
        scanCount++;
        final int thisScan = scanCount;
        notify("Monitor: iniciando escaneo #" + thisScan + " de " + subnet + "...");

        scanExecutor.submit(() -> {
            try {
                List<Device> current = new ArrayList<>();

                // Use a simple ping sweep (no nmap dependency for monitor)
                var task = NetworkScanner.createSubnetScanTask(
                        subnet, useNmap,
                        msg -> notify(msg),
                        (done, total) -> {} // no progress bar in monitor
                );
                // Run synchronously inside this thread
                task.run();
                if (task.getValue() != null) {
                    current.addAll(task.getValue());
                }

                diffAndNotify(current, thisScan);

            } catch (Exception e) {
                notify("Monitor: error en escaneo #" + thisScan + ": " + e.getMessage());
            }
        });
    }

    private void diffAndNotify(List<Device> current, int scanNumber) {
        Map<String, Device> currentMap = new HashMap<>();
        for (Device d : current) {
            currentMap.put(d.getIp(), d);
        }

        List<NetworkEvent> events = new ArrayList<>();

        if (baseline.isEmpty()) {
            // First scan — establish baseline silently
            setBaseline(current);
            notify("Monitor: baseline inicial establecido con " + current.size() + " dispositivos.");
        } else {
            // --- New devices ---
            for (Device d : current) {
                if (!baseline.containsKey(d.getIp())) {
                    events.add(new NetworkEvent(
                            NetworkEvent.Type.NEW_DEVICE,
                            d.getIp(), d.getMac(), d.getHostname(),
                            "Nuevo dispositivo detectado en la red"
                    ));
                }
            }

            // --- Disappeared devices ---
            for (Map.Entry<String, Device> entry : baseline.entrySet()) {
                if (!currentMap.containsKey(entry.getKey())) {
                    Device gone = entry.getValue();
                    events.add(new NetworkEvent(
                            NetworkEvent.Type.DEVICE_GONE,
                            gone.getIp(), gone.getMac(), gone.getHostname(),
                            "Dispositivo desconectado o apagado"
                    ));
                }
            }

            // --- MAC changed IP (ARP spoofing indicator) ---
            for (Device d : current) {
                if (d.getMac() == null || d.getMac().equals("N/A")) continue;
                String previousIp = macToIp.get(d.getMac());
                if (previousIp != null && !previousIp.equals(d.getIp())) {
                    events.add(new NetworkEvent(
                            NetworkEvent.Type.IP_CHANGED,
                            d.getIp(), d.getMac(), d.getHostname(),
                            "Esta MAC estaba en " + previousIp + " → ahora en " + d.getIp() +
                            " (posible ARP spoofing)"
                    ));
                }
            }

            // Update baseline and MAC map for next cycle
            setBaseline(current);
        }

        // Dispatch to UI
        final List<NetworkEvent> finalEvents = Collections.unmodifiableList(events);
        final List<Device> finalCurrent = Collections.unmodifiableList(current);

        Platform.runLater(() -> {
            if (listener != null) {
                for (NetworkEvent e : finalEvents) {
                    listener.onEvent(e);
                }
                listener.onScanComplete(finalCurrent, scanNumber);
            }
        });

        notify("Monitor: escaneo #" + scanNumber + " completo — "
                + current.size() + " dispositivos, "
                + events.size() + " cambios detectados.");
    }

    private void notify(String msg) {
        Platform.runLater(() -> {
            if (listener != null) listener.onStatusUpdate(msg);
        });
    }

    public void shutdown() {
        stop();
        scanExecutor.shutdownNow();
        scheduler.shutdownNow();
    }
}
