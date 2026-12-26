package com.thelasttrain.ui.client;

import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.physics.TrainPhysics;
import com.thelasttrain.train.CarriageDef;
import com.thelasttrain.train.TrainView;
import com.thelasttrain.train.client.ClientTrain;
import java.util.Locale;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;

/** Bottom centre: speed, levers and engine state, only for the player standing at the locomotive's controls. */
final class CabPanel {
    /** Shown speed range, km/h. Boost tops out near 47. */
    private static final float MAX_SPEED = 60;
    private static final Vec3 STAND = stand();
    private static final Fade SHOW = new Fade();
    private static double lastControl = -99;
    private static float needle;

    private CabPanel() {}

    /** Between the throttle and the brake lever, the place a driver faces. */
    private static Vec3 stand() {
        var parts = TrainView.defOf(0).raw.getAsJsonObject("parts");
        return CarriageDef.readBox(parts.getAsJsonArray("throttle")).minmax(CarriageDef.readBox(parts.getAsJsonArray("brake"))).getCenter();
    }

    private static boolean atControls(HudFrame f) {
        if (f.train() == null || TrainPhysics.ride(f.player()).carriage != 0) {
            return false;
        }
        Vec3 local = TrainPhysics.localPosition(f.player());
        if (local == null) {
            return false;
        }
        double away = Math.hypot(local.x - STAND.x, local.z - STAND.z);
        InteractableInfo i = ClientInteractions.focused();
        if (i != null && (i.id().equals("0/throttle") || i.id().equals("0/brake") || i.id().equals("0/ebrake") || i.id().equals("0/boost")
            || i.id().equals("0/ignition"))) {
            lastControl = f.now();
        }
        return away < 1.7 || away < 3 && f.now() - lastControl < 4;
    }

