package com.aisre.catalog.mapping;

import jakarta.validation.constraints.NotNull;
import java.util.Map;

/** Request body for {@code POST /mappings/{id}/preview}. */
public record PreviewRequest(@NotNull Map<String, String> row) {}
