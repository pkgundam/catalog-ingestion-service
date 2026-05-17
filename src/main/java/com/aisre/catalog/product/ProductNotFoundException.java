package com.aisre.catalog.product;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Thrown when a product with the given id does not exist. */
class ProductNotFoundException extends ApiException {

  ProductNotFoundException(String productId) {
    super(
        ErrorCode.PRODUCT_NOT_FOUND,
        HttpStatus.NOT_FOUND,
        "Product with id '" + productId + "' not found",
        List.of());
  }
}
