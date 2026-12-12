package com.netpass.powerarmor.mixin;

import com.netpass.powerarmor.suit.SuitBody;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Player.class)
public abstract class PlayerBodyMixin implements SuitBody {
    @Unique private boolean powerarmor$driving;

    @Unique private boolean powerarmor$tall;

    @Override
    public void powerarmor$setDriving(boolean active) {
        boolean tall = active && com.netpass.powerarmor.suit.ModelStyle.tall();
        if (powerarmor$driving == active && powerarmor$tall == tall) return;
        powerarmor$tall = tall;
        powerarmor$driving = active;
        ((Player)(Object)this).refreshDimensions();
    }

    // Vanilla tests candidate poses through getDimensions before firing EntityEvent.Size.
    @Inject(method = "getDefaultDimensions", at = @At("HEAD"), cancellable = true)
    private void powerarmor$dimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> result) {
        if (powerarmor$driving && pose != Pose.SLEEPING && pose != Pose.DYING)
            result.setReturnValue(SuitBody.dimensions(pose));
    }
}
