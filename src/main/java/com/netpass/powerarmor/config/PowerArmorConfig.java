package com.netpass.powerarmor.config;

import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.PowerArmor;
import net.neoforged.neoforge.common.ModConfigSpec;

/** config/powerarmor-common.toml */
public final class PowerArmorConfig {

    public static final ModConfigSpec SPEC;

    // ---------------------------------------------------------------
    // Общие
    // ---------------------------------------------------------------
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.ConfigValue<String> MODEL_TYPE;
    static volatile net.neoforged.fml.config.ModConfig common;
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
    public static final ModConfigSpec.ConfigValue<String> UNPOWERED_MODE;
    public static final ModConfigSpec.DoubleValue EMERGENCY_SPEED;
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

    public static final ModConfigSpec.BooleanValue MODEL_PROFILES, RESTRICT_ARMOR, DISCOVERY;
    public static final ModConfigSpec.ConfigValue<java.util.List<? extends String>> UNDER_ARMOR, LOOT_RULES;
    private static final ModConfigSpec.IntValue RULES_VERSION;
    private static final java.util.EnumMap<SuitSeries, Profile> PROFILES = new java.util.EnumMap<>(SuitSeries.class);

    public static Profile profile(SuitSeries series) {
        return PROFILES.get(series);
    }

    public static final class Profile {
        final ModConfigSpec.IntValue battery, durability;
        final ModConfigSpec.DoubleValue reduction, knockback, speed, shield, passive;
        public final ModConfigSpec.DoubleValue minCharge, maxCharge, minCondition, maxCondition;

        Profile(ModConfigSpec.Builder b, SuitSeries series) {
            b.comment("Характеристики модели " + series.title + ".").push(series.id);
            battery = b.comment("Максимальный запас энергии.").defineInRange("max_battery", series.battery, 20, 100_000);
            durability = b.comment("Максимальная прочность костюма.").defineInRange("max_durability", series.durability, 1, 1_000_000);
            reduction = b.comment("Доля поглощаемого обычного урона.").defineInRange("damage_reduction", series.reduction, 0.0, 0.95);
            knockback = b.comment("Сопротивление отбрасыванию.").defineInRange("knockback_resistance", series.knockback, 0.0, 1.0);
            speed = b.comment("Множитель скорости движения с питанием.").defineInRange("speed_multiplier", series.speed, 0.2, 4.0);
            shield = b.comment("Доля поглощаемой радиации с питанием.").defineInRange("shield", series.shield, 0.0, 1.0);
            passive = b.comment("Доля поглощаемой радиации при разряде.").defineInRange("unpowered_shield", series.passive, 0.0, 1.0);
            b.comment("Заряд и прочность найденной брони в долях от максимума. На крафт эти значения не влияют.").push("found");
            minCharge = b.comment("Минимальная доля заряда.").defineInRange("min_charge", 0.0, 0.0, 1.0);
            maxCharge = b.comment("Максимальная доля заряда.").defineInRange("max_charge", 0.35, 0.0, 1.0);
            minCondition = b.comment("Минимальная доля прочности. Остаток всегда не меньше одной единицы.").defineInRange("min_condition", 0.15, 0.0, 1.0);
            maxCondition = b.comment("Максимальная доля прочности.").defineInRange("max_condition", 0.70, 0.0, 1.0);
            b.pop(2);
        }
    }

