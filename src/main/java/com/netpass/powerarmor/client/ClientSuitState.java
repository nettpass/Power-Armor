package com.netpass.powerarmor.client;

import com.netpass.powerarmor.registry.PAAttachments;
import com.netpass.powerarmor.suit.PlayerSuitLink;
import net.minecraft.world.entity.player.Player;

/**
 * Клиентское состояние «игрок в костюме».
 *
 * <p>Данные приходят из вложения {@code suit_link}, которое сервер
 * синхронизирует всем клиентам, поэтому здесь нет своих пакетов.
 */
public final class ClientSuitState {

    private ClientSuitState() {
    }

    /** {@return true, если игрок сейчас в костюме} */
    public static boolean isWearing(Player player) {
        if (player == null) {
            return false;
        }
        try {
            PlayerSuitLink link = player.getData(PAAttachments.SUIT_LINK);
            return link.riding();
        } catch (RuntimeException error) {
            // Вложение может быть недоступно очень рано, до регистрации.
            return false;
        }
    }

    /** {@return ссылка на костюм игрока} */
    public static PlayerSuitLink link(Player player) {
        return player.getData(PAAttachments.SUIT_LINK);
    }
}
