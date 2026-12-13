package com.netpass.powerarmor.client;

import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;

/** An unregistered local viewpoint keeps the pilot and both halves of the suit in frame. */
final class BoardingCamera {
    private static Marker camera;
    private static CameraType previous;
    private static Entity previousEntity;
    private BoardingCamera() {}

    static boolean active(Minecraft mc) {
        return camera != null && mc.getCameraEntity() == camera;
    }

    static void update(Minecraft mc) {
        var player = mc.player;
        PowerArmorEntity suit = null;
        if (player != null && mc.level != null && ClientSuitState.isWearing(player))
            suit = mc.level.getEntitiesOfClass(PowerArmorEntity.class, player.getBoundingBox().inflate(3),
                    e -> e.transitioning() && e.pilotedBy(player)).stream().findFirst().orElse(null);
        if (suit == null) {
            if (camera != null) {
                if (mc.getCameraEntity() == camera && player != null) {
                    mc.setCameraEntity(previousEntity != null && previousEntity.level() == mc.level && previousEntity.isAlive()
                            ? previousEntity : player);
                }
                if (mc.options.getCameraType() == CameraType.FIRST_PERSON) mc.options.setCameraType(previous);
                camera = null;
                previousEntity = null;
            }
            return;
        }
        if (camera != null && !suit.onDeck() && !DeckMotion.aboard(player)) return;
        var focus = suit.boardingFeet(0).lerp(suit.position(), .61).add(0,com.netpass.powerarmor.suit.ModelStyle.tall() ? 1.5 : 1.25,0);
        Vec3 eye = focus;
        for (double side : new double[]{1,-1,0}) {
            Vec3 offset = new Vec3(2.65*side,.58,1.98).yRot((float)Math.toRadians(180-suit.getYRot()));
            var hit = mc.level.clip(new ClipContext(focus,focus.add(offset),ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,player));
            var candidate = DeckMotion.world(mc.level, hit.getLocation()).subtract(offset.normalize().scale(.18));
            // Ignore floating-point ties between the two shoulders on a rotating deck.
            if (focus.distanceToSqr(candidate) > focus.distanceToSqr(eye) + .0001) eye = candidate;
        }
        boolean entering = camera == null;
        if (entering) {
            previous = mc.options.getCameraType();
            previousEntity = mc.getCameraEntity();
            camera = new Marker(EntityType.MARKER,mc.level);
        }
        var look = focus.subtract(eye);
        float yaw = (float)(Math.atan2(-look.x,look.z)*Mth.RAD_TO_DEG);
        float pitch = (float)(-Math.atan2(look.y,look.horizontalDistance())*Mth.RAD_TO_DEG);
        if (!entering) {
            camera.setOldPosAndRot();
            camera.setPos(eye);
            camera.setYRot(camera.getYRot() + Mth.wrapDegrees(yaw - camera.getYRot()));
            camera.setXRot(pitch);
            return;
        }
        camera.moveTo(eye.x,eye.y,eye.z,yaw,pitch);
        camera.setOldPosAndRot();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.setCameraEntity(camera);
    }
}
