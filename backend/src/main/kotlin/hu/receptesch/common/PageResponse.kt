package hu.receptesch.common

import org.springframework.data.domain.Page

data class PageResponse<T>(
    val items: List<T>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
) {
    companion object {
        fun <T : Any> from(springPage: Page<T>): PageResponse<T> =
            PageResponse(
                items = springPage.content,
                page = springPage.number,
                size = springPage.size,
                totalElements = springPage.totalElements,
                totalPages = springPage.totalPages,
            )
    }
}
