package com.netpass.powerarmor.suit;

/** Размеры определяет сервер. Встроенный сервер и его клиент используют одно значение. */
public final class ModelStyle {
    private static volatile boolean tall;
    private ModelStyle() {}

    public static boolean tall() { return tall; }
    public static void setTall(boolean value) { tall = value; }

    // Плечевая точка поднята с 30 до 38 пикселей. Шлем не растягивается.
    public static float bodyScale() { return tall ? 38F / 30F : 1F; }
}
