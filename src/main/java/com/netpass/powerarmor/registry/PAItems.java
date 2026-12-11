package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.item.PowerArmorFrameItem;
import com.netpass.powerarmor.item.PowerCellItem;
import com.netpass.powerarmor.item.ServoRepairKitItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Предметы мода. */
public final class PAItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(PowerArmor.MOD_ID);

    /** Каркас силовой брони — сам костюм в инвентаре. */
    public static final DeferredItem<PowerArmorFrameItem> POWER_ARMOR_FRAME =
            ITEMS.registerItem("power_armor_frame",
                    PowerArmorFrameItem::new,
                    new Item.Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());

    public static final DeferredItem<PowerArmorFrameItem> T45_FRAME =
            ITEMS.registerItem("t45_frame", PowerArmorFrameItem::new,
                    new Item.Properties().stacksTo(1).rarity(Rarity.RARE).fireResistant());

    /** Силовая батарея: восполняет заряд костюма. */
    public static final DeferredItem<PowerCellItem> POWER_CELL =
            ITEMS.registerItem("power_cell", PowerCellItem::new, new Item.Properties());

    /** Термоядерный элемент: полный заряд и запас прочности. */
    public static final DeferredItem<PowerCellItem> FUSION_CORE =
            ITEMS.registerItem("fusion_core",
                    properties -> new PowerCellItem(properties, 1.0F, 0),
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    /** Ремкомплект сервоприводов: чинит прочность костюма. */
    public static final DeferredItem<ServoRepairKitItem> SERVO_REPAIR_KIT =
            ITEMS.registerItem("servo_repair_kit", ServoRepairKitItem::new, new Item.Properties());

    /** Стойка: разбирает и собирает костюм, не ставя его на землю. */
    public static final DeferredItem<Item> STAND =
            ITEMS.registerSimpleItem("stand", new Item.Properties().stacksTo(16));

    private PAItems() {
    }
}
