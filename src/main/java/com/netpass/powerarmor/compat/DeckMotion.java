package com.netpass.powerarmor.compat;

import com.netpass.powerarmor.entity.PowerArmorEntity;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Intersectiond;
import org.joml.Vector3d;

/** Sable and Aeronautics both move blocks in Sable sub-levels. Keep optional
 * classes out of the signatures and initialization of the standalone mod. */
public final class DeckMotion {
    private static final boolean ENABLED = ModList.get().isLoaded("sable");

    public record Placement(Vec3 feet, float yaw) {}
    public static Placement placement(Level level, BlockPos block, Vec3 feet, float yaw) {
        if (ENABLED) return Bridge.place(level, block, feet, yaw);
        return new Placement(feet, snap(yaw));
    }

    private static float snap(float yaw) { return Math.round(yaw / 45F) * 45F; }

    public static Vec3 world(Level level, Vec3 point) {
        return ENABLED ? Bridge.world(level, point) : point;
    }

    public static boolean clear(Level level, AABB bounds) {
        return clear(level, bounds, new Vec3(bounds.getCenter().x, bounds.minY, bounds.getCenter().z));
    }

    public static boolean clear(Level level, AABB bounds, Vec3 support) {
        return !ENABLED || Bridge.clear(level, bounds, support);
    }

    public static Vec3 localFeet(PowerArmorEntity suit) {
        return ENABLED ? Bridge.localFeet(suit) : suit.position();
    }

    public static boolean aboard(Entity entity) {
        return ENABLED && Bridge.aboard(entity);
    }

    /** Each consumer (client gait or server battery) owns its previous sample. */
    public static final class Travel {
        private UUID frame;
        private Vec3 last;

        public Vec3 sample(Entity entity) {
            if (ENABLED) return Bridge.sample(this, entity);
            return advance(null, entity.position());
        }

        private Vec3 advance(UUID id, Vec3 pos) {
            Vec3 delta = last != null && java.util.Objects.equals(frame, id) ? pos.subtract(last) : Vec3.ZERO;
            frame = id;
            last = pos;
            return delta;
        }
    }

    // Gravity establishes real support. While supported, resolve a fixed local
    // footprint against the current pose, even when the craft turns or is teleported.
    public static void afterGravity(PowerArmorEntity suit) {
        if (ENABLED) Bridge.anchor(suit);
    }

    // Sable 2 sends plot-relative movement packets, but non-living entities do
    // not interpolate between them. Project the fixed footprint every client tick.
    public static boolean follow(PowerArmorEntity suit) {
        return ENABLED && suit.onDeck() && Bridge.follow(suit);
    }

    private DeckMotion() {}

    private static final class Bridge {
        private static final SableCompanion API = SableCompanion.INSTANCE;

        static Vec3 localFeet(PowerArmorEntity suit) {
            var deck = API.getTrackingSubLevel(suit);
            return deck == null ? suit.position() : deck.logicalPose().transformPositionInverse(suit.position());
        }

        private static Vector3d center(AABB box) {
            Vec3 c = box.getCenter();
            return new Vector3d(c.x, c.y, c.z);
        }

        private static Vector3d half(AABB box) {
            return new Vector3d(box.getXsize(), box.getYsize(), box.getZsize()).mul(.5);
        }

