package com.itsandis.songplayer;

import com.mojang.logging.LogUtils;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import javax.imageio.ImageIO;
import java.awt.RenderingHints;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Constructor;
import java.util.List;
import java.util.function.Supplier;

public final class SongPlayerHud {
    private static final Logger LOG = LogUtils.getLogger();

    public static final int W = 160, H = 52;
    public static final int LW = 200;
    private static final Identifier COVER = Identifier.of("songplayer", "cover");

    public static int bx, by, bw, bh;

    public static int lx, ly, lw, lh;

    private static boolean hasCover;
    private static int coverRgb;
    private static boolean wasDown;

    private static String marqueeKey = "";
    private static long marqueeStart = System.nanoTime();
    private static final double MARQUEE_PAUSE = 1.5;
    private static final double MARQUEE_SPEED = 25.0;

    private static void drawMarquee(DrawContext ctx, TextRenderer tr, String text, int x, int y, int w, int color, boolean shadow) {
        int tw = tr.getWidth(text);
        if (tw <= w) {
            ctx.drawText(tr, text, x, y, color, shadow);
            return;
        }
        double overflow = tw - w + 2;
        double scrollT = Math.max(1.0, overflow / MARQUEE_SPEED);
        double cycle = MARQUEE_PAUSE + scrollT + MARQUEE_PAUSE;
        double t = ((System.nanoTime() - marqueeStart) / 1e9) % cycle;
        double off;
        if (t < MARQUEE_PAUSE) off = 0;
        else if (t < MARQUEE_PAUSE + scrollT) off = overflow * (t - MARQUEE_PAUSE) / scrollT;
        else off = overflow;

        ctx.enableScissor(x, y - 2, x + w, y + 11);
        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate((float) -off, 0f);
        ctx.drawText(tr, text, x, y, color, shadow);
        ctx.getMatrices().popMatrix();
        ctx.disableScissor();
    }

    private static BufferedImage master;
    private static int texSize;
    private static long lastBuild;

    public static void onCover(NativeImage img, int rgb) {
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.execute(() -> {
            hasCover = false;
            master = null;
            texSize = 0;
            if (img != null) img.close();
        });
    }

    public static void setCoverMaster(byte[] png, int rgb) {
        try {
            BufferedImage bi = ImageIO.read(new ByteArrayInputStream(png));
            if (bi == null) return;
            MinecraftClient.getInstance().execute(() -> {
                master = bi;
                coverRgb = rgb;
                texSize = 0;
                hasCover = true;
            });
        } catch (Exception e) {
            LOG.warn("[SongPlayer] cover decode failed", e);
        }
    }

    private static BufferedImage scaleStep(BufferedImage src, int w, int h, boolean bicubic) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                bicubic ? RenderingHints.VALUE_INTERPOLATION_BICUBIC : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    private static BufferedImage resize(BufferedImage src, int target) {
        BufferedImage cur = src;
        int w = src.getWidth(), h = src.getHeight();
        while (w > target * 2 && h > target * 2) {
            w /= 2; h /= 2;
            cur = scaleStep(cur, w, h, false);
        }
        if (w != target || h != target) cur = scaleStep(cur, target, target, true);
        return cur;
    }

    private static boolean ensureCover(int wanted) {
        BufferedImage m = master;
        if (m == null) return false;
        int target = Math.max(16, Math.min(wanted, Math.min(m.getWidth(), m.getHeight())));
        long now = System.nanoTime();
        if (texSize == target) return true;

        if (texSize != 0 && now - lastBuild < 100_000_000L) return true;
        try {
            BufferedImage scaled = resize(m, target);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(scaled, "png", bos);
            NativeImage ni = NativeImage.read(new ByteArrayInputStream(bos.toByteArray()));
            NativeImageBackedTexture tex = makeTexture(ni);
            MinecraftClient.getInstance().getTextureManager().registerTexture(COVER, tex);
            texSize = target;
            lastBuild = now;
            return true;
        } catch (Throwable e) {
            LOG.warn("[SongPlayer] could not create cover texture", e);
            master = null;
            hasCover = false;
            return false;
        }
    }

