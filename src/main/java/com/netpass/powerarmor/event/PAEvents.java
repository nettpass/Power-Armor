package com.netpass.powerarmor.event;

import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.PAAttachments;
import com.netpass.powerarmor.suit.PlayerSuitLink;
import com.netpass.powerarmor.suit.SuitBody;
import net.minecraft.world.entity.animal.Animal;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import com.netpass.powerarmor.suit.SuitActions;
import com.netpass.powerarmor.suit.SuitAttributes;
import com.netpass.powerarmor.suit.SuitPowerTick;
import com.netpass.powerarmor.suit.SuitProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Серверные события: тик костюма, урон, вход и выход, смерть.
 *
 * <p>Это единственное место, где костюм «живёт»: остальные классы —
 * чистые функции или данные.
 */
public final class PAEvents {

    /** Единственный экземпляр обработчика. */
    public static final PAEvents INSTANCE = new PAEvents();

    private PAEvents() {
    }

    @SubscribeEvent
    public void onMount(EntityMountEvent event) {
        if (event.isMounting() && event.getEntityMounting() instanceof Player player
                && event.getEntityBeingMounted() instanceof Animal
                && player.getData(PAAttachments.SUIT_LINK).riding()) {
            event.setCanceled(true);
        }
    }

    /**
     * Тик костюма: расход заряда и поддержание ссылки на сущность.
     *
     * <p>Синхронизация вложения идёт только при реальном изменении заряда —
     * NeoForge пересылает вложение, только если значение отличается.
     */
    @SubscribeEvent
    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PlayerSuitLink link = player.getData(PAAttachments.SUIT_LINK);
        if (!link.riding()) {
            return;
        }
        PowerArmorEntity suit = SuitActions.currentSuit(player);
        if (suit == null) {
            // Костюм пропал — снимаем ссылку, иначе игрок останется «в невидимой броне».
            SuitBody.resize(player, false);
            player.setData(PAAttachments.SUIT_LINK, PlayerSuitLink.NONE);
            SuitAttributes.clear(player);
            return;
        }
        if (suit.transitioning()) return;
        SuitBody.resize(player, true);
        var blocked = SuitProtection.incompatibleArmor(player);
        if (!blocked.isEmpty()) {
            if (!suit.equipmentBlocked()) {
                SuitAttributes.clear(player);
                suit.setEquipmentBlocked(true);
            }
            if (SuitActions.exitSuit(player)) {
                player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.powerarmor.remove_armor", blocked.getHoverName()), true);
            }
            return;
        }
        if (suit.equipmentBlocked()) {
            suit.setEquipmentBlocked(false);
            SuitAttributes.apply(player, com.netpass.powerarmor.config.ArmorSettings.forModel(suit.series()),
                    suit.getSuitState(), true);
        }
        SuitPowerTick.tick(player, suit);
        var settings = com.netpass.powerarmor.config.ArmorSettings.forModel(suit.series());
        SuitAttributes.updateSprint(player, settings, suit.isPowered());
        if (link.energy() != suit.getSuitState().energy() || link.capacity() != settings.maxBattery()
                || link.coreInstalled() != suit.coreInstalled()) {
            player.setData(PAAttachments.SUIT_LINK, PlayerSuitLink.of(suit, settings.maxBattery()));
        }
    }

    /** Защита костюма: снижает урон и тратит прочность. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().isClientSide) {
            return;
        }
        PowerArmorEntity suit = SuitActions.currentSuit(player);
        if (suit == null) {
            return;
        }
        if (suit.transitioning()) return;
        if (!SuitProtection.incompatibleArmor(player).isEmpty()) return;
        DamageSource source = event.getSource();
        float after = SuitProtection.mitigate(player, suit, source, event.getAmount());
        event.setAmount(after);
        if (after <= 0.0F) {
            event.setCanceled(true);
        }
    }

    /** Прыжок списывает отдельную порцию энергии. */
    @SubscribeEvent
    public void onLivingJump(LivingEvent.LivingJumpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        PowerArmorEntity suit = SuitActions.currentSuit(player);
        if (suit != null && !suit.equipmentBlocked()) {
            SuitPowerTick.onJump(player, suit);
        }
    }

    /**
     * Приседание + ПКМ по предмету в руке входит в костюм из инвентаря.
     *
     * <p>Это удобный путь для тех, у кого каркас лежит в рюкзаке: не нужно
     * ставить его на землю, чтобы сесть внутрь.
     */
    @SubscribeEvent
    public void onShiftRightClick(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (!player.isShiftKeyDown() || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }
        if (!(event.getItemStack().getItem() instanceof com.netpass.powerarmor.item.PowerArmorFrameItem)) {
            return;
        }
        if (SuitActions.enterSuit(serverPlayer)) {
            event.setCanceled(true);
        }
    }

    /** Выход из мира: убираем накопленную дробь заряда. */
    @SubscribeEvent
    public void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            var suit = SuitActions.currentSuit(player);
            if (suit != null) {
                var rear = suit.boardingFeet(0);
                if (suit.rearClear(player)) player.setPos(rear);
                SuitActions.release(player, suit);
            }
            SuitPowerTick.forget(player.getUUID());
        }
    }

    /**
     * Возрождение после смерти: костюм остаётся в мире, игрок встаёт пешком.
     */
    @SubscribeEvent
    public void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SuitBody.resize(player, false);
            player.setData(PAAttachments.SUIT_LINK, PlayerSuitLink.NONE);
            SuitAttributes.clear(player);
        }
    }

    /** Переход в другое измерение ломает связь «игрок — сущность». */
    @SubscribeEvent
    public void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            SuitAttributes.clear(player);
            SuitBody.resize(player, false);
            player.setData(PAAttachments.SUIT_LINK, PlayerSuitLink.NONE);
        }
    }
}
