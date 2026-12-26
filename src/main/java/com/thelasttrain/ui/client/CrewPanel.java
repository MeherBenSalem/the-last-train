package com.thelasttrain.ui.client;

import com.thelasttrain.ui.CrewPayload;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Bottom left, above the player's own health: teammates who are hurt, down or far away. */
public final class CrewPanel {
    private static final float FAR = 48;
    private static final Map<UUID, Fade> SHOW = new HashMap<>();
    private static final Map<UUID, Double> CHANGED = new HashMap<>();
    private static final Map<UUID, Float> DRAWN = new HashMap<>();
    private static List<CrewPayload.Member> crew = List.of();
    private static float top = 1;

    private CrewPanel() {}

    public static void accept(CrewPayload p) {
        double now = net.minecraft.Util.getMillis() / 1000.0;
        for (CrewPayload.Member m : p.crew()) {
            crew.stream().filter(o -> o.id().equals(m.id())).findFirst().ifPresent(o -> {
                if (o.downed() != m.downed() || m.health() < o.health() - 0.02F) {
                    CHANGED.put(m.id(), now);
                }
            });
        }
        crew = p.crew();
    }

    static void clear() {
        crew = List.of();
        SHOW.clear();
        CHANGED.clear();
        DRAWN.clear();
    }

    static List<CrewPayload.Member> crew() {
        return crew;
    }

    /** Where a teammate is drawn this frame: the entity when it is loaded, otherwise the last synced place. */
    static Vec3 position(HudFrame f, CrewPayload.Member m) {
        Player p = f.mc().level.getPlayerByUUID(m.id());
        if (p != null) {
            return p.getPosition(f.partial());
        }
        return m.carriage() >= 0 && f.train() != null ? f.train().framePose(m.carriage(), f.partial()).toWorld(m.pos()) : m.pos();
    }

    static void markers(HudFrame f) {
        for (CrewPayload.Member m : crew) {
            if (m.downed() && !m.id().equals(f.player().getUUID())) {
                Vec3 at = position(f, m).add(0, 1.1, 0);
                double d = at.distanceTo(f.player().getEyePosition(f.partial()));
                MarkerLayer.draw(f, at, Icon.MEDICAL, 13, Palette.AMBER, f.pulse(0.55F) * f.story(), d, m.name());
            }
        }
    }

    /** Top edge of the list and the health bar below it, as a share of the screen height. */
    static float top() {
        return top;
    }

    /** Draws upwards from {@code bottom}. */
    static void render(HudFrame f, int bottom) {
        Canvas c = f.c();
        int x = f.margin();
        int y = bottom;
        int size = c.u(10.5F);
        int width = c.u(78);
        for (int i = crew.size() - 1; i >= 0; i--) {
            CrewPayload.Member m = crew.get(i);
            if (m.id().equals(f.player().getUUID())) {
                continue;
            }
            double distance = position(f, m).distanceTo(f.player().position());
            boolean wanted = m.downed() || f.peek() || f.now() - CHANGED.getOrDefault(m.id(), -99.0) < 5
                || !f.minimal() && (m.health() < 0.55F || distance > FAR);
            float show = SHOW.computeIfAbsent(m.id(), id -> new Fade()).to(wanted, 0.3F, 0.7F, f.dt());
            if (show == 0) {
                continue;
            }
            int height = c.u(20);
            y -= Math.round(height * show);
            float old = c.alpha(show * f.story());
            c.gradientX(0, y - c.u(1), x + width + c.u(56), y + height - c.u(3), m.downed() ? 0xC03A0C04 : 0xAA000000, 0x00000000);
            int color = m.downed() ? Palette.mix(Palette.RED, Palette.INK, 0.25F * (1 - f.pulse(0))) : Palette.INK;
            c.icon(m.downed() ? Icon.DOWNED : Icon.PERSON, x + c.u(5), y + c.u(7), c.u(m.downed() ? 13 : 9), m.downed() ? Palette.RED : Palette.DIM);
            int tx = x + c.u(16);
            int w = c.text(Type.TEXT, m.name(), tx, y + c.u(9.5F), size, color);
            String far = Math.round(distance) + " m";
            if (m.downed()) {
                w += c.u(6) + c.text(Type.BOLD, I18n.get("hud.lasttrain.down").toUpperCase(Locale.ROOT), tx + w + c.u(6), y + c.u(9.5F), c.u(9), Palette.RED,
                    0.1F);
            }
            if (m.downed() || distance > FAR || f.peek()) {
                c.text(Type.TEXT, far, tx + w + c.u(6), y + c.u(9.5F), c.u(9.5F), Palette.DIM);
            }
            float drawn = DRAWN.merge(m.id(), m.health(), (was, now) -> was + (now - was) * Math.min(1, f.dt() * 8));
            int by = y + c.u(12.5F);
            c.rect(tx, by, tx + width, by + c.u(2), 0x70000000);
            c.rect(tx, by, tx + Math.round(width * (m.downed() ? 0 : drawn)), by + c.u(2), Palette.health(m.health()));
            c.alpha(old);
        }
        top = y / (float) c.h;
    }
}
