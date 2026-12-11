package com.netscanner.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ArrayList;

public class ScanHistory {
    private String timestamp;
    private String subnet;
    private int deviceCount;
    private String scanType;
    private List<DeviceSnapshot> devices;

    public static class DeviceSnapshot {
        public String ip;
        public String mac;
        public String hostname;
        public String latency;
        public String status;
        public String vendor;

        public DeviceSnapshot(Device d) {
            this.ip = d.getIp();
            this.mac = d.getMac();
            this.hostname = d.getHostname();
            this.latency = d.getLatency();
            this.status = d.getStatus();
            this.vendor = d.getVendor();
        }
    }

    public ScanHistory(String subnet, String scanType, List<Device> devices) {
        this.timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        this.subnet = subnet;
        this.scanType = scanType;
        this.deviceCount = devices.size();
        this.devices = new ArrayList<>();
        for (Device d : devices) {
            this.devices.add(new DeviceSnapshot(d));
        }
    }

    public String getTimestamp() { return timestamp; }
    public String getSubnet() { return subnet; }
    public int getDeviceCount() { return deviceCount; }
    public String getScanType() { return scanType; }
    public List<DeviceSnapshot> getDevices() { return devices; }

    public String getSummary() {
        return timestamp + " | " + subnet + " | " + deviceCount + " devices | " + scanType;
    }
}
