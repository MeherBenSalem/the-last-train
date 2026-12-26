package com.thelasttrain.cinematics.client;

import com.thelasttrain.core.Anchors;
import com.thelasttrain.train.client.ClientTrain;
import com.thelasttrain.ui.client.Canvas;
import com.thelasttrain.ui.client.PanelScreen;
import com.thelasttrain.ui.client.Palette;
import com.thelasttrain.ui.client.Type;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;

/** The camera panel: paths and their keyframes, places to film from, the world's light and weather, the camera, and the keys. */
final class StudioScreen extends PanelScreen {
    /** Flying speeds, in metres a second. */
    private static final float[] SPEEDS = {0.25F, 0.5F, 1, 1.5F, 2, 3, 4, 6, 8, 11, 15, 20, 28, 40, 60, 90, 120};
    private static int page;
    private static int file;
    /** The saved path whose delete button has been pressed once. */
    private String doomed = "";

    StudioScreen() {
        super(null, "studio.lasttrain.", "path", "places", "world", "camera", "keys");
    }

    @Override
    protected int page() {
        return page;
    }

    @Override
    protected void setPage(int next) {
        page = next;
        doomed = "";
    }

    @Override
    protected KeyMapping key() {
        return StudioKeys.PANEL;
    }

    @Override
    protected void build() {
        switch (page) {
            case 0 -> path();
            case 1 -> places();
            case 2 -> world();
            case 3 -> camera();
            default -> {
                info(word("key.move"), String.join(" ", name("key.forward"), name("key.left"), name("key.back"), name("key.right")));
                info(word("key.height"), name("key.jump") + " / " + name("key.sneak"));
                info(word("key.fast"), name("key.sprint"));
                info(word("key.wheel_speed"), word("key.wheel"));
                info(word("key.wheel_lens"), word("key.alt_wheel"));
                for (KeyMapping k : StudioKeys.ALL) {
                    info(I18n.get(k.getName()), k.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT));
                }
                info(I18n.get("key.lasttrain.hide_hud"), com.thelasttrain.ui.client.Keys.HIDE.getTranslatedKeyMessage().getString().toUpperCase(Locale.ROOT));
            }
        }
    }

    private static String name(String key) {
        for (KeyMapping k : net.minecraft.client.Minecraft.getInstance().options.keyMappings) {
            if (k.getName().equals(key)) {
                return k.getTranslatedKeyMessage().getString();
            }
        }
        return "";
    }

    // ------------------------------------------------------------------ pages

    private void path() {
        CameraPath p = PathPlayer.path;
        List<String> saved = CameraPath.saved();
        file = saved.isEmpty() ? -1 : Mth.clamp(file, 0, saved.size() - 1);
        text("name", () -> p.name, s -> p.name = s.toLowerCase(Locale.ROOT));
        buttons("path", () -> true, i -> {
            switch (i) {
                case 0 -> {
                    onClose();
                    Studio.playNow();
                }
                case 1 -> save();
                default -> {
                    PathPlayer.open(new CameraPath(Studio.freshName("path")));
                    refresh();
                }
            }
        }, "path.play", "path.save", "path.new");
        choice("saved", saved.size(), () -> file, v -> {
            file = v;
            doomed = "";
            refresh();
        }, saved::get);
        String chosen = file < 0 ? "" : saved.get(file);
        buttons("saved_do", () -> !chosen.isEmpty(), i -> {
            if (i == 0) {
                open(chosen);
            } else if (doomed.equals(chosen)) {
                try {
                    Files.deleteIfExists(CameraPath.folder().resolve(chosen + ".json"));
                    Viewfinder.notice(I18n.get("studio.lasttrain.path_deleted", chosen));
                } catch (IOException e) {
                    Viewfinder.notice(word("path_failed"));
                }
                doomed = "";
            } else {
                doomed = chosen;
            }
            refresh();
        }, "saved.open", doomed.equals(chosen) && !chosen.isEmpty() ? "saved.sure" : "saved.delete");
        choice("key", p.keys.size(), () -> PathPlayer.selected, i -> {
            PathPlayer.select(i, Studio.partial());
            refresh();
        }, i -> (i + 1) + " / " + p.keys.size());
        int at = PathPlayer.selected;
        boolean one = at >= 0 && at < p.keys.size();
        int least = one && at > 0 ? Mth.ceil(p.keys.get(at - 1).time() * 10) + 1 : 0;
        slider("key_time", least, least + 300, 1, () -> one ? Math.round(p.keys.get(at).time() * 10) : 0, v -> p.retime(at, v / 10F),
            v -> String.format(Locale.ROOT, "%.1f s", v / 10F), null, () -> one && at > 0);
        choice("ease", one ? CameraPath.Ease.values().length : 0, () -> one ? p.keys.get(at).ease().ordinal() : -1,
            i -> p.replace(at, p.keys.get(at).with(CameraPath.Ease.values()[i])), i -> word("ease." + CameraPath.Ease.values()[i].name().toLowerCase(Locale.ROOT)));
        buttons("key_do", () -> true, i -> {
            switch (i) {
                case 0 -> {
                    if (!PathPlayer.addKey(Studio.partial())) {
                        Viewfinder.notice(word("needs_train"));
                    }
                }
                case 1 -> PathPlayer.replaceKey(Studio.partial());
                default -> PathPlayer.removeKey();
            }
            refresh();
        }, "key_do.add", "key_do.replace", "key_do.remove");
        choice("path_aim", 5, () -> p.aim + 1, v -> p.aim = v - 1, v -> v == 0 ? word("path_aim.keys") : Studio.frameName(v - 1));
        options("path_clock", 2, () -> p.gameTime ? 1 : 0, v -> p.gameTime = v == 1, v -> word("path_clock." + v));
    }

    private void save() {
        try {
            if (PathPlayer.path.keys.size() < 2) {
                Viewfinder.notice(word("needs_keys"));
                return;
            }
            PathPlayer.path.save();
            Viewfinder.notice(I18n.get("studio.lasttrain.path_saved", PathPlayer.path.name));
            file = CameraPath.saved().indexOf(PathPlayer.path.name);
        } catch (IOException e) {
            com.thelasttrain.LastTrain.LOG.error("Could not save the camera path", e);
            Viewfinder.notice(word("path_failed"));
        }
        refresh();
    }

    private void open(String name) {
        try {
            PathPlayer.open(CameraPath.load(name));
            PathPlayer.select(0, Studio.partial());
        } catch (IOException e) {
            Viewfinder.notice(I18n.get("studio.lasttrain.no_path", name));
        }
    }

    private void places() {
        buttons("mark", () -> true, i -> {
            Bookmarks.addHere();
            refresh();
        }, "mark.add");
        for (Bookmarks.Bookmark b : List.copyOf(Bookmarks.own())) {
            buttons(b.name(), I18n.get("studio.lasttrain.own_place", Studio.frameName(b.frame())), () -> CameraRig.available(b.frame()), i -> {
                if (i == 0) {
                    Bookmarks.go(b);
                } else {
                    Bookmarks.remove(b);
                    refresh();
                }
            }, "place.go", "place.remove");
        }
        for (Anchors.Anchor a : Bookmarks.built()) {
            buttons(a.name(), word("map_place"), () -> true, i -> {
                Bookmarks.go(a.name());
                if (i == 1) {
                    Photo.order(a.name(), 0, 0);
                }
            }, "place.go", "place.picture");
        }
    }

    private void world() {
        slider("time", -1, 47, 1, () -> StudioWorld.time() < 0 ? -1 : Math.floorMod(StudioWorld.time() + 6000, 24000) / 500,
            v -> StudioWorld.setTime(v < 0 ? -1 : Math.floorMod(v * 500 - 6000, 24000)),
            v -> v < 0 ? word("unchanged") : String.format(Locale.ROOT, "%02d:%02d", v / 2, v % 2 * 30), null);
        choice("weather", 4, () -> StudioWorld.weather().ordinal(), v -> StudioWorld.setWeather(StudioWorld.Weather.values()[v]),
            v -> v == 0 ? word("unchanged") : word("weather." + StudioWorld.Weather.values()[v].name().toLowerCase(Locale.ROOT)));
        slider("fog", 10, 300, 10, () -> Math.round(StudioWorld.fogDistance() * 100), v -> StudioWorld.setFog(v / 100F), v -> v + "%", () -> 100);
        buttons("world_reset", () -> true, i -> StudioWorld.reset(), "world_reset.action");
        options("slow", 2, () -> Studio.slow() ? 1 : 0, v -> Studio.setSlow(v == 1), v -> word(v == 1 ? "on" : "off"));
        slider("slow_rate", 5, 100, 5, () -> Math.round(Studio.slowRate * 100), v -> {
            Studio.slowRate = v / 100F;
            if (Studio.slow()) {
                Studio.setSlow(true);
            }
        }, v -> v + "%", null);
    }

    private void camera() {
        slider("fly", 0, SPEEDS.length - 1, 1, () -> {
            int best = 0;
            for (int i = 1; i < SPEEDS.length; i++) {
                if (Math.abs(SPEEDS[i] - CameraRig.speed) < Math.abs(SPEEDS[best] - CameraRig.speed)) {
                    best = i;
                }
            }
            return best;
        }, v -> CameraRig.speed = SPEEDS[v], v -> Viewfinder.speed(CameraRig.speed), null);
        slider("smoothing", 0, 200, 10, () -> Math.round(CameraRig.smoothing * 100), v -> CameraRig.smoothing = v / 100F, v -> v == 0 ? word("off") : v + "%", () -> 50);
        slider("lens", 3, 130, 1, () -> Math.round(CameraRig.fov()), v -> CameraRig.setFov(v), v -> v + "°", () -> 70);
        slider("roll", -90, 90, 1, () -> Math.round(CameraRig.roll()), v -> CameraRig.setRoll(v), v -> v + "°", () -> 0);
        choice("frame", ClientTrain.get() == null ? 1 : 5, () -> CameraRig.frame() + 1, v -> CameraRig.setFrame(v - 1, Studio.partial()),
            v -> Studio.frameName(v - 1));
        options("guides", 2, () -> Studio.guides ? 1 : 0, v -> Studio.guides = v == 1, v -> word(v == 1 ? "on" : "off"));
        options("overlays", 2, () -> Studio.overlays ? 1 : 0, v -> Studio.overlays = v == 1, v -> word(v == 1 ? "on" : "off"));
        options("size", 4, () -> Photo.size.ordinal(), v -> Photo.size = Photo.Size.values()[v], v -> Photo.Size.values()[v].label());
        buttons("picture", () -> true, i -> Photo.now(), "picture.take");
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        try (Canvas c = new Canvas(g, 1)) {
            Viewfinder.message(c, true);
        }
    }

    @Override
    protected void extra(Canvas c, String key, int x, int y, int width) {
        if (page == 0 && !PathPlayer.path.keys.isEmpty()) {
            CameraPath p = PathPlayer.path;
            String[] facts = {I18n.get("studio.lasttrain.fact.keys", p.keys.size()), I18n.get("studio.lasttrain.fact.length", String.format(Locale.ROOT, "%.1f", p.length())),
                I18n.get("studio.lasttrain.fact.frame", Studio.frameName(p.frame))};
            for (String line : facts) {
                c.text(Type.TEXT, line, x, y, px(10), Palette.AMBER);
                y += px(12);
            }
        }
    }
}
