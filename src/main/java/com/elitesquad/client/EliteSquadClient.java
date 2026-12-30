package com.elitesquad.client;

import com.elitesquad.EliteSquad;
import com.elitesquad.net.Packets;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class EliteSquadClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        EntityRendererRegistry.register(EliteSquad.COMPANION, CompanionRenderer::new);

        KeyBinding.Category category = KeyBinding.Category.create(EliteSquad.id("main"));
        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.elitesquad.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_G, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) {
                if (client.player != null && client.currentScreen == null) {
                    ClientPlayNetworking.send(new Packets.RequestMenu(0));
                }
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(Packets.SummonMenu.ID, (payload, context) ->
                context.client().setScreen(new SummonScreen(payload.count())));
        ClientPlayNetworking.registerGlobalReceiver(Packets.OrdersMenu.ID, (payload, context) ->
                context.client().setScreen(new OrdersScreen(payload)));
    }
}
