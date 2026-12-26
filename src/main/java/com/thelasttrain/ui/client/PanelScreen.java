package com.thelasttrain.ui.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * A panel on the left with pages of labelled controls, and an explanation of the selected one beside it. The game stays visible, so that
 * each change can be judged at once. Works with the mouse or with the keyboard alone.
 */
public abstract class PanelScreen extends Screen {
    private static final int ROW = 16;
    private static final int FIRST = 55;
    private static final int LEFT = 18;
    protected static final int RIGHT = 272;
    private static final int CONTROL = 124;
    private static final int VALUE = 40;

    private enum Kind {
        /** A bar with a value beside it. */
        SLIDER,
        /** Named options side by side, one of them chosen. */
        OPTIONS,
        /** Things to do. */
        BUTTONS,
        /** One name out of a long list, with arrows. */
        CHOICE,
        TEXT, INFO
    }

    private record Row(Kind kind, String label, String about, int min, int max, int step, IntSupplier get, IntConsumer set, IntFunction<String> text,
                       @Nullable IntSupplier mark, BooleanSupplier usable, @Nullable Supplier<String> read, @Nullable Consumer<String> write) {}

    @Nullable
    private final Screen parent;
    private final String prefix;
    private final String[] pages;
    private final List<Row> rows = new ArrayList<>();
    private int focus;
    private int scroll;
    /** The button the keyboard is on, within the focused row. */
    private int button;
    @Nullable
    private Row dragging;
    private float k = 1;
    private int top;
    private int visible = 9;
    private long opened;

    protected PanelScreen(@Nullable Screen parent, String prefix, String... pages) {
        super(Component.translatable(prefix + "title"));
        this.parent = parent;
        this.prefix = prefix;
        this.pages = pages;
    }

    // ------------------------------------------------------------------ for subclasses

    /** The open page, remembered by the subclass between visits. */
    protected abstract int page();

    protected abstract void setPage(int page);

    /** Adds the rows of the open page. */
    protected abstract void build();

    /** Draws below the explanation. {@code key} is the label of the selected row. */
    protected void extra(Canvas c, String key, int x, int y, int width) {}

    /** Whether the HUD stays on screen behind this page. */
    boolean showsHud() {
        return false;
    }

    protected String word(String key) {
        return I18n.get(prefix + key);
    }

    /** Rebuilds the rows, after something that adds or removes some. */
    protected void refresh() {
        rows.clear();
        dragging = null;
        build();
        focus = Mth.clamp(focus, 0, rows.size() - 1);
    }

    private String about(String key) {
        return I18n.exists(prefix + key + ".about") ? word(key + ".about") : "";
    }

    protected void slider(String key, int min, int max, int step, IntSupplier get, IntConsumer set, IntFunction<String> text, @Nullable IntSupplier mark,
        BooleanSupplier usable) {
        rows.add(new Row(Kind.SLIDER, word(key), about(key), min, max, step, get, set, text, mark, usable, null, null));
    }

    protected void slider(String key, int min, int max, int step, IntSupplier get, IntConsumer set, IntFunction<String> text, @Nullable IntSupplier mark) {
        slider(key, min, max, step, get, set, text, mark, () -> true);
    }

    protected void options(String key, int count, IntSupplier get, IntConsumer set, IntFunction<String> text) {
        rows.add(new Row(Kind.OPTIONS, word(key), about(key), 0, count - 1, 1, get, set, text, null, () -> true, null, null));
    }

    protected void toggle(String key, BooleanSupplier get, Consumer<Boolean> set) {
        options(key, 2, () -> get.getAsBoolean() ? 1 : 0, v -> set.accept(v == 1), v -> word(v == 1 ? "on" : "off"));
    }

    /** @param names translation keys of the buttons, without the prefix */
    protected void buttons(String label, String about, BooleanSupplier usable, IntConsumer press, String... names) {
        rows.add(new Row(Kind.BUTTONS, label, about, 0, names.length - 1, 1, () -> -1, press, i -> word(names[i]), null, usable, null, null));
    }

    protected void buttons(String key, BooleanSupplier usable, IntConsumer press, String... names) {
        buttons(word(key), about(key), usable, press, names);
    }

