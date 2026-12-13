package com.netpass.powerarmor.suit;

import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.item.PowerArmorFrameItem;
import com.netpass.powerarmor.registry.PADataComponents;
import com.netpass.powerarmor.registry.PAEntities;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.registry.PASounds;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Все переходы «игрок ↔ костюм» в одном месте.
 *
 * <p>Вход:
 * <ol>
 *   <li>ближайший костюм в мире — сесть в него;</li>
 *   <li>каркас в инвентаре или в руке — развернуть костюм вокруг игрока.</li>
 * </ol>
 *
 * <p>Выход: костюм покидает игрока, но не исчезает — под игроком появляется
 * сущность с тем же зарядом и прочностью. Если поставить костюм некуда
 * (потолок, вода), он остаётся у игрока в инвентаре каркасом.
 */
public final class SuitActions {

    /** Насколько далеко ищется ближайший костюм, блоки. */
    public static final double REACH = 4.0;

    private SuitActions() {
    }

    // ------------------------------------------------------------------
    // Поиск костюма
    // ------------------------------------------------------------------

    /**
     * Ищет костюм, на который смотрит игрок, а затем — ближайший в радиусе.
     *
     * @param player игрок
     * @return найденный костюм или {@code null}
     */
    public static PowerArmorEntity findSuit(Player player) {
        Level level = player.level();
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(REACH + 1.0));

        double bestDistance = Double.MAX_VALUE;
        PowerArmorEntity best = null;
        AABB box = player.getBoundingBox().inflate(REACH);
        List<PowerArmorEntity> suits = level.getEntitiesOfClass(PowerArmorEntity.class, box);
        for (PowerArmorEntity suit : suits) {
            if (!suit.isAlive() || suit.isRemoved()) {
                continue;
            }
            double distance = eye.distanceTo(suit.position().add(0, 1.0, 0));
            // Костюм в пределах прямой видимости — приоритетнее любого другого.
            BlockHitResult hit = level.clip(new ClipContext(eye, suit.getBoundingBox().getCenter(),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.MISS) continue;
            double score = distance;
            if (score < bestDistance) {
                bestDistance = score;
                best = suit;
            }
        }
        // Если луч всё же упёрся в блок, ближний костюм за стеной не считаем.
        BlockHitResult wall = level.clip(new ClipContext(eye, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (best != null && wall.getType() == HitResult.Type.BLOCK
                && DeckMotion.world(level, wall.getLocation()).distanceTo(eye) + 0.6 < eye.distanceTo(best.position())) {
            return null;
        }
        return best;
    }

    /** {@return каркас брони в руках или в инвентаре, либо {@code null}} */
    public static ItemStack findFrame(Player player) {
        ItemStack main = player.getMainHandItem();
        if (main.getItem() instanceof PowerArmorFrameItem) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        if (off.getItem() instanceof PowerArmorFrameItem) {
            return off;
        }
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.getItem() instanceof PowerArmorFrameItem) {
                return stack;
            }
        }
        return null;
    }

    /** {@return текущий костюм игрока, если он внутри} */
    public static PowerArmorEntity currentSuit(Player player) {
        PlayerSuitLink link = player.getData(com.netpass.powerarmor.registry.PAAttachments.SUIT_LINK);
        if (!link.riding() || !(player.level() instanceof ServerLevel server)) {
            return null;
        }
        var entity = server.getEntity(link.suit().orElseThrow());
        return entity instanceof PowerArmorEntity suit && suit.pilotedBy(player) ? suit : null;
    }

    // ------------------------------------------------------------------
    // Вход
    // ------------------------------------------------------------------

