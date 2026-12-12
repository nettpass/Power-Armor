package com.netpass.powerarmor.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Draws Blockbench geometry in its native, Y-up coordinate system. */
public final class SuitMeshRenderer {
    private SuitMeshRenderer() {}

    @FunctionalInterface
    public interface Layer {
        void adjust(String bone, BedrockAnimation.Channel channel, float[] values);
    }

    public static void render(PoseStack pose, VertexConsumer vertices, BedrockModel model,
                              BedrockAnimation animation, double time, int light, float scale, boolean coreVisible) {
        render(pose, vertices, model, animation, time, null, 0, 1, light, scale, coreVisible);
    }

    public static void render(PoseStack pose, VertexConsumer vertices, BedrockModel model,
                              BedrockAnimation animation, double time, BedrockAnimation outgoing, double outgoingTime,
                              float mix, int light, float scale, boolean coreVisible) {
        render(pose, vertices, model, animation, time, outgoing, outgoingTime, mix, light, scale, coreVisible, null);
    }

    public static void render(PoseStack pose, VertexConsumer vertices, BedrockModel model,
                              BedrockAnimation animation, double time, BedrockAnimation outgoing, double outgoingTime,
                              float mix, int light, float scale, boolean coreVisible, Layer layer) {
        for (var bone : model.bones()) {
            if (!coreVisible && bone.name().equals("core")) continue;
            pose.pushPose();
            animate(pose, model, bone, animation, time, outgoing, outgoingTime, mix, scale, layer);
            drawBone(pose, vertices, bone, light, scale);
            pose.popPose();
        }
    }

    public static void drawBone(PoseStack pose, VertexConsumer vertices, BedrockModel.Bone bone, int light, float scale) {
        for (var cube : bone.cubes()) {
            pose.pushPose();
            rotateAt(pose, cube.pivot(), cube.rotation(), scale);
            cube.mesh().compile(pose.last(), vertices, light, OverlayTexture.NO_OVERLAY, -1);
            pose.popPose();
        }
    }

    public static void animate(PoseStack pose, BedrockModel model, BedrockModel.Bone bone,
                                BedrockAnimation clip, double time, BedrockAnimation outgoing, double outgoingTime, float mix, float scale) {
        animate(pose, model, bone, clip, time, outgoing, outgoingTime, mix, scale, null);
    }

    public static void animate(PoseStack pose, BedrockModel model, BedrockModel.Bone bone,
                               BedrockAnimation clip, double time, BedrockAnimation outgoing, double outgoingTime,
                               float mix, float scale, Layer layer) {
        if (clip == null) return;
        if (bone.parent() != null) animate(pose, model, model.bone(bone.parent()), clip, time, outgoing, outgoingTime, mix, scale, layer);
        float[] motion = new float[3];
        sample(bone.name(), BedrockAnimation.Channel.POSITION, clip, time, outgoing, outgoingTime, mix, motion);
        if (layer != null) layer.adjust(bone.name(), BedrockAnimation.Channel.POSITION, motion);
        pose.translate(motion[0] * scale, motion[1] * scale, motion[2] * scale);
        sample(bone.name(), BedrockAnimation.Channel.ROTATION, clip, time, outgoing, outgoingTime, mix, motion);
        if (layer != null) layer.adjust(bone.name(), BedrockAnimation.Channel.ROTATION, motion);
        rotateAt(pose, bone.pivot(), motion, scale);
    }

    private static void sample(String bone, BedrockAnimation.Channel channel, BedrockAnimation clip, double time,
                               BedrockAnimation outgoing, double outgoingTime, float mix, float[] result) {
        clip.sample(bone, channel, time, result);
        if (mix >= 1 || outgoing == null) return;
        float[] previous = new float[3];
        outgoing.sample(bone, channel, outgoingTime, previous);
        for (int i = 0; i < 3; i++) result[i] = net.minecraft.util.Mth.lerp(mix, previous[i], result[i]);
    }

    private static void rotateAt(PoseStack pose, float[] pivot, float[] degrees, float scale) {
        if (degrees[0] == 0 && degrees[1] == 0 && degrees[2] == 0) return;
        pose.translate(pivot[0] * scale, pivot[1] * scale, pivot[2] * scale);
        pose.mulPose(Axis.ZP.rotationDegrees(degrees[2]));
        pose.mulPose(Axis.YP.rotationDegrees(degrees[1]));
        pose.mulPose(Axis.XP.rotationDegrees(degrees[0]));
        pose.translate(-pivot[0] * scale, -pivot[1] * scale, -pivot[2] * scale);
    }

    public static int quadCount(BedrockModel model) {
        return model.bones().stream().mapToInt(b -> b.cubes().size() * 6).sum();
    }
}