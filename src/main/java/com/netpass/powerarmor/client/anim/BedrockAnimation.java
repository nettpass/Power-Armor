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
 * Читатель Bedrock-анимаций ({@code format_version 1.8.0}).
 *
 * <p>Формат — тот же, что экспортирует Blockbench, поэтому файл анимаций
 * остаётся обычным ассетом: его можно править в Blockbench и складывать
 * обратно, движок подхватит изменения.
 *
 * <p>Поддерживаются каналы {@code rotation}, {@code position} и {@code scale}
 * по каждой кости, линейная интерполяция между ключами и зацикливание по
 * длительности анимации. Моланговые выражения не поддерживаются — они в
 * наших анимациях не используются.
 */
public final class BedrockAnimation {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** Длительность анимации в секундах. */
    private final double length;
    /** Нужно ли зацикливать. */
    private final boolean loop;
    /** Ключи по костям и каналам. */
    private final Map<String, Map<Channel, List<Key>>> bones;

    private BedrockAnimation(double length, boolean loop, Map<String, Map<Channel, List<Key>>> bones) {
        this.length = length;
        this.loop = loop;
        this.bones = bones;
    }

    /** Каналы анимации. */
    public enum Channel {
        /** Вращение в градусах. */
        ROTATION,
        /** Смещение в пикселях модели. */
        POSITION,
        /** Масштаб. */
        SCALE
    }

    /** Один ключевой кадр. */
    public record Key(double time, float x, float y, float z, String easing) {
    }

    /** {@return длительность в секундах} */
    public double length() {
        return length;
    }

    /** {@return true, если анимация зациклена} */
    public boolean loop() {
        return loop;
    }

    /** {@return ключи канала для кости, либо пустой список} */
    public List<Key> keys(String bone, Channel channel) {
        Map<Channel, List<Key>> channels = bones.get(bone);
        if (channels == null) {
            return List.of();
        }
        return channels.getOrDefault(channel, List.of());
    }

    /** {@return имена костей, у которых есть анимация} */
    public java.util.Set<String> boneNames() {
        return bones.keySet();
    }

    /**
     * Значение канала в момент времени.
     *
     * @param bone    имя кости
     * @param channel канал
     * @param time    время в секундах
     * @param out     массив из трёх чисел, куда пишется результат
     */
    public void sample(String bone, Channel channel, double time, float[] out) {
        List<Key> keys = keys(bone, channel);
        if (keys.isEmpty()) {
            out[0] = 0.0F;
            out[1] = 0.0F;
            out[2] = 0.0F;
            if (channel == Channel.SCALE) {
                out[0] = 1.0F;
                out[1] = 1.0F;
                out[2] = 1.0F;
            }
            return;
        }
        double local = time;
        if (loop && length > 0.0) {
            local = time % length;
            if (local < 0) local += length;
        }
        if (local <= keys.get(0).time()) {
            Key first = keys.get(0);
            out[0] = first.x();
            out[1] = first.y();
            out[2] = first.z();
            return;
        }
        Key last = keys.get(keys.size() - 1);
        if (local >= last.time()) {
            out[0] = last.x();
            out[1] = last.y();
            out[2] = last.z();
            return;
        }
        for (int index = 0; index < keys.size() - 1; index++) {
            Key from = keys.get(index);
            Key to = keys.get(index + 1);
            if (local < from.time() || local > to.time()) {
                continue;
            }
            double span = to.time() - from.time();
            double raw = span <= 1.0e-6 ? 0.0 : (local - from.time()) / span;
            double factor = ease(raw, to.easing());
            out[0] = (float) (from.x() + (to.x() - from.x()) * factor);
            out[1] = (float) (from.y() + (to.y() - from.y()) * factor);
            out[2] = (float) (from.z() + (to.z() - from.z()) * factor);
            return;
        }
        out[0] = last.x();
        out[1] = last.y();
        out[2] = last.z();
    }

