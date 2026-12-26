package com.thelasttrain.rendering.fx.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.thelasttrain.LastTrain;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.environment.EnvironmentData;
import com.thelasttrain.environment.client.ClientEnvironment;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.rendering.fx.FxCatalog.Budget;
import com.thelasttrain.rendering.fx.SceneryEntry;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Things that live beside the line: lamps, searchlights, beacons, fires, chimneys, machines, arcs and distant explosions. They come from
 * {@code environment/scenery.json}, from the map's {@code /lasttrain/route/scenery.json}, and from blocks named in
 * {@code environment/scenery_blocks.json}. Groups are switched by {@code fx.scenery}. All movement follows the game time, so every player
 * sees a searchlight point the same way.
 */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class Scenery {
    static final ResourceLocation MACHINES = LastTrain.id("textures/fx/machines.png");

    static final class Item {
        final SceneryEntry e;
        final String kind;
        Vec3 at;
        /** Heading the item faces, radians, Minecraft yaw. */
        final double yaw;
        final int rgb;
        final float radius;
        final float scale;
        final int seed;
        Spot spot;
        /** Still waiting for its chunk, to be put on the ground there. */
        boolean loose;
        final BlockPos block;
        final Block expected;

        Item(SceneryEntry e, Vec3 at, double yaw, BlockPos block, Block expected) {
            this.e = e;
            kind = e.kind;
            this.at = at;
            this.yaw = yaw;
            rgb = e.rgb;
            radius = e.radius;
            scale = e.scale;
            seed = Mth.murmurHash3Mixer((int) (at.x * 31) ^ (int) (at.z * 17) ^ (int) at.y) & 0x7FFFFFFF;
            spot = new Spot(FxTarget.world(at, new Vec3(0, 1, 0)), new CompoundTag());
            this.block = block;
            this.expected = expected;
        }
    }

    private static final List<Item> FIXED = new ArrayList<>();
    private static final Map<Block, SceneryEntry> BLOCKS = new HashMap<>();
    private static final Long2ObjectOpenHashMap<List<Item>> IN_CHUNKS = new Long2ObjectOpenHashMap<>();
    private static final List<Item> ACTIVE = new ArrayList<>();
    private static boolean loaded;
    private static ClientLevel owner;

    private Scenery() {}

    // ------------------------------------------------------------------ where things are

    private static void load() {
        loaded = true;
        add(EnvironmentData.load("scenery"), "environment/scenery.json");
        JsonObject map = EnvironmentData.find("/lasttrain/route/scenery.json");
        if (map != null) {
            add(map, "route/scenery.json");
        }
        for (Map.Entry<String, JsonElement> e : EnvironmentData.load("scenery_blocks").getAsJsonObject("blocks").entrySet()) {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            SceneryEntry entry = SceneryEntry.readOne(e.getValue(), false, "environment/scenery_blocks.json", e.getKey());
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) {
                LastTrain.LOG.warn("scenery_blocks.json names an unknown block: {}", e.getKey());
            } else if (entry != null) {
                BLOCKS.put(BuiltInRegistries.BLOCK.get(id), entry);
            }
        }
    }

    /** Adds the usable items of a file. */
    static void add(JsonObject file, String name) {
        for (SceneryEntry e : SceneryEntry.read(file, name)) {
            Vec3 at;
            double yaw = Math.toRadians(e.yaw);
            if (e.pos != null) {
                at = new Vec3(e.pos[0], e.pos[1], e.pos[2]);
            } else if (e.anchor != null) {
                if (!com.thelasttrain.core.Anchors.exists(e.anchor)) {
                    continue; // the map does not have this place
                }
                com.thelasttrain.core.Anchors.Anchor a = com.thelasttrain.core.Anchors.get(e.anchor);
                double f = Math.toRadians(a.yaw());
                at = a.pos().add(Math.cos(f) * e.side - Math.sin(f) * e.ahead, e.dy, Math.sin(f) * e.side + Math.cos(f) * e.ahead);
            } else if (RailRoute.exists("main")) {
                RailRoute r = RailRoute.get("main");
                at = r.pointAt(e.s, e.side, e.dy);
                Vec3 t = r.tangent(e.s);
                yaw += Math.atan2(-t.x, t.z); // relative to the direction of travel
            } else {
                continue;
            }
            Item it = new Item(e, at, yaw, null, null);
            it.loose = e.ground;
            FIXED.add(it);
        }
    }

    @SubscribeEvent
    static void chunkLoaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ClientLevel) || !(event.getChunk() instanceof LevelChunk chunk)) {
            return;
        }
        if (!loaded) {
            load();
        }
        if (BLOCKS.isEmpty()) {
            return;
        }
        List<Item> found = new ArrayList<>();
        ChunkPos cp = chunk.getPos();
        for (int i = 0; i < chunk.getSectionsCount(); i++) {
            LevelChunkSection section = chunk.getSection(i);
            if (section.hasOnlyAir() || !section.maybeHas(s -> BLOCKS.containsKey(s.getBlock()))) {
                continue;
            }
            int base = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int k = 0; k < 4096; k++) {
                Block b = section.getBlockState(k & 15, k >> 8, k >> 4 & 15).getBlock();
                SceneryEntry o = BLOCKS.get(b);
                if (o != null) {
                    BlockPos p = new BlockPos(cp.getMinBlockX() + (k & 15), base + (k >> 8), cp.getMinBlockZ() + (k >> 4 & 15));
                    found.add(new Item(o, new Vec3(p.getX() + 0.5, p.getY() + o.dy, p.getZ() + 0.5), 0, p, b));
                }
            }
        }
        if (!found.isEmpty()) {
            IN_CHUNKS.put(cp.toLong(), found);
        }
    }

    @SubscribeEvent
    static void chunkUnloaded(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ClientLevel) {
            IN_CHUNKS.remove(event.getChunk().getPos().toLong());
        }
    }

    // ------------------------------------------------------------------ life

    /** 0 to 1 at a time in ticks; each lamp has its own bad contact. */
    private static float flicker(Item it, double t, float amount) {
        amount *= com.thelasttrain.configuration.ClientSettings.flashes();
        if (amount <= 0) {
            return 1;
        }
        double p = it.seed % 1000;
        double hum = 0.5 + 0.5 * Math.sin(t * 1.9 + p);
        // Now and then the lamp drops out for a moment and struggles back.
        long slot = (long) Math.floor((t + p) / 46);
        SplittableRandom r = new SplittableRandom(slot * 0x9E3779B97F4A7C15L + it.seed);
        float out = 1;
        if (r.nextDouble() < amount) {
            double at = (t + p) - slot * 46.0 - r.nextInt(24);
            if (at > 0 && at < 15) {
                out = Math.sin(at * (2.1 + r.nextDouble())) > 0.1 ? 0.85F : 0.08F;
            }
        }
        return out * (float) (1 - 0.12 * amount * hum);
    }

    static void tick(ClientLevel level) {
        if (!loaded) {
            load();
        }
        if (owner != level) {
            owner = level;
            IN_CHUNKS.values().removeIf(l -> l.isEmpty() || !level.hasChunkAt(l.getFirst().block));
        }
        ACTIVE.clear();
        FxFrame f = FxFrame.NOW;
        if (ClientEnvironment.active()) {
            for (Item it : FIXED) {
                if (it.loose && level.hasChunkAt(BlockPos.containing(it.at))) {
                    it.at = grounded(level, it.at);
                    it.spot = new Spot(FxTarget.world(it.at, new Vec3(0, 1, 0)), new CompoundTag());
                    it.loose = false;
                }
                if (!it.loose) {
                    consider(it, f);
                }
            }
        }
        for (List<Item> list : IN_CHUNKS.values()) {
            Vec3 first = list.getFirst().at;
            double dx = first.x - f.x;
            double dz = first.z - f.z;
            if (dx * dx + dz * dz < 180 * 180) {
                for (Item it : list) {
                    if (level.getBlockState(it.block).is(it.expected)) {
                        consider(it, f);
                    }
                }
            }
        }
        long time = level.getGameTime();
        for (Item it : ACTIVE) {
            double d = f.distance(it.at.x, it.at.y, it.at.z);
            switch (it.kind) {
                case "fire" -> Effects.burn(it.spot, d, it.radius, 1, 0.8F, it.e.smoke);
                case "smokestack" -> {
                    // A tall column is a landmark: it must be seen through the whole valley, so it uses few and very large sprites.
                    if ((time + it.seed) % 5 == 0) {
                        Particles.P p = Particles.amount(1, Budget.CRITICAL, d) > 0
                            ? it.spot.spawn(ParticleSpec.get("smoke_column"), Particles.bell() * 0.5 * it.scale, 0, Particles.bell() * 0.5 * it.scale, 0, 0.17 * it.scale, 0) : null;
                        if (p != null) {
                            p.scale *= 0.7F * it.scale;
                            p.life *= 1.4F;
                        }
                    }
                    if (it.e.fire) {
                        Effects.burn(it.spot, d, it.scale, 0.8F, 0.6F, false);
                    }
                }
                case "explosion" -> {
                    int every = it.e.every;
                    long slot = (time + it.seed) / every;
                    SplittableRandom r = new SplittableRandom(slot * 0x9E3779B97F4A7C15L + it.seed);
                    if ((time + it.seed) % every == r.nextInt(every)) {
                        float spread = it.e.spread;
                        CompoundTag p = new CompoundTag();
                        p.putFloat("scale", it.scale * (0.7F + 0.6F * (float) r.nextDouble()));
                        Vec3 at = it.at.add((r.nextDouble() - 0.5) * 2 * spread, 0, (r.nextDouble() - 0.5) * 2 * spread);
                        if (it.e.ground && level.hasChunkAt(BlockPos.containing(at))) {
                            at = grounded(level, at);
                        }
                        Effects.play("fx.explosion_distant", FxTarget.world(at), p);
                        ClientEnvironment.distantExplosion(level, at);
                    }
                }
                case "arc" -> {
                    if (Particles.rnd() < it.e.chance && d < 70) {
                        CompoundTag p = new CompoundTag();
                        p.putInt("duration", 4 + Particles.RANDOM.nextInt(9));
                        p.putFloat("scale", it.scale);
                        p.putDouble("to_x", Particles.bell() * 1.2 * it.scale);
                        p.putDouble("to_y", -it.scale * Particles.rnd(0.4F, 1.4F));
                        p.putDouble("to_z", Particles.bell() * 1.2 * it.scale);
                        Effects.play("fx.electrical_arc", FxTarget.world(it.at), p);
                        if (Particles.rnd() < 0.35F) {
                            Effects.play("fx.engine_sparks", FxTarget.world(it.at, new Vec3(0, -1, 0)), new CompoundTag());
                        }
                    }
                }
                case "funnel" -> {
                    // The engine idles: one slow breath after the other.
                    if ((time + it.seed) % 46 < 24 && time % 3 == 0 && Particles.amount(1, Budget.CRITICAL, d) > 0) {
                        Particles.P p = it.spot.spawn(ParticleSpec.get("funnel"), Particles.bell() * 0.3 * it.scale, 0, Particles.bell() * 0.3 * it.scale, 0, 0.09 * it.scale, 0);
                        if (p != null) {
                            p.scale *= it.scale;
                        }
                    }
                }
                case "steam" -> {
                    if ((time + it.seed) % 90 < 34) {
                        for (int n = Particles.amount(1.6F * it.scale, Budget.MED, d); n > 0; n--) {
                            Particles.P p = it.spot.spray(ParticleSpec.get("steam"), new Vec3(-Math.sin(it.yaw), 0.35, Math.cos(it.yaw)), 0.06, 0.2 * it.scale, 0.03);
                            if (p != null) {
                                p.scale *= it.scale;
                            }
                        }
                    }
                }
                default -> {}
            }
        }
    }

    /** The same place on top of the terrain. */
    private static Vec3 grounded(ClientLevel level, Vec3 p) {
        return new Vec3(p.x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(p.x), Mth.floor(p.z)), p.z);
    }

    private static void consider(Item it, FxFrame f) {
        double limit = it.e.reach > 200 ? it.e.reach : Math.min(it.e.reach, com.thelasttrain.configuration.ClientSettings.effectDistance() * 1.2);
        if (f.distance(it.at.x, it.at.y, it.at.z) < limit && ClientEnvironment.scenery(it.e.group, it.e.on)) {
            ACTIVE.add(it);
        }
    }

    static int active() {
        return ACTIVE.size();
    }

    static void collect(FxBatch out, FxFrame f) {
        if (ACTIVE.isEmpty()) {
            return;
        }
        double t = Minecraft.getInstance().level.getGameTime() % 1000000 + f.partial;
        for (Item it : ACTIVE) {
            double x = it.at.x - f.x;
            double y = it.at.y - f.y;
            double z = it.at.z - f.z;
            switch (it.kind) {
                case "lamp" -> {
                    float a = flicker(it, t, it.e.flicker) * it.e.power;
                    out.glow(x, y, z, 0.32F * it.scale, (int) (Mth.clamp(a, 0, 1) * 200) << 24 | 0xFFF0D8, 0.2F, false);
                    out.glow(x, y, z, 1.5F * it.scale, (int) (Mth.clamp(a, 0, 1) * 80) << 24 | it.rgb, 0.6F, false);
                    if (it.e.down) {
                        Vec3 down = new Vec3(0, -1, 0);
                        SceneLights.spot(it.at, down, it.e.angle, it.rgb, it.radius * 1.4F, 1.5F * a);
                        TrainFx.beam(out, f, it.at, down, it.e.angle * 0.8F, it.radius, it.rgb, 0.8F * a, 0.12F * it.scale);
                    } else {
                        SceneLights.point(it.at, it.rgb, it.radius, 1.15F * a);
                    }
                }
                case "searchlight" -> {
                    // Two waves with unrelated periods: the beam seems to be led by a hand.
                    double p = it.seed % 628 * 0.01;
                    double sweep = Math.toRadians(it.e.sweep);
                    double yaw = it.yaw + sweep * (0.75 * Math.sin(t * 0.0105 * it.e.speed + p) + 0.25 * Math.sin(t * 0.0263 * it.e.speed + p * 2));
                    double pitch = Math.toRadians(it.e.pitch + 6 * Math.sin(t * 0.0171 + p));
                    Vec3 dir = new Vec3(-Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
                    float length = it.e.length;
                    SceneLights.spot(it.at, dir, it.e.angle, it.rgb, length, 2.6F);
                    TrainFx.beam(out, f, it.at, dir, it.e.angle, length * 0.85F, it.rgb, 2.1F, 0.42F * it.scale);
                }
                case "lighthouse" -> {
                    // Two opposite beams, one turn in ten seconds. Every sweep may dazzle, but not more than the player allows.
                    double yaw = t * Math.PI * 2 / 200;
                    float calm = 0.45F + 0.55F * com.thelasttrain.configuration.ClientSettings.flashes();
                    out.glow(x, y, z, 1.1F * it.scale, 0xFFFFF3D8, 0.2F, false);
                    out.glow(x, y, z, 3.6F * it.scale, 0x70FFD99A, 1, false);
                    SceneLights.point(it.at, 0xFFE2B0, 16, 1.3F);
                    for (int side = 0; side < 2; side++) {
                        double a = yaw + side * Math.PI;
                        Vec3 dir = new Vec3(Math.sin(a), -0.075, Math.cos(a)).normalize();
                        SceneLights.spot(it.at, dir, 7, 0xFFF0CF, 130, 3.2F);
                        TrainFx.beam(out, f, it.at, dir, 5.5F, 120, 0xFFF0CF, 2.6F * calm, 0.6F * it.scale);
                    }
                }
                case "beacon" -> {
                    // Rotating mirror lamp when it has a sweep, else the slow pulse of a mast light.
                    if (it.e.rotate) {
                        double yaw = t * 0.22 + it.seed % 7;
                        Vec3 dir = new Vec3(Math.sin(yaw), -0.06, Math.cos(yaw));
                        double d = Math.sqrt(x * x + y * y + z * z);
                        float look = (float) Math.pow(Math.max(0, -(x * dir.x + z * dir.z) / Math.max(d, 0.1)), 10);
                        out.glow(x, y, z, (0.35F + 0.9F * look) * it.scale, (int) (90 + 160 * look) << 24 | it.rgb, 0.3F, false);
                        SceneLights.spot(it.at, dir, 26, it.rgb, it.radius * 1.5F, 1.7F);
                        SceneLights.point(it.at, it.rgb, it.radius * 0.5F, 0.5F);
                        TrainFx.beam(out, f, it.at, dir, 16, it.radius * 0.7F, it.rgb, 0.9F, 0.1F);
                    } else {
                        float a = (float) Math.pow(0.5 + 0.5 * Math.sin(t * 0.11 + it.seed % 7), 3);
                        double d = Math.sqrt(x * x + y * y + z * z);
                        out.glow(x, y, z, (0.5F + (float) d * 0.012F) * it.scale, (int) (30 + 225 * a) << 24 | it.rgb, 0.3F, false);
                        SceneLights.point(it.at, it.rgb, it.radius, 1.3F * a);
                    }
                }
                case "fire" -> Effects.glow(out, f, it.at, it.radius, flicker(it, t * 3, 0) * (0.8F + 0.2F * Mth.sin((float) t * 0.7F + it.seed % 7)));
                case "smokestack" -> {
                    if (it.e.fire) {
                        Effects.glow(out, f, it.at, it.scale * 1.6F, 0.85F + 0.15F * Mth.sin((float) t * 0.6F));
                    }
                }
                case "machine" -> machine(it, f, t);
                default -> {}
            }
        }
    }

    // ------------------------------------------------------------------ machinery

    /** Texture cells of machines.png, in quarters: rust, dark steel, warning stripes, grating. */
    private static final int RUST = 0;
    private static final int STEEL = 1;
    private static final int STRIPES = 2;
    private static final int GRATE = 3;

    private static VertexConsumer consumer;
    private static int boxLight;

    private static void box(PoseStack p, int cell, double x0, double y0, double z0, double x1, double y1, double z1) {
        float u = (cell & 1) * 0.5F;
        float v = (cell >> 1) * 0.5F;
        Boxes.box(consumer, p.last(), (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, u, v, u + 0.5F, v + 0.5F, 0xFFFFFFFF, boxLight,
            OverlayTexture.NO_OVERLAY);
    }

    private static void machine(Item it, FxFrame f, double t) {
        consumer = Minecraft.getInstance().renderBuffers().bufferSource().getBuffer(RenderType.entityCutoutNoCull(MACHINES));
        boxLight = SceneLights.blockLight(Minecraft.getInstance().level, BlockPos.containing(it.at));
        PoseStack p = new PoseStack();
        p.translate(it.at.x - f.x, it.at.y - f.y, it.at.z - f.z);
        p.mulPose(Axis.YP.rotation((float) -it.yaw));
        p.scale(it.scale, it.scale, it.scale);
        double turn = t * it.e.speed + it.seed % 360;
        switch (it.e.type) {
            case "fan" -> { // axle along Z
                ring(p, 1.32, 0.16, 12);
                p.mulPose(Axis.ZP.rotationDegrees((float) (turn * 9)));
                box(p, STEEL, -0.2, -0.2, -0.18, 0.2, 0.2, 0.18);
                for (int i = 0; i < 5; i++) {
                    p.pushPose();
                    p.mulPose(Axis.ZP.rotationDegrees(i * 72));
                    p.mulPose(Axis.YP.rotationDegrees(24));
                    box(p, RUST, -0.19, 0.18, -0.025, 0.19, 1.2, 0.025);
                    p.popPose();
                }
            }
            case "gear" -> {
                p.mulPose(Axis.ZP.rotationDegrees((float) (turn * 1.6)));
                ring(p, 1.0, 0.3, 10);
                for (int i = 0; i < 4; i++) {
                    p.pushPose();
                    p.mulPose(Axis.ZP.rotationDegrees(i * 45));
                    box(p, STEEL, -0.09, -1.0, -0.08, 0.09, 1.0, 0.08);
                    p.popPose();
                }
                for (int i = 0; i < 14; i++) {
                    p.pushPose();
                    p.mulPose(Axis.ZP.rotationDegrees(i * 360F / 14));
                    box(p, RUST, -0.11, 1.08, -0.14, 0.11, 1.34, 0.14);
                    p.popPose();
                }
                box(p, STEEL, -0.22, -0.22, -0.3, 0.22, 0.22, 0.3);
            }
            case "pump" -> { // a beam pump: the head nods, the crank turns
                box(p, STEEL, -1.0, 0, -2.6, 1.0, 0.25, 2.4);
                for (int s = -1; s <= 1; s += 2) {
                    p.pushPose();
                    p.translate(0.55 * s, 0.2, 0);
                    p.mulPose(Axis.ZP.rotationDegrees(7 * s));
                    box(p, RUST, -0.1, 0, -0.75, 0.1, 3.1, -0.55);
                    box(p, RUST, -0.1, 0, 0.55, 0.1, 3.1, 0.75);
                    box(p, RUST, -0.08, 1.5, -0.6, 0.08, 1.7, 0.6);
                    p.popPose();
                }
                double a = turn * 0.05;
                p.pushPose();
                p.translate(0, 3.2, 0);
                p.mulPose(Axis.XP.rotation((float) (Math.sin(a) * 0.30)));
                box(p, RUST, -0.17, -0.2, -2.5, 0.17, 0.25, 2.5);
                box(p, STRIPES, -0.22, -0.95, 2.4, 0.22, 0.55, 2.8);
                box(p, STEEL, -0.03, -2.9, 2.62, 0.03, -0.9, 2.68);
                p.popPose();
                p.pushPose();
                p.translate(0, 1.0, -2.0);
                p.mulPose(Axis.XP.rotation((float) a));
                box(p, STEEL, -0.42, -0.95, -0.24, -0.24, 0.35, 0.24);
                box(p, STEEL, 0.24, -0.95, -0.24, 0.42, 0.35, 0.24);
                p.popPose();
                box(p, STEEL, -0.32, 0.2, -2.5, 0.32, 1.1, -1.6);
            }
            case "crane" -> { // a hook block that swings on its cable
                float length = it.e.length;
                p.mulPose(Axis.ZP.rotation((float) (Math.sin(t * 0.045 + it.seed % 7) * 0.085)));
                p.mulPose(Axis.XP.rotation((float) (Math.sin(t * 0.037 + it.seed % 5) * 0.06)));
                box(p, STEEL, -0.13, -length, -0.035, -0.07, 0, 0.035);
                box(p, STEEL, 0.07, -length, -0.035, 0.13, 0, 0.035);
                box(p, STRIPES, -0.34, -length - 0.7, -0.2, 0.34, -length, 0.2);
                box(p, STEEL, -0.07, -length - 1.15, -0.07, 0.07, -length - 0.7, 0.07);
                box(p, STEEL, -0.07, -length - 1.4, -0.07, 0.33, -length - 1.15, 0.07);
                box(p, STEEL, 0.2, -length - 1.2, -0.07, 0.33, -length - 0.95, 0.07);
            }
            default -> { // "radar": a slatted dish on a turntable
                box(p, STEEL, -0.35, 0, -0.35, 0.35, 0.9, 0.35);
                p.mulPose(Axis.YP.rotationDegrees((float) (turn * 1.8)));
                box(p, RUST, -0.12, 0.9, -0.12, 0.12, 1.4, 0.12);
                p.translate(0, 1.75, 0.1);
                p.mulPose(Axis.XP.rotationDegrees(-10));
                for (int i = -2; i <= 2; i++) {
                    p.pushPose();
                    p.translate(0, i * 0.24, -Math.abs(i) * 0.05);
                    box(p, GRATE, -1.7, -0.1, -0.04, 1.7, 0.1, 0.04);
                    p.popPose();
                }
                box(p, STEEL, -1.5, -0.55, -0.12, -1.38, 0.55, -0.04);
                box(p, STEEL, 1.38, -0.55, -0.12, 1.5, 0.55, -0.04);
                box(p, STEEL, -0.05, -0.05, 0, 0.05, 0.05, 0.9);
            }
        }
    }

    private static void ring(PoseStack p, double radius, double thick, int n) {
        double half = Math.tan(Math.PI / n) * (radius + thick / 2);
        for (int i = 0; i < n; i++) {
            p.pushPose();
            p.mulPose(Axis.ZP.rotationDegrees(i * 360F / n));
            box(p, STEEL, -half, radius - thick / 2, -0.17, half, radius + thick / 2, 0.17);
            p.popPose();
        }
    }
}
