package com.netpass.powerarmor.client;

import com.netpass.powerarmor.client.anim.BedrockAnimation;
import com.netpass.powerarmor.client.anim.SuitAssets;
import com.netpass.powerarmor.registry.PASounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.WeakHashMap;

/** Distance drives heel strikes and pose sampling on the same clock for each visible pilot. */
final class SuitGait {
    private static final WeakHashMap<Player, SuitGait> TRACKS = new WeakHashMap<>();
    private static final int FADE_TICKS = 5;
    private Vec3 last;
    private double phase, previousPhase, outgoingTime;
    private int pose, outgoingPose, since;

    private SuitGait(Player player) {
        last = player.position();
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
        Vec3 delta = player.position().subtract(last);
        last = player.position();
        double distance = delta.horizontalDistance();
        if (distance > 1.5) distance = 0; // A teleport has no footfall.
        int next = PlayerSuitRenderer.poseFor(player);
        if (next == 0 && player.onGround() && distance > 0.025) next = player.isSprinting() ? 2 : 1;
        if (next != pose) {
            outgoingTime = time(player, 1F);
            outgoingPose = pose;
            since = player.tickCount;
            pose = next;
        }
        previousPhase = phase;
        if ((pose == 1 || pose == 2) && player.onGround()) {
            phase += distance / (pose == 2 ? 3.85 : 3.35);
            if ((long)(phase * 2) != (long)(previousPhase * 2) && !player.isSilent()) {
                player.level().playLocalSound(player.getX(), player.getY(), player.getZ(), PASounds.STEP.get(),
                        SoundSource.PLAYERS, pose == 2 ? 0.83F : 0.62F, 0.82F + (float)((long)(phase*2) % 2)*0.07F, false);
            }
        }
    }

    BedrockAnimation clip() { return SuitAssets.pose(pose, false); }
    BedrockAnimation outgoing() { return SuitAssets.pose(outgoingPose, false); }
    double outgoingTime() { return outgoingTime; }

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
