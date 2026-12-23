# ZERAVRIX Cataloge RS verification

## Compatibility baseline

The original ZIP contains the Kotatsu Parsers snapshot at `4d1e521aef7e4d9f41c65adda5e274509e93807c`. Its SHA-256 is `CCF36A6F54650E82951C531F3746DACFA6CD50E5273DD414C079752773AA306B`. The comparison point is the `cataloge-rs-baseline` tag. Keep the previous known-good dependency pin for any deployed app.

[RegistryTest](../src/test/kotlin/org/zeravrix/cataloge/rs/RegistryTest.kt) constructs a parser through every generated factory branch. [registry.tsv](../src/test/resources/registry.tsv) stores the source key, display name, locale, content type, original broken flag, configured domains and class suffix in generated enum order. [ids.tsv](../src/test/resources/ids.tsv) stores the source key and hashes for `/title/7`, `/chapter/42`, `/pages/2.jpg` and the integer `987654321`. Both fixtures come from the unrenamed library. The generator preserves this order across filesystems and rejects duplicate keys.

## Baseline checks

The default suite verifies registry and ID compatibility, link resolution, page identity, adaptive offsets, search model conversion and intent filter generation. Live requests are opt-in, limited to one selected registration and run sequentially. The Gradle offline flag controls dependency resolution. FixtureContext intercepts test requests in memory.

## Known issues for the next milestone

The original snapshot failed 10 of 14 targeted checks in a separate diagnostic run. These include mixed page offsets across queries, late responses after refresh, reversed browse and search settings, malformed Kumapage forms and placeholder records, a repeated first page, silent image loss in ManhwaIndo and incorrect NetTruyenX covers. The remaining checks included the baseline registry, the three shared reader fixtures and a 300-row chapter sample. These diagnostics do not establish live availability. Adapter changes are deferred to the next milestone.

## Phone integration checklist

| Component | Standalone | Phone plan |
|---|---|---|
| Gradle runtime | JDK 17, Gradle 9.0.0 | Check app wrapper and JDK |
| Kotlin / KSP | 2.2.10 / 2.2.10-2.0.2 | Compile the included build independently |
| JVM target | 8 | 11 |
| OkHttp / Okio | 5.1.0 / 3.16.0 | 5.2.1 / 3.16.1 |
| JSON | org.json 20240303 | Exclude the dependency and use Android JSON |

1. Pin the included build and remove the previous dependency, substitutions and overrides. Update app and test imports to `org.zeravrix.cataloge.rs` and the compiler opt-in to `org.zeravrix.cataloge.rs.InternalParsersApi`. Keep the application ID and saved source names.
2. Follow the [composite example](../README.md#use-from-another-project). Enable core library desugaring with NIO support. Run `./gradlew :app:dependencyInsight --configuration debugRuntimeClasspath --dependency zeravrix-cataloge-rs` in Phone. Check the resolved OkHttp, Okio and JSON versions and ensure only one source model is present.
3. Build and test the app on Android. Check bookmarks, pinned sources, filters, backup restore, offline reading and resume. Empty searches must leave the host alone. Cancelling a mirror probe must preserve the existing host. Check incomplete chapters remain retryable.

The Phone source and a device build are outside this archive. Updating the library does not change an installed APK. No live service has been certified, no replacement domain has been approved and no broken flag has been cleared.
