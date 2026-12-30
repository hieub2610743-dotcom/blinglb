package com.smp.forge.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.smp.forge.SmpForgeMod;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ForgeStatsManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path STATS_PATH = FabricLoader.getInstance().getConfigDir().resolve("smp_forge_stats.json");
    private static final Type MAP_TYPE = new TypeToken<Map<String, PlayerForgeStats>>() {}.getType();
    private static Map<String, PlayerForgeStats> statsMap = new HashMap<>();

    public static class PlayerForgeStats {
        public String lastKnownName = "";
        public int successes = 0;
        public int failures = 0;
        public int defects = 0;
        public int legendaries = 0;
        public int fines = 0;
        public int tier4Burned = 0;
        public int abandoned = 0;
    }

    public static void load() {
        if (!Files.exists(STATS_PATH)) {
            statsMap = new HashMap<>();
            return;
        }
        try (Reader reader = Files.newBufferedReader(STATS_PATH, StandardCharsets.UTF_8)) {
            Map<String, PlayerForgeStats> loaded = GSON.fromJson(reader, MAP_TYPE);
            if (loaded != null) {
                statsMap = loaded;
            }
        } catch (IOException | RuntimeException e) {
            SmpForgeMod.LOGGER.warn("Could not read forge stats file, resetting cache.", e);
            statsMap = new HashMap<>();
        }
    }

    public static void save() {
        try {
            Files.createDirectories(STATS_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(STATS_PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(statsMap, writer);
            }
        } catch (IOException e) {
            SmpForgeMod.LOGGER.warn("Could not save forge stats file.", e);
        }
    }

    public static PlayerForgeStats get(UUID uuid, String name) {
        PlayerForgeStats s = statsMap.computeIfAbsent(uuid.toString(), k -> new PlayerForgeStats());
        if (name != null && !name.isBlank()) {
            s.lastKnownName = name;
        }
        return s;
    }

    public static void recordSuccess(UUID uuid, String name, String qualityCode) {
        PlayerForgeStats s = get(uuid, name);
        s.successes++;
        if ("LEGENDARY".equals(qualityCode)) s.legendaries++;
        else if ("FINE".equals(qualityCode)) s.fines++;
        save();
    }

    public static void recordDefect(UUID uuid, String name) {
        PlayerForgeStats s = get(uuid, name);
        s.defects++;
        save();
    }

    public static void recordFail(UUID uuid, String name, int tier, boolean abandoned) {
        PlayerForgeStats s = get(uuid, name);
        s.failures++;
        if (tier >= 4) s.tier4Burned++;
        if (abandoned) s.abandoned++;
        save();
    }
}
