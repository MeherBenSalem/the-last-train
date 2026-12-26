package com.thelasttrain.creatures;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.thelasttrain.LastTrain;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/** Every number of the creatures, from {@code data/lasttrain/lasttrain/creatures/<name>.json}. Reloaded with /reload. */
public final class Tuning extends SimpleJsonResourceReloadListener {
    private static volatile Map<String, Values> all = Map.of();

    public Tuning() {
        super(new Gson(), "lasttrain/creatures");
    }

    /** One file. Speeds are blocks per second and times are seconds, as written in the files. */
    public record Values(String name, Map<String, Double> numbers) {
        public double get(String key) {
            Double v = numbers.get(key);
            if (v == null) {
                throw new IllegalStateException("creatures/" + name + ".json has no \"" + key + "\"");
            }
            return v;
        }

        public float f(String key) {
            return (float) get(key);
        }

        public int count(String key) {
            return (int) Math.round(get(key));
        }

        public int ticks(String key) {
            return (int) Math.round(get(key) * 20);
        }

        /** Blocks per tick. */
        public double speed(String key) {
            return get(key) / 20;
        }
    }

    public static Values of(String name) {
        Values v = all.get(name);
        if (v == null) {
            throw new IllegalStateException("Missing creatures/" + name + ".json");
        }
        return v;
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Values> out = new HashMap<>();
        files.forEach((id, json) -> {
            if (id.getNamespace().equals(LastTrain.MOD_ID)) {
                Map<String, Double> numbers = new HashMap<>();
                JsonObject o = json.getAsJsonObject();
                for (String key : o.keySet()) {
                    if (o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber()) {
                        numbers.put(key, o.get(key).getAsDouble());
                    }
                }
                out.put(id.getPath(), new Values(id.getPath(), Map.copyOf(numbers)));
            }
        });
        all = Map.copyOf(out);
    }
}
