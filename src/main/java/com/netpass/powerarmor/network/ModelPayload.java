package com.netpass.powerarmor.network;

import com.netpass.powerarmor.PowerArmor;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import io.netty.buffer.ByteBuf;

/** Общая геометрия мира, включая размеры коллизий. */
public record ModelPayload(boolean tall, int basic, int advanced, int elite, int fusion) implements CustomPacketPayload {
    public static final Type<ModelPayload> TYPE = new Type<>(PowerArmor.id("model_type"));
    public static final StreamCodec<ByteBuf, ModelPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.BOOL, ModelPayload::tall,
                    ByteBufCodecs.VAR_INT, ModelPayload::basic, ByteBufCodecs.VAR_INT, ModelPayload::advanced,
                    ByteBufCodecs.VAR_INT, ModelPayload::elite, ByteBufCodecs.VAR_INT, ModelPayload::fusion, ModelPayload::new);

    public void apply() {
        com.netpass.powerarmor.suit.ModelStyle.setTall(tall);
        com.netpass.powerarmor.suit.Battery.configure(basic, advanced, elite, fusion);
    }

    @Override
    public Type<ModelPayload> type() {
        return TYPE;
    }
}
