<p align="center"><img src="docs/logo.png" alt="WUZZZIK logo" width="160"></p>

# WUZZZIK

**English** | [Русский](README.ru.md)

A local music player for Android that works with your own files: it reads and edits all tags and writes them straight
into the files, understands several artists per track, shows synced lyrics word by word and keeps listening statistics.
Open source, GPLv3, no Google services, offline by default. Developer: anm23t.

<p align="center">
  <img src="docs/screenshots/home.png" alt="Home screen" width="200">
  <img src="docs/screenshots/player.png" alt="Player" width="200">
  <img src="docs/screenshots/lyrics.png" alt="Synced lyrics, word by word" width="200">
  <img src="docs/screenshots/album.png" alt="Album card" width="200">
</p>

The screenshots use made-up test tracks with generated covers.

## Features

**Library**
- Songs, albums, artists, genres and playlists from the audio on the device; only the folders you pick, if you like.
- Search across songs, albums, artists and playlists. A track "A; B" is found by A and by B.
- Album ratings on colored pills, the total length of every album.
- Duplicates finder, quarantine for files that crash the tag reader, covers from `cover.jpg` and similar files.
- Formats: MP3, FLAC, Ogg/Opus/Vorbis, M4A (AAC and ALAC, with a bundled ALAC decoder) and the others Android can play.

**Playback**
- Background playback with a media notification, lock screen and headset buttons; gapless playback and crossfade.
- ReplayGain, also for files without tags: the app measures their loudness itself (EBU R128). A 10-band equalizer, skip silence, a sleep timer by minutes, to the end of the track or of the album.
- **Track volume**: −12 to +12 dB for one track, for files ReplayGain cannot level (or that have no ReplayGain tags).
- **Non-stop**: when the album or playlist ends and repeat is off, similar tracks from your library keep playing:
  the same artists, artists you listen to with them, favorites and tracks rated 7.0 and up. A cross under the cover
  keeps a track out of it.
- **Sound**: track volume, tuning from 415 to 466 Hz (432 Hz is one tap away), speed from 0.5× to 2.0×, the Nightcore and Slowed
  presets with the pitch shift shown in semitones.
- Waveform instead of a progress bar; the accent color and the live background follow the playing cover.
- A home screen widget in two sizes, eleven font pairs to choose from.

**Lyrics**
- From the lyrics tag, or from an `.lrc` / `.ttml` file next to the track. The most detailed one wins: TTML, then LRC
  with word times, then LRC by lines, then plain text.
- Synced lines light up word by word; several voices stand on their own sides, backing vocals under the line.
- Sync lyrics by hand from the tag editor: tap along to the music, drag along the waveform, shift lines by 0.1 s,
  save back into the file.

**Tags**
- Title, artists, album, album artists, year, genres, track and disc numbers, cover, lyrics. Written into the file
  through a safe operation: a verified working copy, a backup of the original, a rollback on any error.
- Several artists per track: split by `;` (or `,`), merged and renamed artist profiles, names with a comma remembered
  as one artist, a check for similar spellings.
- Batch editing of several tracks or a whole album, renaming files by a template such as `{track} - {title}`.
- Tags and covers from MusicBrainz for a track or an album, lyrics from lrclib.net. Both are off until you turn
  them on.

**Playlists and statistics**
- Your playlists, smart playlists with rules, M3U/M3U8 import and export, "Favorites" and "Top songs".
- Playlists for you, rebuilt daily: Daily Mix, On Repeat, Forgotten Favorites, Best Rated, Recently Added, seasonal
  "Most played".
- Ratings from 0.0 to 10.0. Statistics per artist (each artist of a track counted on their own), summaries of a week,
  month, season and year as slides you can share.
- Backup and restore as JSON, automatic backups, listening history as CSV.

**Interface**
- Dark theme only, "Huge" and "Window" layouts. English and Russian.

<p align="center">
  <img src="docs/screenshots/albums.png" alt="Albums with rating pills" width="200">
  <img src="docs/screenshots/artist.png" alt="Artist card" width="200">
  <img src="docs/screenshots/tags.png" alt="Tag editor" width="200">
  <img src="docs/screenshots/sound.png" alt="Tuning and speed" width="200">
