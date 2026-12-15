package com.smartspawner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Virtual state of one placed SmartSpawner. */
public final class SpawnerData {
    /** Number of display slots in the storage GUI (slots 0-44). */
    public static final int STORAGE_SLOTS = 45;

    public final MobType mob;
    public int stack = 1;
    public long xp = 0;
    /** item id -> total count. Insertion ordered. */
    public final LinkedHashMap<String, Long> items = new LinkedHashMap<>();

    public SpawnerData(MobType mob) {
        this.mob = mob;
    }

    private static long slotsFor(String id, long count) {
        int max = ItemUtil.maxStack(id);
        return (count + max - 1) / max;
    }

    public int usedSlots() {
        long used = 0;
        for (Map.Entry<String, Long> e : items.entrySet()) {
            used += slotsFor(e.getKey(), e.getValue());
        }
        return (int) used;
    }

    public long totalItems() {
        long total = 0;
        for (long v : items.values()) {
            total += v;
        }
        return total;
    }

    /** Adds as many items as fit into the 45 display slots. Returns the amount actually added. */
    public long add(String id, long amount) {
        if (amount <= 0) {
            return 0;
        }
        int max = ItemUtil.maxStack(id);
        long cur = items.getOrDefault(id, 0L);
        long usedOthers = usedSlots() - slotsFor(id, cur);
        long cap = Math.max(0, STORAGE_SLOTS - usedOthers) * max;
        long newCount = Math.min(cur + amount, cap);
        long added = newCount - cur;
        if (added <= 0) {
            return 0;
        }
        items.put(id, newCount);
        return added;
    }

    /** Removes up to {@code amount}. Returns the amount actually removed. */
    public long remove(String id, long amount) {
        long cur = items.getOrDefault(id, 0L);
        long removed = Math.min(cur, Math.max(0, amount));
        if (removed <= 0) {
            return 0;
        }
        if (cur - removed <= 0) {
            items.remove(id);
        } else {
            items.put(id, cur - removed);
        }
        return removed;
    }

    /** Orders stored items alphabetically by item id. Stacks are always merged (one count per item). */
    public void sort() {
        List<String> keys = new ArrayList<>(items.keySet());
        keys.sort(String::compareTo);
        LinkedHashMap<String, Long> sorted = new LinkedHashMap<>();
        for (String k : keys) {
            sorted.put(k, items.get(k));
        }
        items.clear();
        items.putAll(sorted);
    }
}
