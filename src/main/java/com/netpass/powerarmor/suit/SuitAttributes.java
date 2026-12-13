package com.netpass.powerarmor.suit;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.config.PowerArmorConfig;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * Модификаторы атрибутов игрока, пока он в костюме.
 *
 * <p>У каждого модификатора свой идентификатор в пространстве имён мода,
 * поэтому {@link #clear(Player)} снимает только наши значения и не трогает
 * модификаторы других модов и ванильных эффектов.
 */
public final class SuitAttributes {

    /** Атрибуты, которые трогает костюм. Список, а не массив: массив обобщений не создать. */
    private static final java.util.List<Holder<Attribute>> TOUCHED = java.util.List.of(
            Attributes.MOVEMENT_SPEED,
            Attributes.ATTACK_SPEED,
            Attributes.ARMOR_TOUGHNESS,
            Attributes.KNOCKBACK_RESISTANCE,
            Attributes.STEP_HEIGHT,
            Attributes.JUMP_STRENGTH,
            Attributes.SAFE_FALL_DISTANCE,
            Attributes.WATER_MOVEMENT_EFFICIENCY
    );

    private SuitAttributes() {
    }

    /**
     * Применяет модификаторы костюма.
     *
     * @param player   игрок
     * @param settings текущие настройки
     * @param state    состояние костюма (разряженный костюм медленнее)
     * @param wearing  true — надеть модификаторы, false — снять
     */
    public static void apply(Player player, ArmorSettings settings, SuitState state, boolean wearing) {
        clear(player);
        if (!wearing || !settings.enabled()) {
            return;
        }
        boolean powered = state.powered();

        double speed = powered ? settings.speedMultiplier() : Math.min(1.0, settings.speedMultiplier());
        // Movement speed is synchronized by Minecraft. The modifiers also tell
        // the local pilot which controls are active, including after /powerarmor reload.
        String mode = powered ? "powered" : PowerArmorConfig.UNPOWERED_MODE.get();
        if ("locked".equals(mode)) {
            player.setSprinting(false);
            add(player, Attributes.MOVEMENT_SPEED, "suit_locked", -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            add(player, Attributes.JUMP_STRENGTH, "suit_locked", -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } else if ("emergency".equals(mode)) {
            add(player, Attributes.MOVEMENT_SPEED, "suit_emergency", PowerArmorConfig.EMERGENCY_SPEED.get() - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        add(player, Attributes.MOVEMENT_SPEED, "suit_speed", speed - 1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        add(player, Attributes.ATTACK_SPEED, "suit_attack", settings.attackSpeedMultiplier() - 1.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        add(player, Attributes.ARMOR_TOUGHNESS, "suit_toughness", settings.armorToughness(),
                AttributeModifier.Operation.ADD_VALUE);
        add(player, Attributes.KNOCKBACK_RESISTANCE, "suit_knockback",
                Math.min(1.0, settings.knockbackResistance()), AttributeModifier.Operation.ADD_VALUE);
        add(player, Attributes.STEP_HEIGHT, "suit_step",
                Math.max(0.0, settings.stepHeight() - Attributes.STEP_HEIGHT.value().getDefaultValue()),
                AttributeModifier.Operation.ADD_VALUE);
        if (powered || "classic".equals(mode))
            add(player, Attributes.JUMP_STRENGTH, "suit_jump", settings.jumpBoost(),
                    AttributeModifier.Operation.ADD_VALUE);
        add(player, Attributes.SAFE_FALL_DISTANCE, "suit_safe_fall", settings.fallReduction() * 10.0,
                AttributeModifier.Operation.ADD_VALUE);
        add(player, Attributes.WATER_MOVEMENT_EFFICIENCY, "suit_swim",
                Math.max(0.0, Math.min(1.0, settings.swimMultiplier())), AttributeModifier.Operation.ADD_VALUE);
    }

    /** Снимает все модификаторы костюма. */
    public static void clear(Player player) {
        for (Holder<Attribute> attribute : TOUCHED) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance == null) {
                continue;
            }
            for (String name : new String[]{"suit_speed", "suit_attack", "suit_toughness", "suit_knockback",
                    "suit_step", "suit_jump", "suit_safe_fall", "suit_swim", "suit_sprint", "suit_locked", "suit_emergency"}) {
                instance.removeModifier(id(name));
            }
        }
    }

    public static boolean locked(Player player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        return speed != null && speed.getModifier(id("suit_locked")) != null;
    }

    public static double emergencyFactor(Player player) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        var modifier = speed == null ? null : speed.getModifier(id("suit_emergency"));
        return modifier == null ? 1.0 : 1.0 + modifier.amount();
    }

    public static void updateSprint(Player player, ArmorSettings settings, boolean powered) {
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        if (!powered && locked(player) && player.isSprinting()) player.setSprinting(false);
        var key = id("suit_sprint");
        var current = speed.getModifier(key);
        double amount = powered && settings.enabled() && player.isSprinting() ? settings.sprintMultiplier() - 1.0 : 0;
        if (current != null && current.amount() == amount) return;
        if (current != null) speed.removeModifier(key);
        if (amount != 0) speed.addTransientModifier(new AttributeModifier(key, amount,
                AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    private static void add(Player player, Holder<Attribute> attribute, String name, double amount,
                            AttributeModifier.Operation operation) {
        if (Math.abs(amount) < 1.0e-6) {
            return;
        }
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        instance.removeModifier(id(name));
        instance.addTransientModifier(new AttributeModifier(id(name), amount, operation));
    }

    private static ResourceLocation id(String name) {
        return ResourceLocation.fromNamespaceAndPath(PowerArmor.MOD_ID, name);
    }
}
