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
        if (entity.isInvisible() || entity.isOccupied()) {
            return;
        }
        BedrockAnimation animation = SuitAssets.pose(entity.suitPose(), entity.suitOpen());
        double time = entity.suitOpen() ? entity.hatchTime(partialTick) : animationTime(entity, animation, partialTick);

        poseStack.pushPose();
        // Модель нарисована лицом к +Z, а сущность смотрит по -Z, поэтому
        // поворачиваем её на 180 градусов вокруг вертикали.
        poseStack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180.0F - entityYaw));
        // 1/16 переводит пиксели модели в блоки: костюм получается ростом 2.05 блока.
        poseStack.translate(0.0, MODEL_Y_OFFSET, 0.0);
        VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(getTextureLocation(entity)));
        SuitMeshRenderer.render(poseStack, consumer, SuitAssets.model(), animation, time, packedLight, SCALE);
        poseStack.popPose();
        super.render(entity, entityYaw, partialTick, poseStack, buffer, packedLight);
    }

    /**
     * Время внутри анимации.
     *
     * <p>Для зацикленных анимаций время берётся по фазе шага: так шаги не
     * «плывут» при смене скорости, а совпадают с движением игрока.
     */
    private static double animationTime(PowerArmorEntity entity, BedrockAnimation animation, float partialTick) {
        if (animation == null) {
            return 0.0;
        }
        float age = entity.tickCount + partialTick;
        if (!animation.loop()) {
            // Непрерывные анимации (прыжок, смерть) играют с начала.
            return age / 20.0;
        }
        if (animation.length() <= 0.0) {
            return 0.0;
        }
        return (age / 20.0) % animation.length();
    }

    @Override
    public ResourceLocation getTextureLocation(PowerArmorEntity entity) {
        return SuitAssets.TEXTURE;
    }

    /** {@return лог-строка для отладки ассетов} */
    public static String debug() {
        return PowerArmor.MOD_ID + " " + SuitAssets.describe();
    }


}
