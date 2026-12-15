package com.smartspawner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

public final class SpawnerConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Ticks between loot cycles (20 ticks = 1 second). */
    public int tickInterval = 100;
    /** Maximum number of spawners that can be stacked into one block (1-64). */
    public int maxStackSize = 64;
    /** If true, only Silk Touch returns the spawner item when mined. */
    public boolean requireSilkTouch = true;
    /** Players must be within this many blocks for a spawner to produce loot. 0 = always active. */
    public int activationRange = 16;
    /** Drop the stored items and XP when a spawner is broken. */
    public boolean dropStoredContentsOnBreak = true;
    /** Maximum XP a single spawner can store. */
    public long maxStoredXp = 1_000_000L;
    /** XP added per cycle for each spawner in the stack (key = mob id). */
    public Map<String, Integer> xpPerCycle = new LinkedHashMap<>();
    /** Loot per mob per cycle: every spawner in the stack rolls every entry once (key = mob id). */
    public Map<String, List<Drop>> dropTables = new LinkedHashMap<>();

    public static final class Drop {
        public String item = "minecraft:air";
        public int min = 0;
        public int max = 1;
        public double chance = 1.0;

        public Drop() {
        }

        public Drop(String item, int min, int max, double chance) {
            this.item = item;
            this.min = min;
            this.max = max;
            this.chance = chance;
        }
    }

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("smartspawner.json");
    }

    public static SpawnerConfig defaults() {
        SpawnerConfig c = new SpawnerConfig();

        c.xpPerCycle.put("zombie", 5);
        c.xpPerCycle.put("spider", 5);
        c.xpPerCycle.put("skeleton", 5);
        c.xpPerCycle.put("creeper", 5);
        c.xpPerCycle.put("blaze", 10);
        c.xpPerCycle.put("enderman", 5);
        c.xpPerCycle.put("iron_golem", 0);

        c.dropTables.put("zombie", new ArrayList<>(List.of(
                new Drop("minecraft:rotten_flesh", 0, 2, 1.0),
                new Drop("minecraft:iron_ingot", 1, 1, 0.025),
                new Drop("minecraft:carrot", 1, 1, 0.025),
                new Drop("minecraft:potato", 1, 1, 0.025))));
        c.dropTables.put("spider", new ArrayList<>(List.of(
                new Drop("minecraft:string", 0, 2, 1.0),
                new Drop("minecraft:spider_eye", 1, 1, 0.33))));
        c.dropTables.put("skeleton", new ArrayList<>(List.of(
                new Drop("minecraft:bone", 0, 2, 1.0),
                new Drop("minecraft:arrow", 0, 2, 1.0))));
        c.dropTables.put("creeper", new ArrayList<>(List.of(
                new Drop("minecraft:gunpowder", 0, 2, 1.0))));
        c.dropTables.put("blaze", new ArrayList<>(List.of(
                new Drop("minecraft:blaze_rod", 0, 1, 1.0))));
        c.dropTables.put("enderman", new ArrayList<>(List.of(
                new Drop("minecraft:ender_pearl", 0, 1, 1.0))));
        c.dropTables.put("iron_golem", new ArrayList<>(List.of(
                new Drop("minecraft:iron_ingot", 3, 5, 1.0),
                new Drop("minecraft:poppy", 0, 2, 1.0))));
        return c;
    }

    public static SpawnerConfig loadOrCreate() throws IOException {
        Path p = path();
        if (!Files.exists(p)) {
            SpawnerConfig d = defaults();
            d.write(p);
            return d;
        }
        try (Reader reader = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            SpawnerConfig c = GSON.fromJson(reader, SpawnerConfig.class);
            if (c == null) {
                c = defaults();
            }
            c.sanitize();
            return c;
        } catch (JsonParseException e) {
            throw new IOException("Invalid JSON in " + p + ": " + e.getMessage(), e);
        }
    }

    private void write(Path p) throws IOException {
        Files.createDirectories(p.getParent());
        try (Writer w = Files.newBufferedWriter(p, StandardCharsets.UTF_8)) {
            GSON.toJson(this, w);
        }
    }

    /** Clamps values, fills in missing mobs from the defaults and removes invalid drop entries. */
    void sanitize() {
        tickInterval = Math.max(1, tickInterval);
        maxStackSize = Math.min(64, Math.max(1, maxStackSize));
        activationRange = Math.max(0, activationRange);
        maxStoredXp = Math.max(0L, maxStoredXp);

        SpawnerConfig def = defaults();
        if (xpPerCycle == null) {
            xpPerCycle = new LinkedHashMap<>();
        }
        if (dropTables == null) {
            dropTables = new LinkedHashMap<>();
        }
        for (MobType m : MobType.values()) {
            xpPerCycle.putIfAbsent(m.id, def.xpPerCycle.get(m.id));
            dropTables.putIfAbsent(m.id, def.dropTables.get(m.id));
        }
        xpPerCycle.replaceAll((k, v) -> v == null ? 0 : Math.max(0, v));

        for (Map.Entry<String, List<Drop>> entry : dropTables.entrySet()) {
            List<Drop> clean = new ArrayList<>();
            if (entry.getValue() != null) {
                for (Drop d : entry.getValue()) {
                    if (d == null || d.item == null) {
                        continue;
                    }
                    if (ItemUtil.item(d.item) == null) {
                        SmartSpawnerMod.LOGGER.warn("Ignoring unknown item '{}' in drop table '{}'", d.item, entry.getKey());
                        continue;
                    }
                    d.min = Math.max(0, d.min);
                    d.max = Math.max(d.min, d.max);
                    d.chance = Math.min(1.0, Math.max(0.0, d.chance));
                    clean.add(d);
                }
            }
            entry.setValue(clean);
        }
    }
}
