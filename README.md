# ZERAVRIX Cataloge RS

A Kotlin library for listing manga, searching catalogs, and reading chapter metadata and page URLs on JVM and Android.

**[Kotatsu](https://github.com/KotatsuApp/Kotatsu) and the [Kotatsu Parsers contributors](https://github.com/KotatsuApp/kotatsu-parsers) provided the early source code for this project.** This independent continuation starts from [revision 4d1e521aef](https://github.com/KotatsuApp/kotatsu-parsers/commit/4d1e521aef7e4d9f41c65adda5e274509e93807c). The original [GPLv3 license](LICENSE) is retained. Please report issues with this version here.

## Build and verify

Use JDK 17 to run the Gradle 9 wrapper and install a JDK 8 toolchain for the library, processor and tests. Gradle can discover local JDKs, or you can set `org.gradle.java.installations.paths` in your user Gradle properties. On Windows use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew clean prepareOfflineTests
./gradlew --offline check jar
python3 tools/check_results.py
```

The first command downloads build dependencies. Default tests use local fixtures and exclude the live suite. The output is `build/libs/zeravrix-cataloge-rs-1.0.0.jar`. Use Gradle for transitive dependencies.

## Use from another project

Check out this repository beside the app, pin the checkout to a reviewed commit, and add this line in the app's `settings.gradle.kts`.

```kotlin
includeBuild("../zeravrix-cataloge-rs")
```

Use the matching coordinates in the app module. The exclusion is for Android, which provides its own JSON implementation. JVM consumers should omit the exclusion.

```kotlin
dependencies {
    implementation("org.zeravrix:zeravrix-cataloge-rs:1.0.0") {
        exclude(group = "org.json", module = "json")
    }
}
```

Supply a `MangaLoaderContext` for your host application. The following example requests the first page.

```kotlin
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.model.*

suspend fun browse(context: MangaLoaderContext): List<Manga> {
    val parser = context.newParserInstance(MangaParserSource.KUMAPAGE)
    return parser.getList(0, SortOrder.UPDATED, MangaListFilter.EMPTY)
}
```

Advance the offset by the result count. An empty list ends paging and offset zero refreshes it. When identical searches share a parser, keep a separate pagination session per screen and reuse it across page requests.

```kotlin
val session = org.zeravrix.cataloge.rs.util.PaginationSession()
val page = kotlinx.coroutines.withContext(session) {
    parser.getList(offset, order, filter)
}
```

The [Phone integration guide](docs/phone-integration.md) shows how to test a pinned Phone checkout without changing the upstream repository.

## Verification status

The [native reader audit](docs/native-recovery.md) after 9399195 covers [379 source entries](docs/native-audit.csv). All 67 offline checks passed. Hwago and LuxManga reached a decoded first page, bringing the total to 19. Dilar supplied 55 page URLs but denied the sampled image. Mangalek denied the chapter request. Neither parser opens the browser.

### Previous reader checks

The [reader recovery report](docs/reader-recovery.md) records 66 passing offline checks and [379 live batch outcomes](docs/reader-audit.csv). RaijinScans, LegionScans and Rawkuma now pass a first-image sample, bringing the total to 17. Mangalek and Dilar requested browser handoffs only. The report credits the adapted [Kotatsu-Redo parsers](https://github.com/Kotatsu-Redo/kotatsu-parsers-redo/tree/e3c7c00ce86d11bd4a9569c77f37496088d4eaad).

### Previous domain review

The [domain review](docs/domain-recovery.md) after 849204e retained seven of 16 candidate hosts. All 64 offline checks passed. The [379-entry batch](docs/domain-audit.csv) reached 14 first-image decodes including previously working sources. The seven migrated sources remain partially verified. Mangalek can recover recent links from its public listing. Dilar still has no verified reader images.

### Earlier checks

The [December 24 full batch](docs/live-374-followup.csv) records all 374 original flagged sources and five additional checks. The runner attempted 378 sources. MANGARBIC shared a host that had already denied access. The 62 offline tests passed using the changed Kotlin classes compiled against the existing catalogue build. The [fixtures](src/test/kotlin/org/zeravrix/cataloge/rs/BatchRecoveryTest.kt) cover nested cards, chapter query parameters, responsive images and reader markup.

| Last outcome | Original 374 | Additional 5 |
| --- | ---: | ---: |
| First image decoded | 10 | 3 |
| Page references only | 1 | 0 |
| Listing only | 4 | 0 |
| DNS or TLS failure | 183 | 0 |
| Other transport failure | 18 | 0 |
| HTTP error | 44 | 1 |
| Redirect or other check boundary | 58 | 0 |
| Empty result | 47 | 0 |
| Other incomplete checks | 9 | 1 |

Swat Manga (NORMOYUN), Team X (TEAMXNOVEL) and Azora (AZORAMOON) each returned a matching search result, chapters and a decodable first image. MANGALEK returned 30 titles before HTTP 403 on page two. DILAR returned two chapters for the sampled title but no reader pages.

Each check stopped at the first blocking stage. The runner limited image downloads to selected sources and restricted adult listings to metadata. The boundary group includes 55 redirects, one challenge, one adult content stop and the shared host skip. Of the 47 empty results, 45 had no image tags in the listing response. The CSV includes HTML element counts where available. JSON responses may also have zero tags.

A decoded image verifies one sample. The counts include previously working sources and do not measure new recoveries. Source flags remain unchanged. The [earlier 26-source batch](docs/catalogue-batch.csv) is retained for comparison.

See the [Arabic source checks](docs/arabic-recovery.md), [original audit of 374 flagged registrations](docs/live-2026-12-23.md) and [follow-up image tests](docs/live-follow-up.csv).

The [registry](src/test/resources/registry.tsv) retains all 1,256 original keys in their original order. The original snapshot has 374 flagged entries and 882 unflagged entries. DILAR is appended as a flagged source, bringing the current total to 1,257 keys and 375 flags. Its native reader requests only free chapters. First-image verification is pending.

See the [verification notes](docs/verification.md), [change log](CHANGELOG.md) and [contribution guide](CONTRIBUTING.md). The catalogue builds independently. Consumers with a hardcoded 1,256-key assertion, including the historical Phone integration fixture, need a separate update before adopting the extended registry.
