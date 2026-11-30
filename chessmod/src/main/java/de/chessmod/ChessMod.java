package de.chessmod;

import de.chessmod.net.ActionPayload;
import de.chessmod.net.GameStatePayload;
import de.chessmod.server.ChessCommands;
import de.chessmod.server.ChessManager;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

public class ChessMod implements ModInitializer {
    public static final String MOD_ID = "chessmod";

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.clientboundPlay().register(GameStatePayload.TYPE, GameStatePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ActionPayload.TYPE, ActionPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(ActionPayload.TYPE,
                (payload, context) -> ChessManager.handleAction(context.player(), payload));

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                ChessCommands.register(dispatcher));

        ServerLifecycleEvents.SERVER_STARTED.register(ChessManager::setServer);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> ChessManager.reset());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> ChessManager.onDisconnect(handler.getPlayer()));
    }
}
