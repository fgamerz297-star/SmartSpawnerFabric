package com.smartspawner;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class ItemUtil {
    private static final Map<String, Integer> MAX_STACK = new HashMap<>();

    private ItemUtil() {
    }

    /** Returns the item for an id like "minecraft:bone", or null if the id is invalid/unknown. */
    public static Item item(String id) {
        if (id == null) {
            return null;
        }
        Identifier identifier = Identifier.tryParse(id);
        if (identifier == null || !BuiltInRegistries.ITEM.containsKey(identifier)) {
            return null;
        }
        return BuiltInRegistries.ITEM.getValue(identifier);
    }

    public static String idOf(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    public static int maxStack(String id) {
        return MAX_STACK.computeIfAbsent(id, key -> {
            Item item = item(key);
            if (item == null) {
                return 64;
            }
            return Math.max(1, new ItemStack(item).getMaxStackSize());
        });
    }

    /**
     * Inserts up to {@code amount} copies of the prototype into the main inventory (slots 0-35).
     * Returns how many were actually inserted.
     */
    public static int insert(Inventory inv, ItemStack proto, int amount) {
        int left = amount;
        int max = proto.getMaxStackSize();
        for (int i = 0; i < 36 && left > 0; i++) {
            ItemStack cur = inv.getItem(i);
            if (!cur.isEmpty()
                    && cur.getCount() < cur.getMaxStackSize()
                    && ItemStack.isSameItemSameComponents(cur, proto)) {
                int add = Math.min(left, cur.getMaxStackSize() - cur.getCount());
                cur.grow(add);
                left -= add;
            }
        }
        for (int i = 0; i < 36 && left > 0; i++) {
            if (inv.getItem(i).isEmpty()) {
                int add = Math.min(left, max);
                inv.setItem(i, proto.copyWithCount(add));
                left -= add;
            }
        }
        return amount - left;
    }
}
