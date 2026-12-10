package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.PowerArmor;
import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Звуки мода: шаги сервоприводов, вход в костюм, питание, тревога. */
public final class PASounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(Registries.SOUND_EVENT, PowerArmor.MOD_ID);

    /** Глухой металлический шаг вместо обычного шага. */
    public static final DeferredHolder<SoundEvent, SoundEvent> STEP =
            sound("step");
    /** Лязг защёлок при входе в костюм. */
    public static final DeferredHolder<SoundEvent, SoundEvent> ENTER =
            sound("enter");
    /** Шипение пневматики при выходе. */
    public static final DeferredHolder<SoundEvent, SoundEvent> EXIT =
            sound("exit");
    /** Гудение подачи энергии с батареи. */
    public static final DeferredHolder<SoundEvent, SoundEvent> POWER_ON =
            sound("power_on");
    /** Предупреждение о разряде. */
    public static final DeferredHolder<SoundEvent, SoundEvent> LOW_POWER =
            sound("low_power");

    private PASounds() {
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(PowerArmor.id(name)));
    }

    /** Заставляет класс загрузиться до создания сущностей. */
    public static void bootstrap() {
    }
}
