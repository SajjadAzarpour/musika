# Build موزیکا | MUSIKA

Source code for a native Android app. The Gradle wrapper is committed; no SDK binaries are shipped.

Requirements: JDK 17, Android SDK with platform 36 (build-tools 35+). Pinned dependency versions are a conservative reproducible baseline, NOT a claim to be the latest versions.

1. Open the `android` directory in Android Studio, or use the command line.
2. Set `sdk.dir` in your local `local.properties` (gitignored) if the SDK is not at its default location.
3. Run `./gradlew :engine:test :app:assembleDebug` (Windows: `gradlew.bat ...`).
4. Launch on API 26+; the default source is an offline demo and the audio is an original synthesized WAV bundled with the app.
5. Live sources are deliberately OFF. Their HTML adapters are candidate integrations, not 20 tested production crawlers. See `../data/sources.json` and `../docs/SOURCE_AUDIT.md`.

## Signed release build

Delivered outputs and installations on the owner's phone use signed Release builds by default. Debug outputs require an explicit request for Debug. Compile and test tasks may still use debug variants internally without advancing release versions.

Run `scripts/build-release.ps1` from this directory (from the repository root, use `android/scripts/build-release.ps1`). For each successful release build it increments `versionCode` and the patch part of `versionName` once, then creates both a signed APK and a signed Android App Bundle. A failed build restores the previous version values.

The release key and its local Gradle properties live in `keystore/`, which is intentionally ignored by Git. Back up `keystore/musika-release.jks` and `keystore/signing.properties` securely. Restore the same files before a release build on another machine; never generate a replacement key for an existing app listing.

### Toolchain pinned in this working copy

- Gradle 8.9 (wrapper), AGP 8.7.3, Kotlin 2.0.21, JDK 17 (`JAVA_HOME`), compileSdk 36 / minSdk 26.
- These are slightly older than the original plan notes (AGP 8.10.1/Gradle 8.11.1) because they match the artifacts available on this machine's local mirror; they are mutually compatible and the code uses no newer API.

### Flaky-network helper (optional, this machine only)

This environment's middlebox intermittently returns fake 404s for Google Maven. Two opt-in mitigations exist; both are OFF on normal networks:

- `-PlocalMirror=F:/Musica/local-maven-repo` — file-based Maven mirror maintained by `~/.gradle/init.d/offline-mirror.gradle` (a global init script on this machine; harmless on open networks). `local-maven-repo/` is gitignored and seeded from a previous local build; `tools/build_with_prefetch.sh` extends it automatically until the build is green.
- `-Pmusika.depsMirror=true` — routes repository traffic through the local retry-cache proxy in `tools/maven_proxy.py` (start it with `python tools/maven_proxy.py`).

Typical resilient run: `python ../tools/maven_proxy.py &` then `bash ../tools/build_with_prefetch.sh :engine:test :app:assembleDebug`.

Core-only verification without Android/Gradle: `../tools/run_core_tests.sh`. It needs an installed Kotlin compiler whose `lib` directory contains `kotlinx-coroutines-core-jvm.jar`.

Poolakey 2.2.0 is included for Cafe Bazaar subscriptions. There is no payment bypass, remote billing backend, analytics SDK, or commercial music file included.

## Cafe Bazaar subscription configuration

The supplied public RSA key and four product IDs are saved in the ignored `bazaar.properties`. The plans are `_30_low` (پایه), `_30_med` (استاندارد), `_30_high` (پیشرفته), and `_30_ultra` (اولترا). Their monthly limits and local search concurrency are defined in `app/src/main/java/ir/musika/app/billing/SubscriptionPlans.kt`; prices are read from Bazaar at runtime and a plan is not purchasable when Bazaar does not return its subscription SKU and price. Keep the old single-product `subscriptionProductId` empty.

Fill the ignored `android/bazaar.properties` file (or copy `bazaar.properties.example` to it on another machine):

```properties
rsaPublicKey=BASE64_PUBLIC_RSA_KEY_FROM_BAZAAR
subscriptionProductId=
subscriptionProductIds=_30_low,_30_med,_30_high,_30_ultra
```

