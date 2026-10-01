# Build موزیکا | MUSIKA

Source code for a native Android app. The Gradle wrapper is committed; no SDK binaries are shipped.

Requirements: JDK 17, Android SDK with platform 36 (build-tools 35+). Pinned dependency versions are a conservative reproducible baseline, NOT a claim to be the latest versions.

1. Open the `android` directory in Android Studio, or use the command line.
2. Set `sdk.dir` in your local `local.properties` (gitignored) if the SDK is not at its default location.
3. Run `./gradlew :engine:test :app:assembleDebug` (Windows: `gradlew.bat ...`).
4. Launch on API 26+; the default source is an offline demo and the audio is an original synthesized WAV bundled with the app.
5. Live sources are deliberately OFF. Their HTML adapters are candidate integrations, not 20 tested production crawlers. See `../data/sources.json` and `../docs/SOURCE_AUDIT.md`.

## Signed release build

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

The supplied public RSA key is saved in the ignored `bazaar.properties`. The current UI presents four owner-supplied 30-day plans: `_30_low` (پایه), `_30_med` (استاندارد), `_30_high` (پیشرفته), and `_30_ultra` (اولترا). Their exact IDs are retained in `app/src/main/java/ir/musika/app/billing/SubscriptionPlans.kt`. Selection is UI only and survives recreation; prices and benefits remain unspecified, and purchase is disabled. The legacy `subscriptionProductId` remains empty until multi-plan billing logic is implemented. Do not fill it with an arbitrary default plan or connect the selected UI plan to the old single-product purchase flow.

Fill the ignored `android/bazaar.properties` file (or copy `bazaar.properties.example` to it on another machine):

```properties
rsaPublicKey=BASE64_PUBLIC_RSA_KEY_FROM_BAZAAR
subscriptionProductId=SUBSCRIPTION_PRODUCT_ID_FROM_BAZAAR
```

The RSA value is the Bazaar application's **public billing key**, not the Android signing key or its password. Keep it on one line without PEM headers. The product must be configured as a subscription in Bazaar; its price and period are controlled there. Build again with `scripts/build-release.ps1` after changing these values. With either value empty, purchase/restore controls remain disabled and the free tier works. Malformed RSA keys fail closed.

Both debug and release builds use the real Poolakey provider with RSA signature checks enabled. No fake subscription state is restored. The SDK's `subscribeProduct` opens Bazaar payment; `getSubscribedProducts` restores the current account's signed subscription inventory and is checked before each download. A missing, refunded, mismatched, or unverified subscription never grants unlimited downloads. Subscription products are never consumed.

Poolakey does not supply an expiry timestamp in `PurchaseInfo`. The existing quota engine receives a 60-second authorization lease after each successful store query, not a fabricated monthly expiry. The UI does not present that lease as an expiry date. A failed query grants no premium access for the download; the free quota remains usable. There is no offline premium cache. Accurate expiry dates and independent revocation checks would require a server-side Bazaar API integration.

Connections, Activity-result registrations, and SDK worker threads are closed after each operation. A pending payment is scoped to the Activity lifecycle; after rotation or process recreation, foreground restore recovers any completed subscription. Duplicate purchase taps are blocked while a billing operation is running.

After the real key/product are supplied, verify on a device with the published/sandbox Bazaar app identity: price retrieval, successful subscription, cancellation, restore after reinstall/rotation, another Bazaar account, expiry/refund, missing Bazaar, connection failure, and the free/unlimited download limits. No live transaction can be verified with the blank configuration in this build.

Official reference: https://github.com/cafebazaar/Poolakey (tag 2.2.0).