</p>

## Not obvious at first

Some actions have no button of their own. Here is where they hide.

| Where | What to do | What happens |
|---|---|---|
| Mini player | Swipe up, or tap it | Opens the player |
| Mini player, player cover | Swipe left or right | Next or previous track |
| Mini player | Press and hold | Track menu |
| Player cover | Swipe up | Lyrics; swipe down over the cover or the title closes the player |
| Player | Tap the title | Opens the album |
| Player | Tap the artists | Opens the artist; with several artists you pick one |
| Player, waveform | Tap or drag | Seek |
| Player, lyrics | Tap a line | Jumps to that line |
| Player, top row | Tap the moon | Sleep timer; the moon lights up while it runs |
| Player, top row | Tap the waveform icon | Track volume, tuning and speed; the icon lights up while anything differs from normal |
| Player, under the cover | Tap "Non-stop ×" | Non-stop never suggests this track again (Settings → Playback lists them) |
| Queue | Non-stop switch | Turns Non-stop on or off right where you see the end of the queue |
| Tag editor | "Sync lyrics" next to "Find lyrics online" | Opens manual lyrics sync |
| Queue | Press and hold a row | Track menu; drag the handle to reorder |
| Any list of songs | Press and hold a song | Selection: edit tags of several songs, add them to a playlist, rename files |
| Album card | Pencil | Tags of the whole album, rename its files |
| Artist card | Press and hold the photo | Add or remove an artist photo (photos are never downloaded) |
| Artist card | Pencil | Rename the artist, merge two spellings, split a name |
| Artists list | "Check" | Finds different spellings of one artist |
| Artists list | Merge icon next to "Check" | Pick names that belong together and remember them as one artist |
| Playlist card | Press and hold the cover | Your own picture for the playlist |
| Settings → Library | Lyrics files | On Android 10 and newer, open your music folder once so that `.lrc` and `.ttml` files are read |

<p align="center">
  <img src="docs/screenshots/menu.png" alt="Track menu" width="200">
  <img src="docs/screenshots/sync.png" alt="Sync lyrics" width="200">
</p>

## Install

1. Download the `.apk` file from the **Releases** page of this repository.
2. Open it on your phone. Android will ask to allow installing apps from this source (your browser or file
   manager); allow it for this one install.
3. Open WUZZZIK and grant access to audio files.

Requires Android 8.0 (API 26) or newer. The app works offline. It asks once whether it may check GitHub for a new
release. MusicBrainz and lrclib.net are off until you turn them on in Settings → Network; then only the names and the
length of the track or album are sent, and only when you press a button. Files, ratings and statistics never leave the
phone.

## Building

Requirements: JDK 17+, Android SDK (platform 35) with NDK `30.0.16248370` and CMake `3.31.6`,
a host C++ compiler for unit tests (Xcode Command Line Tools on macOS, gcc or clang on Linux).

```bash
git submodule update --init --recursive
sdkmanager "ndk;30.0.16248370" "cmake;3.31.6"
./gradlew test assembleDebug
```

A release build is signed with the key described in a git-ignored `keystore.properties` in the project root
(`storeFile`, `storePassword`, `keyAlias`, `keyPassword`); without that file `assembleRelease` makes an unsigned APK.
The debug build is a separate app, `org.muzzzlo.player.debug` ("WUZZZIK debug"), so it installs next to a release
build without touching its data.
See [CONTRIBUTING.md](CONTRIBUTING.md) for how to work on the code and [ROADMAP.md](ROADMAP.md) for what is planned.

## Third-party code

[TagLib](https://taglib.org/) 2.3.2 (LGPL-2.1) with utfcpp (Boost Software License 1.0), as a git submodule in
`core/tags/src/main/cpp/taglib`.

The decoder of the [Apple Lossless Audio Codec](https://github.com/macosforge/alac) (Apache License 2.0), copied with
one safety patch into `core/playback/src/main/cpp/alac` (see the README there).

Fonts: Playfair Display, Literata and the other font pairs (SIL Open Font License, licenses in `core/designsystem/fonts`). Icons: Lucide (ISC).

## License

GPLv3, see [LICENSE](LICENSE).
