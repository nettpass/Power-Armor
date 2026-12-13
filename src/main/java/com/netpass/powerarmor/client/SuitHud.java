package com.netpass.powerarmor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.suit.PlayerSuitLink;
import com.netpass.powerarmor.suit.SuitAttributes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * Индикатор заряда над хотбаром — «лампочки» как у Пип-Боя.
 *
 * <p>Показывает долю заряда, низкий заряд мигает красным. Выключается в
 * конфигурации ({@code client.show_battery_hud}).
 */
@EventBusSubscriber(modid = com.netpass.powerarmor.PowerArmor.MOD_ID, value = Dist.CLIENT)
public final class SuitHud {

    private static final int BAR_WIDTH = 96;
    private static final int BAR_HEIGHT = 6;

    private SuitHud() {
    }

    /** Рисует шкалу заряда. */
    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.options.hideGui) {
            return;
        }
        if (minecraft.hitResult instanceof net.minecraft.world.phys.BlockHitResult block && minecraft.level != null
                && minecraft.level.getBlockEntity(block.getBlockPos()) instanceof com.netpass.powerarmor.block.Charger charger) {
            var gui = event.getGuiGraphics();
            gui.drawCenteredString(minecraft.font, charger.status(), gui.guiWidth()/2, gui.guiHeight()/2 + 16, 0xffb2f6e4);
        }
        if (minecraft.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit
                && hit.getEntity() instanceof com.netpass.powerarmor.entity.PowerArmorEntity suit
                && !suit.isOccupied() && suit.atRearSocket(player)) {
            boolean hasCore = player.getMainHandItem().getItem() instanceof com.netpass.powerarmor.item.PowerCellItem
                    || player.getOffhandItem().getItem() instanceof com.netpass.powerarmor.item.PowerCellItem;
            String key = null;
            boolean free = player.getMainHandItem().isEmpty();
            boolean socket = !suit.isOpen() && !suit.hatchMoving() && suit.aimingAtSocket(player);
            if (suit.removing()) key = "hud.powerarmor.removing";
            else if (suit.readyToLock() && socket) key = "hud.powerarmor.lock";
            else if (!suit.servicing() && !suit.hatchMoving()) {
                if (suit.depleted()) {
                    if (!free) key = "hud.powerarmor.free_hand";
                    else if (suit.isOpen()) key = "hud.powerarmor.close_for_extraction";
                    else key = socket || player.isShiftKeyDown() ? "hud.powerarmor.extract" : "hud.powerarmor.extract_rear";
                } else if (suit.coreInstalled() && !suit.isOpen() && (socket || player.isShiftKeyDown())) {
                    key = free ? "hud.powerarmor.extract_rear" : "hud.powerarmor.free_hand";
                } else if (socket && hasCore && !(free && player.isShiftKeyDown())) {
                    key = "hud.powerarmor.insert";
                } else if (socket && !suit.coreInstalled()) {
                    key = "message.powerarmor.empty_socket";
                } else if (free && !hasCore && (suit.isOpen() || !player.isShiftKeyDown())) {
                    key = suit.isOpen() ? (player.isShiftKeyDown() ? "hud.powerarmor.close" : "hud.powerarmor.board")
                            : "hud.powerarmor.open";
                }
            }
            if (key != null) {
                var prompt = net.minecraft.network.chat.Component.translatable(
                        key,
                        minecraft.options.keyUse.getTranslatedKeyMessage(), minecraft.options.keyShift.getTranslatedKeyMessage());
                var gui = event.getGuiGraphics();
                gui.drawCenteredString(minecraft.font, prompt, gui.guiWidth() / 2, gui.guiHeight() / 2 + 17, 0xFFE8B0);
            }
        }
        ArmorSettings settings = ArmorSettings.get();
        if (!settings.showBatteryHud()) {
            return;
        }
        PlayerSuitLink link = ClientSuitState.link(player);
        if (!link.riding()) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        int screenWidth = graphics.guiWidth();
        int screenHeight = graphics.guiHeight();
        int x = 10 + settings.hudX();
        int y = screenHeight - 20 + settings.hudY();

        float fraction = link.fraction();
        boolean low = fraction <= settings.lowPowerThreshold();
        // При низком заряде шкала мигает: предупреждение видно без звука.
        boolean blink = settings.lowPowerWarning() && low && (System.currentTimeMillis() / 400L) % 2 == 0;

        int filled = link.energy() > 0 ? Math.max(1, Math.round(BAR_WIDTH * fraction)) : 0;
        int border = 0xFF101210;
        int back = 0xC020221C;
        int color = blink ? 0xFFFF3A2A : (low ? 0xFFFF8A2A : 0xFFB9FF8A);

        graphics.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y + BAR_HEIGHT + 1, border);
        graphics.fill(x, y, x + BAR_WIDTH, y + BAR_HEIGHT, back);
        graphics.fill(x, y, x + filled, y + BAR_HEIGHT, color);
        // Деления шкалы, чтобы заряд читался как сегменты реактора.
        for (int i = 1; i < 8; i++) {
            int segment = x + BAR_WIDTH * i / 8;
            graphics.fill(segment, y, segment + 1, y + BAR_HEIGHT, 0x60000000);
        }
        String label = link.coreInstalled() ? "⚡ " + com.netpass.powerarmor.suit.SuitState.chargePercent(fraction) + "%"
                : net.minecraft.network.chat.Component.translatable("hud.powerarmor.no_core").getString();
        if (link.energy() == 0) {
            var mode = SuitAttributes.locked(player)
                    ? net.minecraft.network.chat.Component.translatable("hud.powerarmor.locked",
                            PAKeys.TOGGLE_SUIT.getTranslatedKeyMessage())
                    : SuitAttributes.emergencyFactor(player) < 1
                    ? net.minecraft.network.chat.Component.translatable("hud.powerarmor.emergency",
                            Math.round(SuitAttributes.emergencyFactor(player) * 100)) : null;
            if (mode != null) graphics.drawString(minecraft.font, mode, x, y - 21, 0xFFFFBD75, true);
        }
        if (link.coreInstalled()) label += "  " + link.energy() + " / " + link.capacity();
        graphics.drawString(minecraft.font, label,
                x, y - 10, low ? 0xFFFF6A4A : 0xFFD8F0C0, true);
    }
}
