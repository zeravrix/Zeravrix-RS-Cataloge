# Catalogue domain review after 849204e

The [single combined run](domain-audit.csv) covers 374 original flags and five additional sources. The candidate hosts came from matching source names, package histories and languages against the [Keiyoushi public index](https://raw.githubusercontent.com/keiyoushi/extensions/repo/index.json) and comparing [adapter families](https://github.com/keiyoushi/extensions-source/tree/main/src) with the local catalogue. A redirect alone did not establish continuity.

Seven candidates returned nonempty listings. Nine did not, so those changes were discarded after the run. The CSV records the tested host even when the original configuration was retained. No second run was performed. Keys, order, content types and availability flags remain unchanged.

| Source | Previous host | Candidate | Default | Last result |
| --- | --- | --- | --- | --- |
| BLUESOLO | www1.bluesolo.org | bluesolo.org | Unchanged | list redirect |
| NEKOSCANS | www.nekoscans.org | nekoproject.org | Updated | image HTTP 404 |
| STRAYFANSUB | strayfansub.com | strayfansub.buzz | Updated | pages ParseException |
| VOIDSCANS | hivetoon.com | hivetoons.org | Updated | pages redirect |
| CLOVERMANGA | webtoonhatti.me | webtoonhatti.club | Unchanged | list http-403 |
| KOMIKLOKALCFD | komikmu.icu | komikmu.top | Updated | listing |
| KLIKMANGA | klikmanga.com | klikmanga.org | Unchanged | list redirect |
| HOUSEOFOTAKUS | houseofotakus.xyz | houseofotakusv2.xyz | Updated | pages ParseException |
| MILASUB | milascans.tr | millascan.com | Unchanged | list http-403 |
| KOMIKINDO_MOE | komikindo.ch | komikindo.click | Unchanged | list redirect |
| MANGASORIGINESUNOFFICIAL | crunchyscan.fr | crunchyscan.st | Unchanged | list http-403 |
| ZENMANGA | inkstory.me | inkstory.net | Updated | details ParseException |
| TEMPLESCAN | templetoons.com | templecomic.com | Unchanged | list http-404 |
| SIIKOMIK | siikomik.fun | siikomik.com | Unchanged | list http-404 |
| KUROIMANGA | www.kuroimanga.com | www.kuroimanga.site | Updated | listing |
| BAKAMH | bakamh.com | miwumh.com | Unchanged | list http-403 |

NekoScans returned 62 chapters and 23 page references, but the sampled image returned HTTP 404. StrayFansub and HouseOfOtakus reached chapter lists. HiveToon stopped at a redirect during page retrieval. InkStory returned listings and search results but failed at details. KomikLokal and KuroiManga were limited to listings. None of these seven was verified through image decoding.

## Arabic sources

[Mangalek](https://mangaleknet.com/) still published 30 titles. Its series page returned HTTP 403. A ten-minute cache of public homepage cards supplied one recent chapter link for the sample and matched its title locally. These are partial results. The cache does not supply older chapters, remote search, pagination or images. A pre-existing chapter list is never replaced by the fallback.

[Dilar](https://dilar.tube/) returned two batches of 30 titles, a search match and two ordered chapters. Search now handles encoded titles, spacing, Arabic diacritics and common spelling variations. The public reader returned HTTP 200 but no usable page images. Direct same-host image markup is supported by fixtures only. The adapter still reports unavailable content when the reader requires the site.

Swat Manga, Team X and Azora each returned a search match, chapters and a decodable first image.

## Coverage

The changed Kotlin classes ran against the existing catalogue build. All 64 offline tests passed. Of 379 entries, 378 attempted requests. MANGARBIC shared a host that had already returned HTTP 403. A total of 14 sources reached a decoded first image, including 11 original flags. AComics also reached that stage on this network without a code change. These totals include previously working sources. One source stopped at page references and five at listings. Adult sources were limited to metadata.

The remaining outcomes were 117 DNS failures, 64 TLS failures, 56 other transport errors, 50 HTTP errors, 31 redirect or other check boundaries, 31 empty results and 10 other incomplete checks. The previous outcome columns refer to the [prior batch](live-374-followup.csv). The namespace column gives the source package, which can differ from the current parser family.
