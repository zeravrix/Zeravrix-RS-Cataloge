# Contributing to ZERAVRIX Cataloge RS

Each source is a Kotlin adapter in [site](src/main/kotlin/org/zeravrix/cataloge/rs/site). Use one unique uppercase `@MangaSourceParser` key for each registration. Preserve existing keys, saved URL inputs, preference keys, content ratings and enum positions. Use the configured domain and honor explicit user-agent settings.

## Reproducing a failure

1. Record the source key, version, failing operation and expected behavior. Use synthetic HTML or JSON and a [FixtureContext](src/test/kotlin/org/zeravrix/cataloge/rs/FixtureContext.kt) response. Keep production cookies, personal data and private links out of tests and logs.
2. Demonstrate the failure, then change the narrowest responsible method. Before editing shared parsing logic, reproduce the issue independently in two adapters and keep an unaffected control.
3. Run the [offline checks](README.md#build-and-verify). Verify title, chapter and image identities, order and counts. Test a genuine empty response separately from an unexpected layout.
4. For intentional registry changes, review the generated mapping against `src/test/resources/registry.tsv`, the processor's `source-order.txt`, and `.github/summary.yaml`. Append new keys and preserve prior positions. Update the expected counts in RegistryTest in the same review.

## External checks

Only use ordinary supported access with permission. Choose one operation and one key, for example `./gradlew liveTest -Psource=KUMAPAGE --tests '*.MangaParserTest.pagination'`. Respect service limits and stop on access restrictions. Avoid logging identities or sensitive URLs. Record the UTC observation time, exact revision and result for each capability.

A fixture pass demonstrates a code change. Keep a broken flag until independent live checks and integrated Phone reading and resume have passed. Treat a replacement site as a separate registration unless a reviewed migration exists. Never transfer credentials to another domain automatically.
