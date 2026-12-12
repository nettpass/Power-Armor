package com.netpass.powerarmor.suit;

import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.config.PowerArmorConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** Damage, exposure and equipment restrictions for a worn suit. */
public final class SuitProtection {

    /** Урон, ниже которого костюм не изнашивается (мелочь вроде падения с табуретки). */
    private static final float WEAR_THRESHOLD = 2.0F;

    private static final net.minecraft.tags.TagKey<net.minecraft.world.damagesource.DamageType> RADIATION =
            net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                    com.netpass.powerarmor.PowerArmor.id("radiation"));

    private SuitProtection() {
    }

    /**
     * Применяет защиту к входящему урону.
     *
     * @param player игрок в костюме
     * @param suit   костюм
     * @param source источник урона
     * @param amount исходный урон
     * @return урон после всех снижений
     */
    public static float mitigate(ServerPlayer player, PowerArmorEntity suit, DamageSource source, float amount) {
        ArmorSettings settings = ArmorSettings.forModel(suit.series());
        if (!settings.enabled()) {
            return amount;
        }
        if (source.is(RADIATION)) {
            return amount * (float) (1.0 - shielding(suit, settings));
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)) return amount;
        float result = amount;

        if (source.is(DamageTypeTags.IS_FALL)) {
            result *= (float) settings.fallDamageMultiplier();
        }
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            result *= (float) (1.0 - settings.explosionResistance());
        }
        if (source.is(DamageTypeTags.IS_PROJECTILE)) {
            result *= (float) (1.0 - settings.projectileResistance());
        }
        if (source.is(DamageTypeTags.IS_PLAYER_ATTACK)
                || source.getDirectEntity() instanceof net.minecraft.world.entity.LivingEntity) {
            result *= (float) (1.0 - settings.meleeResistance());
        }
        // Общая защита костюма применяется последней.
        result *= (float) settings.damagePassThrough();

        // Радиация не изнашивает костюм: от неё защищает не металл, а герметичность.
        if (result > WEAR_THRESHOLD && !source.is(DamageTypeTags.IS_FIRE)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.GENERIC_KILL)
                && suit.getSuitState().durability() > 0) {
            wear(player, suit, result);
        }
        return Math.max(0.0F, result);
    }

    /** Тратит прочность костюма. */
    private static void wear(ServerPlayer player, PowerArmorEntity suit, float damage) {
        SuitState state = suit.getSuitState();
        int loss = Math.max(1, Math.round(damage * 0.6F));
        SuitState after = state.withDurability(state.durability() - loss);
        suit.setSuitState(after);
        if (after.durability() == 0) {
            onBroken(player, suit);
        }
    }

    /** Костюм сломан: искры, звук и сообщение игроку. */
    private static void onBroken(ServerPlayer player, PowerArmorEntity suit) {
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, suit.getX(), suit.getY() + 1.2, suit.getZ(),
                    20, 0.5, 0.8, 0.5, 0.03);
            level.playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS,
                    1.0F, 0.6F);
        }
        player.displayClientMessage(net.minecraft.network.chat.Component
                .translatable("message.powerarmor.broken").withStyle(net.minecraft.ChatFormatting.DARK_RED), true);
    }

    private static final EquipmentSlot[] ARMOR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public static ItemStack incompatibleArmor(ServerPlayer player) {
        if (!PowerArmorConfig.RESTRICT_ARMOR.get()) return ItemStack.EMPTY;
        for (var slot : ARMOR_SLOTS) {
            var stack = player.getItemBySlot(slot);
            if (!stack.isEmpty() && !allowed(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean allowed(ItemStack stack) {
        for (String rule : PowerArmorConfig.UNDER_ARMOR.get()) {
            boolean tag = rule.startsWith("#");
            ResourceLocation id = ResourceLocation.tryParse(tag ? rule.substring(1) : rule);
            if (id != null && (tag ? stack.is(TagKey.create(Registries.ITEM, id))
                    : BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(id))) return true;
        }
        return false;
    }

    private static double shielding(PowerArmorEntity suit, ArmorSettings settings) {
        if (!settings.enabled() || !settings.radiationEnabled()) return 0;
        return suit.isPowered() || !settings.radiationRequiresPower()
                ? settings.radiationShield() : settings.unpoweredShield();
    }

    public static double exposureShield(ServerPlayer player) {
        var suit = SuitActions.currentSuit(player);
        if (suit == null || suit.transitioning() || !incompatibleArmor(player).isEmpty()) return 0;
        return shielding(suit, ArmorSettings.forModel(suit.series()));
    }
}
