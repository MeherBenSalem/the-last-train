package com.thelasttrain.creatures.boss.client;

import com.thelasttrain.LastTrain;
import com.thelasttrain.core.FxTarget;
import com.thelasttrain.creatures.boss.brute.BruteAct;
import com.thelasttrain.creatures.boss.brute.BruteBody;
import com.thelasttrain.creatures.boss.brute.BruteEntity;
import com.thelasttrain.creatures.boss.brute.Plate;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** What the Brute sounds like and stirs up, worked out by each client from the motion it draws. */
final class BruteEffects implements BruteBody.Listener {
    private final BruteEntity e;
    private float health = -1;
    private int growlIn = 70;

    private BruteEffects(BruteEntity e) {
        this.e = e;
    }

    private RandomSource random() {
        return e.getRandom();
    }

    private void voice(String id, float volume, float pitch) {
        FollowingSound.voice(id, volume, pitch, () -> e.body.place("head", 1), () -> !e.isRemoved());
    }

    /** A place on the ground, blocks ahead and to the right. */
    private Vec3 spot(double ahead, double right) {
        Vec3 f = Vec3.directionFromRotation(0, e.yBodyRot);
        return e.position().add(f.scale(ahead)).add(new Vec3(-f.z, 0, f.x).scale(right));
    }

    @Override
    public void event(BruteAct act, String name) {
        Vec3 at = e.position();
        switch (act + ":" + name) {
            case "NONE:step", "CHARGE:step" -> {
                boolean run = act == BruteAct.CHARGE;
                Stir.sound("brute.step", at, run ? 1.9F : 1.3F, (run ? 1.05F : 0.95F) + random().nextFloat() * 0.1F);
                Stir.play("fx.dust_cloud", FxTarget.world(at.add(0, 0.1, 0), Stir.UP), "scale", run ? 0.9F : 0.5F, "count", run ? 0.6F : 0.3F);
                Stir.shake(at, run ? 0.3F : 0.16F, 22, 7);
            }
            case "ROAR:start" -> {
                if (e.phase() > 1) {
                    voice("brute.phase", 2.2F, 1);
                }
            }
            case "ROAR:roar" -> {
                if (e.phase() == 1) {
                    voice("brute.roar", 2.4F, 0.95F + random().nextFloat() * 0.1F);
                }
                Stir.shake(at, 0.55F, 40, 34);
                Stir.play("fx.infection_spores", FxTarget.world(e.body.place("head", 1)), "radius", 1.6F, "duration", 26, "count", 1.5F);
                Stir.play("fx.dust_cloud", FxTarget.world(at.add(0, 0.2, 0), Stir.UP), "scale", 1.6F);
            }
            case "TELEGRAPH:start" -> voice("brute.charge", 2.4F, 1);
            case "TELEGRAPH:scrape" -> {
                Vec3 foot = spot(-0.4, 0.6);
                Stir.sound("brute.step", foot, 1, 1.35F);
                Stir.play("fx.dust_cloud", FxTarget.world(foot, spot(-3, 0.6).subtract(foot).normalize()), "scale", 1);
                Stir.play("fx.engine_sparks", FxTarget.world(foot.add(0, 0.1, 0), Stir.UP), "count", 0.4F);
            }
            case "IMPACT:impact" -> {
                Vec3 wall = spot(1.6, 0).add(0, 2.2, 0);
                Stir.sound("brute.slam", wall, 2.6F, 0.9F);
                Stir.shake(wall, 0.85F, 32, 22);
                Stir.play("fx.dust_cloud", FxTarget.world(wall), "scale", 2, "count", 1.5F);
                Stir.debris(at, 1.2F, 2);
            }
            case "STUNNED:start" -> voice("brute.idle", 1.6F, 0.78F);
            case "SLAM:start" -> voice("brute.idle", 1.8F, 1.15F);
            case "SLAM:slam" -> {
                Vec3 fist = spot(2, 0);
                Stir.sound("brute.slam", fist, 2.6F, 1);
                Stir.shake(fist, 0.8F, 30, 20);
                Stir.debris(fist, 1.4F, 1.8F);
            }
            case "SWIPE:start" -> FollowingSound.later("colossus.swipe", 6, 1.2F, 1.45F, () -> e.body.place("hand_l", 1), () -> !e.isRemoved());
            case "STAGGER:start" -> {
                Stir.sound("brute.armor_break", at.add(0, 2.5, 0), 2.4F, 1);
                voice("brute.hurt", 2.2F, 0.85F);
                Stir.shake(at, 0.45F, 26, 14);
                Stir.play("fx.engine_sparks", FxTarget.world(at.add(0, 2.6, 0), Stir.UP), "count", 2);
                Stir.play("fx.infection_spores", FxTarget.world(at.add(0, 2.6, 0)), "radius", 1.4F, "duration", 24, "count", 2);
            }
            case "DEATH:start" -> voice("brute.death", 2.6F, 1);
            case "DEATH:knee", "DEATH:fall" -> {
                boolean last = name.equals("fall");
                Stir.sound("brute.step", at, 2.2F, last ? 0.7F : 0.85F);
                Stir.shake(at, last ? 0.55F : 0.3F, 28, 14);
                Stir.play("fx.dust_cloud", FxTarget.world(at.add(0, 0.2, 0), Stir.UP), "scale", last ? 2 : 1.1F);
            }
            default -> { }
        }
    }

    @Override
    public void ticked() {
        float now = e.getHealth();
        if (health > 0 && now < health - 0.01F && now > 0) {
            float lost = (health - now) / e.getMaxHealth();
            e.body.jolt(0.12F + lost * 4);
            if (lost > 0.02F && e.act() != BruteAct.STAGGER && random().nextInt(5) == 0) {
                voice("brute.hurt", 1.4F, 0.95F + random().nextFloat() * 0.12F);
            }
        }
        health = now;
        if (e.act() == BruteAct.NONE && --growlIn <= 0) {
            growlIn = 80 + random().nextInt(80);
            voice("brute.idle", 1.2F, 0.92F + random().nextFloat() * 0.14F);
        }
        if (!e.has(Plate.CHEST) && e.tickCount % 11 == 0 && e.act() != BruteAct.DEATH) {
            Stir.play("fx.infection_spores", FxTarget.world(e.body.place("chest", 1)), "radius", 0.9F, "duration", 14, "count", 0.4F);
        }
    }

    @EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
    static final class Hooks {
        @SubscribeEvent
        static void joined(EntityJoinLevelEvent event) {
            if (event.getLevel().isClientSide && event.getEntity() instanceof BruteEntity b) {
                b.listen(new BruteEffects(b));
            }
        }
    }
}
