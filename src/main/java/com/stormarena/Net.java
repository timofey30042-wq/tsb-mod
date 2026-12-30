package com.stormarena;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public final class Net {
    public static final int M1 = 0, M1_UP = 1, DASH_F = 2, DASH_B = 3, DASH_L = 4, DASH_R = 5,
            SKILL1 = 6, SKILL2 = 7, SKILL3 = 8, SKILL4 = 9, AWAKEN = 10, BLOCK_ON = 11, BLOCK_OFF = 12;

    public record Action(int id) implements CustomPayload {
        public static final CustomPayload.Id<Action> ID = new CustomPayload.Id<>(Identifier.of("stormarena", "action"));
        public static final PacketCodec<RegistryByteBuf, Action> CODEC =
                PacketCodec.of((v, buf) -> buf.writeVarInt(v.id()), buf -> new Action(buf.readVarInt()));
        @Override public CustomPayload.Id<Action> getId() { return ID; }
    }

    public record State(int meter, int awaken, int cd1, int cd2, int cd3, int cd4, int dash, int combo)
            implements CustomPayload {
        public static final CustomPayload.Id<State> ID = new CustomPayload.Id<>(Identifier.of("stormarena", "state"));
        public static final PacketCodec<RegistryByteBuf, State> CODEC = PacketCodec.of((v, b) -> {
            b.writeVarInt(v.meter); b.writeVarInt(v.awaken); b.writeVarInt(v.cd1); b.writeVarInt(v.cd2);
            b.writeVarInt(v.cd3); b.writeVarInt(v.cd4); b.writeVarInt(v.dash); b.writeVarInt(v.combo);
        }, b -> new State(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
                b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public CustomPayload.Id<State> getId() { return ID; }
    }
}
