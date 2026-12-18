package com.itsandis.songplayer;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public class EditScreen extends Screen {

    private int mode;
    private final Screen parent;

    public EditScreen(Screen parent) {
        super(Text.literal("SongPlayer"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int cx = width / 2;
        int y = height - 30;
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset positions"), b -> {
            Cfg.x = Cfg.DEF_X; Cfg.y = Cfg.DEF_Y; Cfg.scale = 1.0;
            Cfg.lyricsX = Cfg.DEF_LX; Cfg.lyricsY = Cfg.DEF_LY; Cfg.lyricsScale = 1.0;
        }).dimensions(cx - 105, y, 100, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close())
                .dimensions(cx + 5, y, 100, 20).build());
    }

    @Override
    public void close() {
        if (client != null) client.setScreen(parent);
    }

    @Override
    public void render(DrawContext ctx, int mouseX, int mouseY, float delta) {
        super.render(ctx, mouseX, mouseY, delta);
        SongPlayerHud.render(ctx, true);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("White frame = card, yellow frame = lyrics"),
                width / 2, 8, 0xFFFFFFFF);
        ctx.drawCenteredTextWithShadow(textRenderer,
                Text.literal("Drag a frame = move  |  Drag its corner square or scroll over it = resize"),
                width / 2, 20, 0xFFCCCCCC);
    }

    private static boolean in(double mx, double my, int x0, int y0, int x1, int y1) {
        return mx >= x0 && mx <= x1 && my >= y0 && my <= y1;
    }

    private static boolean overLyrics(double mx, double my) {
        return SongPlayerHud.lw > 0 && in(mx, my, SongPlayerHud.lx, SongPlayerHud.ly,
                SongPlayerHud.lx + SongPlayerHud.lw, SongPlayerHud.ly + SongPlayerHud.lh);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (super.mouseClicked(click, doubled)) return true;
        double mx = click.x(), my = click.y();

        if (SongPlayerHud.lw > 0) {
            int lx1 = SongPlayerHud.lx + SongPlayerHud.lw, ly1 = SongPlayerHud.ly + SongPlayerHud.lh;
            if (in(mx, my, lx1 - 10, ly1 - 10, lx1 + 2, ly1 + 2)) { mode = 4; return true; }
            if (overLyrics(mx, my)) { mode = 3; return true; }
        }

        int x1 = SongPlayerHud.bx + SongPlayerHud.bw, y1 = SongPlayerHud.by + SongPlayerHud.bh;
        if (in(mx, my, x1 - 10, y1 - 10, x1 + 2, y1 + 2)) { mode = 2; return true; }
        if (in(mx, my, SongPlayerHud.bx, SongPlayerHud.by, x1, y1)) { mode = 1; return true; }
        return false;
    }

    @Override
    public boolean mouseDragged(Click click, double dx, double dy) {
        if (mode == 1) {
            Cfg.x = Math.max(0, Math.min(1, Cfg.x + dx / width));
            Cfg.y = Math.max(0, Math.min(1, Cfg.y + dy / height));
            return true;
        }
        if (mode == 2) {
            Cfg.scale = Math.max(Cfg.MIN_SCALE, Math.min(Cfg.MAX_SCALE, Cfg.scale + (dx + dy) / 2.0 / SongPlayerHud.W));
            return true;
        }
        if (mode == 3) {
            Cfg.lyricsX = Math.max(0, Math.min(1, Cfg.lyricsX + dx / width));
            Cfg.lyricsY = Math.max(0, Math.min(1, Cfg.lyricsY + dy / height));
            return true;
        }
        if (mode == 4) {
            Cfg.lyricsScale = Math.max(Cfg.MIN_SCALE, Math.min(Cfg.MAX_SCALE, Cfg.lyricsScale + (dx + dy) / 2.0 / SongPlayerHud.LW));
            return true;
        }
        return super.mouseDragged(click, dx, dy);
    }

    @Override
    public boolean mouseReleased(Click click) {
        mode = 0;
        return super.mouseReleased(click);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horiz, double vert) {
        if (overLyrics(mouseX, mouseY)) {
            Cfg.lyricsScale = Math.max(Cfg.MIN_SCALE, Math.min(Cfg.MAX_SCALE, Cfg.lyricsScale + vert * 0.1));
        } else {
            Cfg.scale = Math.max(Cfg.MIN_SCALE, Math.min(Cfg.MAX_SCALE, Cfg.scale + vert * 0.1));
        }
        return true;
    }

    @Override
    public void removed() {
        Cfg.save();
    }
}