        // Vanilla's placement and rear-clearance queries only see ordinary terrain.
        // Use plot coordinates to find candidate blocks, then test actual shapes
        // with their current orientation so a rotated wall does not fill its AABB.
        static boolean clear(Level level, AABB bounds, Vec3 support) {
            var area = new BoundingBox3d(bounds.inflate(.1));
            for (var deck : API.getAllIntersecting(level, area)) {
                var pose = deck.logicalPose();
                var local = new BoundingBox3d(area).transformInverse(pose).toMojang();
                double floor = pose.transformPositionInverse(support).y;
                var rotation = pose.orientation();
                var x = rotation.transform(new Vector3d(1,0,0));
                var y = rotation.transform(new Vector3d(0,1,0));
                var z = rotation.transform(new Vector3d(0,0,1));
                var body = bounds.deflate(.001).contract(0,-.025,0);
                var c = center(body);
                var radius = half(body);
                var worldX = new Vector3d(1,0,0);
                var worldY = new Vector3d(0,1,0);
                var worldZ = new Vector3d(0,0,1);
                for (var shape : level.getBlockCollisions(null, local)) {
                    for (var box : shape.toAabbs()) {
                        // The high side of a banked floor can overlap a world-aligned
                        // path box. Blocks at foot level are support, not a rear wall.
                        if (y.y > .7 && box.maxY <= floor + .01) continue;
                        Vector3d at = pose.transformPosition(center(box));
                        if (Intersectiond.testObOb(c, worldX, worldY, worldZ, radius, at, x, y, z, half(box)))
                            return false;
                    }
                }
            }
            return true;
        }

        static boolean aboard(Entity entity) {
            return API.getTrackingOrVehicleSubLevel(entity) != null;
        }

        static Vec3 world(Level level, Vec3 point) { return API.projectOutOfSubLevel(level, point); }

        private static float angle(Vec3 v) {
            return (float) Math.toDegrees(Math.atan2(-v.x, v.z));
        }

        static Placement place(Level level, BlockPos block, Vec3 feet, float yaw) {
            SubLevelAccess deck = API.getContaining(level, block);
            if (deck == null) return new Placement(feet, snap(yaw));
            var pose = deck.logicalPose();
            float local = snap(angle(pose.transformNormalInverse(Vec3.directionFromRotation(0, yaw))));
            Vec3 heading = pose.transformNormal(Vec3.directionFromRotation(0, local));
            return new Placement(pose.transformPosition(feet), angle(heading));
        }

        static Vec3 sample(Travel history, Entity entity) {
            SubLevelAccess deck = API.getTrackingOrVehicleSubLevel(entity);
            if (deck == null) return history.advance(null, entity.position());
            var pose = deck.logicalPose();
            Vec3 local = pose.transformPositionInverse(entity.position());
            Vec3 delta = history.advance(deck.getUniqueId(), local);
            return pose.transformNormal(delta);
        }

        static void anchor(PowerArmorEntity suit) {
            var deck = API.getTrackingSubLevel(suit);
            if (deck == null || !suit.onGround()) {
                suit.clearDeck();
                return;
            }
            var tag = suit.deckAnchor();
            var pose = deck.logicalPose();
            if (tag.isEmpty() || !deck.getUniqueId().equals(tag.getUUID("Id"))) {
                var feet = pose.transformPositionInverse(suit.position());
                var forward = pose.transformNormalInverse(Vec3.directionFromRotation(0, suit.getYRot()));
                tag = new CompoundTag();
                tag.putUUID("Id", deck.getUniqueId());
                tag.putDouble("X", feet.x);
                tag.putDouble("Y", feet.y);
                tag.putDouble("Z", feet.z);
                tag.putDouble("ForwardX", forward.x);
                tag.putDouble("ForwardY", forward.y);
                tag.putDouble("ForwardZ", forward.z);
                suit.setDeckAnchor(tag);
            }
            follow(suit);
        }

        static boolean follow(PowerArmorEntity suit) {
            var tag = suit.deckAnchor();
            var feet = new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z"));
            var deck = API.getContaining(suit.level(), feet);
            if (deck == null || !deck.getUniqueId().equals(tag.getUUID("Id"))) return false;
            var pose = deck.logicalPose();
            Vec3 target = pose.transformPosition(feet);
            if (target.distanceToSqr(suit.position()) > 1e-12) suit.setPos(target);
            var forward = pose.transformNormal(new Vec3(tag.getDouble("ForwardX"), tag.getDouble("ForwardY"),
                    tag.getDouble("ForwardZ")));
            if (forward.horizontalDistanceSqr() > 1.0e-6)
                suit.setYRot(suit.getYRot() + Mth.wrapDegrees(angle(forward) - suit.getYRot()));
            return true;
        }
    }
}
