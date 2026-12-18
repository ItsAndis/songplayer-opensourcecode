package com.itsandis.songplayer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Cfg {
    public static final double DEF_X = 0.01, DEF_Y = 0.02;
    public static final double DEF_LX = 0.01, DEF_LY = 0.13;
    public static final double MIN_SCALE = 0.3, MAX_SCALE = 8.0;

    public static double x = DEF_X;
    public static double y = DEF_Y;
    public static double scale = 1.0;
    public static boolean enabled = true;
    public static boolean showPaused = true;

    public static boolean lyrics = true;
    public static double lyricsX = DEF_LX;
    public static double lyricsY = DEF_LY;
    public static double lyricsScale = 1.0;
    public static double lyricsOffset = 0.0;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("songplayer.json");
    }

    private static final class Data {
        double x = Cfg.x, y = Cfg.y, scale = Cfg.scale;
        boolean enabled = Cfg.enabled, showPaused = Cfg.showPaused;
        boolean lyrics = Cfg.lyrics;
        double lyricsX = Cfg.lyricsX, lyricsY = Cfg.lyricsY, lyricsScale = Cfg.lyricsScale, lyricsOffset = Cfg.lyricsOffset;
    }

    private static double clamp(double v, double lo, double hi, double def) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return def;
        return Math.max(lo, Math.min(hi, v));
    }

    public static void load() {
        try {
            Path f = file();
            if (!Files.exists(f)) {

                Path old = FabricLoader.getInstance().getConfigDir().resolve("nowplaying.json");
                if (!Files.exists(old)) return;
                f = old;
            }
            Data d = GSON.fromJson(Files.readString(f), Data.class);
            if (d == null) return;
            x = clamp(d.x, 0, 1, DEF_X);
            y = clamp(d.y, 0, 1, DEF_Y);
            scale = clamp(d.scale, MIN_SCALE, MAX_SCALE, 1.0);
            enabled = d.enabled;
            showPaused = d.showPaused;
            lyrics = d.lyrics;
            lyricsX = clamp(d.lyricsX, 0, 1, DEF_LX);
            lyricsY = clamp(d.lyricsY, 0, 1, DEF_LY);
            lyricsScale = clamp(d.lyricsScale, MIN_SCALE, MAX_SCALE, 1.0);
            lyricsOffset = clamp(d.lyricsOffset, -30, 30, 0.0);
        } catch (Exception ignored) {}
    }

    public static void save() {
        try {
            Files.writeString(file(), GSON.toJson(new Data()));
        } catch (Exception ignored) {}
    }
}
