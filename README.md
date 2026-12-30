<div align="center">

<img src="docs/logo.png" alt="Muteify logo" width="120" />

# Muteify

**Bring your playlists from Spotify and YouTube Music, and play them in one ad-free library. No account, no server.**

[![CI](https://github.com/vitorferreira9/Muteify/actions/workflows/ci.yml/badge.svg)](https://github.com/vitorferreira9/Muteify/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/vitorferreira9/Muteify?include_prereleases&sort=semver)](https://github.com/vitorferreira9/Muteify/releases/latest)
[![License: GPL v3](https://img.shields.io/badge/license-GPLv3-blue.svg)](LICENSE)
![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)

[Download](#download) · [Features](#features) · [Build](#building-from-source) · [Architecture](docs/ARCHITECTURE.md) · [Contributing](CONTRIBUTING.md)

</div>

<p align="center">
  <img src="docs/screenshots/home.png" alt="Home with your playlists, recently played, your mixes and Spotify charts" width="200" />
  <img src="docs/screenshots/playlist.png" alt="Playlist with a 2×2 mosaic cover" width="200" />
  <img src="docs/screenshots/search.png" alt="Search: best result, your library and YouTube Music" width="200" />
</p>
<p align="center">
  <img src="docs/screenshots/now-playing.png" alt="Now Playing, playing from an album" width="200" />
  <img src="docs/screenshots/lyrics.png" alt="Synced lyrics below Now Playing" width="200" />
  <img src="docs/screenshots/queue.png" alt="Play queue with autoplay suggestions: reorder and remove" width="200" />
</p>

## About

Muteify is a local-first music player and organizer for Android. Paste a link to a
Spotify or YouTube Music playlist, album or song, and Muteify copies its track list into a
library that lives on your phone. Each track is matched to its official recording on
YouTube Music and played through YouTube's official embedded player, or from a copy you
downloaded to play offline.

There is no sign-up, no backend and no tracking. Your playlists, favorites and history
stay in a local database on the device.

> [!NOTE]
> The interface is in Brazilian Portuguese and English. It follows the phone's language,
> and you can pick one in Settings.

## Features

**Assistant (optional, with a model you connect)**
- Tap the spark on Home and ask in plain words: play a song, pause, queue, build a playlist
  of a style, or organize one of yours. Each step appears in the chat with its songs, and a
  removal can be undone.
- Works with Gemini, OpenAI, Anthropic and OpenRouter (your own API key, kept encrypted on
  the phone), or with Ollama, LM Studio or llama.cpp running on a computer in your network.
- Nothing is sent until you connect a provider and write a message.

**Import by link, no login or API key**
- Spotify playlists, albums and tracks, with per-track covers.
- YouTube and YouTube Music playlists, albums and videos.
- A preview before saving shows the cover, owner, track list and any warning about a
  partial list, and lets you rename the playlist.
- Share a link from the Spotify or YouTube app and pick "Import to Muteify": the Import
  tab opens and reads it at once. A copied link can also be pasted with one tap.

**Share playlists with other Muteify users, no server**
- Touch and hold a playlist, or tap the share button inside it: Muteify shows a QR code
  and a code to copy or send. The songs travel inside the code itself.
- Your friend taps Scan QR code in Import, or copies the code and opens Muteify, and sees
  the playlist with an Import button.
- An imported playlist you did not change shares a short code of its Spotify or YouTube
  source, so the friend's copy keeps syncing.
- Copied a Spotify, YouTube or Muteify link elsewhere? Open Muteify and it asks at the
  bottom: "Playlist copied. Would you like to import it?".

**Shortcuts**
- Touch and hold the app icon for Liked songs, Search, Import and the playlist you
  played last. Music keeps playing.

**Library**
- Playlists keep their source order and duplicates; albums and liked songs are collected
  as you import and play.
- Liked songs open from a pinned "Liked songs" entry at the top of the Library.
- Pin playlists and folders to the top, and group playlists in folders.
- Imported playlists check their source when you open them (at most every 15 minutes).
  When the source changed, the playlist says what changed and waits for you to tap
  Update; the refresh button applies changes at once.
- Add songs to an imported playlist too, and drag them where you want. When it updates,
  your songs keep their places and the source's new, removed and reordered songs fit
  around them.
- Create your own playlists, add songs from search, remove them, and reorder by
  long-pressing and dragging.
- Touch and hold a playlist for its options: share, rename, change the cover, pin, move
  to a folder, delete.
- Covers for your own playlists are a 2×2 mosaic of the first four distinct track
  covers, updated as the order changes. Any playlist can have a cover of your own: tap its
  cover and choose a photo.
- A playlist's header takes its cover's color, and the cover shrinks as you scroll. Under
  the title: who made it and the total length. Search inside a playlist by title, artist
  or album, accents ignored.
- At the end of a playlist, Similar songs mixes the radios of a few of its songs into ten
  it does not have yet; refresh for ten others, or search any song, and add each with +.
- The playlist, album or artist that is playing is marked with an equalizer. Tapping the
  song already playing opens Now Playing instead of restarting it.
- Touch and hold a song, or tap its ⋮, to open its sheet: like it, add it to a playlist,
  play it next or add it to the queue.

**Offline downloads**
- Download a playlist to play it with no network. Pick the quality (data saver, normal or
  high) and whether to download on Wi-Fi only.
- Downloads resume where they stopped, and songs added to a downloaded playlist download
  too.
- Settings show how much space downloads take, per playlist, and can remove them all.

**Discover**
- Home opens with the playlists you played most in the last 30 days, then Spotify's
  charts: Top 50 Brazil, Top Brazil, Top 50 Global, Top 50 USA and Today's Top Hits.
  Opening a chart imports it.
- Recently played: the songs you listened to for at least 30 seconds, newest first.
- Your mixes: one mix per artist you play most (last 30 days), built from YouTube Music's
  radio for one of their songs.
- Explore: YouTube Music's charts and top artists by country, genres and popular
  podcasts.
- Artist pages: banner, play and mix buttons, popular songs, albums, singles and EPs, and
  similar artists. A song's menu, and its title and artists in Now Playing, open its album
  and their pages.
- Podcasts from YouTube Music: show pages with their episodes, which play like songs.
  Episodes are not saved to the library.
- Search covers your library and YouTube Music, with recent searches and a top result.
  Type part of a lyric and Muteify finds the song and shows the matching line. Play a
  result right away, or add it to a playlist.
- Explore alternative versions, on the search page, lists what users uploaded: covers, live
  takes and songs that were never released officially.

**Playback**
- Automatic matching scores YouTube Music candidates by title, artist and duration, and
  avoids live, remix and cover versions you did not ask for.
- Spotify-style mini player tinted with the cover's color, and a full-screen Now Playing
  view over the blurred cover, with seek bar, shuffle and repeat (queue or track). The top
  of Now Playing says where the queue came from ("Playing from album", playlist or artist).
  Swipe the mini player left for the next song, right for the previous one, or down to stop.
- Shuffle cycles off, shuffle and Smart Shuffle. Smart Shuffle mixes in one song like the
  list's for every three, marked with a sparkle; turning it off restores the original
  order. Each playlist, album and artist remembers its mode.
- Picks up where you left off: reopen the app and the last queue is back, paused at the
  second you stopped. Press play and it carries on from there.
- Keeps playing with the screen off or the app in the background, with a media
  notification and lock-screen controls: cover, seek bar, previous, play/pause, next,
  shuffle and favorite. Headphones unplugged pause the music.
- Devices: see where the music is playing (this phone, headphones, a speaker or the
  car) and move it to another connected device through Android's output switcher. With the
  "Nearby devices" permission, paired Bluetooth devices are listed by name.
- Queue: see what plays next, tap a song to jump to it, drag to reorder, or remove it.
  The song sheet (touch and hold, or ⋮) has "Play next" and "Add to queue".
- Sleep timer: pause after 5 to 90 minutes, or at the end of the current song.
- Autoplay: when the queue is about to end, songs like the one playing are added, as
  YouTube Music's radio would play them, so the music never stops. Play one song from
  search and a whole radio follows. Suggested songs are marked in the queue and join the
  library only when they play. Turn it off in Settings.
- Synced lyrics below the player, over the blurred cover: scroll down in Now Playing and the
  line being sung is highlighted; tap a line to jump there. Expand them to full screen,
  with the seek bar and controls below. Lyrics come from [LRCLIB](https://lrclib.net).
- If a video cannot be embedded, the next best match is tried automatically.

**Design**
- AMOLED black theme with a lime glow and lime highlights, and the Plus Jakarta Sans typeface.
- Layouts adapt to phones, tablets and desktop-sized windows.

## Download

Get the latest signed APK from the
[**Releases**](https://github.com/vitorferreira9/Muteify/releases/latest) page and install
it on a device running Android 8.0 or newer. Your browser or file manager may ask you to
allow installs from unknown sources.

Each release lists a SHA-256 checksum next to the APK.

## How it works

1. **Import.** Muteify reads the track list from Spotify's public embed page or from the
   YouTube Music web client. Only metadata is stored: titles, artists, albums, durations
   and cover URLs.
2. **Match.** Each track is searched on YouTube Music. Candidates are scored on title
   (45%), artist (30%) and duration (25%); a bad score on any of them vetoes the match.
   Results are cached per track.
3. **Play.** The matched video plays in YouTube's official IFrame player, through
   [android-youtube-player](https://github.com/PierfrancescoSoffritti/android-youtube-player).
   Streaming downloads no audio.
4. **Download (optional).** For a playlist you choose to download, the audio of each
   matched song is fetched with
   [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) by a WorkManager
   job, stored in the app's private storage and played with ExoPlayer.

For the details, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Known limitations

- **Background playback** keeps YouTube's IFrame player running in a hidden WebView while
  a foreground service holds the app alive. Some phones with aggressive battery savers may
  still stop it; exclude Muteify from battery optimization if that happens.
- **Lyrics:** LRCLIB is community-run. Some songs have no lyrics or only unsynced text,
  and live versions may drift from the studio timing.
- **Spotify:** without login, the public page lists at most 100 tracks; Muteify warns when
  a playlist has more. Private playlists and `spotify.link` short links do not work.
- **YouTube:** only public and unlisted lists. Mixes (`RD…`), Liked videos and Watch later
  are personal and are refused. Up to about 1,000 videos per import.
- Ads, when YouTube serves them, play as audio. Muteify does not block them.
- **Downloads** rely on NewPipeExtractor, which breaks when YouTube changes its site
  until a new version is out. Downloaded files are deleted with the app.
- **Podcasts:** episodes are not saved to the library and have no lyrics or like button.
- The YouTube Music web client is not a documented API and may change without notice.

## Building from source

Requirements: JDK 17 or newer, and the Android SDK with platform **37.2** and build tools
37.

```sh
git clone https://github.com/vitorferreira9/Muteify.git
cd Muteify
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. On Windows, use
`gradlew.bat`. [`scripts/device.ps1`](scripts/device.ps1) has PowerShell helpers to build,
install, launch and screenshot the app over ADB.

> [!WARNING]
> `connectedDebugAndroidTest` uninstalls the app when it finishes, which deletes the
> library on that device.

### Tech stack

| Area | Library |
| --- | --- |
| UI | Jetpack Compose, Material 3, Navigation Compose |
| Storage | Room, DataStore |
| Network and images | OkHttp, Coil 3 |
| Playback | android-youtube-player (YouTube IFrame API), Media3 ExoPlayer for downloads |
| Downloads | NewPipeExtractor, WorkManager |
| Build | AGP 9, Kotlin 2.4, KSP, Gradle version catalog |

Dependency injection is a small hand-written container, with no code generation.

## Releases

Releases are automated with [Release Please](https://github.com/googleapis/release-please).
Commits on `main` follow [Conventional Commits](https://www.conventionalcommits.org)
(`feat:`, `fix:`), and Release Please keeps a release pull request with the next version
and its changelog. Merging it tags the version, and
[`release.yml`](.github/workflows/release.yml) runs the tests, builds and signs the APK and
attaches it to the release. See [CONTRIBUTING.md](CONTRIBUTING.md#releases) for the
details.

**Updates.** Installed copies check the latest release when opened (at most every six
hours), download the new APK and verify its SHA-256. Android only accepts it if it is
signed with the same key. The first update asks you to allow Muteify to install apps and
to confirm. After that, on Android 12 and newer, updates install on their own when the app
is in the background and nothing is playing. You can turn this off in Settings.

## Contributing

Bug reports, ideas and pull requests are welcome. Read [CONTRIBUTING.md](CONTRIBUTING.md)
before you start.

## Disclaimer

Muteify is an independent project. It is not affiliated with, endorsed by or sponsored by
Spotify, YouTube or Google. All trademarks belong to their owners.

Muteify does not redistribute audio. Streaming goes through YouTube's official embedded
player, which Muteify keeps off-screen so that only the cover art is shown. Downloads are
optional, made by you, and stay in the app's private storage on your phone; YouTube's
terms do not allow them. This goes against YouTube's embed guidelines and is a deliberate choice of this
project; YouTube may refuse or limit this use at any time. Track lists are read from
public pages and undocumented web clients that can change or stop working. Use Muteify
in line with the terms of the services involved.

## License

Muteify is free software, released under the [GNU General Public License v3.0](LICENSE).

The bundled Plus Jakarta Sans typeface is licensed under the
[SIL Open Font License 1.1](docs/licenses/PlusJakartaSans-OFL.txt).
