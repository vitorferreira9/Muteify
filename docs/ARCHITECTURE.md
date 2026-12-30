# Muteify architecture

Muteify is a native, local-first Android app. It has no backend, no account and no remote
database.

## Stack

| Item | Version | Why |
| --- | --- | --- |
| AGP | 9.5.3 | Built-in Kotlin support (no `kotlin-android` plugin) |
| Kotlin (KGP) | 2.5.0 | Pinned in the root `build.gradle.kts` |
| Gradle | 9.9.3 | Wrapper; runs on JDK 17 to 25 |
| compileSdk / targetSdk / minSdk | 37.2 / 36 / 26 | Current AndroidX libraries need 37.1 or newer |
| Compose BOM | 2026.12.00 | UI |
| Room | 2.8.5 (KSP 2.3.15) | Local library |
| DataStore Preferences | 1.3.0 | Preferences |
| Navigation Compose | 2.10.2 | Type-safe routes with kotlinx.serialization |
| core-splashscreen | 1.2.0 | Splash screen |

Also in use: OkHttp 5.5.1 (network), Coil 3.6.3 (remote covers) and
android-youtube-player core 13.1.0 (YouTube's official IFrame player in a WebView).
Media3 ExoPlayer plays the songs downloaded for offline use; streaming goes through the
YouTube IFrame player.

There is no Hilt. The dependency graph is small, so a hand-written `AppContainer`
(`MuteifyApplication.kt`) avoids code generation and build time.

## Layout

```
app/src/main/java/com/muteify/app/
├── MuteifyApplication.kt     AppContainer + appViewModel()
├── MainActivity.kt           splash, onboarding or the app
├── core/
│   ├── common/               textKey(), durations, songCount(), playlist covers
│   ├── network/Http.kt       shared OkHttp client (importers and Coil)
│   ├── database/             Room: entities, DAOs, MuteifyDatabase
│   ├── design/               colors, type, theme, components, generated artwork
│   └── playback/             queue and player state (PlayerController),
│                             PlaybackService (media session, notification)
├── data/
│   ├── ai/                   the assistant: providers, their two APIs, its tools, the chat
│   ├── charts/               Spotify charts shown on Home
│   ├── importer/             ImportLinkParser, LinkImporter, spotify/, youtube/
│   ├── matching/             TrackMatcher, MatchingService
│   ├── sync/                 PlaylistSyncService
│   ├── youtube/              the only YouTube Music code: web client and parsers
│   ├── cover/                covers the user chose for playlists
│   ├── radio/                MusicRadio: mixes, autoplay, popular songs
│   ├── explore/              charts, genres and their covers
│   ├── lyrics/               LRCLIB client, LRC parser
│   ├── update/               self-update from GitHub releases
│   ├── local/                DataStore (UserPreferencesRepository)
│   └── repository/           LibraryRepository
├── domain/catalog/           MusicCatalog interface and its Remote* models
├── domain/model/             models used by the UI
├── feature/                  home, search, library, playlists, importer, player,
│                             settings, onboarding, artist, podcast, common
└── navigation/               routes, NavHost, bottom bar
```

## The music catalog

Everything read from YouTube Music goes through `MusicCatalog` (`domain/catalog/`), and
`YouTubeMusicClient` (`data/youtube/`) is its only implementation. The rest of the app uses
only the `Remote*` models and `SearchKind`, never InnerTube JSON. When YouTube Music changes
its responses, the fix stays in `data/youtube/` (the client and the `Yt*Parser` files, each
with a unit test). The IFrame player, link parsing and watch URLs are the only other
YouTube-specific code.

## Podcasts

- `searchPodcasts` searches with the podcast filter. Each show row links to a
  `MPSP…` browse id (page type `MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE`).
- `popularPodcasts` browses `FEmusic_top_non_music_audio_shows`: about 200 shows for the
  country of the request. Explore shows the first 20 as "Podcasts em alta".
- `podcast(browseId)` reads the show's header (title, author, description) and its
  first episodes (`musicMultiRowListItemRenderer`: videoId, title, date, duration). Older
  episodes come 100 at a time from the continuation (`moreEpisodes`).
- `YtPodcastParser` reads all of these.
- `PodcastScreen` lists the episodes. Tapping one plays only that episode: a `QueueItem`
  with `episode = true` and context `PODCAST`. The player plays its videoId directly.
  An episode is not saved to the library, has no lyrics card and no favorite button,
  and does not trigger autoplay.
- Search shows a row of shows. When the query is a show's title ("flow podcast"), the
  row comes first and no song is shown as the top result.

## The assistant

A chat, opened from Home, answered by a model the user connects: Gemini, OpenAI, Anthropic,
OpenRouter, or one served by Ollama, LM Studio or llama.cpp on a computer of the same network.

- `Wire` speaks two APIs, streamed: OpenAI's chat completions, which all but Anthropic have,
  and Anthropic's Messages. Replies go back into the conversation as they came.
- `AssistantTools` is all the model can do: search, play, control the player, read the library,
  create and edit playlists. It cannot delete a playlist, and a removal of songs can be undone.
- `Assistant` asks, runs the calls and asks again, at most 12 times for each request.
- Keys are encrypted with an Android Keystore key. A service's address is fixed, so its key
  goes nowhere else.
- A local model speaks plain HTTP, so the network security configuration allows cleartext;
  `localUrl` refuses `http` for anything but a private address. Raising `targetSdk` to 37 will
  also need the local network permission.

## Importing by link

`ImportLinkParser` reduces the pasted text to `ImportLink.Spotify(kind, id)` or
`ImportLink.YouTube(playlistId, videoId, music)`. `LinkImporter` calls the provider's
importer, which returns an `ImportedPlaylist` for the preview. Nothing is written until
the user confirms; then `LibraryRepository` saves it.

- **Spotify:** reads the JSON in the page `open.spotify.com/embed/{type}/{id}`
  (`__NEXT_DATA__`, with the base64 `initial-state` and `resource` blocks as fallbacks).
  At most 100 tracks; the total comes from `music:song_count` on the public page.
- **YouTube and YouTube Music:** the YouTube Music web client (`youtubei/v1`,
  `WEB_REMIX`, no key): `browse VL{id}` with continuations, and `next` for a single
  video. The parser is in `data/youtube/YtMusicParser.kt`. Metadata only, no audio.
- **Matching** (`data/matching/`): `TrackMatcher` scores YouTube Music search candidates
  (title 45%, artist 30%, duration 25%; any of them can veto) and `MatchingService` runs
  in the background, four searches at a time, caching each result in `provider_sources`.

## Sharing a playlist

A playlist leaves the phone as a QR code, or the same code as text to copy; there is no
server or website, so the code carries the playlist. `PlaylistCode` (`data/share/`) writes
and reads it:

    MTFSP37i9dQZF1DXcBWIGoYBM5M     an imported playlist: its source (about 27 characters)
    MTF1TWl4AHUPKOMP…               the songs themselves (about 11 characters a song)

- `MTFS` + a letter for the source (Spotify playlist, album or track, YouTube or YouTube
  Music playlist) + its id, for an imported playlist the user did not add songs to. The
  other phone imports from the source, so its copy keeps syncing.
- `MTF1` + base64url of the name, a zero byte, and each song's YouTube video id packed in
  8 bytes (11 base64url characters are 64 bits and two spare zero bits). At most 500 songs;
  a QR code only while the code is under 1,500 characters (about 135 songs).

`PlaylistSharer` picks the form and finds each song's video with `MatchingService` (four at
a time; songs already played or matched are cached). `feature/share/PlaylistShare.kt` shows
the QR code (ZXing) holding `muteify://p/<code>`, the code, and Copy and Send buttons.

