# Reader recovery after cf61d8e

[Results for 379 entries](reader-audit.csv) cover the original 374 flags and five additional sources. One combined run passed 66 offline tests, then attempted 378 sources. MANGARBIC shared a host with Mangalek and was skipped after an HTTP 403. The changed Kotlin classes were compiled against the existing catalogue build. No app, phone or APK was involved.

## Changes and evidence

Three additional adapters passed listing, paging, matching search, chapter enumeration, page extraction and decoding of the first sampled image compared with the [previous run](domain-audit.csv).

| Adapter | Chapters | Page references | First image |
| --- | ---: | ---: | --- |
| RaijinScans on Aniverse | 39 | 20 | JPEG 875 × 1300 |
| LegionScans | 1 | 69 | JPEG 1055 × 1500 |
| Rawkuma | 27 | 66 | JPEG 1127 × 1600 |

MangaTop returned 12 entries in a metadata-only check. The shared MangaReader parser now skips incomplete image mirrors and takes a complete ordered set from a single server. Fixtures cover broken and repeated entries. The network sample did not establish a recovery for NekoScans or StrayFansub.

### Official reader handoff

Mangalek returned 30 listings and denied series details with HTTP 403. Its homepage supplied one recent chapter for the sampled title. Dilar returned two sets of 30 titles, a matching search and two ordered chapters. Its reader HTML had no usable images. Both parsers requested the corresponding HTTPS chapter link via the existing host browser hook. The test captured and validated those requests without opening the browser. Native reading and actual browser rendering remain unverified. Hosts without browser support receive an explicit availability error with the chapter link.

### Adapter decisions

| RAIJINSCANS | aniverse.fr | Updated | decoded |
| LEGIONSCANS | legionscans.com | Updated | decoded |
| MANGATOP | mangatop.org | Updated | listing |
| HWAGO | 02.hwago.xyz | Unchanged | list empty |
| MANGAKAKALOTTV | www.mangakakalot.gg | Unchanged | list http-403 |
| WESTMANGA | v1.westmanga.my | Unchanged | list http-403 |
| RAWKUMA | rawkuma.net | Updated | decoded |
| ALUCARDSCANS | alucardscans.com | Unchanged | list http-525 |
| MIKOROKU | www.mikoroku.com | Unchanged | list http-404 |

Five unsuccessful candidates were discarded after the run. The CSV records the tested candidates, including the discarded ones. No second live run was made. The previous and tested hosts may differ even for unchanged adapters when the prior run also discarded a candidate. Source keys, order, content types and broken flags remain unchanged.

### Overall results

17 first images decoded, 6 listing-only checks and 2 browser handoffs. The other 354 entries had 115 DNS failures, 64 TLS failures, 16 other transport failures, 53 redirects or other check limits, 50 empty results, 46 HTTP errors and 10 incomplete parser checks. Failures on a single network do not establish permanent closure. The sample used recent chapters for HouseOfOtakus, NekoScans, StrayFansub and HiveToon and the first chapter for MangaGalaxy. Adult source checks stopped at listings.

### Source credit

The RaijinScans, CerberuSeries, MangaTop, Rawkuma and NatsuParser changes adapt [Kotatsu-Redo parser sources at e3c7c00](https://github.com/Kotatsu-Redo/kotatsu-parsers-redo/tree/e3c7c00ce86d11bd4a9569c77f37496088d4eaad) under [GPLv3](../LICENSE). Catalogue-specific edits retain the existing registration names and flags and route Natsu requests through the host HTTP client. The original [Kotatsu Parsers](https://github.com/KotatsuApp/kotatsu-parsers) provided the early codebase.
