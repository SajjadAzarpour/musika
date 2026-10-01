# Musika project rules

## Android release builds

- Always deliver and install signed Release outputs for build requests, including builds used for testing on the owner's phone. Do not deliver or install Debug builds unless the owner explicitly requests Debug for that task.
- For every requested release build, use `android/scripts/build-release.ps1` from the repository root, or `scripts/build-release.ps1` from the `android` directory. Do not invoke `assembleRelease` or `bundleRelease` directly.
- The script validates the local signing key before changing versions, increments `versionCode` and the patch part of `versionName` once per build request, then creates both the signed APK and signed Android App Bundle. It restores the previous versions if the build fails.
- Keep reusing `android/keystore/musika-release.jks` and `android/keystore/signing.properties`. These files are local-only and must never be committed or printed. If either is missing, stop and ask for the existing key to be restored; never create a replacement for an existing app identity.
- Debug, compile, and test tasks do not increment release versions.

## Cafe Bazaar billing

- Use Poolakey subscription APIs with RSA verification enabled. Never use a fake paid entitlement, disable signature checks, or consume a subscription product.
- Billing values are read from local `android/bazaar.properties`; use the Bazaar public billing RSA key and the subscription product ID supplied by the owner. Leave them empty until supplied; never invent credentials or a product ID.
- Keep billing configuration out of Git and preserve the existing Android signing identity when rebuilding. Verify the subscription against Bazaar's signed inventory before unlimited downloads; do not infer an expiry from the original purchase date.
- The owner supplied four monthly products: `_30_low`, `_30_med`, `_30_high`, `_30_ultra`. Their catalog is `billing/SubscriptionPlans.kt`. Multi-plan billing and upgrades are authorized: an active subscriber may buy only a strictly higher tier after signed inventory is checked. Keep the legacy single-product setting empty. Do not invent prices or benefits, consume subscriptions, or claim automatic cancellation/proration of the old product; explain the separate purchase before an upgrade. Always apply the highest verified active tier and preserve rolling quota usage.
