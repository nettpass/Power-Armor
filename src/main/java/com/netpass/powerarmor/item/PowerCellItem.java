package com.netpass.powerarmor.item;

import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.suit.SuitState;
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
 * Силовой элемент питания.
 *
 * Вставляется в заднее гнездо свободного костюма.
 */
public class PowerCellItem extends Item {

    /** Доля ёмкости, восполняемая элементом (0 — использовать значение из конфига). */
    private final float refillFraction;
    /** Фиксированное количество заряда (0 — использовать конфиг). */
    private final int refillAmount;

    public PowerCellItem(Properties properties) {
        this(properties, 0.0F, 0);
    }

    public PowerCellItem(Properties properties, float refillFraction, int refillAmount) {
        super(properties);
        this.refillFraction = refillFraction;
        this.refillAmount = refillAmount;
    }

    /** {@return сколько заряда даёт этот элемент при ёмкости {@code capacity}} */
    public int energyFor(ArmorSettings settings, int capacity) {
        if (refillAmount > 0) {
            return Math.min(capacity, refillAmount);
        }
        if (refillFraction == 0 && refillAmount == 0) return settings.energyPerCell();
        float fraction = refillFraction > 0.0F ? refillFraction : (float) settings.cellRefillFraction();
        return Math.max(1, Math.round(capacity * fraction));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            player.displayClientMessage(Component.translatable("message.powerarmor.rear_socket"), true);
        }
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        ArmorSettings settings = ArmorSettings.get();
        int fixed = refillAmount > 0 ? refillAmount : (refillFraction == 0 ? settings.cellRefillAmount() : 0);
        double fraction = refillFraction > 0 ? refillFraction : settings.cellRefillFraction();
        var charge = fixed > 0
                ? Component.translatable("tooltip.powerarmor.cell_fixed", fixed)
                : Component.translatable("tooltip.powerarmor.cell", Math.round(100 * fraction));
        tooltip.add(charge.withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.powerarmor.cell_hint").withStyle(ChatFormatting.DARK_GRAY));
        if (this == PAItems.FUSION_CORE.get()) {
            tooltip.add(Component.translatable("tooltip.powerarmor.fusion_core").withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("tooltip.powerarmor.fusion_durability")
                    .withStyle(ChatFormatting.GRAY));
        }
    }

    /** Максимальное количество прочности, восстанавливаемое ядром. */
    public int durabilityFor() {
        return this == PAItems.FUSION_CORE.get() ? 250 : 0;
    }

    /** {@return состояние костюма после использования элемента} */
    public SuitState apply(SuitState state, ArmorSettings settings, int capacity) {
        SuitState result = state
                .addEnergy(energyFor(settings, capacity), capacity);
        int repair = durabilityFor();
        if (repair > 0) {
            result = result.withDurability(Math.min(result.maxDurability(), result.durability() + repair));
        }
        return result;
    }
}
