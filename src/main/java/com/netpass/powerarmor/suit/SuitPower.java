package com.netpass.powerarmor.suit;

import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.registry.PAAttachments;
import net.minecraft.world.entity.player.Player;

/** Чтение ссылки игрока на костюм и простые проверки состояния. */
public final class SuitPower {

    private SuitPower() {
    }

    /** {@return true, если игрок сейчас в костюме} */
    public static boolean isWearing(Player player) {
        PlayerSuitLink link = player.getData(PAAttachments.SUIT_LINK);
        return link.riding();
    }

    /** {@return true, если в костюме есть заряд} */
    public static boolean isPowered(Player player) {
        PlayerSuitLink link = player.getData(PAAttachments.SUIT_LINK);
        return link.riding() && link.energy() > 0;
    }

    /** {@return ссылка игрока на костюм} */
    public static PlayerSuitLink link(Player player) {
        return player.getData(PAAttachments.SUIT_LINK);
    }

    /**
     * {@return true, если игрок в разряженном костюме}
     *
     * <p>Разряженный костюм теряет прибавку к скорости и использует пассивную защиту.
     */
    public static boolean isDepleted(Player player) {
        PlayerSuitLink link = link(player);
        return link.riding() && link.energy() <= 0;
    }

    /** {@return множитель скорости с учётом заряда} */
    public static double speedFactor(Player player, ArmorSettings settings) {
        if (!isWearing(player) || !settings.enabled()) {
            return 1.0;
        }
        if (!isDepleted(player)) return settings.speedMultiplier();
        if (SuitAttributes.locked(player)) return 0.0;
        return Math.min(1.0, settings.speedMultiplier()) * SuitAttributes.emergencyFactor(player);
    }
}
