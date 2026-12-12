package com.netpass.powerarmor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.netpass.powerarmor.client.anim.SuitAssets;
import com.netpass.powerarmor.client.anim.SuitMeshRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * Отрисовка костюма на месте игрока.
 *
 * <p>Игрок внутри сущности не рисуется ванильной моделью: вместо неё
 * вызывается этот класс. Он подставляет костюм в точку игрока и поворачивает
 * его на тот же угол, что и ванильная модель — поэтому позы, ходьба и
 * повороты совпадают.
 */
public final class PlayerSuitRenderer {

    /** Единственный экземпляр: рендерер не хранит состояния. */
    public static final PlayerSuitRenderer INSTANCE = new PlayerSuitRenderer();

    /** Первое лицо: костюм не должен закрывать обзор. */
    private static final float MODEL_SCALE = 1.0F / 16.0F;

    private PlayerSuitRenderer() {}

    /**
     * Рисует костюм вместо игрока.
     *
     * @param player      игрок
     * @param poseStack   стек, уже сдвинутый в точку игрока
     * @param buffer      буфер отрисовки
     * @param packedLight упакованный свет
     * @param partialTick частичный тик
     */
    public void renderSuitFor(AbstractClientPlayer player, PoseStack poseStack, MultiBufferSource buffer,
                              int packedLight, float partialTick) {
        SuitGait gait = SuitGait.get(player);
        var link = ClientSuitState.link(player);
        var model = SuitAssets.model(link.series());
        var layer = new PilotMotion(player, gait, partialTick);
        double time = gait.time(player, partialTick);
        double oldTime = gait.outgoingTime(partialTick);
        float blend = gait.mix(player, partialTick);
        poseStack.pushPose();
        float size = player.getScale();
        // Cancel the vanilla render offset. The exoskeleton bends at the knees instead.
        if (player.isCrouching()) poseStack.translate(0, size / 8, 0);
        poseStack.scale(size, size, size);
        if (player.isSleeping() && player.getBedOrientation() != null) {
            poseStack.mulPose(Axis.YP.rotationDegrees(-player.getBedOrientation().toYRot()));
            poseStack.translate(0, .42, -1.85);
            poseStack.mulPose(Axis.XP.rotationDegrees(90));
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180 - net.minecraft.util.Mth.rotLerp(
                    partialTick, player.yBodyRotO, player.yBodyRot)));
        }
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(
                SuitAssets.texture(link.series())));
        SuitMeshRenderer.render(poseStack, consumer, model, gait.clip(), time, gait.outgoing(), oldTime,
                blend, packedLight, MODEL_SCALE, link.coreInstalled(), link.energy() == 0, layer);
        // Emit items after all armor vertices: item rendering can flush the current buffer.
        for (var arm : HumanoidArm.values()) {
            boolean left = arm == HumanoidArm.LEFT;
            var stack = arm == player.getMainArm() ? player.getMainHandItem() : player.getOffhandItem();
            if (stack.isEmpty()) continue;
            var forearm = model.bone(left ? "left_forearm" : "right_forearm");
            poseStack.pushPose();
            SuitMeshRenderer.animate(poseStack, model, forearm, gait.clip(), time, gait.outgoing(), oldTime,
                    blend, MODEL_SCALE, layer);
            // Hand centres measured from the two Blockbench rigs, in model pixels.
            boolean wide = Math.abs(forearm.pivot()[0]) > 10;
            poseStack.translate((left ? -1 : 1) * (wide ? 11.7 : 9.8) / 16,
                    (wide ? 13.5 : 14.1) * com.netpass.powerarmor.suit.ModelStyle.bodyScale() / 16, (wide ? -3.7 : -2.65) / 16);
            // A torch's generated mesh is only ten pixels tall. Keep its tip outside the gauntlet.
            if (stack.getItem() instanceof net.minecraft.world.item.BlockItem block
                    && block.getBlock() instanceof net.minecraft.world.level.block.TorchBlock) {
                poseStack.translate(0, .047, -.09);
                poseStack.mulPose(Axis.XP.rotationDegrees(-47));
            } else {
                poseStack.mulPose(Axis.XP.rotationDegrees(-90));
            }
            var context = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                    : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                    .renderItem(player, stack, context, left, poseStack, buffer, packedLight);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    /** Поза для анимации по состоянию игрока. */
    public static int poseFor(Player player) {
        if (!player.isAlive()) return 6;
        boolean moving = player.walkAnimation.isMoving() || player.getDeltaMovement().horizontalDistanceSqr() > 0.001;
        if (player.isVisuallySwimming() || player.isFallFlying()) {
            return 4;
        }
        if (!player.onGround() && Math.abs(player.getDeltaMovement().y) > 0.06) {
            return 5;
        }
        // Crouch is layered over idle or walk, so it never freezes the stride.
        if (player.isSprinting() && moving) {
            return 2;
        }
        return moving ? 1 : 0;
    }

}
