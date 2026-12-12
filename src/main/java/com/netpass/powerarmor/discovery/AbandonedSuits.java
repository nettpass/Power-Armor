package com.netpass.powerarmor.discovery;

import com.netpass.powerarmor.item.PowerArmorFrameItem;
import com.netpass.powerarmor.registry.PADataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.*;

/** Inspect only unopened containers once their chunk has finished loading. Never unpack or replace their loot. */
public final class AbandonedSuits {
    static final String PLACED = "powerarmor_placed";
    private final Map<ServerLevel, Set<Long>> pending = new IdentityHashMap<>();

    @SubscribeEvent
    public void load(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && event.getChunk() instanceof LevelChunk chunk
                && DiscoveryRules.enabled()) {
            pending.computeIfAbsent(level, k -> new LinkedHashSet<>()).add(chunk.getPos().toLong());
        }
    }

    @SubscribeEvent
    public void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) pending.remove(level);
    }

    @SubscribeEvent
    public void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var queue = pending.get(level);
        if (queue == null || queue.isEmpty()) return;
        if (!DiscoveryRules.enabled()) {
            queue.clear();
            return;
        }
        // Resolve by position rather than keeping unloaded levels/chunks alive.
        for (int i = 0; i < 64 && !queue.isEmpty(); i++) {
            long key = queue.iterator().next();
            queue.remove(key);
            var chunk = level.getChunkSource().getChunkNow(net.minecraft.world.level.ChunkPos.getX(key),
                    net.minecraft.world.level.ChunkPos.getZ(key));
            if (chunk == null) continue;
            for (var pos : chunk.getBlockEntitiesPos()) {
                var block = chunk.getBlockEntity(pos);
                if (block instanceof RandomizableContainer container && container.getLootTable() != null
                        && !alreadyPlaced(block)) {
                    var find = DiscoveryRules.roll(level, pos, container.getLootTable().location());
                    if (find != null && find.tryPark() && park(level, pos, find)) {
                        block.getPersistentData().putBoolean(PLACED, true);
                        block.setChanged();
                    }
                }
            }
        }
    }

    static boolean alreadyPlaced(BlockEntity block) {
        return block != null && block.getPersistentData().getBoolean(PLACED);
    }

    private static boolean park(ServerLevel level, BlockPos anchor, DiscoveryRules.Find find) {
        var suit = PowerArmorFrameItem.createSuit(find.frame(), level);
        if (suit == null) return false;
        suit.setSuitState(find.frame().get(PADataComponents.SUIT_STATE));
        suit.setOpen(true);
        Vec3 from = Vec3.atCenterOf(anchor).add(0, 0.65, 0);
        for (int radius = 2; radius <= 4; radius++) {
            for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
                BlockPos feet = anchor.offset(x, 0, z);
                if (!level.hasChunksAt(feet.offset(-3,-1,-3), feet.offset(3,3,3)) || !solidFloor(level, feet)) continue;
                // Point the open back towards the chest, keeping the corridor behind the pilot clear.
                float yaw = Math.round(Math.toDegrees(Math.atan2(-x, z)) / 90.0) * 90F;
                suit.moveTo(feet.getX()+0.5, feet.getY(), feet.getZ()+0.5, yaw, 0);
                var rear = suit.boardingFeet(0);
                var body = suit.getBoundingBox();
                AABB approach = EntityType.PLAYER.getDimensions().makeBoundingBox(rear)
                        .expandTowards(suit.position().subtract(rear));
                if (!solidFloor(level, BlockPos.containing(rear)) || !free(level, body) || !free(level, approach)) continue;
                var ray = new net.minecraft.world.level.ClipContext(from, body.getCenter(),
                        net.minecraft.world.level.ClipContext.Block.COLLIDER,
                        net.minecraft.world.level.ClipContext.Fluid.NONE, suit);
                if (level.clip(ray).getType() != net.minecraft.world.phys.HitResult.Type.MISS) continue;
                return level.addFreshEntity(suit);
            }
        }
        return false;
    }

    private static boolean solidFloor(ServerLevel level, BlockPos pos) {
        var base = pos.below();
        return level.getBlockState(base).isFaceSturdy(level, base, Direction.UP);
    }

    private static boolean free(ServerLevel level, AABB box) {
        return level.getWorldBorder().isWithinBounds(box) && level.noCollision(box)
                && !level.containsAnyLiquid(box) && level.getEntities(null, box).isEmpty();
    }
}
