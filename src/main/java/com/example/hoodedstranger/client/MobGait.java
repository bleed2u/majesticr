package com.example.hoodedstranger.client;

import com.example.hoodedstranger.HoodedStrangerMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.io.BufferedReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Walk and run cycles of the Hooded Stranger mob, read from its GeckoLib animation file
 * (assets/hoodedstranger/animations/entity/hooded_stranger.animation.json) and used on the player model.
 * Only the X rotation (swing) of legs, arms and body is taken: the vanilla player model has no knees or elbows.
 * If the file cannot be read, a sine approximation of the same numbers is used.
 */
public final class MobGait implements SimpleSynchronousResourceReloadListener {
    public static final MobGait INSTANCE = new MobGait();
    private static final Identifier FILE =
            new Identifier(HoodedStrangerMod.MOD_ID, "animations/entity/hooded_stranger.animation.json");
    private static final Identifier ID = new Identifier(HoodedStrangerMod.MOD_ID, "mob_gait");

    /** One bone, one channel: keyframe times (seconds) and X rotation (degrees). */
    private record Track(float[] times, float[] degrees, float length) {
    }

    private static volatile Map<String, Track> tracks = new HashMap<>();   // key: "walk/right_leg"

    private MobGait() {
    }

    @Override
    public Identifier getFabricId() {
        return ID;
    }

    @Override
    public void reload(ResourceManager manager) {
        Map<String, Track> loaded = new HashMap<>();
        try {
            var resource = manager.getResource(FILE);
            if (resource.isPresent()) {
                try (BufferedReader reader = resource.get().getReader()) {
                    JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                    JsonObject animations = root.getAsJsonObject("animations");
                    for (String name : new String[]{"walk", "run"}) {
                        JsonObject anim = animations.getAsJsonObject("animation.hooded_stranger." + name);
                        float length = anim.get("animation_length").getAsFloat();
                        JsonObject bones = anim.getAsJsonObject("bones");
                        for (String bone : new String[]{"right_leg", "left_leg", "right_arm", "left_arm", "body"}) {
                            Track track = readTrack(bones, bone, length);
                            if (track != null) {
                                loaded.put(name + "/" + bone, track);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            loaded.clear();   // fall back to the built-in approximation
        }
        tracks = loaded;
    }

    private static Track readTrack(JsonObject bones, String bone, float length) {
        if (!bones.has(bone) || !bones.getAsJsonObject(bone).has("rotation")) {
            return null;
        }
        JsonElement rotation = bones.getAsJsonObject(bone).get("rotation");
        if (!rotation.isJsonObject()) {
            return null;
        }
        List<float[]> keys = new ArrayList<>();
        for (Map.Entry<String, JsonElement> e : rotation.getAsJsonObject().entrySet()) {
            JsonElement value = e.getValue();
            if (value.isJsonObject()) {
                JsonObject o = value.getAsJsonObject();
                value = o.has("post") ? o.get("post") : o.get("pre");
            }
            if (value == null || !value.isJsonArray() || value.getAsJsonArray().size() < 1) {
                return null;
            }
            keys.add(new float[]{Float.parseFloat(e.getKey()), value.getAsJsonArray().get(0).getAsFloat()});
        }
        if (keys.size() < 2) {
            return null;
        }
        Collections.sort(keys, (a, b) -> Float.compare(a[0], b[0]));
        // close the loop: the cycle must end where it began
        if (keys.get(keys.size() - 1)[0] < length - 1.0E-4F) {
            keys.add(new float[]{length, keys.get(0)[1]});
        }
        float[] t = new float[keys.size()];
        float[] v = new float[keys.size()];
        for (int i = 0; i < t.length; i++) {
            t[i] = keys.get(i)[0];
            v[i] = keys.get(i)[1];
        }
        return new Track(t, v, length);
    }

    /**
     * X rotation in degrees. {@code anim} is "walk" or "run", {@code bone} one of right_leg, left_leg, right_arm,
     * left_arm, body; {@code fraction} is the position in the cycle, 0..1. Negative = swinging forward.
     */
    public static float degrees(String anim, String bone, float fraction) {
        Track track = tracks.get(anim + "/" + bone);
        float f = fraction - MathHelper.floor(fraction);
        if (track == null) {
            return fallback(anim, bone, f);
        }
        float time = f * track.length;
        for (int i = 1; i < track.times.length; i++) {
            if (time <= track.times[i]) {
                float span = track.times[i] - track.times[i - 1];
                float k = span < 1.0E-6F ? 1.0F : (time - track.times[i - 1]) / span;
                return MathHelper.lerp(k, track.degrees[i - 1], track.degrees[i]);
            }
        }
        return track.degrees[track.degrees.length - 1];
    }

    private static float fallback(String anim, String bone, float f) {
        boolean run = anim.equals("run");
        float wave = MathHelper.sin(f * MathHelper.TAU);
        return switch (bone) {
            case "right_leg" -> -(run ? 42.0F : 26.0F) * wave;
            case "left_leg" -> (run ? 42.0F : 26.0F) * wave;
            case "right_arm" -> (run ? 34.0F : 20.0F) * wave;
            case "left_arm" -> -(run ? 34.0F : 20.0F) * wave;
            default -> run ? 11.0F : 2.0F;
        };
    }
}
