package com.thelasttrain.ui.client;

import java.util.Locale;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** The player's own health at the bottom left, the hotbar while choosing, and what the held item needs you to know at the bottom right. */
final class VitalsPanel {
    private static final Fade HEALTH = new Fade();
    private static final Fade AIR = new Fade();
    private static final Fade HOTBAR = new Fade();
    private static final Fade READOUT = new Fade();
    private static float drawn = 1;
    private static float trail = 1;
    private static float lastHealth = 1;
    private static double hurtAt = -99;
    private static int slot = -1;
    private static int contents;
    private static double choseAt = -99;
    private static ItemStack held = ItemStack.EMPTY;
    private static EquipmentReadouts.Readout readout;

    private VitalsPanel() {}

    static void clear() {
        HEALTH.set(0);
        HOTBAR.set(0);
        READOUT.set(0);
        slot = -1;
        drawn = trail = lastHealth = 1;
    }

    /** The picture's edges darken when health runs low. Drawn first, so that it never tints any text. */
    static void vignette(HudFrame f, boolean down) {
        float health = Math.clamp(f.player().getHealth() / f.player().getMaxHealth(), 0, 1);
        if (!down && health < 0.35F && f.player().isAlive()) {
            float depth = 1 - health / 0.35F;
            f.c().vignette(Palette.a(0xFF5A0A04, (0.45F + 0.4F * depth) * f.pulse(0.72F)), 0.34F + 0.2F * depth);
        }
    }

    /** Returns the top of what it drew, for the crew list above. */
    static int health(HudFrame f) {
        Canvas c = f.c();
        LocalPlayer p = f.player();
        float health = Math.clamp(p.getHealth() / p.getMaxHealth(), 0, 1);
        if (health < lastHealth - 0.001F) {
            hurtAt = f.now();
        }
        lastHealth = health;
        drawn += (health - drawn) * Math.min(1, f.dt() * 12);
        trail = f.now() - hurtAt > 0.6 ? Math.max(drawn, trail - f.dt() * 0.5F) : Math.max(trail, drawn);
        int bottom = c.h - f.margin();
        float show = HEALTH.to(f.peek() || health < 0.995F && (!f.minimal() || health < 0.6F) || f.now() - hurtAt < 4, 0.2F, 0.9F, f.dt());
        if (show > 0) {
            float old = c.alpha(show * f.story());
            int y = bottom - c.u(9);
            int x = f.margin();
            int color = Palette.health(health);
            c.gradientX(0, y - c.u(5), x + c.u(150), bottom + c.u(5), 0xB4000000, 0x00000000);
            c.icon(Icon.MEDICAL, x + c.u(5), y + c.u(4.5F), c.u(11), Palette.a(color, health < 0.35F ? f.pulse(0.5F) : 1));
            int bx = x + c.u(16);
            int w = c.u(96);
            int by = y + c.u(2.5F);
            int h = c.u(4);
            c.rect(bx, by, bx + w, by + h, 0x80000000);
            c.rect(bx, by, bx + Math.round(w * trail), by + h, Palette.a(Palette.RED, 0.85F));
            c.rect(bx, by, bx + Math.round(w * drawn), by + h, color);
            int notch = Math.max(1, c.u(0.6F));
            for (int i = 1; i < 5; i++) {
                int nx = bx + w * i / 5;
                c.rect(nx, by, nx + notch, by + h, 0xB0000000);
            }
            int armor = p.getArmorValue();
            if (armor > 0) {
                c.rect(bx, by + h + c.u(1), bx + Math.round(w * Math.min(1, armor / 20F)), by + h + c.u(2), Palette.COLD);
            }
            c.alpha(old);
        }
        int top = bottom - Math.round(c.u(18) * show);
        float air = Math.clamp(p.getAirSupply() / (float) p.getMaxAirSupply(), 0, 1);
        float airShow = AIR.to(air < 1, 0.2F, 0.6F, f.dt());
        if (airShow > 0) {
            float old = c.alpha(airShow * f.story());
            int w = c.u(90);
            int x = c.w / 2 - w / 2;
            int y = c.h / 2 + c.u(56);
            c.rect(x, y, x + w, y + c.u(3), 0x80000000);
            c.rect(x, y, x + Math.round(w * air), y + c.u(3), air < 0.3F ? Palette.RED : Palette.COLD);
            c.alpha(old);
        }
        return top;
    }

