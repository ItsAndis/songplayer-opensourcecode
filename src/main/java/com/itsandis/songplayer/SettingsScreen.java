package com.itsandis.songplayer;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

public class SettingsScreen extends Screen {

    private static final int BORDER = 0xFF3A2A66;
    private static final int BG = 0xF2100A1C;
    private static final int SIDE = 0xFF171028;
    private static final int ROW = 0xFF1E1535;
    private static final int ROW_HOVER = 0xFF281C46;
    private static final int ACCENT = 0xFFA66BFF;
    private static final int ACCENT_DIM = 0xFF5B3A9E;
    private static final int TEXT = 0xFFF3ECFF;
    private static final int SUB = 0xFF9C8FBF;
    private static final int OFF = 0xFF3B3157;
    private static final int TRACK = 0xFF0B0714;

    private static final int ROWH = 34, GAP = 4, SIDEW = 118;
    private static final int TOGGLE = 0, SLIDER = 1, STEPPER = 2, BUTTON = 3, INFO = 4;
    private static final String[] TABS = {"General", "Lyrics", "About"};

    private static final class Row {
        int type;
        String label, desc = "", btn = "";
        BooleanSupplier getB;
        Consumer<Boolean> setB;
        DoubleSupplier getD;
        DoubleConsumer setD;
        double min, max, step;
        DoubleFunction<String> fmt;
        Runnable action;
        Supplier<String> info;
    }

    private int tab;
    private double scroll;
    private Row dragging;
    private final List<Row> rows = new ArrayList<>();

    private int px, py, pw, ph, cx0, cx1, ctop, cbottom;

    private final Screen parent;

    public SettingsScreen() { this(null); }

