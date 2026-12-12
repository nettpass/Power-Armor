package com.netpass.powerarmor.suit;

import java.util.Locale;

/** Stable IDs are shared by configuration, networking, saved suits and resource names. */
public enum SuitSeries {
    RAIDER("Рейдерская броня", 400, 950, .32, .70, .95, .60, .20),
    T45("T-45", 600, 1500, .45, .85, 1, .85, .40),
    T51B("T-51b", 800, 2000, .55, .92, 1.15, .93, .55),
    T60("T-60", 1000, 2500, .65, 1, 1.10, .98, .65),
    X01("X-01", 1250, 3200, .75, 1, 1.05, .995, .80);

    public final String id, title;
    public final int battery, durability;
    public final double reduction, knockback, speed, shield, passive;

    SuitSeries(String title, int battery, int durability, double reduction,
               double knockback, double speed, double shield, double passive) {
        this.id = name().toLowerCase(Locale.ROOT);
        this.title = title;
        this.battery = battery;
        this.durability = durability;
        this.reduction = reduction;
        this.knockback = knockback;
        this.speed = speed;
        this.shield = shield;
        this.passive = passive;
    }

    public String entityId() {
        return this == T60 ? "power_armor" : id;
    }

    public static SuitSeries parse(String id) {
        return valueOf(id.toUpperCase(Locale.ROOT).replace("-", ""));
    }
}
