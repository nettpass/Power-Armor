package com.netpass.powerarmor.mixin;

import com.netpass.powerarmor.suit.SuitProtection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Optional FalloutZone 1.0.0 integration. Apply to the remaining dose before iodine and accumulation. */
@Pseudo
@Mixin(targets = "com.netpass.falloutzone.radiation.RadiationScanner", remap = false)
abstract class FalloutRadiationMixin {
    @Inject(method = "suitProtection", at = @At("RETURN"), cancellable = true, require = 1)
    private static void powerarmor$shield(LivingEntity entity, @Coerce Object snapshot,
                                           CallbackInfoReturnable<Double> result) {
        if (!(entity instanceof ServerPlayer player)) return;
        double shield = SuitProtection.exposureShield(player);
        if (shield > 0) result.setReturnValue(1 - (1 - result.getReturnValue()) * (1 - shield));
    }
}
