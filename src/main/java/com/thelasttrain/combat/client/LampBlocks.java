package com.thelasttrain.combat.client;

import com.thelasttrain.combat.FlareEntity;
import com.thelasttrain.combat.LightSources;
import com.thelasttrain.combat.Rays;
import com.thelasttrain.combat.Tuning;
import com.thelasttrain.rendering.fx.client.Shaders;
import com.thelasttrain.train.client.ClientTrain;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Flashlights and flares while a shader pack is active. A pack replaces the pass behind {@code SceneLights}, but every pack honours the light of
 * blocks, so invisible light blocks are put into the air of this client's world, and only there.
 */
final class LampBlocks {
    /** Each change lights a neighbourhood anew, so lights move in steps. */
    private static final int EVERY = 3;
    private static final double STEP = 1.9;
    private static final double NEAR = 72;

    private record Lamp(BlockPos at, int level) {}

    /** Lets a test look at this light without a shader pack: {@code -Dlasttrain.lampblocks=true}. */
    private static final boolean FORCED = Boolean.getBoolean("lasttrain.lampblocks");

    private static final Map<String, Lamp> PLACED = new HashMap<>();
    @Nullable
    private static ClientLevel world;
    private static int tick;

    private LampBlocks() {}

    static boolean active() {
        return FORCED || !Shaders.own();
    }

    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            PLACED.clear(); // they went with the old world
            world = level;
        }
        if (level == null || ++tick % EVERY != 0) {
            return;
        }
        Map<String, Lamp> wanted = active() ? wanted(level) : Map.of();
        for (Iterator<Map.Entry<String, Lamp>> it = PLACED.entrySet().iterator(); it.hasNext();) {
            Map.Entry<String, Lamp> e = it.next();
            if (!e.getValue().equals(wanted.get(e.getKey()))) {
                take(level, e.getValue().at);
                it.remove();
            }
        }
        wanted.forEach((key, lamp) -> {
            BlockState now = level.getBlockState(lamp.at);
            if (now.isAir()) {
                level.setBlock(lamp.at, Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, lamp.level), Block.UPDATE_KNOWN_SHAPE);
                PLACED.put(key, lamp);
            }
        });
    }

    private static void take(ClientLevel level, BlockPos at) {
        if (level.getBlockState(at).is(Blocks.LIGHT)) {
            level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static Map<String, Lamp> wanted(ClientLevel level) {
        Map<String, Lamp> out = new HashMap<>();
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        ClientTrain train = ClientTrain.get();
        Tuning.Flashlight t = Tuning.flashlight();
        for (AbstractClientPlayer p : level.players()) {
            if (!LightSources.isOn(p) || p.position().distanceToSqr(eye) > NEAR * NEAR) {
                continue;
            }
            Vec3 from = p.getEyePosition();
            Vec3 dir = p.getViewVector(1);
            Rays.Hit hit = Rays.clip(level, train, Rays.poses(train), from, from.add(dir.scale(t.range())), Rays.Kind.LIGHT);
            double reach = hit == null ? t.range() : hit.distance();
            want(out, level, p.getId() + "/spot", from.add(dir.scale(Math.max(0, reach - 0.8))), Mth.floor(t.lightLevel() - reach * 0.12));
            if (reach > 9) {
                want(out, level, p.getId() + "/beam", from.add(dir.scale(5)), t.lightLevel() - 4);
            }
        }
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof FlareEntity f && f.burning() && e.position().distanceToSqr(eye) < NEAR * NEAR) {
                want(out, level, e.getId() + "/flare", e.position().add(0, 0.3, 0), Tuning.flare().lightLevel());
            }
        }
        return out;
    }

    private static void want(Map<String, Lamp> out, ClientLevel level, String key, Vec3 at, int light) {
        Lamp old = PLACED.get(key);
        if (old != null && Vec3.atCenterOf(old.at).distanceToSqr(at) < STEP * STEP && Math.abs(old.level - light) < 3 && level.getBlockState(old.at).is(Blocks.LIGHT)) {
            out.put(key, old);
            return;
        }
        BlockPos pos = BlockPos.containing(at);
        for (BlockPos p : new BlockPos[] {pos, pos.above(), pos.below()}) {
            if (level.getBlockState(p).isAir()) {
                out.put(key, new Lamp(p, Mth.clamp(light, 1, 15)));
                return;
            }
        }
    }
}
