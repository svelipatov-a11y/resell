package ru.perekup;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;

/** Два пакета: сервер шлёт готовый экран, клиент шлёт нажатие кнопки. */
public final class Net {
    public static final int MAX_JSON = 262_144;

    public record StateS2C(String json) implements CustomPayload {
        public static final Id<StateS2C> ID = new Id<>(ModContent.id("state"));
        static final PacketCodec<RegistryByteBuf, StateS2C> CODEC =
                PacketCodec.tuple(PacketCodecs.string(MAX_JSON), StateS2C::json, StateS2C::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    public record ActionC2S(String action, long id, long value) implements CustomPayload {
        public static final Id<ActionC2S> ID = new Id<>(ModContent.id("action"));
        static final PacketCodec<RegistryByteBuf, ActionC2S> CODEC = PacketCodec.tuple(
                PacketCodecs.string(32), ActionC2S::action,
                PacketCodecs.VAR_LONG, ActionC2S::id,
                PacketCodecs.VAR_LONG, ActionC2S::value,
                ActionC2S::new);
        @Override public Id<? extends CustomPayload> getId() { return ID; }
    }

    private Net() {}

    static void register() {
        PayloadTypeRegistry.playS2C().register(StateS2C.ID, StateS2C.CODEC);
        PayloadTypeRegistry.playC2S().register(ActionC2S.ID, ActionC2S.CODEC);
    }
}
