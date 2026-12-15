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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 9x3 main spawner GUI: slot 11 = Open Storage, slot 13 = Spawner Info, slot 15 = Collect XP.
 */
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
        for (int i = 0; i < size; i++) {
            display.setItem(i, SmartItems.pane());
        }

        List<Component> storageLore = new ArrayList<>();
        storageLore.add(SmartItems.line("Stored items", String.valueOf(data.totalItems())));
        storageLore.add(SmartItems.line("Slots used", data.usedSlots() + "/" + SpawnerData.STORAGE_SLOTS));
        storageLore.add(SmartItems.text("Click to open storage", ChatFormatting.GRAY));
        display.setItem(SLOT_STORAGE, SmartItems.icon(Items.CHEST,
                SmartItems.title("Open Storage", ChatFormatting.GREEN), storageLore));

        int maxStack = SmartSpawnerMod.config().maxStackSize;
        List<Component> infoLore = new ArrayList<>();
        infoLore.add(SmartItems.line("Mob Type", data.mob.displayName));
        infoLore.add(SmartItems.line("Stack Size", data.stack + "/" + maxStack));
        infoLore.add(SmartItems.line("Efficiency", (data.stack * 100) + "%"));
        display.setItem(SLOT_INFO, SmartItems.icon(Items.SPAWNER,
                SmartItems.title("Spawner Info", ChatFormatting.GOLD), infoLore));

        List<Component> xpLore = new ArrayList<>();
        xpLore.add(SmartItems.line("Stored XP", String.valueOf(data.xp)));
        xpLore.add(SmartItems.text("Click to collect all XP", ChatFormatting.GRAY));
        display.setItem(SLOT_XP, SmartItems.icon(Items.EXPERIENCE_BOTTLE,
                SmartItems.title("Collect Stored XP", ChatFormatting.YELLOW), xpLore));
    }

    @Override
    protected void onContainerClick(int slot, int button, ContainerInput type, ServerPlayer player) {
        if (type != ContainerInput.PICKUP && type != ContainerInput.QUICK_MOVE) {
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
            player.sendSystemMessage(SmartItems.text("No XP stored right now.", ChatFormatting.RED), true);
            return;
        }
        int amount = (int) Math.min(Integer.MAX_VALUE, data.xp);
        data.xp -= amount;
        player.giveExperiencePoints(amount);
        SpawnerManager manager = SmartSpawnerMod.manager();
        if (manager != null) {
            manager.markDirty();
        }
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1.0F, 1.0F);
        player.sendSystemMessage(SmartItems.text("Collected " + amount + " XP!", ChatFormatting.GREEN), true);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }
}
