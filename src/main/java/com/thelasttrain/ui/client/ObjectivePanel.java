package com.thelasttrain.ui.client;

import com.thelasttrain.core.Anchors;
import com.thelasttrain.missions.client.MissionClient;
import com.thelasttrain.missions.net.ObjectivesPayload;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Top left: what the crew is doing now, and the moment something is finished. */
final class ObjectivePanel {
    private static final float DONE_SECONDS = 3.4F;

    private static final class Row {
        ObjectivesPayload.Entry entry;
        final Fade show = new Fade();
        float height;
        double changedAt;
        double doneAt = -1;
        boolean present = true;

        Row(ObjectivesPayload.Entry entry, double now) {
            this.entry = entry;
            changedAt = now;
        }
    }

    private static final Map<String, Row> ROWS = new LinkedHashMap<>();
    /** Finished objectives that have had their moment and are not shown again while the server still lists them. */
    private static final Map<String, Boolean> RETIRED = new HashMap<>();
    private static double lastChange;

    private ObjectivePanel() {}

    static void clear() {
        ROWS.clear();
        RETIRED.clear();
    }

    private static void sync(HudFrame f) {
        ROWS.values().forEach(r -> r.present = false);
        List<ObjectivesPayload.Entry> entries = MissionClient.objectives().entries();
        RETIRED.keySet().removeIf(id -> entries.stream().noneMatch(e -> e.id().equals(id) && e.done()));
        for (ObjectivesPayload.Entry e : entries) {
            if (RETIRED.containsKey(e.id())) {
                continue;
            }
            Row r = ROWS.get(e.id());
            if (r == null) {
                if (e.done()) {
                    RETIRED.put(e.id(), true); // finished before we saw it, for example when joining late
                    continue;
                }
                r = new Row(e, f.now());
                ROWS.put(e.id(), r);
                lastChange = f.now();
                Sounds.play("ui.objective_new", 0.6F, 1);
            }
            r.present = true;
            if (e.done() && r.doneAt < 0) {
                r.doneAt = f.now();
                lastChange = f.now();
                Sounds.play("ui.objective_done", 0.8F, 1);
            } else if (!e.done() && e.progress() != r.entry.progress()) {
                r.changedAt = f.now();
                lastChange = f.now();
                Sounds.play("ui.objective_update", 0.6F, 1);
            }
            r.entry = e;
        }
    }

