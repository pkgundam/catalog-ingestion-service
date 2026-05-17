package com.aisre.catalog.mapping;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Request body for {@code PUT /mappings/{id}}. */
public record MappingVersionRequest(@NotNull @Valid MappingSpec spec, boolean makeActive) {}
