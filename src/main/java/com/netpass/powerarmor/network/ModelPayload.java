package com.netpass.powerarmor.network;

import com.netpass.powerarmor.PowerArmor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import io.netty.buffer.ByteBuf;

/** Общая геометрия мира, включая размеры коллизий. */
public record ModelPayload(boolean tall) implements CustomPacketPayload {
    public static final Type<ModelPayload> TYPE = new Type<>(PowerArmor.id("model_type"));
    public static final StreamCodec<ByteBuf, ModelPayload> CODEC =
            ByteBufCodecs.BOOL.map(ModelPayload::new, ModelPayload::tall);

    @Override
    public Type<ModelPayload> type() {
        return TYPE;
    }
}
