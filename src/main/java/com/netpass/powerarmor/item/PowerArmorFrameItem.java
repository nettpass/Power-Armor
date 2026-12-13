package com.netpass.powerarmor.item;

import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.registry.PAEntities;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.suit.SuitState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Каркас силовой брони — костюм в инвентаре.
 *
 * <p>ПКМ по земле ставит костюм на землю: в мире появляется сущность, в
 * которой есть и модель, и заряд, и прочность. Дальше игрок садится в неё.
 *
 * <p>ПКМ в воздухе сдвигает каркас в левую руку, чтобы не мешать есть и пить
 * с зажатой правой кнопкой.
 */
public class PowerArmorFrameItem extends Item {

    private final SuitSeries series;

    public PowerArmorFrameItem(Properties properties, SuitSeries series) {
        super(properties);
        this.series = series;
    }

    public SuitSeries series() {
        return series;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        if (player == null) {
            return InteractionResult.PASS;
        }
        if (level.isClientSide) {
            return InteractionResult.SUCCESS;
        }

        var clicked = context.getClickedPos();
        var base = level.getBlockState(clicked);
        boolean stand = base.is(com.netpass.powerarmor.registry.Workshops.STAND.get());
        var feet = stand ? Vec3.atBottomCenterOf(clicked).add(0, .125, 0)
                : Vec3.atBottomCenterOf(clicked.relative(context.getClickedFace()));
        float yaw = stand ? base.getValue(com.netpass.powerarmor.block.StandBlock.FACING).toYRot() : player.getYRot();
        var placement = DeckMotion.placement(level, clicked, feet, yaw);
        Vec3 position = placement.feet();
        var suit = createSuit(stack, level);
        if (suit == null) {
            return InteractionResult.FAIL;
        }
        ArmorSettings settings = ArmorSettings.forFrame(stack);
        SuitState state = SuitState.of(stack, settings);
        if (state.durability() <= 0) {
            player.displayClientMessage(Component.translatable("message.powerarmor.broken_frame")
                    .withStyle(ChatFormatting.DARK_RED), true);
            return InteractionResult.FAIL;
        }
        suit.moveTo(position.x, position.y, position.z,
                placement.yaw(), 0.0F);
        suit.setSuitState(state);
        if (!level.getEntitiesOfClass(com.netpass.powerarmor.entity.PowerArmorEntity.class, suit.getBoundingBox()).isEmpty()
                || !level.noCollision(suit, suit.getBoundingBox()) || !DeckMotion.clear(level, suit.getBoundingBox())) {
            // Место занято — костюм не влезает, предмет не тратится.
            player.displayClientMessage(Component.translatable("message.powerarmor.no_room")
                    .withStyle(ChatFormatting.RED), true);
            suit.discard();
            return InteractionResult.FAIL;
        }
        if (!level.addFreshEntity(suit)) return InteractionResult.FAIL;
        ((ServerLevel) level).sendParticles(ParticleTypes.POOF,
                position.x, position.y + 0.6, position.z, 12, 0.4, 0.7, 0.4, 0.02);
        level.playSound(null, suit.blockPosition(), com.netpass.powerarmor.registry.PASounds.ENTER.get(),
                SoundSource.PLAYERS, 0.8F, 0.85F);
        if (!player.getAbilities().instabuild) {
            stack.shrink(1);
        }
        return InteractionResult.CONSUME;
    }

    public static com.netpass.powerarmor.entity.PowerArmorEntity createSuit(ItemStack frame, Level level) {
        var suit = PAEntities.suit(((PowerArmorFrameItem) frame.getItem()).series()).create(level);
        if (suit != null) suit.loadFrame(frame);
        return suit;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        // ПКМ в воздухе — просто переносит каркас в другую руку.
        InteractionHand other = hand == InteractionHand.MAIN_HAND
                ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack otherStack = player.getItemInHand(other);
        if (!otherStack.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.powerarmor.hands_busy")
                    .withStyle(ChatFormatting.GRAY), true);
            return InteractionResultHolder.fail(stack);
        }
        player.setItemInHand(other, stack.copy());
        player.setItemInHand(hand, ItemStack.EMPTY);
        return InteractionResultHolder.success(ItemStack.EMPTY);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        ArmorSettings settings = ArmorSettings.forFrame(stack);
        SuitState state = SuitState.of(stack, settings);
        var battery = com.netpass.powerarmor.suit.Battery.inFrame(stack);
        tooltip.add(battery.tier() == 0 ? Component.translatable("hud.powerarmor.no_core") : state.batteryLine(battery.capacity()));
        if (battery.tier() != 0) tooltip.add(Component.translatable("tooltip.powerarmor.level",
                Component.translatable("tooltip.powerarmor.tier_" + battery.tier()), battery.energy(), battery.capacity())
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.powerarmor.frame_durability",
                        state.durability(), state.maxDurability())
                .withStyle(state.durabilityFraction() < 0.3F ? ChatFormatting.DARK_RED : ChatFormatting.DARK_GRAY));
        tooltip.add(Component.translatable("tooltip.powerarmor.frame_place").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.powerarmor.frame_stats",
                        settings.speedMultiplier(),
                        Math.round(settings.damageReduction() * 100.0),
                        java.math.BigDecimal.valueOf(settings.radiationShield()).movePointRight(2).stripTrailingZeros().toPlainString())
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.powerarmor.frame_open").withStyle(ChatFormatting.DARK_GRAY));
    }

    /** {@return каркас с заданным состоянием} */
    public static ItemStack create(ArmorSettings settings) {
        ItemStack stack = new ItemStack(PAItems.frame(SuitSeries.T60));
        stack.set(com.netpass.powerarmor.registry.PADataComponents.SUIT_STATE,
                SuitState.fresh(settings.maxBattery(), settings.maxDurability()));
        return stack;
    }
}