The RSA value is the Bazaar application's **public billing key**, not the Android signing key or its password. Keep it on one line without PEM headers. Configure all products as subscriptions in Bazaar; their prices and billing periods are controlled there. Build again with `scripts/build-release.ps1` after changing these values. If the RSA key or product list is empty, purchase/restore controls remain disabled and the free tier works. Malformed RSA keys fail closed.

Both debug and release builds use Poolakey with RSA signature checks enabled. No fake subscription state is restored. The selected product is passed to `subscribeProduct`; `getSubscribedProducts` restores the signed inventory and determines the highest active tier. Downloads, retries, and playlist creation use that verified tier. An active subscriber may purchase only a strictly higher tier. Before checkout the UI explains that this is a separate purchase, with no transfer of the old plan's price or remaining time and no automatic cancellation by the app. The provider binds that confirmation to freshly verified ownership; if ownership changed, checkout stops and inventory refreshes. Subscription products are never consumed.

The free plan permits 5 lifetime downloads and 2 personal playlists. The monthly plans permit `_30_low`: 50 downloads / 5 playlists / 3 concurrent search sources; `_30_med`: 150 / 10 / 4; `_30_high`: 500 / 20 / 5; `_30_ultra`: unlimited / unlimited / 6. Subscription download caps use the previous 30 days. Reservation and completion accounting use Room transactions so simultaneous requests cannot pass the same limit. Failed/cancelled downloads release their reservations; acquired files and playlists remain when a plan changes. Upgrading preserves rolling usage and applies the new cap. Counters live on the device and reset if app data is cleared.

An exhausted download quota opens a root-level dialog from any download or retry entry point, with a button opening the subscription page and selecting the first higher tier (or the entry tier for free users). A read-only quota preflight avoids resolving audio for blocked requests; final reservation/retry checks remain atomic and catch competing requests. Previously acquired tracks can still be downloaded again without an extra quota slot. Queued/running reservations are shown in the dialog. Dismissing the dialog does not launch checkout.

Poolakey does not supply an expiry timestamp in `PurchaseInfo`. The existing quota engine receives a 60-second authorization lease after each successful store query, not a fabricated monthly expiry. The UI does not present that lease as an expiry date. A failed query grants no premium access for the download; the free quota remains usable. There is no offline premium cache. Accurate expiry dates and independent revocation checks would require a server-side Bazaar API integration.

Connections, Activity-result registrations, and SDK worker threads are closed after each operation. A pending payment is scoped to the Activity lifecycle; after rotation or process recreation, foreground restore recovers any completed subscription. Duplicate purchase taps are blocked while a billing operation is running.

Verify on a device with Bazaar: price retrieval for all four products, successful purchase, cancellation, restore, another Bazaar account, expiry/refund, missing Bazaar, connection failure, and each quota boundary. The repository's local properties are ignored; never commit them.

Official reference: https://github.com/cafebazaar/Poolakey (tag 2.2.0).

Quota dialog and upgrade integration: both Kotlin variants compiled, the signed APK/AAB release script completed (`0.1.22-foundation`, code 23), and APK signature verification passed. Static review covered final atomic quota checks, retained usage, higher-tier-only checkout, missing prices, and signed ownership changes between confirmation and purchase. No automated tests or real Bazaar payment were run for this change; no device was connected for installation.

### Subscription presentation

Each tier has a vector emblem and color shared by the purchase cards and active-plan home badge. Selection transitions are short; the welcome animation runs once for one second and does not process audio. A welcome is emitted only after a verified purchase or an explicit restore of a newly recognized plan. Cancelled, invalid and unavailable purchases never trigger it; normal foreground restores do not repeat it.

The purchase footer stays visible while the four cards scroll. Missing store prices disable checkout and show the store error with a retry action. An active plan shows usage and an action to return to music; selecting a higher plan shows an upgrade action and a separate-purchase confirmation. The current or a lower tier cannot be bought again. Ultra has no higher upgrade. Small screens and large fonts use a stacked home header and scrollable dialogs.

Debug-only `ui/SubscriptionPreviews.kt` provides presentation previews for the active screen and welcome dialog without modifying billing state. The debug UI was inspected on a headless Android emulator at standard size and at 320 dp width with 150% font scaling. Focused billing-policy tests and the engine tests pass. The unrelated legacy `VisualizerAudioProcessorTest` references removed playback classes; the focused billing run excludes that source through a temporary Gradle init script, leaving the repository's test configuration unchanged. A real Bazaar purchase, cancellation and restore still require a signed release and store account/device validation.

