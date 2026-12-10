package com.netpass.powerarmor.client.render;

/**
 * Контракт «умею анимироваться» для сущностей мода.
 *
 * <p>Своя анимация читает те же Bedrock-анимации из
 * {@code animations/powerarmor_t60.animation.json}, но интерполирует их сама:
 * внешних движков нет, поэтому мод работает на чистом NeoForge.
 */
public interface AnimatedSuit {

    /** {@return время жизни в тиках с дробной частью для плавности} */
    float suitAge();

    /** {@return 0 — стоит, 1 — идёт, 2 — бежит, 3 — крадётся, 4 — плывёт, 5 — в прыжке, 6 — смерть} */
    int suitPose();

    /** {@return true, если люк открыт (анимация open)} */
    boolean suitOpen();
}
