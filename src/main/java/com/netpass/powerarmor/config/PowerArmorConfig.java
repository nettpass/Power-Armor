package com.netpass.powerarmor.config;

import com.netpass.powerarmor.PowerArmor;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Конфигурация мода: {@code config/powerarmor/powerarmor.toml}.
 *
 * <p>Файл создаётся при первом запуске. Изменения подхватываются после
 * перезагрузки мира или {@code /powerarmor reload} — значения читаются каждый
 * тик, поэтому отдельный код перезагрузки не нужен.
 *
 * <p>Все значения — «сырые» из файла; приведение к разумным пределам и
 * применение к игроку делается в {@link ArmorSettings}.
 */
public final class PowerArmorConfig {

    public static final ModConfigSpec SPEC;

    // ---------------------------------------------------------------
    // Общие
    // ---------------------------------------------------------------
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.IntValue MAX_BATTERY;
    public static final ModConfigSpec.DoubleValue BATTERY_PER_SECOND_IDLE;
    public static final ModConfigSpec.DoubleValue BATTERY_PER_SECOND_MOVING;
    public static final ModConfigSpec.DoubleValue BATTERY_PER_BLOCK;
    public static final ModConfigSpec.DoubleValue BATTERY_PER_JUMP;
    public static final ModConfigSpec.DoubleValue CELL_REFILL_FRACTION;
    public static final ModConfigSpec.IntValue CELL_REFILL_AMOUNT;
    public static final ModConfigSpec.BooleanValue ALLOW_REPAIR;

    // ---------------------------------------------------------------
    // Защита
    // ---------------------------------------------------------------
    public static final ModConfigSpec.DoubleValue ARMOR_TOUGHNESS;
    public static final ModConfigSpec.DoubleValue ARMOR_KNOCKBACK_RESISTANCE;
    public static final ModConfigSpec.DoubleValue DAMAGE_REDUCTION;
    public static final ModConfigSpec.DoubleValue FALL_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue EXPLOSION_RESISTANCE;
    public static final ModConfigSpec.DoubleValue PROJECTILE_RESISTANCE;
    public static final ModConfigSpec.DoubleValue MELEE_RESISTANCE;

    // ---------------------------------------------------------------
    // Скорость
    // ---------------------------------------------------------------
    public static final ModConfigSpec.DoubleValue MOVEMENT_SPEED_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue SPRINT_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue JUMP_BOOST;
    public static final ModConfigSpec.DoubleValue SWIM_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue STEP_HEIGHT;
    public static final ModConfigSpec.DoubleValue FALL_REDUCTION;
    public static final ModConfigSpec.DoubleValue ATTACK_SPEED_MULTIPLIER;

    // ---------------------------------------------------------------
    // Радиация (работает вместе с Fallout Zone)
    // ---------------------------------------------------------------
    public static final ModConfigSpec.BooleanValue RADIATION_ENABLED;
    public static final ModConfigSpec.DoubleValue RADIATION_SHIELD;
    public static final ModConfigSpec.BooleanValue RADIATION_REQUIRES_POWER;
    public static final ModConfigSpec.DoubleValue RADIATION_UNPOWERED_SHIELD;

    // ---------------------------------------------------------------
    // Визуал и звук
    // ---------------------------------------------------------------
    public static final ModConfigSpec.BooleanValue SHOW_BATTERY_HUD;
    public static final ModConfigSpec.IntValue HUD_X;
    public static final ModConfigSpec.IntValue HUD_Y;
    public static final ModConfigSpec.BooleanValue LOW_POWER_WARNING;
    public static final ModConfigSpec.DoubleValue LOW_POWER_THRESHOLD;
    public static final ModConfigSpec.BooleanValue HIDE_PLAYER_MODEL;
    public static final ModConfigSpec.BooleanValue SHOW_ARMS_IN_FIRST_PERSON;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();

        b.comment("General settings of the power armor.").push("general");
        ENABLED = b
                .comment("Master switch. When false, suits do not drain power and give no bonuses.")
                .define("enabled", true);
        MAX_BATTERY = b
                .comment("Battery capacity of a fresh suit, in power units.")
                .defineInRange("max_battery", 600, 20, 100_000);
        BATTERY_PER_SECOND_IDLE = b
                .comment("Power drained per second while standing still.")
                .defineInRange("battery_per_second_idle", 0.05, 0.0, 100.0);
        BATTERY_PER_SECOND_MOVING = b
                .comment("Power drained per second while walking or sprinting.")
                .defineInRange("battery_per_second_moving", 0.15, 0.0, 100.0);
        BATTERY_PER_BLOCK = b
                .comment("Extra power drained for every block travelled.")
                .defineInRange("battery_per_block", 0.02, 0.0, 10.0);
        BATTERY_PER_JUMP = b
                .comment("Power spent on every jump.")
                .defineInRange("battery_per_jump", 0.5, 0.0, 100.0);
        CELL_REFILL_FRACTION = b
                .comment("Fraction of the suit capacity restored by one power cell.")
                .defineInRange("cell_refill_fraction", 0.25, 0.0, 1.0);
        CELL_REFILL_AMOUNT = b
                .comment("Fixed amount restored by one cell. Set to 0 to use only cell_refill_fraction.")
                .defineInRange("cell_refill_amount", 0, 0, 100_000);
        ALLOW_REPAIR = b
                .comment("Allow suits to be repaired with steel ingots on an anvil.")
                .define("allow_repair", true);
        b.pop();

