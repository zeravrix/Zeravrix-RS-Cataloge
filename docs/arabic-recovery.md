# Catalogue recovery after 650b8ca

The [latest reader checks](reader-recovery.md) verified the browser handoff request for Mangalek and Dilar. Reading in the browser remains unverified. The results below are historical.

All requests used public endpoints. No accounts, challenge workarounds, credentials or cookies were used. The [previous 57 samples](live-follow-up.csv) and [original 374-source audit](live-2026-12-23.md) remain historical records.

## Priority sources

| Source | Live result | Remaining limitation |
| --- | --- | --- |
| [Mangalek](https://mangaleknet.com/) · MANGALEK | 30 distinct titles, 30 cover URLs, 30 scores | The search form, second page, series details and a linked chapter returned HTTP 403. Reading remains unverified. |
| [Dilar](https://dilar.tube/) · DILAR | Two distinct batches of 30, one matching search, two ordered chapter links for the sample | Catalogue only. Read pages on the website. No cover URLs are supplied by the public index. |
| [Swat Manga](https://linktr.ee/SwatManga) · NORMOYUN | Earlier sample returned 154 chapters, 24 page links and one decoded WebP | No new run in this batch |
| [Team X](https://fareeqx.com/) · TEAMXNOVEL | Earlier sample returned 18 chapters, 23 page links and one decoded WebP | No new run in this batch |
| [Azora](https://azorafly.com/) · AZORAMOON | Earlier sample returned four chapters, 15 page links and one decoded JPEG | No new run in this batch |

Dilar is appended after the original 1,256 keys and marked broken to signal partial support. The [public series sitemap](https://dilar.tube/sitemaps/sitemap-series.xml) contained 9,545 links. The adapter derives titles from URL slugs and searches locally. It reads chapter URLs from the [public sitemap index](https://dilar.tube/sitemap.xml) and uses numeric series IDs to match them. The source website renders images in its own application. The [later domain review](domain-recovery.md) added support for explicit public reader images. The sampled page still produced an availability error with a link to the reader.

Reader indexes are large. The parser streams XML records, caches the most recent reader partition and remembers ID ranges for 30 minutes. Looking up an older title can require several index downloads. Some titles have no public chapter records. Chapter URLs are not proof of readable images.

## Other sources in this batch

| Source | Live result |
| --- | --- |
| DRAKESCANS | [DrakeComic](https://drakecomic.net/series) returned two distinct lists of 24, matching search, five chapters and 17 pages. The first image decoded as an 800 × 10000 WebP, 910,268 bytes. Only three image tags were initially visible. The adapter checks the full public page list against the reader panel count and rejects restricted or incomplete chapters. |
| MANGARBIC | The old domain redirected through mangalik.net to Mangalek. The legacy key returned 30 titles, cover URLs and scores. This is the same catalogue as MANGALEK and has the same access limitations. |
| MANGASPARK | [Manga-Spark](https://sparkmanga.net/) returned 20 titles and 20 cover URLs. Page two returned an HTTP 403 challenge. |
| MANGARUHU | [RuhManga](https://ruhmanga.net/recently-updated/) returned 48 titles per page, matching search and 173 unique chapter links in four batches. The reader displayed a locked chapter. |
| HOUSEMANGAS | A recent chapter had 18 page links and a redirected image. The oldest chapter explicitly reported no images. The parser distinguishes this status from malformed markup and rejects repeated page images. |

The original 374 flags remain unchanged. Only Dilar adds a new flag. No unrelated service was assigned to an old source key. In particular, the RevolutionScantrad redirect led to a functional French catalogue with no verified continuity. No login or bookmark data was moved.

See the [offline regression cases](../src/test/kotlin/org/zeravrix/cataloge/rs/CatalogueRecoveryTest.kt). These fixtures verify parser behavior independently of provider availability. This work only changes the catalogue. The separate Phone fixture still assumes 1,256 keys.
