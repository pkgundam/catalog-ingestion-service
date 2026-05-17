package com.aisre.catalog.common.errors;

/**
 * One field-level validation failure entry on the {@link ApiErrorResponse} envelope. Used by both
 * {@link ApiException} (so feature exceptions can carry field-level details) and the validation
 * handler (which constructs them from bean-validation results).
 */
public record FieldError(String field, String message) {}
