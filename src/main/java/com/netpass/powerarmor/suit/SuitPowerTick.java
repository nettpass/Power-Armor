package com.netpass.powerarmor.suit;

import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.PAAttachments;
import com.netpass.powerarmor.registry.PASounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * Расход заряда костюма.
 *
 * <p>Модель как в Fallout: костюм ест энергию постоянно, а при движении —
 * заметно больше. Дополнительно списывается энергия за каждый пройденный блок
 * и за каждый прыжок, поэтому долгий марафон «съедает» батарею быстрее, чем
 * стояние в укрытии.
 *
 * <p>Дроби накапливаются в костюме: без этого при расходе 0.05 в
 * секунду целые единицы заряда никогда не списывались бы.
 */
public final class SuitPowerTick {

    /** Положение игрока относительно палубы или мира на прошлом тике. */
    private static final java.util.Map<java.util.UUID, DeckMotion.Travel> LAST_POSITION = new java.util.HashMap<>();

    private SuitPowerTick() {
    }

    /**
     * Списывает энергию за тик.
     *
     * @param player игрок в костюме
     * @param suit   сущность костюма
     */
    public static void tick(ServerPlayer player, PowerArmorEntity suit) {
        ArmorSettings settings = ArmorSettings.forModel(suit.series());
        if (!settings.enabled() || suit.getSuitState().energy() <= 0) {
            return;
        }
        SuitState state = suit.getSuitState();

        Vec3 motion = LAST_POSITION.computeIfAbsent(player.getUUID(), id -> new DeckMotion.Travel()).sample(player);
        double horizontal = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        boolean moving = horizontal > 0.02 || Math.abs(motion.y) > 0.05;

        double drain = moving ? settings.batteryMoving() : settings.batteryIdle();
        // Пройденный путь за тик — второй источник расхода.
        drain += horizontal * 20.0 * settings.batteryPerBlock();
        drain /= 20.0;

        int spent = suit.consumeFraction(drain);

        if (spent > 0) {
            int before = state.energy();
            state = state.withEnergy(before - spent);
            suit.setSuitState(state);
            if (before > 0 && state.energy() == 0) {
                onDepleted(player, suit);
            }
        }
    }

    /** Списание за прыжок. */
    public static void onJump(ServerPlayer player, PowerArmorEntity suit) {
        ArmorSettings settings = ArmorSettings.forModel(suit.series());
        if (!settings.enabled()) {
            return;
        }
        SuitState state = suit.getSuitState();
        if (state.energy() <= 0) {
            return;
        }
        int cost = suit.consumeFraction(settings.batteryPerJump());
        suit.setSuitState(state.withEnergy(state.energy() - cost));
        // Сообщение о разряде должно появляться и при расходе последней единицы на прыжок.
        if (suit.depleted()) onDepleted(player, suit);
    }

    private static void onDepleted(ServerPlayer player, PowerArmorEntity suit) {
        ArmorSettings settings = ArmorSettings.forModel(suit.series());
        SuitAttributes.apply(player, settings, suit.getSuitState(), true);
        player.displayClientMessage(
                net.minecraft.network.chat.Component.translatable("message.powerarmor.depleted")
                        .withStyle(net.minecraft.ChatFormatting.RED), true);
        if (player.level() instanceof ServerLevel level) {
            level.playSound(null, player.blockPosition(), PASounds.LOW_POWER.get(), SoundSource.PLAYERS,
                    1.0F, 0.8F);
        }
    }

    /** Убирает накопленную дробь, когда игрок выходит из костюма. */
    public static void forget(java.util.UUID playerId) {
        LAST_POSITION.remove(playerId);
    }
}