        b.comment("Protection. armor_toughness adds to the vanilla armor toughness stat.").push("protection");
        ARMOR_TOUGHNESS = b
                .comment("Extra armor toughness while wearing the suit.")
                .defineInRange("armor_toughness", 8.0, 0.0, 40.0);
        ARMOR_KNOCKBACK_RESISTANCE = b
                .comment("Knockback resistance, 0..1. 1 means the suit never gets knocked back.")
                .defineInRange("knockback_resistance", 0.9, 0.0, 1.0);
        DAMAGE_REDUCTION = b
                .comment("Flat damage reduction after armor, 0..0.95. 0.5 halves all incoming damage.")
                .defineInRange("damage_reduction", 0.25, 0.0, 0.95);
        FALL_DAMAGE_MULTIPLIER = b
                .comment("Multiplier for fall damage. 0 removes it completely.")
                .defineInRange("fall_damage_multiplier", 0.25, 0.0, 5.0);
        EXPLOSION_RESISTANCE = b
                .comment("Extra reduction for explosions, 0..0.95.")
                .defineInRange("explosion_resistance", 0.5, 0.0, 0.95);
        PROJECTILE_RESISTANCE = b
                .comment("Extra reduction for projectiles, 0..0.95.")
                .defineInRange("projectile_resistance", 0.3, 0.0, 0.95);
        MELEE_RESISTANCE = b
                .comment("Extra reduction for melee hits, 0..0.95.")
                .defineInRange("melee_resistance", 0.2, 0.0, 0.95);
        b.pop();

        b.comment("Movement. Values are multipliers, 1.0 leaves the vanilla value untouched.").push("movement");
        MOVEMENT_SPEED_MULTIPLIER = b
                .comment("Walking speed multiplier. Below 1 makes the suit slow, like in Fallout.")
                .defineInRange("speed_multiplier", 1.15, 0.2, 4.0);
        SPRINT_MULTIPLIER = b
                .comment("Extra sprint multiplier applied on top of speed_multiplier.")
                .defineInRange("sprint_multiplier", 1.0, 0.2, 4.0);
        JUMP_BOOST = b
                .comment("Extra jump height in blocks.")
                .defineInRange("jump_boost", 0.2, 0.0, 4.0);
        SWIM_MULTIPLIER = b
                .comment("Swimming speed multiplier.")
                .defineInRange("swim_multiplier", 0.6, 0.1, 4.0);
        STEP_HEIGHT = b
                .comment("How tall a step the suit can walk up without jumping.")
                .defineInRange("step_height", 1.0, 0.5, 3.0);
        FALL_REDUCTION = b
                .comment("Fraction of fall distance ignored, 0..0.9.")
                .defineInRange("fall_reduction", 0.5, 0.0, 0.9);
        ATTACK_SPEED_MULTIPLIER = b
                .comment("Attack speed multiplier. Power armor is slow and heavy.")
                .defineInRange("attack_speed_multiplier", 0.8, 0.1, 4.0);
        b.pop();

        b.comment("Resistance to damage types in the powerarmor:radiation tag.").push("radiation");
        RADIATION_ENABLED = b
                .comment("Turn the suit radiation shielding on or off.")
                .define("enabled", true);
        RADIATION_SHIELD = b
                .comment("Fraction of incoming radiation blocked by the suit, 0..1. 0.9 blocks 90%.")
                .defineInRange("shield", 0.85, 0.0, 1.0);
        RADIATION_REQUIRES_POWER = b
                .comment("A discharged suit stops shielding. This makes power cells matter.")
                .define("requires_power", true);
        RADIATION_UNPOWERED_SHIELD = b
                .comment("Shielding fraction still applied by a discharged suit.")
                .defineInRange("unpowered_shield", 0.0, 0.0, 1.0);
        b.pop();

        b.comment("Client-side look and sound.").push("client");
        SHOW_BATTERY_HUD = b
                .comment("Show the suit battery gauge above the hotbar.")
                .define("show_battery_hud", true);
        HUD_X = b
                .comment("Horizontal offset of the gauge from the hotbar centre.")
                .defineInRange("hud_x", 0, -400, 400);
        HUD_Y = b
                .comment("Vertical offset of the gauge above the hotbar.")
                .defineInRange("hud_y", 0, -200, 200);
        LOW_POWER_WARNING = b
                .comment("Play a warning sound and flash the gauge when power runs low.")
                .define("low_power_warning", true);
        LOW_POWER_THRESHOLD = b
                .comment("Fraction of capacity treated as low power.")
                .defineInRange("low_power_threshold", 0.15, 0.0, 1.0);
        HIDE_PLAYER_MODEL = b
                .comment("Hide the player model and draw the suit instead while inside it.")
                .define("hide_player_model", true);
        SHOW_ARMS_IN_FIRST_PERSON = b
                .comment("Draw armored forearms in first person.")
                .define("show_arms_in_first_person", true);
        b.pop();

        SPEC = b.build();
    }

    private PowerArmorConfig() {
    }

    /** Проверяет, что файл настроек был загружен. */
    public static void bootstrap() {
        PowerArmor.LOGGER.debug("Настройки силовой брони инициализированы");
    }
}
