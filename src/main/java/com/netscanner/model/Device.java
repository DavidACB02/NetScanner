package com.netscanner.model;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

public class Device {
    private final StringProperty ip = new SimpleStringProperty();
    private final StringProperty mac = new SimpleStringProperty();
    private final StringProperty hostname = new SimpleStringProperty();
    private final StringProperty latency = new SimpleStringProperty();
    private final StringProperty status = new SimpleStringProperty();
    private final StringProperty vendor = new SimpleStringProperty();

    public Device(String ip, String mac, String hostname, String latency, String status, String vendor) {
        this.ip.set(ip);
        this.mac.set(mac != null ? mac : "N/A");
        this.hostname.set(hostname != null && !hostname.isEmpty() ? hostname : "Unknown");
        this.latency.set(latency != null ? latency : "-");
        this.status.set(status != null ? status : "Unknown");
        this.vendor.set(vendor != null ? vendor : "");
    }

    public StringProperty ipProperty() { return ip; }
    public StringProperty macProperty() { return mac; }
    public StringProperty hostnameProperty() { return hostname; }
    public StringProperty latencyProperty() { return latency; }
    public StringProperty statusProperty() { return status; }
    public StringProperty vendorProperty() { return vendor; }

    public String getIp() { return ip.get(); }
    public String getMac() { return mac.get(); }
    public String getHostname() { return hostname.get(); }
    public String getLatency() { return latency.get(); }
    public String getStatus() { return status.get(); }
    public String getVendor() { return vendor.get(); }

    public void setLatency(String latency) { this.latency.set(latency); }
    public void setHostname(String hostname) { this.hostname.set(hostname); }
    public void setMac(String mac) { this.mac.set(mac); }
    public void setStatus(String status) { this.status.set(status); }
    public void setVendor(String vendor) { this.vendor.set(vendor); }

    @Override
    public String toString() {
        return "Device{ip=" + getIp() + ", mac=" + getMac() + ", hostname=" + getHostname() + "}";
    }
}
