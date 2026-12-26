package com.thelasttrain.ui.client;

import com.thelasttrain.configuration.ClientSettings;
import com.thelasttrain.interaction.InteractableInfo;
import com.thelasttrain.interaction.client.ClientInteractions;
import com.thelasttrain.missions.client.MissionClient;
import com.thelasttrain.missions.net.ObjectivesPayload;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** Points on screen for places in the world: objectives and downed teammates. */
final class MarkerLayer {
    /** Where markers already wait at the edge of the screen in this frame, in pixels. */
    private static final List<float[]> WAITING = new ArrayList<>();

    private MarkerLayer() {}

    static void render(HudFrame f) {
        WAITING.clear();
        if (!ClientSettings.objectiveMarkers()) {
            return;
        }
        Set<String> shown = new HashSet<>();
        for (ObjectivesPayload.Entry e : MissionClient.objectives().entries()) {
            if (e.done()) {
                continue;
            }
            for (String name : e.markers()) {
                Vec3 at = shown.add(name) ? ObjectivePanel.locate(f, name) : null;
                if (at != null) {
                    objective(f, at, e.optional());
                }
            }
        }
        for (InteractableInfo i : ClientInteractions.all()) {
            if (i.marker() && i.enabled() && !i.id().startsWith("downed/") && shown.add(i.id())) { // CrewPanel marks teammates
                Vec3 at = ClientInteractions.centre(i, f.partial());
                if (at != null) {
                    objective(f, at, false);
                }
            }
        }
    }

    private static void objective(HudFrame f, Vec3 at, boolean optional) {
        double distance = at.distanceTo(f.player().getEyePosition(f.partial()));
        // The prompt takes over within reach.
        float near = Mth.clamp((float) (distance - 2.2) / 1.6F, 0, 1);
        if (near > 0) {
            draw(f, at, Icon.MARKER, 10, optional ? Palette.DIM : Palette.AMBER, near * (optional ? 0.7F : 0.92F) * f.story(), distance, null);
        }
    }

    /** Draws an icon at a world position. Off screen it waits at the edge with an arrow showing which way to turn. */
    static void draw(HudFrame f, Vec3 at, Icon icon, float units, int color, float alpha, double distance, String label) {
        Canvas c = f.c();
        Projection.Point p = Projection.of(at);
        int size = c.u(units);
        float x = p.x() * c.w;
        float y = p.y() * c.h;
        boolean on = p.visible(0.03F);
        float angle = 0;
        if (!on) {
            float dx = (p.x() - 0.5F) * c.w;
            float dy = (p.y() - 0.5F) * c.h;
            if (!p.front() && Math.abs(dx) < c.w * 0.05F) {
                dy = c.h * 0.5F; // directly behind: keep it at the bottom instead of letting it jump about
            }
            float rx = c.w * 0.44F;
            float ry = c.h * 0.36F;
            float s = 1 / Mth.sqrt(dx * dx / (rx * rx) + dy * dy / (ry * ry) + 1.0E-6F);
            x = c.w * 0.5F + dx * s;
            y = c.h * 0.5F + dy * s;
            angle = (float) Math.atan2(dy, dx);
        }
        // Below the screen, the arrow points down where the distance would be, so the distance goes on top.
        boolean above = !on && Mth.sin(angle) > 0.4F;
        // Never through a line of text: stand on top of what is low on the screen, and give way to what is in the middle.
        for (Zones.Zone zone; (zone = Zones.at(x, y + size * 0.5F, size)) != null; ) {
            if (zone.y0() < c.h * 0.6F) {
                return;
            }
            y = zone.y0() - size * 1.7F;
        }
        if (!on) {
            // Several waiting at the same edge stand above each other.
            boolean moved = true;
            while (moved && y > c.h * 0.2F) {
                moved = false;
                for (float[] o : WAITING) {
                    if (Math.abs(o[0] - x) < size * 2.4F && Math.abs(o[1] - y) < size * 2.3F) {
                        y = o[1] - size * 2.4F;
                        moved = true;
                    }
                }
            }
            WAITING.add(new float[] {x, y});
            float ox = Mth.cos(angle);
            float oy = Mth.sin(angle);
            float tip = size * 1.15F;
            float back = size * 0.72F;
            float half = size * 0.34F;
            int col = Palette.a(color, alpha * 0.9F);
            c.quad(x + ox * tip, y + oy * tip, col, x + ox * back - oy * half, y + oy * back + ox * half, col, x + ox * back, y + oy * back, col,
                x + ox * back + oy * half, y + oy * back - ox * half, col);
        }
        // Quieter near the crosshair, so that a marker never hides what is being aimed at.
        float centre = Mth.sqrt(Mth.square(x - c.w * 0.5F) + Mth.square(y - c.h * 0.5F)) / c.h;
        float old = c.alpha(alpha * (on ? Mth.clamp(0.4F + centre * 5, 0.4F, 1) : 1));
        if (icon == Icon.MARKER) {
            // A dark plate behind the thin outline, for pale walls and compressed video.
            float r = size * 0.62F;
            int plate = Palette.a(Palette.PANEL, 0.62F);
            c.quad(x, y - r, plate, x - r, y, plate, x, y + r, plate, x + r, y, plate);
        }
        c.icon(icon, x, y, size, color);
        int small = c.u(8.5F);
        int top = Math.round(y - size * 0.75F);
        c.centred(Type.BOLD, Math.round(distance) + " m", Math.round(x), above ? top : Math.round(y + size * 0.62F + small), small, Palette.INK, 0);
        if (label != null) {
            c.centred(Type.BOLD, label, Math.round(x), above ? top - Math.round(small * 1.2F) : top, small, color, 0.04F);
        }
        c.alpha(old);
    }
}
