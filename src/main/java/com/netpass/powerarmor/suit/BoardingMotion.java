package com.netpass.powerarmor.suit;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Entry runs from the step to the cockpit. Dismount retraces that path. */
public final class BoardingMotion {
    public static final int TICKS = 64;
    private BoardingMotion() {}

    public static float ease(float phase, float start, float end) {
        float t = Mth.clamp((phase - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    public static float aperture(float phase) {
        return 1 - ease(phase, .75F, 1);
    }

    public static Vec3 localFeet(float phase) {
        float step = ease(phase, .18F, .46F);
        float pull = ease(phase, .40F, .75F);
        double rear = 1.40 - .60 * step - .80 * pull;
        double lift = .10 * step + (ModelStyle.tall() ? .73 : .23) * pull + .12 * step * (1 - pull);
        return new Vec3(.08 * step * (1 - pull), lift, rear);
    }
}
