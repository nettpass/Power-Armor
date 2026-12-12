package com.netpass.powerarmor.client;

import com.netpass.powerarmor.client.anim.BedrockAnimation;
import com.netpass.powerarmor.client.anim.SuitMeshRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.UseAnim;

/** Per-frame posing in the Blockbench rig's Y-up coordinates, shared by armor and held items. */
final class PilotMotion implements SuitMeshRenderer.Layer {
    private final AbstractClientPlayer player;
    private final SuitGait gait;
    private final float partial, crouch, prone, flight, pitch, yaw, strike, twist, lift;
    private final boolean mainRight, swingRight;
    private final float age, climbPhase;
    private final boolean climbing, seated;

    PilotMotion(AbstractClientPlayer player, SuitGait gait, float partial) {
        this.player = player;
        this.gait = gait;
        this.partial = partial;
        seated = player.isPassenger() && player.getVehicle().shouldRiderSit();
        climbing = !seated && player.onClimbable() && !player.onGround();
        climbPhase = (float) (Mth.lerp(partial, player.yo, player.getY()) * Math.PI);
        crouch = seated || climbing ? 0 : smooth(gait.crouch(partial));
        prone = player.isFallFlying() || player.isAutoSpinAttack() ? 1 : player.getSwimAmount(partial);
        flight = seated || climbing ? 0 : gait.airborne(partial) * (1 - prone);
        pitch = Mth.clamp(player.getViewXRot(partial), -55, 55);
        yaw = Mth.clamp(Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot)
                - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)), -67, 67);
        age = player.tickCount + partial;
        mainRight = player.getMainArm() == HumanoidArm.RIGHT;
        swingRight = (player.swingingArm != InteractionHand.OFF_HAND) == mainRight;
        float t = player.getAttackAnim(partial);
        float rise = smooth(t / .30F);
        float through = smooth((t - .30F) / .32F);
        float recovery = 1 - smooth((t - .62F) / .38F);
        lift = rise * (1 - through);
        strike = through * recovery;
        twist = (swingRight ? 1 : -1) * (lift * -13 + strike * 21);
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override
    public void adjust(String bone, BedrockAnimation.Channel channel, float[] v) {
        if (channel == BedrockAnimation.Channel.POSITION) {
            if (bone.equals("hips")) {
                v[1] -= 6.22F * crouch + 5.2F * prone + (seated ? 5 : 0);
                v[1] *= com.netpass.powerarmor.suit.ModelStyle.bodyScale();
                v[2] += 1.85F * crouch;
            }
            return;
        }
        boolean right = bone.startsWith("right_");
        int sign = right ? 1 : -1;
        switch (bone) {
            case "hips" -> v[0] -= 88 * prone;
            case "torso" -> {
                v[0] = Mth.lerp(prone, v[0], -2) - 21 * crouch - 8 * strike + 4 * lift;
                v[1] += twist - yaw * .22F;
                v[2] += twist * .14F;
            }
            case "head" -> {
                v[0] = Mth.lerp(prone, v[0], 62) + 17 * crouch - pitch * .79F + 5 * strike;
                v[1] -= yaw * .77F + twist * .62F;
            }
            case "left_leg", "right_leg" -> {
                v[0] = v[0] * (1 - .55F * crouch) + 56 * crouch + flight * (right ? 15 : 30);
                v[2] += sign * crouch * 6;
                if (seated) bend(v, 1, 81, -sign * 9, sign * 10);
                if (climbing) v[0] = 39 + sign * Mth.sin(climbPhase) * 26;
            }
            case "left_shin", "right_shin" -> {
                v[0] = v[0] * (1 - .73F * crouch) - 114 * crouch - flight * (right ? 36 : 47);
                if (seated) v[0] = -76;
                if (climbing) v[0] = -47 - sign * Mth.sin(climbPhase) * 38;
            }
            case "left_foot", "right_foot" -> {
                v[0] = v[0] * (1 - .6F * crouch) + 58 * crouch + flight * 9;
                v[2] -= sign * crouch * 6;
            }
            case "right_arm", "left_arm" -> arm(right, false, v);
            case "right_forearm", "left_forearm" -> arm(right, true, v);
        }
    }

    private void arm(boolean right, boolean elbow, float[] v) {
        int s = right ? 1 : -1;
        boolean carrying = !(mainRight == right ? player.getMainHandItem() : player.getOffhandItem()).isEmpty();
        if (elbow) {
            v[0] += 18 * crouch + 13 * flight;
            if (carrying) v[0] = v[0] * .56F + 24;
        } else {
            v[0] += 24 * crouch + 10 * flight;
            v[2] += s * (4 + 5 * crouch);
            if (carrying) v[0] = v[0] * .54F + 9;
        }
        if (climbing) {
            float reach = s * Mth.sin(climbPhase);
            bend(v, 1, elbow ? 33 + 19 * reach : 94 - 48 * reach, s * 6, s * 5);
        } else if (seated) {
            bend(v, 1, elbow ? 34 : 17, s * 4, s * 7);
        } else if (prone > 0) {
            // With the hips horizontal a forward reach is 180 degrees in local space.
            float stroke = Mth.sin(age * .25F) * s;
            if (player.isFallFlying()) bend(v, prone, elbow ? 4 : -6, 0, s * 14);
            else bend(v, prone, elbow ? 23 - 17 * stroke : 80 + 79 * stroke, s * 9, s * 20);
        }
        if (right == swingRight) {
            float amount = strike + lift;
            float forward = elbow ? 8 : 66 - pitch * .82F;
            float up = elbow ? 54 : 87 - pitch * .48F;
            v[0] = (1 - amount) * v[0] + up * lift + forward * strike;
            v[1] += s * (elbow ? 8 : 15) * strike;
            v[2] += s * (elbow ? -12 : 18) * lift;
        } else if (!elbow) {
            v[0] -= 18 * strike;
        }
        float weight = smooth(gait.use(right, partial));
        UseAnim action = gait.action(right);
        if (weight > 0 && action != null) {
            float bob = Mth.sin(age * 1.4F);
            switch (action) {
                case EAT, DRINK, TOOT_HORN -> bend(v, weight, elbow ? 78 + 5 * bob : 46 - pitch * .44F, s * (elbow ? 31 : 42), -s * 16);
                case BLOCK -> bend(v, weight, elbow ? 47 : 39 - pitch * .6F, s * (elbow ? 35 : 13), -s * 9);
                case SPYGLASS -> bend(v, weight, elbow ? 68 : 63 - pitch * .8F, s * 29, -s * 12);
                case BOW, CROSSBOW -> bend(v, weight, elbow ? 42 : 62 - pitch, s * 23 - yaw * .65F, s * 14);
                case SPEAR -> bend(v, weight, elbow ? 47 : 113 - pitch, -s * 16, s * 22);
                case BRUSH -> bend(v, weight, elbow ? 38 + 14 * bob : 30 - pitch * .62F, s * 9, 0);
                default -> bend(v, weight, elbow ? 19 : 54 - pitch * .8F, s * 12, 0);
            }
        }
        UseAnim other = gait.action(!right);
        if (other == UseAnim.BOW || other == UseAnim.CROSSBOW)
            bend(v, smooth(gait.use(!right, partial)), elbow ? 6 : 86 - pitch, s * 22 - yaw * .7F, 0);
    }

    private static void bend(float[] v, float weight, float x, float y, float z) {
        v[0] = Mth.lerp(weight, v[0], x);
        v[1] = Mth.lerp(weight, v[1], y);
        v[2] = Mth.lerp(weight, v[2], z);
    }
}
