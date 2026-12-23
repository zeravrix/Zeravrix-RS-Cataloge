package org.zeravrix.cataloge.rs.core

import androidx.annotation.VisibleForTesting
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.model.Manga
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.model.search.MangaSearchQuery
import org.zeravrix.cataloge.rs.model.search.SearchableField
import org.zeravrix.cataloge.rs.util.Paginator

@Deprecated("Too complex. Use PagedMangaParser instead")
internal abstract class FlexiblePagedMangaParser(
    context: MangaLoaderContext,
    source: MangaParserSource,
    @VisibleForTesting(otherwise = VisibleForTesting.PROTECTED) @JvmField public val pageSize: Int,
    searchPageSize: Int = pageSize,
) : FlexibleMangaParser(context, source) {

    @JvmField
    protected val paginator: Paginator = Paginator(pageSize)

    @JvmField
    protected val searchPaginator: Paginator = Paginator(searchPageSize)

    final override suspend fun getList(query: MangaSearchQuery): List<Manga> {
        val search = query.criteria.any { it.field == SearchableField.TITLE_NAME }
        val paging = if (search) searchPaginator else paginator
        return paging.load(query.order to query.criteria, query.offset) { page -> getListPage(query, page) }
    }

    public abstract suspend fun getListPage(query: MangaSearchQuery, page: Int): List<Manga>

    protected fun setFirstPage(firstPage: Int, firstPageForSearch: Int = firstPage) {
        paginator.firstPage = firstPage
        searchPaginator.firstPage = firstPageForSearch
    }
}
