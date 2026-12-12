package com.netpass.powerarmor.suit;

import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;

/** While driving, Minecraft moves and damages one body, owned by the pilot. */
public interface SuitBody {
    float WIDTH = 1.22F, HEIGHT = 2.43F, EYES = 2.11F;
    EntityDimensions STANDING = EntityDimensions.scalable(WIDTH, HEIGHT).withEyeHeight(EYES);
    EntityDimensions CROUCH = EntityDimensions.scalable(WIDTH, 1.97F).withEyeHeight(1.66F);
    EntityDimensions PRONE = EntityDimensions.scalable(WIDTH, 1.22F).withEyeHeight(.76F);

    static EntityDimensions dimensions(Pose pose) {
        return switch (pose) {
            case CROUCHING -> CROUCH;
            case SWIMMING, FALL_FLYING, SPIN_ATTACK -> PRONE;
            default -> STANDING;
        };
    }

    static void resize(Player player, boolean active) {
        ((SuitBody) player).powerarmor$setDriving(active);
    }

    void powerarmor$setDriving(boolean active);
}
