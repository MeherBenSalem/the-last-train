package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Equipment;
import com.thelasttrain.combat.MeleeWeapon;
import com.thelasttrain.core.LTSounds;
import com.thelasttrain.core.TrainSoundPayload;
import com.thelasttrain.core.client.TrainSound;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Sounds this client starts by itself, from its own shots and from what it sees others do. */
final class Sfx {
    private static final class Later {
        int ticks;
        final Runnable what;

        Later(int ticks, Runnable what) {
            this.ticks = ticks;
            this.what = what;
        }
    }

    static final RandomSource RANDOM = RandomSource.create();
    private static final List<Later> QUEUE = new ArrayList<>();

    private Sfx() {}

    /** At a carriage-local place, or a world place when {@code carriage} is -1. */
    static void at(int carriage, Vec3 pos, String id, float volume, float pitch) {
        float p = pitch * (0.96F + RANDOM.nextFloat() * 0.08F);
        if (carriage >= 0) {
            TrainSound.play(new TrainSoundPayload(id, carriage, (float) pos.x, (float) pos.y, (float) pos.z, volume, p));
        } else if (Minecraft.getInstance().level != null) {
            Minecraft.getInstance().level.playLocalSound(pos.x, pos.y, pos.z, LTSounds.get(id), SoundSource.PLAYERS, volume, p, true);
        }
    }

    /** At a place in the world that moves with whatever {@code by} rides. */
    static void near(Entity by, Vec3 world, String id, float volume, float pitch) {
        ClientTrain t = ClientTrain.get();
        int c = t == null ? -1 : TrainPhysics.ride(by).carriage;
        at(c, c < 0 ? world : t.pose(c).toLocal(world), id, volume, pitch);
    }

    static void hands(Entity by, String id, float volume, float pitch) {
        near(by, by.position().add(0, by.getBbHeight() * 0.7, 0), id, volume, pitch);
    }

    static void later(int ticks, Runnable what) {
        QUEUE.add(new Later(ticks, what));
    }

    static void tick() {
        List<Later> due = new ArrayList<>();
        QUEUE.removeIf(l -> --l.ticks <= 0 && due.add(l));
        due.forEach(l -> l.what.run());
    }

    static void clear() {
        QUEUE.clear();
    }

    /** What an action of the held item sounds like. The server adds the sounds of the tools itself. */
    static void action(LivingEntity e, String name) {
        if (!(e.getMainHandItem().getItem() instanceof Equipment item)) {
            return;
        }
        switch (name) {
            case "reload" -> {
                if (item.id().equals("pistol")) {
                    hands(e, "weapon.pistol_reload", 0.8F, 1);
                } else if (item.id().equals("assault_rifle")) {
                    hands(e, "weapon.rifle_reload", 0.85F, 1);
                }
            }
            case "shell" -> hands(e, "weapon.shotgun_shell", 0.75F, 1);
            case "pump" -> hands(e, "weapon.shotgun_pump", 0.85F, 1);
            case "swing_a", "swing_b" -> {
                if (item instanceof MeleeWeapon m) {
                    float pitch = item.id().equals("heavy_wrench") ? 0.8F : item.id().equals("crowbar") ? 0.95F : 1.1F;
                    later(Math.max(1, m.stats().windup() - 3), () -> hands(e, "weapon.melee_swing", 0.8F, pitch));
                }
            }
            default -> { }
        }
    }
}
