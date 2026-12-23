# ZERAVRIX Cataloge RS verification

## Compatibility baseline

The original ZIP contains the Kotatsu Parsers snapshot at `4d1e521aef7e4d9f41c65adda5e274509e93807c`. Its SHA-256 is `CCF36A6F54650E82951C531F3746DACFA6CD50E5273DD414C079752773AA306B`. The comparison point is the `cataloge-rs-baseline` tag. Keep the previous known-good dependency pin for any deployed app.

[RegistryTest](../src/test/kotlin/org/zeravrix/cataloge/rs/RegistryTest.kt) constructs a parser through every generated factory branch. [registry.tsv](../src/test/resources/registry.tsv) stores the source key, display name, locale, content type, original broken flag, configured domains and class suffix in generated enum order. [ids.tsv](../src/test/resources/ids.tsv) stores the source key and hashes for `/title/7`, `/chapter/42`, `/pages/2.jpg` and the integer `987654321`. Both fixtures come from the unrenamed library. The generator preserves this order across filesystems and rejects duplicate keys.

## Baseline checks

The default suite verifies registry and ID compatibility, link resolution, page identity, adaptive offsets, search model conversion and intent filter generation. Live requests are opt-in, limited to one selected registration and run sequentially. The Gradle offline flag controls dependency resolution. FixtureContext intercepts test requests in memory.

## What the tests cover

The original snapshot failed 10 of 14 targeted checks. All inputs in the regression suite are synthetic. There are no production cookies, login sessions or live requests in the fixtures.

| Test | What it verifies |
|---|---|
| RegistryTest | All 1,256 factories, original source metadata, domains, class mappings, order and 12 saved ID samples |
| PagingContractTest and PaginatorTest | Interleaved queries and filters, first pages 0 and 1, alternate search settings, stale responses, identical sessions, expiry and empty final pages |
| PilotTest and RequestContractTest | Kumapage form encoding, tag browsing, single-page termination, empty and unexpected layouts, missing links and 300 ordered chapters. ManhwaIndo image order, cancellation, missing or repeated URLs and user-agent overrides |
| FamilyTest | Three-page reader fixtures for Madara, MangaReader and ZeistManga, plus NetTruyenX relative, lazy and missing covers |
| PageValidationTest | An empty final page succeeds and a repeated title ID fails even when the displayed title changes |

The ManhwaIndo fixture simulates a 405 response for the middle image's HEAD request. The old parser returned images 1 and 3. The new parser returns all three after one chapter GET and zero HEAD requests. Its image loader still needs to handle a real GET or decode failure. Kumapage now selects the chapter table once and reuses a date formatter across the 300 rows. The recognized empty markers are `.no-results` and `.empty-results`. Real site layouts remain unverified.

Each paginator keeps up to 32 list sessions with 64 learned offsets each. Entries expire after 15 idle minutes on the next lookup. These limits are implementation choices. Device memory and latency have not been benchmarked.

After tests, `build/reports/adapter-handlers.tsv` identifies the implementing classes for list, details and page extraction for each key. Use this to distinguish inherited behavior from overrides. The report describes code paths. It does not indicate website health.

## Phone integration checklist

| Component | Standalone | Phone plan |
|---|---|---|
| Gradle runtime | JDK 17, Gradle 9.0.0 | JDK 17, Gradle 9.0.0 |
| Kotlin / KSP | 2.2.10 / 2.2.10-2.0.2 | Compile the included build independently |
| JVM target | 8 | 11 |
| OkHttp / Okio | 5.1.0 / 3.16.0 | 5.2.1 / 3.16.1 |
| JSON | org.json 20240303 | Exclude the dependency and use Android JSON |

1. Pin the included build and remove the previous dependency, substitutions and overrides. Update app and test imports to `org.zeravrix.cataloge.rs` and the compiler opt-in to `org.zeravrix.cataloge.rs.InternalParsersApi`. Keep the application ID and saved source names.
2. Follow the [composite example](../README.md#use-from-another-project). Enable core library desugaring with NIO support. Run `./gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency zeravrix-cataloge-rs` in Phone. Check the resolved OkHttp, Okio and JSON versions and ensure only one source model is present.
3. Build and test the app on Android. Check bookmarks, pinned sources, filters, backup restore, offline reading and resume. Empty searches must leave the host alone. Cancelling a mirror probe must preserve the existing host. Check incomplete chapters remain retryable.

See the [reproducible Phone integration](phone-integration.md) for the pinned app revision and test procedure. Updating the library does not change an installed APK. No live service has been certified, no replacement domain has been approved and no broken flag has been cleared.
