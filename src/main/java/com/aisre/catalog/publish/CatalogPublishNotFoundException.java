package com.aisre.catalog.publish;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

class CatalogPublishNotFoundException extends ApiException {

  CatalogPublishNotFoundException(Long id) {
    super(
        ErrorCode.INTERNAL_ERROR,
        HttpStatus.NOT_FOUND,
        "Catalog publish job not found: " + id,
        List.of());
  }
}
