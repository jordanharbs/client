package com.jordynz.jordyclient.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.jordynz.jordyclient.JordyClientMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class JordyConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("jordyclient.json");

    public static ConfigData data = new ConfigData();

    public static class HudTextEntry {
        public String id;
        public String text;
        public int x;
        public int y;
        public int color;
        public float scale;
        public boolean visible;

        public HudTextEntry() {}

        public HudTextEntry(String id, String text, int x, int y, int color, float scale) {
            this.id = id;
            this.text = text;
            this.x = x;
            this.y = y;
            this.color = color;
            this.scale = scale;
            this.visible = true;
        }
    }

    public static class ConfigData {
        public String trackedDate = LocalDate.now().toString();
        public String trackedPlayerUuid = "";
        public double dailyStartBalance = -1.0;
        public double lastKnownBalance = 0.0;
        public boolean showAuctionHud = true;
        public int auctionHudX = 12;
        public int auctionHudY = 48;
        public boolean showPaymentPopups = true;
        public String lastSeed = "";
        public String lastBiomeQuery = "Savanna village next to an ocean";
        public List<HudTextEntry> hudTexts = new ArrayList<>();
    }

    public static void load() {
        if (Files.exists(CONFIG_PATH)) {
            try {
                String json = Files.readString(CONFIG_PATH);
                ConfigData loaded = GSON.fromJson(json, ConfigData.class);
                if (loaded != null) {
                    data = loaded;
                    if (data.hudTexts == null) {
                        data.hudTexts = new ArrayList<>();
                    }
                }
            } catch (Exception e) {
                JordyClientMod.LOGGER.error("Failed to load JordyClient config", e);
            }
        } else {
            save();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            Files.writeString(CONFIG_PATH, GSON.toJson(data));
        } catch (IOException e) {
            JordyClientMod.LOGGER.error("Failed to save JordyClient config", e);
        }
    }
}
