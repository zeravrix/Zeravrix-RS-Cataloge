# Native reader audit after 9399195

The [full results](native-audit.csv) include all 374 original flagged entries plus five priority sources. This was one combined run with 67 offline checks passing and 378 live attempts. MANGARBIC shared a host with Mangalek and was skipped after HTTP 403. The changed Kotlin classes were compiled against the existing catalogue build with the new dependencies on the JVM classpath. No app, APK, device or browser was used.

## New native image results

| Source | Search matches | Chapters | Sampled chapter pages | First image decoded |
| --- | ---: | ---: | ---: | --- |
| Hwago | 1 | 106 | 3 | WebP 1130 × 770 |
| LuxManga | 1 | 19 free | 93 | WebP 800 × 2000 |

Both also returned two distinct batches of 24 titles. All 17 previously decoded samples reached the first image again. Swat Manga, Team X and Azora are included in that group. No availability flag was changed based on one sample.

## Priority sources

**Dilar** returned two batches of 30 titles, a matching search result and two ordered chapter links. After finding no image markup, the native client matched the release number and requested the service's free access grant. Its authenticated response produced 55 page URLs. The first image returned HTTP 403. No browser was requested. The reader does not claim restricted releases. Media URLs carry temporary access parameters and must be treated as sensitive. The report omits these URLs, keys, tokens and response bodies.

**Mangalek** returned 30 titles. The batch took a chapter link directly from a public listing without fetching the series page. That chapter returned HTTP 403. The fixture confirms the native reader accepts direct public images when available. The HTTP denial remains unresolved.

## Candidate decisions

| LUXMANGA | luxmanhwa.com | Updated | decoded |
| HWAGO | 01.hwago.com | Updated | decoded |
| GRIMELEK | siyahmelek.my | Unchanged | list redirect |
| RAGNARSCANS | ragnarscans2.com | Unchanged | list http-403 |

The two unsuccessful candidates were discarded after the run. The CSV shows the host actually checked. The previous results are from the [reader batch](reader-audit.csv). An image redirect was permitted only over HTTPS on the same host or the existing approved media host pair.

## Counts and scope

The 379 outcomes include 19 decoded first images, six listing-only results, 115 DNS failures, 65 TLS failures, 25 other transport errors, 50 empty results, 46 HTTP errors, 42 check boundaries and 11 incomplete results. The last group includes Mangalek, whose adapter reported unavailable content after HTTP 403. Adult sources were restricted to metadata. A failure here cannot establish that a service has closed.

## References

Domain and API comparisons used the [Keiyoushi catalogue](https://github.com/keiyoushi/extensions/blob/b341ed73c804ef47d4a7b462dc4263ef75d7a325/index.json) and the [Keiyoushi source repository](https://github.com/keiyoushi/extensions-source/tree/80bf780bc2685b6fecbd197f5b0dcb22f8c3be1f), particularly the Dilar, Mangalek, LuxManga and Hwalumi integrations. The Dilar client uses the Java cryptography APIs, [HKDF](https://central.sonatype.com/artifact/at.favre.lib/hkdf/2.0.0) and [TweetNaCl Java 8](https://central.sonatype.com/artifact/io.github.neodix42/tweetnacl-java-8/1.1.12). No extension binaries were installed.
