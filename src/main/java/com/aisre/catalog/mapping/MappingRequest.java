package com.aisre.catalog.mapping;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Request body for {@code POST /mappings}. */
public record MappingRequest(
    @NotNull Long supplierId, @NotBlank String name, @NotNull @Valid MappingSpec spec) {}
