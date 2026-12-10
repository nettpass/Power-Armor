package com.netpass.powerarmor.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Draws Blockbench geometry in its native, Y-up coordinate system. */
public final class SuitMeshRenderer {
    private SuitMeshRenderer() {}

    public static void render(PoseStack pose, VertexConsumer vertices, BedrockModel model,
                              BedrockAnimation animation, double time, int light, float scale) {
        for (var bone : model.bones()) {
            pose.pushPose();
            animate(pose, model, bone, animation, time, scale);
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

    private static void animate(PoseStack pose, BedrockModel model, BedrockModel.Bone bone,
                                BedrockAnimation clip, double time, float scale) {
        if (clip == null) return;
        if (bone.parent() != null) animate(pose, model, model.bone(bone.parent()), clip, time, scale);
        float[] motion = new float[3];
        clip.sample(bone.name(), BedrockAnimation.Channel.POSITION, time, motion);
        pose.translate(motion[0] * scale, motion[1] * scale, motion[2] * scale);
        clip.sample(bone.name(), BedrockAnimation.Channel.ROTATION, time, motion);
        rotateAt(pose, bone.pivot(), motion, scale);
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