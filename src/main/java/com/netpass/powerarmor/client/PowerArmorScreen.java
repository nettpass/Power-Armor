package com.netpass.powerarmor.client;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.menu.PowerArmorMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** Экран меню костюма: две ячейки и полоски заряда/прочности. */
@EventBusSubscriber(modid = PowerArmor.MOD_ID, value = Dist.CLIENT)
public final class PowerArmorScreen extends AbstractContainerScreen<PowerArmorMenu> {

    private static final int WIDTH = 176;
    private static final int HEIGHT = 166;

    public PowerArmorScreen(PowerArmorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.imageHeight = HEIGHT;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    /** Регистрирует экран. */
    @SubscribeEvent
    public static void register(RegisterMenuScreensEvent event) {
        event.register(com.netpass.powerarmor.registry.PAMenus.SUIT.get(), PowerArmorScreen::new);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;
        graphics.fill(x, y, x + this.imageWidth, y + this.imageHeight, 0xFF2A2E26);
        graphics.fill(x + 1, y + 1, x + this.imageWidth - 1, y + this.imageHeight - 1, 0xFF14170F);
        // Заголовок.
        graphics.fill(x, y, x + this.imageWidth, y + 14, 0xFF3C4A2E);
        // Рамки слотов.
        slotFrame(graphics, x + 25, y + 34);
        slotFrame(graphics, x + 133, y + 34);
        // Полоска заряда.
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            var state = this.menu.state(player);
            int capacity = this.menu.capacity(player);
            float energy = state.energyFraction(capacity);
            graphics.fill(x + 24, y + 60, x + 152, y + 66, 0xFF000000);
            graphics.fill(x + 25, y + 61, x + 25 + (state.powered() ? Math.max(1, Math.round(126 * energy)) : 0), y + 65, 0xFFB9FF8A);
            float durability = state.durabilityFraction();
            graphics.fill(x + 24, y + 68, x + 152, y + 74, 0xFF000000);
            graphics.fill(x + 25, y + 69, x + 25 + Math.round(126 * durability), y + 73, 0xFFE0C060);
        }
    }

    private static void slotFrame(GuiGraphics graphics, int x, int y) {
        graphics.fill(x - 1, y - 1, x + 17, y + 17, 0xFF5A6B44);
        graphics.fill(x, y, x + 16, y + 16, 0xFF20241A);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