    protected void choice(String key, int count, IntSupplier get, IntConsumer set, IntFunction<String> text) {
        rows.add(new Row(Kind.CHOICE, word(key), about(key), 0, count - 1, 1, get, set, text, null, () -> count > 0, null, null));
    }

    protected void text(String key, Supplier<String> read, Consumer<String> write) {
        rows.add(new Row(Kind.TEXT, word(key), about(key), 0, 0, 1, () -> 0, v -> {}, v -> "", null, () -> true, read, write));
    }

    protected void info(String label, String value) {
        rows.add(new Row(Kind.INFO, label, "", 0, 0, 1, () -> 0, v -> {}, v -> value, null, () -> true, null, null));
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        refresh();
        if (opened == 0) {
            opened = net.minecraft.Util.getMillis();
        }
    }

    protected int px(double units) {
        return (int) Math.round(units * k);
    }

    private int rowTop(int i) {
        return top + px(FIRST + (i - scroll) * ROW);
    }

    private double scaled(double v) {
        return v * Minecraft.getInstance().getWindow().getGuiScale();
    }

    private int rowAt(double x, double y) {
        for (int i = scroll; i < Math.min(rows.size(), scroll + visible); i++) {
            if (x >= 0 && x < px(RIGHT + 8) && y >= rowTop(i) && y < rowTop(i + 1)) {
                return i;
            }
        }
        return -1;
    }

    private int pageAt(double x, double y) {
        if (y < top + px(33) || y > top + px(52)) {
            return -1;
        }
        int at = px(LEFT);
        for (int i = 0; i < pages.length; i++) {
            int w = Type.BOLD.width(title(i), px(10), 0.1F);
            if (x >= at - px(5) && x < at + w + px(7)) {
                return i;
            }
            at += w + px(13);
        }
        return -1;
    }

    private String title(int i) {
        return word("page." + pages[i]).toUpperCase(Locale.ROOT);
    }

