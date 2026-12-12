package com.netpass.powerarmor.discovery;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.config.ArmorSettings;
import com.netpass.powerarmor.config.PowerArmorConfig;
import com.netpass.powerarmor.registry.PADataComponents;
import com.netpass.powerarmor.registry.PAItems;
import com.netpass.powerarmor.suit.SuitState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.Structure;

import java.util.*;

final class DiscoveryRules {
    enum Mode { FRAME, PARKED, MIXED }
    private record Rule(boolean t45, double chance, Mode mode, ResourceKey<Structure> structure) {}
    record Find(ItemStack frame, Mode mode, boolean tryPark) {}

    private static List<? extends String> previous;
    private static final Map<ResourceLocation, List<Rule>> rules = new HashMap<>();

    private static void parse(List<? extends String> lines) {
        rules.clear();
        for (String line : lines) {
            try {
                String[] parts = line.toLowerCase(Locale.ROOT).split("[|]", -1);
                if (parts.length < 4 || parts.length > 5) throw new IllegalArgumentException();
                ResourceLocation table = ResourceLocation.parse(parts[0].trim());
                boolean t45 = switch (parts[1].trim()) {
                    case "t45" -> true;
                    case "t60" -> false;
                    default -> throw new IllegalArgumentException();
                };
                double chance = Double.parseDouble(parts[2].trim());
                if (!(chance >= 0 && chance <= 1)) throw new IllegalArgumentException();
                Mode mode = Mode.valueOf(parts[3].trim().toUpperCase(Locale.ROOT));
                var structure = parts.length == 5 ? ResourceKey.create(Registries.STRUCTURE,
                        ResourceLocation.parse(parts[4].trim())) : null;
                rules.computeIfAbsent(table, k -> new ArrayList<>()).add(new Rule(t45, chance, mode, structure));
            } catch (RuntimeException e) {
                PowerArmor.LOGGER.warn("Ignoring invalid discovery rule [{}]", line);
            }
        }
        previous = List.copyOf(lines);
    }

    static boolean enabled() {
        return PowerArmorConfig.SPEC.isLoaded() && PowerArmorConfig.ENABLED.get() && PowerArmorConfig.DISCOVERY.get();
    }

    // Both the terrain pass and loot pass must choose the same single result, even across restarts.
    static Find roll(ServerLevel level, BlockPos pos, ResourceLocation table) {
        List<? extends String> lines = PowerArmorConfig.LOOT_RULES.get();
        if (!lines.equals(previous)) parse(lines);
        var candidates = rules.get(table);
        if (candidates == null) return null;
        long seed = level.getSeed() ^ net.minecraft.util.Mth.getSeed(pos)
                ^ ((long) table.hashCode() << 32) ^ level.dimension().location().hashCode();
        RandomSource random = RandomSource.create(seed);
        double roll = random.nextDouble();
        for (Rule rule : candidates) {
            if (rule.structure != null && !level.structureManager().getStructureWithPieceAt(pos,
                    holder -> holder.is(rule.structure)).isValid()) continue;
            roll -= rule.chance;
            if (roll >= 0) continue;
            boolean park = rule.mode == Mode.PARKED || (rule.mode == Mode.MIXED && random.nextBoolean());
            var cfg = ArmorSettings.forModel(rule.t45);
            var ranges = rule.t45 ? PowerArmorConfig.T45 : PowerArmorConfig.T60;
            int energy = sample(random, cfg.maxBattery(), ranges.minCharge.get(), ranges.maxCharge.get());
            int durability = sample(random, cfg.maxDurability(), ranges.minCondition.get(), ranges.maxCondition.get());
            ItemStack frame = new ItemStack(rule.t45 ? PAItems.T45_FRAME.get() : PAItems.POWER_ARMOR_FRAME.get());
            frame.set(PADataComponents.SUIT_STATE, new SuitState(energy, Math.max(1, durability), cfg.maxDurability()));
            return new Find(frame, rule.mode, park);
        }
        return null;
    }

    private static int sample(RandomSource random, int max, double a, double b) {
        double low = Math.min(a,b);
        return (int) Math.round(max * (low + Math.abs(b-a) * random.nextDouble()));
    }
}
