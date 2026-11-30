package de.chessmod.server;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;

public final class ChessCommands {
    private ChessCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        d.register(Commands.literal("chess")
                .then(Commands.literal("accept").executes(c -> {
                    ChessManager.accept(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("solo").executes(c -> {
                    ChessManager.solo(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("stop").executes(c -> {
                    ChessManager.stop(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("deny").executes(c -> {
                    ChessManager.deny(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("decline").executes(c -> {
                    ChessManager.deny(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("cancel").executes(c -> {
                    ChessManager.cancel(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("resign").executes(c -> {
                    ChessManager.resign(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.literal("open").executes(c -> {
                    ChessManager.open(c.getSource().getPlayerOrException());
                    return 1;
                }))
                .then(Commands.argument("player", EntityArgument.player()).executes(c -> {
                    ChessManager.invite(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player"));
                    return 1;
                })));
    }
}