    private void keepInView() {
        scroll = Mth.clamp(scroll, Math.max(0, focus - visible + 1), focus);
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - visible));
    }

    /** Edges of the options of a row in pixels, each as wide as its text needs. One more than there are options. */
    private int[] edges(Row r) {
        int x0 = px(RIGHT - CONTROL);
        int n = r.max - r.min + 1;
        int[] e = new int[n + 1];
        int[] widths = new int[n];
        int total = 0;
        for (int i = 0; i < n; i++) {
            widths[i] = Type.BOLD.width(r.text.apply(r.min + i), px(9.5));
            total += widths[i];
        }
        int pad = (px(CONTROL) - total) / n;
        e[0] = x0;
        for (int i = 0; i < n; i++) {
            e[i + 1] = e[i] + widths[i] + pad;
        }
        e[n] = px(RIGHT);
        return e;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        if (minecraft.level == null) {
            renderPanorama(g, partial);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        try (Canvas c = new Canvas(g, 1)) {
            k = c.k;
            int units = (int) (c.h / k);
            top = Math.max(0, px((units - 225) * 0.25));
            visible = Math.max(4, (units - (int) (top / k) - FIRST - 13) / ROW);
            keepInView();
            double mx = scaled(mouseX);
            double my = scaled(mouseY);
            c.alpha(Fade.out((net.minecraft.Util.getMillis() - opened) / 220F));
            int edge = px(RIGHT + 130);
            c.rect(0, 0, px(RIGHT + 8), c.h, showsHud() ? 0xFF0A0C0D : 0xF20A0C0D);
            c.gradientX(px(RIGHT + 8), 0, edge, c.h, 0xE00A0C0D, 0xB00A0C0D);
            c.gradientX(edge, 0, edge + px(70), c.h, 0xB00A0C0D, 0x00000000);
            c.text(Type.STENCIL, word("title").toUpperCase(Locale.ROOT), px(LEFT), top + px(27), px(21), Palette.INK, 0.05F);

            int at = px(LEFT);
            int over = pageAt(mx, my);
            for (int i = 0; i < pages.length; i++) {
                int w = c.text(Type.BOLD, title(i), at, top + px(45), px(10), i == page() ? Palette.AMBER : i == over ? Palette.INK : Palette.DIM, 0.1F);
                if (i == page()) {
                    c.rect(at, top + px(49.5), at + w, top + px(51), Palette.AMBER);
                }
                at += w + px(13);
            }
            c.rect(px(LEFT), top + px(51), px(RIGHT), top + px(51) + Math.max(1, px(0.5)), 0x40FFFFFF);
            int last = Math.min(rows.size(), scroll + visible);
            for (int i = scroll; i < last; i++) {
                draw(c, rows.get(i), rowTop(i), i == focus, mx, my);
            }
            if (rows.size() > visible) {
                int y0 = rowTop(scroll);
                int length = px(visible * ROW);
                int bar = Math.max(px(10), length * visible / rows.size());
                int by = y0 + (length - bar) * scroll / (rows.size() - visible);
                c.rect(px(RIGHT + 4), y0, px(RIGHT + 5.5), y0 + length, 0x28FFFFFF);
                c.rect(px(RIGHT + 4), by, px(RIGHT + 5.5), by + bar, Palette.DIM);
            }
            side(c);
            c.text(Type.TEXT, word("keys"), px(LEFT), rowTop(last) + px(12), px(9), Palette.FAINT);
        }
    }

    private void draw(Canvas c, Row r, int y, boolean focused, double mx, double my) {
        int h = px(ROW);
        int cy = y + h / 2;
        boolean usable = r.usable.getAsBoolean();
        if (focused) {
            c.gradientX(0, y, px(RIGHT + 8), y + h, 0x40F5A63C, 0x10F5A63C);
            c.rect(0, y, px(2), y + h, Palette.AMBER);
        }
        float old = c.alpha(usable ? c.alpha() : c.alpha() * 0.35F);
        int size = px(11.5);
        c.text(Type.TEXT, fit(Type.TEXT, r.label, size, px(RIGHT - CONTROL - LEFT - 5)), px(LEFT), cy + Math.round(size * 0.34F), size, focused ? Palette.INK : Palette.DIM);
        int x0 = px(RIGHT - CONTROL);
        int x1 = px(RIGHT);
        int small = px(9.5);
        int base = cy + Math.round(small * 0.34F);
        boolean inside = usable && my >= y && my < y + h;
        switch (r.kind) {
            case OPTIONS, BUTTONS -> {
                int[] e = edges(r);
                for (int i = 0; i < e.length - 1; i++) {
                    int a = e[i];
                    int b = e[i + 1] - (i == e.length - 2 ? 0 : px(1.5));
                    boolean on = r.kind == Kind.OPTIONS && r.get.getAsInt() == r.min + i;
                    boolean hover = inside && mx >= a && mx < b || r.kind == Kind.BUTTONS && focused && i == button;
                    c.rect(a, y + px(2), b, y + h - px(2), on ? 0x50F5A63C : hover ? 0x40FFFFFF : 0x1CFFFFFF);
                    if (on) {
                        c.rect(a, y + h - px(3.2), b, y + h - px(2), Palette.AMBER);
                    }
                    c.centred(Type.BOLD, r.text.apply(r.min + i), (a + b) / 2, base, small, on || hover ? Palette.INK : Palette.DIM, 0);
                }
            }
            case CHOICE -> {
                c.rect(x0, y + px(2), x1, y + h - px(2), 0x1CFFFFFF);
                int arrow = px(3.5);
                int left = inside && mx >= x0 && mx < (x0 + x1) / 2 ? Palette.AMBER : Palette.DIM;
                int right = inside && mx >= (x0 + x1) / 2 && mx < x1 ? Palette.AMBER : Palette.DIM;
                c.quad(x0 + px(4), cy, left, x0 + px(4) + arrow, cy - arrow, left, x0 + px(4) + arrow, cy, left, x0 + px(4) + arrow, cy + arrow, left);
                c.quad(x1 - px(4), cy, right, x1 - px(4) - arrow, cy + arrow, right, x1 - px(4) - arrow, cy, right, x1 - px(4) - arrow, cy - arrow, right);
                int v = r.get.getAsInt();
                String s = r.max < 0 || v < 0 ? word("none") : r.text.apply(v);
                c.centred(Type.BOLD, fit(Type.BOLD, s, small, px(CONTROL - 24)), (x0 + x1) / 2, base, small, Palette.INK, 0);
            }
            case TEXT -> {
                c.rect(x0, y + px(2), x1, y + h - px(2), focused ? 0x40FFFFFF : 0x1CFFFFFF);
                String s = r.read.get();
                int w = c.text(Type.BOLD, s, x0 + px(5), base, small, Palette.INK);
                if (focused && net.minecraft.Util.getMillis() / 450 % 2 == 0) {
                    c.rect(x0 + px(6) + w, cy - px(4.5), x0 + px(6) + w + Math.max(1, px(0.8)), cy + px(4.5), Palette.AMBER);
                }
            }
            case INFO -> c.right(Type.BOLD, r.text.apply(0), x1, base, small, Palette.INK, 0);
            case SLIDER -> {
                int value = r.get.getAsInt();
                int end = x1 - px(VALUE);
                float t = Mth.clamp((value - r.min) / (float) (r.max - r.min), 0, 1);
                int bar = px(1.5);
                int knob = x0 + Math.round((end - x0) * t);
                c.rect(x0, cy - bar, end, cy + bar, 0x38FFFFFF);
                c.rect(x0, cy - bar, knob, cy + bar, focused ? Palette.AMBER : Palette.DIM);
                if (r.mark != null) {
                    int m = x0 + Math.round((end - x0) * (r.mark.getAsInt() - r.min) / (float) (r.max - r.min));
                    c.rect(m - Math.max(1, px(0.5)), cy + px(3), m + Math.max(1, px(0.5)), cy + px(5.5), Palette.DIM);
                }
                c.rect(knob - px(1.5), cy - px(4.5), knob + px(1.5), cy + px(4.5), Palette.INK);
                c.right(Type.BOLD, r.text.apply(value), x1, cy + Math.round(px(10) * 0.34F), px(10), Palette.INK, 0);
            }
        }
        c.alpha(old);
    }

    private static String fit(Type type, String s, int size, int room) {
        if (type.width(s, size) <= room) {
            return s;
        }
        while (!s.isEmpty() && type.width(s + "…", size) > room) {
            s = s.substring(0, s.length() - 1);
        }
        return s.stripTrailing() + "…";
    }

    /** What the selected row does. */
    private void side(Canvas c) {
        Row r = rows.get(focus);
        int x = px(RIGHT + 22);
        int width = Math.min(px(150), c.w - x - px(8));
        int size = px(11);
        int y = top + px(FIRST + 11);
        c.text(Type.BOLD, r.label, x, y, px(12), Palette.INK, 0.02F);
        if (!r.about.isEmpty()) {
            for (String line : Type.TEXT.wrap(r.about, size, width)) {
                y += px(14);
                c.text(Type.TEXT, line, x, y, size, Palette.DIM);
            }
        }
        extra(c, r.label, x, y + px(18), width);
    }

    // ------------------------------------------------------------------ input

    private void click() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.3F, 0.18F));
    }

    private void open(int next) {
        setPage(Math.floorMod(next, pages.length));
        focus = 0;
        scroll = 0;
        button = 0;
        refresh();
        click();
    }

    private void set(Row r, int value) {
        if (!r.usable.getAsBoolean()) {
            return;
        }
        int v = r.kind == Kind.CHOICE ? Math.floorMod(value, r.max + 1) : Mth.clamp(value, r.min, r.max);
        if (r.kind == Kind.BUTTONS || v != r.get.getAsInt()) {
            r.set.accept(v);
            if (r.kind != Kind.SLIDER) {
                click();
            }
        }
    }

    private void slideTo(Row r, double x) {
        int x0 = px(RIGHT - CONTROL);
        double t = Mth.clamp((x - x0) / (px(RIGHT - VALUE) - x0), 0, 1);
        set(r, t >= 1 ? r.max : r.min + (int) Math.round(t * (r.max - r.min) / r.step) * r.step);
    }

    /** One step. Sliders land on whole multiples of their step. */
    private void step(Row r, int direction) {
        switch (r.kind) {
            case BUTTONS -> button = Mth.clamp(button + direction, 0, r.max);
            case CHOICE -> set(r, r.get.getAsInt() + direction);
            case OPTIONS -> set(r, r.get.getAsInt() + direction);
            case SLIDER -> {
                int v = r.get.getAsInt() - r.min;
                set(r, r.min + (direction > 0 ? (Math.floorDiv(v, r.step) + 1) * r.step : (-Math.floorDiv(-v, r.step) - 1) * r.step));
            }
            default -> {
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int which) {
        double x = scaled(mouseX);
        double y = scaled(mouseY);
        if (which != 0) {
            return false;
        }
        int p = pageAt(x, y);
        if (p >= 0) {
            open(p);
            return true;
        }
        int i = rowAt(x, y);
        if (i < 0) {
            return false;
        }
        focus = i;
        Row r = rows.get(i);
        int x0 = px(RIGHT - CONTROL);
        if (x < x0 - px(4)) {
            return true;
        }
        switch (r.kind) {
            case OPTIONS, BUTTONS -> {
                int[] e = edges(r);
                int n = 0;
                while (n < e.length - 2 && x >= e[n + 1]) {
                    n++;
                }
                button = n;
                set(r, r.min + n);
            }
            case CHOICE -> step(r, x < px(RIGHT - CONTROL / 2.0) ? -1 : 1);
            case SLIDER -> {
                dragging = r;
                slideTo(r, x);
            }
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int which, double dragX, double dragY) {
        if (dragging != null) {
            slideTo(dragging, scaled(mouseX));
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int which) {
        if (dragging != null) {
            dragging = null;
            click();
        }
        return true;
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        int i = dragging == null ? rowAt(scaled(mouseX), scaled(mouseY)) : -1;
        if (i >= 0 && i != focus) {
            focus = i;
            button = 0;
        }
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int i = rowAt(scaled(mouseX), scaled(mouseY));
        int direction = scrollY > 0 ? 1 : -1;
        if (scrollY == 0) {
            return true;
        }
        if (rows.size() > visible) {
            scroll = Mth.clamp(scroll - direction, 0, rows.size() - visible);
            focus = Mth.clamp(focus, scroll, scroll + visible - 1);
        } else if (i >= 0 && rows.get(i).kind != Kind.BUTTONS) {
            step(rows.get(i), direction);
        }
        return true;
    }

    /** The key that opened this screen and closes it again. */
    protected abstract KeyMapping key();

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        Row r = rows.get(focus);
        if (r.kind == Kind.TEXT && key == InputConstants.KEY_BACKSPACE) {
            String s = r.read.get();
            r.write.accept(s.isEmpty() ? s : s.substring(0, s.length() - 1));
            return true;
        }
        switch (key) {
            case InputConstants.KEY_UP -> focus(focus - 1);
            case InputConstants.KEY_DOWN -> focus(focus + 1);
            case InputConstants.KEY_LEFT -> step(r, -1);
            case InputConstants.KEY_RIGHT -> step(r, 1);
            case InputConstants.KEY_TAB -> open(page() + (hasShiftDown() ? -1 : 1));
            case InputConstants.KEY_RETURN, InputConstants.KEY_SPACE -> {
                if (r.kind == Kind.OPTIONS) {
                    set(r, r.get.getAsInt() >= r.max ? r.min : r.get.getAsInt() + 1);
                } else if (r.kind == Kind.BUTTONS) {
                    set(r, button);
                }
            }
            case InputConstants.KEY_ESCAPE -> onClose();
            default -> {
                if (r.kind != Kind.TEXT && key().matches(key, scan)) {
                    onClose();
                    return true;
                }
                return false;
            }
        }
        return true;
    }

    private void focus(int i) {
        focus = Math.floorMod(i, rows.size());
        button = 0;
        keepInView();
    }

    @Override
    public boolean charTyped(char ch, int modifiers) {
        Row r = rows.get(focus);
        if (r.kind == Kind.TEXT && (Character.isLetterOrDigit(ch) || ch == '_' || ch == '-') && r.read.get().length() < 24) {
            r.write.accept(r.read.get() + ch);
            return true;
        }
        return false;
    }

    /** Page and row by number, for the screenshot check. */
    public void show(int pageIndex, int row) {
        setPage(pageIndex);
        focus = row;
        refresh();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
