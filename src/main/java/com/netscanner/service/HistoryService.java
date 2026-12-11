package com.netscanner.service;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.netscanner.model.ScanHistory;

import java.io.*;
import java.lang.reflect.Type;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.List;

public class HistoryService {

    private static final String HISTORY_DIR =
            System.getProperty("user.home") + File.separator + ".netscanner";
    private static final String HISTORY_FILE = HISTORY_DIR + File.separator + "history.json";
    private static final int MAX_HISTORY_ENTRIES = 50;

    private final Gson gson = new GsonBuilder().setPrettyPrinting().create();
    private List<ScanHistory> history = new ArrayList<>();

    public HistoryService() {
        load();
    }

    public void addScan(ScanHistory scan) {
        history.add(0, scan); // newest first
        if (history.size() > MAX_HISTORY_ENTRIES) {
            history = history.subList(0, MAX_HISTORY_ENTRIES);
        }
        save();
    }

    public List<ScanHistory> getHistory() {
        return new ArrayList<>(history);
    }

    public void clearHistory() {
        history.clear();
        save();
    }

    private void save() {
        try {
            Files.createDirectories(Paths.get(HISTORY_DIR));
            try (Writer writer = new FileWriter(HISTORY_FILE)) {
                gson.toJson(history, writer);
            }
        } catch (IOException e) {
            System.err.println("Error saving history: " + e.getMessage());
        }
    }

    private void load() {
        try {
            Path p = Paths.get(HISTORY_FILE);
            if (Files.exists(p)) {
                try (Reader reader = new FileReader(HISTORY_FILE)) {
                    Type listType = new TypeToken<List<ScanHistory>>(){}.getType();
                    List<ScanHistory> loaded = gson.fromJson(reader, listType);
                    if (loaded != null) history = loaded;
                }
            }
        } catch (IOException e) {
            System.err.println("Error loading history: " + e.getMessage());
        }
    }
}
