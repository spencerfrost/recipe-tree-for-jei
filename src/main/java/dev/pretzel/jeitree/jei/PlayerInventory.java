package dev.pretzel.jeitree.jei;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The player's items, by tree stack uid, for craft mode and auto-resolve. */
public final class PlayerInventory {
    private PlayerInventory() {}

    /** Main inventory, hotbar and offhand (not armour) as {@code uid -> count}. Empty without a player. */
    public static Map<String, Long> snapshot(JeiStacks stacks) {
        Map<String, Long> out = new HashMap<>();
        var player = Minecraft.getInstance().player;
        if (player == null || stacks == null) return out;
        Inventory inv = player.getInventory();
        for (List<ItemStack> part : List.of(inv.items, inv.offhand)) {
            for (ItemStack item : part) {
                if (item.isEmpty()) continue;
                try {
                    out.merge(stacks.uid(item), (long) item.getCount(), Long::sum);
                } catch (Throwable ignored) {
                    // A broken modded item shouldn't take craft mode down.
                }
            }
        }
        return out;
    }
}
