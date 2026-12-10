package com.netpass.powerarmor.suit;

import com.netpass.powerarmor.config.ArmorSettings;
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

/**
 * Защита костюма: снижение урона, износ и блокировка обычной брони.
 *
 * <p>Ванильная броня внутри костюма не работает — в Fallout вы не наденете
 * стальную кирасу поверх T-60. Зато костюм сам по себе даёт серьёзное
 * сопротивление и теряет прочность при сильных ударах.
 */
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
        ArmorSettings settings = ArmorSettings.get();
        if (!settings.enabled()) {
            return amount;
        }
        if (source.is(RADIATION)) {
            if (!settings.radiationEnabled()) return amount;
            double shield = suit.isPowered() || !settings.radiationRequiresPower()
                    ? settings.radiationShield() : settings.unpoweredShield();
            return amount * (float) (1.0 - shield);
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

    /**
     * Прячет надетую обычную броню на время, пока игрок в костюме.
     *
     * <p>Стопки сохраняются в самом игроке и возвращаются при выходе, поэтому
     * ничего не теряется. Пустые слоты остаются пустыми.
     *
     * @param player игрок
     * @param strip  true — снять и спрятать, false — вернуть
     */
    public static void setArmorHidden(ServerPlayer player, boolean strip) {
        if (strip) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST,
                    EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack worn = player.getItemBySlot(slot);
                if (!worn.isEmpty()) {
                    player.getInventory().armor.set(slot.getIndex(), ItemStack.EMPTY);
                    if (!player.getInventory().add(worn)) {
                        player.drop(worn, false);
                    }
                }
            }
        }
    }
}
