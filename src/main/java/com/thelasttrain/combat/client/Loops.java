package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.FlareEntity;
import com.thelasttrain.core.LTSounds;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/** Sounds that last as long as a state does: burning flares, a teammate being helped, the turning barrels of the mounted gun. */
final class Loops {
    private static final class Loop extends AbstractTickableSoundInstance {
        private final Entity on;
        private final Predicate<Entity> while_;
        private final float full;

        Loop(String id, Entity on, float volume, Predicate<Entity> while_) {
            super(LTSounds.get(id), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.on = on;
            this.while_ = while_;
            full = volume;
            looping = true;
            delay = 0;
            this.volume = 0.05F;
            tick();
        }

        @Override
        public void tick() {
            x = on.getX();
            y = on.getY() + on.getBbHeight() / 2;
            z = on.getZ();
            boolean wanted = !on.isRemoved() && while_.test(on);
            volume += ((wanted ? full : 0) - volume) * 0.35F;
            if (!wanted && volume < 0.03F) {
                stop();
            }
        }
    }

    private static final Map<String, Loop> PLAYING = new HashMap<>();

    private Loops() {}

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        PLAYING.values().removeIf(Loop::isStopped);
        if (mc.level == null) {
            PLAYING.clear();
            return;
        }
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof FlareEntity) {
                want("tool.flare_loop", e, 0.7F, f -> ((FlareEntity) f).burning());
            } else if (e instanceof AbstractClientPlayer) {
                want("player.revive_loop", e, 0.6F, p -> Downed.state((AbstractClientPlayer) p).revive() > 0);
                want("weapon.mounted_spin", e, 0.8F, p -> TurretView.isGunner(p.getId()) && TurretView.spinning());
            }
        }
    }

    private static void want(String id, Entity e, float volume, Predicate<Entity> while_) {
        String key = id + "/" + e.getId();
        if (while_.test(e) && !PLAYING.containsKey(key)) {
            Loop l = new Loop(id, e, volume, while_);
            PLAYING.put(key, l);
            Minecraft.getInstance().getSoundManager().play(l);
        }
    }
}