    /**
     * Вход: сначала в стоящий костюм, затем из каркаса в инвентаре.
     *
     * @param player игрок
     * @return true, если игрок оказался в костюме
     */
    public static boolean enterSuit(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel level)) {
            return false;
        }
        if (SuitPower.isWearing(player)) {
            return false;
        }
        PowerArmorEntity suit = findSuit(player);
        if (suit != null) {
            return enterSuit(serverPlayer, suit);
        }
        ItemStack frame = findFrame(player);
        if (frame == null) {
            return false;
        }
        return enterFromFrame(serverPlayer, level, frame);
    }

    /** Сажает игрока в указанный костюм. */
    public static boolean enterSuit(ServerPlayer player, PowerArmorEntity suit) {
        if (suit.isRemoved() || !suit.isAlive()) {
            return false;
        }
        if (SuitPower.isWearing(player)) {
            return false;
        }
        // Входить можно только в свободный костюм, иначе ванильный startRiding
        // молча высадит предыдущего игрока.
        if (suit.servicing()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.servicing"), true);
            return false;
        }
        if (suit.isOccupied()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.occupied")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        ArmorSettings settings = ArmorSettings.forModel(suit.series());
        if (!settings.enabled() || suit.getSuitState().durability() <= 0) return false;
        if (!suit.atRearSocket(player)) {
            player.displayClientMessage(Component.translatable("message.powerarmor.board_from_rear"), true);
            return false;
        }
        if (player.isPassenger() || !suit.rearClear(player)) {
            player.displayClientMessage(Component.translatable("message.powerarmor.rear_blocked"), true);
            return false;
        }
        if (suit.hatchMoving()) return false;
        if (!suit.isOpen()) {
            suit.moveParkedHatch(true);
            player.displayClientMessage(Component.translatable("message.powerarmor.opened"), true);
            return true;
        }
        var blocked = SuitProtection.incompatibleArmor(player);
        if (!blocked.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.remove_armor", blocked.getHoverName()), true);
            return false;
        }
        player.setData(com.netpass.powerarmor.registry.PAAttachments.SUIT_LINK,
                PlayerSuitLink.of(suit, settings.maxBattery()));
        suit.startBoarding(player, true);
        suit.level().playSound(null, suit.blockPosition(), PASounds.ENTER.get(), SoundSource.PLAYERS, 1F, .85F);
        return true;
    }

    /** Разворачивает костюм из каркаса прямо вокруг игрока. */
    private static boolean enterFromFrame(ServerPlayer player, ServerLevel level, ItemStack frame) {
        ArmorSettings settings = ArmorSettings.forFrame(frame);
        SuitState state = SuitState.of(frame, settings);
        if (state.durability() <= 0) {
            player.displayClientMessage(Component.translatable("message.powerarmor.broken_frame")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return false;
        }
        PowerArmorEntity suit = PowerArmorFrameItem.createSuit(frame, level);
        if (suit == null) {
            return false;
        }
        Vec3 placement = player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(1.4));
        suit.moveTo(placement.x, placement.y, placement.z, player.getYRot(), 0.0F);
        if (!level.noCollision(suit, suit.getBoundingBox()) || !DeckMotion.clear(level, suit.getBoundingBox())) return false;
        suit.setSuitState(state);
        suit.setYRot(player.getYRot());
        if (!settings.enabled() || !level.addFreshEntity(suit)) return false;
        if (!enterSuit(player, suit)) {
            suit.discard();
            return false;
        }
        if (!player.getAbilities().instabuild) frame.shrink(1);
        return true;
    }

    /**
     * Вход в уже стоящий костюм.
     *
     * <p>Вызывается из сущности, когда игрок щёлкнул по ней правой кнопкой.
     *
     * @param player игрок
     * @param suit   костюм
     * @return true, если игрок оказался внутри
     */
    public static boolean enterFromFrame(Player player, PowerArmorEntity suit) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        return enterSuit(serverPlayer, suit);
    }

    // ------------------------------------------------------------------
    // Выход
    // ------------------------------------------------------------------

    /**
     * Выход из костюма: костюм остаётся стоять там, где стоял игрок.
     *
     * @param player игрок
     * @return true, если игрок вышел из костюма
     */
    public static boolean exitSuit(Player player) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        PowerArmorEntity suit = currentSuit(player);
        if (suit == null) {
            SuitBody.resize(player, false);
            // Ссылка есть, а сущности нет (например, её удалили) — просто чистим.
            if (SuitPower.isWearing(player)) {
                SuitAttributes.clear(player);
                player.setData(com.netpass.powerarmor.registry.PAAttachments.SUIT_LINK, PlayerSuitLink.NONE);
            }
            return false;
        }
        if (suit.transitioning()) return false;
        suit.moveTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), 0);
        AABB body = SuitBody.standing().makeBoundingBox(player.position()).deflate(1.0E-6);
        if (!suit.rearClear(player) || !player.level().noCollision(player, body)
                || !DeckMotion.clear(player.level(), body)) {
            player.displayClientMessage(Component.translatable("message.powerarmor.rear_blocked"), true);
            return false;
        }
        SuitAttributes.clear(player);
        SuitPowerTick.forget(player.getUUID());
        suit.startBoarding(serverPlayer, false);
        suit.level().playSound(null, suit.blockPosition(), PASounds.EXIT.get(), SoundSource.PLAYERS, 1F, .85F);
        return true;
    }

    public static void finishBoarding(ServerPlayer pilot, PowerArmorEntity suit, boolean entered) {
        suit.endBoarding();
        Vec3 feet = entered ? suit.position() : suit.boardingFeet(0);
        pilot.connection.teleport(feet.x, feet.y, feet.z, suit.getYRot(), 0);
        if (entered) {
            SuitBody.resize(pilot, true);
            SuitAttributes.apply(pilot, ArmorSettings.forModel(suit.series()), suit.getSuitState(), true);
        } else {
            release(pilot, suit);
        }
        pilot.displayClientMessage(Component.translatable(entered ? "message.powerarmor.entered" : "message.powerarmor.exited"), true);
    }

    public static void release(ServerPlayer pilot, PowerArmorEntity suit) {
        SuitBody.resize(pilot, false);
        suit.endBoarding();
        suit.setPilot(null);
        suit.setEquipmentBlocked(false);
        suit.setOpen(true);
        SuitAttributes.clear(pilot);
        SuitPowerTick.forget(pilot.getUUID());
        pilot.setData(com.netpass.powerarmor.registry.PAAttachments.SUIT_LINK, PlayerSuitLink.NONE);
    }

    // ------------------------------------------------------------------
    // Батареи и ремонт
    // ------------------------------------------------------------------

    public static boolean chargeSuit(Player player, PowerArmorEntity suit, ItemStack cell, InteractionHand hand) {
        if (!(cell.getItem() instanceof com.netpass.powerarmor.item.PowerCellItem powerCell)) return false;
        if (suit.isOpen() || suit.hatchMoving()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.close_for_core"), true);
            return false;
        }
        if (suit.isOccupied() || !suit.aimingAtSocket(player)) {
            player.displayClientMessage(Component.translatable("message.powerarmor.rear_socket"), true);
            return false;
        }
        if (suit.servicing()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.servicing"), true);
            return false;
        }
        if (suit.depleted()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.extract_first"), true);
            return false;
        }
        ArmorSettings settings = ArmorSettings.forModel(suit.series());
        int capacity = settings.maxBattery();
        SuitState before = suit.getSuitState();
        SuitState after = powerCell.apply(before, settings, capacity);
        if (after.energy() == before.energy() && after.durability() == before.durability()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.battery_full")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        suit.startService(cell.is(PAItems.FUSION_CORE.get()), player, hand);
        consumeCell(player, cell, hand);
        player.swing(hand, true);
        player.displayClientMessage(Component.translatable("message.powerarmor.inserting"), true);
        return true;
    }

    /** Чинит ближайший костюм или каркас ремкомплектом. */
    public static boolean repairNearby(Player player, ItemStack kit, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return false;
        }
        ArmorSettings settings = ArmorSettings.get();
        if (!settings.allowRepair()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.repair_disabled")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return false;
        }
        PowerArmorEntity suit = SuitPower.isWearing(player) ? currentSuit(player) : findSuit(player);
        if (suit != null) {
            return repairSuit(player, suit, kit, hand);
        }
        ItemStack frame = findFrame(player);
        if (frame != null) {
            SuitState before = SuitState.of(frame, ArmorSettings.forFrame(frame));
            if (before.durability() >= before.maxDurability()) {
                player.displayClientMessage(Component.translatable("message.powerarmor.repair_full")
                        .withStyle(ChatFormatting.GRAY), true);
                return false;
            }
            frame.set(PADataComponents.SUIT_STATE, before.withDurability(before.durability()
                    + com.netpass.powerarmor.item.ServoRepairKitItem.REPAIR_AMOUNT));
            player.level().playSound(null, player.blockPosition(),
                    net.minecraft.sounds.SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.8F, 1.4F);
            consumeCell(player, kit, hand);
            return true;
        }
        player.displayClientMessage(Component.translatable("message.powerarmor.battery_no_target")
                .withStyle(ChatFormatting.GRAY), true);
        return false;
    }

    public static boolean repairSuit(Player player, PowerArmorEntity suit, ItemStack kit, InteractionHand hand) {
        if (!ArmorSettings.get().allowRepair()) return false;
        SuitState before = suit.getSuitState();
        if (before.durability() >= before.maxDurability()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.repair_full")
                    .withStyle(ChatFormatting.GRAY), true);
            return false;
        }
        suit.setSuitState(before.withDurability(before.durability()
                + com.netpass.powerarmor.item.ServoRepairKitItem.REPAIR_AMOUNT));
        suit.level().playSound(null, suit.blockPosition(),
                net.minecraft.sounds.SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.8F, 1.4F);
        consumeCell(player, kit, hand);
        return true;
    }

    private static void consumeCell(Player player, ItemStack stack, InteractionHand hand) {
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
    }

    /** {@return true, если у игрока в инвентаре есть каркас} */
    public static boolean hasFrame(Player player) {
        return findFrame(player) != null;
    }

    /** {@return стек каркаса, созданный с настройками по умолчанию} */
    public static ItemStack newFrame() {
        return PowerArmorFrameItem.create(ArmorSettings.get());
    }

    static {
        // Ссылка на класс-логгер, чтобы ошибки создания костюма попадали в общий лог.
        PowerArmor.LOGGER.debug("SuitActions готов");
    }
}
