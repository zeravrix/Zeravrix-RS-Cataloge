# Arabic source recovery

## Live parser samples

The [follow-up CSV](live-follow-up.csv) records public requests from the Kotlin parsers. The first four sources below are outside the [374 historically flagged entries](live-2026-12-23.md). A matching search returned the same series ID as the listing. For each successful sample, the probe fetched and decoded the first page of one chapter in memory. It did not verify every chapter, download entire books or use login cookies.

| Source and existing key | First and second listings | Search | Chapters and page references | First decoded image |
| --- | --- | --- | --- | --- |
| [Swat Manga](https://linktr.ee/SwatManga) · NORMOYUN | 20 and 20 | Match among 2 results | 154 chapters, 24 pages | WebP 690 × 9975 |
| [Team X](https://fareeqx.com/) · TEAMXNOVEL | 40 and 40 | 1 match | 18 chapters, 23 pages | WebP 1500 × 2100 |
| [Azora](https://azorafly.com/) · AZORAMOON | 11 and 18 | 1 match | 4 accessible chapters, 15 pages | JPEG 500 × 14072 |
| [Mangalek](https://mangaleknet.com/) · MANGALEK | 30, then HTTP 403 | HTTP 403 | Public detail request returned HTTP 403 | Unverified |
| [Dilar](https://dilar.tube/) | Application shell with no listing links | Unverified | Unverified | Unverified |

Swat uses the [public series API](https://github.com/keiyoushi/extensions-source/blob/main/src/ar/mangaswat/src/eu/kanade/tachiyomi/extension/ar/mangaswat/MangaSwat.kt). The adapter rejects missing chapters, repeated chapter IDs, repeated images and gaps in image order. Team X keeps its original registration and can reach older free chapters after a page of locked links. Azora looks up saved series by path, skips inaccessible chapters and verifies image sequence. Mangalek uses one-based archive pages. Its parent Madara AJAX feed starts at zero.

Dilar has no existing registration. The site returned HTML without readable catalogue links. A supported interface for listing, search and reading is still needed before adding a working adapter.

The [fixture tests](../src/test/kotlin/org/zeravrix/cataloge/rs/ArabicSourceTest.kt) cover these four registered adapters. Existing keys were retained. Changed default domains and available filters need review with older bookmarks. No old site paths were automatically migrated.

## Other flagged sources

AComics, AfroditScans, Anibel, Anikiga, KomikID, MangaEffect, Onma, SpiderScans and SushiScan each returned a matching search, chapters and a decodable image in at least one sample. Onma now sends filtered searches to its ranked listing when the selected latest-updates endpoint cannot apply filters. AComics also returned an age restriction on another title. The adapter now reports that restriction explicitly.

A further pass on 20 registrations returned 11 HTTP 404 responses and nine HTTP 52x responses. The LuaComic homepage was still usable despite a 404 on the old feed. The updated LUASCANS adapter returned 24 unique recent titles, a matching search, 11 free chapters for the sampled title, 10 page links and one decoded 800 × 13165 JPEG. Search is local to the homepage. Only the initial batch of explicitly free chapters is visible. Older chapters and full catalog search remain unverified.

Manganato returned 24 titles per page, 167 chapters in four batches and 13 page references in one chapter. Public search and an image request returned HTTP 403. The adapter advertises browsing only. HouseMangas returned 18 page references for a recent chapter but the image redirected. TempestFansub returned 11 page references on a different title and the first image returned HTTP 404. MangaGalaxy exposed 53 accessible entries out of 103 but the reader data was missing. The KomikLokal sample stopped at adult content.

Blank CSV fields indicate steps without a recorded result. Samples include intermediate builds and different titles. The original flags remain in place. A network failure alone does not establish that a service has closed.
