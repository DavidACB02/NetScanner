package com.netscanner.model;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public class NetworkEvent {

    public enum Type {
        NEW_DEVICE,       // Dispositivo nuevo aparecido
        DEVICE_GONE,      // Dispositivo desaparecido
        IP_CHANGED,       // MAC cambió de IP (posible ARP spoofing)
        MAC_CHANGED       // IP cambió de MAC
    }

    private static final DateTimeFormatter FMT =
            DateTimeFormatter.ofPattern("HH:mm:ss");

    private final StringProperty timestamp = new SimpleStringProperty();
    private final StringProperty typeLabel = new SimpleStringProperty();
    private final StringProperty ip        = new SimpleStringProperty();
    private final StringProperty mac       = new SimpleStringProperty();
    private final StringProperty hostname  = new SimpleStringProperty();
    private final StringProperty detail    = new SimpleStringProperty();
    private final Type type;

    public NetworkEvent(Type type, String ip, String mac, String hostname, String detail) {
        this.type = type;
        this.timestamp.set(LocalDateTime.now().format(FMT));
        this.typeLabel.set(labelFor(type));
        this.ip.set(ip != null ? ip : "");
        this.mac.set(mac != null ? mac : "");
        this.hostname.set(hostname != null ? hostname : "");
        this.detail.set(detail != null ? detail : "");
    }

    private String labelFor(Type t) {
        return switch (t) {
            case NEW_DEVICE  -> "🟢 NUEVO";
            case DEVICE_GONE -> "🔴 DESCONECTADO";
            case IP_CHANGED  -> "⚠ IP CAMBIADA";
            case MAC_CHANGED -> "⚠ MAC CAMBIADA";
        };
    }

    public Type getType() { return type; }

    public StringProperty timestampProperty() { return timestamp; }
    public StringProperty typeLabelProperty() { return typeLabel; }
    public StringProperty ipProperty()        { return ip; }
    public StringProperty macProperty()       { return mac; }
    public StringProperty hostnameProperty()  { return hostname; }
    public StringProperty detailProperty()    { return detail; }

    public String getTimestamp() { return timestamp.get(); }
    public String getTypeLabel() { return typeLabel.get(); }
    public String getIp()        { return ip.get(); }
    public String getMac()       { return mac.get(); }
    public String getHostname()  { return hostname.get(); }
    public String getDetail()    { return detail.get(); }
}
