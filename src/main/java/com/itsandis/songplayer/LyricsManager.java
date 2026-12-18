package com.itsandis.songplayer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class LyricsManager {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String UA = "SongPlayer/1.3 (Minecraft Fabric mod)";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(8)).build();
    private static final Pattern TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)\\]");
    private static final Pattern WORD_TAG = Pattern.compile("<\\d{1,3}:\\d{1,2}(?:[.:]\\d{1,3})?>");

    public record Line(double t, String text) {}

    private static final class NetError extends Exception {
        NetError(Throwable c) { super(c); }
    }

    private static final Map<String, List<Line>> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<Line>> e) { return size() > 40; }
    };

    private static volatile List<Line> lines = List.of();
    private static volatile String loadedKey = "";
    public static volatile String status = "idle";

    public static List<Line> lines() { return lines; }

    public static void request(String title, String artist, String album, double dur) {
        final String key = title + "|" + artist;
        loadedKey = key;
        lines = List.of();

        List<Line> cached;
        synchronized (CACHE) { cached = CACHE.get(key); }
        if (cached != null) { lines = cached; status = "cached"; return; }

        status = "loading";
        Thread t = new Thread(() -> {
            List<Line> res = null;
            for (int attempt = 1; attempt <= 4 && key.equals(loadedKey); attempt++) {
                try {
                    res = fetch(title, artist, album, dur);
                    break;
                } catch (NetError e) {
                    LOG.warn("[SongPlayer] lyrics network error (attempt {}): {}", attempt, String.valueOf(e.getCause()));
                    try { Thread.sleep(3000L * attempt); } catch (InterruptedException ie) { return; }
                }
            }
            if (res == null) { if (key.equals(loadedKey)) status = "error"; return; }
            synchronized (CACHE) { CACHE.put(key, res); }
            if (key.equals(loadedKey)) {
                lines = res;
                status = res.isEmpty() ? "not found" : "ok";
            }
        }, "SongPlayer-Lyrics");
        t.setDaemon(true);
        t.start();
    }

    private static List<Line> fetch(String title, String artist, String album, double dur) throws NetError {
        String cleanTitle = title.replaceAll("\\s*[\\(\\[].*?[\\)\\]]", "").replaceAll("\\s+-\\s+.*$", "").trim();
        if (cleanTitle.isEmpty()) cleanTitle = title;
        String primaryArtist = artist.split("\\s*[,;&]\\s*")[0].trim();
        if (primaryArtist.isEmpty()) primaryArtist = artist;
        String d = dur > 0 ? String.valueOf(Math.round(dur)) : null;

        LOG.info("[SongPlayer] looking up lyrics: '{}' by '{}' (album '{}', {}s)", title, artist, album, d);

        String synced = synced(getObj(buildGet(title, artist, album, d)));

        if (synced == null) synced = synced(getObj(buildGet(cleanTitle, primaryArtist, null, d)));

        if (synced == null) synced = search("track_name=" + enc(cleanTitle) + "&artist_name=" + enc(primaryArtist), dur);

        if (synced == null) synced = search("q=" + enc(primaryArtist + " " + cleanTitle), dur);

        if (synced == null) synced = search("track_name=" + enc(cleanTitle), dur);

        if (synced == null) {
            LOG.info("[SongPlayer] no synced lyrics found for {} - {}", artist, title);
            return List.of();
        }
        List<Line> out = parseLrc(synced);
        LOG.info("[SongPlayer] loaded {} lyric lines for {} - {}", out.size(), artist, title);
        return out;
    }

    private static String enc(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static String buildGet(String title, String artist, String album, String dur) {
        StringBuilder sb = new StringBuilder("https://lrclib.net/api/get?track_name=").append(enc(title))
                .append("&artist_name=").append(enc(artist));
        if (album != null && !album.isBlank()) sb.append("&album_name=").append(enc(album));
        if (dur != null) sb.append("&duration=").append(dur);
        return sb.toString();
    }

    private static String http(String url) throws NetError {
        try {
            HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10))
                    .header("User-Agent", UA).GET().build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int sc = resp.statusCode();
            if (sc == 200) return resp.body();
            if (sc == 404) return null;
            throw new NetError(new RuntimeException("HTTP " + sc + " for " + url));
        } catch (NetError e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NetError(e);
        } catch (Exception e) {
            throw new NetError(e);
        }
    }

    private static JsonObject getObj(String url) throws NetError {
        String body = http(url);
        if (body == null) return null;
        try {
            JsonElement e = JsonParser.parseString(body);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String synced(JsonObject o) {
        if (o == null || !o.has("syncedLyrics") || o.get("syncedLyrics").isJsonNull()) return null;
        String s = o.get("syncedLyrics").getAsString();
        return s.isBlank() ? null : s;
    }

    private static String search(String query, double dur) throws NetError {
        String body = http("https://lrclib.net/api/search?" + query);
        if (body == null) return null;
        try {
            JsonArray arr = JsonParser.parseString(body).getAsJsonArray();
            String best = null;
            double bestDiff = Double.MAX_VALUE;
            for (JsonElement e : arr) {
                JsonObject o = e.getAsJsonObject();
                String s = synced(o);
                if (s == null) continue;
                double dd = 0;
                if (dur > 0 && o.has("duration") && !o.get("duration").isJsonNull()) {
                    dd = Math.abs(o.get("duration").getAsDouble() - dur);
                    if (dd > 10) continue;
                }
                if (dd < bestDiff) { bestDiff = dd; best = s; }
            }
            return best;
        } catch (Exception e) {
            return null;
        }
    }

    static List<Line> parseLrc(String lrc) {
        List<Line> out = new ArrayList<>();
        for (String raw : lrc.split("\\R")) {
            Matcher m = TAG.matcher(raw);
            List<Double> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                double sec = Double.parseDouble(m.group(2).replace(':', '.'));
                times.add(Integer.parseInt(m.group(1)) * 60 + sec);
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = WORD_TAG.matcher(raw.substring(end)).replaceAll("").trim();
            for (double t : times) out.add(new Line(t, text));
        }
        out.sort(Comparator.comparingDouble(Line::t));
        return out;
    }
}
