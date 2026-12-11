package com.netpass.powerarmor.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.netpass.powerarmor.suit.BoardingMotion;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;

/** Split the player's own skin at elbows and knees so hands can reach while the feet climb. */
final class BoardingPilotRenderer {
    private static final ModelPart CLASSIC = rig(false);
    private static final ModelPart SLIM = rig(true);
    private BoardingPilotRenderer() {}

    private static PartDefinition box(PartDefinition parent, String name, float px, float py, float pz,
                                      int u, int v, float x, float y, float z, int w, int h, int d,
                                      float padding) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u,v)
                .addBox(x,y,z,w,h,d,new CubeDeformation(padding)), PartPose.offset(px,py,pz));
    }

    private static void limb(PartDefinition parent, String name, float pivot, float y,
                             int width, int u, int v, int outerU, int outerV) {
        var upper = box(parent,name,pivot,y,0,u,v,-width/2F,0,-2,width,6,4,0);
        box(upper,"layer",0,0,0,outerU,outerV,-width/2F,0,-2,width,6,4,.23F);
        var lower = box(upper,"joint",0,6,0,u,v+6,-width/2F,0,-2,width,6,4,0);
        box(lower,"layer",0,0,0,outerU,outerV+6,-width/2F,0,-2,width,6,4,.23F);
    }

    private static ModelPart rig(boolean slim) {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        var chest = box(root,"chest",0,12,0,16,16,-4,-12,-2,8,12,4,0);
        box(chest,"jacket",0,0,0,16,32,-4,-12,-2,8,12,4,.25F);
        var head = box(chest,"head",0,-12,0,0,0,-4,-8,-4,8,8,8,0);
        box(head,"hat",0,0,0,32,0,-4,-8,-4,8,8,8,.45F);
        int w = slim ? 3 : 4;
        limb(chest,"right_arm",-4-w/2F,-12,w,40,16,40,32);
        limb(chest,"left_arm",4+w/2F,-12,w,32,48,48,48);
        limb(root,"right_leg",-1.95F,12,4,0,16,0,32);
        limb(root,"left_leg",1.95F,12,4,16,48,0,48);
        return LayerDefinition.create(mesh,64,64).bakeRoot();
    }

    private static void joint(ModelPart part, float swing, float bend, float spread, boolean outer) {
        part.xRot = swing * Mth.DEG_TO_RAD;
        part.zRot = spread * Mth.DEG_TO_RAD;
        part.getChild("joint").xRot = bend * Mth.DEG_TO_RAD;
        part.getChild("layer").visible = outer;
        part.getChild("joint").getChild("layer").visible = outer;
    }

    static void render(AbstractClientPlayer pilot, float t, PoseStack stack,
                       MultiBufferSource buffer, int light) {
        if (pilot.isInvisible() || t >= .94F) return;
        var skin = pilot.getSkin();
        var root = skin.model() == PlayerSkin.Model.SLIM ? SLIM : CLASSIC;
        var chest = root.getChild("chest");
        var head = chest.getChild("head");
        float grab = BoardingMotion.ease(t,.10F,.33F) * (1-BoardingMotion.ease(t,.60F,.82F));
        float lead = BoardingMotion.ease(t,.19F,.39F) * (1-BoardingMotion.ease(t,.43F,.68F));
        float trail = BoardingMotion.ease(t,.43F,.57F) * (1-BoardingMotion.ease(t,.58F,.78F));
        float lean = BoardingMotion.ease(t,.12F,.32F) * (1-BoardingMotion.ease(t,.51F,.76F));
        chest.xRot = (.06F + .47F * lean);
        chest.zRot = .10F * (lead-trail);
        head.xRot = -.6F * chest.xRot;
        // Once the head passes the collar, the helmet occludes the skin and its outer layer.
        head.visible = t < .77F;
        head.z = -2.3F * BoardingMotion.ease(t, .56F, .77F);
        chest.getChild("jacket").visible = pilot.isModelPartShown(PlayerModelPart.JACKET);
        head.getChild("hat").visible = pilot.isModelPartShown(PlayerModelPart.HAT);
        joint(chest.getChild("right_arm"),-4-61*grab,-10-31*grab,4+12*grab,pilot.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE));
        joint(chest.getChild("left_arm"),-3-52*grab,-8-46*grab,-4-12*grab,pilot.isModelPartShown(PlayerModelPart.LEFT_SLEEVE));
        joint(root.getChild("left_leg"),-65*lead,73*lead,0,pilot.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG));
        joint(root.getChild("right_leg"),6*lead-51*trail,19*lead+66*trail,0,pilot.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG));
        var feet = BoardingMotion.localFeet(t);
        stack.pushPose();
        stack.translate(feet.x,feet.y,feet.z);
        stack.scale(-.9375F,-.9375F,.9375F);
        stack.translate(0,-1.5,0);
        root.render(stack, buffer.getBuffer(RenderType.entityCutoutNoCull(skin.texture())), light, OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }
}
