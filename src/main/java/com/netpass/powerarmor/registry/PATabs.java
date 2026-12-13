package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.PowerArmor;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Творческая вкладка мода. */
public final class PATabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, PowerArmor.MOD_ID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("main",
            () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.powerarmor"))
                    .icon(() -> new ItemStack(PAItems.frame(SuitSeries.T60)))
                    .displayItems((parameters, output) -> {
                        for (var series : SuitSeries.values()) output.accept(PAItems.frame(series));
                        output.accept(PAItems.POWER_CELL.get());
                        output.accept(PAItems.ADVANCED.get());
                        output.accept(PAItems.ELITE.get());
                        output.accept(PAItems.FUSION_CORE.get());
                        output.accept(PAItems.DEPLETED_CORE.get());
                        output.accept(PAItems.SERVO_REPAIR_KIT.get());
                        output.accept(PAItems.STAND.get());
                        output.accept(PAItems.CHARGER.get());
                    })
                    .build());

    private PATabs() {
    }
}