The other phone reads it in three ways, all ending in the Import tab, which shows a preview
with an Import button:

- **Scan in Import** (`feature/importer/QrScanner.kt`): CameraX and ZXing decoding, on the
  phone. The camera permission is asked only when the scanner opens.
- **The phone's camera app**, when it follows `muteify://` links: `ShareLinkActivity`.
- **Paste**: the code is found anywhere in pasted text. `CopiedLinks` also checks the
  clipboard when the app gets focus and offers, once per copied text, "Playlist copied.
  Would you like to import it?" at the bottom of the screen; this works for Spotify and
  YouTube links too. The code Muteify copies itself is not offered back.

`ImportLink.Shared` makes `SharedPlaylistImporter` look each video up with
`MusicCatalog.song`, six at a time; the playlist is saved as the user's own (`LOCAL_SOURCE`).

## Launcher shortcuts

Touching and holding the icon offers Liked, Search and Import (`res/xml/shortcuts.xml`)
and the playlist played last (`navigation/AppShortcuts.kt`, updated from `PlaybackState`
and removed with the playlist). Each is a `muteify://open/...` link sent to
`ShareLinkActivity`, which keeps it in `OpenRequests` and brings the running app forward,
so music keeps playing; `MuteifyApp` opens the screen.

## Data

Room database `muteify.db`, schemas exported to `app/schemas/`.

