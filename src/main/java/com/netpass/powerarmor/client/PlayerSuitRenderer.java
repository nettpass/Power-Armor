package com.netpass.powerarmor.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.netpass.powerarmor.client.anim.BedrockAnimation;
import com.netpass.powerarmor.client.anim.SuitAssets;
import com.netpass.powerarmor.client.anim.SuitMeshRenderer;
import com.netpass.powerarmor.entity.PowerArmorEntity;
import com.netpass.powerarmor.registry.PAEntities;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.player.Player;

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

    private record Motion(int pose, int since) {}
    private final java.util.Map<Player, Motion> motion = new java.util.WeakHashMap<>();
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
        int pose = poseFor(player);
        Motion current = motion.get(player);
        if (current == null || current.pose() != pose) {
            current = new Motion(pose, player.tickCount);
            motion.put(player, current);
        }
        BedrockAnimation animation = SuitAssets.pose(pose, false);
        double time = (player.tickCount - current.since() + partialTick) / 20.0;
        poseStack.pushPose();
        // Ванильный рендер игрока уже повернул стек по yaw тела, поэтому
        // здесь только разворот модели на 180 градусов.
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - net.minecraft.util.Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot)));
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(SuitAssets.TEXTURE));
        SuitMeshRenderer.render(poseStack, consumer, SuitAssets.model(), animation, time, packedLight,
                MODEL_SCALE);
        poseStack.popPose();
    }

    /** Поза для анимации по состоянию игрока. */
    public static int poseFor(Player player) {
        if (!player.isAlive()) return 6;
        boolean moving = player.walkAnimation.isMoving() || player.getDeltaMovement().horizontalDistanceSqr() > 0.001;
        if (player.isSwimming() || player.isInWater()) {
            return 4;
        }
        if (!player.onGround() && Math.abs(player.getDeltaMovement().y) > 0.06) {
            return 5;
        }
        if (player.isShiftKeyDown()) {
            return 3;
        }
        if (player.isSprinting() && moving) {
            return 2;
        }
        return moving ? 1 : 0;
    }

}
