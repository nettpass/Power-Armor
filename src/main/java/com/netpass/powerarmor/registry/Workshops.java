package com.netpass.powerarmor.registry;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.block.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.*;

public final class Workshops {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(PowerArmor.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, PowerArmor.MOD_ID);
    private static final DeferredRegister<RecipeSerializer<?>> RECIPES = DeferredRegister.create(Registries.RECIPE_SERIALIZER, PowerArmor.MOD_ID);
    public static final DeferredBlock<StandBlock> STAND = BLOCKS.registerBlock("stand", StandBlock::new, metal());
    public static final DeferredBlock<ChargerBlock> CHARGER = BLOCKS.registerBlock("charger", ChargerBlock::new, metal()
            .lightLevel(s -> s.getValue(ChargerBlock.STATUS) > 1 ? 7 : 0));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<Charger>> TYPE =
            ENTITIES.register("charger", () -> BlockEntityType.Builder.of(Charger::new, CHARGER.get()).build(null));
    public static final DeferredHolder<RecipeSerializer<?>, FrameRecipe.Serializer> FRAME =
            RECIPES.register("frame", FrameRecipe.Serializer::new);

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().strength(3,6).sound(SoundType.METAL)
                .noOcclusion().pushReaction(PushReaction.BLOCK);
    }

    public static void register(IEventBus bus) {
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        RECIPES.register(bus);
        bus.addListener(Workshops::capabilities);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.EnergyStorage.BLOCK, TYPE.get(), (station, side) -> station);
    }
}
