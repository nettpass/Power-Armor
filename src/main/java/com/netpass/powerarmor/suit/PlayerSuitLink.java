package com.netpass.powerarmor.suit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import java.util.Optional;
import java.util.UUID;

/**
 * Вложение игрока: ссылка на костюм, внутри которого он сейчас находится.
 *
 * <p>Хранится на сервере и синхронизируется на клиент: клиенту достаточно
 * знать, что игрок «в броне», чтобы подменить модель и отрисовать HUD.
 *
 * @param suit   UUID сущности костюма (или предмета), внутри которого игрок
 * @param energy текущий заряд для HUD, чтобы не искать сущность каждый кадр
 */
public record PlayerSuitLink(Optional<UUID> suit, int energy, int capacity, SuitSeries series) {

    /** Игрок без брони. */
    public static final PlayerSuitLink NONE = new PlayerSuitLink(Optional.empty(), 0, 0, SuitSeries.T60);

    public static final Codec<PlayerSuitLink> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.optionalFieldOf("suit").forGetter(PlayerSuitLink::suit),
            Codec.INT.optionalFieldOf("energy", 0).forGetter(PlayerSuitLink::energy),
            Codec.INT.optionalFieldOf("capacity", 0).forGetter(PlayerSuitLink::capacity),
            Codec.STRING.optionalFieldOf("series").forGetter(link -> Optional.of(link.series.id)),
            Codec.BOOL.optionalFieldOf("t45", false).forGetter(link -> false)
    ).apply(instance, (id, energy, capacity, series, legacyT45) -> new PlayerSuitLink(id, energy, capacity,
            series.map(SuitSeries::parse).orElse(legacyT45 ? SuitSeries.T45 : SuitSeries.T60))));

    public static final StreamCodec<ByteBuf, PlayerSuitLink> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), PlayerSuitLink::suit,
            ByteBufCodecs.VAR_INT, PlayerSuitLink::energy,
            ByteBufCodecs.VAR_INT, PlayerSuitLink::capacity,
            ByteBufCodecs.STRING_UTF8.map(SuitSeries::parse, series -> series.id), PlayerSuitLink::series,
            PlayerSuitLink::new);

    /** Игрок в броне. */
    public static PlayerSuitLink of(UUID suitId, int energy, int capacity, SuitSeries series) {
        return new PlayerSuitLink(Optional.of(suitId), energy, capacity, series);
    }

    /** {@return true, если игрок находится в костюме} */
    public boolean riding() {
        return suit.isPresent();
    }

    /** Доля заряда 0..1. */
    public float fraction() {
        if (capacity <= 0) {
            return 0.0F;
        }
        return Math.max(0.0F, Math.min(1.0F, (float) energy / capacity));
    }

    /** Обновляет только показания заряда, сохраняя ссылку на костюм. */
    public PlayerSuitLink withReadings(int energy, int capacity) {
        return new PlayerSuitLink(suit, energy, capacity, series);
    }
}