    public SettingsScreen(Screen parent) {
        super(Text.literal("SongPlayer"));
        this.parent = parent;
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    private static Row toggle(String label, String desc, BooleanSupplier g, Consumer<Boolean> s) {
        Row r = new Row(); r.type = TOGGLE; r.label = label; r.desc = desc; r.getB = g; r.setB = s; return r;
    }
    private static Row slider(String label, String desc, double min, double max, DoubleSupplier g, DoubleConsumer s, DoubleFunction<String> f) {
        Row r = new Row(); r.type = SLIDER; r.label = label; r.desc = desc; r.min = min; r.max = max; r.getD = g; r.setD = s; r.fmt = f; return r;
    }
    private static Row stepper(String label, String desc, double step, double min, double max, DoubleSupplier g, DoubleConsumer s, DoubleFunction<String> f) {
        Row r = new Row(); r.type = STEPPER; r.label = label; r.desc = desc; r.step = step; r.min = min; r.max = max; r.getD = g; r.setD = s; r.fmt = f; return r;
    }
    private static Row button(String label, String desc, String btn, Runnable a) {
        Row r = new Row(); r.type = BUTTON; r.label = label; r.desc = desc; r.btn = btn; r.action = a; return r;
    }
    private static Row info(String label, Supplier<String> s) {
        Row r = new Row(); r.type = INFO; r.label = label; r.info = s; return r;
    }

    private static String pct(double v) { return Math.round(v * 100) + "%"; }
    private static String mult(double v) { return String.format("%.2fx", v); }

    private void buildRows() {
        rows.clear();
        if (tab == 0) {
            rows.add(toggle("Show HUD", "Show the now playing card", () -> Cfg.enabled, v -> Cfg.enabled = v));
            rows.add(toggle("Show when paused", "Keep the card visible while music is paused", () -> Cfg.showPaused, v -> Cfg.showPaused = v));
            rows.add(slider("Card size", "Scale of the song card", 0.5, 4.0, () -> Cfg.scale, v -> Cfg.scale = v, SettingsScreen::mult));
            rows.add(slider("Card X", "Horizontal position", 0, 1, () -> Cfg.x, v -> Cfg.x = v, SettingsScreen::pct));
            rows.add(slider("Card Y", "Vertical position", 0, 1, () -> Cfg.y, v -> Cfg.y = v, SettingsScreen::pct));
            rows.add(button("Drag editor", "Move and resize it with the mouse", "Open editor", this::openEditor));
            rows.add(button("Reset card", "Back to the default position and size", "Reset", () -> {
                Cfg.x = Cfg.DEF_X; Cfg.y = Cfg.DEF_Y; Cfg.scale = 1.0;
            }));
        } else if (tab == 1) {
            rows.add(toggle("Show lyrics", "Synced lyrics from LRCLIB  (key: H)", () -> Cfg.lyrics, v -> Cfg.lyrics = v));
            rows.add(slider("Lyrics size", "Scale of the lyrics panel", 0.5, 4.0, () -> Cfg.lyricsScale, v -> Cfg.lyricsScale = v, SettingsScreen::mult));
            rows.add(slider("Lyrics X", "Horizontal position", 0, 1, () -> Cfg.lyricsX, v -> Cfg.lyricsX = v, SettingsScreen::pct));
            rows.add(slider("Lyrics Y", "Vertical position", 0, 1, () -> Cfg.lyricsY, v -> Cfg.lyricsY = v, SettingsScreen::pct));
            rows.add(stepper("Sync offset", "Lyrics too early or late? Adjust here", 0.5, -10, 10,
                    () -> Cfg.lyricsOffset, v -> Cfg.lyricsOffset = v, v -> String.format("%+.1fs", v)));
            rows.add(button("Drag editor", "Move and resize it with the mouse", "Open editor", this::openEditor));
            rows.add(button("Reset lyrics", "Back to the default position and size", "Reset", () -> {
                Cfg.lyricsX = Cfg.DEF_LX; Cfg.lyricsY = Cfg.DEF_LY; Cfg.lyricsScale = 1.0; Cfg.lyricsOffset = 0.0;
            }));
        } else {
            rows.add(info("Now playing", () -> {
                MediaReader.Track t = MediaReader.get();
                return t == null ? "nothing detected" : t.title() + " - " + t.artist();
            }));
            rows.add(info("Player", () -> {
                MediaReader.Track t = MediaReader.get();
                return t == null ? "-" : t.app() + (t.playing() ? " (playing)" : " (paused)");
            }));
            rows.add(info("Lyrics status", () -> LyricsManager.status));
            rows.add(info("Lyric lines", () -> String.valueOf(LyricsManager.lines().size())));
            rows.add(info("Open this menu", () -> "K"));
            rows.add(info("Toggle lyrics", () -> "H"));
            rows.add(info("Prev / Play-Pause / Next", () -> "[   \\   ]"));
            rows.add(info("Rebind keys", () -> "Options > Controls"));
        }
    }

    private void openEditor() {
        if (client != null) client.setScreen(new EditScreen(this));
    }

    @Override
    protected void init() {
        pw = Math.min(width - 24, 560);
        ph = Math.min(height - 24, 330);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        cx0 = px + SIDEW + 12;
        cx1 = px + pw - 14;
        ctop = py + 46;
        cbottom = py + ph - 12;
        buildRows();
        clampScroll();
    }

    private int contentHeight() { return rows.size() * (ROWH + GAP) - GAP; }
    private double maxScroll() { return Math.max(0, contentHeight() - (cbottom - ctop)); }
    private void clampScroll() { scroll = Math.max(0, Math.min(maxScroll(), scroll)); }
    private int rowY(int i) { return ctop + i * (ROWH + GAP) - (int) scroll; }
    private int tabY(int i) { return py + 44 + i * 24; }

    private int sliderX0() { return cx1 - 12 - 160; }
    private static final int SLIDER_W = 110;
    private int stepMinusX() { return cx1 - 12 - 86; }
    private int stepPlusX() { return cx1 - 12 - 18; }
    private int btnX() { return cx1 - 12 - 96; }

    private static void roundRect(DrawContext c, int x, int y, int w, int h, int r, int col) {
        r = Math.min(r, Math.min(w, h) / 2);
        if (r <= 0) { c.fill(x, y, x + w, y + h, col); return; }
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - d * d));
            c.fill(x + inset, y + i, x + w - inset, y + i + 1, col);
            c.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, col);
        }
        c.fill(x, y + r, x + w, y + h - r, col);
    }

    private void centered(DrawContext c, String s, int cx, int y, int col) {
        c.drawText(textRenderer, s, cx - textRenderer.getWidth(s) / 2, y, col, false);
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private double norm(Row r) {
        double v = r.getD.getAsDouble();
        return Math.max(0, Math.min(1, (v - r.min) / (r.max - r.min)));
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);

        roundRect(ctx, px - 1, py - 1, pw + 2, ph + 2, 10, BORDER);
        roundRect(ctx, px, py, pw, ph, 9, BG);

        roundRect(ctx, px + 8, py + 8, SIDEW - 4, ph - 16, 7, SIDE);
        ctx.drawText(textRenderer, "SongPlayer", px + 18, py + 16, ACCENT, false);
        ctx.drawText(textRenderer, "Music HUD", px + 18, py + 27, SUB, false);
        for (int i = 0; i < TABS.length; i++) {
            int ty = tabY(i);
            boolean active = i == tab;
            boolean hov = in(mx, my, px + 14, ty, SIDEW - 16, 20);
            if (active) roundRect(ctx, px + 14, ty, SIDEW - 16, 20, 5, ACCENT_DIM);
            else if (hov) roundRect(ctx, px + 14, ty, SIDEW - 16, 20, 5, ROW);
            ctx.drawText(textRenderer, TABS[i], px + 24, ty + 6, active ? TEXT : SUB, false);
        }

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((float) cx0, (float) (py + 15));
        ctx.getMatrices().scale(1.4f, 1.4f);
        ctx.drawText(textRenderer, TABS[tab], 0, 0, TEXT, false);
        ctx.getMatrices().popMatrix();
        ctx.fill(cx0, py + 36, cx1, py + 37, BORDER);

        ctx.enableScissor(cx0 - 2, ctop, cx1 + 2, cbottom);
        for (int i = 0; i < rows.size(); i++) {
            int y = rowY(i);
            if (y + ROWH < ctop || y > cbottom) continue;
            drawRow(ctx, rows.get(i), y, mx, my);
        }
        ctx.disableScissor();

        if (maxScroll() > 0) {
            int trackH = cbottom - ctop;
            int barH = Math.max(14, (int) (trackH * (trackH / (double) contentHeight())));
            int barY = ctop + (int) ((trackH - barH) * (scroll / maxScroll()));
            roundRect(ctx, cx1 + 5, barY, 3, barH, 1, ACCENT_DIM);
        }
    }

    private void drawRow(DrawContext ctx, Row r, int y, int mx, int my) {
        boolean hov = in(mx, my, cx0, y, cx1 - cx0, ROWH) && my >= ctop && my < cbottom;
        roundRect(ctx, cx0, y, cx1 - cx0, ROWH, 6, hov ? ROW_HOVER : ROW);
        boolean hasDesc = !r.desc.isEmpty();
        ctx.drawText(textRenderer, r.label, cx0 + 10, y + (hasDesc ? 7 : 13), TEXT, false);
        if (hasDesc) {
            String d = textRenderer.trimToWidth(r.desc, cx1 - cx0 - 190);
            ctx.drawText(textRenderer, d, cx0 + 10, y + 19, SUB, false);
        }

        switch (r.type) {
            case TOGGLE -> {
                boolean on = r.getB.getAsBoolean();
                int tx = cx1 - 12 - 30, ty = y + 10;
                roundRect(ctx, tx, ty, 30, 14, 7, on ? ACCENT : OFF);
                roundRect(ctx, on ? tx + 18 : tx + 2, ty + 2, 10, 10, 5, 0xFFFFFFFF);
            }
            case SLIDER -> {
                int x0 = sliderX0();
                double t = norm(r);
                int fill = (int) (SLIDER_W * t);
                roundRect(ctx, x0, y + 15, SLIDER_W, 4, 2, TRACK);
                roundRect(ctx, x0, y + 15, Math.max(4, fill), 4, 2, ACCENT);
                roundRect(ctx, x0 + fill - 4, y + 12, 8, 10, 4, 0xFFFFFFFF);
                String s = r.fmt.apply(r.getD.getAsDouble());
                ctx.drawText(textRenderer, s, x0 + SLIDER_W + 8, y + 13, TEXT, false);
            }
            case STEPPER -> {
                int mxp = stepMinusX(), pxp = stepPlusX();
                roundRect(ctx, mxp, y + 8, 18, 18, 4, in(mx, my, mxp, y + 8, 18, 18) ? ACCENT_DIM : OFF);
                roundRect(ctx, pxp, y + 8, 18, 18, 4, in(mx, my, pxp, y + 8, 18, 18) ? ACCENT_DIM : OFF);
                centered(ctx, "-", mxp + 9, y + 13, TEXT);
                centered(ctx, "+", pxp + 9, y + 13, TEXT);
                String s = r.fmt.apply(r.getD.getAsDouble());
                centered(ctx, s, (mxp + 18 + pxp) / 2, y + 13, TEXT);
            }
            case BUTTON -> {
                int bx = btnX();
                boolean bh = in(mx, my, bx, y + 8, 96, 18);
                roundRect(ctx, bx, y + 8, 96, 18, 5, bh ? ACCENT : ACCENT_DIM);
                centered(ctx, r.btn, bx + 48, y + 13, TEXT);
            }
            case INFO -> {
                String s = textRenderer.trimToWidth(r.info.get(), cx1 - cx0 - 170);
                ctx.drawText(textRenderer, s, cx1 - 10 - textRenderer.getWidth(s), y + 13, SUB, false);
            }
            default -> { }
        }
    }

    private void setSlider(Row r, double mx) {
        double t = Math.max(0, Math.min(1, (mx - sliderX0()) / SLIDER_W));
        double v = r.min + t * (r.max - r.min);
        r.setD.accept(Math.round(v * 100.0) / 100.0);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        double mx = click.x(), my = click.y();

        for (int i = 0; i < TABS.length; i++) {
            if (in(mx, my, px + 14, tabY(i), SIDEW - 16, 20)) {
                tab = i; scroll = 0; dragging = null;
                buildRows();
                return true;
            }
        }

        if (my >= ctop && my < cbottom && mx >= cx0 && mx < cx1) {
            for (int i = 0; i < rows.size(); i++) {
                int y = rowY(i);
                if (my < y || my >= y + ROWH) continue;
                Row r = rows.get(i);
                switch (r.type) {
                    case TOGGLE -> r.setB.accept(!r.getB.getAsBoolean());
                    case SLIDER -> {
                        if (mx >= sliderX0() - 8 && mx <= sliderX0() + SLIDER_W + 8) {
                            dragging = r;
                            setSlider(r, mx);
                        }
                    }
                    case STEPPER -> {
                        double v = r.getD.getAsDouble();
                        if (in(mx, my, stepMinusX(), y + 8, 18, 18)) v -= r.step;
                        else if (in(mx, my, stepPlusX(), y + 8, 18, 18)) v += r.step;
                        else break;
                        v = Math.max(r.min, Math.min(r.max, Math.round(v * 10.0) / 10.0));
                        r.setD.accept(v);
                    }
                    case BUTTON -> {
                        if (in(mx, my, btnX(), y + 8, 96, 18)) r.action.run();
                    }
                    default -> { }
                }
                return true;
            }
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (dragging != null) {
            setSlider(dragging, click.x());
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        dragging = null;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horiz, double vert) {
        scroll -= vert * 20;
        clampScroll();
        return true;
    }

    @Override
    public void removed() {
        Cfg.save();
    }
}
