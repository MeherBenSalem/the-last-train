package com.thelasttrain.ui.client;

import com.thelasttrain.combat.Downed;
import com.thelasttrain.combat.Rays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Teammates' names in the interface's own type, small and only while the teammate is in view. */
final class NameTags {
    private static final double RANGE = 26;
    private static final Map<UUID, Fade> SHOW = new HashMap<>();
    private static final Map<UUID, Boolean> SEEN = new HashMap<>();
    private static long checkedAt;

    private NameTags() {}

    static void clear() {
        SHOW.clear();
        SEEN.clear();
    }

    static void render(HudFrame f) {
        long tick = f.mc().level.getGameTime();
        boolean check = tick / 3 != checkedAt / 3;
        Vec3 eye = Projection.camera();
        for (AbstractClientPlayer p : f.mc().level.players()) {
            if (p == f.player() || p.isSpectator() || p.isInvisible()) {
                continue;
            }
            if (check || !SEEN.containsKey(p.getUUID())) {
                SEEN.put(p.getUUID(), p.getEyePosition().distanceTo(eye) < RANGE && !Downed.isDown(p)
                    && Rays.clear(f.mc().level, f.train(), eye, p.getEyePosition(), Rays.Kind.LIGHT));
            }
            float show = SHOW.computeIfAbsent(p.getUUID(), id -> new Fade()).to(SEEN.get(p.getUUID()), 0.2F, 0.35F, f.dt());
            if (show == 0) {
                continue;
            }
            Vec3 head = p.getPosition(f.partial()).add(0, p.getBbHeight() + 0.32, 0);
            Projection.Point at = Projection.of(head);
            if (!at.visible(0)) {
                continue;
            }
            Canvas c = f.c();
            float far = (float) (head.distanceTo(eye) / RANGE);
            float old = c.alpha(show * f.story() * (0.95F - 0.5F * Mth.clamp(far, 0, 1)));
            c.centred(Type.BOLD, p.getScoreboardName(), Math.round(at.x() * c.w), Math.round(at.y() * c.h), c.u(9.5F), Palette.INK, 0.03F);
            c.alpha(old);
        }
        if (check) {
            checkedAt = tick;
        }
    }
}
