package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** 409 thrown when a retry is attempted on a job that is still PENDING or RUNNING. */
class IngestionNotRetryableException extends ApiException {

  IngestionNotRetryableException(Long id, String status) {
    super(
        ErrorCode.INGESTION_NOT_RETRYABLE,
        HttpStatus.CONFLICT,
        "Job " + id + " is " + status + " — wait for it to reach a terminal state before retrying",
        List.of());
  }
}
