package com.aisre.catalog.common.errors;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

/**
 * HTTP error envelope returned by {@link ApiExceptionHandler}. Shape matches the contract in {@code
 * docs/plan/05-api-surface.md}: {@code fieldErrors} is serialised only when present (bean
 * validation failures), and {@code correlationId} echoes the per-request MDC value so the caller
 * and the AI-SRE flow can correlate the response with log lines.
 */
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiErrorResponse(
    String errorCode,
    String message,
    String correlationId,
    List<ApiException.FieldError> fieldErrors) {}
