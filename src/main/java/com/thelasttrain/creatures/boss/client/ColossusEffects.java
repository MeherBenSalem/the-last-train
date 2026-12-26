package com.thelasttrain.creatures.boss.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.creatures.boss.colossus.Act;
import com.thelasttrain.creatures.boss.colossus.ColossusBody;
import com.thelasttrain.creatures.boss.colossus.ColossusEntity;
import com.thelasttrain.creatures.boss.colossus.ColossusState;
import com.thelasttrain.creatures.boss.colossus.WeakPoint;
import com.thelasttrain.train.CarriagePose;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/**
 * What the Colossus sounds like and stirs up. Every client works this out from the motion it draws, so a footfall is heard when the foot is
 * seen to land, however late packets are.
 */
final class ColossusEffects implements ColossusBody.Listener {
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private final ColossusEntity e;
    private final float[] health = {1, 1, 1, 1};
    private boolean seen;
    private int breathIn = 60;

    private ColossusEffects(ColossusEntity e) {
        this.e = e;
    }

    // ------------------------------------------------------------------ helpers

    private RandomSource random() {
        return e.getRandom();
    }

    private boolean alive() {
        return !e.isRemoved();
    }

    private Vec3 mouth() {
        return e.body.mouth(1, e::carriage);
    }

    private Vec3 chest() {
        return e.body.place(WeakPoint.CHEST, 1, e::carriage);
    }

    private void voice(String id, float volume, float pitch) {
        FollowingSound.voice(id, volume, pitch, this::mouth, this::alive);
    }

    // ------------------------------------------------------------------ feet

    @Override
    public void lands(String limb, Vec3 at, float weight) {
        boolean fist = limb.equals("fist");
        float strong = weight * (fist ? 0.8F : 1);
        Stir.sound("colossus.step", at, 2.2F * strong, (fist ? 1.12F : 0.94F) + random().nextFloat() * 0.1F);
        Stir.play("fx.dust_cloud", FxTarget.world(at.add(0, 0.2, 0), UP), "scale", 0.9F + 0.9F * strong, "count", 0.7F * strong);
        Stir.shake(at, 0.34F * strong, 46, 9);
        if (weight >= 1) {
            Stir.debris(at, 0.35F, 1.4F);
        }
    }

    // ------------------------------------------------------------------ acts

    @Override
    public void event(Act act, String name) {
        ColossusState s = e.state();
        Vec3 feet = e.body.position(1);
        switch (act + ":" + name) {
            case "EMERGE:start" -> {
                Stir.sound("colossus.awaken", feet.add(0, 4, 0), 3.5F, 1);
                Stir.shake(feet, 0.7F, 90, 70);
            }
            case "EMERGE:fist", "EMERGE:claw", "EMERGE:step_l", "EMERGE:step_r" -> {
                Vec3 at = feet.add(random().nextGaussian() * 2.5, 0, random().nextGaussian() * 2.5);
                Stir.sound("colossus.climb", at, 2.2F, 0.95F + random().nextFloat() * 0.1F);
                Stir.sound("colossus.step", at, 2.5F, 0.85F);
                Stir.play("fx.ground_shockwave", FxTarget.world(at), "radius", 9);
                Stir.debris(at, 1.4F, 3);
            }
            case "EMERGE:roar", "ROAR:roar" -> {
                voice("colossus.roar", 3.5F, 0.96F + random().nextFloat() * 0.08F);
                Stir.play("fx.ground_shockwave", FxTarget.world(feet), "radius", 18);
                Stir.play("fx.colossus_vein_pulse", FxTarget.world(chest()), "strength", 1.2F, "duration", 44);
                Stir.shake(feet, 0.85F, 80, 50);
                Stir.debris(feet, 1, 4);
            }
            case "ROAR:start", "LEAP:start", "GRAPPLE:start" -> voice("colossus.breath", 1.9F, 1.1F);
            case "SLAM:start" -> {
                voice("colossus.hurt", 2.2F, 0.72F);
                FollowingSound.later("colossus.swipe", 25, 2.0F, 0.75F, this::mouth, this::alive);
            }
            case "SWIPE:start" -> {
                voice("colossus.breath", 2.0F, 1.25F);
                FollowingSound.later("colossus.swipe", 17, 2.4F, 1, this::mouth, this::alive);
            }
            case "SLAM:slam", "GRAPPLE:slam" -> blow(s, act == Act.SLAM ? 1 : 1.15F);
            case "SWIPE:smash" -> {
                if (s.carriage < 0) {
                    Vec3 at = mouth().add(0, -2, 0);
                    Stir.sound("colossus.slam", at, 2.5F, 1.1F);
                    Stir.shake(at, 0.6F, 45, 18);
                    Stir.play("fx.dust_cloud", FxTarget.world(at), "scale", 2.6F, "count", 1.6F);
                } else {
                    sweep(s);
                }
            }
            case "LEAP:leap" -> {
                Stir.sound("colossus.climb", feet, 2.4F, 1.15F);
                Stir.play("fx.ground_shockwave", FxTarget.world(feet), "radius", 9);
                Stir.debris(feet, 1, 3);
            }
            case "LEAP:land" -> {
                Stir.sound("colossus.slam", feet, 3.2F, 0.85F);
                Stir.play("fx.ground_shockwave", FxTarget.world(feet), "radius", 17);
                Stir.debris(feet, 1.8F, 4);
                Stir.shake(feet, 1, 70, 26);
            }
            case "FLINCH:hurt" -> {
                voice("colossus.hurt", 3, 0.95F + random().nextFloat() * 0.1F);
                Stir.shake(feet, 0.25F, 60, 14);
            }
            case "SEVER:start" -> {
                voice("colossus.tunnel_scream", 3.5F, 1);
                Vec3 at = e.body.place(WeakPoint.FOREARM, 1, e::carriage);
                Stir.play("fx.engine_sparks", FxTarget.world(at, UP), "count", 3, "scale", 1.6F);
                Stir.play("fx.infection_spores", FxTarget.world(at), "count", 3, "radius", 2.5F, "duration", 40);
                Stir.play("fx.dust_cloud", FxTarget.world(at), "scale", 2.5F, "count", 1.5F);
                Stir.shake(at, 1, 80, 34);
            }
            default -> { }
        }
    }

