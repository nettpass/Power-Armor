package com.netpass.powerarmor.registry;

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

    /**
     * Пустой костюм, стоящий в мире.
     *
     * <p>Хитбокс чуть шире игрока (0.8 × 2.1), чтобы за него цеплялся луч
     * при нажатии ПКМ; седло-«крепление» сделано невидимым.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<PowerArmorEntity>> POWER_ARMOR =
            registerSuit("power_armor");
    public static final DeferredHolder<EntityType<?>, EntityType<PowerArmorEntity>> T45 = registerSuit("t45");

    private static DeferredHolder<EntityType<?>, EntityType<PowerArmorEntity>> registerSuit(String name) {
        return ENTITIES.register(name, () -> EntityType.Builder
                    .of(PowerArmorEntity::new, MobCategory.MISC)
                    .sized(1.22F, 2.43F)
                    .eyeHeight(1.85F)
                    .clientTrackingRange(10)
                    .updateInterval(2)
                    .fireImmune()
                    .build(PowerArmor.MOD_ID + ":" + name));
    }

    private PAEntities() {
    }
}
