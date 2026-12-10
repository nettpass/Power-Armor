package com.netpass.powerarmor.client.anim;

import com.netpass.powerarmor.PowerArmor;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.BufferedReader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Загрузка и кэширование геометрии и анимаций.
 *
 * <p>Файлы читаются один раз из ресурсов и держатся в памяти: модель
 * небольшая (28 кубов), а парсить её каждый кадр — бессмысленная работа.
 */
public final class SuitAssets {

    /** Геометрия костюма. */
    public static final ResourceLocation GEO =
            ResourceLocation.fromNamespaceAndPath(PowerArmor.MOD_ID, "geo/powerarmor_t60.geo.json");
    /** Анимации костюма. */
    public static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath(PowerArmor.MOD_ID, "animations/powerarmor_t60.animation.json");
    /** Текстура костюма. */
    public static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(PowerArmor.MOD_ID, "textures/entity/powerarmor_t60.png");

    private static BedrockModel model;
    private static Map<String, BedrockAnimation> animations = Map.of();
    private static final Map<String, BedrockAnimation> BY_POSE = new HashMap<>();

    private SuitAssets() {
    }

    /** {@return модель костюма, загружается при первом обращении} */
    public static BedrockModel model() {
        if (model == null) {
            String json = read(GEO);
            if (json == null) {
                throw new IllegalStateException("Не найден файл геометрии " + GEO);
            }
            model = BedrockModel.parse(json);
        }
        return model;
    }

    /** {@return карта анимаций} */
    public static Map<String, BedrockAnimation> animations() {
        if (animations.isEmpty()) {
            String json = read(ANIMATIONS);
            if (json == null) {
                PowerArmor.LOGGER.error("Не найден файл анимаций {}", ANIMATIONS);
                return animations;
            }
            animations = BedrockAnimation.parse(json);
        }
        return animations;
    }

    /**
     * Анимация по позе сущности.
     *
     * @param pose 0 — стоять, 1 — идти, 2 — бежать, 3 — красться, 4 — плыть, 5 — прыжок, 6 — смерть
     * @param open открыт ли люк
     * @return анимация или {@code null}
     */
    public static BedrockAnimation pose(int pose, boolean open) {
        if (open) {
            return byName("open");
        }
        String name = switch (pose) {
            case 1 -> "walk";
            case 2 -> "run";
            case 3 -> "sneak";
            case 4 -> "swim";
            case 5 -> "jump";
            case 6 -> "death";
            default -> "idle";
        };
        return byName(name);
    }

    private static BedrockAnimation byName(String name) {
        return BY_POSE.computeIfAbsent(name, key -> {
            BedrockAnimation found = animations().get(key);
            if (found == null) {
                PowerArmor.LOGGER.warn("Анимация '{}' отсутствует, используется idle", key);
                return animations().get("idle");
            }
            return found;
        });
    }

    private static String read(ResourceLocation location) {
        try {
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
            if (resource.isEmpty()) {
                return null;
            }
            try (BufferedReader reader = resource.get().openAsReader()) {
                return reader.lines().collect(java.util.stream.Collectors.joining("\n"));
            }
        } catch (Exception error) {
            PowerArmor.LOGGER.error("Не удалось прочитать {}: {}", location, error.toString());
            return null;
        }
    }

    /** Сбрасывает кэш — нужен при перезагрузке ресурсов (F3+T). */
    public static void invalidate() {
        model = null;
        animations = Map.of();
        BY_POSE.clear();
    }

    /** {@return true, если файлы уже загружены} */
    public static boolean loaded() {
        return model != null;
    }

    /** Проверка целостности ассетов — вызывается из отладочной команды. */
    public static String describe() {
        BedrockModel current = model();
        return current.identifier() + ": " + current.bones().size() + " костей, "
                + SuitMeshRenderer.quadCount(current) + " граней, "
                + animations().size() + " анимаций";
    }

}
