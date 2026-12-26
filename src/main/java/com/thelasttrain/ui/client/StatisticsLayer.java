package com.thelasttrain.ui.client;

import com.thelasttrain.missions.net.StatsPayload;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.level.GameType;

/** The run in numbers, on the left of the picture so that the harbour stays in view. */
final class StatisticsLayer {
    /** Rows of the crew table. */
    private static final int MOST = 6;
    private static final String[] COLUMNS = {"kills", "downs", "revives", "repairs", "upgrades", "distance"};
    @Nullable
    private static StatsPayload stats;
    private static List<StatsPayload.Crew> crew = List.of();
    private static double openedAt;
    private static boolean open;
    private static final Fade SHOW = new Fade();
    private static int ticked;

    private StatisticsLayer() {}

    static void show(StatsPayload p) {
        stats = p;
        crew = p.crew().stream().filter(m -> !camera(m)).limit(MOST).toList();
        open = true;
        openedAt = net.minecraft.Util.getMillis() / 1000.0;
        ticked = 0;
    }

    /** Somebody who only films may have a row, from the time before the camera was switched on. A crew member who films the end has done something. */
    private static boolean camera(StatsPayload.Crew m) {
        ClientPacketListener connection = Minecraft.getInstance().getConnection();
        PlayerInfo info = connection == null ? null : connection.getPlayerInfo(m.id());
        return info != null && info.getGameMode() == GameType.SPECTATOR && m.kills() + m.downs() + m.revives() + m.repairs() + m.upgrades() == 0;
    }

    static void clear() {
        stats = null;
        crew = List.of();
        open = false;
        SHOW.set(0);
    }

    /** Opens or closes the screen again. Returns false when there is nothing to show yet. */
    static boolean toggle() {
        if (stats == null) {
            return false;
        }
        open = !open;
        if (open) {
            openedAt = net.minecraft.Util.getMillis() / 1000.0 - 60; // counted up already
        }
        return true;
    }

    static float story() {
        return 1 - SHOW.value();
    }