    /** The great arm meets steel. */
    private void blow(ColossusState s, float hard) {
        CarriagePose car = s.carriage < 0 ? null : e.carriage(s.carriage, 1);
        if (car == null) {
            return;
        }
        Vec3 local = new Vec3(s.grip.x * 0.7, Math.min(s.grip.y, 4.7), s.grip.z);
        Vec3 at = car.toWorld(local);
        Stir.sound("colossus.slam", at, 3.0F * hard, 1.0F);
        Stir.sound("train.hull_hit_heavy", at, 2.0F, 0.85F);
        FxTarget there = FxTarget.carriage(s.carriage, local, UP);
        Stir.play("fx.engine_sparks", there, "count", 2.2F, "scale", 1.3F);
        Stir.play("fx.dust_cloud", there, "scale", 1.7F, "count", 1.2F);
        Stir.shake(at, hard, 42, 24);
    }

    private void sweep(ColossusState s) {
        CarriagePose car = e.carriage(s.carriage, 1);
        if (car == null) {
            return;
        }
        for (int i = -1; i <= 1; i++) {
            Stir.play("fx.engine_sparks", FxTarget.carriage(s.carriage, new Vec3(-s.lane() * i * 1.1, 4.7, s.grip.z - i * 1.8), UP), "count", 1.1F);
        }
        Vec3 at = car.toWorld(new Vec3(0, 4.7, s.grip.z));
        Stir.sound("train.hull_hit_heavy", at, 1.7F, 1.15F);
        Stir.shake(at, 0.6F, 34, 14);
    }

    // ------------------------------------------------------------------ all the time

    @Override
    public void ticked() {
        ColossusState s = e.state();
        if (!seen) {
            seen = true;
            System.arraycopy(s.health, 0, health, 0, health.length);
            Minecraft.getInstance().getSoundManager().play(new FollowingSound("colossus.run_loop", true, 1, this::chest, this::alive,
                () -> Mth.clamp(e.body.pace() * 20 / 11, 0, 1) * 1.6));
        }
        for (WeakPoint w : WeakPoint.values()) {
            int i = w.ordinal();
            if (s.health[i] < health[i] - 0.001F) {
                wounded(w, health[i] - s.health[i], s.health[i] <= 0);
            }
            health[i] = s.health[i];
        }
        if (s.act == Act.GRIP && s.actTicks == Act.GRIP.contactTick()) {
            blow(s, 0.8F);
        }
        if (s.act == Act.EMERGE && s.actTicks < 120 && s.actTicks % 7 == 3) {
            Vec3 at = s.stand.add(random().nextGaussian() * 3, 0.3, random().nextGaussian() * 3);
            Stir.play("fx.dust_cloud", FxTarget.world(at, UP), "scale", 2.2F, "count", 1);
            Stir.debris(at, 0.7F, 3);
            Stir.shake(s.stand, 0.35F, 70, 12);
        }
        if (s.mode == ColossusState.Mode.GRAPPLE && e.tickCount % 9 == 0) {
            // Its grip grinds along the wall.
            Stir.play("fx.engine_sparks", FxTarget.carriage(s.carriage, new Vec3(s.grip.x, 4.2, s.grip.z + random().nextGaussian()), UP), "count", 0.4F);
        }
        if (--breathIn <= 0) {
            breathIn = 90 + random().nextInt(70);
            if (s.act == Act.NONE) {
                voice("colossus.breath", 1.5F, 0.9F + random().nextFloat() * 0.12F);
            }
        }
        if (e.tickCount % 24 == 0) {
            Stir.play("fx.infection_spores", FxTarget.world(chest()), "radius", 3.5F, "duration", 40, "count", 0.6F);
        }
    }

    private void wounded(WeakPoint w, float lost, boolean burst) {
        Vec3 at = e.body.place(w, 1, e::carriage);
        e.body.jolt(burst ? 1 : 0.2F + lost * 1.5F);
        Stir.sound(burst ? "boss.colossus_weakpoint" : "colossus.weakpoint_hit", at, burst ? 3 : 1.6F, burst ? 0.75F : 0.95F + random().nextFloat() * 0.15F);
        Stir.play("fx.infection_spores", FxTarget.world(at), "radius", burst ? 3 : 1, "duration", burst ? 50 : 16, "count", burst ? 4 : 0.7F);
        if (burst) {
            voice("colossus.hurt", 3.2F, 0.85F);
            Stir.play("fx.dust_cloud", FxTarget.world(at), "scale", 1.8F, "color", 0x7FAE3A);
            Stir.play("fx.colossus_vein_pulse", FxTarget.world(at), "strength", 1.5F, "duration", 30);
        }
    }

    // ------------------------------------------------------------------ beginnings and ends

    @EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
    static final class Hooks {
        @SubscribeEvent
        static void joined(EntityJoinLevelEvent event) {
            if (event.getLevel().isClientSide && event.getEntity() instanceof ColossusEntity c) {
                c.listen(new ColossusEffects(c));
            }
        }

        @SubscribeEvent
        static void left(ClientPlayerNetworkEvent.LoggingOut event) {
            ColossusEntity.ClientState.latest = null;
        }
    }
}
