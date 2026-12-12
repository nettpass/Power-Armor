package com.netpass.powerarmor.client.anim;

import com.google.gson.JsonArray;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.core.Direction;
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

    public record Cube(float[] pivot, float[] rotation, Mesh mesh) {}

    @FunctionalInterface
    public interface Mesh {
        void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color);
    }

    /** Precompute Blockbench per-face UVs once. The model uses Y-up coordinates in 1/16 block units. */
    private record Vertex(float x, float y, float z, float u, float v, Direction normal) {}

    private static Mesh faceMesh(JsonObject uv, float[] origin, float[] size, float width, float height) {
        var vertices = new ArrayList<Vertex>(24);
        for (Direction face : Direction.values()) {
            var data = uv.getAsJsonObject(face.getName());
            if (data == null) continue;
            var start = readVec(data.get("uv"), 0);
            var span = readVec(data.get("uv_size"), 0);
            // Bits 0, 1 and 2 select the far X, Y and Z plane. Winding faces outwards.
            int[] corners = switch (face) {
                case NORTH -> new int[]{2, 3, 1, 0};
                case SOUTH -> new int[]{7, 6, 4, 5};
                case EAST -> new int[]{3, 7, 5, 1};
                case WEST -> new int[]{6, 2, 0, 4};
                case UP -> new int[]{6, 7, 3, 2};
                case DOWN -> new int[]{0, 1, 5, 4};
            };
            for (int i = 0; i < 4; i++) {
                int c = corners[i];
                float u = (start[0] + (i == 1 || i == 2 ? span[0] : 0)) / width;
                float v = (start[1] + (i >= 2 ? span[1] : 0)) / height;
                vertices.add(new Vertex((origin[0] + (c & 1) * size[0]) / 16,
                        (origin[1] + ((c >> 1) & 1) * size[1]) / 16,
                        (origin[2] + ((c >> 2) & 1) * size[2]) / 16, u, v, face));
            }
        }
        Vertex[] baked = vertices.toArray(Vertex[]::new);
        return (pose, buffer, light, overlay, color) -> {
            for (Vertex point : baked) {
                var n = point.normal();
                buffer.addVertex(pose, point.x(), point.y(), point.z()).setColor(color)
                        .setUv(point.u(), point.v()).setOverlay(overlay).setLight(light)
                        .setNormal(pose, n.getStepX(), n.getStepY(), n.getStepZ());
            }
        };
    }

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
        float width = description.get("texture_width").getAsFloat();
        float height = description.get("texture_height").getAsFloat();
        Mesh mesh;
        if (cube.has("uv") && cube.get("uv").isJsonObject()) {
            mesh = faceMesh(cube.getAsJsonObject("uv"), origin, size, width, height);
        } else {
            float[] uv = readVec(cube.get("uv"), 0);
            var vanilla = new net.minecraft.client.model.geom.ModelPart.Cube((int) uv[0], (int) uv[1],
                    origin[0], origin[1], origin[2], size[0], size[1], size[2], 0, 0, 0, false,
                    width, height, java.util.EnumSet.allOf(Direction.class));
            mesh = vanilla::compile;
        }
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
