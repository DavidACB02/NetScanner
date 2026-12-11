package com.netscanner.controller;

import com.netscanner.model.Device;
import com.netscanner.model.ScanHistory;
import com.netscanner.service.HistoryService;
import com.netscanner.service.NetworkScanner;
import com.netscanner.service.NmapInstaller;
import com.netscanner.util.ThemeManager;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainController {

    private final Stage stage;
    private Scene scene;
    private final ThemeManager themeManager = new ThemeManager();
    private final HistoryService historyService = new HistoryService();
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        return t;
    });

    // State
    private boolean nmapAvailable = false;
    private final ObservableList<Device> deviceList = FXCollections.observableArrayList();
    private FilteredList<Device> filteredDevices;

    // UI Components
    private TabPane tabPane;
    private TextArea arpOutputArea;
    private TableView<Device> deviceTable;
    private TextField subnetField;
    private TextField ipSearchField;
    private TextField macSearchField;
    private TextField macSearchSubnetField;
    private ProgressBar progressBar;
    private Label statusLabel;
    private Label nmapStatusLabel;
    private Button scanButton;
    private Button macSearchButton;
    private Button installNmapButton;
    private ListView<String> historyList;
    private TextArea historyDetailArea;
    private Label deviceCountLabel;

    // Mac search result
    private Label macResultLabel;

    public MainController(Stage stage) {
        this.stage = stage;
    }

    public Scene buildScene() {
        BorderPane root = new BorderPane();
        root.getStyleClass().add("root-pane");

        // Top bar
        root.setTop(buildTopBar());

        // Center - tabbed content
        tabPane = new TabPane();
        tabPane.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabPane.getTabs().addAll(
            buildArpTab(),
            buildScannerTab(),
            buildMacSearchTab(),
            buildHistoryTab()
        );
        root.setCenter(tabPane);

        // Bottom - status bar
        root.setBottom(buildStatusBar());

        scene = new Scene(root, 1200, 750);
        themeManager.applyTheme(scene);
        return scene;
    }

    // -----------------------------------------------------------------------
    //  TOP BAR
    // -----------------------------------------------------------------------
    private HBox buildTopBar() {
        HBox bar = new HBox(12);
        bar.getStyleClass().add("top-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(14, 20, 14, 20));

        Label logo = new Label("◈ NetScanner");
        logo.getStyleClass().add("logo-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        nmapStatusLabel = new Label("nmap: comprobando...");
        nmapStatusLabel.getStyleClass().add("nmap-status");

        installNmapButton = new Button("⬇ Instalar nmap");
        installNmapButton.getStyleClass().addAll("btn", "btn-accent");
        installNmapButton.setVisible(false);
        installNmapButton.setOnAction(e -> installNmap());

        Button themeToggle = new Button("◐ Tema");
        themeToggle.getStyleClass().addAll("btn", "btn-secondary");
        themeToggle.setOnAction(e -> themeManager.toggle(scene));

        bar.getChildren().addAll(logo, spacer, nmapStatusLabel, installNmapButton, themeToggle);
        return bar;
    }

    // -----------------------------------------------------------------------
    //  ARP TAB
    // -----------------------------------------------------------------------
    private Tab buildArpTab() {
        Tab tab = new Tab("  ⊞ Tabla ARP  ");

        VBox content = new VBox(12);
        content.setPadding(new Insets(16));

        Label title = new Label("Tabla ARP del sistema  (arp -a)");
        title.getStyleClass().add("section-title");

        Label hint = new Label(
            "Esta tabla muestra los dispositivos con los que tu equipo ha comunicado recientemente. " +
            "Las MACs son visibles solo dentro de tu subred local.");
        hint.getStyleClass().add("hint-label");
        hint.setWrapText(true);

        Button refreshBtn = new Button("↻  Actualizar ARP");
        refreshBtn.getStyleClass().addAll("btn", "btn-primary");
        refreshBtn.setOnAction(e -> refreshArp());

        arpOutputArea = new TextArea();
        arpOutputArea.getStyleClass().add("arp-output");
        arpOutputArea.setEditable(false);
        arpOutputArea.setFont(javafx.scene.text.Font.font("Consolas", 12));
        VBox.setVgrow(arpOutputArea, Priority.ALWAYS);

        content.getChildren().addAll(title, hint, refreshBtn, arpOutputArea);
        tab.setContent(content);
        return tab;
    }

    // -----------------------------------------------------------------------
    //  SCANNER TAB
    // -----------------------------------------------------------------------
    private Tab buildScannerTab() {
        Tab tab = new Tab("  ⚡ Escanear Subred  ");

        VBox content = new VBox(14);
        content.setPadding(new Insets(16));

        Label title = new Label("Escaneo de Subred");
        title.getStyleClass().add("section-title");

        // Subnet input row
        HBox inputRow = new HBox(10);
        inputRow.setAlignment(Pos.CENTER_LEFT);

        Label subnetLbl = new Label("Subred (CIDR):");
        subnetLbl.getStyleClass().add("field-label");
        subnetField = new TextField("192.168.1.0/24");
        subnetField.getStyleClass().add("text-input");
        subnetField.setPrefWidth(200);

        scanButton = new Button("▶  Escanear");
        scanButton.getStyleClass().addAll("btn", "btn-primary");
        scanButton.setOnAction(e -> startSubnetScan());

        Button clearBtn = new Button("✕  Limpiar");
        clearBtn.getStyleClass().addAll("btn", "btn-secondary");
        clearBtn.setOnAction(e -> deviceList.clear());

        deviceCountLabel = new Label("0 dispositivos");
        deviceCountLabel.getStyleClass().add("count-label");

        inputRow.getChildren().addAll(subnetLbl, subnetField, scanButton, clearBtn, deviceCountLabel);

        // Search bar
        HBox searchRow = new HBox(10);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        Label searchLbl = new Label("🔍 Buscar IP:");
        searchLbl.getStyleClass().add("field-label");
        ipSearchField = new TextField();
        ipSearchField.setPromptText("e.g. 192.168.1.10");
        ipSearchField.getStyleClass().add("text-input");
        ipSearchField.setPrefWidth(200);
        ipSearchField.textProperty().addListener((obs, old, val) -> filterTable(val));

        searchRow.getChildren().addAll(searchLbl, ipSearchField);

        // Device table
        deviceTable = buildDeviceTable();
        VBox.setVgrow(deviceTable, Priority.ALWAYS);

        content.getChildren().addAll(title, inputRow, searchRow, deviceTable);
        tab.setContent(content);
        return tab;
    }

    // -----------------------------------------------------------------------
    //  MAC SEARCH TAB
    // -----------------------------------------------------------------------
    private Tab buildMacSearchTab() {
        Tab tab = new Tab("  🔎 Buscar MAC  ");

        VBox content = new VBox(16);
        content.setPadding(new Insets(16));

        Label title = new Label("Búsqueda por Dirección MAC");
        title.getStyleClass().add("section-title");

        // Warning banner
        Label warning = new Label(
            "⚠  Las MACs solo son detectables dentro de tu subred local. Si el dispositivo está en otra " +
            "red, solo verás la MAC del gateway/router. Este proceso puede tardar varios minutos. " +
            "Asegúrate de estar correctamente conectado a la red.");
        warning.getStyleClass().add("warning-banner");
        warning.setWrapText(true);

        // MAC input
        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(12);
        grid.getStyleClass().add("form-grid");

        Label macLbl = new Label("Dirección MAC:");
        macLbl.getStyleClass().add("field-label");
        macSearchField = new TextField();
        macSearchField.setPromptText("AA:BB:CC:DD:EE:FF");
        macSearchField.getStyleClass().add("text-input");
        macSearchField.setPrefWidth(220);

        Label subnetLbl = new Label("Subred a buscar:");
        subnetLbl.getStyleClass().add("field-label");
        macSearchSubnetField = new TextField("192.168.1.0/24");
        macSearchSubnetField.getStyleClass().add("text-input");
        macSearchSubnetField.setPrefWidth(200);

        grid.add(macLbl, 0, 0);
        grid.add(macSearchField, 1, 0);
        grid.add(subnetLbl, 0, 1);
        grid.add(macSearchSubnetField, 1, 1);

        macSearchButton = new Button("🔍  Buscar MAC");
        macSearchButton.getStyleClass().addAll("btn", "btn-primary");
        macSearchButton.setOnAction(e -> startMacSearch());

        macResultLabel = new Label("");
        macResultLabel.getStyleClass().add("result-label");
        macResultLabel.setWrapText(true);

        content.getChildren().addAll(title, warning, grid, macSearchButton, macResultLabel);
        tab.setContent(content);
        return tab;
    }

    // -----------------------------------------------------------------------
    //  HISTORY TAB
    // -----------------------------------------------------------------------
    private Tab buildHistoryTab() {
        Tab tab = new Tab("  🕘 Historial  ");

        VBox content = new VBox(12);
        content.setPadding(new Insets(16));

        Label title = new Label("Historial de Escaneos");
        title.getStyleClass().add("section-title");

        HBox btnRow = new HBox(10);
        Button refreshHistBtn = new Button("↻  Actualizar");
        refreshHistBtn.getStyleClass().addAll("btn", "btn-secondary");
        refreshHistBtn.setOnAction(e -> refreshHistory());

        Button clearHistBtn = new Button("🗑  Borrar historial");
        clearHistBtn.getStyleClass().addAll("btn", "btn-danger");
        clearHistBtn.setOnAction(e -> {
            historyService.clearHistory();
            refreshHistory();
        });
        btnRow.getChildren().addAll(refreshHistBtn, clearHistBtn);

        SplitPane splitPane = new SplitPane();
        splitPane.setDividerPositions(0.40);
        VBox.setVgrow(splitPane, Priority.ALWAYS);

        historyList = new ListView<>();
        historyList.getStyleClass().add("history-list");
        historyList.getSelectionModel().selectedItemProperty().addListener(
            (obs, old, val) -> showHistoryDetail(historyList.getSelectionModel().getSelectedIndex()));

        historyDetailArea = new TextArea();
        historyDetailArea.getStyleClass().add("arp-output");
        historyDetailArea.setEditable(false);
        historyDetailArea.setFont(javafx.scene.text.Font.font("Consolas", 11));

        splitPane.getItems().addAll(historyList, historyDetailArea);

        content.getChildren().addAll(title, btnRow, splitPane);
        tab.setContent(content);
        return tab;
    }

    // -----------------------------------------------------------------------
    //  DEVICE TABLE
    // -----------------------------------------------------------------------
    private TableView<Device> buildDeviceTable() {
        filteredDevices = new FilteredList<>(deviceList, p -> true);

        TableView<Device> table = new TableView<>(filteredDevices);
        table.getStyleClass().add("device-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<Device, String> ipCol = new TableColumn<>("IP");
        ipCol.setCellValueFactory(c -> c.getValue().ipProperty());
        ipCol.setMinWidth(130);

        TableColumn<Device, String> macCol = new TableColumn<>("MAC");
        macCol.setCellValueFactory(c -> c.getValue().macProperty());
        macCol.setMinWidth(160);

        TableColumn<Device, String> hostnameCol = new TableColumn<>("Hostname");
        hostnameCol.setCellValueFactory(c -> c.getValue().hostnameProperty());
        hostnameCol.setMinWidth(200);

        TableColumn<Device, String> latencyCol = new TableColumn<>("Latencia");
        latencyCol.setCellValueFactory(c -> c.getValue().latencyProperty());
        latencyCol.setMinWidth(90);

        TableColumn<Device, String> statusCol = new TableColumn<>("Estado");
        statusCol.setCellValueFactory(c -> c.getValue().statusProperty());
        statusCol.setMinWidth(90);
        statusCol.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                } else {
                    setText(item);
                    if (item.equals("Online")) {
                        getStyleClass().add("status-online");
                    }
                }
            }
        });

        TableColumn<Device, String> vendorCol = new TableColumn<>("Fabricante");
        vendorCol.setCellValueFactory(c -> c.getValue().vendorProperty());

        table.getColumns().addAll(ipCol, macCol, hostnameCol, latencyCol, statusCol, vendorCol);
        return table;
    }

    // -----------------------------------------------------------------------
    //  STATUS BAR
    // -----------------------------------------------------------------------
    private HBox buildStatusBar() {
        HBox bar = new HBox(12);
        bar.getStyleClass().add("status-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 16, 8, 16));

        statusLabel = new Label("Listo.");
        statusLabel.getStyleClass().add("status-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        progressBar = new ProgressBar(0);
        progressBar.getStyleClass().add("progress-bar-custom");
        progressBar.setPrefWidth(200);
        progressBar.setVisible(false);

        bar.getChildren().addAll(statusLabel, spacer, progressBar);
        return bar;
    }

    // -----------------------------------------------------------------------
    //  INITIALIZE (called after stage shown)
    // -----------------------------------------------------------------------
    public void initialize() {
        checkNmap();
        refreshArp();
        refreshHistory();

        stage.setOnCloseRequest(e -> executor.shutdownNow());
    }

    // -----------------------------------------------------------------------
    //  NMAP CHECK
    // -----------------------------------------------------------------------
    private void checkNmap() {
        executor.submit(() -> {
            nmapAvailable = NmapInstaller.isNmapAvailable();
            Platform.runLater(() -> {
                if (nmapAvailable) {
                    nmapStatusLabel.setText("✓ nmap disponible");
                    nmapStatusLabel.getStyleClass().add("nmap-ok");
                    installNmapButton.setVisible(false);
                } else {
                    nmapStatusLabel.setText("✗ nmap no detectado");
                    nmapStatusLabel.getStyleClass().add("nmap-missing");
                    installNmapButton.setVisible(true);
                }
            });
        });
    }

    // -----------------------------------------------------------------------
    //  INSTALL NMAP
    // -----------------------------------------------------------------------
    private void installNmap() {
        installNmapButton.setDisable(true);
        installNmapButton.setText("Instalando...");
        progressBar.setVisible(true);
        progressBar.setProgress(0);

        Task<Boolean> installTask = NmapInstaller.createInstallTask(
            msg -> Platform.runLater(() -> statusLabel.setText(msg)),
            prog -> Platform.runLater(() -> progressBar.setProgress(prog))
        );

        installTask.setOnSucceeded(e -> {
            boolean success = installTask.getValue();
            if (success) {
                nmapAvailable = true;
                nmapStatusLabel.setText("✓ nmap disponible");
                nmapStatusLabel.getStyleClass().remove("nmap-missing");
                nmapStatusLabel.getStyleClass().add("nmap-ok");
                installNmapButton.setVisible(false);
                statusLabel.setText("✓ nmap instalado correctamente. ¡Listo para escanear!");
            } else {
                statusLabel.setText("⚠ La instalación de nmap falló o requiere reiniciar.");
                installNmapButton.setDisable(false);
                installNmapButton.setText("⬇ Instalar nmap");
            }
            progressBar.setVisible(false);
        });

        installTask.setOnFailed(e -> {
            statusLabel.setText("✗ Error al instalar nmap: " + installTask.getException().getMessage());
            installNmapButton.setDisable(false);
            installNmapButton.setText("⬇ Instalar nmap");
            progressBar.setVisible(false);
        });

        executor.submit(installTask);
    }

    // -----------------------------------------------------------------------
    //  REFRESH ARP
    // -----------------------------------------------------------------------
    private void refreshArp() {
        statusLabel.setText("Cargando tabla ARP...");
        executor.submit(() -> {
            String arp = NetworkScanner.getArpTable();
            Platform.runLater(() -> {
                arpOutputArea.setText(arp);
                statusLabel.setText("Tabla ARP actualizada.");
            });
        });
    }

    // -----------------------------------------------------------------------
    //  SUBNET SCAN
    // -----------------------------------------------------------------------
    private void startSubnetScan() {
        String subnet = subnetField.getText().trim();
        if (!NetworkScanner.isValidSubnet(subnet)) {
            showAlert("Subred inválida",
                "Introduce una subred en formato CIDR válido, p.ej.: 192.168.1.0/24");
            return;
        }

        scanButton.setDisable(true);
        deviceList.clear();
        progressBar.setVisible(true);
        progressBar.setProgress(0);

        Task<List<Device>> scanTask = NetworkScanner.createSubnetScanTask(
            subnet,
            nmapAvailable,
            msg -> Platform.runLater(() -> statusLabel.setText(msg)),
            (done, total) -> Platform.runLater(() -> {
                if (total > 0) progressBar.setProgress((double) done / total);
            })
        );

        scanTask.setOnSucceeded(e -> {
            List<Device> devices = scanTask.getValue();
            Platform.runLater(() -> {
                deviceList.setAll(devices);
                deviceCountLabel.setText(devices.size() + " dispositivos");
                statusLabel.setText("✓ Escaneo completado: " + devices.size() + " dispositivos encontrados.");
                progressBar.setVisible(false);
                scanButton.setDisable(false);

                // Save to history
                historyService.addScan(new ScanHistory(subnet,
                    nmapAvailable ? "nmap" : "ping sweep", devices));
                refreshHistory();
            });
        });

        scanTask.setOnFailed(e -> Platform.runLater(() -> {
            statusLabel.setText("✗ Error en escaneo: " + scanTask.getException().getMessage());
            progressBar.setVisible(false);
            scanButton.setDisable(false);
        }));

        executor.submit(scanTask);
    }

    // -----------------------------------------------------------------------
    //  MAC SEARCH
    // -----------------------------------------------------------------------
    private void startMacSearch() {
        String mac = macSearchField.getText().trim();
        String subnet = macSearchSubnetField.getText().trim();

        if (!NetworkScanner.isValidMac(mac)) {
            showAlert("MAC inválida",
                "Introduce una MAC válida, p.ej.: AA:BB:CC:DD:EE:FF o AA-BB-CC-DD-EE-FF");
            return;
        }
        if (!NetworkScanner.isValidSubnet(subnet)) {
            showAlert("Subred inválida",
                "Introduce una subred en formato CIDR válido, p.ej.: 192.168.1.0/24");
            return;
        }

        macSearchButton.setDisable(true);
        macResultLabel.setText("Buscando... esto puede tardar varios minutos.");
        macResultLabel.getStyleClass().removeAll("result-found", "result-not-found");
        progressBar.setVisible(true);
        progressBar.setProgress(0);

        Task<Device> searchTask = NetworkScanner.createMacSearchTask(
            mac, subnet, nmapAvailable,
            msg -> Platform.runLater(() -> statusLabel.setText(msg)),
            (done, total) -> Platform.runLater(() -> {
                if (total > 0) progressBar.setProgress((double) done / total);
            })
        );

        searchTask.setOnSucceeded(e -> {
            Device found = searchTask.getValue();
            Platform.runLater(() -> {
                macSearchButton.setDisable(false);
                progressBar.setVisible(false);
                if (found != null) {
                    macResultLabel.getStyleClass().add("result-found");
                    macResultLabel.setText(
                        "✓ MAC ENCONTRADA\n" +
                        "IP:       " + found.getIp() + "\n" +
                        "MAC:      " + found.getMac() + "\n" +
                        "Hostname: " + found.getHostname() + "\n" +
                        "Latencia: " + found.getLatency()
                    );
                    statusLabel.setText("✓ MAC encontrada en " + found.getIp());
                } else {
                    macResultLabel.getStyleClass().add("result-not-found");
                    macResultLabel.setText(
                        "✗ MAC NO ENCONTRADA en la subred " + subnet + "\n" +
                        "• Verifica que el dispositivo esté encendido y conectado\n" +
                        "• Recuerda que las MACs solo son visibles en la misma subred\n" +
                        "• Prueba con una subred diferente si el dispositivo está en otra red"
                    );
                    statusLabel.setText("✗ MAC no encontrada en " + subnet);
                }
            });
        });

        searchTask.setOnFailed(e -> Platform.runLater(() -> {
            macSearchButton.setDisable(false);
            progressBar.setVisible(false);
            macResultLabel.setText("✗ Error en búsqueda: " + searchTask.getException().getMessage());
            statusLabel.setText("✗ Error en búsqueda de MAC");
        }));

        executor.submit(searchTask);
    }

    // -----------------------------------------------------------------------
    //  HISTORY
    // -----------------------------------------------------------------------
    private void refreshHistory() {
        List<ScanHistory> h = historyService.getHistory();
        historyList.getItems().clear();
        for (ScanHistory s : h) {
            historyList.getItems().add(s.getSummary());
        }
    }

    private void showHistoryDetail(int index) {
        List<ScanHistory> h = historyService.getHistory();
        if (index < 0 || index >= h.size()) return;
        ScanHistory s = h.get(index);
        StringBuilder sb = new StringBuilder();
        sb.append("Escaneo: ").append(s.getTimestamp()).append("\n");
        sb.append("Subred:  ").append(s.getSubnet()).append("\n");
        sb.append("Método:  ").append(s.getScanType()).append("\n");
        sb.append("Devices: ").append(s.getDeviceCount()).append("\n\n");
        sb.append(String.format("%-18s %-20s %-35s %-10s %s%n",
            "IP", "MAC", "Hostname", "Latencia", "Estado"));
        sb.append("-".repeat(100)).append("\n");
        for (ScanHistory.DeviceSnapshot d : s.getDevices()) {
            sb.append(String.format("%-18s %-20s %-35s %-10s %s%n",
                nvl(d.ip), nvl(d.mac), nvl(d.hostname), nvl(d.latency), nvl(d.status)));
        }
        historyDetailArea.setText(sb.toString());
    }

    // -----------------------------------------------------------------------
    //  FILTER TABLE
    // -----------------------------------------------------------------------
    private void filterTable(String query) {
        String q = query.toLowerCase().trim();
        filteredDevices.setPredicate(d -> {
            if (q.isEmpty()) return true;
            return d.getIp().toLowerCase().contains(q) ||
                   d.getMac().toLowerCase().contains(q) ||
                   d.getHostname().toLowerCase().contains(q);
        });
        deviceCountLabel.setText(filteredDevices.size() + " / " + deviceList.size() + " dispositivos");
    }

    // -----------------------------------------------------------------------
    //  HELPERS
    // -----------------------------------------------------------------------
    private void showAlert(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private String nvl(String s) {
        return s != null ? s : "";
    }
}