    /**
     * Кривая сглаживания.
     *
     * <p>Blockbench пишет имя easing в ключ, к которому ведёт отрезок.
     * {@code catmullrom} заменяем на сглаженный косинус: разница видна
     * только на очень резких движениях, зато не нужно хранить историю.
     */
    private static double ease(double t, String easing) {
        if (easing == null) {
            return t;
        }
        return switch (easing) {
            case "linear" -> t;
            case "step" -> t < 1.0 ? 0.0 : 1.0;
            case "easein" -> t * t;
            case "easeout" -> 1.0 - (1.0 - t) * (1.0 - t);
            case "easeinout", "catmullrom" -> t * t * (3.0 - 2.0 * t);
            default -> t;
        };
    }

    /**
     * Разбирает JSON анимаций.
     *
     * @param json содержимое файла
     * @return карта «имя анимации — данные»
     */
    public static Map<String, BedrockAnimation> parse(String json) {
        Map<String, BedrockAnimation> result = new LinkedHashMap<>();
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonObject animations = root.has("animations")
                ? root.getAsJsonObject("animations") : new JsonObject();
        for (Map.Entry<String, JsonElement> entry : animations.entrySet()) {
            result.put(entry.getKey(), parseOne(entry.getKey(), entry.getValue().getAsJsonObject()));
        }
        return result;
    }

    private static BedrockAnimation parseOne(String name, JsonObject object) {
        double length = object.has("animation_length") ? object.get("animation_length").getAsDouble() : 1.0;
        boolean loop = object.has("loop") && object.get("loop").getAsBoolean();
        Map<String, Map<Channel, List<Key>>> bones = new LinkedHashMap<>();
        if (!object.has("bones")) {
            return new BedrockAnimation(length, loop, bones);
        }
        JsonObject boneObjects = object.getAsJsonObject("bones");
        for (Map.Entry<String, JsonElement> boneEntry : boneObjects.entrySet()) {
            String boneName = boneEntry.getKey();
            JsonObject bone = boneEntry.getValue().getAsJsonObject();
            Map<Channel, List<Key>> channels = new LinkedHashMap<>();
            readChannel(bone, "rotation", Channel.ROTATION, channels);
            readChannel(bone, "position", Channel.POSITION, channels);
            readChannel(bone, "scale", Channel.SCALE, channels);
            if (!channels.isEmpty()) {
                bones.put(boneName, channels);
            }
        }
        if (bones.isEmpty()) {
            LOGGER.debug("Анимация {} не содержит ключей", name);
        }
        return new BedrockAnimation(length, loop, bones);
    }

    private static void readChannel(JsonObject bone, String key, Channel channel,
                                    Map<Channel, List<Key>> channels) {
        if (!bone.has(key)) {
            return;
        }
        List<Key> keys = new ArrayList<>();
        JsonElement element = bone.get(key);
        if (element.isJsonObject()) {
            // Ключи по времени: {"0.0": {...}, "0.5": {...}}
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                double time;
                try {
                    time = Double.parseDouble(entry.getKey());
                } catch (NumberFormatException error) {
                    continue;
                }
                keys.add(readKey(time, entry.getValue()));
            }
        } else if (element.isJsonArray()) {
            // Один ключ без времени — значение на всю анимацию.
            keys.add(readKey(0.0, element));
        }
        if (keys.isEmpty()) {
            return;
        }
        keys.sort(java.util.Comparator.comparingDouble(Key::time));
        channels.put(channel, keys);
    }

    private static Key readKey(double time, JsonElement value) {
        if (value.isJsonObject()) {
            JsonObject object = value.getAsJsonObject();
            String easing = object.has("easing") ? object.get("easing").getAsString() : "linear";
            JsonElement vector = object.has("pre") ? object.get("pre") : object.get("post");
            if (vector == null) {
                vector = object;
            }
            float[] values = readVector(vector);
            return new Key(time, values[0], values[1], values[2], easing);
        }
        float[] values = readVector(value);
        return new Key(time, values[0], values[1], values[2], "linear");
    }

    private static float[] readVector(JsonElement element) {
        float[] values = new float[3];
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int index = 0; index < Math.min(3, array.size()); index++) {
                values[index] = array.get(index).getAsFloat();
            }
        } else if (element.isJsonPrimitive()) {
            // Скаляр — одинаковое значение по всем осям.
            float single = element.getAsFloat();
            values[0] = single;
            values[1] = single;
            values[2] = single;
        }
        return values;
    }
}
