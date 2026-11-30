package de.chessmod.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client -> Server: Zug oder Aktion (Aufgeben, Remis ...). */
public record ActionPayload(int action, int from, int to, int promo) implements CustomPacketPayload {
    public static final int MOVE = 0, RESIGN = 1, OFFER_DRAW = 2, ACCEPT_DRAW = 3, DECLINE_DRAW = 4;

    public static final Type<ActionPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("chessmod", "action"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ActionPayload> CODEC =
            StreamCodec.of(ActionPayload::write, ActionPayload::read);

    private static void write(RegistryFriendlyByteBuf b, ActionPayload p) {
        b.writeVarInt(p.action);
        b.writeVarInt(p.from);
        b.writeVarInt(p.to);
        b.writeVarInt(p.promo);
    }

    private static ActionPayload read(RegistryFriendlyByteBuf b) {
        return new ActionPayload(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
