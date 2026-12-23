# Arabic source recovery checkpoint

The starting revision 585a00e built with 39 passing offline tests and 1,256 source mappings. The four adapter changes below compiled in the local Kotlin probe. Run the full offline suite again before merging. These keys were outside the original 374 flagged sources.

| Key | Strongest public sample | Remaining checks |
| --- | --- | --- |
| TEAMXNOVEL | 40 titles, 40 on next page, matching search, 4 chapters, 14 page links and one decoded 720 × 15000 WebP | More titles, filters, saved links and Android reading |
| NORMOYUN | 20 titles, 20 on next page, matching search, 13 chapters, 29 page links | Image returned HTTP 200 but transfer timed out. Verify complete bytes, order and old bookmarks |
| AZORAMOON | 12 titles, 18 on next page, matching search among 4 results, one accessible chapter and 14 page links | Image transfer failed after HTTP 200. Verify saved series lookup, longer chapter lists and filters |
| MANGALEK | New homepage showed 30 cards. The parser request and a public detail request received HTTP 403 | Confirm supported public access before further checks |
| Dilar | [Dilar](https://dilar.tube/) returned an application shell without readable listing links | No registry entry added. Requires a supported reading interface |

The probe used public requests without credentials and stopped at restrictions. Search was tested with one returned title. Network interruptions affected later attempts. Counts are samples, not a guarantee of availability. Review changed domain defaults and reduced filter options before release. No automatic bookmark migration was performed.

[Phone run](https://github.com/zeravrix/zeravrix-cataloge-rs/actions/runs/51391498030) passed APK assembly and unit tests on 611abe5. The emulator step exited 127. Commit 1975446 updates the Android tools path. Rerun the workflow on the recovery branch, check the database reopen test and verify actual reading and resume.

References include the [Swat website link](https://linktr.ee/SwatManga), the [Swat public API client](https://github.com/keiyoushi/extensions-source/blob/main/src/ar/mangaswat/src/eu/kanade/tachiyomi/extension/ar/mangaswat/MangaSwat.kt), [Team X](https://fareeqx.com/), [Azora](https://azorafly.com/) and [Mangalek](https://mangaleknet.com/).
