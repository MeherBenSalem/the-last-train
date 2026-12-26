package com.thelasttrain.ui.client;

import com.thelasttrain.LastTrain;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/** Redraws vanilla boss bars in the HUD's style, so any module can use an ordinary boss event. */
@EventBusSubscriber(modid = LastTrain.MOD_ID, value = Dist.CLIENT)
final class BossBars {
    private static final Map<UUID, Float> TRAIL = new HashMap<>();
    private static final float WIDTH = 190;
    private static double drawnAt = -99;

    private BossBars() {}

    static void clear() {
        TRAIL.clear();
        drawnAt = -99;
    }

    /** Where the bars begin, in pixels from the left: the objectives end before it. The right edge of the screen when there is no bar. */
    static int left(Canvas c) {
        return Util.getMillis() / 1000.0 - drawnAt < 0.3 ? c.w / 2 - c.u(WIDTH) / 2 : c.w;
    }

    @SubscribeEvent
    static void draw(CustomizeGuiOverlayEvent.BossEventProgress event) {
        if (!Hud.active()) {
            return;
        }
        event.setCanceled(true);
        drawnAt = Util.getMillis() / 1000.0;
        LerpingBossEvent boss = event.getBossEvent();
        float health = Math.clamp(boss.getProgress(), 0, 1);
        float trail = TRAIL.merge(boss.getId(), health, (was, now) -> Math.max(now, was - Hud.dt() * 0.22F));
        try (Canvas c = Hud.canvas(event.getGuiGraphics())) {
            c.alpha(Hud.story());
            int step = c.u(30);
            // Vanilla counts down the screen from 12 units; each bar adds its own increment.
            int index = Math.max(0, (event.getY() - 12) / 30);
            event.setIncrement(30);
            int w = c.u(WIDTH);
            int x = c.w / 2 - w / 2;
            int y = Hud.margin(c) + index * step;
            String name = boss.getName().getString().toUpperCase(Locale.ROOT);
            c.gradientX(x - c.u(50), y - c.u(4), c.w / 2F, y + c.u(24), 0x00000000, 0x90000000);
            c.gradientX(c.w / 2F, y - c.u(4), x + w + c.u(50), y + c.u(24), 0x90000000, 0x00000000);
            c.centred(Type.STENCIL, name, c.w / 2, y + c.u(11), c.u(14.5F), Palette.INK, 0.14F);
            int by = y + c.u(16);
            int h = c.u(4);
            int color = color(boss.getColor());
            c.rect(x, by, x + w, by + h, 0xA0000000);
            c.rect(x, by, x + Math.round(w * trail), by + h, Palette.a(Palette.INK, 0.55F));
            c.rect(x, by, x + Math.round(w * health), by + h, color);
            int parts = switch (boss.getOverlay()) {
                case PROGRESS -> 1;
                case NOTCHED_6 -> 6;
                case NOTCHED_10 -> 10;
                case NOTCHED_12 -> 12;
                case NOTCHED_20 -> 20;
            };
            int notch = Math.max(1, c.u(1));
            for (int i = 1; i < parts; i++) {
                c.rect(x + w * i / parts, by, x + w * i / parts + notch, by + h, 0xD0000000);
            }
        }
    }

    private static int color(BossEvent.BossBarColor color) {
        return switch (color) {
            case GREEN -> 0xFF9ACB52;
            case YELLOW -> Palette.AMBER;
            case BLUE, PURPLE -> Palette.COLD;
            case WHITE -> Palette.INK;
            case RED, PINK -> Palette.RED;
        };
    }
}
