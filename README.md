# ZERAVRIX Cataloge RS

A Kotlin library for listing manga, searching catalogs, and reading chapter metadata and page URLs on JVM and Android.

**[Kotatsu](https://github.com/KotatsuApp/Kotatsu) and the [Kotatsu Parsers contributors](https://github.com/KotatsuApp/kotatsu-parsers) provided the early source code for this project.** This independent continuation starts from [revision 4d1e521aef](https://github.com/KotatsuApp/kotatsu-parsers/commit/4d1e521aef7e4d9f41c65adda5e274509e93807c). The original [GPLv3 license](LICENSE) is retained. Please report issues with this version here.

## Native reading

Start with the [native reader integration guide](docs/native-integration.md) for chapter selection, page URL resolution, HTTP routing and resume behavior. Use the current checkout in a Gradle composite build. The library has 1,257 registrations. Applications should use source keys and stable IDs instead of a fixed registry size.

## Build and verify

Use JDK 17 to run the Gradle 9 wrapper and install a JDK 8 toolchain for the library, processor and tests. Gradle can discover local JDKs, or you can set `org.gradle.java.installations.paths` in your user Gradle properties. On Windows use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew clean prepareOfflineTests
./gradlew --offline check jar generatePomFileForMavenJavaPublication
python3 tools/check_results.py --publication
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

The [native reader audit](docs/native-recovery.md) records [379 entries](docs/native-audit.csv) from the original flagged sources and five priority checks. In that run, 19 sources returned a decodable first image, including Hwago, LuxManga, Swat Manga, Team X and Azora. Dilar returned 55 page references before HTTP 403 on the sampled image. Mangalek returned HTTP 403 on the chapter itself. Both use native reader paths only. The audit is a historical sample from one network.

The [registry](src/test/resources/registry.tsv) retains all 1,256 original keys in order. The appended Dilar registration brings the total to 1,257 keys and 375 flags. A single first-image sample does not establish full source availability.

Earlier reports cover [reader recovery](docs/reader-recovery.md), [domain changes](docs/domain-recovery.md), [Arabic sources](docs/arabic-recovery.md) and the [original audit](docs/live-2026-12-23.md).

See the [verification notes](docs/verification.md), [change log](CHANGELOG.md) and [contribution guide](CONTRIBUTING.md). The catalogue builds independently. Consumers with a hardcoded 1,256-key assertion, including the historical Phone integration fixture, need a separate update before adopting the extended registry.
