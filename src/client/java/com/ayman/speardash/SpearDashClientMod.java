package com.ayman.speardash;

import com.mojang.brigadier.arguments.BoolArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v2.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SpearDashClientMod implements ClientModInitializer {
    public static final String MOD_ID = "spear_dash_mod";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static boolean enabled = true;
    private static KeyMapping toggleKey;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.spear_dash_mod.toggle",
                GLFW.GLFW_KEY_UNKNOWN,
                KeyMapping.Category.MISC
        ));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("speardash")
                        .then(ClientCommandManager.argument("enabled", BoolArgumentType.bool())
                                .executes(ctx -> {
                                    enabled = BoolArgumentType.getBool(ctx, "enabled");
                                    ctx.getSource().sendFeedback(
                                            Component.literal("spear_dash_mod enabled=" + enabled)
                                    );
                                    return 1;
                                }))
                        .executes(ctx -> {
                            enabled = !enabled;
                            ctx.getSource().sendFeedback(
                                    Component.literal("spear_dash_mod enabled=" + enabled)
                            );
                            return 1;
                        }))
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.consumeClick()) {
                enabled = !enabled;
                if (client.player != null) {
                    client.player.displayClientMessage(
                            Component.literal("spear_dash_mod enabled=" + enabled),
                            true
                    );
                }
            }
        });

        LOGGER.info("Spear Dash Mod initialized on client.");
    }
}
