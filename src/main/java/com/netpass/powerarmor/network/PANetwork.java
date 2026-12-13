package com.netpass.powerarmor.network;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.menu.PowerArmorMenu;
import com.netpass.powerarmor.suit.SuitActions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Регистрация и обработка сетевых пакетов. */
@EventBusSubscriber(modid = PowerArmor.MOD_ID)
public final class PANetwork {

    private PANetwork() {
    }

    /** Регистрирует пакеты. */
    @SubscribeEvent
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("7");
        registrar.playToClient(ModelPayload.TYPE, ModelPayload.CODEC,
                (payload, context) -> com.netpass.powerarmor.suit.ModelStyle.setTall(payload.tall()));
        registrar.playToServer(SuitActionPayload.TYPE, SuitActionPayload.STREAM_CODEC,
                PANetwork::handleOnServer);
    }

    private static void handleOnServer(SuitActionPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        switch (payload.action()) {
            case SuitActionPayload.TOGGLE -> {
                if (com.netpass.powerarmor.suit.SuitPower.isWearing(player)) {
                    SuitActions.exitSuit(player);
                } else {
                    SuitActions.enterSuit(player);
                }
            }
            case SuitActionPayload.OPEN_MENU -> openMenu(player);
            default -> PowerArmor.LOGGER.warn("Неизвестное действие костюма: {}", payload.action());
        }
    }

    /** Открывает меню костюма, в котором стоит или был игрок. */
    private static void openMenu(ServerPlayer player) {
        PowerArmorEntity suit = SuitActions.currentSuit(player);
        if (suit == null) {
            suit = SuitActions.findSuit(player);
        }
        if (suit == null) {
            player.displayClientMessage(Component.translatable("message.powerarmor.no_suit"),
                    true);
            return;
        }
        final PowerArmorEntity target = suit;
        player.openMenu(new net.minecraft.world.SimpleMenuProvider(
                (containerId, inventory, ignored) -> new PowerArmorMenu(containerId, inventory,
                        target.getUUID(), player.level()),
                Component.translatable("container.powerarmor.suit")),
                buf -> buf.writeUUID(target.getUUID()));
    }

    /** Отправляет намерение с клиента на сервер. */
    public static void sendAction(int action) {
        PacketDistributor.sendToServer(new SuitActionPayload(action));
    }
}
