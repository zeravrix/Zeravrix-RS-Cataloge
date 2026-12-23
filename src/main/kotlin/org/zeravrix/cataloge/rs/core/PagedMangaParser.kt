package org.zeravrix.cataloge.rs.core

import androidx.annotation.VisibleForTesting
import org.zeravrix.cataloge.rs.InternalParsersApi
import org.zeravrix.cataloge.rs.MangaLoaderContext
import org.zeravrix.cataloge.rs.model.Manga
import org.zeravrix.cataloge.rs.model.MangaListFilter
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.model.SortOrder
import org.zeravrix.cataloge.rs.util.Paginator

@InternalParsersApi
public abstract class PagedMangaParser(
    context: MangaLoaderContext,
    source: MangaParserSource,
    @VisibleForTesting(otherwise = VisibleForTesting.PROTECTED) @JvmField public val pageSize: Int,
    searchPageSize: Int = pageSize,
) : AbstractMangaParser(context, source) {

    @JvmField
    protected val paginator: Paginator = Paginator(pageSize)

    @JvmField
    protected val searchPaginator: Paginator = Paginator(searchPageSize)

    final override suspend fun getList(offset: Int, order: SortOrder, filter: MangaListFilter): List<Manga> {
        val paging = if (filter.query.isNullOrEmpty()) paginator else searchPaginator
        return paging.load(order to filter, offset) { page -> getListPage(page, order, filter) }
    }

    public abstract suspend fun getListPage(page: Int, order: SortOrder, filter: MangaListFilter): List<Manga>

    protected fun setFirstPage(firstPage: Int, firstPageForSearch: Int = firstPage) {
        paginator.firstPage = firstPage
        searchPaginator.firstPage = firstPageForSearch
    }
}
