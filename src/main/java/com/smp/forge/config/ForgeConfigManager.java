package com.smp.forge.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.smp.forge.SmpForgeMod;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class ForgeConfigManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final Path CONFIG_PATH = FabricLoader.getInstance().getConfigDir().resolve("smp_forge_hardcore.json");
    private static final Path BACKUP_V1_PATH = FabricLoader.getInstance().getConfigDir().resolve("smp_forge_hardcore.v1.bak.json");
    private static final Path BACKUP_V2_PATH = FabricLoader.getInstance().getConfigDir().resolve("smp_forge_hardcore.v2.bak.json");
    private static final String DEFAULT_RESOURCE = "/assets/smp_forge_hardcore/default_config.json";
    private static final int MIN_COMPAT_CONFIG_VERSION = 2;
    private static final int EXPECTED_CONFIG_VERSION = 3;

    private static ForgeConfig config = new ForgeConfig();
    private static final Map<String, RecipeRule> byRecipeId = new HashMap<>();
    private static final Map<String, RecipeRule> byItemId = new HashMap<>();

    public static void load() {
        try {
            if (!Files.exists(CONFIG_PATH)) {
                writeBundledDefault();
            } else {
                try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
                    ForgeConfig loaded = GSON.fromJson(reader, ForgeConfig.class);
                    if (loaded == null || loaded.configVersion < MIN_COMPAT_CONFIG_VERSION || loaded.tiers == null || loaded.tiers.isEmpty()) {
                        Files.copy(CONFIG_PATH, BACKUP_V1_PATH, StandardCopyOption.REPLACE_EXISTING);
                        SmpForgeMod.LOGGER.warn("Detected outdated config (< v{}). Backed up to {} and refreshing defaults.",
                            MIN_COMPAT_CONFIG_VERSION, BACKUP_V1_PATH);
                        writeBundledDefault();
                    } else if (loaded.configVersion < EXPECTED_CONFIG_VERSION) {
                        Files.copy(CONFIG_PATH, BACKUP_V2_PATH, StandardCopyOption.REPLACE_EXISTING);
                        int added = mergeBundledRecipesInto(loaded);
                        loaded.configVersion = EXPECTED_CONFIG_VERSION;
                        config = loaded;
                        save();
                        SmpForgeMod.LOGGER.info("Upgraded config v{} -> v{} (backup at {}, merged {} new recipe rules).",
                            MIN_COMPAT_CONFIG_VERSION, EXPECTED_CONFIG_VERSION, BACKUP_V2_PATH, added);
                    } else {
                        config = loaded;
                    }
                }
            }
            if (config.recipes == null || config.recipes.isEmpty()) {
                try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
                    ForgeConfig loaded = GSON.fromJson(reader, ForgeConfig.class);
                    if (loaded != null) config = loaded;
                }
            }
            rebuildIndexes();
            SmpForgeMod.LOGGER.info("Loaded {} blacksmith recipe rules (v{}, legMax={}%) from {}",
                config.recipes.size(), config.configVersion, config.legendaryMaxChance * 100f, CONFIG_PATH);
        } catch (IOException | RuntimeException e) {
            SmpForgeMod.LOGGER.error("Failed to load config, falling back to bundled defaults", e);
            try (InputStream in = ForgeConfigManager.class.getResourceAsStream(DEFAULT_RESOURCE)) {
                if (in != null) {
                    try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                        ForgeConfig loaded = GSON.fromJson(reader, ForgeConfig.class);
                        if (loaded != null) {
                            config = loaded;
                            rebuildIndexes();
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }
    }

    private static int mergeBundledRecipesInto(ForgeConfig target) throws IOException {
        int added = 0;
        try (InputStream in = ForgeConfigManager.class.getResourceAsStream(DEFAULT_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing bundled default_config.json!");
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                ForgeConfig bundled = GSON.fromJson(reader, ForgeConfig.class);
                if (bundled == null || bundled.recipes == null) return 0;
                if (target.recipes == null) target.recipes = new ArrayList<>();
                Set<String> existingKeys = new HashSet<>();
                for (RecipeRule r : target.recipes) {
                    if (r.recipeId != null && !r.recipeId.isBlank()) {
                        existingKeys.add(normalizeKey(r.recipeId));
                    }
                }
                for (RecipeRule r : bundled.recipes) {
                    if (r.recipeId != null && !r.recipeId.isBlank()
                        && existingKeys.add(normalizeKey(r.recipeId))) {
                        target.recipes.add(r);
                        added++;
                    }
                }
            }
        }
        return added;
    }

    private static void writeBundledDefault() throws IOException {
        Files.createDirectories(CONFIG_PATH.getParent());
        try (InputStream in = ForgeConfigManager.class.getResourceAsStream(DEFAULT_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException("Missing bundled default_config.json!");
            }
            Files.copy(in, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING);
        }
        try (Reader reader = Files.newBufferedReader(CONFIG_PATH, StandardCharsets.UTF_8)) {
            ForgeConfig loaded = GSON.fromJson(reader, ForgeConfig.class);
            if (loaded != null) config = loaded;
        }
        SmpForgeMod.LOGGER.info("Created default v{} config at {}", EXPECTED_CONFIG_VERSION, CONFIG_PATH);
    }

    public static void save() {
        try {
            Files.createDirectories(CONFIG_PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(CONFIG_PATH, StandardCharsets.UTF_8)) {
                GSON.toJson(config, writer);
            }
        } catch (IOException e) {
            SmpForgeMod.LOGGER.error("Failed to save config", e);
        }
    }

    private static void rebuildIndexes() {
        byRecipeId.clear();
        byItemId.clear();
        for (RecipeRule rule : config.recipes) {
            if (rule.recipeId != null && !rule.recipeId.isBlank()) {
                byRecipeId.put(normalizeKey(rule.recipeId), rule);
            }
            if (rule.itemId != null && !rule.itemId.isBlank()) {
                RecipeRule existing = byItemId.get(rule.itemId);
                if (existing == null || rule.tier > existing.tier) {
                    byItemId.put(rule.itemId, rule);
                }
            }
        }
    }

    public static ForgeConfig get() {
        return config;
    }

    public static String normalizeKey(String id) {
        if (id == null) return "";
        int colon = id.indexOf(':');
        String path = colon >= 0 ? id.substring(colon + 1) : id;
        // Support smp_economy_jobs datapack prefix: smp_jobs:pal_<name> -> <name>
        if (colon >= 0 && id.startsWith("smp_jobs:") && path.startsWith("pal_")) {
            return path.substring(4);
        }
        return path;
    }

    @Nullable
    public static RecipeRule findByRecipeOrItem(@Nullable Identifier recipeId, ItemStack output) {
        if (recipeId != null) {
            String key = normalizeKey(recipeId.toString());
            RecipeRule byRec = byRecipeId.get(key);
            if (byRec != null) {
                return byRec;
            }
            if (key.startsWith("pal_")) {
                byRec = byRecipeId.get(key.substring(4));
                if (byRec != null) {
                    return byRec;
                }
            }
        }
        Identifier itemId = Registries.ITEM.getId(output.getItem());
        RecipeRule byItem = byItemId.get(itemId.toString());
        if (byItem != null && recipeId != null) {
            String path = normalizeKey(recipeId.toString());
            if (path.contains("iron_ingot_from_iron_block") || path.contains("iron_ingot_from_nuggets")) {
                return byRecipeId.get(path);
            }
        }
        return byItem;
    }

    @Nullable
    public static RecipeRule findByRecipeId(String recipeId) {
        String key = normalizeKey(recipeId);
        RecipeRule found = byRecipeId.get(key);
        if (found == null && key.startsWith("pal_")) {
            found = byRecipeId.get(key.substring(4));
        }
        return found;
    }

    public static int detectEquipmentTier(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 1;
        }
        Identifier id = Registries.ITEM.getId(stack.getItem());
        String path = id.getPath();
        if (path.contains("netherite") || path.contains("aeternium") || path.contains("ruby")) return 4;
        if (path.contains("diamond") || path.contains("elytra") || path.contains("trident") || path.contains("template")) return 3;
        if (path.contains("iron") || path.contains("chainmail") || path.contains("crossbow") || path.contains("bow")
            || path.contains("shield") || path.contains("paladin_armor") || path.contains("crusader_armor")
            || path.contains("golden_claymore") || path.contains("golden_great_hammer") || path.contains("golden_mace")) return 2;
        Item item = stack.getItem();
        if (Registries.ITEM.getId(item).getPath().equals("enchanted_book")) return 3;
        return 1;
    }

    public static String inferShapeFromItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "ingot";
        String path = Registries.ITEM.getId(stack.getItem()).getPath();
        if (path.contains("sword") || path.contains("claymore")) return "sword";
        if (path.contains("pickaxe")) return "pickaxe";
        if (path.contains("axe") || path.contains("great_hammer") || path.contains("mace")) return "axe";
        if (path.contains("chestplate") || path.endsWith("_chest")) return "chestplate";
        if (path.contains("helmet") || path.endsWith("_head")) return "helmet";
        if (path.contains("leggings") || path.endsWith("_legs")) return "leggings";
        if (path.contains("boots") || path.endsWith("_feet")) return "boots";
        if (path.contains("template")) return "template";
        if (path.contains("anvil") || path.contains("furnace") || path.contains("table") || path.contains("stonecutter") || path.contains("jukebox")) return "anvil";
        return "ingot";
    }

    public static Map<Integer, Integer> countByTier() {
        Map<Integer, Integer> counts = new HashMap<>();
        for (int i = 0; i <= 4; i++) counts.put(i, 0);
        for (RecipeRule rule : config.recipes) {
            counts.put(rule.tier, counts.getOrDefault(rule.tier, 0) + 1);
        }
        return counts;
    }
}
