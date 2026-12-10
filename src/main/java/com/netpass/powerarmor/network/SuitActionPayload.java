package com.netpass.powerarmor.network;

import com.netpass.powerarmor.PowerArmor;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Пакет «нажать кнопку костюма».
 *
 * <p>Клиент не может сам пересадить игрока в сущность — это делается на
 * сервере. Пакет передаёт только намерение, а сервер проверяет расстояние,
 * занятость и права, поэтому подделка пакета ничего не ломает.
 *
 * @param action 1 — войти или выйти, 2 — открыть меню костюма
 */
public record SuitActionPayload(int action) implements CustomPacketPayload {

    /** Войти/выйти. */
    public static final int TOGGLE = 1;
    /** Открыть меню. */
    public static final int OPEN_MENU = 2;

    public static final CustomPacketPayload.Type<SuitActionPayload> TYPE =
            new CustomPacketPayload.Type<>(PowerArmor.id("suit_action"));

    public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.FriendlyByteBuf,
            SuitActionPayload> STREAM_CODEC = net.minecraft.network.codec.StreamCodec.of(
            (buf, payload) -> buf.writeVarInt(payload.action()),
            buf -> new SuitActionPayload(buf.readVarInt()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