- `artists`, `albums`: deduplicated by a normalized key (`textKey`: lower case, without
  accents or punctuation).
- `tracks`: display names and foreign keys. `source_provider` and `source_external_id`
  keep the source id (for example Spotify's) so the same track is not duplicated across
  imports.
- `playlists` and `playlist_tracks`: keyed by `(playlist_id, position)`, which **keeps
  order and duplicates**.
- `favorites`, `playback_history`, `provider_sources` (the resolved source per provider,
  with `expires_at` for signed URLs).

An import is written in one transaction (`LibraryRepository.saveImportedPlaylist`).
Android cloud backup is off (`data_extraction_rules.xml`).

### Own playlists

Playlists created in the app have `source_provider = local` and no source URL, so they
never sync. Only they accept songs added by hand: the next sync of an imported playlist
would undo such changes.

`LibraryRepository` adds, removes and moves entries by rewriting the playlist's rows in
one transaction. After each change, `refreshOwnCover` rebuilds the cover:
`playlistCoverFrom` (`core/common/Cover.kt`) turns the first four distinct track covers
into a `mosaic:` value, or uses the first cover when there are fewer, and
`GeneratedArtwork` draws a mosaic as a 2×2 grid.

### Covers chosen by the user

Any playlist, imported ones too, can show an image of the user's. `PlaylistCovers`
(`data/cover/`) copies the middle square of the photo to `filesDir/playlist-covers` and
`playlists.own_cover` holds its address. It is shown in place of `artwork_uri`, which syncs
and `refreshOwnCover` keep updating under it, so removing the image brings the current
cover back. Images no playlist shows are deleted when the app starts.

### From a song to its pages

`LocalSongLinks` (`feature/common/SongLinks.kt`), provided by the navigation host, opens a
song's album or artists from any screen, sheet or the player. Catalog songs carry the page
ids; for library songs `SongPages` (`data/versions/`) finds them by title, artist and album.

Reordering (`feature/common/DragReorder.kt`) starts on a long press. While dragging, rows
are reordered in memory only; on release the move is saved once, and the new order stays
on screen until the database sends it back.

## Playlist sync

- `PlaylistSyncService` (in the `AppContainer`) reads the playlist's `source_url` again
  with the same `LinkImporter` used for imports, and calls
  `LibraryRepository.resyncPlaylist`. In one transaction, that replaces the entries
  (keeping the source's order and duplicates), fills in missing covers, and only touches
  `updated_at` when something changed. Matching then runs again for new tracks.
- Opening a playlist syncs it at most every 15 minutes (tracked in memory only, without a
  schema change); the refresh button forces a sync. An empty response never deletes
  anything.
- The result (`SyncStatus`) is shown below the play buttons.

## Charts and search

- `ChartsRepository` (`data/charts/`) lists five Spotify playlists (Top 50 Brazil, Top
  Brazil, Top 50 Global, Top 50 USA, Today's Top Hits). Covers come from the public embed
  and are cached for one hour. Opening a chart reuses the saved copy if there is one, or
  imports it.
- `SearchViewModel` searches the library and, after a 450 ms pause in typing, YouTube
  Music (songs only, up to 20 results). Playing a result adds it to the library first.

## Images

`MuteifyApplication` implements `SingletonImageLoader.Factory`: Coil uses the app's
`OkHttpClient`, a memory cache (20%) and a disk cache in `cacheDir/covers` (256 MB).

## Network

`createHttpClient` (core/network/Http.kt) builds the one client every feature shares:

- `getText`/`postJson` enqueue the call and suspend. Cancelling the coroutine, or 25 s
  passing, cancels the call and releases the caller at once, even while the call is stuck
  in a DNS lookup or a socket; the failure becomes an `ImportException`.
- HTTP/2 pings every 20 s detect connections the network dropped silently.
- A `ConnectivityManager` callback empties the connection pool when the default network
  changes or is lost, so requests do not reuse sockets from the old network.

## Player

- `PlayerController` (in the `AppContainer`) holds the queue (one `QueueItem` per track)
  and the state. A track's video is resolved only when its turn comes
  (`MatchingService.videoFor`), skipping videos that refused to be embedded.
- The controller is the state machine; the parts that do not need the player live beside
  it and are unit-tested with fakes (`src/test/.../core/playback`): `VideoLookup` (one
  retry and a 45 s limit per lookup, prefetch of the next songs, refused videos per
  track), `PlayCounter` (when a song counts as played) and `Queues` (pure queue edits:
  insert, shuffle, Smart Shuffle mix, autoplay picks, upcoming songs).
- There is one player per activity: `PlayerFrame` (`rememberYouTubePlayerView`, created
  at launch so the WebView is warm), hosted by `HiddenPlayerHost` at a fixed place in the
  tree (the first child of `MuteifyApp`). It is 200 × 200 dp and offset outside the
  window: it never changes parent, so the music does not restart, and it receives no
  touches. `layoutParams` are `MATCH_PARENT`; otherwise the view forces 16:9.
- Background playback: the `YouTubePlayerView` has `enableBackgroundPlayback(true)` and is
  not a lifecycle observer (the library's observer pauses in `onStop`). Back at the root
  moves the task to the back instead of finishing the activity. The activity handles
  configuration changes itself, so rotation does not rebuild the player.
- `PlaybackService` is a foreground service (`mediaPlayback`) started by the first `play`.
  It mirrors `PlaybackState` into a platform `MediaSession` (metadata with cover art,
  position, actions) and a `MediaStyle` notification. Shuffle and favorite are
  `PlaybackState.CustomAction`s, which Android 13+ shows in the system media controls;
  older versions show favorite as a notification action. It holds a partial wake lock
  while playing, pauses on `ACTION_AUDIO_BECOMING_NOISY`, and stops when the task is
  removed or the notification is dismissed while paused.
- "Play" can arrive before the player is ready. The request is kept, and `attach()` calls
  `loadVideo` when the WebView reports `onReady`.
- Errors 101 and 150 (embedding blocked) and 100 (video removed) try the next match, up to
  three times.
- The WebView gets a `WebViewClient` whose `onRenderProcessGone` returns `true`. If the
  renderer crashes, `PlayerFrame` drops the view and builds a new one in plain views
  (Compose does not recompose in the background), instead of Android closing the app. If
  it was playing, the new view resumes from the saved position (once per track).
- The next two tracks' videos are resolved ahead (`prefetchUpcoming`), so a track change
  only waits for the IFrame.
- Shuffle only shuffles what comes after the current track, and keeps the original order
  to undo it. Repeat cycles off, queue, track.
- Each `QueueItem` has a `uid`, so the same track twice is two entries. `QueueSheet`
  lists what comes next; `moveInQueue` and `removeFromQueue` edit it, and with shuffle
  off the original order follows the edits.
- `playNext` inserts right after the current song; `addToQueue` inserts before the first
  autoplay suggestion, so your own picks play before suggested songs. Both update the
  original order too, and start playback if nothing is playing. `feature/common/TrackMenu`
  is the shared ⋮ menu that calls them.
- Sleep timer (`feature/player/SleepTimer.kt`): `setSleepTimer(minutes)` pauses after a
  delay; `sleepAtEndOfTrack` pauses when the current song ends. `PlaybackState.sleepAt`
  and `sleepAtEndOfTrack` survive a new `play`; `stop` cancels the timer.
- History: `onPlayed` fires once per queue entry after 30 s of playback or at its end,
  and `LibraryRepository.recordPlay` writes a `playback_history` row. "Recently played"
  on Home is the latest play per track. "Your mixes" groups the last 30 days of plays by
  main artist (`mainArtist` drops "feat.", "&" and co-artists) and seeds
  `MusicRadio.mix` with that artist's most played track: the seed plays first, then
  YouTube Music's radio for its video.
- Artist pages (`feature/library/CollectionScreen.kt`): `MusicRadio.popular` searches
  YouTube Music songs for the main artist and keeps the top 10 whose artists include
  them; "Play mix" uses the first library track as seed.
- Autoplay (`core/playback/AutoplaySource.kt`, `data/radio/MusicRadio.kt`): once the
  current song resolves and at most one song is left after it (repeat off), the
  controller asks the `AutoplaySource` for songs like the current video:
  `YouTubeMusicClient.radio` posts `next` with the playlist `RDAMVM<videoId>` (YouTube
  Music's automix) and `YtMusicParser.panelItems` reads its `playlistPanelVideoRenderer`s.
  Up to 25 songs not already in the queue (same video, or same title and artist) are
  appended as `QueueItem`s with `suggested = true`, `videoId` set and `trackId = 0`. A
  suggestion is saved to the library (`trackIdFor`) only when its turn comes, so Recent,
  Artists and Albums only gain songs that actually played. Each seed video is asked once;
  if the last song ends while the request is still running, playback continues when it
  returns. The "Autoplay" setting (`UserPreferences.autoplay`, on by default) turns it off.
- Devices (`core/playback/AudioOutputs.kt`, `feature/player/DevicesSheet.kt`):
  `AudioManager.getDevices` and an `AudioDeviceCallback` give the connected media outputs
  (Bluetooth, BLE, wired, USB, HDMI, else the phone); the active one is shown next to the
  queue button. Apps cannot route another app's or a WebView's audio, nor connect a
  Bluetooth device, so choosing a device opens Android's output switcher
  (`SystemOutputSwitcherDialogController` from `androidx.mediarouter`, which uses the
  `MediaSession` of `PlaybackService`), and a paired device that is not connected opens the
  Bluetooth settings. Paired devices are listed only with `BLUETOOTH_CONNECT`, asked on the
  first tap; after a permanent refusal the button opens the app's settings.
- Lyrics (`data/lyrics/`): `LyricsRepository` searches LRCLIB (`/api/search`, by track
  and artist, then free text) with a cleaned title ("(part. …)", "- Ao Vivo" removed) and
  the first artist. It picks the result within 8 s of the track's length, preferring
  synced lyrics. Results are cached in memory and in `cacheDir/lyrics`; misses expire
  after a day. `parseLrc` turns LRC into timed lines, and `LyricsCard` (below the first
  screen of Now Playing) follows the position and seeks on tap.
- On a track change, `currentStarted` stays false until the new video reports PLAYING.
  Until then `onSecond` and `onDuration` are ignored, so the next song does not inherit
  the previous one's position.
- `PlaybackState` carries `source` (a `PlaybackSource` key: the playlist, album, artist,
  popular songs, mix, recents or search that started the queue) and `session`
  (incremented on each `play`, which opens Now Playing). Only the list the queue came
  from marks its playing song (`isCurrent`), so the same song in another playlist is not
  marked; Library and search mark the playlist, album or artist that is playing
  (`isFrom`), and a playlist uses it to decide whether its button plays or pauses.
  Tapping the song already playing from the same source does not restart it: `play`
  resumes it if paused and bumps `expandRequest`, which opens Now Playing.
- `PlayerBar` is the mini player: a 60 dp card drawn over the bottom navigation's fade
  (`BottomBarClearance` leaves 88 dp in lists), with cover, title, devices, favorite,
  play/pause and a progress line, on the cover's color. At 600 dp and wider it also has
  previous, next and stop.
  Dragging it sideways skips (left: `next`, right: `previous(restartFirst = false)`, which
  always goes back a song) once past a quarter of its width; dragging it down past 60 % of
  its height calls `stop`. Shared controls (`Controls`, `SeekBar`) are in
  `PlayerControls.kt`. The full screen is `NowPlayingScreen.kt`: the sharp cover in the
  middle, the controls anchored at the bottom, and behind them the cover itself, blurred
  under a dark gradient (before Android 12, which has no blur, a tiny copy is stretched
  instead). The full-screen lyrics have the same background. The mini player
  is filled with the cover's color: `animatedCoverColor` in `core/design/CoverColor.kt`
  reads it with Palette (vibrant, else dominant, else muted swatch of a 128 px copy), caps
  its saturation and keeps its lightness between 16 and 34 % so white text stays readable,
  caches it per cover URL and eases between tracks.
- The player uses Muteify's own controls (`controls=0`), no related videos from other
  channels (`rel=0`) and no annotations.

## Updates

`AppUpdater` (`data/update/`, in the `AppContainer`) reads
`api.github.com/repos/vitorferreira9/Muteify/releases/latest` each time the app comes to
the foreground (`MainActivity.onStart`, since playback keeps the process alive for days),
at most every 30 minutes and only while "Atualizar automaticamente" is on (Settings can check at any time).
Drafts, pre-releases and releases without an APK yet are ignored; the tag gives the
`versionCode` with the release workflow's formula.

A newer APK is downloaded to `cacheDir/updates`, checked against the release's `.sha256`
file, and opened with `getPackageArchiveInfo` to make sure it is Muteify at that version.
It is installed with a `PackageInstaller` session; `UpdateInstallReceiver` gets the
result and opens Android's confirmation when one is needed. Android itself refuses an APK
signed with another key.

The session asks for `USER_ACTION_NOT_REQUIRED` (Android 12+), which Android honors when
Muteify installed the running version itself. In that case the update is also installed
from `MainActivity.onStop` when nothing is playing, since installing restarts the app.
`UpdateDialog` offers every downloaded update over the open screen either way ("Depois"
hides it until the next app start), first sending the user to the "install unknown apps"
permission if needed. A downloaded update does not stop later checks, so a newer release
replaces it.

Release builds always use the updater. Debug builds use it only with
`-PupdateApi=<url>`, and allow cleartext HTTP so they can be tested against a local
server.

## Startup performance

The `:baselineprofile` module (macrobenchmark, `androidx.baselineprofile`) walks startup,
Home, Search and Library and records what runs. `./gradlew :app:generateBaselineProfile`
writes the profile to `app/src/release/generated/baselineProfiles/`, which release builds
ship; `profileinstaller` compiles it on install, also for APKs installed outside Play. It
needs an emulator on Android 13+ and replaces any `com.muteify.app` installed there, so do
not run it on a phone with a library you want to keep.

## Visual identity

AMOLED black background `#000000` with lime as the only accent: lime `#C6F24E` for actions
and active states, pale lime `#DDF59B` for labels and small touches, deep lime `#6E9418`
for gradient starts. Typeface: Plus Jakarta Sans (OFL,
bundled). A standard full-width bottom bar with the active item in lime. Covers without an
image are gradients from the palette, with a stable seed (the playlist id). Content is at
most 760 dp wide on tablets and desktop windows.

The theme lives in `core/design/`, and screens take every value from there instead of
writing their own:

- `Color.kt`: `MuteifyColors`, with the palette, the `OnMedia*` whites for text over
  covers and cover-tinted surfaces, `Scrim`, `CoverFallback` and the generated-cover
  gradients.
- `Theme.kt`: `Spacing`, `Corners` (badge, small, compact, row, panel, cover, pill) and
  `MuteifyTheme`.
- `Components.kt`: shared pieces such as `SectionHeader`, `ListSectionHeader`,
  `PrimaryButton`, `SecondaryButton`, `FavoriteButton`, `LoadingSpinner`, `LoadingRow`,
  `ErrorText`, `TrackRow`, and the bottom sheet kit (`MuteifySheet`, `SheetTitle`,
  `SheetOption`) used by the queue, devices and sleep timer.

`core/AppInfo.kt` holds the app name, the GitHub repository and the user agents sent to
LRCLIB, GitHub, Spotify and YouTube Music. `core/common/Text.kt` has `metaLine()` for the
"a · b · c" subtitles, and `core/playback/QueueItems.kt` turns a `Track` into a
`QueueItem`.

Logo: a lime music note inside a swirling ring, glowing on black ([`docs/logo.png`](logo.png)).
It produces `drawable-nodpi/ic_launcher_logo.png` (adaptive icon foreground and splash: the
glowing version shrunk into the safe zone over black) and `drawable-nodpi/muteify_logo.png`
(onboarding: the transparent version).

## Research

[RESEARCH-IMPORT.md](RESEARCH-IMPORT.md) (in Portuguese) records how the import methods
were chosen: what each source exposes without login, and the libraries that were
evaluated.
