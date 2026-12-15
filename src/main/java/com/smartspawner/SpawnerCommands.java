package com.smartspawner;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.io.IOException;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.item.ItemStack;

public final class SpawnerCommands {
    private SpawnerCommands() {
    }

    private static boolean isOp(CommandSourceStack source) {
        return source.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        LiteralCommandNode<CommandSourceStack> root = dispatcher.register(
                Commands.literal("smartspawner")
                        .requires(SpawnerCommands::isOp)
                        .then(Commands.literal("give")
                                .then(Commands.argument("player", EntityArgument.player())
                                        .then(Commands.argument("mob_type", StringArgumentType.word())
                                                .suggests((ctx, builder) ->
                                                        SharedSuggestionProvider.suggest(MobType.ids(), builder))
                                                .executes(ctx -> give(ctx, 1))
                                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 2304))
                                                        .executes(ctx -> give(ctx,
                                                                IntegerArgumentType.getInteger(ctx, "amount")))))))
                        .then(Commands.literal("reload").executes(SpawnerCommands::reload)));

        dispatcher.register(Commands.literal("ss").requires(SpawnerCommands::isOp).redirect(root));
    }

    private static int give(CommandContext<CommandSourceStack> ctx, int amount) throws CommandSyntaxException {
        ServerPlayer target = EntityArgument.getPlayer(ctx, "player");
        String id = StringArgumentType.getString(ctx, "mob_type");
        MobType mob = MobType.byId(id);
        if (mob == null) {
            ctx.getSource().sendFailure(Component.literal("Unknown mob type '" + id + "'. Valid types: "
                    + String.join(", ", MobType.ids())));
            return 0;
        }

        int inserted = ItemUtil.insert(target.getInventory(), SmartItems.create(mob, 1), amount);
        int left = amount - inserted;
        while (left > 0) {
            int n = Math.min(64, left);
            ItemStack drop = SmartItems.create(mob, n);
            target.drop(drop, false);
            left -= n;
        }

        final String message = "Gave " + amount + "x " + mob.displayName + " Spawner to " + target.getName().getString();
        ctx.getSource().sendSuccess(() -> Component.literal(message), true);
        if (target != ctx.getSource().getEntity()) {
            target.sendSystemMessage(SmartItems.text("You received " + amount + "x " + mob.displayName + " Spawner",
                    ChatFormatting.GREEN));
        }
        return amount;
    }

    private static int reload(CommandContext<CommandSourceStack> ctx) {
        try {
            SmartSpawnerMod.reloadConfig();
            ctx.getSource().sendSuccess(() -> Component.literal("SmartSpawner config reloaded."), true);
            return 1;
        } catch (IOException e) {
            ctx.getSource().sendFailure(Component.literal("Reload failed (old config kept): " + e.getMessage()));
            return 0;
        }
    }
}
