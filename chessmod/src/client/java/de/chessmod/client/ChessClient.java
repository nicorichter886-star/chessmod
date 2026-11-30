package de.chessmod.client;

import de.chessmod.net.GameStatePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

public class ChessClient implements ClientModInitializer {
    private static ChessScreen current;

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(GameStatePayload.TYPE, (payload, context) -> {
            Minecraft mc = context.client();
            if (payload.open() || current == null) {
                current = new ChessScreen(payload);
                mc.setScreen(current);
                return;
            }
            current.update(payload);
            if (mc.screen != current && mc.player != null && current.isMyTurn() && !current.isOver()) {
                mc.player.sendSystemMessage(Component.literal("[Schach] Du bist am Zug - /chess open"));
            }
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> current = null);
    }
}
