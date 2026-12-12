package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.suit.SuitBody;
import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Сущности мода. */
public final class PAEntities {

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, PowerArmor.MOD_ID);

    private static final java.util.EnumMap<SuitSeries, DeferredHolder<EntityType<?>, EntityType<PowerArmorEntity>>>
            SUITS = new java.util.EnumMap<>(SuitSeries.class);

    static {
        for (var series : SuitSeries.values()) {
            SUITS.put(series, ENTITIES.register(series.entityId(), () -> EntityType.Builder
                    .<PowerArmorEntity>of((type, level) -> new PowerArmorEntity(type, level, series), MobCategory.MISC)
                    .sized(SuitBody.WIDTH, SuitBody.HEIGHT).eyeHeight(SuitBody.EYES)
                    .clientTrackingRange(10).updateInterval(2).fireImmune()
                    .build(PowerArmor.MOD_ID + ":" + series.entityId())));
        }
    }

    public static EntityType<PowerArmorEntity> suit(SuitSeries series) {
        return SUITS.get(series).get();
    }

    private PAEntities() {}
}
