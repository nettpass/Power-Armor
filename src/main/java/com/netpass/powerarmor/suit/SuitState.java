package com.netpass.powerarmor.suit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Состояние костюма: заряд батареи и прочность.
 *
 * <p>Хранится и в предмете-каркасе (пока костюм в инвентаре), и в сущности,
 * которая стоит в мире. При входе и выходе значения переносятся как есть,
 * поэтому заряд не теряется.
 *
 * <p>Прочность — «запас конструкции» костюма: она тратится при получении
 * серьёзного урона и восстанавливается стальными слитками.
 */
public record SuitState(int energy, int durability, int maxDurability) {

    /** Пустой костюм с полным баком. */
    public static final SuitState EMPTY = new SuitState(0, 1000, 1000);

    public static final Codec<SuitState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("energy", 0).forGetter(SuitState::energy),
            Codec.INT.optionalFieldOf("durability", 1000).forGetter(SuitState::durability),
            Codec.INT.optionalFieldOf("max_durability", 1000).forGetter(SuitState::maxDurability)
    ).apply(instance, SuitState::new));

    public static final StreamCodec<ByteBuf, SuitState> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SuitState::energy,
            ByteBufCodecs.VAR_INT, SuitState::durability,
            ByteBufCodecs.VAR_INT, SuitState::maxDurability,
            SuitState::new);

    /**
     * Сериализатор для синхронизации по сети.
     *
     * <p>В NeoForge 1.21.1 сущностные данные требуют именно
     * {@link EntityDataSerializer}, а не голый {@code StreamCodec}.
     */
    public static final EntityDataSerializer<SuitState> SERIALIZER = new EntityDataSerializer<>() {
        @Override
        public StreamCodec<? super io.netty.buffer.ByteBuf, SuitState> codec() {
            return STREAM_CODEC;
        }

        @Override
        public SuitState copy(SuitState value) {
            return value;
        }
    };

    /** Создаёт костюм с полным зарядом и прочностью. */
    public static SuitState fresh(int maxEnergy, int maxDurability) {
        return new SuitState(maxEnergy, maxDurability, maxDurability);
    }

    public SuitState withEnergy(int value) {
        return new SuitState(Mth.clamp(value, 0, Integer.MAX_VALUE), durability, maxDurability);
    }

    public SuitState withDurability(int value) {
        return new SuitState(energy, Mth.clamp(value, 0, maxDurability), maxDurability);
    }

    public SuitState withMaxDurability(int value) {
        int max = Math.max(1, value);
        return new SuitState(energy, Math.min(durability, max), max);
    }

    /** Есть ли в костюме энергия. */
    public boolean powered() {
        return energy > 0;
    }

    /** Доля заряда 0..1 при заданной ёмкости. */
    public float energyFraction(int capacity) {
        if (capacity <= 0) {
            return 0.0F;
        }
        return Mth.clamp((float) energy / capacity, 0.0F, 1.0F);
    }

    /** Доля прочности 0..1. */
    public float durabilityFraction() {
        return maxDurability <= 0 ? 0.0F : Mth.clamp((float) durability / maxDurability, 0.0F, 1.0F);
    }

    /** Доливает энергию и возвращает новое состояние. */
    public SuitState addEnergy(int amount, int capacity) {
        return withEnergy(Math.min(capacity, energy + Math.max(0, amount)));
    }

    /** Сохраняет долю прочности и абсолютный заряд при смене профиля. */
    public SuitState fit(com.netpass.powerarmor.config.ArmorSettings settings) {
        int max = settings.maxDurability();
        int remaining = durability <= 0 ? 0 : Math.max(1,
                (int) Math.round((double) durability * max / Math.max(1, maxDurability)));
        return new SuitState(Mth.clamp(energy, 0, settings.maxBattery()), Math.min(max, remaining), max);
    }

    public static SuitState of(ItemStack stack, com.netpass.powerarmor.config.ArmorSettings settings) {
        SuitState stored = stack.getOrDefault(com.netpass.powerarmor.registry.PADataComponents.SUIT_STATE,
                fresh(settings.maxBattery(), settings.maxDurability()));
        return stored.fit(settings);
    }

    // Only a truly exhausted core can be removed. Never round residual power to zero.
    public static String chargePercent(float fraction) {
        return fraction > 0 && fraction < .01F ? "<1" : Integer.toString(Math.round(fraction * 100));
    }

    /** {@return строка заряда для подсказки} */
    public Component batteryLine(int capacity) {
        return Component.translatable("tooltip.powerarmor.battery",
                        chargePercent(energyFraction(capacity)))
                .withStyle(powered() ? ChatFormatting.GREEN : ChatFormatting.RED);
    }
}