    static {
        ModConfigSpec.Builder b = new RussianBuilder();

        b.comment("Общие настройки силовой брони. true — включено, false — выключено.").push("general");
        ENABLED = b
                .comment("Включить силовую броню, её бонусы и расход энергии.")
                .define("enabled", true);
        MODEL_TYPE = b.comment("Вариант всех пяти моделей. tall — полые корпуса выше на полблока, classic — исходные.",
                        "Выбор сервера действует для всех игроков. После сохранения используйте /powerarmor reload.",
                        "Перед переходом на tall освободите над бронёй ещё полблока.")
                .define("model_type", "tall", value -> "classic".equals(value) || "tall".equals(value));
        MODEL_PROFILES = b.comment("Использовать отдельные характеристики каждой серии. При false действуют общие значения версии 1.6.")
                .define("model_profiles", true);
        MAX_BATTERY = b
                .comment("Общая ёмкость аккумулятора при model_profiles = false.")
                .defineInRange("max_battery", 600, 20, 100_000);
        BATTERY_PER_SECOND_IDLE = b
                .comment("Расход энергии за секунду в покое.")
                .defineInRange("battery_per_second_idle", 0.05, 0.0, 100.0);
        BATTERY_PER_SECOND_MOVING = b
                .comment("Расход энергии за секунду ходьбы или бега.")
                .defineInRange("battery_per_second_moving", 0.15, 0.0, 100.0);
        BATTERY_PER_BLOCK = b
                .comment("Дополнительный расход за каждый пройденный блок.")
                .defineInRange("battery_per_block", 0.02, 0.0, 10.0);
        BATTERY_PER_JUMP = b
                .comment("Расход энергии за прыжок.")
                .defineInRange("battery_per_jump", 0.5, 0.0, 100.0);
        CELL_REFILL_FRACTION = b
                .comment("Доля заряда от одной силовой батареи. Например, 0.25 даёт 25%.")
                .defineInRange("cell_refill_fraction", 0.25, 0.0, 1.0);
        CELL_REFILL_AMOUNT = b
                .comment("Фиксированный заряд от батареи. При 0 используется cell_refill_fraction.")
                .defineInRange("cell_refill_amount", 0, 0, 100_000);
        ALLOW_REPAIR = b
                .comment("Разрешить ремонт костюма ремкомплектом.")
                .define("allow_repair", true);
        b.pop();

        b.comment("Защита. Сопротивление отдельным видам урона применяется вместе с общим снижением урона.").push("protection");
        ARMOR_TOUGHNESS = b
                .comment("Дополнительная твёрдость брони.")
                .defineInRange("armor_toughness", 8.0, 0.0, 40.0);
        ARMOR_KNOCKBACK_RESISTANCE = b
                .comment("Сопротивление отбрасыванию при model_profiles = false. При 1.0 отбрасывание полностью подавляется.")
                .defineInRange("knockback_resistance", 0.9, 0.0, 1.0);
        DAMAGE_REDUCTION = b
                .comment("Общее снижение урона при model_profiles = false. Значение 0.5 уменьшает урон вдвое.")
                .defineInRange("damage_reduction", 0.25, 0.0, 0.95);
        FALL_DAMAGE_MULTIPLIER = b
                .comment("Множитель урона от падения. Значение 0 полностью убирает этот урон.")
                .defineInRange("fall_damage_multiplier", 0.25, 0.0, 5.0);
        EXPLOSION_RESISTANCE = b
                .comment("Доля поглощаемого урона от взрывов.")
                .defineInRange("explosion_resistance", 0.5, 0.0, 0.95);
        PROJECTILE_RESISTANCE = b
                .comment("Доля поглощаемого урона от снарядов.")
                .defineInRange("projectile_resistance", 0.3, 0.0, 0.95);
        MELEE_RESISTANCE = b
                .comment("Доля поглощаемого урона в ближнем бою.")
                .defineInRange("melee_resistance", 0.2, 0.0, 0.95);
        b.pop();

        b.comment("Передвижение и скорость атаки. Множитель 1.0 сохраняет исходную скорость.").push("movement");
        UNPOWERED_MODE = b.comment("Режим при 0% заряда и без батареи. Вход и выход доступны при любом режиме.",
                        "locked — нельзя двигаться своим ходом и прыгать. Падение и движение палубы сохраняются.",
                        "emergency — аварийный ход со скоростью emergency_speed. classic — прежнее поведение.")
                .define("unpowered_mode", "locked", value -> "locked".equals(value)
                        || "emergency".equals(value) || "classic".equals(value));
        EMERGENCY_SPEED = b.comment("Доля скорости режима classic при аварийном ходе. 0.25 соответствует 25%.")
                .defineInRange("emergency_speed", 0.25, 0.05, 0.5);
        MOVEMENT_SPEED_MULTIPLIER = b
                .comment("Множитель скорости ходьбы при model_profiles = false.")
                .defineInRange("speed_multiplier", 1.15, 0.2, 4.0);
        SPRINT_MULTIPLIER = b
                .comment("Дополнительный множитель скорости при спринте с питанием.")
                .defineInRange("sprint_multiplier", 1.0, 0.2, 4.0);
        JUMP_BOOST = b
                .comment("Прибавка к силе прыжка.")
                .defineInRange("jump_boost", 0.2, 0.0, 4.0);
        SWIM_MULTIPLIER = b
                .comment("Прибавка к эффективности движения в воде. Эффект ограничен значением 1.0.")
                .defineInRange("swim_multiplier", 0.6, 0.1, 4.0);
        STEP_HEIGHT = b
                .comment("Высота уступа в блоках, на который можно подняться без прыжка.")
                .defineInRange("step_height", 1.0, 0.5, 3.0);
        FALL_REDUCTION = b
                .comment("Прибавка к безопасной высоте падения. Значение 0.5 даёт 5 дополнительных блоков.")
                .defineInRange("fall_reduction", 0.5, 0.0, 0.9);
        ATTACK_SPEED_MULTIPLIER = b
                .comment("Множитель скорости атаки.")
                .defineInRange("attack_speed_multiplier", 0.8, 0.1, 4.0);
        b.pop();

        b.comment("Защита от радиационного урона и от накопления дозы в FalloutZone.").push("radiation");
        RADIATION_ENABLED = b
                .comment("Включить защиту от радиации.")
                .define("enabled", true);
        RADIATION_SHIELD = b
                .comment("Доля поглощаемой радиации при model_profiles = false. Значение 0.9 даёт 90% защиты.")
                .defineInRange("shield", 0.85, 0.0, 1.0);
        RADIATION_REQUIRES_POWER = b
                .comment("При true разряженная броня использует unpowered_shield, при false всегда действует shield.")
                .define("requires_power", true);
        RADIATION_UNPOWERED_SHIELD = b
                .comment("Доля поглощаемой радиации без питания при model_profiles = false.")
                .defineInRange("unpowered_shield", 0.0, 0.0, 1.0);
        b.pop();

        b.comment("Отображение брони и индикатора заряда на клиенте.").push("client");
        SHOW_BATTERY_HUD = b
                .comment("Показывать индикатор заряда над панелью быстрого доступа.")
                .define("show_battery_hud", true);
        HUD_X = b
                .comment("Смещение индикатора по горизонтали в пикселях. Положительное значение сдвигает вправо.")
                .defineInRange("hud_x", 0, -400, 400);
        HUD_Y = b
                .comment("Смещение индикатора по вертикали в пикселях. Положительное значение сдвигает вниз.")
                .defineInRange("hud_y", 0, -200, 200);
        LOW_POWER_WARNING = b
                .comment("Индикатор мигает при низком заряде.")
                .define("low_power_warning", true);
        LOW_POWER_THRESHOLD = b
                .comment("Порог предупреждения о низком заряде в долях от полной ёмкости.")
                .defineInRange("low_power_threshold", 0.15, 0.0, 1.0);
        HIDE_PLAYER_MODEL = b
                .comment("Скрывать модель игрока внутри костюма.")
                .define("hide_player_model", true);
        SHOW_ARMS_IN_FIRST_PERSON = b
                .comment("Показывать бронированные руки от первого лица.")
                .define("show_arms_in_first_person", true);
        b.pop();

        for (var series : SuitSeries.values()) PROFILES.put(series, new Profile(b, series));
        b.comment("Экипировка под силовой бронёй.").push("boarding");
        RESTRICT_ARMOR = b.comment("Проверять шлем, нагрудник, поножи и ботинки при посадке и во время управления.")
                .define("restrict_armor", true);
        UNDER_ARMOR = b.comment("Разрешённые предметы по ID или тегу с префиксом #. При пустом списке освободите все четыре слота.")
                .defineListAllowEmpty("allowed_items", java.util.List.<String>of(),
                        () -> "minecraft:leather_boots", v -> v instanceof String);
        b.pop();
        b.comment("Находки в данжах. Одна проверка на контейнер. Шансы подходящих правил складываются по порядку до 100%.").push("discovery");
        DISCOVERY = b.comment("Включить новые находки. Выключение сохраняет уже найденную броню.").define("enabled", true);
        RULES_VERSION = b.comment("Версия набора стандартных правил. Обновляется автоматически один раз.")
                .defineInRange("rules_version", 1, 1, Integer.MAX_VALUE);
        LOOT_RULES = b.comment("Таблица добычи | модель | шанс от 0 до 1 | режим | точный ID структуры (необязательно).",
                        "Серии — raider, t45, t51b, t60, x01.",
                        "frame — каркас среди добычи, включая вагонетки. parked — открытая броня у сундука при наличии места.",
                        "mixed — случайный выбор из двух вариантов. Если места мало, выдаётся каркас.")
                .defineListAllowEmpty("rules", java.util.List.of(
                        "minecraft:chests/simple_dungeon | t45 | 0.08 | mixed",
                        "minecraft:chests/abandoned_mineshaft | t45 | 0.04 | frame",
                        "minecraft:chests/stronghold_corridor | t45 | 0.12 | mixed | minecraft:stronghold",
                        "minecraft:chests/ancient_city | t60 | 0.04 | mixed | minecraft:ancient_city",
                        "minecraft:chests/bastion_treasure | t60 | 0.12 | mixed | minecraft:bastion_remnant",
                        "minecraft:chests/pillager_outpost | raider | 0.18 | mixed | minecraft:pillager_outpost",
                        "minecraft:chests/woodland_mansion | t51b | 0.10 | mixed | minecraft:mansion",
                        "minecraft:chests/end_city_treasure | x01 | 0.06 | mixed | minecraft:end_city"),
                        () -> "minecraft:chests/simple_dungeon | t45 | 0.08 | mixed", v -> v instanceof String);
        b.pop();
        SPEC = b.build();
    }

    /** Only append the 1.8 defaults to an unchanged 1.7 list. Never re-add intentionally removed rules. */
    public static void onLoad(net.neoforged.fml.event.config.ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() != SPEC) return;
        common = event.getConfig();
        if (RULES_VERSION.get() >= 2) return;
        var defaults = LOOT_RULES.getDefault();
        if (LOOT_RULES.get().equals(defaults.subList(0, 5))) LOOT_RULES.set(defaults);
        RULES_VERSION.set(2);
        SPEC.save();
    }

    // NeoForge adds these two comments inside defineInRange, after the mod's own description.
    private static final class RussianBuilder extends ModConfigSpec.Builder {
        @Override
        public ModConfigSpec.Builder comment(String line) {
            if (line.startsWith(" Default: ")) line = " По умолчанию — " + line.substring(" Default: ".length());
            if (line.startsWith(" Range: ")) line = " Допустимые значения — " + line.substring(" Range: ".length());
            return super.comment(line);
        }
    }

    private PowerArmorConfig() {
    }

    /** Проверяет, что файл настроек был загружен. */
    public static void bootstrap() {
        PowerArmor.LOGGER.debug("Настройки силовой брони инициализированы");
    }
}
