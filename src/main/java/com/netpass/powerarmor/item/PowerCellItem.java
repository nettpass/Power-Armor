package com.netpass.powerarmor.item;

import com.netpass.powerarmor.suit.Battery;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import java.util.List;

public class PowerCellItem extends Item {
    public final int tier;
    public PowerCellItem(Properties properties, int tier) {
        super(properties);
        this.tier = tier;
    }

    @Override public boolean isBarVisible(ItemStack stack) {
        var b = Battery.from(stack);
        return b.energy() < b.capacity();
    }

    @Override public int getBarWidth(ItemStack stack) {
        var b = Battery.from(stack);
        return Math.round(13f*b.energy()/Math.max(1,b.capacity()));
    }

    @Override public int getBarColor(ItemStack stack) { return tier == Battery.FUSION ? 0xffb630 : 0x64dcab; }

    public static void describe(ItemStack stack, List<Component> tooltip) {
        var b = Battery.from(stack);
        tooltip.add(Component.translatable("tooltip.powerarmor.level", Component.translatable(
                "tooltip.powerarmor.tier_" + b.tier()), b.energy(), b.capacity()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable(b.rechargeable() ? "tooltip.powerarmor.rechargeable" :
                "tooltip.powerarmor.fusion_core").withStyle(ChatFormatting.GRAY));
        if (b.newFusion()) tooltip.add(Component.translatable("tooltip.powerarmor.fusion_durability").withStyle(ChatFormatting.GOLD));
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        describe(stack,tooltip);
        tooltip.add(Component.translatable("tooltip.powerarmor.cell_hint").withStyle(ChatFormatting.DARK_GRAY));
    }

    public static final class Depleted extends Item {
        public Depleted(Properties properties) { super(properties); }
        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            describe(stack,tooltip);
        }
    }
}
