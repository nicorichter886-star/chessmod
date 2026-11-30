package de.chessmod.net;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server -> Client: kompletter Spielzustand aus Sicht eines Spielers. */
public record GameStatePayload(
        String whiteName,
        String blackName,
        int myColor,      // 0 = Weiss, 1 = Schwarz
        String fen,
        int status,       // Ordinal von chess.Status
        int lastFrom,
        int lastTo,
        int drawState,    // 0 = nichts, 1 = ich habe Remis angeboten, 2 = Gegner hat angeboten
        List<String> moves,
        boolean open      // true = Brett oeffnen (Start / /chess open)
) implements CustomPacketPayload {

    public static final Type<GameStatePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("chessmod", "game_state"));

    public static final StreamCodec<RegistryFriendlyByteBuf, GameStatePayload> CODEC =
            StreamCodec.of(GameStatePayload::write, GameStatePayload::read);

    private static void write(RegistryFriendlyByteBuf b, GameStatePayload p) {
        b.writeUtf(p.whiteName);
        b.writeUtf(p.blackName);
        b.writeVarInt(p.myColor);
        b.writeUtf(p.fen);
        b.writeVarInt(p.status);
        b.writeVarInt(p.lastFrom + 1);
        b.writeVarInt(p.lastTo + 1);
        b.writeVarInt(p.drawState);
        b.writeVarInt(p.moves.size());
        for (String s : p.moves) b.writeUtf(s);
        b.writeBoolean(p.open);
    }

    private static GameStatePayload read(RegistryFriendlyByteBuf b) {
        String w = b.readUtf();
        String bl = b.readUtf();
        int color = b.readVarInt();
        String fen = b.readUtf();
        int status = b.readVarInt();
        int lf = b.readVarInt() - 1;
        int lt = b.readVarInt() - 1;
        int draw = b.readVarInt();
        int n = b.readVarInt();
        List<String> moves = new ArrayList<>(n);
        for (int i = 0; i < n; i++) moves.add(b.readUtf());
        boolean open = b.readBoolean();
        return new GameStatePayload(w, bl, color, fen, status, lf, lt, draw, moves, open);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
