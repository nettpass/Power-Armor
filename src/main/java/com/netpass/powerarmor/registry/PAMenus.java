package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.PowerArmor;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Контейнеры (меню). */
public final class PAMenus {

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, PowerArmor.MOD_ID);

    /**
     * Меню костюма: слот для батареи и слот для ремкомплекта.
     *
     * <p>Дополнительные данные — UUID сущности, чтобы меню открывалось и для
     * костюма в инвентаре, и для костюма, стоящего в мире.
     */
    public static final DeferredHolder<MenuType<?>, MenuType<com.netpass.powerarmor.menu.PowerArmorMenu>> SUIT =
            MENUS.register("suit", () -> IMenuTypeExtension.create(
                    com.netpass.powerarmor.menu.PowerArmorMenu::new));

    private PAMenus() {
    }
}