    private static NativeImageBackedTexture makeTexture(NativeImage img) throws Exception {
        for (Constructor<?> c : NativeImageBackedTexture.class.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 2 && p[1] == NativeImage.class) {
                c.setAccessible(true);
                if (p[0] == String.class)
                    return (NativeImageBackedTexture) c.newInstance("songplayer_cover", img);
                if (p[0] == Supplier.class) {
                    Supplier<String> name = () -> "songplayer_cover";
                    return (NativeImageBackedTexture) c.newInstance(name, img);
                }
            }
        }
        for (Constructor<?> c : NativeImageBackedTexture.class.getDeclaredConstructors()) {
            Class<?>[] p = c.getParameterTypes();
            if (p.length == 1 && p[0] == NativeImage.class) {
                c.setAccessible(true);
                return (NativeImageBackedTexture) c.newInstance(img);
            }
        }
        StringBuilder sb = new StringBuilder("No usable NativeImageBackedTexture constructor. Found: ");
        for (Constructor<?> c : NativeImageBackedTexture.class.getDeclaredConstructors()) sb.append(c).append("; ");
        throw new IllegalStateException(sb.toString());
    }

    private static int hit(double cx, double cy) {
        if (cy < 26 || cy > 40) return -1;
        if (cx >= 57 && cx <= 73) return 0;
        if (cx >= 84 && cx <= 102) return 1;
        if (cx >= 109 && cx <= 125) return 2;
        return -1;
    }

    public static void render(DrawContext ctx, boolean preview) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!preview && (mc.options.hudHidden || !Cfg.enabled)) return;

        MediaReader.Track t = MediaReader.get();
        boolean fake = false;
        if (t == null && preview) {
            t = new MediaReader.Track("Song title", "Artist name", "Spotify", true, 62, 200, System.nanoTime());
            fake = true;
        }
        if (t == null) return;
        if (!preview && !t.playing() && !Cfg.showPaused) return;

        TextRenderer tr = mc.textRenderer;
        double now = posNow(t);
        float s = (float) Cfg.scale;
        int sw = ctx.getScaledWindowWidth();
        int sh = ctx.getScaledWindowHeight();
        float px = (float) Math.max(0, Math.min(Cfg.x * sw, sw - W * s));
        float py = (float) Math.max(0, Math.min(Cfg.y * sh, sh - H * s));
        bx = (int) px; by = (int) py; bw = (int) (W * s); bh = (int) (H * s);

        int hover = -1;
        boolean clicked = false;
        if (!preview && mc.currentScreen instanceof ChatScreen) {
            double mx = mc.mouse.getX() * mc.getWindow().getScaledWidth() / (double) mc.getWindow().getWidth();
            double my = mc.mouse.getY() * mc.getWindow().getScaledHeight() / (double) mc.getWindow().getHeight();
            hover = hit((mx - px) / s, (my - py) / s);
            boolean down = GLFW.glfwGetMouseButton(mc.getWindow().getHandle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
            clicked = down && !wasDown;
            wasDown = down;
        } else {
            wasDown = false;
        }

        int coverPx = (int) Math.round(38 * s * mc.getWindow().getScaleFactor());
        boolean cover = !fake && hasCover && ensureCover(coverPx);
        int base = cover ? coverRgb : 0x383838;
        int r = ((base >> 16) & 255) * 40 / 100;
        int g = ((base >> 8) & 255) * 40 / 100;
        int b = (base & 255) * 40 / 100;
        int bg = 0xE6000000 | (r << 16) | (g << 8) | b;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(px, py);
        ctx.getMatrices().scale(s, s);

        ctx.fill(1, 0, W - 1, H, bg);
        ctx.fill(0, 1, W, H - 1, bg);

        if (cover) {
            ctx.drawTexture(RenderPipelines.GUI_TEXTURED, COVER, 5, 5, 0f, 0f, 38, 38, texSize, texSize, texSize, texSize);
        } else {
            ctx.fill(5, 5, 43, 43, 0xFF555555);
        }

        int textW = W - 50 - 6;
        String mk = t.title() + "|" + t.artist();
        if (!mk.equals(marqueeKey)) { marqueeKey = mk; marqueeStart = System.nanoTime(); }
        drawMarquee(ctx, tr, t.title(), 50, 7, textW, 0xFFFFFFFF, true);
        drawMarquee(ctx, tr, t.artist(), 50, 18, textW, 0xFFCFCFCF, false);

        if (hover == 0) ctx.fill(57, 26, 73, 40, 0x44FFFFFF);
        if (hover == 1) ctx.fill(84, 26, 102, 40, 0x44FFFFFF);
        if (hover == 2) ctx.fill(109, 26, 125, 40, 0x44FFFFFF);

        int cy = 29;
        drawPrev(ctx, 62, cy);
        if (t.playing()) drawPause(ctx, 89, cy); else drawPlay(ctx, 90, cy);
        drawNext(ctx, 114, cy);

        if (t.dur() > 0) {
            ctx.fill(5, 46, W - 5, 48, 0x55FFFFFF);
            int filled = (int) ((W - 10) * Math.min(1.0, now / t.dur()));
            ctx.fill(5, 46, 5 + filled, 48, 0xFFFFFFFF);
        }
        ctx.getMatrices().popMatrix();

        drawLyrics(ctx, tr, preview, now, sw, sh, bg);

        if (clicked && hover >= 0) {
            MediaReader.command(hover == 0 ? "prev" : hover == 1 ? "toggle" : "next");
        }

        if (preview) {
            int x0 = bx, y0 = by, x1 = bx + bw, y1 = by + bh;
            ctx.fill(x0, y0, x1, y0 + 1, 0xFFFFFFFF);
            ctx.fill(x0, y1 - 1, x1, y1, 0xFFFFFFFF);
            ctx.fill(x0, y0, x0 + 1, y1, 0xFFFFFFFF);
            ctx.fill(x1 - 1, y0, x1, y1, 0xFFFFFFFF);
            ctx.fill(x1 - 8, y1 - 8, x1, y1, 0xFFFFFFFF);

            if (lw > 0) {
                int a0 = lx, b0 = ly, a1 = lx + lw, b1 = ly + lh, c = 0xFFFFD34D;
                ctx.fill(a0, b0, a1, b0 + 1, c);
                ctx.fill(a0, b1 - 1, a1, b1, c);
                ctx.fill(a0, b0, a0 + 1, b1, c);
                ctx.fill(a1 - 1, b0, a1, b1, c);
                ctx.fill(a1 - 8, b1 - 8, a1, b1, c);
            }
        }
    }

    private static double posNow(MediaReader.Track t) {
        double p = t.playing() ? t.pos() + (System.nanoTime() - t.recvNanos()) / 1e9 : t.pos();
        if (t.dur() > 0) p = Math.min(p, t.dur());
        return Math.max(0, p);
    }

    private static String currentLine(double now) {
        List<LyricsManager.Line> L = LyricsManager.lines();
        if (L.isEmpty()) return null;
        double tt = now + Cfg.lyricsOffset;
        int idx = -1, lo = 0, hi = L.size() - 1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (L.get(mid).t() <= tt) { idx = mid; lo = mid + 1; } else hi = mid - 1;
        }
        if (idx < 0) return null;
        LyricsManager.Line ln = L.get(idx);
        if (ln.text().isBlank()) return null;
        double since = tt - ln.t();
        if (idx == L.size() - 1) return since > 8.0 ? null : ln.text();
        double gap = L.get(idx + 1).t() - ln.t();
        if (gap > 12.0 && since > 8.0) return null;
        return ln.text();
    }

    private static void drawLyrics(DrawContext ctx, TextRenderer tr, boolean preview, double now, int sw, int sh, int bg) {
        lw = 0; lh = 0;
        String cur;
        if (preview) {
            cur = Cfg.lyrics ? "Current lyric line appears here" : "Lyrics are OFF (preview only)";
        } else {
            if (!Cfg.lyrics) return;
            cur = currentLine(now);
            if (cur == null) return;
        }

        float ls = (float) Cfg.lyricsScale;
        List<OrderedText> wrapped = tr.wrapLines(Text.literal(cur), LW - 12);
        if (wrapped.size() > 4) wrapped = wrapped.subList(0, 4);
        int h = 6 + wrapped.size() * 10;

        float px = (float) Math.max(0, Math.min(Cfg.lyricsX * sw, sw - LW * ls));
        float py = (float) Math.max(0, Math.min(Cfg.lyricsY * sh, sh - h * ls));
        lx = (int) px; ly = (int) py; lw = (int) (LW * ls); lh = (int) (h * ls);

        int bg2 = (bg & 0x00FFFFFF) | 0xC0000000;
        int textColor = (preview && !Cfg.lyrics) ? 0xFF999999 : 0xFFFFFFFF;

        ctx.getMatrices().pushMatrix();
        ctx.getMatrices().translate(px, py);
        ctx.getMatrices().scale(ls, ls);
        ctx.fill(1, 0, LW - 1, h, bg2);
        ctx.fill(0, 1, LW, h - 1, bg2);
        int y = 4;
        for (OrderedText ot : wrapped) {
            ctx.drawText(tr, ot, (LW - tr.getWidth(ot)) / 2, y, textColor, true);
            y += 10;
        }
        ctx.getMatrices().popMatrix();
    }

    private static void triRight(DrawContext c, int x, int y, int k) {
        for (int i = 0; i < k; i++) c.fill(x + i, y + i, x + i + 1, y + 2 * k - i, 0xFFFFFFFF);
    }
    private static void triLeft(DrawContext c, int x, int y, int k) {
        for (int i = 0; i < k; i++) c.fill(x + i, y + k - (i + 1), x + i + 1, y + k + (i + 1), 0xFFFFFFFF);
    }
    private static void drawPlay(DrawContext c, int x, int y) { triRight(c, x, y, 4); }
    private static void drawPause(DrawContext c, int x, int y) {
        c.fill(x, y, x + 3, y + 8, 0xFFFFFFFF);
        c.fill(x + 5, y, x + 8, y + 8, 0xFFFFFFFF);
    }
    private static void drawPrev(DrawContext c, int x, int y) {
        c.fill(x, y, x + 2, y + 8, 0xFFFFFFFF);
        triLeft(c, x + 2, y, 4);
    }
    private static void drawNext(DrawContext c, int x, int y) {
        triRight(c, x, y, 4);
        c.fill(x + 4, y, x + 6, y + 8, 0xFFFFFFFF);
    }
}
