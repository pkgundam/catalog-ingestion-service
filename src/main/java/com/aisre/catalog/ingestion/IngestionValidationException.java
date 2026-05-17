package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** 400 thrown when an ingestion request references a non-existent supplier or mapping. */
class IngestionValidationException extends ApiException {

  IngestionValidationException(ErrorCode code, String message) {
    super(code, HttpStatus.BAD_REQUEST, message, List.of());
  }
}
