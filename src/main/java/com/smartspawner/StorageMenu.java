package com.smartspawner;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 9x6 storage menu. Slots 0-44 show the stored drops, 45 = back, 49 = sort &amp; merge, 53 = collect all.
 * Only items that this mob can drop may be inserted.
 */
public final class StorageMenu extends SpawnerMenu {
    public static final int ITEM_SLOTS = SpawnerData.STORAGE_SLOTS;
    public static final int SLOT_BACK = 45;
    public static final int SLOT_SORT = 49;
    public static final int SLOT_COLLECT = 53;

    private final String[] slotItem = new String[ITEM_SLOTS];
    private final int[] slotAmount = new int[ITEM_SLOTS];

    public StorageMenu(int containerId, Inventory playerInventory, ServerLevel level, BlockPos pos, SpawnerData data) {
        super(MenuType.GENERIC_9x6, containerId, playerInventory, 6, level, pos, data);
        refresh();
    }

    @Override
    public void refresh() {
        for (int i = 0; i < ITEM_SLOTS; i++) {
            slotItem[i] = null;
            slotAmount[i] = 0;
        }
        int s = 0;
        for (var entry : data.items.entrySet()) {
            if (ItemUtil.item(entry.getKey()) == null) {
                continue;
            }
            int max = ItemUtil.maxStack(entry.getKey());
            long left = entry.getValue();
            while (left > 0 && s < ITEM_SLOTS) {
                int n = (int) Math.min(max, left);
                slotItem[s] = entry.getKey();
                slotAmount[s] = n;
                s++;
                left -= n;
            }
        }
        for (int i = 0; i < ITEM_SLOTS; i++) {
            if (slotItem[i] == null) {
                display.setItem(i, ItemStack.EMPTY);
            } else {
                display.setItem(i, new ItemStack(ItemUtil.item(slotItem[i]), slotAmount[i]));
            }
        }

        for (int i = ITEM_SLOTS; i < size; i++) {
            display.setItem(i, SmartItems.pane());
        }
        display.setItem(SLOT_BACK, SmartItems.icon(Items.ARROW,
                SmartItems.title("Back to Main Menu", ChatFormatting.YELLOW), List.of()));

        List<Component> sortLore = new ArrayList<>();
        sortLore.add(SmartItems.text("Merges partial stacks and", ChatFormatting.GRAY));
        sortLore.add(SmartItems.text("sorts items alphabetically", ChatFormatting.GRAY));
        display.setItem(SLOT_SORT, SmartItems.icon(Items.HOPPER,
                SmartItems.title("Sort & Merge Storage", ChatFormatting.AQUA), sortLore));

        List<Component> collectLore = new ArrayList<>();
        collectLore.add(SmartItems.line("Stored items", String.valueOf(data.totalItems())));
        collectLore.add(SmartItems.line("Slots used", data.usedSlots() + "/" + ITEM_SLOTS));
        collectLore.add(SmartItems.text("Moves everything that fits", ChatFormatting.GRAY));
        collectLore.add(SmartItems.text("into your inventory", ChatFormatting.GRAY));
        display.setItem(SLOT_COLLECT, SmartItems.icon(Items.CHEST_MINECART,
                SmartItems.title("Collect All Items", ChatFormatting.GREEN), collectLore));
    }

    @Override
    protected void onContainerClick(int slot, int button, ContainerInput type, ServerPlayer player) {
        if (type != ContainerInput.PICKUP && type != ContainerInput.QUICK_MOVE) {
            return;
        }
        if (slot < ITEM_SLOTS) {
            clickItemSlot(slot, button, type, player);
            return;
        }
        switch (slot) {
            case SLOT_BACK -> later(() -> openMain(player, level, pos, data));
            case SLOT_SORT -> {
                data.sort();
                markDirty();
                level.playSound(null, player.blockPosition(), SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.6F, 1.2F);
                player.sendSystemMessage(SmartItems.text("Storage sorted and merged.", ChatFormatting.GREEN), true);
            }
            case SLOT_COLLECT -> collectAll(player);
            default -> {
            }
        }
    }

