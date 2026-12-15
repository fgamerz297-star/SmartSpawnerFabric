package com.smartspawner;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Right-click handling (open GUI / stack / place) and Silk Touch breaking. */
public final class SpawnerEvents {
    private SpawnerEvents() {
    }

    public static void register() {
        UseBlockCallback.EVENT.register(SpawnerEvents::onUseBlock);
        PlayerBlockBreakEvents.BEFORE.register(SpawnerEvents::onBreak);
    }

    // ------------------------------------------------------------------ use

    private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
        if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.PASS;
        }
        if (player.isSpectator()) {
            return InteractionResult.PASS;
        }
        SpawnerManager manager = SmartSpawnerMod.manager();
        if (manager == null) {
            return InteractionResult.PASS;
        }

        BlockPos pos = hit.getBlockPos();
        ItemStack held = player.getItemInHand(hand);
        MobType heldType = SmartItems.getType(held);
        boolean sneaking = player.isSecondaryUseActive();

        SpawnerData target = serverLevel.getBlockState(pos).is(Blocks.SPAWNER) ? manager.get(serverLevel, pos) : null;

        if (target != null && !(heldType != null && sneaking)) {
            if (heldType != null) {
                return stack(serverPlayer, serverLevel, manager, target, held, heldType);
            }
            if (sneaking && !held.isEmpty()) {
                return InteractionResult.PASS; // let players build against the spawner while sneaking
            }
            SpawnerMenu.openMain(serverPlayer, serverLevel, pos, target);
            return InteractionResult.SUCCESS;
        }

        if (heldType != null) {
            return place(serverPlayer, serverLevel, manager, hand, held, heldType, hit);
        }
        return InteractionResult.PASS;
    }

    private static InteractionResult stack(ServerPlayer player, ServerLevel level, SpawnerManager manager,
                                           SpawnerData target, ItemStack held, MobType heldType) {
        int max = SmartSpawnerMod.config().maxStackSize;
        if (heldType != target.mob) {
            player.sendSystemMessage(SmartItems.text("That spawner is a " + target.mob.displayName
                    + " spawner - you are holding a " + heldType.displayName + " spawner.", ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        if (target.stack >= max) {
            player.sendSystemMessage(SmartItems.text("This spawner is already at the maximum stack (" + max + ").",
                    ChatFormatting.RED), true);
            return InteractionResult.SUCCESS;
        }
        target.stack++;
        if (!player.isCreative()) {
            held.shrink(1);
        }
        manager.markDirty();
        level.playSound(null, player.blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.BLOCKS, 0.8F, 1.2F);
        player.sendSystemMessage(SmartItems.text(target.mob.displayName + " Spawner stack: " + target.stack + "/" + max,
                ChatFormatting.GREEN), true);
        return InteractionResult.SUCCESS;
    }

    private static InteractionResult place(ServerPlayer player, ServerLevel level, SpawnerManager manager,
                                           InteractionHand hand, ItemStack held, MobType type, BlockHitResult hit) {
        BlockState clicked = level.getBlockState(hit.getBlockPos());
        if (!player.isSecondaryUseActive() && clicked.getMenuProvider(level, hit.getBlockPos()) != null) {
            return InteractionResult.PASS; // chests, crafting tables, ... use their own interaction
        }
        if (!player.mayBuild()) {
            return InteractionResult.FAIL;
        }
        BlockPlaceContext context = new BlockPlaceContext(player, hand, held, hit);
        if (!context.canPlace()) {
            return InteractionResult.FAIL;
        }
        BlockPos placePos = context.getClickedPos();
        if (!level.mayInteract(player, placePos)) {
            return InteractionResult.FAIL;
        }
        BlockState spawnerState = Blocks.SPAWNER.defaultBlockState();
        if (!level.isUnobstructed(spawnerState, placePos, CollisionContext.empty())) {
            return InteractionResult.FAIL;
        }
        if (!level.setBlock(placePos, spawnerState, 3)) {
            return InteractionResult.FAIL;
        }

        manager.create(level, placePos, type);
        configureSpawnerBlock(level, placePos, type);

        if (!player.isCreative()) {
            held.shrink(1);
        }
        level.playSound(null, placePos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 1.0F, 0.9F);
        return InteractionResult.SUCCESS;
    }

    /**
     * Makes the vanilla spawner block entity purely cosmetic: it displays the right mob but can never spawn
     * anything (player range 0, spawn count 0) and is never a pig.
     */
    private static void configureSpawnerBlock(ServerLevel level, BlockPos pos, MobType type) {
        MinecraftServer server = SmartSpawnerMod.server();
        if (server == null) {
            return;
        }
        String entity = "minecraft:" + type.id;
        String command = String.format(
                "data merge block %d %d %d {SpawnData:{entity:{id:\"%s\"}},"
                        + "SpawnPotentials:[{weight:1,data:{entity:{id:\"%s\"}}}],"
                        + "RequiredPlayerRange:0s,SpawnCount:0s,MaxNearbyEntities:0s}",
                pos.getX(), pos.getY(), pos.getZ(), entity, entity);
        try {
            CommandSourceStack source = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
            server.getCommands().performPrefixedCommand(source, command);
        } catch (Exception e) {
            SmartSpawnerMod.LOGGER.error("Could not configure spawner block at {}", pos, e);
        }
    }

    // ------------------------------------------------------------------ break

    private static boolean onBreak(Level level, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        if (!(level instanceof ServerLevel serverLevel) || !state.is(Blocks.SPAWNER)) {
            return true;
        }
        SpawnerManager manager = SmartSpawnerMod.manager();
        if (manager == null) {
            return true;
        }
        SpawnerData data = manager.get(serverLevel, pos);
        if (data == null) {
            return true; // not a SmartSpawner: vanilla behaviour
        }

        SpawnerConfig cfg = SmartSpawnerMod.config();
        ItemStack tool = player.getMainHandItem();
        boolean silk = hasSilkTouch(serverLevel, tool);

        if (silk || !cfg.requireSilkTouch) {
            Block.popResource(serverLevel, pos, SmartItems.create(data.mob, data.stack));
        }
        if (cfg.dropStoredContentsOnBreak) {
            for (var entry : data.items.entrySet()) {
                var item = ItemUtil.item(entry.getKey());
                if (item == null) {
                    continue;
                }
                int max = ItemUtil.maxStack(entry.getKey());
                long left = entry.getValue();
                while (left > 0) {
                    int n = (int) Math.min(max, left);
                    Block.popResource(serverLevel, pos, new ItemStack(item, n));
                    left -= n;
                }
            }
            if (data.xp > 0) {
                ExperienceOrb.award(serverLevel, Vec3.atCenterOf(pos), (int) Math.min(Integer.MAX_VALUE, data.xp));
            }
        }

        manager.remove(serverLevel, pos);
        // Remove the block ourselves (no vanilla drops / vanilla spawner XP), then cancel the vanilla break.
        serverLevel.destroyBlock(pos, false, player);
        if (!player.isCreative() && !tool.isEmpty()) {
            tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        }
        return false;
    }

    private static boolean hasSilkTouch(ServerLevel level, ItemStack tool) {
        if (tool.isEmpty()) {
            return false;
        }
        Holder<Enchantment> silk = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.SILK_TOUCH);
        return EnchantmentHelper.getItemEnchantmentLevel(silk, tool) > 0;
    }
}
