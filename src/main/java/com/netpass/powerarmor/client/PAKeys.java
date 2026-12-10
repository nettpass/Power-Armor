package com.netpass.powerarmor.client;

import com.netpass.powerarmor.PowerArmor;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

/** Горячие клавиши мода. */
@EventBusSubscriber(modid = PowerArmor.MOD_ID, value = Dist.CLIENT)
public final class PAKeys {

    /** Войти в костюм / выйти из костюма. */
    public static final KeyMapping TOGGLE_SUIT = new KeyMapping(
            "key.powerarmor.toggle_suit",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_R,
            "key.categories.powerarmor");

    /** Открыть меню костюма (батарея и ремонт). */
    public static final KeyMapping OPEN_SUIT = new KeyMapping(
            "key.powerarmor.open_suit",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            "key.categories.powerarmor");

    private PAKeys() {
    }

    /** Регистрирует клавиши. */
    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE_SUIT);
        event.register(OPEN_SUIT);
    }
}
