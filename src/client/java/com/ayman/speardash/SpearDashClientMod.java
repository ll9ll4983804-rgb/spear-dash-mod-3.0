package com.ayman.speardash;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Spear Dash Mod (client only).
 *
 * When you press the attack button, this mod selects the hotbar slot that holds your spear
 * (the one with the highest Lunge level; any spear if none has Lunge). It ONLY changes the selected
 * hotbar slot. It never attacks for you: the swing/jab is still your own click.
 * When you let go of attack, it returns to the slot you were on (RESTORE_ON_RELEASE).
 *
 * Toggle key: V (change it in Controls, category "Spear Dash"). Starts ON.
 */
public class SpearDashClientMod implements ClientModInitializer {
    public static final String MOD_ID = "spear_dash_mod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Go back to the previous slot when the attack button is released. */
    private static final boolean RESTORE_ON_RELEASE = true;

    public static volatile boolean enabled = true;

    private static KeyMapping toggleKey;
    private static int previousSlot = -1;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "category"));
        toggleKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.spear_dash_mod.toggle", 86, category)); // V
        // START tick: runs before the game handles the attack click of this tick, so the spear is
        // already in your hand when the click is processed.
        ClientTickEvents.START_CLIENT_TICK.register(SpearDashClientMod::tick);
        LOGGER.info("Spear Dash Mod initialized on client.");
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.gameMode == null) {
            previousSlot = -1;
            return;
        }

        while (toggleKey.consumeClick()) {
            enabled = !enabled;
            player.sendSystemMessage(Component.literal("Spear Dash: " + (enabled ? "ON" : "OFF")));
            if (!enabled) {
                restore(player);
            }
        }
        if (!enabled || screenOpen(mc)) {
            return;
        }

        boolean attackDown = mc.options.keyAttack.isDown();
        Inventory inv = player.getInventory();

        if (attackDown) {
            int current = getSelected(inv);
            if (isLungeSpear(inv.getItem(current))) {
                return; // already holding the right item
            }
            int best = findBestSpearSlot(inv);
            if (best >= 0 && best != current) {
                if (previousSlot < 0) {
                    previousSlot = current;
                }
                setSelected(inv, best);
            }
        } else {
            if (RESTORE_ON_RELEASE) {
                restore(player);
            } else {
                previousSlot = -1;
            }
        }
    }

    private static void restore(LocalPlayer player) {
        if (previousSlot >= 0) {
            setSelected(player.getInventory(), previousSlot);
            previousSlot = -1;
        }
    }

    /** Hotbar slot (0-8) of the best spear, or -1. Highest Lunge level wins. */
    private static int findBestSpearSlot(Inventory inv) {
        int bestSlot = -1;
        int bestLevel = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = inv.getItem(i);
            if (!isSpear(stack)) {
                continue;
            }
            int level = lungeLevel(stack);
            if (level > bestLevel) {
                bestLevel = level;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private static boolean isSpear(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        // Item id path looks like "iron_spear".
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath().endsWith("_spear");
    }

    private static boolean isLungeSpear(ItemStack stack) {
        return isSpear(stack) && lungeLevel(stack) > 0;
    }

    private static int lungeLevel(ItemStack stack) {
        ItemEnchantments ench = stack.get(DataComponents.ENCHANTMENTS);
        if (ench == null) {
            return 0;
        }
        for (Holder<Enchantment> holder : ench.keySet()) {
            if (holder.getRegisteredName().endsWith(":lunge")) {
                return ench.getLevel(holder);
            }
        }
        return 0;
    }

    // ---- selected hotbar slot, looked up by name so a rename between versions does not break the build ----

    private static Method setSlotMethod;
    private static Method getSlotMethod;
    private static Field slotField;
    private static boolean slotLookupDone = false;

    private static void lookupSlotAccess() {
        if (slotLookupDone) {
            return;
        }
        slotLookupDone = true;
        try {
            setSlotMethod = Inventory.class.getMethod("setSelectedSlot", int.class);
            getSlotMethod = Inventory.class.getMethod("getSelectedSlot");
            return;
        } catch (ReflectiveOperationException ignored) {
            setSlotMethod = null;
            getSlotMethod = null;
        }
        try {
            slotField = Inventory.class.getField("selected");
        } catch (ReflectiveOperationException e) {
            LOGGER.error("Could not find the selected-slot accessor; Spear Dash cannot switch slots", e);
        }
    }

    private static int getSelected(Inventory inv) {
        lookupSlotAccess();
        try {
            if (getSlotMethod != null) {
                return (Integer) getSlotMethod.invoke(inv);
            }
            if (slotField != null) {
                return slotField.getInt(inv);
            }
        } catch (ReflectiveOperationException ignored) {
        }
        return 0;
    }

    private static void setSelected(Inventory inv, int slot) {
        lookupSlotAccess();
        try {
            if (setSlotMethod != null) {
                setSlotMethod.invoke(inv, slot);
            } else if (slotField != null) {
                slotField.setInt(inv, slot);
            }
        } catch (ReflectiveOperationException e) {
            LOGGER.error("Could not change the selected slot", e);
        }
    }

    // ---- is a screen open? (looked up by name, works on both layouts) ----

    private static Method guiScreenMethod;
    private static boolean screenLookupDone = false;

    private static boolean screenOpen(Minecraft mc) {
        try {
            if (guiScreenMethod == null && !screenLookupDone) {
                screenLookupDone = true;
                try {
                    Object gui = mc.getClass().getField("gui").get(mc);
                    guiScreenMethod = gui.getClass().getMethod("screen");
                } catch (ReflectiveOperationException ignored) {
                    guiScreenMethod = null;
                }
            }
            if (guiScreenMethod != null) {
                Object gui = mc.getClass().getField("gui").get(mc);
                return guiScreenMethod.invoke(gui) != null;
            }
            return mc.getClass().getField("screen").get(mc) != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }
}
