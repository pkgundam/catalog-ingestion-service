package com.aisre.catalog.supplier;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Thrown when a supplier with the given id does not exist. */
public class SupplierNotFoundException extends ApiException {

  public SupplierNotFoundException(Long id) {
    super(
        ErrorCode.SUPPLIER_NOT_FOUND,
        HttpStatus.NOT_FOUND,
        "Supplier with id " + id + " not found",
        List.of());
  }
}
