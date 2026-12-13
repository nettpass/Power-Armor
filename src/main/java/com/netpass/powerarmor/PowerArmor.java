package com.netpass.powerarmor;

import com.netpass.powerarmor.config.PowerArmorConfig;
import com.netpass.powerarmor.registry.PASounds;
import com.netpass.powerarmor.registry.PAAttachments;
import com.netpass.powerarmor.registry.PADataComponents;
import com.netpass.powerarmor.registry.PADataSerializers;
import com.netpass.powerarmor.registry.PAEntities;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.registry.PAMenus;
import com.netpass.powerarmor.registry.PATabs;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import org.slf4j.Logger;

/**
 * Power Armor — силовая броня из Fallout для NeoForge.
 *
 * <p>Что умеет мод:
 * <ul>
 *   <li>костюм — цельная модель, в которую игрок «входит»: пока он внутри,
 *       его модель заменяется моделью силовой брони;</li>
 *   <li>при снятии костюм остаётся в мире отдельной сущностью и стоит на месте,
 *       пока в него снова не сядут;</li>
 *   <li>костюм питается силовыми батареями: без заряда интерфейс гаснет, а
 *       игрок не может двигаться быстрее пешком;</li>
 *   <li>параметры — защита, скорость, радиационная защита — задаются в
 *       {@code config/powerarmor-common.toml};</li>
 *   <li>радиация берётся из Fallout Zone: если он установлен, броня режет
 *       облучение, если нет — мод работает без этой части.</li>
 * </ul>
 */
@Mod(PowerArmor.MOD_ID)
public class PowerArmor {

    /** Идентификатор мода. */
    public static final String MOD_ID = "powerarmor";
    /** Общий логгер мода. */
    public static final Logger LOGGER = LogUtils.getLogger();

    public PowerArmor(IEventBus modBus, ModContainer container) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(com.netpass.powerarmor.event.PAEvents.INSTANCE);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(new com.netpass.powerarmor.discovery.AbandonedSuits());
        com.netpass.powerarmor.discovery.FrameLoot.TYPES.register(modBus);
        PASounds.SOUNDS.register(modBus);
        PADataComponents.COMPONENTS.register(modBus);
        // Сериализатор обязан попасть в реестр до создания первой сущности:
        // иначе SynchedEntityData падает с «Unregistered serializer».
        PADataSerializers.SERIALIZERS.register(modBus);
        PAAttachments.ATTACHMENTS.register(modBus);
        PAEntities.ENTITIES.register(modBus);
        com.netpass.powerarmor.registry.Workshops.register(modBus);
        PAItems.ITEMS.register(modBus);
        PATabs.TABS.register(modBus);
        PAMenus.MENUS.register(modBus);

        modBus.addListener(PowerArmorConfig::onLoad);
        modBus.addListener(com.netpass.powerarmor.config.ConfigReload::onReload);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(new com.netpass.powerarmor.config.ConfigReload());
        container.registerConfig(ModConfig.Type.COMMON, PowerArmorConfig.SPEC);
    }

    /** {@return полный путь ресурса мода, например {@code powerarmor:textures/entity/x.png}} */
    public static net.minecraft.resources.ResourceLocation id(String path) {
        return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