    /** The hotbar slides up while the player is choosing and then leaves. */
    static void hotbar(HudFrame f) {
        Canvas c = f.c();
        Inventory inv = f.player().getInventory();
        int sum = 1;
        for (int i = 0; i < 9; i++) {
            ItemStack s = inv.items.get(i);
            sum = sum * 31 + net.minecraft.core.registries.BuiltInRegistries.ITEM.getId(s.getItem());
        }
        if (slot != inv.selected || contents != sum) {
            choseAt = slot < 0 ? choseAt : f.now();
            slot = inv.selected;
            contents = sum;
        }
        float show = HOTBAR.to(f.now() - choseAt < 2.2 || f.peek(), 0.16F, 0.35F, f.dt()) * (f.story() > 0.5F ? 1 : 0);
        if (show == 0) {
            return;
        }
        int cell = c.u(21);
        int gap = c.u(1.5F);
        int width = cell * 9 + gap * 8;
        int x0 = (c.w - width) / 2;
        int rise = cell + c.u(7);
        int y = c.h - Math.round(rise * show);
        f.bottom().used = Math.max(f.bottom().used, Math.round(rise * show));
        Zones.claim(x0, y, x0 + width, c.h);
        ItemStack off = f.player().getOffhandItem();
        for (int i = off.isEmpty() ? 0 : -1; i < 9; i++) {
            int x = i < 0 ? x0 - cell - c.u(8) : x0 + i * (cell + gap);
            boolean on = i == inv.selected;
            ItemStack s = i < 0 ? off : inv.items.get(i);
            c.rect(x, y, x + cell, y + cell, on ? 0xD0181B1C : s.isEmpty() ? 0x58000000 : 0x98000000);
            if (on) {
                c.rect(x, y + cell - c.u(1.5F), x + cell, y + cell, Palette.AMBER);
            }
            if (!s.isEmpty()) {
                int size = c.u(16);
                c.item(s, x + (cell - size) / 2, y + (cell - size) / 2, size, true);
            }
        }
    }

    static void equipment(HudFrame f) {
        Canvas c = f.c();
        ItemStack now = f.player().getMainHandItem();
        EquipmentReadouts.Readout r = now.isEmpty() ? null : EquipmentReadouts.of(now, f.player());
        if (r != null || !now.isEmpty()) { // empty hands keep the last numbers while they fade out
            readout = r;
        }
        if (!now.isEmpty()) {
            held = now;
        }
        boolean naming = !now.isEmpty() && f.now() - choseAt < 2.2;
        float show = READOUT.to(r != null || naming, 0.18F, 0.4F, f.dt()) * f.story();
        if (show == 0) {
            if (r == null) {
                readout = null;
            }
            return;
        }
        float old = c.alpha(show);
        int right = c.w - f.margin();
        int bottom = c.h - f.margin();
        String name = held.getHoverName().getString();
        int size = c.u(11);
        c.gradientX(right - c.u(140), bottom - c.u(38), c.w, bottom + c.u(5), 0x00000000, 0xB4000000);
        if (readout == null) {
            c.right(Type.TEXT, name, right, bottom - c.u(1), size, Palette.INK, 0);
            c.alpha(old);
            return;
        }
        int color = readout.warning() ? Palette.RED : Palette.INK;
        int y = bottom;
        if (readout.level() >= 0) {
            int w = c.u(70);
            c.rect(right - w, y - c.u(3), right, y, 0x80000000);
            c.rect(right - w, y - c.u(3), right - w + Math.round(w * Math.clamp(readout.level(), 0, 1)), y, color);
            y -= c.u(7);
        }
        if (!readout.main().isEmpty()) {
            int x = right;
            if (!readout.side().isEmpty()) {
                int s = c.u(13);
                x -= Type.TEXT.width(readout.side(), s);
                c.text(Type.TEXT, readout.side(), x, y, s, Palette.DIM);
                x -= c.u(5);
                c.rect(x - Math.max(1, c.u(0.7F)), y - c.u(17), x, y, Palette.a(Palette.DIM, 0.5F));
                x -= c.u(5);
            }
            c.right(Type.BOLD, readout.main(), x, y, c.u(27), Palette.a(color, readout.warning() ? f.pulse(0.6F) : 1), 0);
            y -= c.u(23);
        }
        String line = readout.note() != null ? readout.note().getString().toUpperCase(Locale.ROOT) : name;
        c.right(readout.note() != null ? Type.BOLD : Type.TEXT, line, right, y - c.u(1), readout.note() != null ? c.u(9.5F) : size,
            readout.note() != null ? Palette.AMBER : Palette.DIM, readout.note() != null ? 0.08F : 0);
        c.alpha(old);
    }
}
