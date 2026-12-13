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

    public static final DeferredItem<PowerCellItem> POWER_CELL = cell("power_cell", 1, Rarity.COMMON);
    public static final DeferredItem<PowerCellItem> ADVANCED = cell("advanced_cell", 2, Rarity.UNCOMMON);
    public static final DeferredItem<PowerCellItem> ELITE = cell("elite_cell", 3, Rarity.RARE);
    public static final DeferredItem<PowerCellItem> FUSION_CORE = cell("fusion_core", 4, Rarity.EPIC);
    public static final DeferredItem<PowerCellItem.Depleted> DEPLETED_CORE =
            ITEMS.registerItem("depleted_core", PowerCellItem.Depleted::new, new Item.Properties().stacksTo(16));

    private static DeferredItem<PowerCellItem> cell(String name, int tier, Rarity rarity) {
        return ITEMS.registerItem(name, p -> new PowerCellItem(p, tier),
                new Item.Properties().stacksTo(tier == 1 ? 64 : 16).rarity(rarity));
    }

    /** Ремкомплект сервоприводов: чинит прочность костюма. */
    public static final DeferredItem<ServoRepairKitItem> SERVO_REPAIR_KIT =
            ITEMS.registerItem("servo_repair_kit", ServoRepairKitItem::new, new Item.Properties());

    public static final DeferredItem<net.minecraft.world.item.BlockItem> STAND =
            ITEMS.registerSimpleBlockItem(Workshops.STAND, new Item.Properties().stacksTo(16));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> CHARGER =
            ITEMS.registerSimpleBlockItem(Workshops.CHARGER, new Item.Properties().stacksTo(16));

    private PAItems() {
    }
}
