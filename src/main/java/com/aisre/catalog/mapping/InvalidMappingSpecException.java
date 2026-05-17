package com.aisre.catalog.mapping;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import com.aisre.catalog.common.errors.FieldError;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Thrown when {@link MappingSpecValidator} finds one or more rule violations. */
class InvalidMappingSpecException extends ApiException {

  InvalidMappingSpecException(List<FieldError> fieldErrors) {
    super(
        ErrorCode.INVALID_MAPPING_SPEC,
        HttpStatus.BAD_REQUEST,
        "Mapping spec validation failed",
        fieldErrors);
  }
}
