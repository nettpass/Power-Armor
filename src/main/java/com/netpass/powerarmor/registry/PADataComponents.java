package com.netpass.powerarmor.registry;

import com.mojang.serialization.Codec;
import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.suit.SuitState;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Компоненты данных предметов. */
public final class PADataComponents {

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, PowerArmor.MOD_ID);

    /** Заряд и прочность костюма. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SuitState>> SUIT_STATE =
            COMPONENTS.registerComponentType("suit_state", builder -> builder
                    .persistent(SuitState.CODEC)
                    .networkSynchronized(SuitState.STREAM_CODEC));

    private PADataComponents() {
    }
}
