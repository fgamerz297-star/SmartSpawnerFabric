package com.smartspawner;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 9x3 main menu: 11 = storage, 13 = info, 15 = collect XP. */
public final class MainMenu extends SpawnerMenu {
    public static final int SLOT_STORAGE = 11;
    public static final int SLOT_INFO = 13;
    public static final int SLOT_XP = 15;

    public MainMenu(int containerId, Inventory playerInventory, ServerLevel level, BlockPos pos, SpawnerData data) {
        super(MenuType.GENERIC_9x3, containerId, playerInventory, 3, level, pos, data);
        refresh();
    }

    @Override
    public void refresh() {
        SpawnerConfig cfg = SmartSpawnerMod.config();
        for (int i = 0; i < size; i++) {
            display.setItem(i, SmartItems.pane());
        }

        int used = data.usedSlots();
        List<Component> storageLore = new ArrayList<>();
        storageLore.add(SmartItems.line("Stored items", String.valueOf(data.totalItems())));
        storageLore.add(SmartItems.line("Slots used", used + "/" + SpawnerData.STORAGE_SLOTS));
        storageLore.add(Component.literal(" "));
        storageLore.add(SmartItems.text("Click to open the storage", ChatFormatting.YELLOW));
        display.setItem(SLOT_STORAGE, SmartItems.icon(Items.CHEST,
                SmartItems.title("Open Storage", ChatFormatting.GREEN), storageLore));

        display.setItem(SLOT_INFO, SmartItems.icon(Items.NETHER_STAR,
                SmartItems.title("Spawner Info", ChatFormatting.GOLD), infoLore(cfg, used)));

        List<Component> xpLore = new ArrayList<>();
        xpLore.add(SmartItems.line("Stored XP", String.valueOf(data.xp)));
        xpLore.add(Component.literal(" "));
        xpLore.add(SmartItems.text(data.xp > 0 ? "Click to collect all XP" : "No XP stored yet",
                data.xp > 0 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
        display.setItem(SLOT_XP, SmartItems.icon(Items.EXPERIENCE_BOTTLE,
                SmartItems.title("Collect Stored XP", ChatFormatting.GREEN), xpLore));
    }

    private List<Component> infoLore(SpawnerConfig cfg, int usedSlots) {
        List<Component> lore = new ArrayList<>();
        lore.add(SmartItems.line("Mob Type", data.mob.displayName));
        lore.add(SmartItems.line("Stack Size", data.stack + "/" + cfg.maxStackSize));

        List<SpawnerConfig.Drop> table = cfg.dropTables.get(data.mob.id);
        double expected = 0;
        if (table != null) {
            for (SpawnerConfig.Drop d : table) {
                expected += d.chance * (d.min + d.max) / 2.0;
            }
        }
        expected *= data.stack;
        double seconds = cfg.tickInterval / 20.0;
        lore.add(SmartItems.line("Loot Rate", String.format(Locale.ROOT, "~%.1f items every %.1fs", expected, seconds)));
        lore.add(SmartItems.line("XP Rate", cfg.xpPerCycle.getOrDefault(data.mob.id, 0) * data.stack + " per cycle"));
        int percent = (int) Math.round(usedSlots * 100.0 / SpawnerData.STORAGE_SLOTS);
        lore.add(SmartItems.line("Storage Usage", usedSlots + "/" + SpawnerData.STORAGE_SLOTS + " slots (" + percent + "%)"));

        if (table != null && !table.isEmpty()) {
            lore.add(Component.literal(" "));
            lore.add(SmartItems.text("Drops per mob:", ChatFormatting.GRAY));
            for (SpawnerConfig.Drop d : table) {
                Item item = ItemUtil.item(d.item);
                if (item == null) {
                    continue;
                }
                String chance = d.chance >= 1.0 ? "100%" : String.format(Locale.ROOT, "%.1f%%", d.chance * 100.0);
                String range = d.min == d.max ? String.valueOf(d.min) : d.min + "-" + d.max;
                lore.add(Component.literal(" - ")
                        .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.DARK_GRAY))
                        .append(Component.translatable(item.getDescriptionId())
                                .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.WHITE)))
                        .append(SmartItems.text(" " + range + " (" + chance + ")", ChatFormatting.GRAY)));
            }
        }
        return lore;
    }

    @Override
    protected void onContainerClick(int slot, int button, ClickType type, ServerPlayer player) {
        if (type != ClickType.PICKUP && type != ClickType.QUICK_MOVE) {
            return;
        }
        if (slot == SLOT_STORAGE) {
            later(() -> openStorage(player, level, pos, data));
        } else if (slot == SLOT_XP) {
            collectXp(player);
        }
    }

    private void collectXp(ServerPlayer player) {
        if (data.xp <= 0) {
            player.sendSystemMessage(SmartItems.text("This spawner has no XP stored.", ChatFormatting.RED), true);
            return;
        }
        int give = (int) Math.min(Integer.MAX_VALUE, data.xp);
        data.xp -= give;
        player.giveExperiencePoints(give);
        player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.sendSystemMessage(SmartItems.text("Collected " + give + " XP", ChatFormatting.GREEN), true);
        SpawnerManager manager = SmartSpawnerMod.manager();
        if (manager != null) {
            manager.markDirty();
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
