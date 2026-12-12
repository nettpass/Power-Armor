package com.netpass.powerarmor.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.client.anim.BedrockAnimation;
import com.netpass.powerarmor.client.anim.SuitAssets;
import com.netpass.powerarmor.client.anim.SuitMeshRenderer;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;

/**
 * Рендерер костюма без внешних движков.
 *
 * <p>Модель рисуется напрямую через {@link VertexConsumer} — это быстрее и
 * проще, чем городить BakedModel: костюм состоит из 28 кубов, и каждый кадр
 * их можно трансформировать на месте, не кэшируя меши.
 */
public class PowerArmorRenderer extends EntityRenderer<PowerArmorEntity> {

    /** Масштаб «пиксели модели → блоки». */
    private static final float SCALE = 1.0F / 16.0F;

    /** Смещение модели: пивот корня находится на уровне ног. */
    private static final float MODEL_Y_OFFSET = 0.0F;

    public PowerArmorRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.65F;
        this.shadowStrength = 0.7F;
    }

    @Override
    public void render(PowerArmorEntity entity, float entityYaw, float partialTick, PoseStack poseStack,
                       MultiBufferSource buffer, int packedLight) {
        if (entity.isInvisible() || (entity.isOccupied() && !entity.transitioning())) {
            return;
        }
        float phase = entity.boardingPhase(partialTick);
        double hatch = entity.transitioning() ? .75 * com.netpass.powerarmor.suit.BoardingMotion.aperture(phase)
                : entity.hatchTime(partialTick);
        String clip = entity.servicing() ? "service" : hatch > 0 ? "open" : "stand";
        double time = entity.servicing() ? entity.serviceTime(partialTick) : hatch;
        BedrockAnimation animation = SuitAssets.byName(clip);
        boolean opening = clip.equals("open") && com.netpass.powerarmor.suit.ModelStyle.tall();
        if (opening) time = animation.length() * hatch / .75D;

        poseStack.pushPose();
        // Модель нарисована лицом к +Z, а сущность смотрит по -Z, поэтому
        // поворачиваем её на 180 градусов вокруг вертикали.
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F - entityYaw));
        // Одна единица Blockbench равна 1/16 блока.
        poseStack.translate(0.0, MODEL_Y_OFFSET, 0.0);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(entity)));
        SuitMeshRenderer.render(poseStack, consumer, SuitAssets.model(entity.series()), animation, time,
                opening ? SuitAssets.byName("stand") : null, 0,
                opening ? com.netpass.powerarmor.suit.BoardingMotion.ease((float) hatch, 0, .25F) : 1,
                packedLight, SCALE, entity.coreInstalled() || entity.servicing(), entity.depleted(), null);
        if (entity.boardingPilot() instanceof net.minecraft.client.player.AbstractClientPlayer pilot)
            BoardingPilotRenderer.render(pilot, phase, poseStack, buffer, packedLight);
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (entity.servicing() && mc.player != null && !mc.player.isInvisible() && entity.operatedBy(mc.player)
                && mc.options.getCameraType().isFirstPerson()) {
            renderServiceHand(entity, partialTick, poseStack, buffer, packedLight, animation);
        }
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    private static void renderServiceHand(PowerArmorEntity suit, float partial, PoseStack pose,
                                          MultiBufferSource buffer, int light, BedrockAnimation clip) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        var model = SuitAssets.model(suit.series());
        float time = suit.serviceTime(partial);
        boolean right = suit.usesRightArm();
        // Resolve the moving cap into entity-local space. The hand follows it while the
        // sleeve stays connected to the player's shoulder just outside the camera.
        var socket = new PoseStack();
        SuitMeshRenderer.animate(socket, model, model.bone("core"), clip, time, null, 0, 1, SCALE);
        float[] pivot = model.bone("core").pivot();
        var wrist = socket.last().pose().transformPosition(new org.joml.Vector3f(
                pivot[0]*SCALE, pivot[1]*SCALE - .02F, pivot[2]*SCALE + .10F));
        var player = mc.player;
        var look = player.getViewVector(partial);
        var side = look.cross(new net.minecraft.world.phys.Vec3(0, 1, 0)).normalize();
        var shoulderWorld = player.getEyePosition(partial).add(side.scale(right ? .32 : -.32))
                .add(look.scale(-.12)).add(0,-.34,0);
        var shoulder = shoulderWorld.subtract(suit.position()).yRot((float)Math.toRadians(suit.getYRot()-180)).toVector3f();
        float release = net.minecraft.util.Mth.clamp((time - 1.52F)/.28F, 0F, 1F);
        wrist.lerp(shoulder, .88F * release * release);
        var reach = new org.joml.Vector3f(wrist).sub(shoulder);
        float length = Math.max(.01F, reach.length());
        pose.pushPose();
        pose.translate(shoulder.x, shoulder.y, shoulder.z);
        pose.mulPose(new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(0,1,0),reach.normalize()));
        pose.scale(.82F, length / .75F, .82F);
        pose.translate((right ? 6F : -6F)*SCALE, 0, 0);
        var renderer = (net.minecraft.client.renderer.entity.player.PlayerRenderer)
                mc.getEntityRenderDispatcher().getRenderer(mc.player);
        if (right) renderer.renderRightHand(pose, buffer, light, mc.player);
        else renderer.renderLeftHand(pose, buffer, light, mc.player);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(PowerArmorEntity entity) {
        return SuitAssets.texture(entity.series());
    }

    /** {@return лог-строка для отладки ассетов} */
    public static String debug() {
        return PowerArmor.MOD_ID + " " + SuitAssets.describe();
    }


}
