package com.aisre.catalog.supplier;

import jakarta.validation.constraints.NotBlank;

/** Request body for {@code POST /suppliers}. */
public record SupplierRequest(@NotBlank String code, @NotBlank String name) {}
