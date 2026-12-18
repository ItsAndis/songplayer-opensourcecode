# SongPlayer

A client-side Fabric mod that puts your currently playing song on the Minecraft HUD. It shows the album cover, title and artist, lets you control playback without leaving the game, and displays synced lyrics line by line while the song plays.

No account login, no API keys, no extra setup. If Spotify or Apple Music is playing, SongPlayer picks it up.

## Features

**Now playing card**
- Title, artist, album cover and a progress bar
- The card color adapts to the album cover
- Long titles and artist names scroll across the card, pause at the end and start again
- The cover is rendered at the exact size it is displayed, so it stays sharp at any card size or GUI scale
- Previous, play/pause and next buttons that you can click while the chat is open

**Synced lyrics**
- The current lyric line is shown exactly when it is sung
- Lyrics can be switched on and off with a keybind or in the menu
- The lyrics panel has its own position and size, independent of the card
- Timing offset in 0.5 second steps for songs whose lyrics are slightly early or late
- Lines disappear during instrumental breaks and long pauses

**Customization**
- Rounded dark purple settings menu with tabs, switches and sliders
- Drag editor: move and resize the card and the lyrics directly with the mouse
- Mouse wheel resizing while hovering over a frame
- Optional Mod Menu integration with a Configure button
- Settings are saved automatically

## Supported players

| Player | Support |
|---|---|
| Spotify (desktop app) | Yes |
| Apple Music (Windows app) | Yes |

SongPlayer reads the track through the Windows media controls (the same source that powers the volume flyout), so it works with any app that registers there. Spotify and Apple Music are the ones it is built and tested for.

## Controls

| Key | Action |
|---|---|
| `K` | Open the SongPlayer menu |
| `H` | Toggle lyrics |
| `[` | Previous track |
| `\` | Play / pause |
| `]` | Next track |

Every key can be changed under Options > Controls. The playback buttons on the card can also be clicked with the mouse while the chat screen is open.

## Settings menu

Press `K`, or use the Configure button next to SongPlayer in Mod Menu.

**General**
- Show or hide the HUD
- Keep the card visible while the music is paused
- Card size and position
- Reset to defaults

**Lyrics**
- Show or hide lyrics
- Lyrics size and position
- Timing offset
- Reset to defaults

**About**
- Currently detected track and player
- Lyrics status and number of loaded lines
- Keybind overview

**Drag editor**
- White frame: the song card
- Yellow frame: the lyrics
- Drag a frame to move it, drag its corner square or scroll over it to resize it

## Requirements

- Minecraft 1.21.11
- Fabric Loader 0.16.0 or newer
- Fabric API
- Windows 10 or 11
- Mod Menu (optional)

The mod is client-side only and does nothing on other operating systems. It does not need to be installed on servers.

## How it works

SongPlayer starts a small PowerShell process that reads the Windows media session information: title, artist, album, cover, playback position and state. The data never leaves your computer.

Lyrics are fetched from [LRCLIB](https://lrclib.net), a free community lyrics database. To look them up, the mod sends the song title, artist, album and length to LRCLIB. Results are cached for the session, and failed requests are retried automatically.

## Troubleshooting

**The card does not appear**
Make sure Spotify or Apple Music is actually playing and that the HUD is enabled in the menu. The About tab shows what the mod currently detects.

**No lyrics are shown**
- Check that lyrics are enabled (`H` or the Lyrics tab)
- The song may not have synced lyrics in LRCLIB, the About tab will show "not found"
- Use the timing offset if the lyrics are early or late

**Reporting a bug**
Open an issue with your `latest.log`. The relevant lines start with `[SongPlayer]`.

## Changelog

The full version history is in [CHANGELOG.md](CHANGELOG.md).

**1.4.1** is a large update with reworked lyrics, a new settings menu, Mod Menu integration, a lyrics toggle with independent position, size and timing, scrolling titles, sharper album covers and a rename to SongPlayer. The mod id changed from `nowplaying` to `songplayer`, so remove any old `nowplaying-*.jar` before installing.

## Building from source

Requires JDK 21.

```
gradlew build
```

The mod jar is created in `build/libs/`. Use the jar without the `-sources` suffix.

## License

Released under the MIT License. See [LICENSE](LICENSE).
