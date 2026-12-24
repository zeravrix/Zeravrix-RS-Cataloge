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

The [December 24 batch](docs/catalogue-batch.csv) covers 26 live sources. Nine sampled titles reached a decoded first page. This includes previously working adapters. A listing result covers metadata only, and references indicate page URLs without image verification. The full offline suite passed 59 tests with the changed Kotlin classes compiled against the existing catalogue build. The [batch fixtures](src/test/kotlin/org/zeravrix/cataloge/rs/BatchRecoveryTest.kt) cover archive GET requests, script parsing, chapter pagination and RizzComic search data. The original availability flags remain unchanged.

See the [Arabic source checks](docs/arabic-recovery.md), [original audit of 374 flagged registrations](docs/live-2026-12-23.md) and [follow-up image tests](docs/live-follow-up.csv).

The [registry](src/test/resources/registry.tsv) retains all 1,256 original keys in their original order. The original snapshot has 374 flagged entries and 882 unflagged entries. DILAR is appended as a flagged, catalogue-only source, bringing the current total to 1,257 keys and 375 flags. Its public chapter links open on Dilar. In-library page images are unavailable.

See the [verification notes](docs/verification.md), [change log](CHANGELOG.md) and [contribution guide](CONTRIBUTING.md). The catalogue builds independently. Consumers with a hardcoded 1,256-key assertion, including the historical Phone integration fixture, need a separate update before adopting the extended registry.
