# Luma TV

Luma TV **1.0.0** is a native Android TV client with Stremio QR pairing and D-pad navigation. It supports Android 8.0 and later.

Release downloads · [Main APK · 1.0.0](https://github.com/TheKingsFather/luma-tv/releases/download/v1.0.0/Luma-TV-1.0.0.apk) · [Preview APK · 1.0.0](https://github.com/TheKingsFather/luma-tv/releases/download/v1.0.0/Luma-TV-Preview-1.0.0.apk) · [Release notes and checksums](https://github.com/TheKingsFather/luma-tv/releases/tag/v1.0.0)

**Using 0.8.0 or 0.8.1?** Install the preview alongside your current app to keep its settings and pairing. The preview needs its own sign-in. The main APK uses a different signing certificate from those releases, so Android cannot update them in place.

## Android TV 1.0.0

This release brings together the browsing, playback and Live TV changes since 0.9.2.

- **Home** shows unfinished titles and saved picks. Hold OK on a Continue watching card to hide it on this TV while keeping your place.
- **Playback** remembers a working source for each movie or episode. You can also choose a source manually and watch supported trailers inside Luma.
- **Live TV** lets you browse while watching. Press Up with controls hidden for channels, Down for the guide, or open More → Channels to search, revisit recent channels or enter a number.
- **Updates** now match the installed edition. Use the main APK to upgrade an existing main installation. Preview installs separately and requires its own pairing.

## Android TV 0.9.8

- Choose **Trailer** in the featured actions or title details. Press OK to pause or play, Left or Right to seek ten seconds, and Back to return. The embedded player uses YouTube. Some publishers restrict embedding.
- After ten seconds of uninterrupted playback, Luma remembers a fingerprint of the working source per account and movie or episode on this TV. Automatic playback looks for a fresh match and falls back to available alternatives. Manual selection highlights the match. Private viewing skips source memory.
- Hold OK on a **Continue watching** card and confirm **Remove**. This hides the title on this TV without clearing its position or changing the saved library. Playing it again outside private viewing restores eligibility.

## Android TV 0.9.7

On a paired TV, Home shows **Continue watching** in viewing order, most recent first, and **Watchlist** with newer saves first. Movies and Series filter both rows by type. Use **Reorder rows** to move them among your catalogs. Empty rows disappear. Private viewing hides these personal rows on all three tabs.

Unfinished films and episodes with known durations show the time left on their cards and in the featured details for personal rows. The player stops updating the hidden timeline and refreshes it when you bring the controls back.

## Android TV 0.9.6

While watching Live TV, open **More → Channels** to reach the new controls. If your remote sends the Menu key to Luma, it opens the same toolbar. **Up** with the player controls hidden still opens the list on the current channel.

- **Search** looks through the loaded channel names, channel numbers and available now and next listings on this device. Type with the TV keyboard or a phone remote. Choose Search on the keyboard or press Down to move to results. The search does not send your query to add-ons or save it.
- **Recent** lists previously watched channels that are still available, with the newest first. It uses the existing account history and stays hidden in private viewing.
- **123** opens a number pad. Choose digits to preview a channel name, then select **Watch** to switch. Use **Delete** to correct a digit. Remotes with physical number keys keep their original direct jump shortcut.

Back returns to all channels from any of these tools. If the TV keyboard is open, Back closes the keyboard first. In the channel list, Left filters favourites and Right toggles a star.

## Android TV 0.9.5

Open Live to load your channels. The player numbers them in guide order and appends new arrivals so the numbers stay stable throughout a viewing session. The numbers can change when you reopen the player.

| Remote | While watching Live TV |
| --- | --- |
| Up with controls hidden, or More → Channels | Browse the quick list while the current channel plays |
| Right in the quick list | Add or remove a favourite |
| Left in the quick list | Toggle between all channels and favourites |
| Number keys, then OK or a short wait | Jump to the number shown in the list or guide |
| Back during number entry | Cancel the jump |
| Info | Show the channel banner again |
| Down with controls hidden | Open the programme guide |
| CH + / − | Cycle through loaded channels or just favourites |

The five-second banner shows the available logo, current programme, progress and upcoming programme. Progress requires valid programme times.

In **Settings → Live TV**, choose whether to resume the last channel on entry and whether CH + / − cycles only through favourites. Both options start off. The filter in the quick list only changes that list. To change channel surfing during playback, use **More → Surf favourites**.

**Preload neighbouring links** starts on for connected accounts. After playback starts, Luma can ask add-ons for the previous and next channels' links. Links stay in memory for up to 45 seconds. No additional video is started. A channel may still need time to connect or buffer. Private viewing disables preloading and automatic resume. The manual source picker still applies when resuming.

## Android TV 0.9.4

- Open **Settings → Quality** to choose Auto, 4K, 1080p or 720p. Automatic playback gives a preferred source up to 1.25 seconds after the first link arrives. Adaptive playback uses the selected height as a ceiling when possible. Direct files can fall back to a different resolution.
- After 10 seconds of uninterrupted series playback, Luma remembers an account-specific provider identifier for that show. Two failures lower a link’s priority for the current app session. Private viewing skips both types of history. **Sources** shows resolution, dynamic range, audio format and size when providers supply them.
- Open **Live** to load channels. While watching, press **CH + / −** to switch, **Last** to return or **Guide** to see current and upcoming programmes. **Down** opens the guide when controls are hidden. Remotes without dedicated keys can use **More → Programme guide** or **Previous channel**. Channel switching starts automatically, even if you normally choose a source manually.
- Live playback tries alternate links and makes up to two reconnection attempts when the last network source fails. The player checks stalled buffers sooner on live TV and when another link is available.
- Open **Audio & subtitles → Subtitle settings** to shift captions up to five seconds earlier or later in 250 ms steps. Timing applies to the current video. Text size and background persist.
- Hold Left or Right on the timeline or with controls hidden to seek in 10, 30 and 60 second steps. Choose **More → Playback statistics** for a snapshot of track bitrate, resolution, buffered time and dropped frames.
- During the last-ten-second countdown, **OK** starts the next episode and **Back** cancels autoplay for the current episode.

## Android TV 0.9.3

- Search shows matches as add-ons respond. Automatic playback starts with the first playable response and keeps later links available in Sources. Enable Always choose a source to wait for the complete list in add-on order.
- Choose separate audio and subtitle languages in Settings. Add-on subtitles retain their language and can be selected even when automatic subtitles are off.
- Go live returns a channel to its default position. Next appears when another episode is available. The bar shows player volume as a percentage and the screen can sleep when playback pauses.
- The mini player moves away from focused cards. Return to player occupies the logo position while browsing.
- Retry the current link after source failures or choose a different one.

### Xiaomi TV release workflow

After validating each release, run `scripts/stream-install-xiaomi.sh` with the Android build JDK available. Configure `luma.xiaomi.target` in the ignored local.properties or set `LUMA_XIAOMI_TARGET` to the paired TV hostname and ADB port. The script checks the model, stable package, increasing build number and matching signing certificates before streaming the release APK in place. It verifies the installed build number and reopens Luma automatically. It never uninstalls the app.

## Android TV player in 0.9.2

- The floating bar puts the title, source, resolution and timeline above a single row of playback controls.
- Press Up from the buttons to seek, then Down to return to Play. On Vol, use Left and Right to adjust player volume, OK to mute or restore sound, and Down to return to More.
- Open More for stream details, mini player, sleep timer or Back to title. The remote volume keys still control TV audio.

## Fixes in 0.9.1

- Home and Library → Continue watching show only movies and series. Open Live → Continue watching to tune back into a recently watched channel at the live edge. Only channels available in the loaded guide appear.
- Play restarts a finished video. If the next episode has no source, controls for the current video keep working.
- Episode availability respects date-only releases and time zone offsets. Playing a removed title no longer saves it back to your library.

## New in 0.9.0

- Browse with a floating navigation bar, a clock, a profile shortcut and full-screen artwork. Press Up from the first poster row for Play or Episodes, Trailer and Details. Trailer plays inside Luma when a provider supplies an embeddable YouTube video ID.
- Posters show viewing progress and available format metadata. Open Library for Continue Watching, unwatched saves in Watchlist, Movies and Series.
- Open Live → Programme guide to see Now and Next where available. Press Right to toggle a favourite. Recent channels stay on the device and private viewing skips history.
- The floating player shows available track information, a seek thumbnail when a frame can be read, and an autoplay countdown for the next episode.
- Choose Liquid Glass, Cinema OLED or Adaptive in Settings → Theme. Existing theme preferences are respected.

## New in 0.8.1

Open **Settings → Privacy** to choose which add-ons receive searches, turn off missing IMDb score lookups, clear artwork, or see the first 32 hosts contacted during an optional monitoring session. The list stays in memory and clears when you stop monitoring, disconnect or exit the app process.

- **Private viewing** is off by default so Continue Watching keeps working. Turn it on to skip saving and syncing new watch progress. Existing history and deliberate library changes are preserved. Streaming services still receive your requests and can see your IP address.
- **HTTPS is the default.** Account, add-on, artwork and subtitle requests require HTTPS. Provider headers stay on the original HTTPS host and port, including during redirects and playlist playback. Some older sources may stop working. **Allow HTTP video** is a separate opt-in for unencrypted video links and does not relax these other protections.
- **Add-on subtitles** load when you request them. You can enable preloading outside private viewing. Embedded tracks still work as before.
- **Updates** use public GitHub releases without asking for a GitHub token. The player keeps the existing Media3 transfer and buffering code.

## New in 0.8.0

- Hold Left or Right to browse a row. The focus outline stays in place as the posters move. Press Left from the first poster for **View all**.
- Move between rows with Up and Down. Open Details and press Back to return to your selection.
- Movie posters show a yellow IMDb score when available. The title and backdrop change together after you settle on a poster.
- The app opens with the prismatic Luma logo and uses Montserrat throughout the interface.
- Audio, subtitles, sources, playback speed, picture size and sleep timer open in a side panel. Back returns to the previous menu or player control.

## Installing and updating

The main app uses `tv.luma.debug` with debugging disabled. The separate preview uses `tv.luma.preview`.

**Signing change since 0.9.0** — The 0.9.1 main build uses a different certificate from 0.8.0 and 0.8.1. Android cannot install it over those versions. Removing the old main app clears its local settings and pairing. Only proceed if you are ready to pair again. Future in-place updates need the same signing key as the installed build.

Choose **Settings → Check for app updates** to check the latest published stable
GitHub Release. A newer release offers a download with progress and cancellation,
then opens Android's package installer after verification. Android may first ask
you to allow updates from Luma TV, and always requires installation confirmation.
Compatible in-place updates keep your existing Stremio connection and preferences.

Public releases can be downloaded without a GitHub token.

Downloads must match the release's size and SHA-256 digest. The APK must also
have the same package name and signing certificate, a higher version code, the
expected version name, and support the TV's Android version. Failed or canceled
downloads are removed. Android receives temporary read access to the update APK
through a provider limited to the update cache directory.

To publish future updates, create a stable GitHub Release tagged `vX.Y.Z` and
attach `Luma-TV-X.Y.Z.apk` and `Luma-TV-Preview-X.Y.Z.apk` signed with the retained key. GitHub supplies the asset
digest used by the updater. APKs committed to a branch or attached only to a pull
request are not release updates.

## Earlier 0.7.0 validation

Release/debug builds, Android lint and all 56 JVM tests passed. Eighteen distinct
TV checks passed, including five updater cases using signed APK fixtures and a
live unauthenticated GitHub check. See `artifacts/VALIDATION-0.7.0.txt`.

For updater device tests, first run `python3 scripts/prepare-update-fixtures.py`
with `JAVA_HOME` and `ANDROID_HOME` set. Build the release/debug/androidTest APKs,
then run `python3 scripts/run-updater-device-tests.py --serial TV_ADDRESS` with
`ANDROID_HOME` set. The harness verifies fixture transfers and uses the separate
unpaired debug package; it does not grant Android install permission.

## New in 0.6.1

The full player's controls now fade automatically six seconds after a channel
starts playing, even while Pause has remote focus. The first OK press reveals
hidden controls; the next press operates the focused button. Pausing or opening
a player menu keeps the controls visible. Resuming playback or closing the menu
starts the fade timer again, and switching sources cancels the old timer.

This fixes a timer that was checked before the player existed and was not
started when playback began. Version 0.6.1 uses the same signing key as 0.6.0
and installs over it with `adb install -r`.

The no-input regression was reproduced on 0.6.0, then passed on 0.6.1. All 37
JVM tests, Android lint and six TV playback checks passed. See
`artifacts/VALIDATION-0.6.1.txt` for the checks and their limits.

## New in 0.6.0

The full player and mini player show the current decoded video resolution, such
as **1080p**, **1440p** or **2160p**, matching the Fedora player. The badges follow
video-size changes during playback and keep the same value when switching
between full and mini mode. Accessibility descriptions include the complete
pixel dimensions. Unavailable resolution appears as **—**; changing sources,
ending playback or stopping the player clears the previous value.

The resolution comes from Media3's current video size, independently of the
source's advertised quality or the TV's display resolution.

The provided 0.6.0 APK uses a new signing certificate. To replace an installation
signed with the previous key, uninstall the old Luma TV app first, install the
new APK, then pair Stremio again. Uninstalling removes the TV's local connection
and preferences. Later updates signed with this new key can use `adb install -r`.

Release/debug builds, all 37 JVM tests and Android lint passed. Three new device
tests passed on the Xiaomi TV, covering real 1080p/1440p/2160p decoding, full/mini
transitions, audio-only source changes and playback cleanup. See
`artifacts/VALIDATION-0.6.0.txt` for the checks and their limits.

## New in 0.5.0

App dialogs now share one glass surface, typography, spacing and remote-focus
treatment. This includes browse/player sources, audio tracks, embedded/add-on
subtitles, sleep timer, season selection, preferred language, playback failures,
still-watching prompts, source discovery/status messages, disconnect and exit.
Current choices have a mint checkmark and receive initial focus. Long lists
scroll within the panel, with a consistent Close action and Back cancellation.

Brief feedback such as saved-library and sleep-timer messages uses a matching
glass notice that fades after four seconds without taking remote focus.
Nested player menus retain their dialog state until the active menu closes;
releasing the player dismisses its open menus.

Install with `adb install -r artifacts/Luma-TV-0.5.0.apk`.

## New in 0.4.1

The browse header uses one wider, centered glass bar with Search inside it and
five evenly spaced section tabs. The active section has a mint dot, and remote
focus highlights the whole tab. The browse header no longer repeats the Luma
logo. Settings remains available at the top right.

Install with `adb install -r artifacts/Luma-TV-0.4.1.apk`.

## New in 0.4.0

Movie and series cards expand after 350 ms of D-pad focus, keeping their artwork
height while widening into a landscape preview. Backdrop artwork, logos or title
text, year and rating appear over a dark gradient. Moving focus away collapses
the card. Horizontal rows move neighbours aside and reveal the whole preview;
catalog grids retain their positions and raise the preview within the row bounds.
Live/landscape cards retain their existing proportions and artwork treatment.

The exit prompt now uses Luma's logo, rounded teal/violet material and matching
remote-focus buttons. **Stay** is selected initially. Back dismisses the prompt;
leaving requires selecting **Exit Luma**.

The update uses the existing signing certificate and can be installed with
`adb install -r artifacts/Luma-TV-0.4.0.apk`. Signing keys and account data are
not part of this repository. See `artifacts/VALIDATION-0.4.0.txt` for build and
device-check results.

## Connect your account

1. Open **Luma TV** from the TV's apps list.
2. Scan the QR code with your phone's camera.
3. Connect on the official `link.stremio.com` page. The TV detects the connection and loads your installed add-ons and library.

You can also visit `link.stremio.com` and enter the code shown on the TV. Codes expire after ten minutes in Luma; select **New code** to renew. **Explore the interface** browses the public Cinemeta catalog before connecting.

Manage provider installation/configuration in Stremio on your phone, then choose **Settings → Refresh Stremio** on the TV. Disconnecting removes this app's account data from the TV.

## Changes carried over from Fedora (0.3.0)

- Live only includes declared channel, TV, IPTV, sport and event types. Anime, generic download libraries, replays, highlights and archives are excluded.
- Live includes every browseable Live catalog, without the previous twelve-row limit. Entering a fresh Live section refreshes the account's add-ons and each configured Live manifest before loading catalogs. Unavailable providers retain their saved manifest. Providers with no enabled catalogs show a configuration hint.
- Artwork fits inside its frame without cropping. Live uses landscape cards, square artwork declarations are respected, titles use two lines, and catalog grids wrap according to card widths.
- The original folded-light Luma logo from Fedora is included in the app, launcher icon and TV banner.
- Back restores the same listing views, artwork, loaded pages, focus and scroll positions. Playback ending on a Live channel returns to the retained listing. Browsing another top-level section invalidates the previous section's pages; returning to Live then refreshes it. Settings → Refresh Stremio also invalidates retained pages.
- Playback remains embedded in Luma. The **Mini player** control keeps the same Media3 engine and video surface while browsing. **Return to player** or **↗** restores full playback. **×** stops it. Pause, ten-second seek and mute controls work with the D-pad. A connected keyboard can use **P** to toggle mini/full mode.

The TV mini player stays inside Luma. Pressing Home or opening another app pauses playback; returning resumes it only if it was previously playing. It does not request overlay permissions or depend on Android TV system picture-in-picture support. Closing Luma releases playback. Configuration changes keep the browser and video surface alive.

## Included features

- Glass panels, ambient teal/violet backgrounds, large typography, custom artwork loading and remote focus animations.
- Stremio device linking, installed add-on collection, library, continue watching and queued progress synchronization.
- Home, Movies, Series, Live catalogs, catalog pagination, search, title details, season/episode selection and future-episode guards.
- Direct source discovery, provider request headers, manual source choice and automatic failover.
- Media3 playback with seek, audio/embedded subtitle selection, add-on subtitles, next episode, still-watching prompt and sleep timer.
- Device-bound Android Keystore encryption for account/session, configured add-on URLs, library cache and pending sync changes.
- Verified GitHub release downloads and in-app handoff to Android's update installer.

This is an initial implementation, not full Alder feature parity. It plays direct HTTP(S) video streams from your installed add-ons. Raw torrent/infoHash-only playback is not included. Playback codecs depend on the device; the native FFmpeg extension, DRM-license setup, IntroDB/chapter-skip integration, multi-profile PINs and Android TV Watch Next publishing are not included in this build. Add-on installation is managed in Stremio. No Alder source or bundled assets were copied into the app.

## Build

The project uses Gradle 8.9, Android Gradle Plugin 8.5.2, JDK 17+ and Android SDK 34. Media3 1.3.1 is pinned for compatibility with this installed SDK/toolchain. Set your own `sdk.dir` in `local.properties` or use `ANDROID_HOME`.

```bash
./gradlew :app:assembleRelease
./gradlew :app:testDebugUnitTest :app:lintDebug
```

The release variant currently uses the local development signing key for sideload testing. Preserve that key to update this installation. It is not configured for Play Store publishing.

To install the published APK using ADB, replace `TV_ADDRESS` with your TV address.

```bash
adb connect TV_ADDRESS
adb -s TV_ADDRESS install -r Luma-TV-0.8.0.apk
```

## Implementation map

| File | Purpose |
|---|---|
| `Models.java` | Add-on capabilities, catalogs, title/video/source records |
| `StremioClient.java` | Linking API, account/library API, parallel add-on requests |
| `SessionStore.java` | AES-GCM / Android Keystore storage |
| `LumaApp.java` | Account state, cached library and serialized sync writes |
| `Glass.java` | TV styling, glass material, icons, visible-only image loading |
| `GlassDialog.java` | Shared modal surface, scrolling choices, confirmations and remote focus |
| `GlassNotice.java` | Transient glass status messages without focus changes |
| `PosterCard.java` | Focus delay, animated backdrop previews, row scrolling and grid bounds |
| `ExitDialog.java` | Branded exit prompt with Stay selected by default |
| `MainActivity.java` | Pairing, browsing, search, library, details and settings |
| `PlayerPanel.java` | Persistent embedded/mini player, controls, tracks, source recovery and progress |
| `PlayerActivity.java` | Compatibility entry point and playback request model |

The background image pipeline gives backdrops their own workers and only schedules visible poster cards. Retained browse pages own their asynchronous catalog callbacks: requests may finish on a detached page without replacing the active screen. Switching sections invalidates those pages, and late results are discarded. Other screens use a screen generation token to drop stale callbacks. Progress writes are serialized and retained locally when the server is unavailable. Subtitle requests use a separate data source so video-provider request headers are not forwarded to subtitle hosts.

## Validation

For 0.5.0, the release/debug builds, all **37 JVM tests**, and Android lint passed.
**15 distinct device checks** passed on the Xiaomi TV: seven shared-dialog/notice
checks, six poster/exit regressions, and two player-menu regressions using local
video in the separate debug package. Source-list screenshots were visually
checked; a pixel comparison verifies that scrolling leaves the heading intact.
The release APK retains the existing certificate and was installed with
`adb install -r`. See `artifacts/VALIDATION-0.5.0.txt` for the runs and limits.

For 0.4.1, the release build and Android release lint passed. On the Xiaomi TV,
the header's equal tab widths and spacing were checked visually and through
accessibility bounds. D-pad traversal, opening Search and Settings, and returning
to browse passed. The APK retains the existing signing certificate and was
installed with `adb install -r`. See `artifacts/VALIDATION-0.4.1.txt`.

For 0.4.0, the Gradle release build, all **37 JVM checks** and Android lint
passed. All **six PosterExitUiTest checks passed on the Xiaomi TV running
Android 14**: expansion/collapse/debounce, unchanged Live dimensions, horizontal
row visibility, grid bounds, default Stay/Back behavior and explicit exit.
These tests use generated views on a debug-only activity and leave account and
library settings alone. The final release APK uses the same certificate as
the installed 0.3.0 app and was installed with `adb install -r`.

Debug builds use the separate `tv.luma.dev` package, keeping fixtures apart
from the owner's release account and preferences. Install both debug APKs, then
run the isolated UI suites on a connected device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class tv.luma.GlassDialogUiTest,tv.luma.PosterExitUiTest \
  tv.luma.dev.test/androidx.test.runner.AndroidJUnitRunner
```

Fixture screenshots and validation logs are in `artifacts/`. Signing keys,
personal screenshots and account data are excluded from the repository.

### Earlier 0.3.0 verification

The official Gradle release build, **all 37 JVM checks**, and **Android lint** passed. Version 0.3.0 was installed over 0.1.0 on the TV at `192.168.1.8:44289`; Android reported successful installation and a successful cold launch. The package reports version code 3 / version name 0.3.0, and MainActivity is the resumed activity. No Luma crash was reported during the launch check.

The first fallback APK was rejected because its resource table was compressed. The downloadable APK is now the standard Gradle release build, with its resource table uncompressed and aligned, and the same signing certificate as 0.1.0. The fallback packaging and package checker were corrected too. See `artifacts/VALIDATION-0.3.0.txt`.

The six new `NavigationPlaybackTest` device tests cover retained view/focus/scroll identity, catalog pagination, late responses, mini/full engine and playback state, Live completion, and background pause/resume. Their sources compile, but these regressions have not been run on an unpaired emulator. The TV launch check does not validate every provider stream or mini-player transition.

On a machine/session with ADB access:

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=tv.luma.NavigationPlaybackTest
```

`scripts/build-local.py` is a fallback for this workspace. It compiles the current Java sources and all pinned dependency resources using the installed SDK and the dependency model/cache from the previous successful Gradle build, merges the unchanged dependency dex, aligns and signs the APK with the same local key. New machines should use the normal Gradle build instead. `scripts/test-offline.py` runs the account-free JVM fixtures without opening sockets.

The following describes the original 0.1.0 validation, not a device run of this update:


The JVM suite tests capability filtering, URL encoding, search requirements, future episodes, proxy headers, mixed provider failures, included streams, deduplication and metadata fallback. Device instrumentation checks live QR creation/pending state, QR decode, public Cinemeta browse/search/series metadata, Keystore encryption, H.264/AAC fixture playback, pause/seek, and the browse-to-details UI path.

Authenticated account import and cloud watch-state writes need the owner to finish phone pairing; no account credentials were extracted from other TV apps. Successful device tests of the public API do not establish every third-party add-on's availability or stream compatibility.

References used for the protocol and player:

- [Stremio add-on protocol](https://github.com/Stremio/stremio-addon-sdk/blob/master/docs/protocol.md)
- [Stremio linking/API request definitions](https://stremio.github.io/stremio-core/src/stremio_core/types/api/request.rs.html)
- [Stream objects and request headers](https://stremio.github.io/stremio-addon-sdk/api/responses/stream.html)
- [Android Media3 player lifecycle](https://developer.android.com/media/media3/exoplayer/hello-world)
