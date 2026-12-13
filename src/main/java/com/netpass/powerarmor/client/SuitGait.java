package com.netpass.powerarmor.client;

import com.netpass.powerarmor.compat.DeckMotion;
import com.netpass.powerarmor.client.anim.BedrockAnimation;
import com.netpass.powerarmor.client.anim.SuitAssets;
import com.netpass.powerarmor.registry.PASounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.phys.Vec3;
import java.util.WeakHashMap;

/** Distance drives heel strikes and pose sampling on the same clock for each visible pilot. */
final class SuitGait {
    private static final WeakHashMap<Player, SuitGait> TRACKS = new WeakHashMap<>();
    private static final int FADE_TICKS = 5;
    private final DeckMotion.Travel travel = new DeckMotion.Travel();
    private double phase, previousPhase, outgoingTime;
    private int pose, outgoingPose, since;
    private float crouch, lastCrouch, airborne, lastAirborne;
    private float leftUse, lastLeftUse, rightUse, lastRightUse;
    private UseAnim leftAction, rightAction;

    float crouch(float partial) { return Mth.lerp(partial, lastCrouch, crouch); }
    float airborne(float partial) { return Mth.lerp(partial, lastAirborne, airborne); }
    float use(boolean right, float partial) {
        return right ? Mth.lerp(partial, lastRightUse, rightUse) : Mth.lerp(partial, lastLeftUse, leftUse);
    }
    UseAnim action(boolean right) { return right ? rightAction : leftAction; }

    private SuitGait(Player player) {
        travel.sample(player);
        since = player.tickCount;
    }

    static SuitGait get(Player player) {
        return TRACKS.computeIfAbsent(player, SuitGait::new);
    }

    static void update(Player player) {
        if (!ClientSuitState.isWearing(player)) {
            TRACKS.remove(player);
            return;
        }
        get(player).advance(player);
    }

    private void advance(Player player) {
        Vec3 delta = travel.sample(player);
        double distance = delta.horizontalDistance();
        if (distance > 1.5) distance = 0; // A teleport has no footfall.
        lastCrouch = crouch;
        crouch = Mth.approach(crouch, player.isCrouching() ? 1 : 0, .22F);
        lastAirborne = airborne;
        airborne = Mth.approach(airborne, !player.onGround() && !player.isInWater() ? 1 : 0, .25F);
        lastLeftUse = leftUse;
        lastRightUse = rightUse;
        boolean usingRight = (player.getMainArm() == HumanoidArm.RIGHT)
                == (player.getUsedItemHand() == InteractionHand.MAIN_HAND);
        rightUse = Mth.approach(rightUse, player.isUsingItem() && usingRight ? 1 : 0, .33F);
        leftUse = Mth.approach(leftUse, player.isUsingItem() && !usingRight ? 1 : 0, .33F);
        if (player.isUsingItem()) {
            if (usingRight) rightAction = player.getUseItem().getUseAnimation();
            else leftAction = player.getUseItem().getUseAnimation();
        }
        int next = PlayerSuitRenderer.poseFor(player);
        if (next <= 2 && player.onGround()) {
            next = distance <= 0.002 ? 0 : player.isSprinting() ? 2 : 1;
        }
        if (next != pose) {
            outgoingTime = time(player, 1F);
            outgoingPose = pose;
            since = player.tickCount;
            pose = next;
        }
        previousPhase = phase;
        if ((pose == 1 || pose == 2) && player.onGround()) {
            double facing = delta.dot(Vec3.directionFromRotation(0, player.yBodyRot));
            double travel = facing < -0.45 * distance ? -distance : distance;
            double stride = (pose == 2 ? 3.15 : 2.45 - .87 * crouch)
                    * com.netpass.powerarmor.suit.ModelStyle.bodyScale();
            phase += travel / stride;
            if (Math.floor(phase * 2) != Math.floor(previousPhase * 2) && !player.isSilent()) {
                player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), PASounds.STEP.get(),
                        SoundSource.PLAYERS, pose == 2 ? 0.83F : 0.62F, 0.82F + Math.floorMod((long)Math.floor(phase * 2), 2)*0.07F, false);
            }
        }
    }

    BedrockAnimation clip() { return SuitAssets.pose(pose, false); }
    BedrockAnimation outgoing() { return SuitAssets.pose(outgoingPose, false); }
    double outgoingTime(float partial) {
        if (outgoingPose == 1 || outgoingPose == 2) {
            return Mth.lerp((double)partial, previousPhase, phase) * outgoing().length();
        }
        return outgoingTime;
    }

    double time(Player player, float partial) {
        if (pose == 1 || pose == 2) {
            return Mth.lerp((double)partial, previousPhase, phase) * clip().length();
        }
        return (player.tickCount - since + partial) / 20.0;
    }

    float mix(Player player, float partial) {
        float t = Mth.clamp((player.tickCount - since + partial) / FADE_TICKS, 0, 1);
        return t*t*(3-2*t);
    }
}
