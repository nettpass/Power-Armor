package com.netpass.powerarmor.client;

import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.client.render.PowerArmorRenderer;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.PAEntities;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.registry.PATabs;
import net.minecraft.client.renderer.item.ItemProperties;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/**
 * Клиентская инициализация рендера.
 *
 * <p>Два режима отрисовки одного и того же костюма:
 * <ol>
 *   <li>костюм стоит в мире — обычный {@link PowerArmorRenderer};</li>
 *   <li>игрок внутри — ванильная модель игрока не рисуется, а на её месте
 *       рисуется костюм. Для всех остальных игрок выглядит как силовая броня.</li>
 * </ol>
 */
@EventBusSubscriber(modid = PowerArmor.MOD_ID, value = Dist.CLIENT)
public final class PAClientSetup {

    private PAClientSetup() {
    }

    @SubscribeEvent
    public static void registerTabIcon(FMLClientSetupEvent event) {
        // Only the tab's cached stack gets the helmet. All usable frames keep their own model.
        event.enqueueWork(() -> ItemProperties.register(PAItems.frame(SuitSeries.T60), PowerArmor.id("tab_icon"),
                (stack, level, player, seed) -> stack == PATabs.MAIN.get().getIconItem() ? 1F : 0F));
    }

    /** Регистрирует рендерер сущности. */
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        for (var series : SuitSeries.values()) event.registerEntityRenderer(PAEntities.suit(series), PowerArmorRenderer::new);
    }

    /** Сбрасывает кэш ассетов при перезагрузке ресурсов. */
    @SubscribeEvent
    public static void onReload(net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((preparationBarrier, resourceManager, preparationsProfiler, reloadProfiler,
                                      backgroundExecutor, gameExecutor) -> {
            return preparationBarrier.wait(null).thenRunAsync(
                    com.netpass.powerarmor.client.anim.SuitAssets::invalidate, gameExecutor);
        });

    }
}
