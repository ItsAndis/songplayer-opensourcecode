# Changelog

All notable changes to SongPlayer are documented in this file.

## [1.4.1]

This is a large update. Lyrics were reworked from the ground up, the whole interface was redesigned, and the mod was renamed.

### Upgrade notes

- The mod was renamed from Now Playing HUD to **SongPlayer**. The mod id changed from `nowplaying` to `songplayer`.
- Remove any older `nowplaying-*.jar` from your `mods` folder before installing this version, otherwise both will load.
- Your position, size and toggle settings are imported automatically from the old `nowplaying.json`. New settings are saved to `songplayer.json`.
- Keybinds belong to the new mod id, so they have to be rebound once under Options > Controls.
- Log lines are now prefixed with `[SongPlayer]` instead of `[NowPlaying]`.

### Added

- **Settings menu**: a new rounded, dark purple menu with General, Lyrics and About tabs, switches, sliders, a timing stepper and scrolling. Opens with `K`.
- **Mod Menu integration**: the mod appears in the Mod Menu list with an icon and a Configure button that opens the settings menu. Mod Menu is optional.
- **Lyrics toggle**: switch lyrics on and off with the `H` keybind (rebindable) or in the menu. An action bar message confirms the new state.
- **Independent lyrics layout**: the lyrics panel has its own position and size, separate from the card.
- **Lyrics timing offset**: shift the lyrics in 0.5 second steps, from -10 to +10 seconds, for songs whose lyrics are slightly early or late.
- **Scrolling text**: long titles and artist names now scroll across the card, pause at the end and start again. Short text stays still.
- **About tab**: shows the detected track, the player, the lyrics status and the number of loaded lyric lines, which makes problems much easier to diagnose.
- **Hungarian translation** for the keybind names.
- **Diagnostics**: the log now reports detected tracks, lyric lookups, cover problems and reader restarts, all prefixed with `[SongPlayer]`.

### Changed

- The drag editor now opens from the new menu through the Drag editor button. The card has a white frame and the lyrics a yellow frame. Drag a frame to move it, drag its corner square or scroll over it to resize it.
- The album cover is now rendered sharp. It is read at 512 x 512 and scaled to the exact pixel size it is displayed at (card size x GUI scale), instead of being stored at a fixed 128 x 128. It is rebuilt automatically when you resize the card.
- The lyrics are drawn in their own panel tinted with the cover color.
- Position values are stored as a fraction of the screen, so the layout survives window and GUI scale changes. Loaded values are validated and clamped.
- Card size range is 0.3x to 8x in the editor and 0.5x to 4x on the menu sliders.

### Fixed

- **Lyrics not showing up for many songs.** The lyrics lookup was rewritten:
  - Titles are cleaned (bracketed text and suffixes such as "- Remastered" are removed) and only the first artist is used when several are listed.
  - The lookup tries an exact match first, then a match without album, then a search by title and artist, then a free text search, then a search by title only.
  - Search results whose length differs from the playing song by more than 10 seconds are rejected, so you do not get the lyrics of a different recording.
  - Network errors and server errors are retried up to four times with increasing delays. Songs without lyrics are not retried.
  - Lyrics are cached for the session, so replaying or skipping back is instant.
  - Word-level timing tags in lyric files are stripped instead of showing up as text.
- **Apple Music**: the artist field is delivered as "Artist - Album", which broke the lookup. It is now split correctly.
- **Lyric lines disappearing too early.** Lines no longer vanish after a fixed 8 seconds. A line stays until the next one starts and only hides after a long gap or at the end of the song.
- **Stale cover art.** The previous cover is cleared as soon as the track changes.
- **Reader crashes.** The media reader process is restarted automatically if it stops, with a limited number of attempts.
- Unreadable lines from the media reader no longer stop the whole reader.

### Removed

- Nothing was removed from the user facing features.

## [1.1.0]

- Now playing card with album cover, title, artist and progress bar
- Previous, play/pause and next buttons
- Keybinds for playback control
- Drag editor for moving and resizing the card
- Cover-based card color
- Synced lyrics from LRCLIB
