package com.netpass.powerarmor.client;

import net.minecraft.world.entity.player.Player;

/** Sample the actual rendered gait in the isolated client scenario. */
public final class GaitProbe {
    private GaitProbe() {}
    public static double phase(Player player) {
        SuitGait gait = SuitGait.get(player);
        return gait.time(player, 1F) / gait.clip().length();
    }
}
