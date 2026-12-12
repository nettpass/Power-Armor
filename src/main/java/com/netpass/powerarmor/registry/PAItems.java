package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.suit.SuitSeries;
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

    private static final java.util.EnumMap<SuitSeries, DeferredItem<PowerArmorFrameItem>> FRAMES =
            new java.util.EnumMap<>(SuitSeries.class);

    static {
        for (var series : SuitSeries.values()) {
            var rarity = switch (series) {
                case RAIDER -> Rarity.UNCOMMON;
                case X01 -> Rarity.EPIC;
                default -> Rarity.RARE;
            };
            FRAMES.put(series, ITEMS.registerItem(series.entityId() + "_frame",
                    properties -> new PowerArmorFrameItem(properties, series),
                    new Item.Properties().stacksTo(1).rarity(rarity).fireResistant()));
        }
    }

    public static PowerArmorFrameItem frame(SuitSeries series) {
        return FRAMES.get(series).get();
    }

    /** Силовая батарея: восполняет заряд костюма. */
    public static final DeferredItem<PowerCellItem> POWER_CELL =
            ITEMS.registerItem("power_cell", PowerCellItem::new, new Item.Properties());

    /** Термоядерный элемент: полный заряд и запас прочности. */
    public static final DeferredItem<PowerCellItem> FUSION_CORE =
            ITEMS.registerItem("fusion_core",
                    properties -> new PowerCellItem(properties, 1.0F, 0),
                    new Item.Properties().stacksTo(16).rarity(Rarity.RARE));

    /** Извлечённый блок не является источником энергии. */
    public static final DeferredItem<Item> DEPLETED_CORE =
            ITEMS.registerSimpleItem("depleted_core", new Item.Properties().stacksTo(16));

    /** Ремкомплект сервоприводов: чинит прочность костюма. */
    public static final DeferredItem<ServoRepairKitItem> SERVO_REPAIR_KIT =
            ITEMS.registerItem("servo_repair_kit", ServoRepairKitItem::new, new Item.Properties());

    /** Стойка: разбирает и собирает костюм, не ставя его на землю. */
    public static final DeferredItem<Item> STAND =
            ITEMS.registerSimpleItem("stand", new Item.Properties().stacksTo(16));

    private PAItems() {
    }
}
