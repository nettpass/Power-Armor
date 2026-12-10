package com.netpass.powerarmor.client.anim;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Читатель Bedrock-геометрии ({@code format_version 1.12.0}).
 *
 * <p>Геометрия — это дерево костей с пивотами и кубами. Куб описывается
 * точкой {@code origin}, размером {@code size} и смещением {@code inflate},
 * а UV задаётся либо в «развёртке» {@code uv: [x, y]}, либо по граням.
 *
 * <p>Единицы — пиксели модели: 16 пикселей = 1 блок Minecraft.
 */
public final class BedrockModel {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Имя корневой кости геометрии. */
    private final String identifier;
    /** Размер модели в пикселях — нужен для расчёта масштаба. */
    private final float width;
    private final float height;
    /** Кости в порядке объявления (родители раньше детей). */
    private final List<Bone> bones;
    /** Индекс костей по имени. */
    private final Map<String, Bone> byName;

    private BedrockModel(String identifier, float width, float height, List<Bone> bones) {
        this.identifier = identifier;
        this.width = width;
        this.height = height;
        this.bones = bones;
        this.byName = new LinkedHashMap<>();
        for (Bone bone : bones) {
            this.byName.put(bone.name(), bone);
        }
    }

    /** {@return идентификатор модели} */
    public String identifier() {
        return identifier;
    }

    /** {@return ширина модели в пикселях} */
    public float width() {
        return width;
    }

    /** {@return высота модели в пикселях} */
    public float height() {
        return height;
    }

    /** {@return все кости} */
    public List<Bone> bones() {
        return bones;
    }

    /** {@return кость по имени, либо {@code null}} */
    public Bone bone(String name) {
        return byName.get(name);
    }

    /**
     * Кость скелета.
     *
     * @param name   имя
     * @param parent имя родителя или {@code null}
     * @param pivot  точка вращения в пикселях
     * @param cubes  кубы
     */
    public record Bone(String name, String parent, float[] pivot, List<Cube> cubes) {
    }

    /**
     * Куб.
     *
     * @param origin нижняя-задняя-правая точка в пикселях
     * @param size   размеры по осям
     * @param uv     UV-развёртка (два числа) или {@code null}
     * @param faces  UV по граням, если развёртки нет
     */
    public record Cube(float[] pivot, float[] rotation, net.minecraft.client.model.geom.ModelPart.Cube mesh) {
    }

    /**
     * UV одной грани.
     *
     * @param uv     левый верхний угол в текстуре
     * @param uvSize размер области
     */
    public record FaceUv(float[] uv, float[] uvSize) {
    }

    /**
     * Разбирает файл геометрии.
     *
     * @param json содержимое
     * @return модель (берётся первая из {@code minecraft:geometry})
     */
    public static BedrockModel parse(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonArray geometries = root.getAsJsonArray("minecraft:geometry");
        if (geometries == null || geometries.isEmpty()) {
            throw new IllegalStateException("В файле геометрии нет minecraft:geometry");
        }
        JsonObject geometry = geometries.get(0).getAsJsonObject();
        String identifier = geometry.has("description")
                ? geometry.getAsJsonObject("description").get("identifier").getAsString() : "unknown";
        float[] bounds = new float[]{16.0F, 32.0F};
        if (geometry.has("description")) {
            JsonObject description = geometry.getAsJsonObject("description");
            if (description.has("visible_bounds_width")) {
                bounds[0] = description.get("visible_bounds_width").getAsFloat();
            }
            if (description.has("visible_bounds_height")) {
                bounds[1] = description.get("visible_bounds_height").getAsFloat();
            }
        }
        List<Bone> bones = new ArrayList<>();
        JsonArray boneArray = geometry.has("bones") ? geometry.getAsJsonArray("bones") : new JsonArray();
        for (JsonElement element : boneArray) {
            JsonObject bone = element.getAsJsonObject();
            String name = bone.get("name").getAsString();
            String parent = bone.has("parent") ? bone.get("parent").getAsString() : null;
            float[] pivot = readVec(bone.has("pivot") ? bone.get("pivot") : null, 0.0F);
            List<Cube> cubes = new ArrayList<>();
            if (bone.has("cubes")) {
                for (JsonElement cubeElement : bone.getAsJsonArray("cubes")) {
                    cubes.add(readCube(cubeElement.getAsJsonObject(), geometry.getAsJsonObject("description")));
                }
            }
            bones.add(new Bone(name, parent, pivot, cubes));
        }
        LOGGER.debug("Геометрия {}: {} костей", identifier, bones.size());
        return new BedrockModel(identifier, bounds[0], bounds[1], bones);
    }

    private static Cube readCube(JsonObject cube, JsonObject description) {
        float[] origin = readVec(cube.get("origin"), 0);
        float[] size = readVec(cube.get("size"), 1);
        float[] uv = readVec(cube.get("uv"), 0);
        var mesh = new net.minecraft.client.model.geom.ModelPart.Cube((int) uv[0], (int) uv[1],
                origin[0], origin[1], origin[2], size[0], size[1], size[2], 0, 0, 0, false,
                description.get("texture_width").getAsFloat(), description.get("texture_height").getAsFloat(),
                java.util.EnumSet.allOf(net.minecraft.core.Direction.class));
        // Bedrock exports X-mirrored model coordinates. Convert the cube's local rotation once at load time.
        float[] rotation = readVec(cube.get("rotation"), 0);
        rotation[0] = -rotation[0];
        rotation[2] = -rotation[2];
        return new Cube(readVec(cube.get("pivot"), 0), rotation, mesh);
    }

    private static float[] readVec(JsonElement element, float fallback) {
        float[] values = new float[]{fallback, fallback, fallback};
        if (element == null || !element.isJsonArray()) {
            return values;
        }
        JsonArray array = element.getAsJsonArray();
        for (int index = 0; index < Math.min(3, array.size()); index++) {
            values[index] = array.get(index).getAsFloat();
        }
        return values;
    }
}
