package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.suit.SuitState;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Сериализаторы данных сущностей.
 *
 * <p>Своё значение {@link SuitState} нельзя положить в {@code SynchedEntityData}
 * без регистрации: ванильная проверка ищет сериализатор в реестре и падает с
 * «Unregistered serializer», если его там нет. Поэтому он регистрируется как
 * обычный объект реестра NeoForge.
 */
public final class PADataSerializers {

    public static final DeferredRegister<EntityDataSerializer<?>> SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ENTITY_DATA_SERIALIZERS, PowerArmor.MOD_ID);

    /** Сериализатор состояния костюма. */
    public static final DeferredHolder<EntityDataSerializer<?>, EntityDataSerializer<SuitState>> SUIT_STATE =
            SERIALIZERS.register("suit_state", () -> SuitState.SERIALIZER);

    private PADataSerializers() {
    }
}
