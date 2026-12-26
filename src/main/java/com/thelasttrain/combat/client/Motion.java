package com.thelasttrain.combat.client;

import com.thelasttrain.combat.Tuning;
import javax.annotation.Nullable;
import net.minecraft.Util;
import net.minecraft.util.Mth;

/** The clips one player's item goes through in one view. Every change blends from what was last shown, so an interrupted reload never jumps. */
final class Motion {
    private record Step(Clip clip, float at) {}

    private static final long LONG_AGO = -100_000;

    /** "fp_" or "tp_". */
    private final String view;
    private String item = "";
    @Nullable
    private HeldActions.Action action;
    /** Belongs to an item that was put away. */
    @Nullable
    private HeldActions.Action ignored;
    private boolean startedEmpty;
    private boolean playing;
    private Pose shown = new Pose();
    private Pose from = new Pose();
    private long since = LONG_AGO;
    private float blend = 0.1F;

    Motion(String view) {
        this.view = view;
    }

    /** True while an action clip runs, as opposed to the resting pose. */
    boolean busy() {
        return playing;
    }

    /**
     * @param empty no rounds in the weapon, which holds its slide or bolt open
     * @param rest the pose while nothing happens
     */
    Pose next(Rig rig, String id, @Nullable HeldActions.Action now, boolean empty, Pose rest) {
        if (!id.equals(item)) {
            item = id;
            ignored = now;
            action = null;
            playing = false;
            since = LONG_AGO;
        }
        if (now == ignored) {
            now = null;
        } else {
            ignored = null;
        }
        if (now != action) {
            if (now != null) {
                if (now.name().equals("reload")) {
                    startedEmpty = empty;
                }
                change(now.name().equals("fire") ? 0.02F : now.name().equals("shell") ? 0.05F : 0.11F);
            }
            action = now;
        }
        Step s = now == null ? null : step(rig, now);
        if (playing != (s != null)) {
            playing = s != null;
            if (!playing) {
                change(0.17F);
            }
        }
        Pose target = rest;
        if (s != null) {
            target = new Pose();
            s.clip.addTo(target, s.at, 1);
        }
        Clip locked = rig.clip("fp_empty");
        if (locked != null) {
            float lock = empty ? 1 : 0;
            if (now != null && now.name().equals("reload") && s != null) {
                float release = Handling.of(id).slideRelease();
                lock = startedEmpty ? 1 - Mth.clamp((now.seconds() - release) / 0.04F, 0, 1) : 0;
            }
            if (lock > 0) {
                Pose open = new Pose();
                locked.addTo(open, 0, 1);
                target.override(open, lock);
            }
        }
        float t = (Util.getMillis() - since) / 1000F / blend;
        shown = t < 1 ? Pose.mix(from, target, t * t * (3 - 2 * t)) : target;
        return shown;
    }

    private void change(float seconds) {
        from = shown;
        since = Util.getMillis();
        blend = seconds;
    }

    @Nullable
    private static Step play(@Nullable Clip c, float t) {
        return c == null || t < 0 || !c.loops && t >= c.length ? null : new Step(c, t);
    }

    @Nullable
    private Step step(Rig rig, HeldActions.Action a) {
        float t = a.seconds();
        Tuning.Gun g = Tuning.gun(item);
        Clip reload = rig.clip(view + "reload");
        float first = g == null ? 0 : g.reloadTicks() / 20F;
        float shell = g == null ? 0 : g.shellTicks() / 20F;
        switch (a.name()) {
            case "fire" -> {
                if (g != null && g.pumpTicks() > 0) {
                    float pump = (g.interval() - g.pumpTicks()) / 20;
                    if (t >= pump) {
                        return play(rig.clip(view + "pump"), t - pump);
                    }
                }
                return play(rig.clip(view + "fire"), t);
            }
            case "reload" -> {
                if (g == null || reload == null) {
                    return null;
                }
                if (shell > 0) {
                    return t > 3 ? null : new Step(reload, Math.min(t, first));
                }
                float end = (startedEmpty ? g.emptyReloadTicks() : g.reloadTicks()) / 20F;
                return t < end ? new Step(reload, t) : null;
            }
            case "shell" -> {
                return reload == null || t > shell + 1 ? null : new Step(reload, first + Math.min(t, shell));
            }
            case "close" -> {
                return play(reload, first + shell + t);
            }
            case "transmit" -> {
                Clip c = rig.clip(view + "transmit");
                return c == null ? null : new Step(c, Math.min(t, c.length));
            }
            case "swing_a", "swing_b" -> {
                Clip c = rig.clip(view + a.name());
                c = c != null ? c : rig.clip(view + "swing");
                return play(c != null ? c : rig.clip(view + "swing_a"), t);
            }
            default -> {
                return play(rig.clip(view + a.name()), t);
            }
        }
    }
}
