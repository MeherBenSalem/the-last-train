package com.thelasttrain.missions;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.thelasttrain.combat.Downed;
import com.thelasttrain.core.ActionRegistry;
import com.thelasttrain.core.Anchors;
import com.thelasttrain.core.ConditionRegistry;
import com.thelasttrain.core.Fx;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.core.MissionContext;
import com.thelasttrain.mechanical.PartSpots;
import com.thelasttrain.missions.engine.ChapterParser;
import com.thelasttrain.missions.engine.MissionMachine;
import com.thelasttrain.missions.net.CardPayload;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.Train;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.PacketDistributor;

/** The actions and conditions of docs/MISSIONS.md section 3 that belong to missions. */
final class MissionActions {
    private MissionActions() {}

    static void register() {
        ActionRegistry.register("chapter_card", MissionActions::card);
        ActionRegistry.register("play_radio", (c, p) -> of(c).radio().play(p.get("sound_id").getAsString(), flag(p, "repeat")));
        ActionRegistry.register("play_fx", MissionActions::fx);
        ActionRegistry.register("play_sound", MissionActions::sound);
        ActionRegistry.register("give_supply", MissionActions::supply);
        ActionRegistry.register("save_checkpoint", (c, p) -> of(c).requestCheckpoint(p.get("id").getAsString()));
        ActionRegistry.register("despawn", (c, p) -> of(c).census().despawn(p.get("tag").getAsString(), flag(p, "off_train")));
        ActionRegistry.register("hint", (c, p) -> of(c).hint(Component.translatable(p.get("text").getAsString()), (int) (number(p, "duration_s", 6) * 20)));
        ActionRegistry.register("hold_train", (c, p) -> {
            String anchor = p.get("anchor").getAsString();
            train(c).setBarrier(anchor, Anchors.get(anchor).s());
        });
        ActionRegistry.register("release_train", (c, p) -> train(c).clearBarrier(p.get("anchor").getAsString()));
        ActionRegistry.register("set_door", (c, p) -> {
            String part = p.get("part").getAsString();
            train(c).setOpen(PartSpots.carriage(part), part.substring(2), flag(p, "open"));
        });
        ActionRegistry.register("finish_adventure", (c, p) -> of(c).finishSoon());
        for (String id : MissionMachine.ACTIONS) {
            ActionRegistry.register(id, (c, p) -> {
                MissionMachine m = of(c).machine();
                if (m != null) {
                    m.perform(ChapterParser.call(p));
                }
            });
        }

        ConditionRegistry.register("player_in_box", MissionActions::inBox);
        ConditionRegistry.register("train_past_s", (c, p) -> c.train() != null && c.train().s() >= p.get("s").getAsDouble());
        ConditionRegistry.register("train_stopped_at", (c, p) -> {
            Train t = c.train();
            return t != null && t.speedMetresPerSecond() <= 0.1 && Math.abs(t.s() - Anchors.get(p.get("anchor").getAsString()).s()) <= number(p, "tol", 6);
        });
        ConditionRegistry.register("train_slower_than", (c, p) -> c.train() != null && c.train().speedMetresPerSecond() < p.get("speed").getAsDouble());
        ConditionRegistry.register("train_value", (c, p) -> {
            float v = c.train() == null ? 0 : c.train().value(p.get("key").getAsString());
            return v >= number(p, "at_least", -Double.MAX_VALUE) && v <= number(p, "at_most", Double.MAX_VALUE);
        });
        ConditionRegistry.register("entity_dead", (c, p) -> of(c).census().dead(p.get("tag").getAsString()));
        ConditionRegistry.register("players_aboard", (c, p) -> {
            List<ServerPlayer> all = c.players();
            return enough(p, all.stream().filter(x -> TrainPhysics.ride(x).carriage >= 0).count(), all.size());
        });
        for (String id : MissionMachine.CONDITIONS) {
            ConditionRegistry.register(id, (c, p) -> {
                MissionMachine m = of(c).machine();
                return m != null && m.test(ChapterParser.condition(id, p));
            });
        }
    }

    private static Missions of(MissionContext c) {
        return Missions.get(c.level());
    }

    private static Train train(MissionContext c) {
        Train t = c.train();
        if (t == null) {
            throw new IllegalStateException("there is no train");
        }
        return t;
    }

    private static boolean flag(JsonObject p, String key) {
        return p.has(key) && p.get(key).getAsBoolean();
    }

    private static double number(JsonObject p, String key, double fallback) {
        return p.has(key) ? p.get(key).getAsDouble() : fallback;
    }

    /** {@code count} is a number or "all". Nobody at all is never enough. */
    private static boolean enough(JsonObject p, long there, int all) {
        boolean everybody = p.has("count") && p.getAsJsonPrimitive("count").isString() && p.get("count").getAsString().equals("all");
        long need = everybody ? all : Math.min(all, (long) number(p, "count", 1));
        return there > 0 && there >= need;
    }

    private static void card(MissionContext c, JsonObject p) {
        var chapter = ChapterFiles.get(c.chapter());
        Component title = Component.translatable(p.has("title") ? p.get("title").getAsString() : chapter == null ? "" : chapter.title());
        Component subtitle = Component.translatable(p.has("subtitle") ? p.get("subtitle").getAsString() : chapter == null ? "" : chapter.subtitle());
        PacketDistributor.sendToAllPlayers(new CardPayload(CardPayload.Kind.CHAPTER, c.chapter(), title, subtitle, (int) (number(p, "duration_s", 6) * 20)));
    }

    private static void fx(MissionContext c, JsonObject p) {
        FxTarget target = p.has("part") ? PartSpots.target(p.get("part").getAsString()) : FxTarget.anchor(p.get("anchor").getAsString());
        CompoundTag params = p.has("params") && JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, p.get("params")) instanceof CompoundTag t ? t : new CompoundTag();
        Fx.play(c.level(), p.get("fx_id").getAsString(), target, params);
    }

    private static void sound(MissionContext c, JsonObject p) {
        String id = p.get("sound").getAsString();
        float volume = (float) number(p, "volume", 1);
        float pitch = (float) number(p, "pitch", 1);
        if (p.has("part")) {
            String part = p.get("part").getAsString();
            LTSounds.playOnTrain(c.level(), id, PartSpots.carriage(part), PartSpots.centre(part), volume, pitch);
        } else {
            Anchors.Anchor at = Anchors.get(p.get("anchor").getAsString());
            LTSounds.play(c.level(), id, at.pos(), SoundSource.AMBIENT, volume, pitch);
        }
    }

    private static void supply(MissionContext c, JsonObject p) {
        Map<String, Integer> items = new LinkedHashMap<>();
        p.getAsJsonObject("items").entrySet().forEach(e -> items.put(e.getKey(), e.getValue().getAsInt()));
        of(c).supplies().give(p.get("anchor_or_part").getAsString(), of(c).forCrew(items), flag(p, "top_up"));
    }

    private static boolean inBox(MissionContext c, JsonObject p) {
        Anchors.Anchor a = Anchors.get(p.get("anchor").getAsString());
        List<ServerPlayer> standing = c.players().stream().filter(x -> !Downed.isDown(x)).toList();
        long there = standing.stream().filter(x -> p.has("radius") ? a.pos().distanceTo(x.position()) <= p.get("radius").getAsDouble() : a.contains(x.position()))
            .count();
        return enough(p, there, standing.size());
    }
}
