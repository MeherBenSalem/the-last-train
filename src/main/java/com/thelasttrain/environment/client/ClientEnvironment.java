package com.thelasttrain.environment.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.cinematics.client.StudioWorld;
import com.thelasttrain.environment.Atmosphere;
import com.thelasttrain.environment.EnvironmentPayload;
import com.thelasttrain.environment.EnvironmentState;
import com.thelasttrain.environment.Look;
import com.thelasttrain.environment.Look.Key;
import com.thelasttrain.environment.PiecePayload;
import com.thelasttrain.railway.RailRoute;
import com.thelasttrain.rendering.fx.client.FxFrame;
import com.thelasttrain.rendering.fx.client.Particles;
import com.thelasttrain.rendering.fx.client.Pieces;
import com.thelasttrain.train.client.ClientTrain;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Vector3f;

/** The look of the air around this player, recomputed every frame from the camera's place on the line and the server's overrides. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
public final class ClientEnvironment {
    private static final EnvironmentState STATE = new EnvironmentState();
    private static Look look = Atmosphere.at(0);
    private static double s;
    private static boolean located;
    private static double groundY;
    private static double drift;
    private static double prevDrift;
    private static float wet;
    private static float partial;

    private ClientEnvironment() {}

    public static void accept(EnvironmentPayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            STATE.load(p.state(), level.getGameTime());
            FallenTrack.set(STATE.gaps);
        }
    }

    public static void accept(PiecePayload p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            Pieces.accept(level, p);
        }
    }

    public static void reset() {
        STATE.load(new net.minecraft.nbt.CompoundTag(), 0);
        FallenTrack.set(STATE.gaps);
        located = false;
        wet = 0;
        drift = prevDrift = 0;
        Particles.wind = Vec3.ZERO;
    }

    /** True while the adventure's own sky, fog and weather replace the vanilla ones. */
    public static boolean active() {
        return STATE.active && Minecraft.getInstance().level != null && Minecraft.getInstance().level.dimension() == ClientLevel.OVERWORLD;
    }

    /** The current value of one part of the look at the camera, for example {@code Key.RAIN} for ambience. */
    public static float get(Key k) {
        return look.get(k);
    }

    /** Whether a group of scenery is switched on; unnamed groups are on unless they say otherwise. */
    public static boolean scenery(String group, boolean fallback) {
        return STATE.scenery.getOrDefault(group, fallback);
    }

    public static float wetness() {
        return active() ? wet : 0;
    }

    static double driftNow() {
        return Mth.lerp(partial, prevDrift, drift);
    }

    /** The rumble of a far explosion of the scenery, delayed by its distance. */
    public static void distantExplosion(ClientLevel level, Vec3 at) {
        double distance = Math.sqrt(at.distanceToSqr(FxFrame.NOW.x, FxFrame.NOW.y, FxFrame.NOW.z));
        Vec3 d = at.subtract(FxFrame.NOW.x, FxFrame.NOW.y, FxFrame.NOW.z).normalize().scale(4);
        // The sliders are applied by the audio mixer; here only the distance counts.
        float volume = (float) Mth.clamp(1.2 - distance / 420, 0.2, 1);
        net.minecraft.client.resources.sounds.SimpleSoundInstance sound = new net.minecraft.client.resources.sounds.SimpleSoundInstance(
            com.thelasttrain.core.LTSounds.get(distance < 90 ? "ambient.explosion_near" : "ambient.explosion_far"), net.minecraft.sounds.SoundSource.AMBIENT, volume, 1,
            level.random, FxFrame.NOW.x + d.x, FxFrame.NOW.y + 1, FxFrame.NOW.z + d.z);
        Minecraft.getInstance().getSoundManager().playDelayed(sound, (int) (distance / 11));
    }

    // ------------------------------------------------------------------ ticking

    public static void tick(ClientLevel level) {
        Lightning.tick(level);
        if (!active()) {
            Particles.wind = Vec3.ZERO;
            return;
        }
        prevDrift = drift;
        float w = get(Key.WIND);
        drift += 0.0006 + 0.0030 * w;
        // The wind turns and gusts slowly; the same for every player because it follows the game time.
        double t = level.getGameTime() * 0.004;
        double gust = 0.75 + 0.25 * Math.sin(t * 7.3) + 0.15 * Math.sin(t * 17.1);
        double angle = 0.6 + 0.5 * Math.sin(t);
        Particles.wind = new Vec3(Math.sin(angle) * w * 0.14 * gust, 0, Math.cos(angle) * w * 0.14 * gust);
        wet = Mth.clamp(wet + (get(Key.RAIN) > 0.15F ? 0.004F : -0.0015F), 0, Math.max(wet, Math.min(1, get(Key.RAIN) * 1.2F)));
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void frame(RenderFrameEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (!active() || mc.player == null) {
            return;
        }
        Vec3 p = mc.gameRenderer.getMainCamera().isInitialized() ? mc.gameRenderer.getMainCamera().getPosition() : mc.player.getEyePosition();
        if (RailRoute.exists("main")) {
            RailRoute route = RailRoute.get("main");
            double near = located ? route.nearest(p, s, 60) : route.nearest(p);
            if (located && route.position(near).distanceToSqr(p) > 200 * 200) {
                near = route.nearest(p);
            }
            s = near;
            located = true;
            groundY = route.position(s).y;
        }
        look = STATE.look(s, mc.level.getGameTime(), partial);
        directed(look);
        // Vanilla time and rain follow, so that shader packs, daylight sensors on the client and other mods see the same weather.
        mc.level.getLevelData().setDayTime((long) look.get(Key.TIME));
        mc.level.setRainLevel(Mth.clamp(look.get(Key.RAIN), 0, 1));
        mc.level.setThunderLevel(Mth.clamp(look.get(Key.THUNDER), 0, 1));
    }

    /** What the operator of the recording camera chose for a take; it exists on that client only. */
    private static void directed(Look l) {
        StudioWorld.Weather w = StudioWorld.weather();
        if (w != StudioWorld.Weather.SERVER) {
            l.set(Key.RAIN, w == StudioWorld.Weather.CLEAR ? 0 : 1);
            l.set(Key.THUNDER, w == StudioWorld.Weather.THUNDER ? 1 : 0);
            l.set(Key.SNOW, 0);
            l.set(Key.ASH, 0);
            l.set(Key.CLOUD, w == StudioWorld.Weather.CLEAR ? 0.3F : 1);
        }
        int time = StudioWorld.time();
        if (time >= 0) {
            l.set(Key.TIME, time);
            // The zone was painted for its own hour; by day the sky must be bright, at night dark, wherever the camera stands.
            float height = Mth.sin((float) (time / 24000.0 * Math.PI * 2));
            float day = Mth.clamp(height * 3 + 0.35F, 0, 1);
            Look sky = Look.empty();
            float cloud = l.get(Key.CLOUD);
            tone(sky, Key.FOG_R, 0.10F, 0.13F, 0.19F, 0.68F, 0.75F, 0.82F, day);
            tone(sky, Key.ZENITH_R, 0.03F, 0.05F, 0.10F, 0.36F, 0.54F, 0.76F, day);
            tone(sky, Key.SKY_LIGHT_R, 0.55F, 0.68F, 0.90F, 1, 0.96F, 0.90F, day);
            sky.set(Key.SKY_LEVEL, Mth.lerp(day, 0.4F, 1 - 0.25F * cloud));
            sky.set(Key.SUN, day * (1 - 0.8F * cloud));
            sky.set(Key.STARS, (1 - day) * (1 - cloud));
            for (Key k : Key.values()) {
                if (sky.has(k)) {
                    l.set(k, sky.get(k));
                }
            }
        }
    }

    private static void tone(Look l, Key first, float r0, float g0, float b0, float r1, float g1, float b1, float t) {
        Key[] all = Key.values();
        l.set(first, Mth.lerp(t, r0, r1));
        l.set(all[first.ordinal() + 1], Mth.lerp(t, g0, g1));
        l.set(all[first.ordinal() + 2], Mth.lerp(t, b0, b1));
    }

    // ------------------------------------------------------------------ fog and light

    private static boolean clearSight(net.minecraft.client.Camera camera) {
        return camera.getFluidInCamera() == FogType.NONE && !(camera.getEntity() instanceof net.minecraft.world.entity.LivingEntity e
            && (e.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS) || e.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS)));
    }

    @SubscribeEvent
    static void fogColour(ViewportEvent.ComputeFogColor event) {
        if (active() && clearSight(event.getCamera())) {
            float f = Lightning.brightness() * 0.22F;
            event.setRed(Math.min(1, look.get(Key.FOG_R) + f * 0.8F));
            event.setGreen(Math.min(1, look.get(Key.FOG_G) + f * 0.9F));
            event.setBlue(Math.min(1, look.get(Key.FOG_B) + f));
        }
    }

    @SubscribeEvent
    static void fogDistance(ViewportEvent.RenderFog event) {
        if (active() && clearSight(event.getCamera())) {
            float limit = Minecraft.getInstance().gameRenderer.getRenderDistance() - 6;
            float far = Math.min(look.get(Key.FAR), limit);
            event.setFarPlaneDistance(far);
            event.setNearPlaneDistance(Math.min(look.get(Key.NEAR), far * 0.5F));
            event.setFogShape(com.mojang.blaze3d.shaders.FogShape.SPHERE);
            event.setCanceled(true);
        }
    }

    /** Lamplight is warm and falls off as in vanilla; skylight takes the colour of the zone; a little cold light is left in the dark. */
    static void light(float block, float sky, Vector3f out) {
        float flash = Lightning.brightness();
        float level = look.get(Key.SKY_LEVEL);
        float floor = look.get(Key.FLOOR);
        float r = block;
        float g = block * ((block * 0.6F + 0.4F) * 0.62F + 0.36F);
        float b = block * (block * block * 0.62F + 0.30F);
        float shade = 1 - Math.min(block, 1) * 0.45F;
        r += sky * (look.get(Key.SKY_LIGHT_R) * level + flash * 0.62F) * shade;
        g += sky * (look.get(Key.SKY_LIGHT_G) * level + flash * 0.72F) * shade;
        b += sky * (look.get(Key.SKY_LIGHT_B) * level + flash * 0.86F) * shade;
        out.set(r + floor * 0.80F, g + floor * 0.92F, b + floor * 1.12F);
    }

    // ------------------------------------------------------------------ mist

    public static float mistDensity() {
        return active() ? look.get(Key.MIST) : 0;
    }

    public static void mistUniforms(ShaderInstance shader, FxFrame f, float density) {
        shader.safeGetUniform("Camera").set((float) Mth.positiveModulo(f.x, 1000), (float) f.y, (float) Mth.positiveModulo(f.z, 1000));
        shader.safeGetUniform("Mist").set(density, (float) groundY - 1.2F, look.get(Key.MIST_HEIGHT), Math.min(look.get(Key.FAR), 140));
        // Mist catches a little more light than the haze behind it.
        float flash = Lightning.brightness() * 0.3F;
        // In a bright sky it takes the colour of the haze, or its edge would draw a line along the horizon.
        float bright = Math.max(look.get(Key.FOG_R), Math.max(look.get(Key.FOG_G), look.get(Key.FOG_B)));
        float k = Mth.clampedLerp(1.35F, 1.0F, bright * 1.5F);
        float lift = 0.018F * (1 - bright) + flash;
        shader.safeGetUniform("MistColor").set(Math.min(1, look.get(Key.FOG_R) * k + lift), Math.min(1, look.get(Key.FOG_G) * k + lift),
            Math.min(1, look.get(Key.FOG_B) * k + lift));
        float d = (float) (driftNow() * 0.4 % 10);
        shader.safeGetUniform("Drift").set(d, d * 0.6F);
    }

    public static void gradeUniforms(ShaderInstance shader) {
        shader.safeGetUniform("Grade").set(look.get(Key.SATURATION), look.get(Key.CONTRAST), 0.33F, 0.020F);
        shader.safeGetUniform("Shadow").set(look.get(Key.ZENITH_R), look.get(Key.ZENITH_G), look.get(Key.ZENITH_B));
    }

    static void skyUniforms(ShaderInstance shader) {
        shader.safeGetUniform("Horizon").set(look.get(Key.FOG_R), look.get(Key.FOG_G), look.get(Key.FOG_B));
        shader.safeGetUniform("Zenith").set(look.get(Key.ZENITH_R), look.get(Key.ZENITH_G), look.get(Key.ZENITH_B));
        double day = Mth.frac(look.get(Key.TIME) / 24000.0 - 0.25);
        double angle = (day * 2 + 0.5 - Math.cos(day * Math.PI) / 2) / 3 * Math.PI * 2;
        float sx = (float) -Math.sin(angle);
        float sy = (float) Math.cos(angle);
        shader.safeGetUniform("Sun").set(sx, sy, 0.0001F, look.get(Key.SUN) * (float) Mth.clamp((sy + 0.12) / 0.12, 0, 1));
        // The moon stands across from the sun, but never in the zenith, where nobody on a train would see it.
        float my = Mth.clamp(-sy, 0.05F, 0.55F);
        float mh = (float) Math.sqrt(1 - my * my);
        shader.safeGetUniform("Moon").set((sx > 0 ? -1 : 1) * mh * 0.8F, my, mh * 0.6F, look.get(Key.STARS) * (float) Mth.clamp(-sy * 5, 0, 1));
        shader.safeGetUniform("Air").set(look.get(Key.CLOUD), look.get(Key.STARS), look.get(Key.HAZE), look.get(Key.WIND));
        float d = (float) (driftNow() % 10);
        shader.safeGetUniform("Drift").set(d, d * 0.4F);
        Vector3f dir = Lightning.direction();
        shader.safeGetUniform("Flash").set(dir.x, dir.y, dir.z, Lightning.brightness());
    }
}
