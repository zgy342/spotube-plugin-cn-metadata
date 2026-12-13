package me.dsh.cnmetadata.metadata

import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationResult
import org.spotube.plugin_interfaces.plugin_apis.metadata.common.PaginationStrategy

internal fun paginationParams(p: PaginationStrategy?): Pair<Int, Int> = when (p) {
    is PaginationStrategy.Offset -> p.offset to p.limit
    is PaginationStrategy.Page -> (if (p.page <= 1) 0 else (p.page - 1) * p.pageSize) to p.pageSize
    is PaginationStrategy.Cursor -> 0 to p.limit
    is PaginationStrategy.Continuation -> 0 to 20
    null -> 0 to 20
}

internal fun <T> paged(items: List<T>, total: Int, offset: Int, limit: Int): PaginationResult<T> =
    PaginationResult(
        items = items,
        totalCount = total,
        nextPagination = if (offset + items.size < total) PaginationStrategy.Offset(offset + items.size, limit) else null,
    )

internal fun <T> slicePage(all: List<T>, offset: Int, limit: Int): PaginationResult<T> {
    val slice = all.drop(offset).take(limit)
    return PaginationResult(
        items = slice,
        totalCount = all.size,
        nextPagination = if (offset + slice.size < all.size) PaginationStrategy.Offset(offset + slice.size, limit) else null,
    )
}
