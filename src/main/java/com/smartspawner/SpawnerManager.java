package com.smartspawner;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Holds every SmartSpawner of the world (virtual state keyed by dimension + block position),
 * generates loot on a global timer and persists everything to
 * {@code <world>/smartspawner/spawners.json}.
 */
public final class SpawnerManager {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final int AUTOSAVE_TICKS = 6000;

    private final MinecraftServer server;
    private final Path file;
    private final Map<String, Map<Long, SpawnerData>> spawners = new HashMap<>();
    private long tickCounter = 0;
    private boolean dirty = false;

    public SpawnerManager(MinecraftServer server) {
        this.server = server;
        this.file = server.getWorldPath(LevelResource.ROOT).resolve("smartspawner").resolve("spawners.json");
    }

    // ---------------------------------------------------------------- lookup

    /** Dimension key such as "minecraft:overworld". */
    public static String dimKey(ServerLevel level) {
        String s = level.dimension().toString();
        int i = s.lastIndexOf(" / ");
        int j = s.lastIndexOf(']');
        if (i >= 0 && j > i) {
            return s.substring(i + 3, j);
        }
        return s;
    }

    public SpawnerData get(ServerLevel level, BlockPos pos) {
        Map<Long, SpawnerData> m = spawners.get(dimKey(level));
        return m == null ? null : m.get(pos.asLong());
    }

    public boolean isLive(String dim, long posLong, SpawnerData data) {
        Map<Long, SpawnerData> m = spawners.get(dim);
        return m != null && m.get(posLong) == data;
    }

    public SpawnerData create(ServerLevel level, BlockPos pos, MobType mob) {
        SpawnerData d = new SpawnerData(mob);
        spawners.computeIfAbsent(dimKey(level), k -> new LinkedHashMap<>()).put(pos.asLong(), d);
        dirty = true;
        return d;
    }

    public void remove(ServerLevel level, BlockPos pos) {
        Map<Long, SpawnerData> m = spawners.get(dimKey(level));
        if (m != null && m.remove(pos.asLong()) != null) {
            dirty = true;
        }
    }

    public void markDirty() {
        dirty = true;
    }

    // ---------------------------------------------------------------- ticking

    public void tick() {
        tickCounter++;
        SpawnerConfig cfg = SmartSpawnerMod.config();
        if (tickCounter % cfg.tickInterval == 0) {
            generateAll(cfg);
        }
        if (tickCounter % 20 == 0) {
            refreshOpenMenus();
        }
        if (tickCounter % AUTOSAVE_TICKS == 0 && dirty) {
            save();
        }
    }