    static void render(HudFrame f) {
        float show = SHOW.to(atControls(f), 0.3F, 0.5F, f.dt());
        ClientTrain t = f.train();
        if (show == 0 || t == null) {
            return;
        }
        Canvas c = f.c();
        float old = c.alpha(show * f.story());
        int bottom = c.h - f.bottom().used - c.u(8) + Math.round((1 - show) * c.u(10));
        int cx = c.w / 2;
        int height = c.u(56);
        int top = bottom - height;
        int half = c.u(128);
        c.gradientX(cx - half - c.u(30), top - c.u(5), cx, bottom + c.u(4), 0x00000000, 0xB8000000);
        c.gradientX(cx, top - c.u(5), cx + half + c.u(30), bottom + c.u(4), 0xB8000000, 0x00000000);

        // Speed
        float kmh = (float) (t.speed() * 20 * 3.6);
        needle += (kmh - needle) * Math.min(1, f.dt() * 6);
        float r = c.u(27);
        float cy = top + c.u(31);
        float turn = 240 * Math.min(1, needle / MAX_SPEED);
        boolean boost = t.value("0/boost") > 0.01F;
        c.arc(cx, cy, r, c.u(3), -120, 120, 0x40FFFFFF);
        c.arc(cx, cy, r, c.u(3), -120, -120 + turn, boost ? Palette.AMBER : Palette.INK);
        for (int v = 0; v <= MAX_SPEED; v += 10) {
            double a = Math.toRadians(-120 + 240 * v / MAX_SPEED);
            float sx = (float) Math.sin(a);
            float sy = (float) -Math.cos(a);
            float in = r - c.u(v % 20 == 0 ? 7 : 5);
            c.line(cx + sx * in, cy + sy * in, cx + sx * (r - c.u(3)), cy + sy * (r - c.u(3)), Math.max(1, c.u(0.8F)), Palette.a(Palette.INK, 0.7F));
        }
        c.centred(Type.BOLD, Integer.toString(Math.round(needle)), cx, Math.round(cy + c.u(6)), c.u(23), Palette.INK, 0);
        c.centred(Type.TEXT, "km/h", cx, Math.round(cy + c.u(15.5F)), c.u(9), Palette.DIM, 0);

        // Levers on the left, mirroring the gauges
        boolean emergency = t.value("0/ebrake") > 0.5F;
        float ready = t.value("boost_ready");
        lever(f, cx - c.u(42), top + c.u(13), "hud.lasttrain.throttle", t.value("0/throttle"), Palette.INK);
        lever(f, cx - c.u(42), top + c.u(26), "hud.lasttrain.brake", emergency ? 1 : t.value("0/brake"), emergency ? Palette.RED : Palette.AMBER);
        lever(f, cx - c.u(42), top + c.u(39), "hud.lasttrain.boost", boost ? t.value("0/boost") : ready, boost || ready > 0.99F ? Palette.AMBER : Palette.FAINT);

        // Engine state on the right
        float heat = t.value("temperature");
        int hot = heat >= 0.97F ? Palette.a(Palette.RED, f.pulse(0.5F)) : heat >= 0.8F ? Palette.AMBER : Palette.INK;
        gauge(f, cx + c.u(42), top + c.u(8), Icon.ENGINE, t.value("rpm"), Palette.INK);
        gauge(f, cx + c.u(42), top + c.u(20), Icon.TEMPERATURE, heat, hot);
        gauge(f, cx + c.u(42), top + c.u(32), Icon.FUEL, t.value("fuel"), low(t.value("fuel"), 0.2F));
        gauge(f, cx + c.u(42), top + c.u(44), Icon.BATTERY, t.value("battery"), low(t.value("battery"), 0.2F));

        // Lamps, lit only while they apply
        int lx = cx + c.u(118);
        lamp(c, lx, top + c.u(8), Icon.POWER, t.value("0/ignition") > 0.5F, Palette.GREEN);
        lamp(c, lx, top + c.u(20), Icon.LIGHT, t.value("0/headlights") > 0.5F, Palette.COLD);
        lamp(c, lx, top + c.u(32), Icon.BRAKE, emergency || t.value("brake_condition", 1) < 0.3F, Palette.RED);
        lamp(c, lx, top + c.u(44), Icon.HORN, t.value("0/horn") > 0.5F, Palette.INK);
        c.alpha(old);
        f.bottom().used = Math.max(f.bottom().used, Math.round((c.h - top) * show));
        Zones.claim(cx - half, top, cx + half, c.h);
    }

    private static int low(float v, float limit) {
        return v < limit * 0.4F ? Palette.RED : v < limit ? Palette.AMBER : Palette.INK;
    }

    private static void lever(HudFrame f, int right, int cy, String label, float v, int color) {
        Canvas c = f.c();
        int w = c.u(50);
        int x = right - w;
        int at = x + Math.round(w * Math.clamp(v, 0, 1));
        c.rect(x, cy - c.u(1.5F), right, cy + c.u(1.5F), 0x38FFFFFF);
        c.rect(x, cy - c.u(1.5F), at, cy + c.u(1.5F), color);
        c.rect(at - c.u(0.8F), cy - c.u(4), at + c.u(0.8F), cy + c.u(4), Palette.INK);
        c.right(Type.BOLD, I18n.get(label).toUpperCase(Locale.ROOT), x - c.u(7), cy + c.u(3), c.u(8.5F), Palette.DIM, 0.04F);
    }

    private static void gauge(HudFrame f, int x, int cy, Icon icon, float v, int color) {
        Canvas c = f.c();
        c.icon(icon, x + c.u(5), cy, c.u(10), color);
        int bx = x + c.u(14);
        int w = c.u(50);
        c.rect(bx, cy - c.u(1.5F), bx + w, cy + c.u(1.5F), 0x38FFFFFF);
        c.rect(bx, cy - c.u(1.5F), bx + Math.round(w * Math.clamp(v, 0, 1)), cy + c.u(1.5F), color);
    }

    private static void lamp(Canvas c, int cx, int cy, Icon icon, boolean on, int color) {
        c.icon(icon, cx, cy, c.u(10), on ? color : Palette.a(Palette.INK, 0.18F));
    }
}
