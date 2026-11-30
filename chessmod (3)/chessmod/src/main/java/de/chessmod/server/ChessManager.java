package de.chessmod.server;

import de.chessmod.chess.ChessGame;
import de.chessmod.net.ActionPayload;
import de.chessmod.net.GameStatePayload;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** Verwaltet Einladungen und laufende Partien (nur Server). */
public final class ChessManager {
    private record Invite(UUID from, long expiresAt) {}

    private static final long INVITE_MS = 60_000L;
    private static final Map<UUID, Invite> INVITES = new HashMap<>();   // Ziel -> Einladung
    private static final Map<UUID, ChessGame> GAMES = new HashMap<>();  // beide Spieler -> Partie
    private static final Random RANDOM = new Random();
    private static MinecraftServer server;

    private ChessManager() {}

    public static void setServer(MinecraftServer s) {
        server = s;
    }

    public static void reset() {
        INVITES.clear();
        GAMES.clear();
        server = null;
    }

    private static void msg(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal("[Schach] ").withStyle(ChatFormatting.GOLD).append(Component.literal(text)));
    }

    private static String name(ServerPlayer p) {
        return p.getName().getString();
    }

    private static ServerPlayer online(UUID id) {
        return server == null ? null : server.getPlayerList().getPlayer(id);
    }

    // ------------------------------------------------------------------ Einladungen

    public static void invite(ServerPlayer from, ServerPlayer to) {
        if (from.getUUID().equals(to.getUUID())) {
            msg(from, "Du kannst nicht gegen dich selbst spielen.");
            return;
        }
        endSolo(from);
        if (GAMES.containsKey(from.getUUID())) {
            msg(from, "Du bist bereits in einer Partie. (/chess open zeigt das Brett, /chess stop beendet sie)");
            return;
        }
        ChessGame theirs = GAMES.get(to.getUUID());
        if (theirs != null && !theirs.solo) {
            msg(from, name(to) + " spielt gerade eine andere Partie.");
            return;
        }
        if (!ServerPlayNetworking.canSend(to, GameStatePayload.TYPE)) {
            msg(from, name(to) + " hat die Schach-Mod nicht installiert.");
            return;
        }
        INVITES.put(to.getUUID(), new Invite(from.getUUID(), System.currentTimeMillis() + INVITE_MS));
        msg(from, "Einladung an " + name(to) + " gesendet (gueltig 60 Sekunden).");

        MutableComponent accept = Component.literal("[Annehmen]")
                .withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent.RunCommand("chess accept")));
        MutableComponent deny = Component.literal("[Ablehnen]")
                .withStyle(s -> s.withColor(ChatFormatting.RED).withClickEvent(new ClickEvent.RunCommand("chess deny")));
        to.sendSystemMessage(Component.literal("[Schach] ").withStyle(ChatFormatting.GOLD)
                .append(Component.literal(name(from) + " fordert dich zu einer Schachpartie heraus! "))
                .append(accept).append(Component.literal(" ")).append(deny)
                .append(Component.literal("  (/chess accept oder /chess deny)")));
    }

    public static void accept(ServerPlayer target) {
        Invite inv = INVITES.remove(target.getUUID());
        if (inv == null || inv.expiresAt() < System.currentTimeMillis()) {
            msg(target, "Du hast keine offene Einladung.");
            return;
        }
        ServerPlayer from = online(inv.from());
        if (from == null) {
            msg(target, "Der Einladende ist nicht mehr online.");
            return;
        }
        endSolo(from);
        endSolo(target);
        if (GAMES.containsKey(from.getUUID()) || GAMES.containsKey(target.getUUID())) {
            msg(target, "Einer von euch spielt bereits eine Partie.");
            return;
        }
        boolean inviterWhite = RANDOM.nextBoolean();
        ServerPlayer w = inviterWhite ? from : target;
        ServerPlayer b = inviterWhite ? target : from;
        ChessGame game = new ChessGame(w.getUUID(), name(w), b.getUUID(), name(b));
        GAMES.put(w.getUUID(), game);
        GAMES.put(b.getUUID(), game);
        msg(w, "Partie gestartet! Du spielst Weiss gegen " + name(b) + ".");
        msg(b, "Partie gestartet! Du spielst Schwarz gegen " + name(w) + ".");
        broadcast(game, true);
    }

    public static void solo(ServerPlayer p) {
        if (GAMES.containsKey(p.getUUID())) {
            msg(p, "Du bist bereits in einer Partie. (/chess open zeigt das Brett)");
            return;
        }
        ChessGame game = new ChessGame(p.getUUID(), "Wei\u00df", p.getUUID(), "Schwarz");
        GAMES.put(p.getUUID(), game);
        msg(p, "Solo-Partie gestartet - du steuerst beide Farben.");
        broadcast(game, true);
    }

    private static void endSolo(ServerPlayer p) {
        ChessGame g = GAMES.get(p.getUUID());
        if (g != null && g.solo) {
            GAMES.remove(p.getUUID());
            msg(p, "Deine Solo-Partie wurde beendet.");
        }
    }

    /** /chess stop: eigene Partie beenden (Solo: einfach schliessen, sonst Aufgeben). */
    public static void stop(ServerPlayer p) {
        ChessGame g = GAMES.get(p.getUUID());
        if (g == null) {
            msg(p, "Du spielst gerade keine Partie.");
            return;
        }
        if (g.solo) {
            GAMES.remove(p.getUUID());
            msg(p, "Solo-Partie beendet.");
        } else {
            g.resign(p.getUUID());
            broadcast(g, false);
        }
    }

    public static void deny(ServerPlayer target) {
        Invite inv = INVITES.remove(target.getUUID());
        if (inv == null) {
            msg(target, "Du hast keine offene Einladung.");
            return;
        }
        msg(target, "Einladung abgelehnt.");
        ServerPlayer from = online(inv.from());
        if (from != null) msg(from, name(target) + " hat deine Einladung abgelehnt.");
    }

    public static void cancel(ServerPlayer from) {
        boolean removed = INVITES.values().removeIf(i -> i.from().equals(from.getUUID()));
        msg(from, removed ? "Einladung zurueckgezogen." : "Du hast keine offene Einladung verschickt.");
    }

    // ------------------------------------------------------------------ Partie

    public static void open(ServerPlayer p) {
        ChessGame g = GAMES.get(p.getUUID());
        if (g == null) {
            msg(p, "Du spielst gerade keine Partie. Starte eine mit /chess <Spieler>.");
            return;
        }
        sendState(g, p, true);
    }

    public static void resign(ServerPlayer p) {
        ChessGame g = GAMES.get(p.getUUID());
        if (g == null) {
            msg(p, "Du spielst gerade keine Partie.");
            return;
        }
        g.resign(p.getUUID());
        broadcast(g, false);
    }

    public static void handleAction(ServerPlayer p, ActionPayload a) {
        ChessGame g = GAMES.get(p.getUUID());
        if (g == null) return;
        UUID id = p.getUUID();
        switch (a.action()) {
            case ActionPayload.MOVE -> {
                if (g.move(id, a.from(), a.to(), a.promo())) broadcast(g, false);
                else sendState(g, p, false); // Client neu synchronisieren
            }
            case ActionPayload.RESIGN -> {
                g.resign(id);
                broadcast(g, false);
            }
            case ActionPayload.OFFER_DRAW -> {
                if (g.offerDraw(id)) {
                    ServerPlayer opp = online(g.opponentOf(id));
                    if (opp != null && !g.status.over()) msg(opp, name(p) + " bietet Remis an. (/chess open)");
                    broadcast(g, false);
                }
            }
            case ActionPayload.ACCEPT_DRAW -> {
                if (g.acceptDraw(id)) broadcast(g, false);
            }
            case ActionPayload.DECLINE_DRAW -> {
                if (g.declineDraw(id)) {
                    ServerPlayer opp = online(g.opponentOf(id));
                    if (opp != null) msg(opp, name(p) + " lehnt das Remis-Angebot ab.");
                    broadcast(g, false);
                }
            }
            default -> { }
        }
    }

    public static void onDisconnect(ServerPlayer p) {
        INVITES.remove(p.getUUID());
        INVITES.values().removeIf(i -> i.from().equals(p.getUUID()));
        ChessGame g = GAMES.get(p.getUUID());
        if (g != null && !g.status.over()) {
            g.resign(p.getUUID());
            broadcast(g, false);
        }
        GAMES.remove(p.getUUID());
    }

    // ------------------------------------------------------------------ Senden

    private static GameStatePayload payloadFor(ChessGame g, UUID viewer, boolean open) {
        int color = g.solo ? 2 : (viewer.equals(g.white) ? 0 : 1); // 2 = beide Farben
        int draw = g.drawOfferedBy == null ? 0 : (g.drawOfferedBy.equals(viewer) ? 1 : 2);
        return new GameStatePayload(g.whiteName, g.blackName, color, g.position.toFen(), g.status.ordinal(),
                g.lastFrom, g.lastTo, draw, List.copyOf(g.sanMoves), open);
    }

    private static UUID[] players(ChessGame g) {
        return g.solo ? new UUID[] {g.white} : new UUID[] {g.white, g.black};
    }

    private static void sendState(ChessGame g, ServerPlayer p, boolean open) {
        ServerPlayNetworking.send(p, payloadFor(g, p.getUUID(), open));
    }

    private static void broadcast(ChessGame g, boolean open) {
        for (UUID id : players(g)) {
            ServerPlayer sp = online(id);
            if (sp != null) sendState(g, sp, open);
        }
        if (g.status.over()) {
            String text = g.status.text(g.whiteName, g.blackName);
            for (UUID id : players(g)) {
                ServerPlayer sp = online(id);
                if (sp != null) msg(sp, "Partie beendet: " + text);
                GAMES.remove(id);
            }
        }
    }
}
