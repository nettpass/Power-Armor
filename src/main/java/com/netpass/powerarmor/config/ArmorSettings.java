package com.netpass.powerarmor.config;

import com.netpass.powerarmor.suit.SuitSeries;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Снимок настроек, приведённый к безопасным пределам.
 *
 * <p>Класс неизменяемый: он собирается из {@link PowerArmorConfig} один раз за
 * тик и дальше используется без обращения к конфигу. Так счётчики и эффекты
 * видят согласованный набор значений даже если файл правят на лету.
 */
public record ArmorSettings(
        boolean enabled,
        int maxBattery,
        int maxDurability,
        double batteryIdle,
        double batteryMoving,
        double batteryPerBlock,
        double batteryPerJump,
        double cellRefillFraction,
        int cellRefillAmount,
        boolean allowRepair,

        double armorToughness,
        double knockbackResistance,
        double damageReduction,
        double fallDamageMultiplier,
        double explosionResistance,
        double projectileResistance,
        double meleeResistance,

        double speedMultiplier,
        double sprintMultiplier,
        double jumpBoost,
        double swimMultiplier,
        double stepHeight,
        double fallReduction,
        double attackSpeedMultiplier,

        boolean radiationEnabled,
        double radiationShield,
        boolean radiationRequiresPower,
        double unpoweredShield,

        boolean showBatteryHud,
        int hudX,
        int hudY,
        boolean lowPowerWarning,
        double lowPowerThreshold,
        boolean hidePlayerModel,
        boolean showArmsFirstPerson
) {

    /** Значения на случай, если конфиг ещё не загружен. */
    public static final ArmorSettings DEFAULT = new ArmorSettings(
            true, 600, 1000, 0.05, 0.15, 0.02, 0.5, 0.25, 0, true,
            8.0, 0.9, 0.25, 0.25, 0.5, 0.3, 0.2,
            1.15, 1.0, 0.2, 0.6, 1.0, 0.5, 0.8,
            true, 0.85, true, 0.0,
            true, 0, 0, true, 0.15, true, true);

    private static volatile ArmorSettings cached;

    /**
     * {@return текущие настройки}
     *
     * <p>Читает конфиг через ленивую проверку: показывающий значение считывается
     * каждый раз, поэтому перезагрузка конфига подхватывается без событий.
     */
    public static ArmorSettings get() {
        return forModel(SuitSeries.T60);
    }

    public static ArmorSettings forFrame(net.minecraft.world.item.ItemStack stack) {
        return forModel(((com.netpass.powerarmor.item.PowerArmorFrameItem) stack.getItem()).series());
    }

    public static ArmorSettings forModel(SuitSeries series) {
        ModConfigSpec spec = PowerArmorConfig.SPEC;
        if (spec == null || !spec.isLoaded()) {
            return cached != null ? cached : DEFAULT;
        }
        PowerArmorConfig.Profile model = PowerArmorConfig.MODEL_PROFILES.get()
                ? PowerArmorConfig.profile(series) : null;
        return new ArmorSettings(
                PowerArmorConfig.ENABLED.get(),
                model != null ? model.battery.get() : PowerArmorConfig.MAX_BATTERY.get(),
                model != null ? model.durability.get() : 1000,
                PowerArmorConfig.BATTERY_PER_SECOND_IDLE.get(),
                PowerArmorConfig.BATTERY_PER_SECOND_MOVING.get(),
                PowerArmorConfig.BATTERY_PER_BLOCK.get(),
                PowerArmorConfig.BATTERY_PER_JUMP.get(),
                PowerArmorConfig.CELL_REFILL_FRACTION.get(),
                PowerArmorConfig.CELL_REFILL_AMOUNT.get(),
                PowerArmorConfig.ALLOW_REPAIR.get(),

                PowerArmorConfig.ARMOR_TOUGHNESS.get(),
                model != null ? model.knockback.get() : PowerArmorConfig.ARMOR_KNOCKBACK_RESISTANCE.get(),
                model != null ? model.reduction.get() : PowerArmorConfig.DAMAGE_REDUCTION.get(),
                PowerArmorConfig.FALL_DAMAGE_MULTIPLIER.get(),
                PowerArmorConfig.EXPLOSION_RESISTANCE.get(),
                PowerArmorConfig.PROJECTILE_RESISTANCE.get(),
                PowerArmorConfig.MELEE_RESISTANCE.get(),

                model != null ? model.speed.get() : PowerArmorConfig.MOVEMENT_SPEED_MULTIPLIER.get(),
                PowerArmorConfig.SPRINT_MULTIPLIER.get(),
                PowerArmorConfig.JUMP_BOOST.get(),
                PowerArmorConfig.SWIM_MULTIPLIER.get(),
                PowerArmorConfig.STEP_HEIGHT.get(),
                PowerArmorConfig.FALL_REDUCTION.get(),
                PowerArmorConfig.ATTACK_SPEED_MULTIPLIER.get(),

                PowerArmorConfig.RADIATION_ENABLED.get(),
                model != null ? model.shield.get() : PowerArmorConfig.RADIATION_SHIELD.get(),
                PowerArmorConfig.RADIATION_REQUIRES_POWER.get(),
                model != null ? model.passive.get() : PowerArmorConfig.RADIATION_UNPOWERED_SHIELD.get(),

                PowerArmorConfig.SHOW_BATTERY_HUD.get(),
                PowerArmorConfig.HUD_X.get(),
                PowerArmorConfig.HUD_Y.get(),
                PowerArmorConfig.LOW_POWER_WARNING.get(),
                PowerArmorConfig.LOW_POWER_THRESHOLD.get(),
                PowerArmorConfig.HIDE_PLAYER_MODEL.get(),
                PowerArmorConfig.SHOW_ARMS_IN_FIRST_PERSON.get());
    }

    /** Запоминает набор, прочитанный до инициализации конфига. */
    static void remember(ArmorSettings settings) {
        cached = settings;
    }

    /**
     * Считает, сколько энергии даёт одна силовая батарея.
     *
     * @return энергия батареи в единицах заряда
     */
    public int energyPerCell() {
        if (cellRefillAmount > 0) {
            return Math.min(maxBattery, cellRefillAmount);
        }
        return Math.max(1, (int) Math.round(maxBattery * cellRefillFraction));
    }

    /**
     * {@return доля урона, которая проходит через костюм} 
     */
    public double damagePassThrough() {
        return Math.max(0.0, 1.0 - damageReduction);
    }
}