    static void render(HudFrame f) {
        sync(f);
        Canvas c = f.c();
        boolean rest = f.now() - lastChange > 9 && !f.peek();
        float calm = !rest ? 1 : f.minimal() ? 0 : (float) Math.max(0.8, 1 - (f.now() - lastChange - 9) * 0.3);
        int x = f.margin();
        int y = f.margin();
        int size = c.u(12.5F);
        int lead = Math.round(size * 1.16F);
        int width = Math.min(Math.min(c.u(214), c.w * 2 / 5), BossBars.left(c) - x - c.u(17));
        Iterator<Row> it = ROWS.values().iterator();
        while (it.hasNext()) {
            Row r = it.next();
            boolean finished = r.doneAt >= 0;
            float doneAge = finished ? (float) (f.now() - r.doneAt) : 0;
            float show = r.show.to(r.present && !(finished && doneAge > DONE_SECONDS), 0.45F, 0.5F, f.dt());
            if (show == 0 && (!r.present || finished)) {
                if (finished) {
                    RETIRED.put(r.entry.id(), true);
                }
                it.remove();
                continue;
            }
            String text = r.entry.text().getString();
            String count = r.entry.goal() > 1 ? r.entry.progress() + "/" + r.entry.goal() : "";
            int countWidth = count.isEmpty() ? 0 : Type.BOLD.width(count, size) + c.u(8);
            List<String> lines = Type.TEXT.wrap(text, size, width - countWidth);
            int label = finished || r.entry.optional() ? c.u(9.5F) : 0;
            int height = lines.size() * lead + label + c.u(1);
            float strength = f.story() * (finished ? 1 : calm) * show;
            float old = c.alpha(strength);
            int slide = Math.round((1 - show) * c.u(-14));
            int left = x + slide;
            int top = y;
            int longest = lines.stream().mapToInt(l -> Type.TEXT.width(l, size)).max().orElse(0) + countWidth;
            // Dark enough under the whole line, counter included, and only then fading out.
            int end = left + longest + c.u(14);
            c.gradientX(0, top - c.u(5), end, top + height + c.u(4), 0xB4000000, 0x82000000);
            c.gradientX(end, top - c.u(5), end + c.u(56), top + height + c.u(4), 0x82000000, 0x00000000);
            int bar = c.u(2);
            c.rect(left, top, left + bar, top + height, finished ? Palette.GREEN : r.entry.optional() ? Palette.DIM : Palette.AMBER);
            int tx = left + bar + c.u(7);
            int ty = top + label;
            if (finished) {
                // A band of light runs along the line once, then the text steps back.
                float sweep = Fade.out(doneAge / 0.7F);
                float glow = 1 - Fade.smooth((doneAge - 0.35F) / 0.9F);
                c.gradientX(left + bar, top, left + bar + (longest + c.u(40)) * sweep, top + height, Palette.a(Palette.GREEN, 0.38F * glow),
                    Palette.a(Palette.GREEN, 0));
                int pop = Math.round(c.u(9) * (1 + 0.5F * (1 - Fade.out(doneAge / 0.35F))));
                c.icon(Icon.CHECK, tx + c.u(4), top + c.u(4.5F), pop, Palette.GREEN);
                c.text(Type.BOLD, I18n.get("hud.lasttrain.complete").toUpperCase(Locale.ROOT), tx + c.u(12), top + c.u(7.5F), c.u(8.5F), Palette.GREEN,
                    0.12F);
            } else if (r.entry.optional()) {
                c.text(Type.BOLD, I18n.get("hud.lasttrain.optional").toUpperCase(Locale.ROOT), tx, top + c.u(7.5F), c.u(8.5F), Palette.DIM, 0.12F);
            }
            int ink = finished ? Palette.mix(Palette.INK, Palette.DIM, doneAge / 1.5F) : Palette.INK;
            for (int i = 0; i < lines.size(); i++) {
                int base = ty + i * lead + Math.round(size * 0.86F);
                int w = c.text(Type.TEXT, lines.get(i), tx, base, size, ink);
                if (i == lines.size() - 1 && !count.isEmpty()) {
                    float flash = 1 - Fade.smooth((float) (f.now() - r.changedAt) / 0.8F);
                    c.text(Type.BOLD, count, tx + w + c.u(8), base, size, finished ? Palette.GREEN : Palette.mix(Palette.AMBER, 0xFFFFFFFF, flash));
                }
            }
            Zones.claim(0, top - c.u(5), left + longest, top + height);
            c.alpha(old);
            float wanted = (height + c.u(8)) * show;
            r.height = wanted;
            y += Math.round(r.height);
        }
    }

    // ------------------------------------------------------------------ markers

    /** World position of a marker name: a map anchor, or a train part such as "0/fuel_port". Null when it cannot be shown. */
    @Nullable
    static Vec3 locate(HudFrame f, String name) {
        if (Anchors.exists(name)) {
            Anchors.Anchor a = Anchors.get(name);
            return a.pos().add(0, 1.3, 0);
        }
        if (name.length() > 2 && name.charAt(1) == '/' && f.train() != null) {
            int carriage = name.charAt(0) - '0';
            if (carriage >= 0 && carriage < f.train().carriages()) {
                var parts = TrainView.defOf(carriage).raw.getAsJsonObject("parts");
                if (parts != null && parts.has(name.substring(2))) {
                    AABB box = CarriageDef.readBox(parts.getAsJsonArray(name.substring(2)));
                    return f.train().framePose(carriage, f.partial()).toWorld(box.getCenter());
                }
            }
        }
        return null;
    }
}