    private static String clock(int seconds) {
        return seconds >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
            : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static String t(String key) {
        return I18n.get("stats.lasttrain." + key);
    }

    static void render(HudFrame f, String key) {
        float show = SHOW.to(open && stats != null, 1.1F, 0.5F, f.dt());
        if (show == 0 || stats == null) {
            return;
        }
        Canvas c = f.c();
        float age = (float) (f.now() - openedAt);
        // This page has its own grid: 100 rows down the screen, whatever the GUI scale, because everything must fit at once.
        float g = Math.min(c.h / 100F, c.w / 168F);
        int left = Math.round(c.w * 0.055F);
        int width = Math.round(92 * g);
        int right = left + width;
        float old = c.alpha(show);
        c.gradientX(0, 0, right + 14 * g, c.h, 0xEE050607, 0xD0050607);
        c.gradientX(right + 14 * g, 0, right + 60 * g, c.h, 0xD0050607, 0x00050607);

        float rise = Fade.smooth(age / 1.2F);
        c.alpha(show * rise);
        int title = Math.round(9.2F * g);
        c.text(Type.STENCIL, t("title").toUpperCase(Locale.ROOT), left, Math.round(13.6F * g), title, Palette.INK, 0.05F);
        c.text(Type.BOLD, t("subtitle").toUpperCase(Locale.ROOT), left, Math.round(18.4F * g), Math.round(2.9F * g), Palette.AMBER, 0.2F);
        rule(c, left, right, 21.2F * g, g);

        // The four numbers that sum up the run count up one after the other.
        int upgrades = stats.upgrades().size();
        String[] names = {"time", "distance", "top_speed", "restores"};
        String[] values = {clock(Math.round(stats.seconds() * count(age, 0))),
            String.format(Locale.ROOT, "%.1f km", stats.distance() / 1000 * count(age, 1)),
            Math.round(stats.topSpeed() * 3.6F * count(age, 2)) + " km/h",
            Integer.toString(Math.round(stats.restores() * count(age, 3)))};
        String[] finals = {clock(stats.seconds()), String.format(Locale.ROOT, "%.1f km", stats.distance() / 1000), Math.round(stats.topSpeed() * 3.6F) + " km/h",
            Integer.toString(stats.restores())};
        int figure = Math.round(6.2F * g);
        int caption = Math.round(2.9F * g);
        int[] cells = new int[4];
        int free = width;
        for (int i = 0; i < 4; i++) {
            cells[i] = Math.max(Type.BOLD.width(finals[i], figure), Type.TEXT.width(t(names[i]), caption));
            free -= cells[i];
        }
        int x0 = left;
        for (int i = 0; i < 4; i++) {
            c.alpha(show * Fade.smooth((age - 0.5F - i * 0.25F) / 0.4F));
            c.text(Type.BOLD, values[i], x0, Math.round(29.3F * g), figure, Palette.INK);
            c.text(Type.TEXT, t(names[i]), x0, Math.round(33 * g), caption, Palette.DIM);
            x0 += cells[i] + Math.max(Math.round(2 * g), Math.min(Math.round(9 * g), free / 3));
            if (ticked == i && age > 0.5F + i * 0.25F && age < 30) {
                ticked++;
                Sounds.play("ui.stats_tick", 0.6F, 1);
            }
        }

        // Crew
        c.alpha(show * Fade.smooth((age - 1.8F) / 0.6F));
        float y = 40.5F;
        header(c, t("crew"), left, y, g);
        int[] columns = new int[COLUMNS.length]; // right edges
        float[] share = {0.085F, 0.095F, 0.115F, 0.115F, 0.135F, 0.165F};
        float edge = 1;
        for (int k = COLUMNS.length - 1; k >= 0; k--) {
            columns[k] = left + Math.round(width * edge);
            edge -= share[k];
        }
        int nameRoom = Math.round(width * edge);
        for (int k = 0; k < COLUMNS.length; k++) {
            c.right(Type.TEXT, t(COLUMNS[k]), columns[k], Math.round(y * g), Math.round(2.6F * g), Palette.DIM, 0);
        }
        // Four rows have their full size. More share the same height, so that nothing below moves.
        float row = Math.min(4.1F, 16.4F / Math.max(1, crew.size()));
        y += 0.1F + row;
        for (StatsPayload.Crew m : crew) {
            int size = Math.round(Math.min(3.4F, row * 0.86F) * g);
            c.text(Type.TEXT, fit(m.name(), size, nameRoom), left, Math.round(y * g), size, Palette.INK);
            int[] v = {m.kills(), m.downs(), m.revives(), m.repairs(), m.upgrades(), m.metresOnFoot()};
            for (int k = 0; k < v.length; k++) {
                int column = k;
                boolean best = v[k] > 0 && k != 1 && crew.stream().allMatch(o -> value(o, column) <= v[column]);
                c.right(Type.BOLD, k == 5 ? v[k] + " m" : Integer.toString(v[k]), columns[k], Math.round(y * g), size, best ? Palette.AMBER : Palette.INK, 0);
            }
            y += row;
        }
        y += 4.1F - row; // the next section begins where it does with full rows
        rule(c, left, right, (y - 1.6F) * g, g);

        // Train
        c.alpha(show * Fade.smooth((age - 2.4F) / 0.6F));
        y += 3.4F;
        header(c, t("train"), left, y, g);
        c.right(Type.TEXT, I18n.get("stats.lasttrain.installed", upgrades), right, Math.round(y * g), Math.round(2.9F * g), Palette.DIM, 0);
        y += 5.2F;
        int cell = Math.round(width / 4F - 2 * g);
        for (int i = 0; i < Math.min(4, stats.hull().size()); i++) {
            float hull = Math.clamp(stats.hull().get(i), 0, 1);
            int x = right - (i + 1) * Math.round(width / 4F) + Math.round(2 * g);
            c.icon(Icon.CARRIAGES[i], x + 4 * g, y * g, Math.round(8.5F * g), Palette.health(hull));
            c.text(Type.BOLD, Math.round(hull * 100) + "%", x + Math.round(9.5F * g), Math.round((y + 1.2F) * g), Math.round(3.6F * g), Palette.health(hull));
            c.rect(x, (y + 4) * g, x + cell, (y + 4.7F) * g, 0x40FFFFFF);
            c.rect(x, (y + 4) * g, x + cell * hull, (y + 4.7F) * g, Palette.health(hull));
        }
        y += 7.6F;

        // Decisions
        List<StatsPayload.Choice> choices = stats.choices();
        if (!choices.isEmpty()) {
            c.alpha(show * Fade.smooth((age - 3) / 0.6F));
            rule(c, left, right, (y - 1.8F) * g, g);
            y += 3;
            header(c, t("choices"), left, y, g);
            y += 4.2F;
            int size = Math.round(3 * g);
            boolean compact = choices.size() > 4; // one for every chapter: two columns, the chapter instead of the question
            for (int i = 0; i < Math.min(choices.size(), 8); i++) {
                StatsPayload.Choice ch = choices.get(i);
                String answer = ch.answer().getString();
                if (compact) {
                    int x = left + (i % 2) * width / 2;
                    int base = Math.round((y + i / 2 * 3.7F) * g);
                    // The right column may use the dark margin of the page as well. What is still too long is written smaller, not cut off.
                    int room = width / 2 - Math.round(8 * g) + (i % 2) * Math.round(18 * g);
                    int small = Math.clamp((long) size * room / Math.max(1, Type.TEXT.width(answer, size)), Math.round(2.1F * g), size);
                    c.text(Type.BOLD, CardLayer.numeral(ch.chapter()), x, base, size, Palette.AMBER);
                    c.text(Type.TEXT, fit(answer, small, room), x + Math.round(6 * g), base, small, Palette.INK);
                } else {
                    int room = width - Type.BOLD.width(answer, size) - Math.round(3 * g);
                    int base = Math.round((y + i * 3.7F) * g);
                    c.text(Type.TEXT, fit(ch.question().getString(), size, room), left, base, size, Palette.DIM);
                    c.right(Type.BOLD, answer, right, base, size, Palette.INK, 0);
                }
            }
        }
        c.alpha(show * Fade.smooth((age - 4) / 0.8F));
        c.right(Type.TEXT, I18n.get("stats.lasttrain.close", key), c.w - Math.round(c.w * 0.03F), Math.round(c.h * 0.955F), Math.round(2.9F * g), Palette.INK, 0);
        c.alpha(old);
    }

    private static int value(StatsPayload.Crew m, int column) {
        return switch (column) {
            case 0 -> m.kills();
            case 1 -> m.downs();
            case 2 -> m.revives();
            case 3 -> m.repairs();
            case 4 -> m.upgrades();
            default -> m.metresOnFoot();
        };
    }

    private static float count(float age, int i) {
        return Fade.out((age - 0.5F - i * 0.25F) / 1.1F);
    }

    private static String fit(String s, int size, int room) {
        if (Type.TEXT.width(s, size) <= room) {
            return s;
        }
        while (!s.isEmpty() && Type.TEXT.width(s + "…", size) > room) {
            s = s.substring(0, s.length() - 1);
        }
        return s.stripTrailing() + "…";
    }

    private static void header(Canvas c, String s, int x, float y, float g) {
        c.text(Type.BOLD, s.toUpperCase(Locale.ROOT), x, Math.round(y * g), Math.round(2.9F * g), Palette.AMBER, 0.16F);
    }

    private static void rule(Canvas c, int x0, int x1, float y, float g) {
        c.rect(x0, Math.round(y), x1, Math.round(y) + Math.max(1, Math.round(0.14F * g)), 0x38FFFFFF);
    }
}
