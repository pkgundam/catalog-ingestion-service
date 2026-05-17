package com.aisre.catalog.supplier;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Thrown when a supplier with the same {@code code} already exists. */
class DuplicateSupplierCodeException extends ApiException {

  DuplicateSupplierCodeException(String code) {
    super(
        ErrorCode.DUPLICATE_SUPPLIER_CODE,
        HttpStatus.CONFLICT,
        "Supplier with code '" + code + "' already exists",
        List.of());
  }
}
