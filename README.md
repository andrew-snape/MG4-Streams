<img src="docs/brand/logo.svg" width="96" alt="">

# MG4 Streams

Internet radio, IPTV and USB video player for the MG4 head unit (SAIC, Android 9, 1778 × 720 screen). It plays your own M3U/M3U8 playlists and TV shows from a USB stick, keeps audio playing in the background, and shows **video only when the car is in P**.

Unofficial. Not affiliated with MG or SAIC. Use at your own risk.

## Features

- **USB TV shows:** a USB tab browses the stick by folder (Show / Season 1 / episodes), sorted naturally (E2 before E10). Episode names come from the file name (`S01E02`, `1x02`, `Show - S01E02 - Title`) or a Kodi/Plex `.nfo`; posters from `poster.jpg`/`folder.jpg`, otherwise a still from the video. Each episode remembers where you stopped and shows a progress bar; finished ones get a ✓ (long-press to toggle). The next episode plays automatically, into the next season. **Continue** tiles at the top resume unfinished episodes. `.srt`/`.ass`/`.vtt` subtitles next to the video load automatically. Nothing is written to the stick.
- **Three playlists, one per tab:** Radio, TV and My list. Each is added from a URL, imported from a file, or set up from a text file of addresses on a USB stick. URLs are saved and updated once a day, or on demand.
- **Updates from GitHub:** checks this repo's latest release once a day. Settings downloads it to Downloads; tap it there to install.
- **Big, car-sized controls:** a now-playing panel with logo, name and song or programme, and a large Play/Stop button. A logo grid with favourites (long-press a station to add it).
- **Steering-wheel keys:** previous/next step through the list on screen, via the media session.
- **Takes over the audio:** starting a stream asks Android for audio focus, so the built-in FM/DAB tuner and Bluetooth audio stop.
- **TV guide (EPG):** read from the playlist's `x-tvg-url` (XMLTV, gzip or plain). Shows now/next for each channel.
- **Per-channel headers:** `#EXTVLCOPT:http-user-agent` / `http-referrer` and Kodi-style `URL|User-Agent=...` are sent on every request, including HLS segments.
- **Stream first:** on the car's slow connection the station comes first. The TV guide, playlist updates, new logos, album art and the update check wait until the station has played smoothly for 30 seconds, then download one at a time (at most a 3 minute wait). Streams get 15 s to connect and 20 s per read, start after 3 s of buffered audio, and TV starts from a 1 Mbit/s speed guess so it opens on a small variant.
- **Reconnects by itself:** waits for the network at car start (for example before a phone hotspot connects), and retries dropped or expired streams. If a radio server closes the connection, it reconnects to the same station. StreamTheWorld can answer the car's internet with HTTP 410 while the station plays on Wi-Fi; the hint then suggests a hotspot.
- **Driving:** the full station grid, tabs, search and Settings work in any gear; only video needs P. Optional **Simple driving screen** (Settings): when not in P, six big presets (favourites, then recently played), larger text and buttons, and previous/next step through the presets. Swipe the logo to change station.
- **Parked extras:** 640 × 360 video, group chips for TV, a programme progress bar, 3 or 6 column grid, Favs / Recent / All.
- **Connection chip and Retry:** shows Car internet / Wi-Fi / Offline / Reconnecting; a Retry button after a failure, with a hint when a channel blocks the car's internet.
- **Data use and Network check:** data used today and this month, by connection, in Settings. Network check measures the download speed (up to 1 MB from Cloudflare's speed test) and says what it is enough for, shows the player's own speed estimate and which background downloads are running or waiting, then tests the station on screen step by step (redirects, playlist, segments) with the HTTP codes.
- **Save report to USB:** one file with the Network check, data use and a playback log (stations, stalls, errors, reconnects). It includes the public internet address, and station and server names, but not full playlist addresses.
- **Arrange presets:** Settings > Arrange presets sets the order of favourites; the first six are the presets on the Simple driving screen.
- **Skips dead stations:** a station that fails today on the current connection (with or without the relay) is greyed out and skipped by previous/next (screen and steering wheel). Tapping it still tries it. Playing it successfully clears it.
- **ABC Classic:** its stream has no titles, so while it plays the piece, composer and album cover come from the ABC's public now-playing feed. They can be up to a minute out.
- **Album art:** for songs ("Artist - Song" stream titles) the cover is looked up on Apple's iTunes Search and shown instead of the logo, and in the media notification. It has to be the same artist and song, from the album that came out first rather than a soundtrack or hits collection; no match keeps the logo. Ad breaks go back to the logo. Only the artist and song title are sent. Off switch in Settings.
- **Autoplay when opened:** starts the last station whenever you open the app (Settings, on by default; never TV or USB). Night dim from 7 pm to 6 am.
- **Song and artist:** read from the stream (ICY, ID3 tags in HLS, or the HLS playlist) for stations that send them.
- **SnapeOS:** see [SnapeOS](#snapeos) below.

## Screenshots

Taken on an Android 9 emulator set to the head unit's 1778 × 720 screen at 160 dpi, with fictional stations and shows and a local test stream and test video (colour bars). The car's gear is faked as P so video is allowed, and a folder on the emulator's storage stands in for a USB stick. Not shown: the real car, real station logos, the TV guide, Settings, and the Simple driving screen.

| Radio | TV (parked) | USB |
|---|---|---|
| ![Radio](docs/screenshots/radio.png) | ![TV](docs/screenshots/tv.png) | ![USB](docs/screenshots/usb.png) |

## Tailscale relay

The car's own modem reaches the internet through Germany, so Australian stations (StreamTheWorld radio, Seven) refuse it. Settings > **Tailscale relay** runs a Tailscale node inside the app (no VPN permission, no separate app) and sends the app's traffic through an **exit node** at home, so stations see your home address.

1. On a computer at home, turn on Tailscale's **Run as exit node** and approve it in the admin console.
2. In the app: **Sign in** shows a link to open on your phone. Or put an auth key (`tskey-...`, non-ephemeral, expiry off) in a `.txt` file on a USB stick and choose **Sign in with an auth key file**.
3. Choose the **Exit node**, and set **Use relay** to *On car internet only* or *Always* (it starts Off; signing in turns on *On car internet only*).
4. In the admin console, turn off **key expiry** for the `mg4-streams` machine, or it stops working after 180 days.

At car start, stations wait up to 20 seconds for the relay, but only 5 once it's signed in and the exit node is missing. Then they connect directly. Network check shows whether the relay is in use and the country the internet sees. The relay fixes the location, not the speed: traffic still goes through the car modem (and Germany) to reach home.

Building it needs Go and the NDK: `scripts/build-tailnet-aar.sh` makes `app/libs/mg4-tailnet.aar` (release.sh and CI do this). `cd tailnet && go run ./cmd/probe -exit <name>` checks the routing from a Mac.

## SnapeOS

SnapeOS, my home screen for the head unit, installs and updates this app from Settings > My apps, and shows it with its own icon. While a station plays, the media session gives SnapeOS:

| Field | With a song | Without |
|---|---|---|
| Title | Song | Station (or the show's name, if sent) |
| Artist | Artist | Group (or the station, under a show's name) |
| Album | Station | - |
| Picture | Cover | Station logo, or the app's logo if it has none |

SnapeOS shows this on its media card and in the **Music** view of the driver's display, and passes play, pause and the steering wheel's previous/next back. Pictures that are logos carry `radiodash.art_kind = "logo"`, so they aren't cropped like a cover.

The media card and driver's display follow the car's announced audio source. SnapeOS needs its MG4 Streams change to show this app instead of the radio.

**Start with the car:** in SnapeOS, Settings > Media and radio > Source at startup > MG4 Streams. SnapeOS then asks the player for the last radio station at car start, without opening this app's screen. The car's radio plays until the internet is there. TV and USB videos are never started this way. Play a radio station once after installing this version, so there is one to start.

## Safety

- Video plays only when the gear reads **P**. It fails closed: an unknown, unreadable or stale gear reading means no video. Audio is never blocked.
- Car access is **read-only**: one Binder lookup on the SAIC vehicle hub (`vehiclecondition`) and one gear read. See `SaicGearGate.kt`. Nothing is written to the car.

## Playlists

Open Settings, choose **Radio**, **TV** or **My list**, then:

- **Add URL:** downloads the playlist into that tab and saves the address for updates.
- **Import file:** loads an `.m3u`/`.m3u8` file into that tab.
- **Clear list:** empties that tab.
- **Import address list (.txt):** sets up several tabs at once from a text file (below).
- **Update all playlists:** re-downloads every tab that has a saved URL.

A download with no stations in it (such as a Wi-Fi login page) never replaces a saved list.

### Address list file

Put a `.txt` file on a USB stick and choose **Import address list**. Each line names a tab (`radio`, `tv`, `my list`) or sits under a `[tab]` header. A tab can have several playlists, which are joined together. Tabs the file doesn't mention are left alone. Addresses before any header go to the tab selected in Settings. Addresses under an unknown header are skipped. Anything after an address on the same line is ignored. Example ([docs/streams-example.txt](docs/streams-example.txt)):

```
# comments start with #
radio = https://example.com/radio.m3u8
tv = https://example.com/tv.m3u8

[my list]
https://example.com/my-playlist-1.m3u
https://example.com/my-playlist-2.m3u
```

Only `http://` and `https://` entries are kept. Supported tags: `#EXTINF` (name, `group-title`, `tvg-logo`, `tvg-id`/`channel-id`), `#EXTVLCOPT`, and `x-tvg-url`/`url-tvg` in the `#EXTM3U` header.

Formats: whatever the head unit decodes, plus Dolby and DTS audio through the built-in FFmpeg decoder.

### USB video formats

The head unit (MediaTek MT2712) decodes in hardware: **H.264, HEVC (H.265), VP9, VP8, MPEG-4 Part 2 (DivX/Xvid), MPEG-2**. Not AV1. Audio: AAC, MP3, Opus, Vorbis, FLAC on the head unit, and **AC3, E-AC3 (DD+), DTS and TrueHD** through the app's FFmpeg decoder (5.1 is mixed down to stereo).

Files: MP4, M4V, MOV, MKV, WebM, TS/M2TS, AVI, FLV, MPG, 3GP. Not WMV or RM. Best: H.264 or HEVC up to 1080p in MP4 or MKV. 4K and 10-bit HEVC are untested.

Suggested layout:

```
TV/
  Bluey/
    poster.jpg
    Season 1/
      Bluey - S01E01 - Magic Xylophone.mp4
      Bluey - S01E01 - Magic Xylophone.srt
```

## Build

Requirements: JDK 17, Android SDK (compileSdk 35). Create `local.properties` with `sdk.dir=/path/to/Android/sdk`, then run:

```sh
./gradlew testDebugUnitTest lintDebug assembleRelease
```

The release build uses R8 (`isMinifyEnabled`, `isShrinkResources`) to remove unused code from Media3, Guava and Kotlin, and unused resources: about 11 MB, 64-bit ARM only (most of it is the Tailscale relay). It comes out unsigned (`app/build/outputs/apk/release/app-release-unsigned.apk`) and is signed with the platform key afterwards.

GitHub Actions runs the same checks on every push to `main` and on pull requests (`.github/workflows/android.yml`), plus `scripts/check_public_tree.py`, which fails if a key file, an APK or an iCloud duplicate (`name 2.kt`) is committed.

## Sign and install

The app is installed and tested signed with the head unit's platform key (`platform.pk8` and `platform.x509.pem`). **It is not included here and must never be committed.**

```sh
apksigner sign --key platform.pk8 --cert platform.x509.pem \
  --out MG4Streams-platform.apk app/build/outputs/apk/release/app-release-unsigned.apk
apksigner verify --print-certs MG4Streams-platform.apk   # SHA-256 must be c8a2e9bc…92ab8
```

Install over ADB. `adb install` is refused, so push the APK and install it with `pm`:

```sh
adb push MG4Streams-platform.apk /data/local/tmp/
adb shell pm install -r -f -d -t -g /data/local/tmp/MG4Streams-platform.apk   # -g grants storage access for USB
```

Updates must be signed with the same key. After the first install, use the in-app updater (below).

## App updates

Settings > **Check for app updates** looks at the latest release of this repo (set in `app/build.gradle.kts` as `UPDATE_REPO`; change it in a fork). The app also checks quietly once a day and shows a message when there's a new version.

The head unit refuses installs started by the app itself ("not a system app"), so the app downloads the APK with DownloadManager into **Downloads** (`MG4Streams-<version>.apk`), checks it, then opens Downloads. Tap the file and choose Install. The first time, the app asks for storage permission so the file goes in the public Downloads folder. Without it the update stops with a message: a file in the app's own folder is listed in Downloads on the car but can't be opened from there.

Before opening Downloads, the app checks that the file is the same app, has a higher `versionCode`, and is **signed with the same key** as the installed copy. A file that fails is deleted.

### Publishing a release

Releases are built, signed and published by GitHub Actions (`.github/workflows/release.yml`) when a `v*` tag is pushed:

```sh
scripts/release.sh 0.5.2 "What changed"
```

The script checks you're on an up-to-date `main` with nothing uncommitted, bumps `versionName` and `versionCode`, runs the tests and lint, then asks before it commits `Release 0.5.2`, tags `v0.5.2` (the tag message becomes the release notes) and pushes both. The workflow checks the tag matches `versionName`, builds the release APK, signs it with the platform key from the repository secrets, refuses any certificate other than the head unit's, and publishes `MG4Streams-0.5.2-platform.apk`. Follow it with `gh run watch` or in the Actions tab. It can also be started by hand from the Actions tab (Release > Run workflow, with the tag).

Repository secrets (Settings > Secrets and variables > Actions), the same ones DiPlay-MG4 uses:

| Secret | Value |
|---|---|
| `MG4_PLATFORM_PK8_BASE64` | `base64 < platform.pk8` |
| `MG4_PLATFORM_CERT_BASE64` | `base64 < platform.x509.pem` |

To build and publish from a Mac instead (platform key in `~/Developer/DiPlay-MG4/tools`):

```sh
scripts/release.sh 0.5.2 "What changed" --local               # build, sign, check, publish with gh
scripts/release.sh 0.5.2 --local --no-publish                 # only dist/MG4Streams-0.5.2-platform.apk
```

## Code layout

`app/src/main/java/com/mg4/streams/`:

| File | Role |
|---|---|
| `MainActivity.kt` | Screen, playlists, controller connection, video gate |
| `PlaybackService.kt` | Media3 `MediaSessionService` that owns ExoPlayer: background audio, audio focus, retries, FFmpeg audio (Dolby/DTS), USB resume points |
| `StreamMediaSourceFactory.kt` | Per-channel HTTP headers on every request |
| `SaicGearGate.kt` / `ParkedGate.kt` | Read-only gear check over Binder |
| `M3uParser.kt` | Playlist parser |
| `Epg.kt` | XMLTV guide download, filter and cache |
| `StationLists.kt`, `Favourites.kt`, `LogoLoader.kt` | List filtering, favourites, logo cache |
| `UrlListParser.kt` | Address-list `.txt` import |
| `DataUsage.kt`, `Net.kt` | Data-use counter by connection; connection type |
| `Updater.kt` | GitHub release check, download to Downloads, signature check |
| `NetCheck.kt` | Settings > Network check: connection, public address, and a step-by-step stream test |
| `StreamDataSource.kt` | Waits for the relay at start; reconnects when a radio server closes the connection |
| `PlayLog.kt` | Playback log for Save report to USB |
| `DeadStations.kt` | Stations that failed today on this connection, skipped by previous/next |
| `UsbLibrary.kt`, `UsbPositions.kt` | USB sticks: folders, natural sort, episode names, `.nfo`, posters, subtitles; resume points and watched marks |
| `AbcClassic.kt` | What ABC Classic is playing, from the ABC's feed |
| `CoverMatch.kt` | Picks the album a song most likely belongs to |
| `AlbumArt.kt`, `ArtworkPlayer.kt` | iTunes cover lookup; puts the song and its cover in the session's metadata without reloading the stream |
| `LastStation.kt`, `ChannelItems.kt` | The last radio station and its neighbours, kept by the player for a start with the car; stations to player items and back |
| `SongInfo.kt`, `SnapeOs.kt` | Reads artist and song from what the station sends; SnapeOS detection |

`scripts/release.sh` (releases), `scripts/check_public_tree.py` (CI source check), `.github/workflows/` (checks and releases).

## Licence

MIT. See [LICENSE](LICENSE). The licence covers this code only, not the head unit's software, the platform key, or any playlist content.
