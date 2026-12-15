package com.smartspawner;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Base class of both GUIs. They use the vanilla chest menu types (9x3 / 9x6) so any vanilla or Bedrock client can
 * display them. All clicks on the chest part are handled here, the items shown are only a view of {@link SpawnerData}.
 */
public abstract class SpawnerMenu extends AbstractContainerMenu {
    protected final int rows;
    protected final int size;
    protected final ServerLevel level;
    protected final String dim;
    protected final BlockPos pos;
    protected final SpawnerData data;
    protected final SimpleContainer display;

    protected SpawnerMenu(MenuType<?> type, int containerId, Inventory playerInventory, int rows,
                          ServerLevel level, BlockPos pos, SpawnerData data) {
        super(type, containerId);
        this.rows = rows;
        this.size = rows * 9;
        this.level = level;
        this.dim = SpawnerManager.dimKey(level);
        this.pos = pos.immutable();
        this.data = data;
        this.display = new SimpleContainer(size);

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new DisplaySlot(display, c + r * 9, 8 + c * 18, 18 + r * 18));
            }
        }
        int offset = (rows - 4) * 18;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 9; c++) {
                addSlot(new Slot(playerInventory, c + r * 9 + 9, 8 + c * 18, 103 + r * 18 + offset));
            }
        }
        for (int c = 0; c < 9; c++) {
            addSlot(new Slot(playerInventory, c, 8 + c * 18, 161 + offset));
        }
    }

    /** Rebuilds the displayed icons from the spawner state. */
    public abstract void refresh();

    protected abstract void onContainerClick(int slot, int button, ContainerInput type, ServerPlayer player);

    @Override
    public void clicked(int slotId, int button, ContainerInput type, Player player) {
        if (slotId >= 0 && slotId < size) {
            if (type != ContainerInput.QUICK_CRAFT && player instanceof ServerPlayer serverPlayer) {
                onContainerClick(slotId, button, type, serverPlayer);
                refresh();
                sendAllDataToRemote();
            }
            return;
        }
        super.clicked(slotId, button, type, player);
    }

    @Override
    public boolean stillValid(Player player) {
        SpawnerManager manager = SmartSpawnerMod.manager();
        return manager != null
                && manager.isLive(dim, pos.asLong(), data)
                && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }

    // ------------------------------------------------------------------ opening

    public static void openMain(ServerPlayer player, ServerLevel level, BlockPos pos, SpawnerData data) {
        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new MainMenu(id, inv, level, pos, data),
                Component.literal(data.mob.displayName + " Spawner")));
    }

    public static void openStorage(ServerPlayer player, ServerLevel level, BlockPos pos, SpawnerData data) {
        player.openMenu(new SimpleMenuProvider(
                (id, inv, p) -> new StorageMenu(id, inv, level, pos, data),
                Component.literal(data.mob.displayName + " Spawner - Storage")));
    }

    /** Opening another menu from inside a click handler is deferred to the end of the click. */
    protected static void later(Runnable runnable) {
        MinecraftServer server = SmartSpawnerMod.server();
        if (server != null) {
            server.execute(runnable);
        }
    }

    // ------------------------------------------------------------------ slots

    /** Slot that shows an icon but can never be filled or emptied through vanilla click logic. */
    private static final class DisplaySlot extends Slot {
        DisplaySlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }
    }
}
