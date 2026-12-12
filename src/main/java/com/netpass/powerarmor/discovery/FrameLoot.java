package com.netpass.powerarmor.discovery;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.netpass.powerarmor.PowerArmor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class FrameLoot extends LootModifier {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, PowerArmor.MOD_ID);
    private static final MapCodec<FrameLoot> CODEC = RecordCodecBuilder.mapCodec(
            instance -> codecStart(instance).apply(instance, FrameLoot::new));
    static {
        TYPES.register("frame", () -> CODEC);
    }

    private FrameLoot(LootItemCondition[] conditions) {
        super(conditions);
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        var origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null || !DiscoveryRules.enabled()) return loot;
        var level = context.getLevel();
        var pos = BlockPos.containing(origin);
        var find = DiscoveryRules.roll(level, pos, context.getQueriedLootTableId());
        if (find == null || find.mode() == DiscoveryRules.Mode.PARKED) return loot;
        if (level.hasChunkAt(pos) && !AbandonedSuits.alreadyPlaced(level.getBlockEntity(pos))) {
            loot.add(find.frame());
        }
        return loot;
    }
}
