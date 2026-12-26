package com.thelasttrain.ui.client;

import com.google.gson.JsonObject;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.train.client.ClientTrain;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.resources.language.I18n;

/** Top right: the state of each carriage while it changes or is bad, and what is broken. */
final class TrainPanel {
    private record Warning(String key, Icon icon, boolean critical) {}

    private static final class Row {
        Warning warning;
        final Fade show = new Fade();
        boolean present;
    }

    /** Every part that can break, "carriage/part". */
    private static final List<String> PARTS = new ArrayList<>();

    static {
        for (int c = 0; c < TrainView.CONSIST.length; c++) {
            JsonObject parts = TrainView.defOf(c).raw.getAsJsonObject("parts");
            for (String p : parts.keySet()) {
                if (!p.startsWith("mount_")) {
                    PARTS.add(c + "/" + p);
                }
            }
        }
    }

    private static final Map<String, Row> ROWS = new HashMap<>();
    private static final Fade SHOW = new Fade();
    private static final float[] HULL = {1, 1, 1, 1};
    private static final float[] LAST = {1, 1, 1, 1};
    private static double changedAt = -99;
    private static double soundAt = -99;

    private TrainPanel() {}

    static void clear() {
        ROWS.clear();
        java.util.Arrays.fill(HULL, 1);
        java.util.Arrays.fill(LAST, 1);
        changedAt = -99;
    }

    private static List<Warning> warnings(ClientTrain t) {
        List<Warning> out = new ArrayList<>();
        boolean running = t.value("0/ignition") > 0.5F;
        float heat = t.value("temperature");
        if (heat >= 0.97F) {
            out.add(new Warning("warning.lasttrain.overheating", Icon.TEMPERATURE, true));
        } else if (heat >= 0.8F) {
            out.add(new Warning("warning.lasttrain.hot", Icon.TEMPERATURE, false));
        }
        for (String part : PARTS) {
            if (t.value(part + "/fault") > 0.5F) {
                out.add(new Warning("fault.lasttrain." + part.replace('/', '.'), icon(part), !part.contains("door") && !part.contains("gate")));
            }
        }
        // A cold, empty locomotive in the depot is the starting point, not an emergency.
        if (running || t.speed() > 0.02) {
            float fuel = t.value("fuel", 1);
            if (fuel < 0.2F) {
                out.add(new Warning(fuel < 0.08F ? "warning.lasttrain.fuel_out" : "warning.lasttrain.fuel_low", Icon.FUEL, fuel < 0.08F));
            }
            if (t.value("power", 1) < 0.5F) {
                out.add(new Warning("warning.lasttrain.power", Icon.POWER, true));
            }
            if (t.value("brake_condition", 1) < 0.3F) {
                out.add(new Warning("warning.lasttrain.brakes", Icon.BRAKE, false));
            }
        }
        for (int c = 0; c < t.carriages(); c++) {
            if (t.value(c + "/hull", 1) < 0.25F) {
                out.add(new Warning("warning.lasttrain.hull." + c, Icon.SHIELD, true));
            }
        }
        out.sort((a, b) -> Boolean.compare(b.critical, a.critical));
        return out;
    }

    private static Icon icon(String part) {
        if (part.contains("fuse")) {
            return Icon.POWER;
        }
        if (part.contains("fuel")) {
            return Icon.FUEL;
        }
        if (part.contains("cool")) {
            return Icon.COOLANT;
        }
        if (part.contains("door") || part.contains("gate")) {
            return Icon.DOOR;
        }
        if (part.contains("engine")) {
            return Icon.ENGINE;
        }
        return Icon.WRENCH;
    }

