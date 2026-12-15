package com.smartspawner;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/** Helpers for SmartSpawner items and for building GUI icons / text. */
public final class SmartItems {
    public static final String TAG = "smartspawner_type";

    private SmartItems() {
    }

    /** Creates SmartSpawner item(s). Equivalent to name "§6§l<Mob> Spawner" with custom_data {"smartspawner_type":"<mob>"}. */
    public static ItemStack create(MobType mob, int count) {
        ItemStack stack = new ItemStack(Items.SPAWNER, count);
        CompoundTag tag = new CompoundTag();
        tag.putString(TAG, mob.id);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, title(mob.displayName + " Spawner", ChatFormatting.GOLD));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                text("Virtual loot spawner", ChatFormatting.GRAY),
                text("Right-click a placed spawner of the same type to stack", ChatFormatting.DARK_GRAY))));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.TRUE);
        return stack;
    }

    /** Returns the mob type of a SmartSpawner item, or null if the stack is not one. */
    public static MobType getType(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.is(Items.SPAWNER)) {
            return null;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        return MobType.byId(data.copyTag().getStringOr(TAG, ""));
    }

    public static Component text(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withItalic(false).withColor(color));
    }

    public static Component title(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(s -> s.withItalic(false).withBold(true).withColor(color));
    }

    public static Component line(String label, String value) {
        return Component.literal(label + ": ")
                .withStyle(s -> s.withItalic(false).withColor(ChatFormatting.GRAY))
                .append(Component.literal(value).withStyle(s -> s.withItalic(false).withColor(ChatFormatting.WHITE)));
    }

    public static ItemStack icon(Item item, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponents.CUSTOM_NAME, name);
        if (lore != null && !lore.isEmpty()) {
            stack.set(DataComponents.LORE, new ItemLore(lore));
        }
        return stack;
    }

    public static ItemStack pane() {
        ItemStack stack = new ItemStack(Items.GRAY_STAINED_GLASS_PANE);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(" "));
        return stack;
    }
}
