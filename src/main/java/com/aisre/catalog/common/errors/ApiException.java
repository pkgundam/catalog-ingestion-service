package com.aisre.catalog.common.errors;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * Base for controlled, expected-failure exceptions thrown from controllers or the service layer.
 * Each subclass binds an {@link ErrorCode} and the HTTP status that {@link ApiExceptionHandler}
 * should translate it into. Feature tasks add concrete subclasses (e.g., {@code
 * PriceParseException}) as they surface specific failure modes.
 */
public abstract class ApiException extends RuntimeException {

  private final ErrorCode errorCode;
  private final HttpStatus httpStatus;
  private final List<FieldError> fieldErrors;

  protected ApiException(
      ErrorCode errorCode, HttpStatus httpStatus, String message, List<FieldError> fieldErrors) {
    super(message);
    this.errorCode = errorCode;
    this.httpStatus = httpStatus;
    this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
  }

  protected ApiException(
      ErrorCode errorCode,
      HttpStatus httpStatus,
      String message,
      List<FieldError> fieldErrors,
      Throwable cause) {
    super(message, cause);
    this.errorCode = errorCode;
    this.httpStatus = httpStatus;
    this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
  }

  public ErrorCode getErrorCode() {
    return errorCode;
  }

  public HttpStatus getHttpStatus() {
    return httpStatus;
  }

  public List<FieldError> getFieldErrors() {
    return fieldErrors;
  }

  public record FieldError(String field, String message) {}
}