    static void render(HudFrame f) {
        ClientTrain t = f.train();
        if (t == null) {
            return;
        }
        Canvas c = f.c();
        float worst = 1;
        for (int i = 0; i < 4; i++) {
            float hull = t.value(i + "/hull", 1);
            if (hull < LAST[i] - 0.004F) {
                changedAt = f.now();
            }
            LAST[i] = hull;
            HULL[i] += (hull - HULL[i]) * Math.min(1, f.dt() * 5);
            worst = Math.min(worst, hull);
        }
        List<Warning> now = warnings(t);
        boolean wanted = f.peek() || f.now() - changedAt < 7 || worst < 0.35F || !f.minimal() && now.stream().anyMatch(Warning::critical);
        float show = SHOW.to(wanted, 0.35F, 0.8F, f.dt());
        int right = c.w - f.margin();
        int y = f.margin();
        if (show > 0) {
            float old = c.alpha(show * f.story());
            int cell = c.u(25);
            int gap = c.u(3);
            int width = cell * 4 + gap * 3;
            int height = c.u(27);
            c.gradientX(right - width - c.u(70), y - c.u(5), c.w, y + height + c.u(3), 0x00000000, 0xB4000000);
            float total = (HULL[0] + HULL[1] + HULL[2] + HULL[3]) / 4;
            String percent = Math.round(total * 100) + "%";
            c.right(Type.BOLD, percent, right - width - c.u(9), y + c.u(13), c.u(13), Palette.health(total), 0);
            c.right(Type.BOLD, I18n.get("hud.lasttrain.hull").toUpperCase(Locale.ROOT), right - width - c.u(9), y + c.u(23), c.u(8.5F), Palette.DIM, 0.12F);
            for (int i = 0; i < 4; i++) {
                // The locomotive leads to the right, the way the icons face.
                int x = right - (i + 1) * cell - i * gap;
                int color = Palette.health(HULL[i]);
                float hot = HULL[i] < 0.3F ? f.pulse(0.55F) : 1;
                c.icon(Icon.CARRIAGES[i], x + cell / 2F, y + c.u(10), cell, Palette.a(color, hot));
                int by = y + c.u(22);
                c.rect(x, by, x + cell, by + c.u(2), 0x80000000);
                c.rect(x + cell - Math.round(cell * HULL[i]), by, x + cell, by + c.u(2), color);
            }
            c.alpha(old);
            y += Math.round((height + c.u(8)) * show);
        }
        ROWS.values().forEach(r -> r.present = false);
        for (Warning w : now) {
            Row r = ROWS.computeIfAbsent(w.key, k -> new Row());
            if (r.warning == null && w.critical && f.now() - soundAt > 4) {
                soundAt = f.now();
                Sounds.play("ui.warning", 0.7F, 1);
            }
            r.warning = w;
            r.present = true;
        }
        List<Row> rows = new ArrayList<>(ROWS.values());
        rows.sort((a, b) -> a.warning.critical != b.warning.critical ? (a.warning.critical ? -1 : 1) : a.warning.key.compareTo(b.warning.key));
        int drawn = 0;
        for (Row r : rows) {
            float s = r.show.to(r.present && drawn < 4, 0.3F, 0.5F, f.dt());
            if (r.present) {
                drawn++;
            }
            if (s == 0) {
                if (!r.present) {
                    ROWS.remove(r.warning.key);
                }
                continue;
            }
            int color = r.warning.critical ? Palette.RED : Palette.AMBER;
            int size = c.u(10.5F);
            String text = I18n.get(r.warning.key).toUpperCase(Locale.ROOT);
            int width = Type.BOLD.width(text, size, 0.04F);
            int height = c.u(17);
            float old = c.alpha(s * f.story());
            int x = right + Math.round((1 - s) * c.u(14));
            int left = x - width - c.u(27);
            c.gradientX(left - c.u(26), y, x, y + height, 0x00000000, r.warning.critical ? 0xD0300A04 : 0xB8000000);
            c.rect(x - c.u(2), y, x, y + height, Palette.a(color, r.warning.critical ? f.pulse(0.45F) : 1));
            c.icon(r.warning.icon, x - c.u(12), y + height / 2F, c.u(12), Palette.a(color, r.warning.critical ? f.pulse(0.6F) : 1));
            c.text(Type.BOLD, text, x - c.u(22) - width, y + c.u(12.3F), size, r.warning.critical ? Palette.INK : color, 0.04F);
            c.alpha(old);
            y += Math.round((height + c.u(3)) * s);
        }
    }
}
