package com.jordynz.jordyclient;

import com.jordynz.jordyclient.config.JordyConfig;
import com.jordynz.jordyclient.hud.JordyHudOverlay;
import com.jordynz.jordyclient.service.AuctionManager;
import com.jordynz.jordyclient.service.BalanceManager;
import com.jordynz.jordyclient.service.ChatInterceptor;
import com.jordynz.jordyclient.ui.JordyClientScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JordyClientMod implements ClientModInitializer {
    public static final String MOD_ID = "jordyclient";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static final KeyMapping.Category KEY_CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));

    public static KeyMapping openMenuKey;

    @Override
    public void onInitializeClient() {
        LOGGER.info("Initializing JordyClient v2 (Custom Dark UI + All Tabs + Interactive Region Map)...");

        JordyConfig.load();
        BalanceManager.init();
        AuctionManager.init();
        ChatInterceptor.init();

        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.jordyclient.open_menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_RSHIFT,
                KEY_CATEGORY
        ));

        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(MOD_ID, "hud_overlay"),
                JordyHudOverlay::render
        );

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openMenuKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new JordyClientScreen());
                }
            }
            BalanceManager.tick(client);
            AuctionManager.tick(client);
            JordyHudOverlay.tick();
        });
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }

    public static void sendCommand(String command) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.connection != null) {
            String clean = command.startsWith("/") ? command.substring(1) : command;
            mc.player.connection.sendCommand(clean);
        }
    }
}
