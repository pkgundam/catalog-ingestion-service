package com.aisre.catalog.ingestion;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** 404 thrown when an ingestion job with the given id does not exist. */
class IngestionNotFoundException extends ApiException {

  IngestionNotFoundException(Long id) {
    super(
        ErrorCode.INGESTION_NOT_FOUND,
        HttpStatus.NOT_FOUND,
        "Ingestion not found: " + id,
        List.of());
  }
}
