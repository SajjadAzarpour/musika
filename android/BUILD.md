# Build موزیکا | MUSIKA

Source code for a native Android app. The Gradle wrapper is committed; no SDK binaries are shipped.

Requirements: JDK 17, Android SDK with platform 36 (build-tools 35+). Pinned dependency versions are a conservative reproducible baseline, NOT a claim to be the latest versions.

1. Open the `android` directory in Android Studio, or use the command line.
2. Set `sdk.dir` in your local `local.properties` (gitignored) if the SDK is not at its default location.
3. Run `./gradlew :engine:test :app:assembleDebug` (Windows: `gradlew.bat ...`).
4. Launch on API 26+; the default source is an offline demo and the audio is an original synthesized WAV bundled with the app.
5. Live sources are deliberately OFF. Their HTML adapters are candidate integrations, not 20 tested production crawlers. See `../data/sources.json` and `../docs/SOURCE_AUDIT.md`.

### Toolchain pinned in this working copy

- Gradle 8.9 (wrapper), AGP 8.7.3, Kotlin 2.0.21, JDK 17 (`JAVA_HOME`), compileSdk 36 / minSdk 26.
- These are slightly older than the original plan notes (AGP 8.10.1/Gradle 8.11.1) because they match the artifacts available on this machine's local mirror; they are mutually compatible and the code uses no newer API.

### Flaky-network helper (optional, this machine only)

This environment's middlebox intermittently returns fake 404s for Google Maven. Two opt-in mitigations exist; both are OFF on normal networks:

- `-PlocalMirror=F:/Musica/local-maven-repo` — file-based Maven mirror maintained by `~/.gradle/init.d/offline-mirror.gradle` (a global init script on this machine; harmless on open networks). `local-maven-repo/` is gitignored and seeded from a previous local build; `tools/build_with_prefetch.sh` extends it automatically until the build is green.
- `-Pmusika.depsMirror=true` — routes repository traffic through the local retry-cache proxy in `tools/maven_proxy.py` (start it with `python tools/maven_proxy.py`).

Typical resilient run: `python ../tools/maven_proxy.py &` then `bash ../tools/build_with_prefetch.sh :engine:test :app:assembleDebug`.

Core-only verification without Android/Gradle: `../tools/run_core_tests.sh`. It needs an installed Kotlin compiler whose `lib` directory contains `kotlinx-coroutines-core-jvm.jar`.

No store SDK, API secret, payment bypass, remote backend, analytics SDK, downloaded executable plugin, or commercial music files are included. Billing intentionally returns NotConfigured; it never fakes payment success.
