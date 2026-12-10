package com.netpass.powerarmor.item;

import com.netpass.powerarmor.config.ArmorSettings;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Ремкомплект сервоприводов — чинит прочность костюма.
 *
 * <p>Работает так же, как батарея: сначала ближайший костюм в мире, потом
 * каркас в инвентаре, потом надетый костюм.
 */
public class ServoRepairKitItem extends Item {

    /** Сколько прочности восстанавливает один комплект. */
    public static final int REPAIR_AMOUNT = 250;

    public ServoRepairKitItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            return InteractionResultHolder.sidedSuccess(stack, true);
        }
        if (com.netpass.powerarmor.suit.SuitActions.repairNearby(player, stack, hand)) {
            return InteractionResultHolder.consume(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.powerarmor.repair_kit", REPAIR_AMOUNT)
                .withStyle(ChatFormatting.GRAY));
        if (!ArmorSettings.get().allowRepair()) {
            tooltip.add(Component.translatable("tooltip.powerarmor.repair_disabled")
                    .withStyle(ChatFormatting.DARK_RED));
        }
    }
}
