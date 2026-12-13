package com.netpass.powerarmor.client;

import com.netpass.powerarmor.PowerArmor;
import com.netpass.powerarmor.network.PANetwork;
import com.netpass.powerarmor.network.SuitActionPayload;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Обработка нажатий клавиш на клиенте. */
@EventBusSubscriber(modid = PowerArmor.MOD_ID, value = Dist.CLIENT)
public final class PAClientEvents {

    private static boolean hatchClickHeld;
    private static boolean toggleHeld;

    @SubscribeEvent
    public static void onUse(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered event) {
        var mc = Minecraft.getInstance();
        // From the detached viewpoint the ray can hit the local player. Never send self-interactions.
        if (BoardingCamera.active(mc)) {
            event.setSwingHand(false);
            event.setCanceled(true);
            return;
        }
        if (!event.isUseItem() || event.getHand() != net.minecraft.world.InteractionHand.MAIN_HAND
                || mc.player == null || mc.player.getMainHandItem().getItem() instanceof com.netpass.powerarmor.item.PowerCellItem
                || mc.player.getMainHandItem().is(com.netpass.powerarmor.registry.PAItems.SERVO_REPAIR_KIT.get())
                || !(mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult hit)
                || !(hit.getEntity() instanceof com.netpass.powerarmor.entity.PowerArmorEntity suit)
                || suit.isOccupied() || suit.servicing()) return;
        if (hatchClickHeld) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
        hatchClickHeld = true;
    }

    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOWEST)
    public static void restrictMovement(net.neoforged.neoforge.client.event.MovementInputUpdateEvent event) {
        var player = event.getEntity();
        if (!com.netpass.powerarmor.suit.SuitAttributes.locked(player)) return;
        var input = event.getInput();
        // Block propulsion, not world motion. Gravity, knockback and moving decks still act on the player.
        input.forwardImpulse = input.leftImpulse = 0;
        input.up = input.down = input.left = input.right = input.jumping = false;
        if (player.getAbilities().flying) input.shiftKeyDown = false;
        if (player.isSprinting()) player.setSprinting(false);
    }

    private PAClientEvents() {
    }

    /** Опрашивает клавиши раз в тик и отправляет намерение на сервер. */
    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (!minecraft.options.keyUse.isDown()) hatchClickHeld = false;
        BoardingCamera.update(minecraft);
        if (minecraft.level != null && !minecraft.isPaused()) {
            for (var player : minecraft.level.players()) {
                boolean driving = ClientSuitState.isWearing(player) && !boarding(player);
                com.netpass.powerarmor.suit.SuitBody.resize(player, driving);
                SuitGait.update(player);
            }
        }
        if (minecraft.player == null || minecraft.screen != null) {
            // Нажатия не должны срабатывать в меню и чате.
            drain(PAKeys.TOGGLE_SUIT);
            drain(PAKeys.OPEN_SUIT);
            return;
        }
        if (!PAKeys.TOGGLE_SUIT.isDown()) toggleHeld = false;
        while (PAKeys.TOGGLE_SUIT.consumeClick()) {
            if (!toggleHeld) PANetwork.sendAction(SuitActionPayload.TOGGLE);
            toggleHeld = PAKeys.TOGGLE_SUIT.isDown();
        }
        while (PAKeys.OPEN_SUIT.consumeClick()) {
            PANetwork.sendAction(SuitActionPayload.OPEN_MENU);
        }
    }

    private static boolean boarding(net.minecraft.world.entity.player.Player player) {
        return !player.level().getEntitiesOfClass(com.netpass.powerarmor.entity.PowerArmorEntity.class,
                player.getBoundingBox().inflate(3), e -> e.transitioning() && e.pilotedBy(player)).isEmpty();
    }

    @SubscribeEvent
    public static void renderPilot(net.neoforged.neoforge.client.event.RenderPlayerEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.client.player.AbstractClientPlayer player)
                || !ClientSuitState.isWearing(player)) return;
        if (boarding(player)) {
            event.setCanceled(true);
            return;
        }
        PlayerSuitRenderer.INSTANCE.renderSuitFor(player, event.getPoseStack(), event.getMultiBufferSource(),
                event.getPackedLight(), event.getPartialTick());
        if (com.netpass.powerarmor.config.ArmorSettings.get().hidePlayerModel()) event.setCanceled(true);
    }

    @SubscribeEvent
    public static void hideHandDuringService(net.neoforged.neoforge.client.event.RenderHandEvent event) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        if (BoardingCamera.active(Minecraft.getInstance())) {
            event.setCanceled(true);
            return;
        }
        boolean right = (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND)
                == (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
        if (!player.level().getEntitiesOfClass(com.netpass.powerarmor.entity.PowerArmorEntity.class,
                player.getBoundingBox().inflate(3.5), suit -> suit.operatedBy(player) && suit.usesRightArm() == right).isEmpty()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void renderArm(net.neoforged.neoforge.client.event.RenderArmEvent event) {
        if (!ClientSuitState.isWearing(event.getPlayer())) return;
        if (!com.netpass.powerarmor.config.ArmorSettings.get().showArmsFirstPerson()) return;
        var model = com.netpass.powerarmor.client.anim.SuitAssets.model(ClientSuitState.link(event.getPlayer()).series());
        boolean right = event.getArm() == net.minecraft.world.entity.HumanoidArm.RIGHT;
        var forearm = model.bone(right ? "right_forearm" : "left_forearm");
        var upper = model.bone(right ? "right_arm" : "left_arm");
        var pose = event.getPoseStack();
        var vertices = event.getMultiBufferSource().getBuffer(net.minecraft.client.renderer.RenderType.entityCutoutNoCull(
                com.netpass.powerarmor.client.anim.SuitAssets.texture(ClientSuitState.link(event.getPlayer()).series())));
        pose.pushPose();
        pose.translate((right ? -6 : 6) / 16F, 2 / 16F, 0);
        pose.scale(-0.84F, -0.84F / com.netpass.powerarmor.suit.ModelStyle.bodyScale(), 0.84F);
        pose.translate(-upper.pivot()[0] / 16F, -upper.pivot()[1] / 16F, 0);
        com.netpass.powerarmor.client.anim.SuitMeshRenderer.drawBone(pose, vertices, forearm, event.getPackedLight(), 1 / 16F);
        com.netpass.powerarmor.client.anim.SuitMeshRenderer.drawBone(pose, vertices, upper, event.getPackedLight(), 1 / 16F);
        String side = right ? "right_" : "left_";
        for (String part : new String[]{"cuff", "bicep"}) {
            var panel = model.bone(side + part);
            if (panel != null) com.netpass.powerarmor.client.anim.SuitMeshRenderer.drawBone(
                    pose, vertices, panel, event.getPackedLight(), 1 / 16F);
        }
        pose.popPose();
        event.setCanceled(true);
    }

    private static void drain(net.minecraft.client.KeyMapping mapping) {
        while (mapping.consumeClick()) {
            // Просто опустошаем очередь, чтобы нажатия в меню не копились.
        }
    }
}
