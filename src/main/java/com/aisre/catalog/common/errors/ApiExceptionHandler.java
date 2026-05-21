package com.aisre.catalog.common.errors;

import com.aisre.catalog.common.logging.LogFields;
import com.aisre.catalog.common.logging.StructuredLogger;
import jakarta.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Single chokepoint that translates exceptions into the {@link ApiErrorResponse} envelope and emits
 * one ERROR-level structured log line per failure. Every handled exception produces both an HTTP
 * response and a PRD-03-compliant log event with the same {@code correlationId} — that pairing is
 * the foundation the AI-SRE workflow depends on to correlate user-visible failures with logs.
 *
 * <p>Severity defaults: controlled {@link ApiException} → P3; validation failures → P3; uncaught
 * {@link Throwable} → P2. Feature exceptions may override by passing their own severity once a
 * subclass-level override is required (deferred until first need).
 */
@RestControllerAdvice
public class ApiExceptionHandler {

  private static final StructuredLogger LOG = StructuredLogger.forClass(ApiExceptionHandler.class);

  @ExceptionHandler(ApiException.class)
  public ResponseEntity<ApiErrorResponse> handleApi(ApiException ex, HttpServletRequest request) {
    String correlationId = MDC.get(LogFields.CORRELATION_ID);
    emitErrorLog(ex, request, ex.getErrorCode().name(), "P3");
    ApiErrorResponse body =
        new ApiErrorResponse(
            ex.getErrorCode().name(),
            ex.getMessage(),
            correlationId,
            ex.getFieldErrors().isEmpty() ? null : ex.getFieldErrors());
    return ResponseEntity.status(ex.getHttpStatus()).body(body);
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiErrorResponse> handleValidation(
      MethodArgumentNotValidException ex, HttpServletRequest request) {
    String correlationId = MDC.get(LogFields.CORRELATION_ID);
    List<FieldError> fieldErrors =
        ex.getBindingResult().getFieldErrors().stream()
            .map(fe -> new FieldError(fe.getField(), defaultMessage(fe.getDefaultMessage())))
            .toList();
    emitErrorLog(ex, request, ErrorCode.VALIDATION_FAILED.name(), "P3");
    ApiErrorResponse body =
        new ApiErrorResponse(
            ErrorCode.VALIDATION_FAILED.name(),
            "Request validation failed",
            correlationId,
            fieldErrors);
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
  }

  @ExceptionHandler(HttpMessageNotReadableException.class)
  public ResponseEntity<ApiErrorResponse> handleUnreadable(
      HttpMessageNotReadableException ex, HttpServletRequest request) {
    String correlationId = MDC.get(LogFields.CORRELATION_ID);
    emitErrorLog(ex, request, ErrorCode.VALIDATION_FAILED.name(), "P3");
    ApiErrorResponse body =
        new ApiErrorResponse(
            ErrorCode.VALIDATION_FAILED.name(),
            "Malformed or unreadable request body",
            correlationId,
            null);
    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
  }

  /**
   * Map "no handler / no static resource for this URL" to 404 instead of letting it fall through to
   * the catch-all 500. Spring Boot 3.2+ routes unmatched paths through the static resource handler
   * which throws {@link NoResourceFoundException}; older configurations throw {@link
   * NoHandlerFoundException}. Both produce the same response so the production-safe "endpoint not
   * loaded" signal (e.g. demo controller gated behind {@code app.poc-mode}) is honoured by clients.
   */
  @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
  public ResponseEntity<ApiErrorResponse> handleNotFound(Exception ex, HttpServletRequest request) {
    String correlationId = MDC.get(LogFields.CORRELATION_ID);
    ApiErrorResponse body =
        new ApiErrorResponse(
            "NOT_FOUND",
            "No handler for " + request.getMethod() + " " + request.getRequestURI(),
            correlationId,
            null);
    return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiErrorResponse> handleUncaught(Exception ex, HttpServletRequest request) {
    String correlationId = MDC.get(LogFields.CORRELATION_ID);
    emitErrorLog(ex, request, ErrorCode.INTERNAL_ERROR.name(), "P2");
    ApiErrorResponse body =
        new ApiErrorResponse(
            ErrorCode.INTERNAL_ERROR.name(), "An unexpected error occurred", correlationId, null);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
  }

  private void emitErrorLog(
      Exception ex, HttpServletRequest request, String errorCode, String severity) {
    Map<String, String> fields = new HashMap<>();
    fields.put(LogFields.OPERATION, "http");
    fields.put(LogFields.ERROR_CODE, errorCode);
    fields.put(LogFields.SEVERITY, severity);
    fields.put(LogFields.HTTP_METHOD, request.getMethod());
    fields.put(LogFields.HTTP_PATH, request.getRequestURI());
    LOG.error("request.failed", ex, fields);
  }

  private static String defaultMessage(String raw) {
    return raw == null ? "invalid" : raw;
  }
}
