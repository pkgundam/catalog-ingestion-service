package com.aisre.catalog.mapping;

import com.aisre.catalog.common.errors.ApiException;
import com.aisre.catalog.common.errors.ErrorCode;
import java.util.List;
import org.springframework.http.HttpStatus;

/** Thrown when a mapping with the given id does not exist. */
class MappingNotFoundException extends ApiException {

  MappingNotFoundException(Long id) {
    super(
        ErrorCode.MAPPING_NOT_FOUND,
        HttpStatus.NOT_FOUND,
        "Mapping with id " + id + " not found",
        List.of());
  }
}
