# Native reader integration

Use the [composite build instructions](../README.md#use-from-another-project) with the exact catalogue checkout you tested. The Maven coordinates are unchanged. The JAR alone does not include transitive libraries. Android supplies its own JSON implementation.

## Connect one reader

1. Keep one parser instance per active source and reuse the host's existing HTTP client, cookie jar and preferences. Dispatch requests tagged with `MangaSource` to the matching parser once. A host that already routes tagged calls should keep that mechanism.
2. Load the selected book with `getDetails`. Match the saved chapter by ID. For a new book, let the user select a chapter. An archive card can contain only recent chapters.
3. Call `getPages` once per chapter. Preserve the returned order. Resolve each image with `getPageUrl` when it is about to be displayed or downloaded.
4. Send the image request through the same source-aware HTTP stack. Preserve the source tag so that parser-specific headers, cookies and response handling are applied.
5. Save reading progress by source key, manga ID, chapter ID and page ID. Keep a page index as a fallback for changed chapter layouts. Mark completion after displaying the final image successfully.

The following functions produce the chapter page list and a request for a visible page. The caller supplies a parser from `context.newParserInstance(key)` and the selected source's book.

```kotlin
import okhttp3.Request
import org.zeravrix.cataloge.rs.MangaParser
import org.zeravrix.cataloge.rs.model.Manga
import org.zeravrix.cataloge.rs.model.MangaPage
import org.zeravrix.cataloge.rs.model.MangaSource

suspend fun chapterPages(parser: MangaParser, book: Manga, chapterId: Long): List<MangaPage> {
    require(book.source == parser.source)
    val details = parser.getDetails(book)
    val chapter = details.chapters.orEmpty().firstOrNull { it.id == chapterId }
        ?: return emptyList()
    return parser.getPages(chapter)
}

suspend fun pageRequest(parser: MangaParser, page: MangaPage): Request {
    require(page.source == parser.source)
    return Request.Builder()
        .url(parser.getPageUrl(page))
        .tag(MangaSource::class.java, parser.source)
        .build()
}
```

For an image client without an existing source dispatcher, create one client per active parser with `context.httpClient.newBuilder().addInterceptor(parser).build()`. Use that client only for the corresponding source's requests. Avoid installing a second copy of the interceptor.

## Cache and failure handling

- Treat page references as opaque. A page URL can be relative, signed, or a parser-specific lookup key. Use stable IDs for cache keys. Do not log resolved URLs, cookies or chapter access headers.
- Dilar stores up to three chapter manifests per parser and refreshes them on access after two minutes. Recreating the parser resolves the page again. A returned page list does not guarantee image access.
- Mangalek can reuse published chapter previews after a details denial. Retain previously saved chapters when an update is incomplete. A partial list should never delete library history.
- Cancel pending requests when the user leaves a chapter. Keep prefetch bounded and avoid probing every page with a separate HEAD request. Surface unavailable content and authentication errors. Respect rate limits and avoid repeated requests after access denial.
- The registry has 1,257 keys, including the appended Dilar entry. Preserve stable names and IDs across upgrades. Consumers that hardcode 1,256 entries need an update. Avoid changing source visibility based on a single network sample.

## Before shipping an app

Verify browse, title search, chapter selection, actual image decoding, rotation, process restart, resume, and downloads on the target device. Include an inaccessible source in error handling checks. The most recent [live audit](native-recovery.md) verified one first image for each of 19 sampled sources, including Hwago and LuxManga. Dilar and Mangalek returned HTTP 403 at different stages. The audit covers previously flagged and priority sources only.