    private void clickItemSlot(int slot, int button, ContainerInput type, ServerPlayer player) {
        ItemStack carried = getCarried();

        // Something on the cursor: try to deposit it (only drops of this mob type are accepted).
        if (!carried.isEmpty()) {
            if (type == ContainerInput.PICKUP) {
                int amount = button == 1 ? 1 : carried.getCount();
                depositStack(carried, amount);
            }
            return;
        }

        String id = slotItem[slot];
        if (id == null) {
            return;
        }
        Item item = ItemUtil.item(id);
        if (item == null) {
            return;
        }
        int shown = slotAmount[slot];

        if (type == ContainerInput.QUICK_MOVE) {
            int moved = ItemUtil.insert(player.getInventory(), new ItemStack(item), shown);
            if (moved > 0) {
                data.remove(id, moved);
                markDirty();
            } else {
                player.sendSystemMessage(SmartItems.text("Your inventory is full.", ChatFormatting.RED), true);
            }
        } else {
            int want = button == 1 ? (shown + 1) / 2 : shown;
            long removed = data.remove(id, want);
            if (removed > 0) {
                setCarried(new ItemStack(item, (int) removed));
                markDirty();
            }
        }
    }

    private void collectAll(ServerPlayer player) {
        if (data.items.isEmpty()) {
            player.sendSystemMessage(SmartItems.text("The storage is empty.", ChatFormatting.RED), true);
            return;
        }
        long total = 0;
        for (String id : new ArrayList<>(data.items.keySet())) {
            Item item = ItemUtil.item(id);
            if (item == null) {
                continue;
            }
            long count = data.items.getOrDefault(id, 0L);
            while (count > 0) {
                int chunk = (int) Math.min(count, ItemUtil.maxStack(id));
                int moved = ItemUtil.insert(player.getInventory(), new ItemStack(item), chunk);
                if (moved <= 0) {
                    break;
                }
                data.remove(id, moved);
                count -= moved;
                total += moved;
                if (moved < chunk) {
                    break;
                }
            }
        }
        if (total > 0) {
            markDirty();
            level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.5F, 1.0F);
            player.sendSystemMessage(SmartItems.text("Collected " + total + " items.", ChatFormatting.GREEN), true);
        } else {
            player.sendSystemMessage(SmartItems.text("Your inventory is full.", ChatFormatting.RED), true);
        }
    }

    // ------------------------------------------------------------------ insertion rules

    private boolean accepts(ItemStack stack) {
        if (stack.isEmpty() || !stack.getComponentsPatch().isEmpty()) {
            return false; // only plain items, nothing with enchantments / names / damage
        }
        String id = ItemUtil.idOf(stack.getItem());
        List<SpawnerConfig.Drop> table = SmartSpawnerMod.config().dropTables.get(data.mob.id);
        if (table == null) {
            return false;
        }
        for (SpawnerConfig.Drop d : table) {
            if (d.item.equals(id)) {
                return true;
            }
        }
        return false;
    }

    /** Moves up to {@code amount} of the stack into storage. Returns how many were stored. */
    private int depositStack(ItemStack stack, int amount) {
        if (!accepts(stack)) {
            return 0;
        }
        int want = Math.min(amount, stack.getCount());
        long added = data.add(ItemUtil.idOf(stack.getItem()), want);
        if (added > 0) {
            stack.shrink((int) added);
            markDirty();
        }
        return (int) added;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index >= size && index < slots.size()) {
            Slot slot = slots.get(index);
            ItemStack stack = slot.getItem();
            if (!stack.isEmpty() && depositStack(stack, stack.getCount()) > 0) {
                slot.setChanged();
                refresh();
            }
        }
        return ItemStack.EMPTY; // stops vanilla from repeating the shift-click
    }

    private static void markDirty() {
        SpawnerManager manager = SmartSpawnerMod.manager();
        if (manager != null) {
            manager.markDirty();
        }
    }
}
