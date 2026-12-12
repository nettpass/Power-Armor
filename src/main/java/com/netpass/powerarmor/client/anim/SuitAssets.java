package com.netpass.powerarmor.client.anim;

import com.netpass.powerarmor.suit.SuitSeries;
import com.netpass.powerarmor.suit.ModelStyle;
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
 * <p>Геометрия каждой серии загружается при первом обращении и хранится
 * в памяти до следующей перезагрузки ресурсов.
 */
public final class SuitAssets {

    /** Общие анимации для всех серий. */
    public static final ResourceLocation ANIMATIONS =
            ResourceLocation.fromNamespaceAndPath(PowerArmor.MOD_ID, "animations/powerarmor_t60.animation.json");
    /** Геометрия и текстуры серий. */
    private static final Map<SuitSeries, ResourceLocation> GEO = new java.util.EnumMap<>(SuitSeries.class);
    private static final Map<SuitSeries, ResourceLocation> TALL = new java.util.EnumMap<>(SuitSeries.class);
    private static final Map<SuitSeries, ResourceLocation> TEXTURES = new java.util.EnumMap<>(SuitSeries.class);
    static {
        for (var series : SuitSeries.values()) {
            GEO.put(series, PowerArmor.id("geo/powerarmor_" + series.id + ".geo.json"));
            TALL.put(series, PowerArmor.id("geo/powerarmor_" + series.id + "_tall.geo.json"));
            TEXTURES.put(series, PowerArmor.id("textures/entity/powerarmor_" + series.id + ".png"));
        }
    }

    private static final Map<ResourceLocation, BedrockModel> MODELS = new HashMap<>();
    private static Map<String, BedrockAnimation> animations = Map.of();
    private static final Map<String, BedrockAnimation> BY_POSE = new HashMap<>();

    private SuitAssets() {
    }

    /** {@return модель костюма, загружается при первом обращении} */
    public static BedrockModel model(SuitSeries series) {
        return MODELS.computeIfAbsent((ModelStyle.tall() ? TALL : GEO).get(series), path -> {
            String json = read(path);
            if (json == null) throw new IllegalStateException("Missing power armor geometry " + path);
            return BedrockModel.parse(json);
        });
    }

    public static ResourceLocation texture(SuitSeries series) {
        return TEXTURES.get(series);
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
            String tall = read(PowerArmor.id("animations/powerarmor_tall.animation.json"));
            if (tall != null) animations.putAll(BedrockAnimation.parse(tall));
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

    public static BedrockAnimation byName(String name) {
        String variant = ModelStyle.tall() && name.equals("open") ? "open_tall" : name;
        return BY_POSE.computeIfAbsent(variant, key -> {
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
        MODELS.clear();
        animations = Map.of();
        BY_POSE.clear();
    }

    /** {@return true, если файлы уже загружены} */
    public static boolean loaded() {
        return !MODELS.isEmpty();
    }

    /** Проверка целостности ассетов — вызывается из отладочной команды. */
    public static String describe() {
        BedrockModel current = model(SuitSeries.T60);
        return current.identifier() + ": " + current.bones().size() + " костей, "
                + SuitMeshRenderer.quadCount(current) + " граней, "
                + animations().size() + " анимаций";
    }

}