    private void refreshOpenMenus() {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.containerMenu instanceof SpawnerMenu menu) {
                menu.refresh();
                menu.broadcastChanges();
            }
        }
    }

    private void generateAll(SpawnerConfig cfg) {
        if (spawners.isEmpty()) {
            return;
        }
        Map<String, ServerLevel> levels = new HashMap<>();
        for (ServerLevel l : server.getAllLevels()) {
            levels.put(dimKey(l), l);
        }
        for (Map.Entry<String, Map<Long, SpawnerData>> dimEntry : spawners.entrySet()) {
            ServerLevel level = levels.get(dimEntry.getKey());
            if (level == null) {
                continue;
            }
            Iterator<Map.Entry<Long, SpawnerData>> it = dimEntry.getValue().entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Long, SpawnerData> e = it.next();
                BlockPos pos = BlockPos.of(e.getKey());
                SpawnerData d = e.getValue();
                boolean loaded = level.hasChunkAt(pos);
                if (loaded && !level.getBlockState(pos).is(Blocks.SPAWNER)) {
                    // Spawner block vanished (explosion, commands, ...): drop the orphaned state.
                    it.remove();
                    dirty = true;
                    continue;
                }
                if (cfg.activationRange > 0 && (!loaded || !playerNear(level, pos, cfg.activationRange))) {
                    continue;
                }
                generate(d, cfg);
                dirty = true;
            }
        }
    }

    private static boolean playerNear(ServerLevel level, BlockPos pos, int range) {
        double r2 = (double) range * range;
        double x = pos.getX() + 0.5;
        double y = pos.getY() + 0.5;
        double z = pos.getZ() + 0.5;
        for (ServerPlayer p : level.players()) {
            if (!p.isSpectator() && p.distanceToSqr(x, y, z) <= r2) {
                return true;
            }
        }
        return false;
    }

    private static void generate(SpawnerData d, SpawnerConfig cfg) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<SpawnerConfig.Drop> table = cfg.dropTables.get(d.mob.id);
        if (table != null && !table.isEmpty()) {
            Map<String, Long> gained = new LinkedHashMap<>();
            for (int mob = 0; mob < d.stack; mob++) {
                for (SpawnerConfig.Drop drop : table) {
                    if (drop.chance < 1.0 && random.nextDouble() >= drop.chance) {
                        continue;
                    }
                    int n = drop.max > drop.min ? drop.min + random.nextInt(drop.max - drop.min + 1) : drop.min;
                    if (n > 0) {
                        gained.merge(drop.item, (long) n, Long::sum);
                    }
                }
            }
            for (Map.Entry<String, Long> g : gained.entrySet()) {
                d.add(g.getKey(), g.getValue());
            }
        }
        int perCycle = cfg.xpPerCycle.getOrDefault(d.mob.id, 0);
        if (perCycle > 0) {
            d.xp = Math.min(cfg.maxStoredXp, d.xp + (long) perCycle * d.stack);
        }
    }

    // ---------------------------------------------------------------- persistence

    private static final class SaveFile {
        int version = 1;
        List<SaveEntry> spawners = new ArrayList<>();
    }

    private static final class SaveEntry {
        String dim;
        int x;
        int y;
        int z;
        String mob;
        int stack;
        long xp;
        Map<String, Long> items = new LinkedHashMap<>();
    }

    public void load() {
        if (!Files.exists(file)) {
            return;
        }
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            SaveFile sf = GSON.fromJson(reader, SaveFile.class);
            if (sf == null || sf.spawners == null) {
                return;
            }
            int count = 0;
            for (SaveEntry e : sf.spawners) {
                MobType mob = MobType.byId(e.mob);
                if (mob == null || e.dim == null) {
                    continue;
                }
                SpawnerData d = new SpawnerData(mob);
                d.stack = Math.min(64, Math.max(1, e.stack));
                d.xp = Math.max(0L, e.xp);
                if (e.items != null) {
                    for (Map.Entry<String, Long> it : e.items.entrySet()) {
                        if (it.getValue() != null && it.getValue() > 0 && ItemUtil.item(it.getKey()) != null) {
                            d.items.put(it.getKey(), it.getValue());
                        }
                    }
                }
                spawners.computeIfAbsent(e.dim, k -> new LinkedHashMap<>()).put(BlockPos.asLong(e.x, e.y, e.z), d);
                count++;
            }
            SmartSpawnerMod.LOGGER.info("Loaded {} SmartSpawner(s)", count);
        } catch (Exception ex) {
            SmartSpawnerMod.LOGGER.error("Could not read {} - keeping a backup copy", file, ex);
            try {
                Files.move(file, file.resolveSibling("spawners.corrupt-" + System.currentTimeMillis() + ".json"));
            } catch (IOException ignored) {
                // nothing else we can do
            }
        }
    }

    public void save() {
        SaveFile sf = new SaveFile();
        for (Map.Entry<String, Map<Long, SpawnerData>> dimEntry : spawners.entrySet()) {
            for (Map.Entry<Long, SpawnerData> e : dimEntry.getValue().entrySet()) {
                BlockPos pos = BlockPos.of(e.getKey());
                SpawnerData d = e.getValue();
                SaveEntry se = new SaveEntry();
                se.dim = dimEntry.getKey();
                se.x = pos.getX();
                se.y = pos.getY();
                se.z = pos.getZ();
                se.mob = d.mob.id;
                se.stack = d.stack;
                se.xp = d.xp;
                se.items = new LinkedHashMap<>(d.items);
                sf.spawners.add(se);
            }
        }
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling("spawners.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(sf, w);
            }
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailed) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
            dirty = false;
        } catch (IOException ex) {
            SmartSpawnerMod.LOGGER.error("Could not save SmartSpawner data", ex);
        }
    }
}
