package com.netpass.powerarmor.suit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.netpass.powerarmor.item.PowerCellItem;
import com.netpass.powerarmor.registry.PADataComponents;
import com.netpass.powerarmor.registry.PAItems;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/** A physical, removable power source. Remainder is accrued fractional consumption. */
public record Battery(int tier, int energy, double remainder, boolean newFusion) {
    public static final int EMPTY = 0, BASIC = 1, ADVANCED = 2, ELITE = 3, FUSION = 4;
    public static final Battery NONE = new Battery(EMPTY, 0, 0, false);
    private static volatile int[] capacities = {0, 1250, 2500, 5000, 10000};

    public static void configure(int basic, int advanced, int elite, int fusion) {
        capacities = new int[]{0, basic, advanced, elite, fusion};
    }

    public static int capacity(int tier) { return tier >= BASIC && tier <= FUSION ? capacities[tier] : 0; }
    public int capacity() { return capacity(tier); }
    public boolean rechargeable() { return tier >= BASIC && tier <= ELITE; }

    public static final Codec<Battery> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0,4).fieldOf("tier").forGetter(Battery::tier),
            Codec.intRange(0,1000000).fieldOf("energy").forGetter(Battery::energy),
            Codec.DOUBLE.optionalFieldOf("remainder",0d).forGetter(Battery::remainder),
            Codec.BOOL.optionalFieldOf("new_fusion",false).forGetter(Battery::newFusion)
    ).apply(i, Battery::new));

    public static final StreamCodec<ByteBuf, Battery> STREAM = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, Battery::tier, ByteBufCodecs.VAR_INT, Battery::energy,
            ByteBufCodecs.DOUBLE, Battery::remainder, ByteBufCodecs.BOOL, Battery::newFusion, Battery::new);

    public Battery fit() {
        if (capacity() == 0) return NONE;
        int value = Math.clamp(energy, 0, capacity());
        return new Battery(tier, value, value == 0 ? 0 : Math.clamp(remainder,0,Math.nextDown(1.0)), tier == FUSION && newFusion);
    }

    public static Battery full(int tier) { return new Battery(tier, capacity(tier), 0, tier == FUSION); }

    public static Battery from(ItemStack stack) {
        var data = stack.get(PADataComponents.BATTERY);
        if (stack.is(PAItems.DEPLETED_CORE.get()))
            return new Battery(data == null ? BASIC : data.tier, 0, 0, false).fit();
        if (!(stack.getItem() instanceof PowerCellItem item)) return NONE;
        return data == null ? full(item.tier) : new Battery(item.tier, data.energy, data.remainder, data.newFusion).fit();
    }

    public static Battery inFrame(ItemStack frame) {
        var data = frame.get(PADataComponents.BATTERY);
        if (data != null) return data.fit();
        var old = frame.get(PADataComponents.SUIT_STATE);
        return old == null ? full(BASIC) : new Battery(BASIC, old.energy(),0,false).fit();
    }

    public ItemStack stack() {
        if (tier == EMPTY) return ItemStack.EMPTY;
        var stack = new ItemStack(energy <= 0 ? PAItems.DEPLETED_CORE.get() : switch (tier) {
            case ADVANCED -> PAItems.ADVANCED.get();
            case ELITE -> PAItems.ELITE.get();
            case FUSION -> PAItems.FUSION_CORE.get();
            default -> PAItems.POWER_CELL.get();
        });
        stack.set(PADataComponents.BATTERY, fit());
        return stack;
    }
}
