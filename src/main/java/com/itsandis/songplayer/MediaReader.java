package com.itsandis.songplayer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.client.texture.NativeImage;
import org.slf4j.Logger;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public final class MediaReader {
    private static final Logger LOG = LogUtils.getLogger();

    public record Track(String title, String artist, String app, boolean playing, double pos, double dur, long recvNanos) {}

    private static volatile Track current;
    private static Process process;
    private static Process cmdProcess;
    private static Writer cmdOut;
    private static String lastKey = "";

    public static Track get() { return current; }

    private static final String PRELUDE = """
        $ErrorActionPreference = 'SilentlyContinue'
        [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
        Add-Type -AssemblyName System.Runtime.WindowsRuntime
        Add-Type -AssemblyName System.Drawing
        $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
            $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and
            $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]
        function Await($op, $type) {
            $t = $asTask.MakeGenericMethod($type).Invoke($null, @($op))
            $t.Wait(-1) | Out-Null
            $t.Result
        }
        $mgrType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
        $propType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties, Windows.Media.Control, ContentType = WindowsRuntime]
        $streamType = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
        $drType = [Windows.Storage.Streams.DataReader, Windows.Storage.Streams, ContentType = WindowsRuntime]
        $rasType = [Windows.Storage.Streams.IRandomAccessStream, Windows.Storage.Streams, ContentType = WindowsRuntime]
        $inType = [Windows.Storage.Streams.IInputStream, Windows.Storage.Streams, ContentType = WindowsRuntime]
        $mgr = Await ($mgrType::RequestAsync()) $mgrType
        $appRegex = 'Spotify|AppleMusic|AppleInc|iTunes'
        """;

    private static final String CMD_LOOP = """
        while (($line = [Console]::In.ReadLine()) -ne $null) {
            $s = $null
            foreach ($x in $mgr.GetSessions()) {
                if ($x.SourceAppUserModelId -match $appRegex) {
                    if ($s -eq $null) { $s = $x }
                    if ($x.GetPlaybackInfo().PlaybackStatus -eq 'Playing') { $s = $x; break }
                }
            }
            if ($s -ne $null) {
                switch ($line.Trim()) {
                    'next'   { [void](Await ($s.TrySkipNextAsync()) ([bool])) }
                    'prev'   { [void](Await ($s.TrySkipPreviousAsync()) ([bool])) }
                    'toggle' { [void](Await ($s.TryTogglePlayPauseAsync()) ([bool])) }
                }
            }
        }
        """;

    private static final String LOOP = """
        function GetCover($s) {
            try {
                $p = Await ($s.TryGetMediaPropertiesAsync()) $propType
                if ($p.Thumbnail -eq $null) { return $null }
                $st = Await ($p.Thumbnail.OpenReadAsync()) $streamType
                $arr = $null
                $e1 = ''
                try {
                    $m = [System.IO.WindowsRuntimeStreamExtensions].GetMethods() | Where-Object {
                        $_.Name -eq 'AsStreamForRead' -and $_.GetParameters().Count -eq 1 } | Select-Object -First 1
                    $net = $m.Invoke($null, @($st))
                    $ms0 = New-Object System.IO.MemoryStream
                    $net.CopyTo($ms0)
                    $arr = $ms0.ToArray()
                } catch {
                    $e1 = "$($_.Exception.Message)"
                    if ($_.Exception.InnerException) { $e1 = "$($_.Exception.InnerException.Message)" }
                }
                if ($arr -eq $null -or $arr.Length -eq 0) {
                    try {
                        $ins = [Windows.Storage.Streams.IRandomAccessStream]$st
                        $size = [int]$ins.Size
                        $dr = [Windows.Storage.Streams.DataReader]::new($ins.GetInputStreamAt(0))
                        [void](Await ($dr.LoadAsync([uint32]$size)) ([uint32]))
                        $arr = New-Object byte[] $size
                        $dr.ReadBytes($arr)
                    } catch {
                        return @{ err = "AsStreamForRead: $e1 | DataReader: $($_.Exception.Message)" }
                    }
                }
                if ($arr -eq $null -or $arr.Length -eq 0) { return @{ err = 'empty thumbnail stream' } }
                $ms = New-Object System.IO.MemoryStream(, [byte[]]$arr)
                $img = [System.Drawing.Image]::FromStream($ms)
                $bmp = New-Object System.Drawing.Bitmap 512, 512
                $g = [System.Drawing.Graphics]::FromImage($bmp)
                $g.InterpolationMode = 'HighQualityBicubic'
                $g.DrawImage($img, 0, 0, 512, 512)
                $g.Dispose()
                $px = New-Object System.Drawing.Bitmap 1, 1
                $g2 = [System.Drawing.Graphics]::FromImage($px)
                $g2.InterpolationMode = 'HighQualityBilinear'
                $g2.DrawImage($img, 0, 0, 1, 1)
                $g2.Dispose()
                $c = $px.GetPixel(0, 0)
                $out = New-Object System.IO.MemoryStream
                $bmp.Save($out, [System.Drawing.Imaging.ImageFormat]::Png)
                return @{ img = [Convert]::ToBase64String($out.ToArray()); r = [int]$c.R; g = [int]$c.G; b = [int]$c.B }
            } catch { return @{ err = "$($_.Exception.Message)" } }
        }
        $lastKey = ''
        $coverOk = $false
        $tries = 0
        while ($true) {
            $best = $null; $bestS = $null
            foreach ($s in $mgr.GetSessions()) {
                $id = $s.SourceAppUserModelId
                if ($id -match $appRegex) {
                    $p = Await ($s.TryGetMediaPropertiesAsync()) $propType
                    $playing = ($s.GetPlaybackInfo().PlaybackStatus -eq 'Playing')
                    if ($best -eq $null -or ($playing -and -not $best.p)) {
                        $tl = $s.GetTimelineProperties()
                        $pos = [double]$tl.Position.TotalSeconds
                        $dur = [double]($tl.EndTime.TotalSeconds - $tl.StartTime.TotalSeconds)
                        if ($playing) { $pos += ([DateTimeOffset]::UtcNow - $tl.LastUpdatedTime).TotalSeconds }
                        if ($dur -gt 0 -and $pos -gt $dur) { $pos = $dur }
                        if ($pos -lt 0) { $pos = 0 }
                        $best = @{ t = "$($p.Title)"; a = "$($p.Artist)"; al = "$($p.AlbumTitle)"; app = "$id"; p = $playing; pos = [math]::Round($pos, 1); dur = [math]::Round($dur, 1) }
                        $bestS = $s
                    }
                }
            }
            if ($best -ne $null -and $best.t -ne '') {
                $key = "$($best.t)|$($best.a)"
                if ($key -ne $lastKey) { $lastKey = $key; $coverOk = $false; $tries = 0 }
                if (-not $coverOk -and $tries -lt 12) {
                    $tries++
                    $cov = GetCover $bestS
                    if ($cov -ne $null -and $cov.img) {
                        $coverOk = $true
                        $best.img = $cov.img; $best.r = $cov.r; $best.g = $cov.g; $best.b = $cov.b
                    } elseif ($cov -ne $null -and $cov.err) {
                        $best.cerr = $cov.err
                    }
                }
                $best | ConvertTo-Json -Compress
            } else { $lastKey = ''; '{}' }
            [Console]::Out.Flush()
            Start-Sleep -Milliseconds 1000
        }
        """;

    private static String psEncoded(String script) {
        return Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
    }

    private static ProcessBuilder ps(String script) {
        return new ProcessBuilder("powershell.exe", "-NoLogo", "-NoProfile", "-NonInteractive",
                "-ExecutionPolicy", "Bypass", "-EncodedCommand", psEncoded(script));
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    public static synchronized void start() {
        if (!isWindows() || process != null) return;
        Thread t = new Thread(MediaReader::run, "SongPlayer-Reader");
        t.setDaemon(true);
        t.start();
        startCmdProcess();
    }

    private static void startCmdProcess() {
        try {
            ProcessBuilder pb = ps(PRELUDE + CMD_LOOP);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            cmdProcess = pb.start();
            cmdOut = new OutputStreamWriter(cmdProcess.getOutputStream(), StandardCharsets.UTF_8);
            Runtime.getRuntime().addShutdownHook(new Thread(() -> { if (cmdProcess != null) cmdProcess.destroy(); }));
        } catch (Exception e) {
            LOG.warn("[SongPlayer] could not start command process", e);
        }
    }

    public static synchronized void command(String cmd) {
        if (cmdOut == null) return;
        try {
            cmdOut.write(cmd + "\n");
            cmdOut.flush();
        } catch (IOException e) {
            LOG.warn("[SongPlayer] command failed", e);
            cmdOut = null;
        }
    }

    private static void run() {
        for (int attempt = 1; attempt <= 5; attempt++) {
            runOnce();
            current = null;
            lastKey = "";
            LOG.warn("[SongPlayer] media reader process ended (attempt {}), restarting in 5s", attempt);
            try { Thread.sleep(5000); } catch (InterruptedException e) { return; }
        }
        LOG.error("[SongPlayer] media reader gave up after 5 attempts");
    }

    private static void runOnce() {
        try {
            ProcessBuilder pb = ps(PRELUDE + LOOP);
            pb.redirectError(ProcessBuilder.Redirect.DISCARD);
            process = pb.start();
            Process pr = process;
            Runtime.getRuntime().addShutdownHook(new Thread(pr::destroy));
            LOG.info("[SongPlayer] media reader started");
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(pr.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    try {
                        line = line.trim();
                        if (line.isEmpty()) continue;
                        JsonObject o = JsonParser.parseString(line).getAsJsonObject();
                        if (!o.has("t")) { current = null; lastKey = ""; continue; }
                        String title = o.get("t").getAsString();
                        String artist = o.get("a").getAsString();
                        String album = o.has("al") ? o.get("al").getAsString() : "";
                        String appId = o.get("app").getAsString();
                        String app = appId.toLowerCase().contains("spotify") ? "Spotify" : "Apple Music";

                        if (app.equals("Apple Music")) {
                            int i = artist.indexOf(" \u2014 ");
                            if (i > 0) {
                                if (album.isBlank()) album = artist.substring(i + 3).trim();
                                artist = artist.substring(0, i).trim();
                            }
                        }
                        double dur = o.get("dur").getAsDouble();

                        current = new Track(title, artist, app,
                                o.get("p").getAsBoolean(), o.get("pos").getAsDouble(), dur, System.nanoTime());

                        String key = title + "|" + artist;
                        if (!key.equals(lastKey)) {
                            lastKey = key;
                            LOG.info("[SongPlayer] track detected: '{}' by '{}' [{}] ({}s)", title, artist, appId, dur);
                            SongPlayerHud.onCover(null, 0);
                            LyricsManager.request(title, artist, album, dur);
                        }
                        if (o.has("cerr")) LOG.warn("[SongPlayer] cover error: {}", o.get("cerr").getAsString());
                        if (o.has("img")) {
                            try {
                                byte[] png = Base64.getDecoder().decode(o.get("img").getAsString());
                                int rgb = (o.get("r").getAsInt() << 16) | (o.get("g").getAsInt() << 8) | o.get("b").getAsInt();
                                SongPlayerHud.setCoverMaster(png, rgb);
                            } catch (Exception e) {
                                LOG.warn("[SongPlayer] cover decode failed", e);
                            }
                        }
                    } catch (Exception e) {
                        LOG.warn("[SongPlayer] could not process reader line: {}", e.toString());
                    }
                }
            }
            LOG.info("[SongPlayer] reader exit code: {}", pr.waitFor());
        } catch (Exception e) {
            LOG.warn("[SongPlayer] reader stopped", e);
        } finally {
            current = null;
            process = null;
        }
    }
}