### Lightweight decorative motion

`ui/LightMotion.kt` draws eight cached vector particles per accent and updates only their draw state at a maximum of 20 Hz. Events finish in 650–2200 ms at normal system animation speed; no emitters run continuously. Entry accents decorate the home mark, Plus card, search hero and selected subscription emblem. Favorite additions and download completion have short success bursts; existing favorites/completed files do not celebrate again just from being displayed. Home discovery tiles also respond to presses with a small scale transition.

One lifecycle, battery saver and animator-scale observer is shared by the app. Decorative motion is disabled on low-RAM devices, in battery saver, with system animator scale zero, in the background, outside the viewport and behind the full-screen player. It cancels immediately and does not replay a consumed event on scrolling back or resuming. Particle geometry and radii are cached, frame state is read only while drawing, and the effects have no image decoding, blur, audio input or playback processing. `ui/LightMotionPreview.kt` in the debug source set lets developers inspect favorite/completion transitions without accessing storage, audio or billing.

Emulator inspection confirmed moving search particles, the favorite burst, completion state and live suppression when animator scale is zero or battery saver is enabled. The home renderer's frame count stayed at 45 across idle samples after its entry effects finished. This checks that the decorative timers stop; it is not a performance measurement for physical phones or a frame-rate guarantee.

### Compact interface

Home, search, subscription, settings and library screens use shorter headings, icon actions and visual benefit/usage indicators. Shared `IconAction` controls have 48 dp touch targets, spoken labels, selected-state semantics and long-press tooltips. Track metadata, store prices, monthly periods, quota counts, error messages and destructive confirmations remain explicit. Subscription details are available from the information icon; narrow displays or large fonts stack prices below benefits. The search field follows the dark palette with a green focus outline.

The debug APK compiled successfully. Headless emulator inspection covered home/search/settings/library layouts, the subscription information dialog, missing-store purchase protection and the playlist action tooltip. Debug presentation previews covered long price text and an active plan at 320 dp width with 150% font scaling, without granting an application entitlement. No automated tests or physical-device purchase checks were run for these interface changes.

### Live player spectrum

The player visualizer reads decoded PCM through a read-only `ForwardingAudioSink` tap in Media3. A 2048-sample FFT with 50% overlap produces 48 logarithmic bands, tagged with each window's presentation time so the UI can select data near the playhead. The tap analyzes a duplicate `ByteBuffer`, then forwards the original buffer unchanged. It stores only a bounded history of band levels, runs only while the full player visualizer is visible, and publishes at up to 30 Hz (15 Hz under the reduced animation/power budget). No Android audio permission or `AudioProcessor` is used. If Media3 supplies an unsupported non-PCM format, the visualizer remains still while playback continues.

The visualizer extrapolates the UI playhead between the player's slower position updates and stops analysis on pause, buffering, backgrounding, hidden player panels, or when scrolled out of view. PCM analysis never mutates the audio buffer or inserts work into Media3's audio-processor chain. The signed release compiled and installed on the connected phone; listening on-device remains the final check for perceived synchronization and sound quality.

References: https://developer.android.com/reference/androidx/media3/exoplayer/audio/ForwardingAudioSink, https://developer.android.com/reference/androidx/media3/exoplayer/audio/AudioSink

### Subscription benefit cards

The subscription screen now explains each tier in visible text: a short listening-oriented description, download allowance over 30 days, playlist allowance and relative search speed. Limits come directly from the existing product catalog. Unlimited allowances use the word «نامحدود». Tier color gradients, decorative vector emblems, metric panels and a text selection badge add hierarchy; all four cards show their benefits without expansion. Large fonts/narrow screens stack the metric panels and selection badge. Current usage follows the plan cards, and a short note explains that network/source conditions also affect search speed. Store prices, purchase/restore guards and verified entitlements are unchanged.

The signed Release APK/AAB built successfully with release lint checks. Release emulator inspection covered the cards, unlimited tier, unavailable-store disabled checkout, changing the selected tier, and a 320 dp display at 150% font scale. No automated tests or actual purchases were performed for this visual change.
