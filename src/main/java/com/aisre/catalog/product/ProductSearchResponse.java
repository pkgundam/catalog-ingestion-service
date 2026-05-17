package com.aisre.catalog.product;

import java.util.List;

/** Paginated response for {@code POST /products/search}. */
public record ProductSearchResponse(
    List<ProductResponse> content, long totalCount, int page, int pageSize, int totalPages) {}
